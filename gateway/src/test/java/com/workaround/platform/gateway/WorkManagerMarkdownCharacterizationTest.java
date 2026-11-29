package com.workaround.platform.gateway;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 전이·메타데이터·md 재작성·board 파싱 특성 테스트 — 임시 폴더 fixture 의 전후 파일을 비교한다. */
class WorkManagerMarkdownCharacterizationTest {
  private static final String BOM = "﻿";

  @TempDir
  Path root;

  private PlatformStore store;

  @BeforeEach
  void setUp() throws Exception {
    WorkManagerFixture.create(root);
    store = WorkManagerFixture.store(root);
  }

  private Path tickets() {
    return root.resolve("docs").resolve("tickets");
  }

  private static String lines(String... lines) {
    return String.join("\n", lines) + "\n";
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> map(Object value) {
    return (Map<String, Object>) value;
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> list(Object value) {
    return (List<Map<String, Object>>) value;
  }

  private static ResponseStatusException status(Runnable action) {
    return assertThrows(ResponseStatusException.class, action::run);
  }

  // ---- board 파싱 ----

  @Test
  void boardParsesColumnsAndTicketSections() {
    Map<String, Object> board = store.workManagerBoard();

    assertThat(board).containsEntry("source", "docs");
    List<Map<String, Object>> columns = list(board.get("columns"));
    assertThat(columns).extracting(c -> c.get("status"))
        .containsExactly("backlog", "started", "need_review", "finished");
    assertThat(columns).extracting(c -> c.get("label"))
        .containsExactly("Backlog", "Started", "Need Review", "Finished");
    assertThat(list(columns.get(0).get("tickets"))).extracting(t -> t.get("id"))
        .containsExactly("TKT-901", "TKT-902", "TKT-904");
    assertThat(list(columns.get(2).get("tickets"))).extracting(t -> t.get("id")).containsExactly("TKT-903");

    Map<String, Object> first = list(columns.get(0).get("tickets")).get(0);
    assertThat(first)
        .containsEntry("title", "첫 티켓")
        .containsEntry("priority", "P2")
        .containsEntry("targetVersion", "v0.9.7")
        .containsEntry("progressDecision", "진행 가능")
        .containsEntry("path", "docs/tickets/backlog/TKT-901-v0.9.7-first.md")
        .containsEntry("assignedWorker", "")
        .containsEntry("ownershipState", "queue-visible")
        .containsEntry("goal", "목표 본문")
        .containsEntry("questions", "없음")
        .containsEntry("dependencies", "");
  }

  @Test
  void boardExposesPriorityPolicyAndWorkerSummary() {
    Map<String, Object> board = store.workManagerBoard();
    assertThat(list(board.get("workerSummary"))).extracting(w -> w.get("status"))
        .containsExactly("idle", "reviewing");
    assertThat(map(board.get("priorityPolicy")).get("nextCandidates"))
        .isEqualTo(List.of("TKT-901 P2", "TKT-902 P3", "TKT-904 P3"));
    assertThat(map(board.get("persistence"))).containsEntry("mode", "file-backed")
        .containsEntry("filePath", "gateway/data/work-manager-store.json");
    assertThat(map(board.get("actions"))).containsEntry("movePreviewOnly", false);
  }

  @Test
  void boardFallsBackWhenBoardFileIsMissing() throws Exception {
    Files.delete(tickets().resolve("board.md"));
    Map<String, Object> board = store.workManagerBoard();

    assertThat(board).containsEntry("source", "fallback").containsEntry("reason", "board.md not found");
    List<Map<String, Object>> columns = list(board.get("columns"));
    assertThat(list(columns.get(1).get("tickets"))).extracting(t -> t.get("id")).containsExactly("TKT-018");
    assertThat(list(columns.get(2).get("tickets"))).extracting(t -> t.get("id"))
        .containsExactly("TKT-032", "TKT-033", "TKT-031", "TKT-034", "TKT-011");
    assertThat(map(board.get("actions"))).containsEntry("movePreviewOnly", true)
        .containsEntry("commandBridgeReady", false);
  }

  // ---- 전이 ----

  @Test
  void transitionBacklogToStartedMovesFileRewritesStatusAndBoardAndQueuesWorkerTicket() throws Exception {
    Map<String, Object> response = store.transitionWorkTicket(
        "TKT-901", new WorkManagerTransitionRequest("started", "go"), "work-manager");

    assertThat(tickets().resolve("backlog").resolve("TKT-901-v0.9.7-first.md")).doesNotExist();
    String moved = WorkManagerFixture.read(tickets().resolve("started").resolve("TKT-901-v0.9.7-first.md"));
    assertThat(moved).isEqualTo(BOM + WorkManagerFixture.ticketBody(
        "TKT-901", "첫 티켓", "started", "P2", "v0.9.7", "진행 가능"));

    String board = WorkManagerFixture.read(tickets().resolve("board.md"));
    assertThat(board).isEqualTo(BOM + lines(
        "# 티켓 보드",
        "",
        "## Backlog",
        "",
        "- `TKT-902` `P3` `v0.9.7` `v0.9.7 진행 시 가능` 둘째 티켓",
        "- `TKT-904` `P3` `v0.9.7` `보류` 막힌 티켓",
        "",
        "## Started",
        "",
        "- `TKT-901` `P2` `v0.9.7` `진행 가능` 첫 티켓",
        "",
        "## Need Review",
        "",
        "- `TKT-903` `P1` `v0.9.7` `진행 가능` 리뷰 티켓",
        "",
        "## Finished",
        "",
        "",
        "## 보드 규칙",
        "",
        "- 규칙 줄"));

    Map<String, Object> workerTicket = map(response.get("workerTicket"));
    assertThat(workerTicket).containsEntry("type", "job.work-manager.start-ticket")
        .containsEntry("status", "queued").containsEntry("targetNode", "ion2");
    assertThat((String) response.get("message"))
        .startsWith("TKT-901 moved to Started and worker ticket ")
        .endsWith(" was queued");
    PlatformTicket queued = store.ticket((String) workerTicket.get("id"));
    assertThat(queued.priority()).isEqualTo(1);
    assertThat(queued.serviceId()).isEqualTo("ion2-worker");
    assertThat(queued.payload())
        .containsEntry("ticketPath", "docs/tickets/started/TKT-901-v0.9.7-first.md")
        .containsEntry("fromStatus", "backlog")
        .containsEntry("targetStatus", "started")
        .containsEntry("requiresBridge", true)
        .containsEntry("note", "go");
    assertThat(list(map(response.get("board")).get("columns")).get(1).get("tickets").toString())
        .contains("TKT-901").contains("ion2-worker");
  }

  @Test
  void transitionNeedReviewToFinishedDoesNotQueueWorkerTicket() throws Exception {
    int before = store.tickets().size();
    Map<String, Object> response = store.transitionWorkTicket(
        "TKT-903", new WorkManagerTransitionRequest("finished", ""), "work-manager");

    assertThat(response.get("message")).isEqualTo("TKT-903 moved to Finished");
    assertThat(response.get("workerTicket")).isNull();
    assertThat(store.tickets()).hasSize(before);
    assertThat(tickets().resolve("finished").resolve("TKT-903-v0.9.7-review.md")).exists();
    assertThat(WorkManagerFixture.read(tickets().resolve("board.md")))
        .contains("## Finished\n\n- `TKT-903`");
  }

  @Test
  void transitionRejectsUnknownStatusSkippedStepSameStatusAndMissingTicket() {
    WorkManagerTransitionRequest finished = new WorkManagerTransitionRequest("finished", "");
    assertEquals(HttpStatus.BAD_REQUEST, status(() ->
        store.transitionWorkTicket("TKT-901", new WorkManagerTransitionRequest("bogus", ""), "a")).getStatusCode());
    assertEquals(HttpStatus.BAD_REQUEST, status(() ->
        store.transitionWorkTicket("TKT-901", null, "a")).getStatusCode());
    ResponseStatusException skipped = status(() -> store.transitionWorkTicket("TKT-901", finished, "a"));
    assertEquals(HttpStatus.CONFLICT, skipped.getStatusCode());
    assertThat(skipped.getReason()).isEqualTo("Transition not allowed: backlog -> finished");
    ResponseStatusException same = status(() ->
        store.transitionWorkTicket("TKT-901", new WorkManagerTransitionRequest("backlog", ""), "a"));
    assertThat(same.getReason()).isEqualTo("Ticket is already in backlog");
    assertEquals(HttpStatus.NOT_FOUND, status(() ->
        store.transitionWorkTicket("TKT-999", finished, "a")).getStatusCode());
  }

  @Test
  void startIsBlockedByProgressDecisionButVersionConditionPasses() throws Exception {
    ResponseStatusException blocked = status(() ->
        store.transitionWorkTicket("TKT-904", new WorkManagerTransitionRequest("started", ""), "a"));
    assertEquals(HttpStatus.CONFLICT, blocked.getStatusCode());
    assertThat(blocked.getReason()).isEqualTo("Ticket is blocked by progress decision: 보류");
    assertThat(tickets().resolve("backlog").resolve("TKT-904-v0.9.7-blocked.md")).exists();

    store.transitionWorkTicket("TKT-902", new WorkManagerTransitionRequest("started", ""), "a");
    assertThat(tickets().resolve("started").resolve("TKT-902-v0.9.7-second.md")).exists();
  }

  // ---- 메타데이터 / md 재작성 ----

  @Test
  void metadataUpdateRewritesValuesInsertsDependenciesSectionRenamesFileAndUpdatesBoardLine() throws Exception {
    Map<String, Object> response = store.updateWorkTicketMetadata(
        "TKT-901", new WorkManagerMetadataUpdateRequest("v0.9.8", "p1", "TKT-900"), "work-manager");

    assertThat(response.get("message")).isEqualTo("TKT-901 metadata was updated");
    assertThat(response.get("ticketPath")).isEqualTo("docs/tickets/backlog/TKT-901-v0.9.8-first.md");
    assertThat(tickets().resolve("backlog").resolve("TKT-901-v0.9.7-first.md")).doesNotExist();

    String updated = WorkManagerFixture.read(tickets().resolve("backlog").resolve("TKT-901-v0.9.8-first.md"));
    assertThat(updated).isEqualTo(BOM + lines(
        "# TKT-901 첫 티켓",
        "",
        "## 메타데이터",
        "",
        "- 상태: `backlog`",
        "- 우선순위: `P1`",
        "- 대상 버전: `v0.9.8`",
        "- 진행 판정: `진행 가능`",
        "",
        "## 목표",
        "",
        "목표 본문",
        "",
        "## 의존성",
        "",
        "TKT-900",
        "",
        "## 질문/결정 기록",
        "",
        "없음"));

    String board = WorkManagerFixture.read(tickets().resolve("board.md"));
    assertThat(board).contains("- `TKT-901` `P1` `v0.9.8` `진행 가능` 첫 티켓\n");
    assertThat(board).contains("- `TKT-902` `P3` `v0.9.7` `v0.9.7 진행 시 가능` 둘째 티켓\n");
    assertThat(board).startsWith(BOM + "# 티켓 보드\n\n## Backlog\n\n");
    assertThat(board).endsWith("## 보드 규칙\n\n- 규칙 줄\n");
  }

  @Test
  void metadataUpdateReplacesExistingSectionAndSyncsProgressDecisionWithVersion() throws Exception {
    store.updateWorkTicketMetadata("TKT-902",
        new WorkManagerMetadataUpdateRequest("v0.9.9", "P2", "첫 줄\n둘째 줄"), "a");
    Path renamed = tickets().resolve("backlog").resolve("TKT-902-v0.9.9-second.md");
    String once = WorkManagerFixture.read(renamed);
    assertThat(once).contains("- 진행 판정: `v0.9.9 진행 시 가능`")
        .contains("## 의존성\n\n첫 줄\n둘째 줄\n\n## 질문/결정 기록");
    assertThat(WorkManagerFixture.read(tickets().resolve("board.md")))
        .contains("- `TKT-902` `P2` `v0.9.9` `v0.9.9 진행 시 가능` 둘째 티켓\n");

    // 빈 값은 "현재 값 유지" — 섹션 내용이 지워지지 않는다.
    store.updateWorkTicketMetadata("TKT-902", new WorkManagerMetadataUpdateRequest(null, null, ""), "a");
    assertThat(WorkManagerFixture.read(renamed)).contains("## 의존성\n\n첫 줄\n둘째 줄\n\n## 질문/결정 기록");

    store.updateWorkTicketMetadata("TKT-902", new WorkManagerMetadataUpdateRequest(null, null, "새 내용"), "a");
    String twice = WorkManagerFixture.read(renamed);
    assertThat(twice).contains("## 의존성\n\n새 내용\n\n## 질문/결정 기록");
    assertThat(twice).doesNotContain("첫 줄");
    assertThat(twice.split("## 의존성", -1)).hasSize(2);
  }

  @Test
  void metadataUpdateWithoutChangesReportsUpToDateAndKeepsPath() throws Exception {
    Map<String, Object> response = store.updateWorkTicketMetadata(
        "TKT-903", new WorkManagerMetadataUpdateRequest(null, null, null), "a");
    assertThat(response.get("message")).isEqualTo("TKT-903 metadata is already up to date");
    assertThat(response.get("ticketPath")).isEqualTo("docs/tickets/need_review/TKT-903-v0.9.7-review.md");
    assertThat(tickets().resolve("need_review").resolve("TKT-903-v0.9.7-review.md")).exists();
  }

  @Test
  void metadataUpdateValidatesInputs() {
    assertEquals(HttpStatus.BAD_REQUEST, status(() -> store.updateWorkTicketMetadata(
        "TKT-901", new WorkManagerMetadataUpdateRequest(null, "P9", null), "a")).getStatusCode());
    assertEquals(HttpStatus.BAD_REQUEST, status(() -> store.updateWorkTicketMetadata(
        "TKT-901", new WorkManagerMetadataUpdateRequest("0.9", null, null), "a")).getStatusCode());
    assertEquals(HttpStatus.NOT_FOUND, status(() -> store.updateWorkTicketMetadata(
        "TKT-999", new WorkManagerMetadataUpdateRequest(null, null, null), "a")).getStatusCode());
    // infra·chore 는 허용
    store.updateWorkTicketMetadata("TKT-901", new WorkManagerMetadataUpdateRequest("infra", null, null), "a");
    assertThat(tickets().resolve("backlog").resolve("TKT-901-infra-first.md")).exists();
  }

  // ---- 명령 ----

  @Test
  void commandValidatesPresetTicketRequirementAndRelatedTicket() {
    assertEquals(HttpStatus.BAD_REQUEST, status(() -> store.runWorkManagerCommand(
        new WorkManagerCommandRequest("nope", "", ""), "a")).getStatusCode());
    assertEquals(HttpStatus.BAD_REQUEST, status(() -> store.runWorkManagerCommand(
        new WorkManagerCommandRequest("resume_worker", "", ""), "a")).getStatusCode());
    assertEquals(HttpStatus.NOT_FOUND, status(() -> store.runWorkManagerCommand(
        new WorkManagerCommandRequest("summarize_blockers", "", "TKT-999"), "a")).getStatusCode());
  }

  @Test
  void commandWithRelatedTicketQueuesWorkerTicketAndRecordsHistory() {
    Map<String, Object> response = store.runWorkManagerCommand(
        new WorkManagerCommandRequest("resume_worker", "memo", "TKT-901"), "work-manager");

    assertThat(response.get("message")).isEqualTo("Resume worker sync was queued");
    Map<String, Object> run = map(response.get("commandRun"));
    assertThat(run).containsEntry("action", "resume_worker").containsEntry("relatedTicketId", "TKT-901")
        .containsEntry("status", "queued").containsEntry("requestedBy", "work-manager");
    assertThat((String) run.get("id")).startsWith("wm-command-");
    PlatformTicket queued = store.ticket((String) run.get("workerTicketId"));
    assertThat(queued.type()).isEqualTo("job.work-manager.resume-worker");
    assertThat(queued.summary()).isEqualTo("Resume worker sync for TKT-901");
    assertThat(queued.payload()).containsEntry("relatedTicketId", "TKT-901").containsEntry("note", "memo");
    assertThat(list(map(response.get("board")).get("commandHistory"))).hasSize(1);
  }
}
