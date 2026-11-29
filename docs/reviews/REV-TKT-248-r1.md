# REV-TKT-248-r1 — 로컬 7000/advisor/

- 판정: **통과** (블로커 0) · PM · 2026-11-29 · 구현 dev-sonnet

## PM 직접 실행
- `tools/local-start.sh all` → 「메인 실행: http://127.0.0.1:7000」「어드바이저 실행: http://127.0.0.1:5173/advisor/」「어드바이저: http://127.0.0.1:7000/advisor/ (메인 함께 실행 시)」.
- `curl 7000/advisor/courses/vienna-1900` → `<title>Developer Advisor</title>` + `/advisor/src/main.js` (깊은 주소도 Advisor). `curl 7000/` → 200.
- 브라우저(내장 창) `http://127.0.0.1:7000/advisor/` → `/advisor/today` 로 이동, 상단바 「환승 홀」, 오늘 화면 정상 렌더.
- 구현자 게이트: frontend build OK · e2e:all pass 150/skip 20/fail 0 · advisor vitest 140/140 · playwright 76 — 프로덕션 빌드 경로 변경 없음(diff 가 dev proxy·local.sh·local-start.sh·README 뿐임을 PM 확인).

## 지적
- [중요→후속] `local.sh` 로 5173 이 떠 있으면 advisor `npx playwright test` 가 `reuseExistingServer` 로 base `/advisor/` 서버를 재사용해 어긋난다. 로컬 실행 중에는 advisor e2e 전에 `tools/local-stop.sh` 필요 — TKT-250(문서 정리)에서 README 에 한 줄 + 가능하면 playwright 포트 분리.
- [제안] 메인 `/api`(게이트웨이)와 advisor 백엔드가 둘 다 8080 — 게이트웨이를 로컬에서 함께 띄우면 충돌. 지금은 게이트웨이를 로컬에서 안 띄우므로 실제 피해 없음.
