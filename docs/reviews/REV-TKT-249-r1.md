# REV-TKT-249-r1 — 안 쓰는 프런트 파일·산출물·옛 샘플 삭제

- 판정: **통과** (블로커 0) · PM · 2026-11-29 · 구현 dev-sonnet

## PM 직접 실행
- `npm --prefix frontend run build` → `index-*.js 412.71 kB (gzip 143.11)` — 삭제 파일은 원래 번들 밖이라 크기 불변(예상대로).
- `npm --prefix frontend run e2e:all` → 「[e2e] 전체 통과 — pass 150 / skip 20 / fail 0」 (v0.9.6 PM 게이트와 같은 숫자).
- `git grep VoyagePrepView|JunctionMap.vue|voyageArchiveState|sample-python -- frontend services infra .github gateway tools` → `services/README.md:25` 문서 한 줄뿐(TKT-250 몫).
- 삭제 1,017줄 / 추가 5줄. `services/sample-spring-service/target/` 추적 해제 + `.gitignore **/target/`.

## 지적
- [제안] `services/README.md:25`·루트 README 143 의 sample-python 언급 → TKT-250 에서 정리.
- [제안] `styles.css:3242` JunctionMap 주석·CSS 구역 → TKT-251.
