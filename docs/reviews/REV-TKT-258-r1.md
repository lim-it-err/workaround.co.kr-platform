문서 상태: 작성완료

# REV-TKT-258-r1 — Advisor 실습 리뷰 기본 모델 Sonnet

- 판정: **통과** (블로커 0) · 2026-12-03 · PM 직접 게이트.
- 구현: dev 서브에이전트(Haiku). scope 2파일만 변경.

## 검증
- `git diff -- tools/`: `tools/advisor-lab-review.py:15` `DEFAULT_MODEL = "claude-sonnet-5-5"`, `tools/__tests__/advisor-lab-grade.test.py:144` 기대값 동일 갱신. `ADVISOR_REVIEW_MODEL` 우선 로직(`:150`) 그대로.
- `python3 tools/__tests__/advisor-lab-grade.test.py` → Ran 10 tests, OK.
- `node --test tools/__tests__/*.test.mjs` → pass 19 / fail 0.
- 모델 ID `claude-sonnet-5-5` 는 현행 Claude 5 계열 Sonnet ID. 요청 형태(`max_tokens 8000`, thinking 미지정, 샘플링 파라미터 없음)는 Sonnet 5.5 에서도 유효.
- 실제 API 호출은 이 리뷰에서 하지 않았다 — PO 머지 후 `lab/s7-parcel-01` 재실행으로 확인 예정.

## 지적
- [제안] 티켓 게이트 문구 `python3 -m unittest discover -p 'advisor-lab-*.test.py'` 는 하이픈 파일명 때문에 0개 실행 후 OK — 무효 게이트. 파일 직접 실행으로 판정했다. 이후 티켓에는 직접 실행 명령을 쓴다. → 반영: TKT-258 완료 조건 3의 게이트 문구를 직접 실행 명령으로 고침(같은 커밋).
