package com.workaround.platform.gateway;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * board.md 를 못 읽을 때 쓰는 하드코딩 보드(v0.2~0.4 시절 TKT-018/031~034).
 * 삭제 권고: 지금은 board.md 가 항상 있어 실제로 쓰이지 않는다 — 동작 변경이라 PO 판단 대기.
 */
final class FallbackBoard {
  private FallbackBoard() {}

  static Map<String, List<Map<String, Object>>> ticketsByStatus() {
    List<Map<String, Object>> backlog = List.of();

    List<Map<String, Object>> started = List.of(
        fallbackWorkTicket("TKT-018", "릴리스 후보 검증과 PR 수용 게이트", "P1", "v0.2.0", "started", "진행 가능"));

    List<Map<String, Object>> needReview = List.of(
        fallbackWorkTicket("TKT-032", "Work Manager 티켓 이동과 command 브리지", "P1", "v0.4.0", "need_review", "진행 가능"),
        fallbackWorkTicket("TKT-033", "command 비밀번호 게이트와 secret 해시 처리", "P1", "v0.4.0", "need_review", "진행 가능"),
        fallbackWorkTicket("TKT-031", "Work Manager 메뉴와 Jira 스타일 티켓 보드", "P1", "v0.4.0", "need_review", "진행 가능"),
        fallbackWorkTicket("TKT-034", "Work Manager 활동 로그와 사용자-AI 대화 피드", "P2", "v0.4.0", "need_review", "진행 가능"),
        fallbackWorkTicket("TKT-011", "엘리베이터 시뮬레이터 통합 프리뷰 연결", "P2", "v0.3.0", "need_review", "진행 가능"));

    Map<String, List<Map<String, Object>>> byStatus = new LinkedHashMap<>();
    byStatus.put("backlog", backlog);
    byStatus.put("started", started);
    byStatus.put("need_review", needReview);
    byStatus.put("finished", List.of());
    return byStatus;
  }

  private static Map<String, Object> fallbackWorkTicket(
      String id,
      String title,
      String priority,
      String targetVersion,
      String status,
      String progressDecision) {
    Map<String, Object> response = new LinkedHashMap<>();
    response.put("id", id);
    response.put("title", title);
    response.put("priority", priority);
    response.put("targetVersion", targetVersion);
    response.put("status", status);
    response.put("progressDecision", progressDecision);
    response.put("path", "");
    response.put("dependencies", "");
    response.put("prPreparationMemo", "");
    response.put("goal", "");
    response.put("workItems", "");
    response.put("scope", "");
    response.put("prerequisites", "");
    response.put("questions", "");
    response.put("reviewMemo", "");
    response.put("notes", "");
    response.put("deliverables", "");
    return response;
  }
}
