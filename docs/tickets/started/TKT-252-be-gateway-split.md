문서 상태: 작성완료

# TKT-252 `[BE]` 게이트웨이 한 파일(2,443줄)을 책임별 클래스로 나누기 — 특성 테스트 먼저

- 상태: started · **P2 · v0.9.7** · 담당: dev 서브에이전트(Sonnet). 병렬 가능(파일이 `gateway/` 만).
- 근거: PO 「종합적으로 리팩토링까지」. `gateway/src/main/java/com/workaround/platform/gateway/PlatformGatewayApplication.java` 한 파일에 컨트롤러·저장소·인증·티켓 큐·헬스·board.md 파싱/재작성·활동 로그·record 가 다 들어 있다. 테스트는 2개 파일(344줄)로 auth·lockout·command queue·헬스 일부만 덮는다.
- PM 감사 책임 지도(행 번호 v0.9.6 기준): 54–283 `PlatformApiController`(비밀값 검증 111–126, X-Forwarded-For 257–282) · 285–433 `PlatformStore` 필드·생성자 4개·하드코딩 서비스 목록(380–428) · 438–509 상태 JSON 저장 + 2078–2146 정리 · 511–545 서비스 프록시 · 547–628 티켓 큐 + 시드 2256–2296 · 630–696·2013–2060 Work Manager 인증 · 698–902 전이·메타·명령 · 904–1005·2224–2255 헬스/런타임 · 1007–1182 board/티켓 md 파싱 · 1183–1690 md 재작성 · 1692–1996 활동·감사·명령 기록 · 2151–2223 하드코딩 폴백 보드 · 2305–2443 record.

## scope
- `gateway/src/main/java/com/workaround/platform/gateway/**`, `gateway/src/test/**`. 같은 패키지 안에서 파일을 나눈다(하위 패키지 선택 가능). `application.yml`·API 경로·JSON 모양·환경변수 이름 **변경 금지**.

## 완료 조건
- [ ] 1. **특성 테스트 먼저(리팩토링 전 커밋 가능한 상태로 그린)**: 티켓 큐 수명(create→claim→complete/fail/waiting_llm), `proxyService`(목 서버), `runtimeSnapshot`, 전이·메타데이터 갱신, md 재작성(티켓 메타 바꾸기·섹션 추가·board.md 재생성 — 임시 폴더 fixture 로 전후 파일 내용 비교). 각 영역 최소 3개.
- [ ] 2. 분리: 최소 `TicketQueue`, `WorkManagerAuth`, `BoardMarkdownRepository`(파싱+재작성), `HealthService`, `ServiceRegistry`, `ServiceProxy`, `ActivityLog`, record 들은 각자 파일. `PlatformGatewayApplication.java` 는 main + 빈 구성만(목표 150줄 이하). 컨트롤러는 `PlatformApiController.java`.
- [ ] 3. 1번 테스트가 **코드 수정 없이** 분리 후에도 그린(테스트 파일은 import 경로만 바뀔 수 있음). 기존 2개 테스트도 그린.
- [ ] 4. `cd gateway && mvn -q test` · `mvn -q package` 통과. jar 로 기동해 `curl /api/health`·`/api/services`(있다면) 응답이 리팩토링 전 jar 응답과 같다(타임스탬프 등 가변 필드 제외 diff 결과 첨부).
- [ ] 5. 생성자 4개(텔레스코핑)는 하나 + 테스트용 팩토리로 정리 가능 — 공개 동작 불변.

## 구현 메모
- 하드코딩 폴백 보드(2151–2223, TKT-018/031–034 v0.2–0.4)는 board.md 가 없을 때 쓰인다. **지우지 말고** 별도 클래스로 옮긴 뒤 구현 내역에 「삭제 권고」만 남긴다(동작 변경은 PO 판단).
- 쓸 때 BOM 붙이는 부분(1354, PowerShell 시절 유산)도 동작 유지 + 「제거 권고」 한 줄.

## 질문/에스컬레이션
- (없음)

## 구현 내역
-

## 리뷰 기록
-
