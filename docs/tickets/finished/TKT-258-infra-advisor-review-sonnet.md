문서 상태: 작성완료

# TKT-258 `[INFRA]` Advisor 실습 리뷰 기본 모델 Opus → Haiku

- 상태: finished · **P3 · v1.0.1** · 담당: dev 서브에이전트(Haiku).
- 근거: PO 2026-12-03 「이거 그냥 우리 코드상에서 바꿀 수 있지」 — 저장소 변수 대신 코드 기본값으로. API 키는 Max 구독자 월 크레딧($100)으로 충당. 1차는 Sonnet 이었으나 PO 2026-12-03 「기본값은 haiku로 해줘」 로 Haiku(r2).

## scope
- `tools/advisor-lab-review.py`, `tools/__tests__/advisor-lab-grade.test.py`.

## 완료 조건
- [x] 1. `tools/advisor-lab-review.py` 의 `DEFAULT_MODEL` 을 `"claude-haiku-5-5"` 로 (r1 Sonnet → r2 Haiku). `ADVISOR_REVIEW_MODEL` 환경변수 우선 동작은 그대로.
- [x] 2. 테스트의 기본 모델 기대값(`claude-opus-5-5`)을 `claude-sonnet-5-5` 로.
- [x] 3. 게이트: `python3 tools/__tests__/advisor-lab-grade.test.py` 10 통과 (파일명 하이픈 때문에 `-m unittest discover` 는 0개를 돌리고 OK 로 끝나는 무효 게이트 — 쓰지 않는다), `node --test tools/__tests__/*.test.mjs` 19 통과.

## 구현 내역
- `tools/advisor-lab-review.py`: `DEFAULT_MODEL` `"claude-opus-5-5"` → `"claude-sonnet-5-5"`. `ADVISOR_REVIEW_MODEL` 환경변수 우선 로직은 미변경.
- `tools/__tests__/advisor-lab-grade.test.py`: dry-run 기대값 `claude-opus-5-5` → `claude-sonnet-5-5`.
- 공유 파일: `docs/tickets/board.md` (작업 시작 시점에 이미 미커밋 변경 있음 — TKT-258 줄 이동만 추가 수정).

## 검증
- `python3 tools/__tests__/advisor-lab-grade.test.py -v` → Ran 10 tests, OK (exit 0). 참고: `python3 -m unittest discover -s tools/__tests__ -p 'advisor-lab-*.test.py'` 는 하이픈 파일명 때문에 0 tests 로 빠져 무효 — 티켓이 허용한 대로 파일 직접 실행.
- `node --test tools/__tests__/*.test.mjs` → tests 19, pass 19, fail 0.
- `git diff --check` → 이상 없음 (exit 0).
- 실제 API 호출 없음, API 키 미사용.

## 질문/에스컬레이션

## 리뷰 기록
- r1 통과 (2026-12-03, Sonnet) — [REV-TKT-258-r1](../../reviews/REV-TKT-258-r1.md)
- r2 통과 (2026-12-03, PO 지시로 Haiku) — [REV-TKT-258-r2](../../reviews/REV-TKT-258-r2.md)
