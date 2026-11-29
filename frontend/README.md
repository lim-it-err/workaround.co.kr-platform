# 프런트엔드

개인 플랫폼의 최종 사용자 UI를 담는 Vue 애플리케이션이다.

## 방향

- 서울 지하철 환승 허브 감각의 서비스 포털을 목표로 한다.
- 메인 화면은 실제 기능을 직접 수행하는 대시보드가 아니라, 각 기능 페이지로 이동시키는 라우터형 허브를 우선 기준으로 삼는다.
- 실제 `Elevator`, `Work Manager`, `Runtime` 상세 화면은 한 단계 더 들어간 개별 페이지에서만 노출한다.
- UI 작업 전에는 `docs/frontend-ux.md` 를 먼저 읽는다.
- 세부 UI/UX 기준과 review 진행 상황은 `design/README.md` 와 관련 `design/*.md` 를 우선 기준으로 읽는다.
- 현재 더미 프로토타입의 1차 구현은 `frontend/src/App.vue` 와 `frontend/src/styles.css` 에 있다.

## 로컬 개발 기준

- Vite 개발 서버는 기본적으로 `http://localhost:7000` 을 사용한다.
- 사용자 기본 흐름 확인은 `http://localhost:7000/` 에서 본다.
- UI 검수와 빠른 확인은 `http://localhost:7000/test` 를 기본 테스트 경로로 사용한다.
- 테스트 경로에서는 스플래시를 건너뛰고 검수용 안내 패널이 먼저 보인다.
- `/test` 의 검수 더미는 `/` 기본 경로의 실제 API 연결 포털을 대체하지 않는다.
- 필요하면 `http://localhost:7000/test?view=junction`, `?view=elevator`, `?view=work`, `?view=runtime` 처럼 특정 화면으로 바로 진입한다.
- `v0.5.0` 가상 시안은 기존 `/test` 와 섞지 않고 `http://localhost:7000/test/v0-5-0/junction` 아래에 둔다.
- `v0.5.0` 프로토타입 하위 경로는 `taxi`, `ops`, `signals` 로 분리한다.
- `/api` 요청은 로컬 게이트웨이 `http://localhost:8080` 으로 프록시한다.

## 로컬 Node / npm 기준 (macOS)

- 기준선은 `Node.js 20+` 와 함께 설치되는 `npm`, `npx` 가 PATH 에 잡힌 상태다. 확인: `node --version && npm --version`.
- 저장소 루트에서 실행한다.

```bash
npm --prefix frontend install
npm --prefix frontend run dev -- --host 0.0.0.0 --port 7000
npm --prefix frontend run build
tools/local-start.sh all     # 메인 7000 + 게이트웨이 8080 + Advisor 5173 을 백그라운드로
tools/local-stop.sh          # 한 번에 내리기
```

- `tools/local-start.sh [main|advisor|all]` 의 자세한 동작은 루트 `README.md` 의 「테스트 / 커버리지」 절을 본다.

## 릴리즈 기준

- `http://localhost:7000` 은 `v0.2.0` 부터 오케스트레이터가 검토하는 통합 결과물 진입점이다.
- 현재 개별 개발 포트와 `localhost:7000` 을 같은 의미로 다루지 않는다.
