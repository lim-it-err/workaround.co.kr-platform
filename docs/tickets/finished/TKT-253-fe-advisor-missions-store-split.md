문서 상태: 작성완료

# TKT-253 `[FE]` Advisor 미션 store(1,663줄) 나누기

- 상태: finished · **P2 · v0.9.7** · 담당: dev 서브에이전트(Sonnet). 선행: TKT-248(로컬 5173 과 advisor playwright 포트 공유 — 248 끝난 뒤 착수).
- 근거: PO 「종합적으로 리팩토링까지」. `services/advisor/frontend/src/modules/missions/store/missions.js` 에 백엔드 클라이언트(38–122)·하루 루틴 엔진(127–557, 순수)·불러오기/마이그레이션/저장(559–760)·원격 동기화(766–1015)·`useMissions`(1050–1648)·`mockChatReply`(1650) 가 한 파일. `STORAGE_KEY 'advisor.learner.v1'` 이 `store/learnerIdentity.js:3` 과 중복.

## scope
- `services/advisor/frontend/src/modules/missions/store/**`(+ `__tests__`). 화면 파일(`pages/**`)은 import 경로만 바꿀 수 있다. **`data/` 콘텐츠 금지.** 저장 키·저장 JSON 모양·공개 함수 이름 변경 금지.

## 완료 조건
- [x] 1. 분리: `missionsApi.js`(백엔드 클라이언트), `dailyRoutine.js`(순수 엔진), `learnerStorage.js`(불러오기·마이그레이션·저장, `STORAGE_KEY` 단일 정의 — `learnerIdentity.js` 는 여기서 import), `remoteSync.js`, `missions.js`(=`useMissions` 조립 + 재export 로 기존 import 호환). 목표: 어느 파일도 600줄 이하.
- [x] 2. `dailyRoutine.js` 에 단위 테스트 추가(최소 6개 — 날짜 경계·연속일·빈 상태 등, 기존 동작 그대로 고정).
- [x] 3. 기존 `missions.spec.js`(695줄) 수정 없이 그린(import 경로 외).
- [x] 4. `npx vitest run`, `npx playwright test`, `npx vite build --base=/workaround.co.kr-platform/advisor/`, `git diff --check` 통과. 옛 저장값(v0.9.5 형태 localStorage) 을 심어 열면 기록이 그대로 보이는 e2e 1개(이미 있으면 그것 인용).

## 질문/에스컬레이션
- (없음)

## 구현 내역
`store/missions.js`(1,663줄) 를 책임별로 쪼갰다. 함수 본문은 그대로 옮겼고 공개 export(`useMissions`·`PARTS`·`STAGES`)와 저장 키·JSON 모양은 불변.
- `missionsApi.js`(122줄) — 백엔드 클라이언트·`learnerPath`·`missionRecordPath`·`mockChatReply`. state 를 모른다: 엔진 토큰은 `setAdvisorTokenGetter()` 로 받는다.
- `dailyRoutine.js`(449줄) — 순수 엔진. `buildRoutineForDate(state, dateStr, reviewVersions)` — 금요일 슬롯이 읽던 `reviewVersions` 를 인자로 주입(유일한 시그니처 변경, 내부 전용).
- `learnerStorage.js`(76줄) — `STORAGE_KEY` 단일 정의(`learnerIdentity.js` 가 import)·`loadPersisted`·마이그레이션·`JOURNAL_KEYS`·`saveLearner(state, journalUpdatedAt)`.
- `remoteSync.js`(304줄) — `createRemoteSync({ state, persist, initialJournalUpdatedAt })` 팩토리. 쓰기 큐·병합·업로드. `journalUpdatedAt` 은 팩토리 안 클로저.
- `trainingActions.js`(272줄, 티켓 목록 밖 추가) — `useMissions` 에서 훈련·게임·시즌·사건 파일·입력 원칙 메서드 블록을 그대로 옮긴 `createTrainingActions(ctx)`. missions.js 를 600줄 이하로 만들기 위해 필요(없으면 약 780줄).
- `missions.js`(535줄) — state 조립·`persist`·`gainSeasonStat`·`reviewVersions`·나머지 메서드, 위 팩토리를 펼쳐 조립. 화면 파일 import 는 `missions.js` 그대로라 수정 0.
- 의존 방향: api·storage·routine ← remoteSync·trainingActions ← missions (순환 없음).
- 테스트: `__tests__/dailyRoutine.spec.js` 신규 10개. `missions.spec.js` 무수정.
- 공유 파일: 없음.

## 검증
- `npx vitest run`: 22 파일 150 테스트 통과(기존 140 + 신규 10, missions.spec.js 26개 무수정 그린).
- `npx playwright test`: 76 passed (34s).
- `npx vite build --base=/workaround.co.kr-platform/advisor/`: 성공.
- `git diff --check`: 출력 없음.
- 옛 저장값 e2e: `e2e/season-lifecycle.spec.ts` 가 구 `seasonStats` 형태 localStorage 를 심어 열고 기록 보존·`seasonStats` 제거 마이그레이션을 확인 — 이를 인용(신규 e2e 없음). 단일 객체 구제출 마이그레이션은 `missions.spec.js` 가 고정.
- UI 변경 없음(화면 파일 무수정)이라 375/1440 실렌더 대상 아님.

## 리뷰 기록
- r1 **통과 → finished** (PM, 2026-11-29) — `docs/reviews/REV-TKT-253-r1.md`.
-
