문서 상태: 작성완료

# TKT-250 `[INFRA]` Windows 전용 스크립트 정리 + 로컬 실행 문서를 맥 기준으로

- 상태: started · **P2 · v0.9.7** · 담당: dev 서브에이전트(Sonnet). 선행: TKT-248·TKT-249(README·tools 겹침).
- 근거: PO 2026-11-29 터미널에서 `./start-local-preview.ps1` 를 bash 로 실행해 실패. 개발 머신은 macOS 인데 `tools/` 에 옛 PowerShell 스크립트가 맥 스크립트와 나란히 있어 헷갈린다. PO 「종합적으로 리팩토링까지」.

## scope
- 삭제(맥 대체물 있음): `tools/start-local-preview.ps1`, `tools/stop-local-preview.ps1`(→ `local-start.sh`/`local-stop.sh`), `tools/run-frontend-install.ps1`·`run-frontend-dev.ps1`·`run-frontend-build.ps1`(→ `npm --prefix frontend …`), `tools/run-gateway-tests.ps1`(→ `mvn -B test`), `tools/run-elevator-service.ps1`(참조 0).
- 삭제(역사적, 문서에서만 언급): `check-elevator-preview.ps1`, `check-elevator-dispatch-baseline.ps1`, `summarize-git-worktree.ps1`, `check-node-toolchain.ps1`.
- **유지**: `tools/check-pr-version-metadata.ps1`(CI `pr-version-guard.yml` 가 pwsh 로 실행 — 살아 있음), `tools/check-docs-encoding.ps1`(ticket-policy 가 참조) → 이 둘은 **node 로 포팅**(`tools/check-pr-version-metadata.mjs`, `tools/check-docs-encoding.mjs`)하고 CI·문서 참조를 새 파일로 바꾼 뒤 .ps1 삭제. 포팅 전후 같은 입력에 같은 판정임을 테스트로(`tools/__tests__/`).
- 건드리지 않음: `services/ets2-adas/*.ps1|.cmd`, `infra/public-site/*.ps1`, `infra/rtx5070-host/*.ps1`, `workers/orchestrator-heartbeat/*`(Windows 호스트 전용 — 정당).
- 문서: `README.md` 로컬 실행 절(275–296 부근), `frontend/README.md` 31–66, `docs/agent-runtime.md` 76 — 맥 명령(`tools/local-start.sh [main|advisor|all]`, `tools/local-stop.sh`)으로. **`docs/history/`·finished 티켓·리뷰 문서는 역사 기록이라 고치지 않는다.**
- 문서 인코딩 깨짐(mojibake) 12건은 이 티켓에서 고치지 않고 목록만 구현 내역에 남긴다.

## 완료 조건
- [ ] 1. `ls tools/*.ps1` 결과 0건(포팅 완료 후).
- [ ] 2. `git grep -n "start-local-preview\|run-frontend-\|run-gateway-tests\|check-pr-version-metadata.ps1\|check-docs-encoding.ps1"` 가 history·finished·reviews 외 0건.
- [ ] 3. `node --test tools/__tests__/*.test.mjs` 통과. 버전 검사 포팅본을 실제 PR #17 본문·VERSION 으로 돌려 통과, 일부러 틀린 본문으로 실패 확인.
- [ ] 4. README 의 로컬 실행 절을 그대로 복사해 실행하면 메인·Advisor 가 뜬다(실행 로그 한 줄).

## 추가 범위 (PM 2026-11-29, REV-TKT-248-r1·REV-TKT-249-r1 후속)
- `services/advisor/frontend/playwright.config.*` — webServer 포트를 **5174**(전용)로 바꿔 `tools/local-start.sh` 의 5173(base `/advisor/`)과 겹치지 않게. 로컬 서버가 켜진 채로 `npx playwright test` 가 통과해야 한다(완료 조건 5).
- `README.md:143`·`services/README.md:25` 의 `sample-python-service` 언급 삭제(TKT-249 에서 폴더 삭제됨).

- [ ] 5. `tools/local-start.sh all` 로 5173 을 띄운 상태에서 advisor `npx playwright test` 전체 통과(76) — 로그 첨부. 끝나고 서버 상태는 시작 때와 같게.

## 질문/에스컬레이션
- (없음)

## 구현 내역
-

## 리뷰 기록
-
