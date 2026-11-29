문서 상태: 작성완료

# TKT-249 `[FE]` 안 쓰는 프런트 파일·빌드 산출물·옛 샘플 서비스 지우기

- 상태: finished · **P2 · v0.9.7** · 담당: dev 서브에이전트(Sonnet) · 브랜치 `codex/v0.9.7`(작업 폴더 `workaround.co.kr-platform`). 선행: TKT-248(같은 줄 — e2e:all 포트 공유).
- 근거: PO 2026-11-29 「한 번 보기 좋게 코드 정리 한번하자 종합적으로 리팩토링까지」. PM 조사(2026-11-29, 읽기 전용 감사)에서 import·router·template·e2e 어디에서도 참조되지 않는 파일을 찾았다. **동작 변화 0 이 목표.**

## scope
- 삭제: `frontend/src/components/VoyagePrepView.vue`(TKT-127 로 대체), `frontend/src/components/JunctionMap.vue`(TKT-219 hall/ 로 대체), `frontend/src/components/voyageArchiveState.js`.
- 자기 파일 안에서만 쓰는 export 를 내부 상수로: `ANY_LABEL`(`lite/litePantry.js`), `contextTags`(`data/pantry/index.js`), `dayLines`/`dayRow`(`lite/liteVoyage.js`) — 테스트가 import 하면 그대로 둔다.
- 추적 중인 빌드 산출물 `services/sample-spring-service/target/**` 를 `git rm --cached` 하고 `.gitignore` 에 `**/target/`.
- `services/sample-python-service/` 삭제(문서상 legacy, compose·CI·gateway 미참조 — 삭제 전에 `grep -rn sample-python` 로 재확인, 참조가 docs 뿐인지 구현 내역에 적기).
- **하지 말 것**: `frontend/src/data/taste/*.json`·`data/discovery/topics.json`(TKT-065/067 backlog 용 보관 데이터), `styles.css`(TKT-251), README·docs(TKT-250), `sample-spring-service` 소스(compose·gateway 가 쓴다).

## 완료 조건
- [x] 1. 위 파일 삭제 후 각 파일명이 `git grep` 에서 docs/history·finished 티켓 외에는 0건.
- [x] 2. `npm --prefix frontend run build` 통과, 번들 크기 전후 한 줄 기록.
- [x] 3. `npm --prefix frontend run e2e:all` 통과(전과 같은 pass/skip 수), `node --test frontend/src/**/*.test.mjs` 해당분 통과, `git diff --check`.
- [x] 4. `git status` 에 `target/` 산출물이 다시 안 뜬다(`mvn -q -f services/sample-spring-service package` 후 확인).

## 질문/에스컬레이션
- (없음)

## 구현 내역
- 삭제: `VoyagePrepView.vue`(619줄)·`JunctionMap.vue`(346)·`voyageArchiveState.js`(48) = 1,013줄. 소스 참조 0건(남은 언급은 `.agents/*.md`·`design/`·`docs/reviews`·styles.css 주석뿐 — 이 티켓 scope 밖이라 유지).
- `export` 제거(내부 상수/함수화): `ANY_LABEL`(litePantry.js)·`contextTags`(pantry/index.js)·`dayLines`/`dayRow`(liteVoyage.js). `*.test.mjs`·`*.e2e.mjs` import 0건 확인.
- `services/sample-python-service/` 삭제(app.py 등 81줄). 사전 `git grep sample-python`: 참조는 README.md:143·docs/service-policy.md·docs/steering.md·services/README.md·finished/started 티켓·history 의 설명뿐, compose·CI·gateway·tools 0건. README·services/README 의 언급은 TKT-250 몫이라 남김.
- `services/sample-spring-service/target/**`(3파일) `git rm --cached`, `.gitignore` 에 `**/target/` 추가(기존 `gateway/target/` 유지).
- 번들 전후 동일(미사용 컴포넌트는 원래 번들 밖): root build css 152.14 kB / js 412.71 kB(gzip 143.11) -> 동일. Pages base js 412.88 kB(gzip 143.17).
- 7000 vite dev: 삭제 후 `/`·`/src/App.vue` 200, main.log 에 error 0건(HMR 갱신만).
- 공유 파일 없음. captures PNG 변경 없음.

## 검증
- 완료 조건 1: `git grep` VoyagePrepView|JunctionMap|voyageArchiveState — frontend/services/gateway/tools/.github 0건(styles.css 주석 1줄 "JunctionMap — 환승 홀 노선도" 만, 주석이라 유지).
- build 2종 통과(위 크기). `node --test` unit 56 pass / 0 fail / 0 skip. `e2e:all` pass 150 / skip 20 / fail 0 (BlogTone 2·HallV09 2·WritingStudio 14·ToneTools 2 skip — 러너가 환경 전제로 스킵하는 기존 항목). `git diff --check` 0.
- 완료 조건 4: JDK 21 로 `mvn -q -f services/sample-spring-service package` 성공 후 `git status` 에 target 미노출(JDK17 은 pom java.version 21 이라 실패 — 환경 사유).

## 리뷰 기록
- r1 **통과 → finished** (PM, 2026-11-29) — `docs/reviews/REV-TKT-249-r1.md`.
-
