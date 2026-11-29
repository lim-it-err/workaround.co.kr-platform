문서 상태: 작성완료

# TKT-251 `[FE]` styles.css 안 쓰는 규칙 지우기 + 토큰 한 곳으로

- 상태: backlog · **P2 · v0.9.7** · 담당: dev 서브에이전트(Sonnet). 선행: TKT-249(JunctionMap 등 삭제 후 클래스 사용처 재판정).
- 근거: PO 「종합적으로 리팩토링까지」. `frontend/src/styles.css` 6,155줄은 티켓 순서로 덧붙인 기록이다. PM 감사에서 클래스 467개 중 약 145개가 `.vue`·`.js`·`index.html` 어디에도 없다(예: `archive-*`, `studio-*`, `blog-primary-*`, `wayfinding-bar`, `test-route-*`, `runtime-*`, `rail-*`, `dispatch-*`, `hero-panel`, `car-*`, `slice-*`, `signal-*`, `left-0/35/63/88`, `line-card/grid/cta`, `portal-header`, `queue-chip`, `rr-*`, `xfer`, JunctionMap 3242–3490 구역). 5655행에 두 번째 `:root`(`--line-a`).

## scope
- `frontend/src/styles.css` 만. (Advisor `platform.css` 는 모선 `:root` 를 대조하는 `platformTheme.spec.js` 가 있으니 `:root` 값은 **바꾸지 말고 위치만** 옮긴다.)

## 완료 조건
- [ ] 1. 사용처 판정 스크립트를 `frontend/scripts/find-unused-css.mjs` 로 남긴다 — 클래스마다 `frontend/src/**/*.{vue,js,mjs}`·`index.html` 에서 리터럴 검색, 동적 조합(`` `line-${x}` ``, `:class` 객체 키, `classList.add`)을 접두어 화이트리스트로 처리. 출력 = 미사용 클래스 목록.
- [ ] 2. 미사용 규칙 삭제. 선택자 목록에 쓰는 클래스와 안 쓰는 클래스가 섞이면 안 쓰는 쪽만 뺀다. 삭제 전후 줄 수 기록.
- [ ] 3. 두 번째 `:root`(5655) 를 첫 토큰 블록으로 합친다. 값 변화 0.
- [ ] 4. **시각 회귀 0**: 삭제 전 빌드와 후 빌드로 1440·375 × {환승 홀, 밥상, 여행, 톤 도구, 심(택시), ETS2, lite 환승 홀} 캡처를 떠서 픽셀 비교(차이 0 또는 차이 화면 캡처 첨부 + 이유). `docs/tickets/captures/TKT-251/`.
- [ ] 5. `npm --prefix frontend run build`, `npm --prefix frontend run e2e:all`, advisor `npx vitest run src/app/platformTheme.spec.js` 통과, `git diff --check`.

## 구현 메모
- 컴포넌트별로 파일을 쪼개는 재배치는 **이 티켓에서 하지 않는다**(다음 버전 후보). 이번엔 삭제와 토큰 병합만.

## 질문/에스컬레이션
- (없음)

## 구현 내역
-

## 리뷰 기록
-
