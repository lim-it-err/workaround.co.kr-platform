문서 상태: 작성완료

# TKT-251 `[FE]` styles.css 안 쓰는 규칙 지우기 + 토큰 한 곳으로

- 상태: finished · **P2 · v0.9.7** · 담당: dev 서브에이전트(Sonnet). 선행: TKT-249(JunctionMap 등 삭제 후 클래스 사용처 재판정).
- 근거: PO 「종합적으로 리팩토링까지」. `frontend/src/styles.css` 6,155줄은 티켓 순서로 덧붙인 기록이다. PM 감사에서 클래스 467개 중 약 145개가 `.vue`·`.js`·`index.html` 어디에도 없다(예: `archive-*`, `studio-*`, `blog-primary-*`, `wayfinding-bar`, `test-route-*`, `runtime-*`, `rail-*`, `dispatch-*`, `hero-panel`, `car-*`, `slice-*`, `signal-*`, `left-0/35/63/88`, `line-card/grid/cta`, `portal-header`, `queue-chip`, `rr-*`, `xfer`, JunctionMap 3242–3490 구역). 5655행에 두 번째 `:root`(`--line-a`).

## scope
- `frontend/src/styles.css` 만. (Advisor `platform.css` 는 모선 `:root` 를 대조하는 `platformTheme.spec.js` 가 있으니 `:root` 값은 **바꾸지 말고 위치만** 옮긴다.)

## 완료 조건
- [x] 1. 사용처 판정 스크립트를 `frontend/scripts/find-unused-css.mjs` 로 남긴다 — 클래스마다 `frontend/src/**/*.{vue,js,mjs}`·`index.html` 에서 리터럴 검색, 동적 조합(`` `line-${x}` ``, `:class` 객체 키, `classList.add`)을 접두어 화이트리스트로 처리. 출력 = 미사용 클래스 목록.
- [x] 2. 미사용 규칙 삭제. 선택자 목록에 쓰는 클래스와 안 쓰는 클래스가 섞이면 안 쓰는 쪽만 뺀다. 삭제 전후 줄 수 기록.
- [x] 3. 두 번째 `:root`(5655) 를 첫 토큰 블록으로 합친다. 값 변화 0.
- [x] 4. **시각 회귀 0**: 삭제 전 빌드와 후 빌드로 1440·375 × {환승 홀, 밥상, 여행, 톤 도구, 심(택시), ETS2, lite 환승 홀} 캡처를 떠서 픽셀 비교(차이 0 또는 차이 화면 캡처 첨부 + 이유). `docs/tickets/captures/TKT-251/`.
- [x] 5. `npm --prefix frontend run build`, `npm --prefix frontend run e2e:all`, advisor `npx vitest run src/app/platformTheme.spec.js` 통과, `git diff --check`.

## 구현 메모
- 컴포넌트별로 파일을 쪼개는 재배치는 **이 티켓에서 하지 않는다**(다음 버전 후보). 이번엔 삭제와 토큰 병합만.

## 질문/에스컬레이션
- (없음)

## 구현 내역
- **줄 수**: styles.css 6,155 → 4,325 (−1,830줄). CSS 번들 152.14 kB → 126.70 kB.
- **스크립트** `frontend/scripts/find-unused-css.mjs` (postcss 파서): 클래스별로 `src/**/*.{vue,js,mjs}`(테스트·e2e 제외)·`index.html` 에서 단어 리터럴 검색. 동적 접두어(`x-${}`, `'x-' +`)는 자동 수집해 그 접두어로 시작하는 클래스는 「보류」. `--prune` 으로 삭제본을 쓴다. `:not()` 안의 클래스는 판정에서 제외, 복합 선택자에 미사용 클래스가 하나라도 있으면 그 선택자만 뺀다(선택자 목록 일부 생존 시 규칙 유지).
- **삭제**: 미사용 클래스 164개, 선택자 451개 (archive-*, studio-*, blog-primary-*, test-route-*, runtime-*, rail-*, dispatch-*, hero-panel, car-*, slice-*, signal-*, left-0/35/63/88, line-card/grid/cta, portal-header, queue-chip, rr-*, xfer, JunctionMap 구역·`junction-map*` 등, fade-* 트랜지션 클래스(`<Transition name>` 사용처 없음 확인)). 안 쓰는 `@keyframes mapPulse` 와, 지운 구역의 고아 주석(JunctionMap·미스터리 트레인·모바일 재배치 하위 주석 등) 정리.
- **보류 5**: post-footer-nav, post-header, post-lead, post-meta-line, post-tags — 소스에 `post-${…}` 동적 접두어가 있어 판정 불가로 남김(PM 판단 요망, 지우면 가능한 추가 감소 있음).
- **토큰**: 5655행 두 번째 `:root`(`--line-a`, `--line-a-text`) 를 첫 `:root` 의 `--line-v-text` 뒤로 합침, 값 변화 0. `.line-a` 규칙은 사용처가 없어(데이터에 `line-a` 없음) 삭제 — 변수 정의만 남음.
- **시각 회귀**: 삭제 전(HEAD) vs 후 root-base 빌드를 별도 preview(4190/4191)로 띄워 15화면(환승 홀·lite 환승 홀·밥상·여행·블로그 지구·블로그·스튜디오·시뮬 허브·택시·ETS2·Work·엘리베이터·런타임·lite 밥상·lite 여행) × {1440, 375} × {다크, 라이트} = 60장 fullPage 비교. 52장 차이 0, 시계 고정 재촬영으로 blog/studio 의 72px(상단 시계)도 0. 차이가 남은 건 hall·lite hall 8장 — 삭제 전 두 번 촬영끼리도 같은 영역(y≈540 한 줄, 부팅 로그 타이핑)에서 2,000~5,000px 달라지는 비결정 노이즈이고 삭제 후 차이도 같은 bbox·같은 규모(`captures/TKT-251/pixel-compare.txt`). 캡처(후, 다크 30장)는 `docs/tickets/captures/TKT-251/`.
- 공유 파일: 없음. 다른 티켓 캡처 덮어쓰기 없음(git status 확인).
- 확신 없는 점: (1) hall 의 비결정 구간 때문에 해당 한 줄은 픽셀로는 증명 못 함 — 규칙 삭제가 그 줄에 영향을 줬다면 hall 다른 영역도 달라졌을 텐데 bbox 가 노이즈와 동일. (2) 상호작용 상태(hover·모달·토스트·열린 패널)는 정적 캡처에 안 잡히므로 e2e 의존. (3) 동적 클래스가 소스가 아닌 서버 응답(API)에서 오면 놓칠 수 있음 — 소스에 그런 경로 없음.

## 검증
- `npm --prefix frontend run build` OK (index css 126.70 kB), `--base=/workaround.co.kr-platform/` 빌드 OK.
- unit `node --test $(find src -name "*.test.mjs")`: 56 pass / 0 fail.
- `npm --prefix frontend run e2e:all`: **pass 150 / skip 20 / fail 0** (skip 20 = WritingStudio 14 + ToneTools 2 등 러너 전제상 기존 skip, 삭제 전 값은 미측정).
- advisor `npx vitest run src/app/platformTheme.spec.js`: 4 pass.
- `git diff --check` 0.
- 픽셀 비교: 위 구현 내역 (60장, 52장 0 / hall 계열 8장은 노이즈 동급).

## 리뷰 기록
- r1 **통과 → finished** (PM, 2026-11-29) — `docs/reviews/REV-TKT-251-r1.md`.
-
