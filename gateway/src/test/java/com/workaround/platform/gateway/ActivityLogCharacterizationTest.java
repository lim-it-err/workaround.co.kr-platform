package com.workaround.platform.gateway;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** 활동 로그·감사·명령 기록의 저장·복원·비밀값 제거 특성 테스트. */
class ActivityLogCharacterizationTest {
  @TempDir
  Path root;

  @BeforeEach
  void setUp() throws Exception {
    WorkManagerFixture.create(root);
  }

  private Path storeFile() {
    return root.resolve("gateway").resolve("data").resolve("work-manager-store.json");
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> list(Object value) {
    return (List<Map<String, Object>>) value;
  }

  @Test
  void commandRunsArePersistedAndRestoredByNewStore() throws Exception {
    PlatformStore first = WorkManagerFixture.store(root);
    first.runWorkManagerCommand(new WorkManagerCommandRequest("summarize_blockers", "n1", ""), "work-manager");
    String json = WorkManagerFixture.read(storeFile());
    assertThat(json).contains("\"mode\" : \"file-backed\"")
        .contains("\"targetDatabase\" : \"embedded-h2\"")
        .contains("\"type\" : \"command_run\"")
        .contains("\"action\" : \"summarize_blockers\"");

    PlatformStore second = WorkManagerFixture.store(root);
    List<Map<String, Object>> history = list(second.workManagerBoard().get("commandHistory"));
    assertThat(history).hasSize(1);
    assertThat(history.get(0)).containsEntry("action", "summarize_blockers").containsEntry("note", "n1");
    Map<String, Object> persistence = (Map<String, Object>) second.workManagerBoard().get("persistence");
    assertThat(((Number) persistence.get("auditEventCount")).intValue()).isEqualTo(1);
    assertThat(persistence.get("lastAuditAt")).isNotEqualTo("");
  }

  @Test
  void commandHistoryAndFeedAreCappedAtTwelve() {
    PlatformStore store = WorkManagerFixture.store(root);
    for (int index = 0; index < 14; index++) {
      store.runWorkManagerCommand(new WorkManagerCommandRequest("summarize_blockers", "n" + index, ""), "a");
    }
    Map<String, Object> board = store.workManagerBoard();
    List<Map<String, Object>> history = list(board.get("commandHistory"));
    assertThat(history).hasSize(12);
    assertThat(history.get(0)).containsEntry("note", "n13");
    @SuppressWarnings("unchecked")
    Map<String, Object> persistence = (Map<String, Object>) board.get("persistence");
    assertThat(((Number) persistence.get("auditEventCount")).intValue()).isEqualTo(14);
  }

  @Test
  void feedIsNewestFirstLimitedToTwentyAndMergesSeedItems() {
    PlatformStore store = WorkManagerFixture.store(root);
    store.runWorkManagerCommand(new WorkManagerCommandRequest("summarize_blockers", "x", ""), "a");
    List<Map<String, Object>> feed = list(store.workManagerBoard().get("activityFeed"));
    assertThat(feed).hasSize(6);
    assertThat(feed.get(0)).containsEntry("type", "command").containsEntry("title", "Summarize blockers");
    assertThat(feed).extracting(item -> item.get("id")).contains("feed-001", "feed-005");
    assertThat(feed.stream().filter(i -> "feed-004".equals(i.get("id"))).findFirst().orElseThrow())
        .containsEntry("title", "TKT-031 구현 검토 대기");
  }

  @Test
  void loadScrubsTokenKeysAndForeignRunIdsAndRewritesFile() throws Exception {
    WorkManagerFixture.write(storeFile(), "{\"commandHistory\":[],"
        + "\"activityFeed\":[{\"id\":\"f1\",\"type\":\"auth\",\"actor\":\"x\",\"title\":\"t\",\"summary\":\"s\","
        + "\"timestamp\":\"2026-01-01T00:00:00Z\",\"runId\":\"leaked-session\",\"relatedTickets\":[],\"authToken\":\"secret-one\"}],"
        + "\"auditLog\":[{\"id\":\"a1\",\"type\":\"auth\",\"payload\":{\"sessionToken\":\"secret-two\",\"ok\":1}}]}");

    PlatformStore store = WorkManagerFixture.store(root);

    String rewritten = Files.readString(storeFile());
    assertThat(rewritten).doesNotContain("secret-one").doesNotContain("secret-two").doesNotContain("leaked-session");
    assertThat(rewritten).contains("wm-feed-run-").contains("\"ok\" : 1");
    Map<String, Object> f1 = list(store.workManagerBoard().get("activityFeed")).stream()
        .filter(item -> "f1".equals(item.get("id"))).findFirst().orElseThrow();
    assertThat((String) f1.get("runId")).startsWith("wm-feed-run-");
    assertThat(f1).doesNotContainKey("authToken");
  }

  @Test
  void corruptStoreFileIsIgnored() throws Exception {
    WorkManagerFixture.write(storeFile(), "{not json");
    PlatformStore store = WorkManagerFixture.store(root);
    assertThat(list(store.workManagerBoard().get("commandHistory"))).isEmpty();
  }
}
