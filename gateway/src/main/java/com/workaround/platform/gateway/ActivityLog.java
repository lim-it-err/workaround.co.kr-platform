package com.workaround.platform.gateway;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.workaround.platform.gateway.Text.normalizeText;
import static com.workaround.platform.gateway.Text.relativePath;

/** Work Manager 활동 피드·명령 기록·감사 로그를 메모리에 두고 JSON 파일로 저장·복원한다(token 키는 저장 전 제거). */
final class ActivityLog {
  private static final int HISTORY_LIMIT = 12;
  private static final int FEED_LIMIT = 20;

  private final List<WorkManagerCommandRun> commandHistory = new ArrayList<>();
  private final List<Map<String, Object>> dynamicFeed = new ArrayList<>();
  private final List<Map<String, Object>> auditLog = new ArrayList<>();
  private final ObjectMapper objectMapper = new ObjectMapper();
  private final Path repoRoot;
  private final Path storePath;

  ActivityLog(Path repoRoot) {
    this.repoRoot = repoRoot;
    this.storePath = repoRoot == null ? null : repoRoot.resolve("gateway").resolve("data").resolve("work-manager-store.json");
    loadPersisted();
  }

  private synchronized void loadPersisted() {
    if (storePath == null || !Files.exists(storePath)) {
      return;
    }

    try {
      Map<String, Object> payload = objectMapper.readValue(
          Files.readString(storePath, StandardCharsets.UTF_8),
          new TypeReference<>() {});
      boolean scrubbedPersistedSecrets = false;

      commandHistory.clear();
      List<Map<String, Object>> sanitizedCommandHistory = sanitizeMapList(
          readMapList(payload.get("commandHistory")));
      scrubbedPersistedSecrets = scrubbedPersistedSecrets
          || !sanitizedCommandHistory.equals(readMapList(payload.get("commandHistory")));
      for (Map<String, Object> item : sanitizedCommandHistory) {
        commandHistory.add(new WorkManagerCommandRun(
            String.valueOf(item.getOrDefault("id", "")),
            String.valueOf(item.getOrDefault("action", "")),
            String.valueOf(item.getOrDefault("label", "")),
            String.valueOf(item.getOrDefault("note", "")),
            String.valueOf(item.getOrDefault("status", "")),
            String.valueOf(item.getOrDefault("actor", "")),
            String.valueOf(item.getOrDefault("createdAt", "")),
            String.valueOf(item.getOrDefault("relatedTicketId", "")),
            String.valueOf(item.getOrDefault("workerTicketId", "")),
            String.valueOf(item.getOrDefault("message", ""))));
      }

      dynamicFeed.clear();
      List<Map<String, Object>> sanitizedFeed = sanitizeFeed(
          readMapList(payload.get("activityFeed")));
      scrubbedPersistedSecrets = scrubbedPersistedSecrets
          || !sanitizedFeed.equals(readMapList(payload.get("activityFeed")));
      dynamicFeed.addAll(sanitizedFeed);

      auditLog.clear();
      List<Map<String, Object>> sanitizedAuditLog = sanitizeMapList(
          readMapList(payload.get("auditLog")));
      scrubbedPersistedSecrets = scrubbedPersistedSecrets
          || !sanitizedAuditLog.equals(readMapList(payload.get("auditLog")));
      auditLog.addAll(sanitizedAuditLog);
      if (scrubbedPersistedSecrets) {
        persist();
      }
    } catch (Exception ignored) {
      commandHistory.clear();
      dynamicFeed.clear();
      auditLog.clear();
    }
  }

  private synchronized void persist() {
    if (storePath == null) {
      return;
    }

    try {
      Files.createDirectories(storePath.getParent());
      Map<String, Object> payload = new LinkedHashMap<>();
      payload.put("savedAt", Instant.now().toString());
      payload.put("mode", "file-backed");
      payload.put("targetDatabase", "embedded-h2");
      payload.put("commandHistory", sanitizeMapList(commandHistory()));
      payload.put("activityFeed", sanitizeFeed(List.copyOf(dynamicFeed)));
      payload.put("auditLog", sanitizeMapList(List.copyOf(auditLog)));
      objectMapper.writerWithDefaultPrettyPrinter().writeValue(storePath.toFile(), payload);
    } catch (Exception ignored) {
      // Keep the board readable even when audit persistence fails.
    }
  }

  List<Map<String, Object>> activityFeed(Map<String, List<Map<String, Object>>> ticketsByStatus) {
    List<Map<String, Object>> feed = new ArrayList<>(seedActivityFeed(ticketsByStatus));
    synchronized (this) {
      feed.addAll(dynamicFeed);
    }
    feed.sort((left, right) -> String.valueOf(right.get("timestamp")).compareTo(String.valueOf(left.get("timestamp"))));
    return feed.stream().limit(FEED_LIMIT).toList();
  }

  private List<Map<String, Object>> seedActivityFeed(Map<String, List<Map<String, Object>>> ticketsByStatus) {
    Instant now = Instant.now();
    boolean boardReadyForReview = ticketsByStatus.getOrDefault("need_review", List.of()).stream()
        .anyMatch(ticket -> "TKT-031".equals(ticket.get("id")));
    boolean feedReadyForReview = ticketsByStatus.getOrDefault("need_review", List.of()).stream()
        .anyMatch(ticket -> "TKT-034".equals(ticket.get("id")));

    List<String> nextBacklogTickets = ticketsByStatus.getOrDefault("backlog", List.of()).stream()
        .map(ticket -> String.valueOf(ticket.get("id")))
        .filter(ticketId -> ticketId.startsWith("TKT-03"))
        .limit(3)
        .toList();

    return List.of(
        feedItem(
            "feed-001",
            "user_request",
            "user",
            "기존 포털 안에 Work Manager 운영 레인 추가 요청",
            "별도 관리자 앱 없이 같은 웹사이트 안에서 Jira 스타일 보드와 오른쪽 운영 패널을 함께 보고 싶다는 요구를 반영했다.",
            now.minusSeconds(60 * 40),
            "wm-seed-01",
            List.of("TKT-031", "TKT-032", "TKT-033", "TKT-034")),
        feedItem(
            "feed-002",
            "orchestrator_decision",
            "orchestrator",
            "조회 공개, 실행 액션만 게이트 뒤로 두는 운영 판단",
            "read-only 보드는 공개로 두고, 실제 이동과 command 실행만 비밀번호 게이트와 worker 브리지 뒤로 두기로 정리했다.",
            now.minusSeconds(60 * 28),
            "wm-seed-02",
            List.of("TKT-032", "TKT-033")),
        feedItem(
            "feed-003",
            "ticket_issued",
            "worker",
            "활동 로그/대화 피드용 후속 티켓 분리",
            "오른쪽 패널을 placeholder가 아니라 재현 가능한 운영 피드로 만들기 위해 TKT-034를 유지하고 seed feed 구조를 먼저 붙였다.",
            now.minusSeconds(60 * 18),
            "wm-seed-03",
            List.of("TKT-034")),
        feedItem(
            "feed-004",
            "review",
            "worker",
            boardReadyForReview ? "TKT-031이 need_review로 이동" : "TKT-031 구현 검토 대기",
            "Work Manager 보드, 티켓 상세 패널, gateway 조회 경로, frontend build 검증까지 반영된 상태다.",
            now.minusSeconds(60 * 10),
            "wm-seed-04",
            List.of("TKT-031")),
        feedItem(
            "feed-005",
            "follow_up",
            "worker",
            feedReadyForReview ? "activity feed는 live, command bridge는 후속" : "activity feed를 먼저 붙이고 command bridge를 잇는 순서",
            nextBacklogTickets.isEmpty()
                ? "다음 연결 지점은 command bridge와 command gate다."
                : "다음 연결 지점은 " + String.join(", ", nextBacklogTickets) + " 이다.",
            now.minusSeconds(60 * 3),
            "wm-seed-05",
            nextBacklogTickets));
  }

  private Map<String, Object> feedItem(
      String id,
      String type,
      String actor,
      String title,
      String summary,
      Instant timestamp,
      String runId,
      List<String> relatedTickets) {
    Map<String, Object> response = new LinkedHashMap<>();
    response.put("id", id);
    response.put("type", type);
    response.put("actor", actor);
    response.put("title", title);
    response.put("summary", summary);
    response.put("timestamp", timestamp.toString());
    response.put("runId", runId);
    response.put("relatedTickets", relatedTickets);
    return response;
  }

  synchronized void recordFeed(
      String type,
      String actor,
      String title,
      String summary,
      List<String> relatedTickets) {
    dynamicFeed.add(0, feedItem(
        "feed-" + UUID.randomUUID().toString().substring(0, 8),
        type,
        actor,
        title,
        summary,
        Instant.now(),
        newFeedRunId(),
        relatedTickets));
    while (dynamicFeed.size() > HISTORY_LIMIT) {
      dynamicFeed.remove(dynamicFeed.size() - 1);
    }
    persist();
  }

  synchronized void recordCommand(WorkManagerCommandRun commandRun) {
    commandHistory.add(0, commandRun);
    while (commandHistory.size() > HISTORY_LIMIT) {
      commandHistory.remove(commandHistory.size() - 1);
    }
    persist();
  }

  synchronized List<Map<String, Object>> commandHistory() {
    return commandHistory.stream()
        .map(WorkManagerCommandRun::toMap)
        .toList();
  }

  Map<String, Object> persistenceSummary() {
    String lastAuditAt = auditLog.isEmpty()
        ? ""
        : String.valueOf(auditLog.get(0).getOrDefault("timestamp", ""));
    Map<String, Object> response = new LinkedHashMap<>();
    response.put("mode", storePath == null ? "memory-fallback" : "file-backed");
    response.put("filePath", storePath == null ? "gateway/data/work-manager-store.json" : relativePath(repoRoot, storePath));
    response.put("auditEventCount", auditLog.size());
    response.put("lastAuditAt", lastAuditAt);
    response.put("targetDatabase", "embedded-h2");
    response.put("targetSchema", List.of(
        "ticket_state_events(ticket_id, from_status, to_status, actor, created_at)",
        "ticket_metadata_changes(ticket_id, priority, target_version, dependencies, created_at)",
        "command_runs(command_id, action, worker_ticket_id, actor, created_at)"));
    return response;
  }

  synchronized void recordAudit(
      String eventType,
      String actor,
      String ticketId,
      Map<String, Object> payload) {
    Map<String, Object> event = new LinkedHashMap<>();
    event.put("id", "audit-" + UUID.randomUUID().toString().substring(0, 8));
    event.put("type", eventType);
    event.put("actor", actor);
    event.put("ticketId", ticketId);
    event.put("timestamp", Instant.now().toString());
    event.put("payload", payload);
    auditLog.add(0, event);
    while (auditLog.size() > FEED_LIMIT) {
      auditLog.remove(auditLog.size() - 1);
    }
    persist();
  }

  @SuppressWarnings("unchecked")
  private List<Map<String, Object>> readMapList(Object value) {
    if (!(value instanceof List<?> list)) {
      return List.of();
    }

    List<Map<String, Object>> normalized = new ArrayList<>();
    for (Object item : list) {
      if (item instanceof Map<?, ?> map) {
        normalized.add(new LinkedHashMap<>((Map<String, Object>) map));
      }
    }
    return normalized;
  }

  private List<Map<String, Object>> sanitizeMapList(List<Map<String, Object>> items) {
    List<Map<String, Object>> sanitized = new ArrayList<>();
    for (Map<String, Object> item : items) {
      sanitized.add(scrubSensitive(item));
    }
    return sanitized;
  }

  private List<Map<String, Object>> sanitizeFeed(List<Map<String, Object>> items) {
    List<Map<String, Object>> sanitized = new ArrayList<>();
    for (Map<String, Object> item : items) {
      Map<String, Object> sanitizedItem = scrubSensitive(item);
      String runId = normalizeText(String.valueOf(sanitizedItem.getOrDefault("runId", "")), "");
      if (!runId.startsWith("wm-feed-run-")) {
        sanitizedItem.put("runId", newFeedRunId());
      }
      sanitized.add(sanitizedItem);
    }
    return sanitized;
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> scrubSensitive(Map<String, Object> source) {
    Map<String, Object> sanitized = new LinkedHashMap<>();
    for (Map.Entry<String, Object> entry : source.entrySet()) {
      String key = entry.getKey();
      if (isSensitiveKey(key)) {
        continue;
      }

      Object value = entry.getValue();
      if (value instanceof Map<?, ?> nestedMap) {
        sanitized.put(key, scrubSensitive((Map<String, Object>) nestedMap));
      } else if (value instanceof List<?> nestedList) {
        List<Object> sanitizedList = new ArrayList<>();
        for (Object item : nestedList) {
          if (item instanceof Map<?, ?> nestedItemMap) {
            sanitizedList.add(scrubSensitive((Map<String, Object>) nestedItemMap));
          } else {
            sanitizedList.add(item);
          }
        }
        sanitized.put(key, sanitizedList);
      } else {
        sanitized.put(key, value);
      }
    }
    return sanitized;
  }

  private boolean isSensitiveKey(String key) {
    String normalizedKey = normalizeText(key, "").toLowerCase();
    return normalizedKey.contains("token");
  }

  private String newFeedRunId() {
    return "wm-feed-run-" + UUID.randomUUID().toString().replace("-", "");
  }
}
