문서 상태: 작성완료

# TKT-252 `[BE]` 게이트웨이 한 파일(2,443줄)을 책임별 클래스로 나누기 — 특성 테스트 먼저

- 상태: finished · **P2 · v0.9.7** · 담당: dev 서브에이전트(Sonnet). 병렬 가능(파일이 `gateway/` 만).
- 근거: PO 「종합적으로 리팩토링까지」. `gateway/src/main/java/com/workaround/platform/gateway/PlatformGatewayApplication.java` 한 파일에 컨트롤러·저장소·인증·티켓 큐·헬스·board.md 파싱/재작성·활동 로그·record 가 다 들어 있다. 테스트는 2개 파일(344줄)로 auth·lockout·command queue·헬스 일부만 덮는다.
- PM 감사 책임 지도(행 번호 v0.9.6 기준): 54–283 `PlatformApiController`(비밀값 검증 111–126, X-Forwarded-For 257–282) · 285–433 `PlatformStore` 필드·생성자 4개·하드코딩 서비스 목록(380–428) · 438–509 상태 JSON 저장 + 2078–2146 정리 · 511–545 서비스 프록시 · 547–628 티켓 큐 + 시드 2256–2296 · 630–696·2013–2060 Work Manager 인증 · 698–902 전이·메타·명령 · 904–1005·2224–2255 헬스/런타임 · 1007–1182 board/티켓 md 파싱 · 1183–1690 md 재작성 · 1692–1996 활동·감사·명령 기록 · 2151–2223 하드코딩 폴백 보드 · 2305–2443 record.

## scope
- `gateway/src/main/java/com/workaround/platform/gateway/**`, `gateway/src/test/**`. 같은 패키지 안에서 파일을 나눈다(하위 패키지 선택 가능). `application.yml`·API 경로·JSON 모양·환경변수 이름 **변경 금지**.

## 완료 조건
- [x] 1. **특성 테스트 먼저(리팩토링 전 커밋 가능한 상태로 그린)**: 티켓 큐 수명(create→claim→complete/fail/waiting_llm), `proxyService`(목 서버), `runtimeSnapshot`, 전이·메타데이터 갱신, md 재작성(티켓 메타 바꾸기·섹션 추가·board.md 재생성 — 임시 폴더 fixture 로 전후 파일 내용 비교). 각 영역 최소 3개.
- [x] 2. 분리: 최소 `TicketQueue`, `WorkManagerAuth`, `BoardMarkdownRepository`(파싱+재작성), `HealthService`, `ServiceRegistry`, `ServiceProxy`, `ActivityLog`, record 들은 각자 파일. `PlatformGatewayApplication.java` 는 main + 빈 구성만(목표 150줄 이하). 컨트롤러는 `PlatformApiController.java`.
- [x] 3. 1번 테스트가 **코드 수정 없이** 분리 후에도 그린(테스트 파일은 import 경로만 바뀔 수 있음). 기존 2개 테스트도 그린.
- [x] 4. `cd gateway && mvn -q test` · `mvn -q package` 통과. jar 로 기동해 `curl /api/health`·`/api/services`(있다면) 응답이 리팩토링 전 jar 응답과 같다(타임스탬프 등 가변 필드 제외 diff 결과 첨부).
- [x] 5. 생성자 4개(텔레스코핑)는 하나 + 테스트용 팩토리로 정리 가능 — 공개 동작 불변.

## 구현 메모
- 하드코딩 폴백 보드(2151–2223, TKT-018/031–034 v0.2–0.4)는 board.md 가 없을 때 쓰인다. **지우지 말고** 별도 클래스로 옮긴 뒤 구현 내역에 「삭제 권고」만 남긴다(동작 변경은 PO 판단).
- 쓸 때 BOM 붙이는 부분(1354, PowerShell 시절 유산)도 동작 유지 + 「제거 권고」 한 줄.

## 질문/에스컬레이션
- (없음)

## 구현 내역

**순서**: 특성 테스트 38개를 먼저 작성해 기존 코드에서 그린(50/50) 확인 → 분리 → 같은 테스트를 **한 줄도 안 고치고** 그린(50/50). 분리 전 jar 는 `/private/tmp/.../scratchpad/base/before.jar` 로 떠 두고, 응답은 board 를 복사한 임시 폴더에서 `--server.port=18080` 으로 비교했다.

**새 구조** (`gateway/src/main/java/com/workaround/platform/gateway/`, 줄 수)
- `PlatformGatewayApplication` 12 — main 만. 빈 구성은 컨트롤러 생성자 `@Value` 주입 그대로(별도 @Configuration 은 만들지 않음).
- `PlatformApiController` 224 — 매핑 + API 키 검사. `ClientAddressResolver` 42(X-Forwarded-For), `ProductionSecrets` 26(운영 기본값 거부). `validateProductionSecrets` 정적 메서드는 테스트가 부르므로 위임으로 남김.
- `PlatformStore` 143 — 파사드(조립 + 위임). 기존 테스트가 이 API 를 쓰므로 유지. 생성자 4개 → 2개(정규 8인자 + 테스트용 7인자 Path).
- `ServiceRegistry` 59 · `ServiceProxy` 57 · `HealthService` 174(health+runtime) · `TicketQueue` 151(시드 포함) · `WorkManagerAuth` 162 · `ActivityLog` 347(피드·명령기록·감사·JSON 저장/복원/token 제거) · `BoardMarkdownRepository` 626(board/티켓 md 파싱+재작성) · `WorkManagerService` 515(전이·메타·명령 정책 + 보드 응답 조립) · `FallbackBoard` 62 · `Text` 20.
- record 14개는 각자 파일(3~37줄).

**동작 불변 확인**: 메서드 본문은 원본 줄을 기계적으로 옮겼다(이름 접두 정리 외). 세 군데 반복되던 "## Backlog/Started/Need Review/Finished" 헤더 if-체인만 `sectionStatusOf` 로 합침(동일 동작). 락: 예전엔 PlatformStore 하나가 전부 잠갔는데 이제 TicketQueue·WorkManagerAuth·ActivityLog·WorkManagerService 가 각자 잠근다. 호출 방향이 service→queue/log, auth→log 한쪽뿐이라 교착은 없다(순환 호출 없음).

**삭제 권고(동작 변경이라 PO 판단, 이번엔 안 지움)**
- `FallbackBoard` — board.md 가 항상 있는 지금은 쓰이지 않는 v0.2~0.4 하드코딩 보드(TKT-018/031~034).
- `BoardMarkdownRepository.writeUtf8BomDocument` 의 BOM 쓰기 — PowerShell 시절 유산. 제거 권고(동작 유지).

**부수 정리**: 원본에서 선언만 있고 쓰이지 않던 상수 `TICKET_FILE_ID_PATTERN`·`TICKET_FIELD_STATUS` 와, 아무도 안 쓰던 생성자 2개(PlatformStore 6인자·advisor 7인자, 컨트롤러 private 보조 생성자)를 지웠다.

**공유 파일**: 없음(`gateway/` 와 이 티켓·board.md 의 TKT-252 줄만).

**확신이 없는 점**
- `BoardMarkdownRepository`(626)·`WorkManagerService`(515)는 아직 큰 편이다. 티켓의 최소 목록은 채웠지만 더 쪼갤지(예: 티켓 md 와 board md 분리)는 PM 판단.
- 락 분할로 같은 순간 `transitionWorkTicket` 중에 다른 스레드의 `claimTicket` 이 끼어들 수 있게 됐다(예전엔 직렬). 서로 다른 데이터라 문제는 없다고 본다.
- 분리 전후 응답의 JSON **키 순서**가 `Map.of` 를 쓰는 부분(`/api/health` tickets, `/api/runtime` routingRules·payload, board workerSummary)에서 실행마다 다르다 — 원본도 JVM 마다 달랐던 부분이라 의미 차이는 아니다(아래 검증).

## 검증

- 게이트 JDK: Corretto 21(`java_home -v 21`, pom `java.version=21`).
- 특성 테스트(리팩토링 전 코드에서 그린 확인 후 분리): 신규 38개 — `TicketQueueCharacterizationTest` 9 · `ServiceProxyCharacterizationTest` 6 · `RuntimeHealthCharacterizationTest` 5 · `WorkManagerMarkdownCharacterizationTest` 13(board 파싱 3·전이 4·메타/md 재작성 4·명령 2) · `ActivityLogCharacterizationTest` 5. fixture `WorkManagerFixture`. 기존 12개(`PlatformStoreWorkManagerTest` 11 · `PlatformGatewayAdvisorTest` 1)는 수정 없음.
- 분리 후 `cd gateway && mvn -q -o test`: **50 tests, 0 failures, 0 errors**(테스트 파일 변경 없음 — import 도 그대로). `mvn -q -o package`: 성공, jar 22.3MB.
- jar 비교(분리 전 jar vs 분리 후 jar, 같은 board 사본 폴더, 포트 18080): `/api/services`·`/api/tickets`·`/api/tickets/TKT-BOOT-001`·`/api/services/nope/x`(404)·POST `/api/tickets`·키 없는 claim(401)·잘못된 비밀번호 auth(401) 는 타임스탬프/UUID 제외 **바이트 동일**. `/api/health`·`/api/runtime`·`/api/work-manager/board` 는 값 동일, 키 순서만 `Map.of` 위치에서 다름(구조 비교 스크립트 출력: health `/tickets`, runtime `/routingRules[0..2]`·`/ticketCreateExample/payload`, board `/workerSummary[0..1]` 의 KEYS 순서뿐, VAL/LEN/TYPE 차이 0).
- 컨테이너 변경 없음 → compose 기동 불필요. UI 변경 없음 → 375/1440 실렌더 해당 없음.

## 리뷰 기록
- r1 **통과 → finished** (PM, 2026-11-29) — `docs/reviews/REV-TKT-252-r1.md`.
- (PM 판정 대기)
