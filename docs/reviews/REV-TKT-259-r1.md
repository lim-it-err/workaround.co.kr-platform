문서 상태: 작성완료

# REV-TKT-259-r1 — Advisor 실습 채점 악성 입력 보강

- 판정: **통과** (블로커 0) · 2026-12-03 · PM 직접 게이트. 구현 dev 서브에이전트(Sonnet).

## 검증
- `python3 tools/__tests__/advisor-lab-grade.test.py` → Ran 14, OK (기존 9 + 신규 5: mission.json 링크·`.grade` 링크·id 불일치·result.json 크기 초과·mission_dir 링크, 모두 가짜 opener 미호출 확인).
- `node --test tools/__tests__/*.test.mjs` → pass 19 / fail 0.
- 워크플로 YAML: `ruby -ryaml` 파싱 OK.
- 「채점 결과 배치」 셸 블록을 스크래치에서 직접 실행: `.grade` → 바깥 폴더 심볼릭 링크 상태에서 바깥 `result.json` 은 그대로(`keep`), 미션 안에는 실제 폴더로 이번 결과만 놓임.
- 재현했던 발견 1(심볼릭 링크 mission.json 으로 바깥 JSON 이 프롬프트에 실림)은 `safe_json()` 으로 「리뷰 건너뜀: 안전하지 않은 경로」.

## 지적
- [중요 → 반영] 「채점 결과 배치」 의 `rm -rf`·`cp` 가 `.grade` 가 심볼릭 링크 폴더면 링크 너머를 지우고 쓸 수 있었다(구현자 자진 보고). PM 서브에이전트 수정(Haiku): `if [ -L "$dir/.grade" ]; then rm -f -- "$dir/.grade"; fi` 를 앞에 추가 — `.github/workflows/advisor-lab.yml:143-144`.
- [제안] 실제 Actions 실행 확인은 머지 후 `lab/s7-parcel-01` 재실행으로(키 등록 완료, 기본 모델 Haiku).

## 범위 밖 (알려진 한계)
- 학습자가 pom·테스트·루브릭을 고쳐 점수를 부풀리는 것은 막지 않는다 — 연습용 채점. 공식 점수로 쓰려면 채점 기준 파일을 `main` 에서 가져오는 별도 설계가 필요.
