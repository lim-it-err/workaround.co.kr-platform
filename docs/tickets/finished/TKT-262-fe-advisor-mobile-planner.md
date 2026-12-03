문서 상태: 작성완료

# TKT-262 `[FE]` Advisor 모바일 — 코딩 미션 「PC에서 열기」 · 기획자 에디션 우선

- 상태: finished · **P2 · v1.0.2** · 담당: dev 서브에이전트(Sonnet).
- 근거: D-047, PO 2026-12-03 「모바일 버전에서는 코딩 말고 기획자나 그런 에디션만 보여주게 하자」「피씨에서 열기로 숨겨져」.

## 배경
미션의 에디션은 `modes` 배열: `developer`(코딩), `plannerMeeting`(기획자·회의), `plannerReview`(기획자·검토). 현재 developer 전용 42개, 기획자 에디션 포함 3개(`sampleContent.js`·`inflightContent.js`).

## scope
- `services/advisor/frontend/src/**` (미션 목록·카드·미션 페이지·모드 선택 관련 파일, 새 composable 1개 허용), 해당 vitest·playwright 테스트. 데이터 파일(`modules/missions/data/*`)의 콘텐츠는 바꾸지 않는다.

## 완료 조건
- [x] 1. 「모바일」 판정은 `matchMedia('(max-width: 767px)')` 하나로(composable, 창 크기 변경 반영). 메인 사이트와 같은 768px 경계.
- [x] 2. 모바일에서 **developer 전용** 미션(코딩만 있는 것)은 목록·검색·코스 안 미션 목록에 그대로 보이되 흐리게(불투명도 낮춤) + 오른쪽 「PC에서 열기」 한 줄. 누르면 미션으로 들어가지 않고(링크 비활성, `aria-disabled="true"`) 「이 미션은 코드를 직접 고치는 실습이라 PC에서 열 수 있습니다」 안내만.
- [x] 3. 모바일에서 기획자 에디션이 있는 미션은 기획자 모드(`plannerMeeting` 우선, 없으면 `plannerReview`)로 바로 열고, 개발자 모드로 바꾸는 선택지는 숨긴다.
- [x] 4. 「오늘」 루틴이 모바일에서 developer 전용 미션을 고르면 그 칸도 같은 「PC에서 열기」 처리(또는 기획자 에디션/코딩 아닌 항목이 있으면 그것을 우선 — 구현이 단순한 쪽, 구현 메모에 어느 쪽인지 적기).
- [x] 5. PC(768px 이상)는 지금과 완전히 같다.
- [x] 6. 직접 URL 로 developer 전용 미션에 들어오면(모바일) 미션 본문 대신 같은 안내 + 「목록으로」.
- [x] 7. 테스트: vitest(모드 판정·미션 분류 함수), playwright 375px(코딩 미션 흐림·「PC에서 열기」·클릭해도 이동 없음, 기획자 미션은 기획자 모드로 열림) + 1440px 회귀.
- [x] 8. 게이트(services/advisor/frontend 에서): `npx vitest run`, `npx playwright test`, `npx vite build --base=/workaround.co.kr-platform/advisor/` 숫자 보고. 루트 `npm --prefix frontend run e2e:all` 실패 0(Advisor 가 dist 에 합쳐짐). playwright 뒤 `git checkout -- docs/tickets/captures/TKT-243 docs/tickets/captures/TKT-246`.

## 질문/에스컬레이션

- **[반박] 메인 e2e `VoyageAdvisorTransfer.e2e.mjs`(375px)가 red** — 항목 8의 `e2e:all` 실패 0 을 못 채웠다. 이 테스트는 여행 → 비엔나 코스 → `v1900-f-belvedere-route`(코딩 전용) 왕복을 375 에서 검증하는데, 신규 동작상 모바일에서는 그 미션이 열리지 않는다. 파일이 scope 밖(`frontend/src/components/`)이라 손대지 않았다. 사용성 문제도 있다: 여행 화면의 「이걸로 미션 만들기」 환승이 모바일에서는 막다른 길이 된다(코스 목록까지만 가고 미션은 PC 안내). 대안 A: 테스트 375 케이스를 코스 화면에서 「PC에서 열기」 확인까지로 줄이고 왕복은 1440 만 검증. 대안 B: 모바일 안내 화면(`pc-only-page`)에도 「이 미션의 정류장 ←」 링크를 남긴다(MissionPage 에 이미 있는 `voyageStopHref`) — 이 경우 테스트도 안내 화면에서 그 링크를 누르는 흐름으로 수정. PM 판단 요청.
- **[구체화 질문] 「코딩 전용」의 기준** — 지금 구현은 `modes` 에 기획자 모드가 없으면 전부 코딩 전용(티켓 문구 그대로)이라, 코드를 쓰지 않는 코드 판독·설계 리뷰·배역극 미션(modes 가 developer 뿐)도 모바일에서 「PC에서 열기」가 된다. 코드 없는 미션은 모바일에서 열어도 되지 않는가? 열려면 `isDeveloperOnly` 한 곳(`store/mobileEdition.js`)에 `missionType` 조건 하나만 추가하면 된다. 확정 전까지는 티켓대로 둔다.

## 구현 내역

- 새 composable `services/advisor/frontend/src/modules/missions/store/mobileEdition.js` — `useIsMobile()`(`matchMedia('(max-width: 767px)')` 하나, change 이벤트 반영, scope 해제 시 리스너 제거) + 순수 함수 `hasPlannerEdition`·`isDeveloperOnly`·`plannerModeFor`·`isSlotPcOnly` + 문구 상수(`PC에서 열기`, 안내문).
- 분류 기준은 `mission.modes` 에 `plannerMeeting`/`plannerReview` 가 있는지(목록용 요약 미션에도 modes 가 있어 하이드레이션 전후가 같다). 모르는 미션(undefined)은 막지 않는다 — 단, 코스 시간표의 코딩 항목은 본문 미등록이면 코딩 전용으로 본다.
- `LearnPage.vue`: 모바일에서 코딩 전용 미션 행은 `<router-link>` 대신 `div[role=link][aria-disabled=true][data-pc-only]`. 제목·맥락만 흐리게(불투명도 .55), 오른쪽 「PC에서 열기」 한 줄, 누르면(터치·Enter·Space) 안내문 토글. 이동 없음.
- `CourseDetailPage.vue`: 코스 시간표의 코딩 미션 행 동일 처리(게임·시뮬은 그대로 링크).
- `MissionPage.vue`: 모바일 + 기획자 에디션 → 처음부터 `plannerMeeting`(없으면 `plannerReview`) 모드, 개발자 버튼 숨김(남는 기획자 모드가 2개면 둘 사이 선택만 남고, 1개면 선택창 자체 없음). 창이 좁아지면 개발자 모드에서 기획자 모드로 전환(watch). 모바일 + 코딩 전용 직접 URL → 본문 대신 제목 + 안내 + 「목록으로」(`data-pc-only-mission`).
- `TodayPage.vue` (항목 4): **선택한 쪽 = 「PC에서 열기」 처리 + 히어로 추천은 열 수 있는 칸 우선.** 슬롯의 `missionId` 가 코딩 전용이면 전체 보기 행을 같은 PC 처리하고(읽었어요 버튼도 숨김), 맨 위 「오늘의 다음 한 걸음」은 현재 시간대 칸이 막혔으면 안 끝난 열 수 있는 칸으로 넘긴다. 루틴 생성기(`dailyRoutine.js`)는 건드리지 않았다(요일·시드 로직 변경 위험 회피).
- 기존 e2e 조정(신규 동작과 충돌, 같은 scope): `budapest-baths-course.spec.ts`(375 에서 coding 배지 3 → pc-only 3), `course-container.spec.ts`(코딩 진입은 768 폭, 게임 복귀는 375 로 전환), `platform-frame.spec.ts`(코드·제출 구간은 768+ 만), `lab-result-card.spec.ts`·`mission-code-transfer.spec.ts`(375 캡처 케이스는 skip — 코딩 미션을 375 에서 열 수 없음). **375 에서 코딩 미션 화면을 보는 회귀 커버리지는 이만큼 줄었다.**
- 공유 파일 없음. 데이터 파일 무수정.

## 검증

- vitest: `npx vitest run` → 23 files, **156 passed** (신규 `mobileEdition.spec.js` 9개 포함).
- playwright(`services/advisor/frontend`): `npx playwright test` → **81 passed, 2 skipped, 0 failed**(최종 실행; 신규 `e2e/mobile-planner-edition.spec.ts` 7개 = 375 목록 흐림·PC에서 열기·클릭 시 URL 불변 / 기획자 미션 링크 / 기획자 모드 직행·개발자 버튼 0 / 직접 URL 안내+목록으로 / 코스 안 코딩 / 767→768 경계 / 1440 회귀). 중간에 `core-flows.spec.ts:89 프로젝트 여정` 이 1회 실패했으나 단독·파일 단위·전체 재실행 3회 모두 통과 — 원인 미확인(기존 타이밍 의심, 내 변경과 무관해 보임). skip 2개는 위 375 캡처.
- build: `npx vite build --base=/workaround.co.kr-platform/advisor/` ✓ (1.1s).
- 루트 `npm --prefix frontend run e2e:all` → 합계 **158 pass / 20 skip / 1 fail**. 실패 1 = `VoyageAdvisorTransfer.e2e.mjs`(375px) — 위 [반박] 참조(scope 밖·미수정). **게이트 red 이므로 PM 판단 대기.**
- `git diff --check` 통과. playwright 뒤 `git checkout -- docs/tickets/captures/TKT-243 docs/tickets/captures/TKT-246` 실행(캡처 변경 0 확인).
- 실렌더: 375·1440 × 다크/라이트로 /learn(미션 필터) 확인, 375 다크로 `/missions/s4-ktx-01`·`/missions/s4-saber-01` 확인. 가로 overflow 0, 영어 간판 0. 375 목록 첫 행 텍스트 = 「미션 · 시작 전 / 와인 추천기의 뒤엉킨 책임 풀어내기 / 🍷 와인 · 리팩토링 / PC에서 열기」, 안내 행 = 「이 미션은 코드를 직접 고치는 실습이라 PC에서 열 수 있습니다」(한 줄). 1440 은 기존과 같은 「1시간 30분 / 코드 작성 / →」. 캡처 파일은 세션 임시 폴더라 커밋하지 않았다.
- 확신이 없는 점: ① 안내문 하나가 375 에서 22자 정도라 한 줄에 들어가지만 글자 크기에 따라 줄바꿈될 수 있다. ② 「오늘」 화면은 요일 의존이라 e2e 없이 순수 함수 단위 테스트(`isSlotPcOnly`)만 있다 — 실렌더도 보지 못했다. ③ 목록 행 전체가 흐리지 않고 제목·맥락만 흐리다(「PC에서 열기」·안내문을 또렷하게 두려고).

## r2 보완 (PM 판정 반영)

- 결정(PM): 「코딩 전용」 기준은 그대로 — 기획자 모드가 없으면 코드 판독·설계 리뷰도 지금은 개발자 화면(코드 도구)으로 열리므로 모바일에서는 PC 전용.
- [반박] B 채택: PC 전용 안내에서 정류장으로 돌아간다. `store/mobileEdition.js` 에 `VOYAGE_STOPS`·`VOYAGE_BACK_LABEL`(「이 미션의 정류장으로 ←」) 이동·공유. `MissionPage.vue` 안내 화면: 정류장과 이어진 미션이면 그 링크(`data-voyage-back`) + 「목록으로」, 아니면 「목록으로」만. `CourseDetailPage.vue`: 모바일에서 코스 시간표의 코딩 행을 누르면 나오는 안내에도 같은 링크(이어진 미션만). 링크는 base 가 `/advisor/` 일 때만 생긴다(`platformHomePath` 규칙, dev 서버 base `/` 에서는 없음).
- 메인 `frontend/src/components/VoyageAdvisorTransfer.e2e.mjs`: 375 = 여행 → 코스 → 코딩 행 클릭(이동 없음·안내) → 「이 미션의 정류장」 링크로 정류장 복귀, 1440 = 기존 왕복 그대로.
- 구현 중 발견: 안내 문구와 링크를 `aria-disabled` 행 안에 두면 Playwright·보조기기에서 링크가 비활성으로 취급돼, 코스 화면의 안내 문단은 행 바깥(형제 요소)에 둔다.
- **r2 게이트**: vitest 23 files / 156 passed · advisor playwright 82 passed, 2 skipped, 0 failed(core-flows 플레이크 재발 없음; 앞 라운드의 1회 실패는 단독 3회 통과) · `vite build --base=/workaround.co.kr-platform/advisor/` ✓ · 루트 `e2e:all` 합계 **159 pass / 20 skip / 0 fail**(VoyageAdvisorTransfer 375·1440 통과) · `git diff --check` 통과 · 캡처 복원 완료. 위 「검증」의 e2e:all red 기록은 r1 시점이며 r2 에서 해소.
- playwright 에 「정류장과 이어지지 않은 미션 안내는 복귀 링크 없이 목록으로만」 1개 추가.

## 리뷰 기록
- r1 보완 → r2 통과 (2026-12-03) — [REV-TKT-262-r1](../../reviews/REV-TKT-262-r1.md)
