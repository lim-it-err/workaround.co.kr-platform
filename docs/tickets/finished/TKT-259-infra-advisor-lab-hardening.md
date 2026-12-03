문서 상태: 작성완료

# TKT-259 `[INFRA]` Advisor 실습 채점 — 악성 입력 보강 (심볼릭 링크·묵은 결과·호출 수 상한)

- 상태: finished · **P2 · v1.0.1** · 담당: dev 서브에이전트(Sonnet).
- 근거: PO 2026-12-03 「악성 유저들이 이상한 값을 집어넣을 경우를 검토해줘」. PM 검토에서 확인된 3건(아래). 실습 브랜치(`lab/**`)의 파일은 전부 학습자가 만든 값이라 믿지 않는다.

## scope
- `tools/advisor-lab-review.py`, `tools/__tests__/advisor-lab-grade.test.py`, `.github/workflows/advisor-lab.yml`.

## 발견 (PM 재현)
1. **심볼릭 링크로 미션 밖 파일 읽기** — `review.py` 는 `src/main` 파일만 realpath 검사하고, `.advisor/mission.json`·`.grade/result.json` 은 그대로 연다. 학습자가 `mission.json` 을 러너의 아무 JSON 파일로 가는 심볼릭 링크로 커밋하면 그 내용이 프롬프트에 실려 모델 응답(`review.md`, 공개 브랜치에 커밋)으로 새어 나갈 수 있다. 스크래치 재현: 링크된 바깥 JSON 의 title 이 프롬프트에 그대로 들어감.
2. **묵은·위조 결과로 리뷰 호출** — publish 잡 「채점 결과 배치」 는 artifact 에 result.json 이 있을 때만 덮어쓴다. 없으면 브랜치에 학습자가 커밋해 둔 `.grade/result.json`(심볼릭 링크 포함)이 남고, 「Claude 리뷰」 는 `-f` 만 보고 그것으로 API 를 부른다.
3. **호출 수 상한 없음** — 첫 push 는 `labs/advisor` 전체를 미션으로 잡는다. 미션 폴더를 수십 개 만들어 push 하면 그 수만큼 API 호출(크레딧 소진).

## 완료 조건
- [x] 1. `review.py`: `mission.json`·`result.json` 을 열기 전 — 경로 자체나 상위 폴더(`.advisor`·`.grade`) 가 심볼릭 링크면 거부하고, realpath 가 `mission_dir` realpath 안이어야 한다. `mission_dir` 자체가 심볼릭 링크여도 거부. 거부 시 API 를 부르지 않고 stdout 한 줄(「리뷰 건너뜀: 안전하지 않은 경로」), review.md 미생성, 종료 코드 0. 파일 크기 상한(mission.json 256KB, result.json 1MB) 초과도 같은 처리.
- [x] 2. `review.py`: `mission.json` 의 `id` 가 `mission_dir` 폴더 이름과 다르거나 `[A-Za-z0-9-]` 밖 문자면 같은 처리(건너뜀).
- [x] 3. 워크플로 「채점 결과 배치」: 미션마다 먼저 `rm -rf -- "$dir/.grade/result.json" "$dir/.grade/review.md"` 로 브랜치에 있던 값을 지운 뒤 artifact 것을 놓는다(이번 실행 결과만 남음). 「Claude 리뷰」 는 이번 실행이 놓은 result.json 이 있을 때만(기존 `-f` 조건이 이제 이를 보장) — 추가로 `[ ! -L ... ]` 확인.
- [x] 4. 워크플로 「Claude 리뷰」: 한 실행에서 리뷰하는 미션 수를 **최대 3개**로(넘으면 「리뷰 상한 3 — 나머지 건너뜀」 한 줄). 상한은 스크립트 상단 변수 하나.
- [x] 5. 테스트 추가(`advisor-lab-grade.test.py`): ①mission.json 이 심볼릭 링크 → 건너뜀·review.md 없음·opener 미호출 ②`.grade` 폴더가 심볼릭 링크 → 동일 ③id 불일치 → 동일 ④정상 경로 회귀(기존 테스트 그대로 통과).
- [x] 6. 게이트: `python3 tools/__tests__/advisor-lab-grade.test.py` 전부 통과(개수 보고), `node --test tools/__tests__/*.test.mjs` 19 통과, 워크플로 YAML 파싱(`python3 -c "import yaml..."` 가 없으면 `ruby -ryaml` 또는 `npx --yes yaml-lint` 대신 `node -e` 로 js-yaml 이 있으면 그것) — 파싱 수단이 없으면 그 사실을 적는다.

## 범위 밖 (알려진 한계, README 에 이미 「연습용 채점」)
- 학습자는 `pom.xml`·테스트·`mission.json` 루브릭을 고쳐 점수를 부풀릴 수 있다 — 채점 결과는 자기 연습용이고 공식 점수가 아니다.
- 현재 `lab/**` push 권한자는 PO 1명(협업자 1, 공개 저장소·포크 PR 은 트리거 안 됨).

## 질문/에스컬레이션

## 구현 내역
- `review.py`: `safe_json()` 신설 — mission_dir·`.advisor`/`.grade`·파일이 심볼릭 링크면, realpath 가 mission_dir 밖이면, 크기 상한(256KB/1MB)을 넘으면, JSON 이 깨졌으면 `Unsafe` → stdout 「리뷰 건너뜀: 안전하지 않은 경로」, 종료 0, API·review.md 없음. 이 검사는 dry-run·키 없음 분기보다 앞에 있다. `id` 는 폴더 이름과 같고 `[A-Za-z0-9-]` 만 허용. result.json 은 없으면 None(기존 동작), 있으면 같은 검사.
- 워크플로 「채점 결과 배치」: 미션마다 `rm -rf -- .grade/result.json .grade/review.md` 후 artifact 배치. 「Claude 리뷰」: `-f` 에 `! -L` 추가, `MAX_REVIEWS=3`(스크립트 상단 변수) 초과 시 「리뷰 상한 3 — 나머지 건너뜀」 출력 후 중단.
- 테스트 5개 추가(mission.json 링크·`.grade` 링크·id 불일치/문자 위반·크기 초과·mission_dir 링크). 가짜 opener 로 호출 시 AssertionError, 실제 키 없음(가짜 값만 환경에 설정).
- 기존 미커밋 변경(DEFAULT_MODEL = claude-haiku-5-5) 유지. 공유 파일: tools/advisor-lab-review.py·tools/__tests__/advisor-lab-grade.test.py.
- 확신 낮음: `rm -rf` 가 `.grade` 가 심볼릭 링크 디렉터리일 때 링크 너머 파일을 지울 수 있다 — 브랜치 체크아웃 안이라 러너 외부 영향은 없으나 `.grade` 자체 링크 검사는 review.py 쪽에만 있음. `[반박]` 없음.

## 검증
- `python3 tools/__tests__/advisor-lab-grade.test.py`: Ran 14 tests OK (기존 9 + 신규 5)
- `node --test tools/__tests__/*.test.mjs`: tests 19 / pass 19 / fail 0
- 워크플로 YAML: `ruby -ryaml` 파싱 성공
- `git diff --check`: 출력 없음

## 리뷰 기록
- r1 통과 (2026-12-03) — [REV-TKT-259-r1](../../reviews/REV-TKT-259-r1.md). PM 서브에이전트 수정 1줄(`.grade` 링크 제거) 포함.
