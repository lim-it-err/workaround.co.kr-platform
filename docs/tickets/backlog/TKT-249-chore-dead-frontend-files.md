문서 상태: 작성완료

# TKT-249 `[FE]` 안 쓰는 프런트 파일·빌드 산출물·옛 샘플 서비스 지우기

- 상태: backlog · **P2 · v0.9.7** · 담당: dev 서브에이전트(Sonnet) · 브랜치 `codex/v0.9.7`(작업 폴더 `workaround.co.kr-platform`). 선행: TKT-248(같은 줄 — e2e:all 포트 공유).
- 근거: PO 2026-11-29 「한 번 보기 좋게 코드 정리 한번하자 종합적으로 리팩토링까지」. PM 조사(2026-11-29, 읽기 전용 감사)에서 import·router·template·e2e 어디에서도 참조되지 않는 파일을 찾았다. **동작 변화 0 이 목표.**

## scope
- 삭제: `frontend/src/components/VoyagePrepView.vue`(TKT-127 로 대체), `frontend/src/components/JunctionMap.vue`(TKT-219 hall/ 로 대체), `frontend/src/components/voyageArchiveState.js`.
- 자기 파일 안에서만 쓰는 export 를 내부 상수로: `ANY_LABEL`(`lite/litePantry.js`), `contextTags`(`data/pantry/index.js`), `dayLines`/`dayRow`(`lite/liteVoyage.js`) — 테스트가 import 하면 그대로 둔다.
- 추적 중인 빌드 산출물 `services/sample-spring-service/target/**` 를 `git rm --cached` 하고 `.gitignore` 에 `**/target/`.
- `services/sample-python-service/` 삭제(문서상 legacy, compose·CI·gateway 미참조 — 삭제 전에 `grep -rn sample-python` 로 재확인, 참조가 docs 뿐인지 구현 내역에 적기).
- **하지 말 것**: `frontend/src/data/taste/*.json`·`data/discovery/topics.json`(TKT-065/067 backlog 용 보관 데이터), `styles.css`(TKT-251), README·docs(TKT-250), `sample-spring-service` 소스(compose·gateway 가 쓴다).

## 완료 조건
- [ ] 1. 위 파일 삭제 후 각 파일명이 `git grep` 에서 docs/history·finished 티켓 외에는 0건.
- [ ] 2. `npm --prefix frontend run build` 통과, 번들 크기 전후 한 줄 기록.
- [ ] 3. `npm --prefix frontend run e2e:all` 통과(전과 같은 pass/skip 수), `node --test frontend/src/**/*.test.mjs` 해당분 통과, `git diff --check`.
- [ ] 4. `git status` 에 `target/` 산출물이 다시 안 뜬다(`mvn -q -f services/sample-spring-service package` 후 확인).

## 질문/에스컬레이션
- (없음)

## 구현 내역
-

## 리뷰 기록
-
