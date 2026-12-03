문서 상태: 작성완료

# TKT-261 `[FE]` 환승 홀 — 「시운전중」 노란색 · 출발 안내 시계 점 깜빡임

- 상태: finished · **P3 · v1.0.2** · 담당: dev 서브에이전트(Sonnet).
- 근거: PO 2026-12-03 「시운전은 노란색으로 바꾸고, 출발 안내 옆에 12-03 등 시간 나오는 것은 1초마다 점을 찍어서 시간이 넘어가고 있는 것처럼 해도 되니 12-03 20:10. 하고 점 다시 지워지고 이렇게」.

## scope
- `frontend/src/data/hallBoard.js`, `frontend/src/components/hall/HallBoard.vue`, `frontend/src/components/HallV09.e2e.mjs`(+ 같은 기대값을 가진 e2e 의 기대값만). 다른 화면의 tone 규칙은 건드리지 않는다.

## 완료 조건
- [x] 1. 유로트럭 행(출발 안내판·부팅 로그 둘 다)의 tone 을 `warn` 으로 — 기존 `.t-warn`(`var(--safety)`, 노랑) 색으로 보인다. `hallBoard.js` 15행 주석도 「warn(시운전중)」 으로.
- [x] 2. `HallBoard.vue` 의 `stamp`(지금은 마운트 때 한 번 계산하는 고정 문자열)를 살아 있는 시계로: 1초마다 갱신(분이 바뀌면 숫자도 바뀜), 매 초 끝의 점 `.` 을 보였다/숨겼다 토글 → `12-03 20:10.` ↔ `12-03 20:10`. 점이 사라질 때 글자 폭이 흔들리지 않게 점 자리는 유지(`visibility` 또는 고정 폭). 점은 `aria-hidden="true"`. 언마운트 시 타이머 해제.
- [x] 3. `prefers-reduced-motion: reduce` 이면 점 깜빡임 없이 점 없는 시각만(분 갱신은 유지).
- [x] 4. e2e: 유로트럭 상태 칸이 `t-warn` 클래스인지, 시계 점이 1초 안에 상태가 바뀌는지(또는 점 요소 존재·aria-hidden) 확인 추가. 기존 시각 정규식은 점을 허용하도록.
- [x] 5. 게이트: `npm --prefix frontend run build`, `node --test frontend/src/**/*.test.mjs frontend/src/data/*/*.test.mjs`, `npm --prefix frontend run e2e:all` 실패 0(숫자). playwright 뒤 `git checkout -- docs/tickets/captures/TKT-243 docs/tickets/captures/TKT-246`.

## 질문/에스컬레이션

- [구체화 질문] 티켓 제목은 「시운전중」인데 유로트럭 상태 글자는 지금 「샘플」 그대로다(scope 가 tone 만). 글자도 「시운전중」으로 바꿀까요? 바꾸면 EXPECTED_ROWS·부팅 로그 점줄 폭(`[ 샘플 ]`)도 손봐야 해 별도 지시를 기다린다.
- 반박 없음.

## 구현 내역

- `hallBoard.js`: 유로트럭 행·부팅 로그 줄 tone `ok`→`warn`, 15행 주석 「warn(시운전중)」. 색은 기존 `.t-warn`.
- `HallBoard.vue`: `stamp` 를 ref 로, `setInterval` 1초마다 시각 재계산 + 점 토글. 점은 `<span class="hall-dot" aria-hidden="true">.</span>`, 꺼질 땐 `visibility:hidden`(폭 유지). reduced-motion 이면 점 요소 자체를 렌더하지 않음(분 갱신은 유지). 언마운트 때 `clearInterval`.
- `HallV09.e2e.mjs`: t-warn 이 유로트럭 한 행뿐인지, reduced-motion 에선 점 0·시각 정규식(`\.?` 허용), 일반 모션에선 점 aria-hidden·visible/hidden 둘 다 관측·폭 고정 신규 테스트(375/1440 각각).
- 확신 없음: 타이머가 부팅 로그 중에도 돌지만 보이지 않는 곳이라 무해. 375/1440 실렌더 스크린샷은 따로 남기지 않았고 e2e 의 가로 넘침·폭 고정 단언으로 갈음.

## 검증

- build(root) 통과, build `--base=/workaround.co.kr-platform/` 통과.
- unit: tests 66 / pass 66 / fail 0.
- `npm --prefix frontend run e2e:all`: pass 159 / skip 20 / fail 0.
- `git diff --check` 깨끗. captures 복원 완료.

## 리뷰 기록
- r1 통과 (2026-12-03) — [REV-TKT-261-r1](../../reviews/REV-TKT-261-r1.md). 구현자 [구체화 질문](글자 「샘플」) → TKT-260 이 #22 머지 뒤 커밋돼 main 에 빠졌던 것. v1.0.2 에 체리픽해 해소.
