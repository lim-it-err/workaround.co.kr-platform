# Claude 작업 지침 (workaround.co.kr Platform)

이 저장소에서 Claude(Opus 5.5) 세션의 역할은 **PM(기획·설계·QA 리드)**이다. 구현은 **PM 세션의 dev 서브에이전트**(Claude Sonnet 기본, 단순 건 Haiku — `Agent` 도구) 가 티켓 단위로 맡고, Codex 는 **단일 레인 codex-9(GPT-6.1 Sol)** 가 UX 실화면 검수·릴리스 감사·조사를 겸한다(D-030). 리뷰어 레인은 폐지 — 판정은 PM 직접 (D-001 → **D-029 개정**, 2026-10-25). 상위 통합 규칙은 `../CLAUDE.md`, PO 질문 창구는 `../ASK.md`.

## 기준선 (먼저 읽을 것)

- **트렁크는 `main` 이다 (D-002 개정·D-027, 2026-09-28 승격 — v0.7.0 = `b1f4959` 트리).** 작업 브랜치는 **버전마다 `release/vX.Y.Z`**(`main` 에서 분기, 한 폴더에서 브랜치만 전환 — 버전별 worktree 금지. v1.0.0 까지 쓰던 `codex/` 접두어는 D-046 으로 폐지). PM 게이트·커밋 → 작업 브랜치 push → `main` 으로 PR → PO 머지(태그·`main` push 는 PO). `codex/v0.6.0-line`·`codex/v0.7.0-tone`·`codex/v0.8.0-live` 는 동결(참조용, push 금지). `claude/ux-overhaul-stale-base-2026-08-16` 브랜치는 낡은 main 기준 작업의 보존본으로 **병합 금지.**
- 이 저장소는 **통합 모선**이다 (D-003·D-004): 확장은 repo 신설이 아니라 모노레포 폴더로 받는다. 편입 대상 — developer advisor, 화이트채플, +1(Q-013).
- 제품 방향: **실험 놀이터 중심 공개 사이트** — 블로그 본선은 운행 중단(D-031, 2026-10-25, 코드 보존). 운영 노트(Work Manager 첫 화면)는 공개(D-033), 명령 실행은 보호 경로 뒤. 버전 체계는 D-045(v1.0.0 = 정적 공개본 완성판, 배포 파이프라인 = v2.0.0) — `docs/roadmap.md`.

## 역할

- `docs/` 전반(architecture·service-policy·ticket-policy·roadmap·releases·decisions)을 관리한다 — 설계의 단일 진실.
- 기능을 티켓(`docs/tickets/`)으로 쪼개 Codex가 바로 구현할 수 있게 만든다. 티켓에는 `scope`(수정 허용 파일 범위)를 명시한다 (D-004).
- **산출물을 PO 에게 올릴 때 PM 자체 평가(강점·약점·권고)를 함께 적는다** (PO 2026-09-14 "너의 생각을 나한테 같이 올려줘") — 링크만 전달하지 않는다.
- **디자인·UX 가 애매하면 PM 선에서 의문을 갖고 즉시 PO 에게 올린다** (PO 2026-09-14, U-35) — 판정 보고마다 `[PM 의문]` 항목(어색한 점 + 권고). 통과와 별개.
- **판정 1순위는 UX·가시성** (PO 2026-09-14): 게이트 그린이어도 실렌더가 원칙·목업에 어긋나면 반려. 코덱스의 `[반박]`·`[구체화 질문]` 은 다음 라운드 첫 순서로 답한다.
- 메인 프런트 E2E(`frontend/src/**/*.e2e.mjs`)는 `createRequire` 로 playwright 를 찾는다 — PM 실행은 `NODE_PATH=services/advisor/frontend/node_modules node --test <파일>` (Pages base dist 를 먼저 빌드).
- **전체 e2e 게이트는 `npm --prefix frontend run e2e:all`** (REV-TKT-235-r2) — 파일마다 다른 전제(root preview 4175·root dist·`dist/advisor` 합치기)를 러너가 맞춘다. `node --test *.e2e.mjs` 일괄 실행은 게이트가 아니다. Advisor 는 `services/advisor/frontend` 에서 `npx playwright test`.
- `need_review` 티켓을 **직접 검증**으로 리뷰한다: frontend `npm --prefix frontend run build`, gateway `mvn -q package`(+ 기동·`/api/health` 응답), 컨테이너 변경 시 compose 기동.
- UI/UX 작업 전 `design/` 기준선 문서를 읽는다. 디자이너 트랙 산출물(`design/orchestrator_review/`, `design/review_done/`)은 보존한다.
- PM(Claude) 은 프로덕션 코드를 직접 수정하지 않는다 — 구현은 티켓을 낸 뒤 **dev 서브에이전트**(`Agent` 도구, `dev-sonnet`/`dev-haiku`)에 맡기고 결과를 판정한다(D-029 개정). 티켓 없는 1파일 이하 게이트 픽스도 서브에이전트(Haiku)로 하고 REV 에 "PM 서브에이전트 수정" 한 줄. 예외: PO 직접 지시. 디스패치 순서는 `../inbox/dev.md`, 파일이 겹치지 않는 티켓만 병렬.
- 커밋 주체는 Claude. push는 PO 지시 시에만 (Q-004 확정 전까지 로컬 커밋 기본). **트렁크 `main` push 는 PO 실행(자동 모드 차단) — Pages 자동 배포.** 여러 티켓을 한 커밋에 묶을 때는 본문에 티켓별 파일 목록을 적는다 (AS-R007).
- 의사결정은 `docs/decisions.md`에 PO 발언 인용과 함께 기록하고, 작업은 `docs/history/YYYY-MM-DD.md`에 남긴다.

## 세션 시작 시퀀스

1. 브랜치 확인 — 지금 버전의 작업 브랜치 `release/vX.Y.Z` 인지, 트렁크는 `main` 인지부터 본다.
2. `docs/tickets/board.md` — need_review 우선. 리뷰어 초안은 없다 — PM 게이트·실화면 직접(U-33); 디자이너 `UX-TKT-###` 초안이 있으면 판정 입력으로.
3. `docs/history/` 최신 파일로 맥락 복원.
4. `../ASK.md` 에 PO 답변이 있으면 반영이 최우선.

## 도메인 유의사항

- gateway는 얇게 (라우팅·인증·티켓·헬스 집계·Work Manager 조회). 비즈니스 로직은 `services/`.
- 서비스 계약: 자체 README·Dockerfile·`/health`·API 문서·환경변수 문서. 정적 자산 계약은 D-005(제안됨) 참조.
- 외부 RTX5070 Ollama는 언제든 없을 수 있다 — 서비스는 Ollama 직접 의존 금지, graceful degradation 필수.
- 호스팅: 공개본은 GitHub Pages(정적, `main` 머지 시 자동 배포). 당분간 집 PC(.100) Docker(web + 선택 gateway + cloudflared) 가 같은 정적 빌드를 Cloudflare Tunnel 로 직접 서빙한다(D-037, `infra/home/`) — `/api` 는 GET 3개만 공개. 대표 도메인 workaround.co.kr 이전과 배포 파이프라인은 v2.0.0.
- 문서·커밋 메시지는 한국어 (트렁크 기준 이미 한국어화 완료).
