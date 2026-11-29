package com.workaround.platform.gateway;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** 특성 테스트용 임시 저장소 fixture — docs/tickets 보드와 티켓 md 를 만든다. */
final class WorkManagerFixture {
  static final String PASSWORD_SHA256 = "ee918019bd5b90917c7aadc92189b286b2dbc45566e14f2da6cf95b7ec849481";

  static final String BOARD = String.join("\n",
      "# 티켓 보드",
      "",
      "## Backlog",
      "",
      "- `TKT-901` `P2` `v0.9.7` `진행 가능` 첫 티켓",
      "- `TKT-902` `P3` `v0.9.7` `v0.9.7 진행 시 가능` 둘째 티켓",
      "- `TKT-904` `P3` `v0.9.7` `보류` 막힌 티켓",
      "",
      "## Started",
      "",
      "## Need Review",
      "",
      "- `TKT-903` `P1` `v0.9.7` `진행 가능` 리뷰 티켓",
      "",
      "## Finished",
      "",
      "## 보드 규칙",
      "",
      "- 규칙 줄",
      "");

  private WorkManagerFixture() {}

  static String ticketBody(String id, String title, String status, String priority, String version, String decision) {
    return String.join("\n",
        "# " + id + " " + title,
        "",
        "## 메타데이터",
        "",
        "- 상태: `" + status + "`",
        "- 우선순위: `" + priority + "`",
        "- 대상 버전: `" + version + "`",
        "- 진행 판정: `" + decision + "`",
        "",
        "## 목표",
        "",
        "목표 본문",
        "",
        "## 질문/결정 기록",
        "",
        "없음",
        "");
  }

  /** root 아래에 board.md 와 티켓 4건(backlog 3·need_review 1)을 만든다. */
  static void create(Path root) throws IOException {
    Path tickets = root.resolve("docs").resolve("tickets");
    write(tickets.resolve("board.md"), BOARD);
    write(tickets.resolve("backlog").resolve("TKT-901-v0.9.7-first.md"),
        ticketBody("TKT-901", "첫 티켓", "backlog", "P2", "v0.9.7", "진행 가능"));
    write(tickets.resolve("backlog").resolve("TKT-902-v0.9.7-second.md"),
        ticketBody("TKT-902", "둘째 티켓", "backlog", "P3", "v0.9.7", "v0.9.7 진행 시 가능"));
    write(tickets.resolve("backlog").resolve("TKT-904-v0.9.7-blocked.md"),
        ticketBody("TKT-904", "막힌 티켓", "backlog", "P3", "v0.9.7", "보류"));
    write(tickets.resolve("need_review").resolve("TKT-903-v0.9.7-review.md"),
        ticketBody("TKT-903", "리뷰 티켓", "need_review", "P1", "v0.9.7", "진행 가능"));
  }

  static void write(Path path, String content) throws IOException {
    Files.createDirectories(path.getParent());
    Files.writeString(path, content, StandardCharsets.UTF_8);
  }

  static String read(Path path) throws IOException {
    return Files.readString(path, StandardCharsets.UTF_8);
  }

  static PlatformStore store(Path root) {
    return new PlatformStore(
        "http://localhost:8003", "http://localhost:8002", PASSWORD_SHA256, 30, 5, 5, root);
  }
}
