# REV-TKT-253-r1 — Advisor 미션 store 나누기

- 판정: **통과** (블로커 0) · PM · 2026-11-29 · 구현 dev-sonnet

## PM 직접 실행 (`services/advisor/frontend`)
- `npx vitest run` → 22 files / **150 passed**(기존 140 + `dailyRoutine.spec.js` 10). `missions.spec.js` 수정 없음.
- `npx playwright test` → **76 passed**(35.8s, 전용 포트 5174 — 로컬 서버 7000·5173·8080 켜진 채로. TKT-250 포트 분리도 함께 확인됨).
- `npx vite build --base=/workaround.co.kr-platform/advisor/` → OK.
- 파일 크기: `missions.js` 1,663 → 535, 나머지 신규 ≤449. 모두 600 이하.
- 실화면(내장 브라우저, `127.0.0.1:7000/advisor/`): 오늘·배우기 정상 렌더. 첫 접속 때 콘솔의 HMR 500 은 구현 도중(파일 이동 중) dev 서버가 남긴 것 — 새로 열자 콘솔 오류 0.

## 지적
- [수용] 티켓에 없던 `trainingActions.js` 추가 — 600줄 목표를 위해 필요, 의존 방향 단방향 확인.
- [제안] v0.9.5 형태 저장값 전용 e2e 는 기존 `season-lifecycle.spec.ts`·`missions.spec.js` 로 갈음 — 저장 키·JSON 모양이 바뀌지 않았으므로 충분.
