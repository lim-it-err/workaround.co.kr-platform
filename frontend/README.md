# 프런트엔드

개인 플랫폼의 최종 사용자 UI를 담는 Vue 애플리케이션이다.

## 방향

- 서울 지하철 환승 허브 감각의 서비스 포털을 목표로 한다.
- 메인 화면은 실제 기능을 직접 수행하는 대시보드가 아니라, 각 기능 페이지로 이동시키는 라우터형 허브를 우선 기준으로 삼는다.
- 각 기능 화면은 환승 홀에서 한 단계 더 들어간 개별 페이지로 연다.
- UI 작업 전에는 `docs/frontend-ux.md` 를 먼저 읽는다.
- 세부 UI/UX 기준과 review 진행 상황은 `design/README.md` 와 관련 `design/*.md` 를 우선 기준으로 읽는다.
- `frontend/src/App.vue` 는 셸(상단바·보기 전환·페이지 스위치, 약 370줄)이고, 화면은 `components/pages/*View.vue`·`components/*.vue`, 공통 동작은 `composables/use*.js`(라우팅 `usePageRouting.js`, lite 키 `useLiteKeys.js` 등), 데이터는 `data/` 에 있다(v0.8.3 App.vue 분해). 스타일은 `frontend/src/styles.css` 한 파일.

## 화면 경로

주소 규칙의 기준은 `frontend/src/staticRouting.js` 다.

| 경로 | 화면 | 비고 |
|---|---|---|
| `/` | 스플래시 → 환승 홀 | |
| `/voyage` | 여행 | |
| `/pantry` | 자취 밥상 | |
| `/daily5` | 일일 5지 | |
| `/sim` | 격납고 | 엘리베이터 `/elevator`·심야 택시 `/taxi` |
| `/ets2` | 유로트럭 뷰어 | 공개본은 샘플 화면 |
| `/ets2/dev` | 유로트럭 개발자 | 정적 모드에서 잠김 |
| `/work` | 운영 노트(Work Manager) | 정적 모드에서도 열림(D-033), 명령 실행은 보호 |
| `/runtime` | Runtime Board | 정적 모드에서 잠김 |
| `/blog`·`/blog/*`·`/blog-district`·`/studio` | 블로그 | 운행 중단(D-031) — 환승 홀로 돌아감 |

- `?view=lite` 는 lite 보기다. 여행·자취 밥상·운영 노트만 전용 lite 화면이 있고, 나머지는 기본 화면 그대로(D-038).
- Developer Advisor 는 별도 앱(`services/advisor/frontend`)이고 `/advisor/` 로 연다.
- 정적 모드: base 경로가 `/` 가 아니거나 `VITE_STATIC_MODE=true` 일 때. 공개 Pages 빌드가 이 모드다.

## 로컬 개발 기준

- Vite 개발 서버는 기본적으로 `http://localhost:7000` 을 사용한다.
- 사용자 기본 흐름 확인은 `http://localhost:7000/` 에서 본다. 특정 화면은 위 경로로 바로 연다(예: `http://localhost:7000/daily5`).
- `/advisor` 는 Advisor dev 서버(5173)로 프록시한다. 꺼져 있으면 한국어 안내 한 장(503)이 뜬다(TKT-248).
- `/api` 요청은 로컬 게이트웨이 `http://localhost:8080` 으로 프록시한다.

## 로컬 Node / npm 기준 (macOS)

- 기준선은 `Node.js 20+` 와 함께 설치되는 `npm`, `npx` 가 PATH 에 잡힌 상태다. 확인: `node --version && npm --version`.
- 저장소 루트에서 실행한다.

```bash
npm --prefix frontend install
npm --prefix frontend run dev -- --host 0.0.0.0 --port 7000
npm --prefix frontend run build
tools/local-start.sh all     # 메인 7000 + 게이트웨이 8080 + Advisor 5173 을 백그라운드로
tools/local-stop.sh --dry-run  # 내릴 대상만 출력
tools/local-stop.sh          # 한 번에 내리기
```

- `tools/local-start.sh [main|advisor|all]` 의 자세한 동작은 루트 `README.md` 의 「테스트 / 커버리지」 절을 본다.

## 게이트

PM 판정과 PR 전에 저장소 루트에서 돌린다.

```bash
npm --prefix frontend run build     # 빌드
npm --prefix frontend run e2e:all   # 전체 E2E — 파일별 전제(preview 포트·dist·advisor 합치기)를 러너가 맞춘다
```

- `node --test *.e2e.mjs` 일괄 실행은 게이트가 아니다(전제가 파일마다 다르다). 단위 테스트는 `frontend/src/**/*.test.mjs` 를 `node --test` 로 돌린다.
- 공개본은 GitHub Pages(`main` 머지 시 `.github/workflows/deploy-github-pages.yml` 이 이 앱과 Advisor 를 Pages base 로 빌드)다. 로컬 `localhost:7000` 은 개발 서버라 공개본과 같은 의미로 다루지 않는다 — 공개본과 같은 화면은 루트 `README.md` 의 「비행기에서」 절처럼 Pages base 로 빌드해 본다.
