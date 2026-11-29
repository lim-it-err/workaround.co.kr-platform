문서 상태: 작성완료

# TKT-253 `[FE]` Advisor 미션 store(1,663줄) 나누기

- 상태: started · **P2 · v0.9.7** · 담당: dev 서브에이전트(Sonnet). 선행: TKT-248(로컬 5173 과 advisor playwright 포트 공유 — 248 끝난 뒤 착수).
- 근거: PO 「종합적으로 리팩토링까지」. `services/advisor/frontend/src/modules/missions/store/missions.js` 에 백엔드 클라이언트(38–122)·하루 루틴 엔진(127–557, 순수)·불러오기/마이그레이션/저장(559–760)·원격 동기화(766–1015)·`useMissions`(1050–1648)·`mockChatReply`(1650) 가 한 파일. `STORAGE_KEY 'advisor.learner.v1'` 이 `store/learnerIdentity.js:3` 과 중복.

## scope
- `services/advisor/frontend/src/modules/missions/store/**`(+ `__tests__`). 화면 파일(`pages/**`)은 import 경로만 바꿀 수 있다. **`data/` 콘텐츠 금지.** 저장 키·저장 JSON 모양·공개 함수 이름 변경 금지.

## 완료 조건
- [ ] 1. 분리: `missionsApi.js`(백엔드 클라이언트), `dailyRoutine.js`(순수 엔진), `learnerStorage.js`(불러오기·마이그레이션·저장, `STORAGE_KEY` 단일 정의 — `learnerIdentity.js` 는 여기서 import), `remoteSync.js`, `missions.js`(=`useMissions` 조립 + 재export 로 기존 import 호환). 목표: 어느 파일도 600줄 이하.
- [ ] 2. `dailyRoutine.js` 에 단위 테스트 추가(최소 6개 — 날짜 경계·연속일·빈 상태 등, 기존 동작 그대로 고정).
- [ ] 3. 기존 `missions.spec.js`(695줄) 수정 없이 그린(import 경로 외).
- [ ] 4. `npx vitest run`, `npx playwright test`, `npx vite build --base=/workaround.co.kr-platform/advisor/`, `git diff --check` 통과. 옛 저장값(v0.9.5 형태 localStorage) 을 심어 열면 기록이 그대로 보이는 e2e 1개(이미 있으면 그것 인용).

## 질문/에스컬레이션
- (없음)

## 구현 내역
-

## 리뷰 기록
-
