# REV-TKT-250-r1 — Windows 전용 스크립트 정리 + 맥 기준 문서

- 판정: **통과** (블로커 0) · PM · 2026-11-29 · 구현 dev-sonnet

## PM 직접 실행
- `node --test tools/__tests__/*.test.mjs` → pass 19 / fail 0.
- 포팅한 버전 검사: 실제 PR #17 제목·본문 → exit 0, 같은 본문을 CRLF 로 → exit 0, 제목만 `[v0.9.7]` 로 → exit 1.
- `pr-version-guard.yml`: `shell: pwsh` + .ps1 → `actions/setup-node@v4`(20) + `node tools/check-pr-version-metadata.mjs`, 환경변수 `PR_TITLE`·`PR_BODY` 불변. 실 CI 판정은 v0.9.7 PR 에서 확인.
- `ls tools/*.ps1` → 0. 문서 인코딩 검사(새 규칙: UTF-8 엄격·mojibake 없음·BOM 선택) → 실패 12건(옛 티켓, 목록은 티켓 구현 내역) — 고치지 않음, CI 미포함.
- advisor playwright 전용 포트 5174(로컬 5173 과 분리): 구현자가 로컬 서버 켜진 상태로 76 passed. PM 재실행은 TKT-253 판정 때 함께(지금 253 구현자가 같은 포트를 쓰는 중).

## PM 결정 (구현 중 질문 2건)
- backlog TKT-010·011·021 의 완료된 검증 로그 속 옛 .ps1 명령은 역사 기록 — 보존.
- 문서 BOM 강제 규칙 폐지(PowerShell 시절 유산). `docs/ticket-policy.md`·`docs/tickets/README.md` 문구 「UTF-8(BOM 선택)」.

## 지적
- [제안] mojibake 12건(옛 티켓) 복원은 원문 출처가 없으면 불가 — 그대로 둠.
