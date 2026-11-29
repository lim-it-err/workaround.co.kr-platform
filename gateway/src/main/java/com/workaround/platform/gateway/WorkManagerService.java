package com.workaround.platform.gateway;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static com.workaround.platform.gateway.BoardMarkdownRepository.STATUSES;
import static com.workaround.platform.gateway.BoardMarkdownRepository.TICKET_FIELD_PRIORITY;
import static com.workaround.platform.gateway.BoardMarkdownRepository.TICKET_FIELD_PROGRESS_DECISION;
import static com.workaround.platform.gateway.BoardMarkdownRepository.TICKET_FIELD_TARGET_VERSION;
import static com.workaround.platform.gateway.BoardMarkdownRepository.TICKET_NONE;
import static com.workaround.platform.gateway.BoardMarkdownRepository.TICKET_SECTION_DEPENDENCIES;
import static com.workaround.platform.gateway.Text.normalizeText;

/** Work Manager 정책: 티켓 이동·메타데이터 변경·프리셋 명령과 보드 조회 응답 조립. 파일 작업은 {@link BoardMarkdownRepository}. */
final class WorkManagerService {
  private final BoardMarkdownRepository board;
  private final TicketQueue queue;
  private final WorkManagerAuth auth;
  private final ActivityLog log;

  WorkManagerService(BoardMarkdownRepository board, TicketQueue queue, WorkManagerAuth auth, ActivityLog log) {
    this.board = board;
    this.queue = queue;
    this.auth = auth;
    this.log = log;
  }

  Map<String, Object> workManagerBoard() {
    auth.cleanupExpiredSessions();
    if (!board.hasRoot()) {
      return fallbackWorkManagerBoard("repo root unavailable");
    }
    if (!board.boardExists()) {
      return fallbackWorkManagerBoard("board.md not found");
    }

    try {
      return boardResponse("docs", null, board.readBoardTickets(), false);
    } catch (Exception ex) {
      return fallbackWorkManagerBoard(ex.getClass().getSimpleName());
    }
  }

  private Map<String, Object> fallbackWorkManagerBoard(String reason) {
    Map<String, List<Map<String, Object>>> ticketsByStatus = new LinkedHashMap<>();
    ticketsByStatus.put("backlog", List.of());
    ticketsByStatus.put("started", List.of());
    ticketsByStatus.put("need_review", List.of());
    ticketsByStatus.put("finished", List.of());
    return boardResponse("fallback", reason, ticketsByStatus, true);
  }

  private Map<String, Object> boardResponse(
      String source,
      String reason,
      Map<String, List<Map<String, Object>>> ticketsByStatus,
      boolean previewOnly) {
    List<Map<String, Object>> columns = new ArrayList<>();
    for (Map.Entry<String, List<Map<String, Object>>> entry : ticketsByStatus.entrySet()) {
      Map<String, Object> column = new LinkedHashMap<>();
      column.put("status", entry.getKey());
      column.put("label", workManagerColumnLabel(entry.getKey()));
      column.put("tickets", entry.getValue());
      columns.add(column);
    }

    Map<String, Object> response = new LinkedHashMap<>();
    response.put("source", source);
    response.put("generatedAt", Instant.now().toString());
    if (reason != null) {
      response.put("reason", reason);
    }
    response.put("activityFeed", log.activityFeed(ticketsByStatus));
    response.put("commandHistory", log.commandHistory());
    response.put("columns", columns);
    response.put("workerSummary", workManagerWorkerSummary(ticketsByStatus));
    response.put("priorityPolicy", workManagerPriorityPolicy(ticketsByStatus));
    response.put("persistence", log.persistenceSummary());
    response.put("actions", workManagerActionDescriptor(previewOnly));
    return response;
  }

  synchronized Map<String, Object> transitionWorkTicket(
      String ticketId,
      WorkManagerTransitionRequest request,
      String actor) {
    String targetStatus = normalizeText(request == null ? null : request.targetStatus(), "");
    String note = normalizeText(request == null ? null : request.note(), "");
    if (!STATUSES.contains(targetStatus)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown target status");
    }

    Path ticketPath = board.locateTicketPath(ticketId);
    if (ticketPath == null) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Work ticket not found");
    }

    String currentStatus = board.inferStatusFromTicketPath(ticketPath);
    validateWorkManagerTransition(currentStatus, targetStatus);
    validateTransitionGate(ticketPath, targetStatus);

    Path updatedTicketPath = board.moveTicket(ticketId, ticketPath, targetStatus);

    PlatformTicket workerTicket = null;
    if ("started".equals(targetStatus)) {
      workerTicket = enqueueWorkManagerOperationTicket(
          "job.work-manager.start-ticket",
          "Start work on " + ticketId,
          note,
          ticketId,
          actor,
          Map.of(
              "ticketId", ticketId,
              "fromStatus", currentStatus,
              "targetStatus", targetStatus,
              "ticketPath", board.normalizeRelativePath(updatedTicketPath)));
    }

    String feedType = "started".equals(targetStatus) ? "ticket_issued" : "review";
    String summary = note.isBlank()
        ? ticketId + " moved from " + currentStatus + " to " + targetStatus + "."
        : ticketId + " moved from " + currentStatus + " to " + targetStatus + ". Note: " + note;
    log.recordFeed(
        feedType,
        actor,
        ticketId + " moved to " + workManagerColumnLabel(targetStatus),
        summary,
        List.of(ticketId));
    log.recordAudit(
        "status_transition",
        actor,
        ticketId,
        Map.of(
            "fromStatus", currentStatus,
            "toStatus", targetStatus,
            "workerTicketId", workerTicket == null ? "" : workerTicket.id(),
            "ticketPath", board.normalizeRelativePath(updatedTicketPath)));

    Map<String, Object> response = new LinkedHashMap<>();
    response.put("message", workerTicket == null
        ? ticketId + " moved to " + workManagerColumnLabel(targetStatus)
        : ticketId + " moved to " + workManagerColumnLabel(targetStatus) + " and worker ticket " + workerTicket.id() + " was queued");
    response.put("workerTicket", workerTicket == null ? null : workManagerWorkerTicket(workerTicket));
    response.put("board", workManagerBoard());
    return response;
  }

  synchronized Map<String, Object> updateWorkTicketMetadata(
      String ticketId,
      WorkManagerMetadataUpdateRequest request,
      String actor) {
    Path ticketPath = board.locateTicketPath(ticketId);
    if (ticketPath == null) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Work ticket not found");
    }

    Map<String, String> metadata = board.readTicketMetadata(ticketPath);
    String currentTargetVersion = normalizeText(metadata.get(TICKET_FIELD_TARGET_VERSION), "");
    String currentPriority = normalizeText(metadata.get(TICKET_FIELD_PRIORITY), "");
    String currentProgressDecision = normalizeText(metadata.get(TICKET_FIELD_PROGRESS_DECISION), "");
    Map<String, String> sections = board.readTicketSections(ticketPath);
    String currentDependencies = normalizeText(
        sections.getOrDefault(TICKET_SECTION_DEPENDENCIES, sections.getOrDefault("\uC120\uD589 \uC870\uAC74", TICKET_NONE)),
        TICKET_NONE);

    String nextTargetVersion = normalizeWorkTicketTargetVersion(request == null ? null : request.targetVersion(), currentTargetVersion);
    String nextPriority = normalizeWorkTicketPriority(request == null ? null : request.priority(), currentPriority);
    String nextDependencies = normalizeWorkTicketDependencies(request == null ? null : request.dependencies(), currentDependencies);
    String nextProgressDecision = syncProgressDecisionWithTargetVersion(
        currentProgressDecision,
        currentTargetVersion,
        nextTargetVersion);

    Path updatedTicketPath = board.updateTicketMetadata(
        ticketPath,
        nextTargetVersion,
        nextPriority,
        nextProgressDecision,
        nextDependencies);

    board.updateBoardTicketMetadata(ticketId, nextPriority, nextTargetVersion, nextProgressDecision);

    List<String> changes = new ArrayList<>();
    if (!Objects.equals(currentTargetVersion, nextTargetVersion)) {
      changes.add("target version");
    }
    if (!Objects.equals(currentPriority, nextPriority)) {
      changes.add("priority");
    }
    if (!Objects.equals(currentDependencies, nextDependencies)) {
      changes.add("dependencies");
    }

    String summary = changes.isEmpty()
        ? ticketId + " metadata save was requested with no field changes."
        : ticketId + " metadata updated: " + String.join(", ", changes) + ".";
    log.recordFeed(
        "review",
        actor,
        ticketId + " metadata updated",
        summary,
        List.of(ticketId));
    log.recordAudit(
        "metadata_update",
        actor,
        ticketId,
        Map.of(
            "targetVersion", nextTargetVersion,
            "priority", nextPriority,
            "dependencies", nextDependencies,
            "ticketPath", board.normalizeRelativePath(updatedTicketPath)));

    Map<String, Object> response = new LinkedHashMap<>();
    response.put("message", changes.isEmpty()
        ? ticketId + " metadata is already up to date"
        : ticketId + " metadata was updated");
    response.put("ticketPath", board.normalizeRelativePath(updatedTicketPath));
    response.put("board", workManagerBoard());
    return response;
  }

  synchronized Map<String, Object> runWorkManagerCommand(WorkManagerCommandRequest request, String actor) {
    String action = normalizeText(request == null ? null : request.action(), "");
    String note = normalizeText(request == null ? null : request.note(), "");
    String relatedTicketId = normalizeText(request == null ? null : request.relatedTicketId(), "");
    WorkManagerPreset preset = findWorkManagerPreset(action);
    if (preset == null) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown command preset");
    }

    if (preset.requiresTicket() && relatedTicketId.isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This command requires a related ticket");
    }

    if (!relatedTicketId.isBlank() && board.locateTicketPath(relatedTicketId) == null) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Related work ticket not found");
    }

    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("action", preset.action());
    payload.put("note", note);
    payload.put("relatedTicketId", relatedTicketId);
    payload.put("requestedBy", actor);

    PlatformTicket workerTicket = enqueueWorkManagerOperationTicket(
        preset.ticketType(),
        preset.summary(relatedTicketId),
        note,
        relatedTicketId,
        actor,
        payload);

    WorkManagerCommandRun commandRun = new WorkManagerCommandRun(
        "wm-command-" + UUID.randomUUID().toString().substring(0, 8),
        preset.action(),
        preset.label(),
        note,
        "queued",
        actor,
        Instant.now().toString(),
        relatedTicketId,
        workerTicket.id(),
        "Preset command was queued through the platform ticket bridge.");
    log.recordCommand(commandRun);
    log.recordFeed(
        "command",
        actor,
        preset.label(),
        note.isBlank()
            ? "Preset command was queued through worker ticket " + workerTicket.id() + "."
            : note,
        relatedTicketId.isBlank() ? List.of() : List.of(relatedTicketId));
    log.recordAudit(
        "command_run",
        actor,
        relatedTicketId,
        Map.of(
            "action", preset.action(),
            "workerTicketId", workerTicket.id(),
            "commandId", commandRun.id()));

    Map<String, Object> response = new LinkedHashMap<>();
    response.put("message", preset.label() + " was queued");
    response.put("commandRun", commandRun.toMap());
    response.put("board", workManagerBoard());
    return response;
  }

  private String normalizeWorkTicketTargetVersion(String requestedValue, String fallback) {
    String normalized = normalizeText(requestedValue, fallback).replace("`", "").trim();
    if (normalized.isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Target version is required");
    }
    if ("infra".equals(normalized) || "chore".equals(normalized)) {
      return normalized;
    }
    if (!normalized.matches("v\\d+\\.\\d+\\.\\d+")) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported target version format");
    }
    return normalized;
  }

  private String normalizeWorkTicketPriority(String requestedValue, String fallback) {
    String normalized = normalizeText(requestedValue, fallback).replace("`", "").trim().toUpperCase();
    if (!normalized.matches("P[1-5]")) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Priority must be P1 to P5");
    }
    return normalized;
  }

  private String normalizeWorkTicketDependencies(String requestedValue, String fallback) {
    String normalized = normalizeText(requestedValue, fallback).trim();
    return normalized.isBlank() ? TICKET_NONE : normalized;
  }

  private String syncProgressDecisionWithTargetVersion(
      String currentProgressDecision,
      String currentTargetVersion,
      String nextTargetVersion) {
    if (currentProgressDecision == null || currentProgressDecision.isBlank()) {
      return currentProgressDecision;
    }
    String expectedCurrent = currentTargetVersion == null || currentTargetVersion.isBlank()
        ? ""
        : currentTargetVersion + " 진행 시 가능";
    if (!expectedCurrent.isBlank() && currentProgressDecision.equals(expectedCurrent)) {
      return nextTargetVersion + " 진행 시 가능";
    }
    return currentProgressDecision;
  }

  private void validateWorkManagerTransition(String currentStatus, String targetStatus) {
    if (Objects.equals(currentStatus, targetStatus)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Ticket is already in " + targetStatus);
    }

    boolean allowed = switch (currentStatus) {
      case "backlog" -> "started".equals(targetStatus);
      case "started" -> "need_review".equals(targetStatus);
      case "need_review" -> "finished".equals(targetStatus);
      default -> false;
    };

    if (!allowed) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT,
          "Transition not allowed: " + currentStatus + " -> " + targetStatus);
    }
  }

  private void validateTransitionGate(Path ticketPath, String targetStatus) {
    if (!"started".equals(targetStatus)) {
      return;
    }

    Map<String, String> metadata = board.readTicketMetadata(ticketPath);
    String progressDecision = metadata.getOrDefault("진행 판정", "");
    String targetVersion = metadata.getOrDefault("대상 버전", "");
    if (progressDecision.isBlank()) {
      return;
    }

    boolean allowed = "진행 가능".equals(progressDecision)
        || (targetVersion != null && !targetVersion.isBlank() && progressDecision.equals(targetVersion + " 진행 시 가능"));
    if (!allowed) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT,
          "Ticket is blocked by progress decision: " + progressDecision);
    }
  }

  private PlatformTicket enqueueWorkManagerOperationTicket(
      String type,
      String summary,
      String note,
      String relatedTicketId,
      String actor,
      Map<String, Object> extraPayload) {
    Map<String, Object> payload = new LinkedHashMap<>(extraPayload);
    payload.put("requiresBridge", true);
    if (!note.isBlank()) {
      payload.put("note", note);
    }
    if (!relatedTicketId.isBlank()) {
      payload.put("relatedTicketId", relatedTicketId);
    }

    return queue.createTicket(new TicketCreateRequest(
        type,
        payload,
        1,
        actor,
        "ion2-worker",
        "ion2",
        summary));
  }

  private Map<String, Object> workManagerWorkerTicket(PlatformTicket ticket) {
    Map<String, Object> response = new LinkedHashMap<>();
    response.put("id", ticket.id());
    response.put("type", ticket.type());
    response.put("status", ticket.status());
    response.put("summary", ticket.summary());
    response.put("targetNode", ticket.targetNode());
    return response;
  }

  private String workManagerColumnLabel(String status) {
    return switch (status) {
      case "backlog" -> "Backlog";
      case "started" -> "Started";
      case "need_review" -> "Need Review";
      case "finished" -> "Finished";
      default -> status;
    };
  }

  private List<Map<String, Object>> workManagerWorkerSummary(Map<String, List<Map<String, Object>>> ticketsByStatus) {
    List<Map<String, Object>> startedTickets = ticketsByStatus.getOrDefault("started", List.of());
    List<Map<String, Object>> reviewTickets = ticketsByStatus.getOrDefault("need_review", List.of());
    return List.of(
        Map.of(
            "workerId", "ion2-worker",
            "status", startedTickets.isEmpty() ? "idle" : "active",
            "currentTicketIds", startedTickets.stream().map(ticket -> String.valueOf(ticket.get("id"))).toList(),
            "focus", startedTickets.isEmpty() ? "Ready pick 대기" : "Started lane ownership"),
        Map.of(
            "workerId", "orchestrator",
            "status", reviewTickets.isEmpty() ? "watching" : "reviewing",
            "currentTicketIds", reviewTickets.stream().map(ticket -> String.valueOf(ticket.get("id"))).limit(4).toList(),
            "focus", "Need Review / release gate"));
  }

  private Map<String, Object> workManagerPriorityPolicy(Map<String, List<Map<String, Object>>> ticketsByStatus) {
    List<Map<String, Object>> candidates = new ArrayList<>();
    candidates.addAll(ticketsByStatus.getOrDefault("backlog", List.of()));
    candidates.sort(Comparator
        .comparing((Map<String, Object> ticket) -> prioritySortValue(String.valueOf(ticket.get("priority"))))
        .thenComparing(ticket -> String.valueOf(ticket.get("id"))));

    Map<String, Object> response = new LinkedHashMap<>();
    response.put("queueSource", "docs/tickets/board.md backlog");
    response.put("executionOwner", "worker");
    response.put("automaticRange", List.of("priority sort hint", "started ownership visibility", "audit logging"));
    response.put("manualRange", List.of("actual worker pickup", "need_review approval", "release gate decision"));
    response.put("nextCandidates", candidates.stream()
        .limit(4)
        .map(ticket -> ticket.get("id") + " " + ticket.get("priority"))
        .toList());
    return response;
  }

  private Map<String, Object> workManagerActionDescriptor(boolean previewOnly) {
    Map<String, Object> response = new LinkedHashMap<>();
    response.put("movePreviewOnly", previewOnly);
    response.put("commandBridgeReady", !previewOnly);
    response.put("commandGateReady", !previewOnly);
    response.put("authRequired", true);
    response.put("sessionTtlMinutes", auth.sessionTtl().toMinutes());
    response.put("tokenHeader", "X-Work-Manager-Token");
    response.put("commandPresets", workManagerPresetResponses());
    response.put("transitionRules", List.of(
        Map.of("from", "backlog", "to", "started", "triggersWorker", true),
        Map.of("from", "started", "to", "need_review", "triggersWorker", false),
        Map.of("from", "need_review", "to", "finished", "triggersWorker", false)));
    return response;
  }

  private List<Map<String, Object>> workManagerPresetResponses() {
    return workManagerPresets().stream()
        .map(WorkManagerPreset::toMap)
        .toList();
  }

  private List<WorkManagerPreset> workManagerPresets() {
    return List.of(
        new WorkManagerPreset(
            "resume_worker",
            "Resume worker sync",
            "Queue a worker-side sync ticket for the selected work item.",
            true,
            "job.work-manager.resume-worker"),
        new WorkManagerPreset(
            "summarize_blockers",
            "Summarize blockers",
            "Queue a worker/orchestrator-side blocker summary run.",
            false,
            "job.work-manager.summarize-blockers"),
        new WorkManagerPreset(
            "prepare_review_handoff",
            "Prepare review handoff",
            "Queue a review handoff helper ticket for the selected work item.",
            true,
            "job.work-manager.prepare-review"));
  }

  private WorkManagerPreset findWorkManagerPreset(String action) {
    return workManagerPresets().stream()
        .filter(preset -> preset.action().equals(action))
        .findFirst()
        .orElse(null);
  }

  private int prioritySortValue(String priority) {
    if (priority == null || !priority.matches("P[1-5]")) {
      return 9;
    }
    return Integer.parseInt(priority.substring(1));
  }
}
