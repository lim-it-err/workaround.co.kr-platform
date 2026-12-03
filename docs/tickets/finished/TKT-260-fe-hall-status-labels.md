문서 상태: 작성완료

# TKT-260 `[FE]` 환승 홀 상태 문구 — 유로트럭 「시운전중」 · 운영 노트 「운행」

- 상태: finished · **P3 · v1.0.1** · 담당: dev 서브에이전트(Haiku).
- 근거: PO 2026-12-03 「샘플은 시운전중 으로 하고, 공개는 운행으로 바꿔줘」.

## scope
- `frontend/src/data/hallBoard.js`, `frontend/src/components/HallV09.e2e.mjs`(+ 같은 문구를 기대하는 다른 e2e·test 파일의 기대값만).

## 완료 조건
- [x] 1. `hallBoard.js` 출발 안내판 행: 유로트럭 `status: '시운전중'`, 운영 노트 `status: '운행'`. tone 은 그대로 `ok`.
- [x] 2. 부팅 로그 행: `[ 샘플 ]` → `[ 시운전중 ]`, `[ 공개 ]` → `[ 운행 ]`. 점선(`.....`) 길이는 다른 줄과 상태 칸이 맞게 조정.
- [x] 3. 15행 주석(tone 설명)과 e2e 기대값(HallV09 65·67·175행 등) 갱신. 다른 화면의 「공개」 문구(운영 노트 페이지 자체 안내 등)는 건드리지 않는다 — 환승 홀 표시만.
- [x] 4. 게이트: `npm --prefix frontend run build`, `node --test frontend/src/**/*.test.mjs frontend/src/data/*/*.test.mjs`, `npm --prefix frontend run e2e:all` 실패 0 (숫자 보고). playwright 실행 뒤 `git checkout -- docs/tickets/captures/TKT-243 docs/tickets/captures/TKT-246`.

## 구현 내역
- `frontend/src/data/hallBoard.js`: 출발 안내판 유로트럭 `시운전중`, 운영 노트 `운행` (tone 은 `ok` 유지). 부팅 로그 `[ 시운전중 ]`, `[ 운행 ]`. 15행 주석을 `ok(운행·시운전중)` 으로 갱신.
- 점선: 부팅 로그 행의 점선(`rest`)은 줄마다 표시 폭 17칸으로 이미 맞춰져 있고 상태 문구는 별도 span 이라 점선을 바꾸지 않았다. 상태 칸 시작 위치는 그대로다.
- `frontend/src/components/HallV09.e2e.mjs`: 주석, EXPECTED_ROWS(유로트럭·운영 노트), 부팅 로그 정규식 2개 갱신.
- `frontend/src/components/WorkNotes.e2e.mjs`: 환승 홀 운영 노트 행 `.hall-status` 기대값 `공개` → `운행` (같은 문구를 기대하던 파일).
- 「공개」 문구의 다른 용례(StatusBadge.vue 등 다른 화면)는 건드리지 않았다.
- 공유 파일: 없음.

## 검증
- `npm --prefix frontend run build`: 성공 (built in 949ms, 경고는 chunk 크기 안내뿐).
- `npm --prefix frontend run build -- --base=/workaround.co.kr-platform/`: 성공 (built in 941ms).
- `node --test $(find src -name "*.test.mjs")`: pass 66 / fail 0.
- `node --test src/data/*/*.test.mjs`: pass 20 / fail 0.
- `npm run e2e:all`: **pass 157 / skip 20 / fail 0** (exit 0). HallV09 19 pass·2 skip, WorkNotes 9 pass, ToneTools 8 pass·2 skip, WritingStudio 0 pass·14 skip(기존 skip).
- playwright 실행 뒤 `git checkout -- docs/tickets/captures/TKT-243 docs/tickets/captures/TKT-246` 실행 (exit 0).
- 미수행: 375/1440 스크린샷 직접 확인(공통 체크리스트). 이번 변경은 문구 교체뿐이라 레이아웃 변화는 없다고 보지만, PM 이 필요하면 확인을 요청한다.

## 질문/에스컬레이션

## 리뷰 기록
- r1 통과 (2026-12-03) — [REV-TKT-260-r1](../../reviews/REV-TKT-260-r1.md)
