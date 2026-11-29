# REV-TKT-254-r1 — 하드코딩 폴백 보드 삭제

- 판정: **통과** (블로커 0 · 중요 0 · 제안 0) · 2026-11-29 · PM
- PM 직접 게이트: `cd gateway && JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn -q -o test` → surefire 합계 50 / 실패 0. `grep -rn FallbackBoard gateway/src` → 0건.
- 확인: `WorkManagerService.java:54-61` 이 4개 상태를 빈 목록으로 채워 같은 `boardResponse` 로 넘긴다 — `source`·`reason`·`movePreviewOnly`·컬럼 순서 그대로, 티켓만 비었다. 테스트는 `boardFallsBackWhenBoardFileIsMissing` 한 개만 새 동작으로 바뀌었다(scope 준수).
- 실화면: board.md 가 있는 정상 경로는 바뀌지 않아 화면 영향 없음. 폴백 경로는 이제 옛 티켓 대신 빈 컬럼 4개.
