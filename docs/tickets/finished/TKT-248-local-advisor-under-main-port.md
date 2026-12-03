문서 상태: 작성완료

# TKT-248 `[INFRA]` 로컬에서도 `http://127.0.0.1:7000/advisor/` 로 Advisor 열기

- 상태: finished · **P1 · v0.9.7** · 담당: dev 서브에이전트(Sonnet) · 브랜치 `codex/v0.9.7`(작업 폴더 `/Users/imjeonghan/newProject/workaround.co.kr-platform` — 별도 worktree 없음).
- 근거: PO 2026-11-29 「http://127.0.0.1:7000/advisor/ 를 했는데 왜 다시 메인으로 돌아가지?」. 원인: 메인 vite(7000)는 메인 SPA 만 서빙하고 `/advisor/` 를 모른다 → SPA 폴백으로 메인 index.html → 환승 홀. Advisor 는 별도 vite 5173(base `/`)에 뜬다. Pages 에서는 `dist/advisor` 를 합쳐 올리므로 이 문제가 없다 — **로컬을 Pages 와 같은 주소 구조로 맞춘다.**

## scope
- `frontend/vite.config.js` (dev `server.proxy` 만)
- `services/advisor/local.sh` (advisor vite 기동 인자·CORS 기본값)
- `tools/local-start.sh` (안내 문구·준비 확인 URL)
- `services/advisor/frontend/vite.config.js` — 필요할 때만(가능하면 CLI `--base` 로 해결)
- 문서: `README.md` 로컬 실행 절(있으면), `services/advisor/README.md` 로컬 실행 절
- 금지: 프로덕션 빌드 결과(Pages base·`run-e2e.mjs`)가 바뀌는 변경, Advisor 화면 코드(`src/**`), `sampleContent.js`.

## 완료 조건
- [x] 1. `tools/local-start.sh all` 뒤 브라우저로 `http://127.0.0.1:7000/advisor/` → **Advisor 오늘 화면**이 뜬다(메인으로 튕기지 않음). `http://127.0.0.1:7000/advisor/courses/vienna-1900` 같은 깊은 주소 새로고침도 Advisor.
- [x] 2. 그 화면 상단바 버튼이 「환승 홀」(platformHome 이 `/`)이고 누르면 `http://127.0.0.1:7000/` 메인으로 간다. HMR(파일 저장 시 갱신)도 동작 — ws 프록시.
- [x] 3. Advisor 백엔드 호출(`http://localhost:8080/api/advisor/...`)이 7000 에서 열었을 때도 CORS 로 막히지 않는다 — `local.sh` 의 `ADVISOR_CORS_ALLOWED_ORIGINS` 기본값에 `http://127.0.0.1:7000,http://localhost:7000`(+7001) 추가. 브라우저 콘솔 CORS 오류 0.
- [x] 4. Advisor 가 꺼져 있을 때 `7000/advisor/` 는 메인으로 튕기지도, 빈 502 도 아닌 **한국어 안내 한 장**(「어드바이저가 꺼져 있습니다 — `tools/local-start.sh advisor`」)을 503 으로 보인다(vite proxy `configure` 의 error 핸들러).
- [x] 5. 5173 단독 접속(`http://127.0.0.1:5173/advisor/`)도 계속 된다 — local.sh 안내 문구·`local-start.sh` 준비 확인 URL 을 새 경로로 갱신. `local-start.sh` 성공 문구에 「어드바이저: http://127.0.0.1:7000/advisor/ (메인 함께 실행 시)」 표기.
- [x] 6. 회귀: `npm --prefix frontend run build`, `npm --prefix frontend run e2e:all` 통과(Pages 경로 불변), advisor `npx vitest run`·`npx playwright test` 통과(playwright 가 5173 base `/` 를 전제하면 그 설정은 건드리지 말고 local.sh 쪽만 base 를 준다 — 구현 내역에 어느 쪽인지 적기). `git diff --check`.
- [x] 7. 실기동 증거: 실제로 `tools/local-start.sh all` 실행 → curl 로 `7000/advisor/` HTML 에 Advisor 앱 표식, Advisor 끈 상태 503 안내 본문, 그리고 Playwright/브라우저 캡처 1장 `docs/tickets/captures/TKT-248/advisor-via-7000.png`. 끝나면 `tools/local-stop.sh`.

## 구현 메모
- 메인 dev proxy 예: `'/advisor': { target: 'http://127.0.0.1:5173', ws: true, configure(proxy){ proxy.on('error', (err, req, res) => …503 한국어 html…) } }`.
- advisor vite 를 `--base /advisor/` 로 띄우면 `import.meta.env.BASE_URL='/advisor/'` → `platformHomePath` 가 `/` 를 돌려 「환승 홀」이 된다(App.vue `exitAdvisor`). 로컬 단독(5173)에서도 같은 base 라 「환승 홀」→ `5173/` 은 advisor 가 아니다 — 5173 루트는 `/advisor/` 로 리다이렉트되면 충분(vite 기본 동작 확인).
- 메인 `/api` 프록시가 8080(게이트웨이)을 가리키는데 advisor 백엔드도 8080 이다 — **이 티켓에서 바꾸지 않는다**(정리 티켓에서 다룸). 충돌 관찰 시 구현 내역에 한 줄.

## 질문/에스컬레이션
- (없음)

## 구현 내역
- `frontend/vite.config.js`: dev `server.proxy['/advisor']` → `http://127.0.0.1:5173`, `ws: true`(HMR), `configure` error 핸들러가 한국어 안내 HTML 을 503 으로 응답. `/api` 프록시·빌드 설정 불변.
- `services/advisor/local.sh`: advisor vite 를 `--base /advisor/` 로 기동(CLI 인자로 해결 — `services/advisor/frontend/vite.config.js` 무변경, playwright 설정도 무변경: `npm run dev` 직접 기동은 base `/` 그대로). CORS 기본값에 `127.0.0.1/localhost:7000`·`:7001` 추가. 준비 확인 URL·안내 문구를 `/advisor/` 로.
- `tools/local-start.sh`: 준비 확인·문구를 `5173/advisor/` 로, 성공 문구에 「어드바이저: http://127.0.0.1:7000/advisor/ (메인 함께 실행 시)」 추가.
- 문서: `README.md`(맥 로컬 절), `services/advisor/README.md`(로컬 실행 절).
- 관찰: 5173 루트는 vite 가 `302 → /advisor/` 로 보냄(추가 작업 불필요). 메인 `/api` 프록시(8080=advisor 백엔드와 같은 포트) 충돌은 지시대로 건드리지 않음 — 7000 에서 Advisor 가 CORS 로 `localhost:8080/api/advisor` 를 직접 호출하며 정상 동작 확인.
- 주의: `local.sh` 로 5173 이 떠 있는 상태(base `/advisor/`)에서 advisor `npx playwright test` 를 돌리면 `reuseExistingServer` 때문에 base 가 어긋난다 — 게이트는 advisor 를 내린 뒤 실행.
- 캡처: `docs/tickets/captures/TKT-248/advisor-via-7000.png` (1440 다크, Advisor 오늘 화면, 상단 「환승 홀」). 375 는 화면 코드 무변경이라 별도 캡처 생략.

## 검증
- `tools/local-start.sh all` 실기동: `curl 7000/advisor/`·`7000/advisor/courses/vienna-1900` → `<title>Developer Advisor</title>`·`/advisor/src/main.js`. `7000/` 200(메인).
- Playwright(7000 경유): 깊은 주소 로드 OK, websocket 연결 true(HMR), 콘솔 오류·요청 실패 0, 가로 overflow 없음, 「환승 홀」 클릭 → `http://127.0.0.1:7000/`.
- CORS: `Origin: http://127.0.0.1:7000` 요청에 `Access-Control-Allow-Origin: http://127.0.0.1:7000`.
- Advisor 끈 뒤(`local.sh stop`): `7000/advisor/` → HTTP 503 + 한국어 안내 본문, 메인 200.
- `npm --prefix frontend run build` OK · `e2e:all` pass 150 / skip 20 / fail 0 · advisor vitest 140/140(21 files) · advisor playwright 76 passed · `git diff --check` clean.
- 끝나고 `tools/local-stop.sh` 로 전부 내림.

## 리뷰 기록
- r1 **통과 → finished** (PM, 2026-11-29) — `docs/reviews/REV-TKT-248-r1.md`.
-
