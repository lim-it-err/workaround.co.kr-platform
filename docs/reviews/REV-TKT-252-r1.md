# REV-TKT-252-r1 — 게이트웨이 책임별 분리

- 판정: **통과** (블로커 0) · PM · 2026-11-29 · 구현 dev-sonnet

## PM 직접 실행
- `cd gateway && JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn -q -o test` → surefire 합계 **50 tests / 0 fail / 0 error** (신규 특성 38 + 기존 12, 기존 테스트 파일 수정 없음).
- `PlatformGatewayApplication.java` 2,443 → 12줄. 최대 파일 `BoardMarkdownRepository` 626줄, `WorkManagerService` 515줄.
- 락: 원본 `synchronized` 18곳 → 분리 후 18곳(ActivityLog 7 · TicketQueue 5 · WorkManagerAuth 3 · WorkManagerService 3). 상태 파일 쓰기(`persist`)는 `ActivityLog` 한 곳·자기 락 안 — 파일 쓰기 경합 없음. 호출 방향 WorkManagerService → (Auth·Queue·Log) 단방향이라 교착 경로 없음.
- 전후 jar 응답 비교(구현자 수행, 18080): 가변 필드 외 바이트 동일, `Map.of` 키 순서 차이만 — 원본도 실행마다 달라지는 순서라 회귀 아님.

## 지적
- [제안] `BoardMarkdownRepository`(626) 를 티켓 md / board md 로 한 번 더 나누면 읽기 쉬움 — 다음 버전 후보.
- [제안] 동시성 테스트 없음 — 전이 중 claim 같은 교차 호출은 서로 다른 데이터라 문제 없다고 판단, 다만 테스트로 고정하면 좋다.
- [제안] `FallbackBoard`(v0.2–0.4 하드코딩 보드)·UTF-8 BOM 쓰기 — 동작 유지됨, 삭제는 PO 판단(PO 보고 [PM 의문]에 올림).
