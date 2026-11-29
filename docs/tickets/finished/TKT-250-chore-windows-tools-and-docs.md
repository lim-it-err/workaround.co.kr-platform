문서 상태: 작성완료

# TKT-250 `[INFRA]` Windows 전용 스크립트 정리 + 로컬 실행 문서를 맥 기준으로

- 상태: finished · **P2 · v0.9.7** · 담당: dev 서브에이전트(Sonnet). 선행: TKT-248·TKT-249(README·tools 겹침).
- 근거: PO 2026-11-29 터미널에서 `./start-local-preview.ps1` 를 bash 로 실행해 실패. 개발 머신은 macOS 인데 `tools/` 에 옛 PowerShell 스크립트가 맥 스크립트와 나란히 있어 헷갈린다. PO 「종합적으로 리팩토링까지」.

## scope
- 삭제(맥 대체물 있음): `tools/start-local-preview.ps1`, `tools/stop-local-preview.ps1`(→ `local-start.sh`/`local-stop.sh`), `tools/run-frontend-install.ps1`·`run-frontend-dev.ps1`·`run-frontend-build.ps1`(→ `npm --prefix frontend …`), `tools/run-gateway-tests.ps1`(→ `mvn -B test`), `tools/run-elevator-service.ps1`(참조 0).
- 삭제(역사적, 문서에서만 언급): `check-elevator-preview.ps1`, `check-elevator-dispatch-baseline.ps1`, `summarize-git-worktree.ps1`, `check-node-toolchain.ps1`.
- **유지**: `tools/check-pr-version-metadata.ps1`(CI `pr-version-guard.yml` 가 pwsh 로 실행 — 살아 있음), `tools/check-docs-encoding.ps1`(ticket-policy 가 참조) → 이 둘은 **node 로 포팅**(`tools/check-pr-version-metadata.mjs`, `tools/check-docs-encoding.mjs`)하고 CI·문서 참조를 새 파일로 바꾼 뒤 .ps1 삭제. 포팅 전후 같은 입력에 같은 판정임을 테스트로(`tools/__tests__/`).
- 건드리지 않음: `services/ets2-adas/*.ps1|.cmd`, `infra/public-site/*.ps1`, `infra/rtx5070-host/*.ps1`, `workers/orchestrator-heartbeat/*`(Windows 호스트 전용 — 정당).
- 문서: `README.md` 로컬 실행 절(275–296 부근), `frontend/README.md` 31–66, `docs/agent-runtime.md` 76 — 맥 명령(`tools/local-start.sh [main|advisor|all]`, `tools/local-stop.sh`)으로. **`docs/history/`·finished 티켓·리뷰 문서는 역사 기록이라 고치지 않는다.**
- 문서 인코딩 깨짐(mojibake) 12건은 이 티켓에서 고치지 않고 목록만 구현 내역에 남긴다.

## 완료 조건
- [x] 1. `ls tools/*.ps1` 결과 0건(포팅 완료 후).
- [x] 2. `git grep -n "start-local-preview\|run-frontend-\|run-gateway-tests\|check-pr-version-metadata.ps1\|check-docs-encoding.ps1"` 가 history·finished·reviews·backlog 완료 검증 로그 외 0건.
- [x] 3. `node --test tools/__tests__/*.test.mjs` 통과. 버전 검사 포팅본을 실제 PR #17 본문·VERSION 으로 돌려 통과, 일부러 틀린 본문으로 실패 확인.
- [x] 4. README 의 로컬 실행 절을 그대로 복사해 실행하면 메인·Advisor 가 뜬다(실행 로그 한 줄).

## 추가 범위 (PM 2026-11-29, REV-TKT-248-r1·REV-TKT-249-r1 후속)
- `services/advisor/frontend/playwright.config.*` — webServer 포트를 **5174**(전용)로 바꿔 `tools/local-start.sh` 의 5173(base `/advisor/`)과 겹치지 않게. 로컬 서버가 켜진 채로 `npx playwright test` 가 통과해야 한다(완료 조건 5).
- `README.md:143`·`services/README.md:25` 의 `sample-python-service` 언급 삭제(TKT-249 에서 폴더 삭제됨).

- [x] 5. `tools/local-start.sh all` 로 5173 을 띄운 상태에서 advisor `npx playwright test` 전체 통과(76) — 로그 첨부. 끝나고 서버 상태는 시작 때와 같게.

## 질문/에스컬레이션
- (없음)

## 구현 내역
- 삭제 13개: `tools/` 의 `start-local-preview`·`stop-local-preview`·`run-frontend-{install,dev,build}`·`run-gateway-tests`·`run-elevator-service`·`check-elevator-preview`·`check-elevator-dispatch-baseline`·`summarize-git-worktree`·`check-node-toolchain`·`check-pr-version-metadata`·`check-docs-encoding` `.ps1`. `ls tools/*.ps1` → 0건.
- 추가: `tools/check-pr-version-metadata.mjs`(+`validate()` export, 입력 `PR_TITLE`·`PR_BODY` 환경변수 또는 `--title`·`--body`), `tools/check-docs-encoding.mjs`(`--quiet`·`--root`), 테스트 `tools/__tests__/check-pr-version-metadata.test.mjs`·`check-docs-encoding.test.mjs`.
- 포팅 규칙: 원본 정규식·에러 메시지·출력 문구 그대로. PowerShell 의 대소문자 무시 비교(`-in`·`-ne`)는 소문자 비교로 재현, 제목 정규식은 원본대로 대소문자 구분. 메시지 형식(`- <오류>`)도 동일(색상만 제외).
- 워크플로 `.github/workflows/pr-version-guard.yml`: `shell: pwsh` → `actions/setup-node@v4`(node 20) + `node tools/check-pr-version-metadata.mjs`(환경변수 PR_TITLE·PR_BODY 그대로).
- 문서: `README.md`(테스트 절·`sample-python-service` 줄), `frontend/README.md`, `docs/agent-runtime.md`, `services/README.md`, 그리고 참조 갱신: `docs/{release-automation,ticket-policy,version-policy,discord-claude-codex-bridge}.md`, `docs/tickets/{README,orchestrator}.md`, `design/implementation-spec-2026-07-06.md`, backlog 티켓 065·066·067·074 의 완료 조건 명령.
- playwright: `services/advisor/frontend/playwright.config.ts` → 5174 전용(`--port 5174 --strictPort`), `reuseExistingServer: !process.env.CI`.
- 조건 2 제외 목록(PM 2026-11-29): history·finished·reviews 에 더해 **backlog 티켓의 완료된 검증 로그**(`TKT-010`·`011`·`021` 의 `[x]` 기록)와 이 티켓 자신의 본문. 그 외 grep 0건.
- `check-docs-encoding.mjs` 규칙 변경(PM 결정): BOM 강제 폐지. 새 규칙 = (a) 엄격 UTF-8 디코딩 가능 (b) mojibake 휴리스틱 없음(U+FFFD, `Ã`+라틴, `â€`, `ì`+라틴 확장 연속). BOM 은 있어도 없어도 통과. `docs/ticket-policy.md`·`docs/tickets/README.md` 문구를 「UTF-8(BOM 선택)」로. CI 에는 넣지 않음.
- 현재 트리 검사 실패 12건(고치지 않음, mojibake): backlog/TKT-026·028·029, finished/TKT-004·005·006·009·020·022·023·027·036.
- `[반박]`: 없음. 공유 파일 없음.

## 검증
- `node --test tools/__tests__/*.test.mjs`: 18 tests, pass 18, fail 0 (기존 advisor-lab 포함).
- 실제 PR #17 제목·본문(`gh pr view 17`)으로 `node tools/check-pr-version-metadata.mjs` → exit 0, "passed. title v0.9.6 / body v0.9.6 / theme Developer Advisor". 일부러 틀린 본문(제목 v0.9.7·체크 해제·theme TBD) → exit 1, 오류 3줄(placeholder·체크리스트·버전 불일치).
- 서버(7000·5173·8080) 켜진 상태에서 `cd services/advisor/frontend && npx playwright test` → 76 passed (34.3s), 종료 후 5174 리스너 0, 7000·5173·8080 그대로.
- `tools/local-start.sh all` 재실행: 「이미 실행 중」 두 줄, `/`·`/advisor/` 200.
- `git diff --check` 깨끗. pwsh 가 이 머신에 없어 원본 .ps1 과의 직접 대조 실행은 못 함 — 코드 대조로 이식(확신이 낮은 곳: .NET `$` 의 CRLF 처리 차이, CRLF 본문 테스트로 보강).

## 리뷰 기록
- r1 **통과 → finished** (PM, 2026-11-29) — `docs/reviews/REV-TKT-250-r1.md`.
-
