# workaround.co.kr 플랫폼

작은 개인용 서비스를 모아 운영하고, 티켓 기반 자동화와 워커 실행 흐름을 붙일 수 있도록 설계한 개인 플랫폼 모노레포다.

## 지금 어디에 배포돼 있나

공개본은 **GitHub Pages**(정적) 에 있다. `main` 에 반영되면 자동 배포된다. 같은 정적 빌드를 집 PC(`.100`) 의 Docker(Caddy) 가 Cloudflare Tunnel 로 직접 서빙하는 구성도 갖췄다(D-037, TKT-220·222) — 이쪽은 `.100` 이 켜져 있을 때만 열리고, Pages 는 비상 주소로 유지한다. 도메인 이전은 v2.0.0(TKT-085).

- 주소: <https://lim-it-err.github.io/workaround.co.kr-platform/>
- 배포 확인: <https://lim-it-err.github.io/workaround.co.kr-platform/deployment.json> — 배포된 커밋 SHA·빌드 시각

| 화면 | 경로 | 비고 |
|---|---|---|
| 스플래시 → 환승 홀 | [`/`](https://lim-it-err.github.io/workaround.co.kr-platform/) | 노선도에서 모든 화면으로 |
| 여행 노선 | [`/voyage`](https://lim-it-err.github.io/workaround.co.kr-platform/voyage) | 중부유럽 2026 기록·결산 |
| 자취 밥상 | [`/pantry`](https://lim-it-err.github.io/workaround.co.kr-platform/pantry) | 오늘의 한 상·술 페어링 |
| 일일 5지 | [`/daily5`](https://lim-it-err.github.io/workaround.co.kr-platform/daily5) | 하루 5문제·둘 중 하나, 200문제 40일 순환(D-044) |
| 격납고 | [`/sim`](https://lim-it-err.github.io/workaround.co.kr-platform/sim) | 엘리베이터 `/elevator`·심야 택시 `/taxi` |
| 유로트럭 뷰어 | [`/ets2`](https://lim-it-err.github.io/workaround.co.kr-platform/ets2) | 지금은 샘플 화면(R2 연결 전) |
| 운영 노트 | [`/work`](https://lim-it-err.github.io/workaround.co.kr-platform/work) | Work Manager 첫 화면. 개발·운영 구조 공개(D-033), 명령 실행은 보호 |
| Developer Advisor | [`/advisor/`](https://lim-it-err.github.io/workaround.co.kr-platform/advisor/) | 별도 앱. 공개본은 연습 리뷰, LLM 리뷰는 로컬 모드만(D-039·D-041) |
| 유로트럭 개발자 | `/ets2/dev` | 보호 구역 — 공개본에서는 잠김 |
| Runtime Board | `/runtime` | 보호 구역 — 공개본에서는 잠김 |
| 블로그·글쓰기 | `/blog`·`/studio` | 운행 중단(D-031) — 환승 홀로 돌아감 |

- `?view=lite` 는 키보드 중심의 덜어 낸 보기(여행·자취 밥상·운영 노트, D-038).
- 깊은 주소는 경로별 `index.html` 복제로 HTTP 200 을 돌려주거나, 복제 불가능한 경로는 `404.html` 셸이 앱을 띄운다(TKT-177).

## 운영 방안 한눈에

아래 그림은 **v2.0.0 배포 파이프라인의 목표 구조**다(D-011 원안 + D-032 LLM 게이트). 방문자는 Cloudflare 까지만 오고, 집으로 가는 건 게이트를 지난 `/api/*` 요청뿐이다. 개발은 맥북에서, 코드는 GitHub 한 곳에서 관리한다.

지금(v1.0.0)은 이보다 단순하다: 공개본은 GitHub Pages 정적 빌드이고, 집 PC 는 같은 정적 빌드를 Docker + Cloudflare Tunnel 로 직접 서빙한다(D-037). 이때 `/api` 는 `GET /api/health`·`/api/services`·`/api/runtime` 3개만 게이트웨이로 가고 나머지는 403 이다(TKT-222). Worker 게이트·R2 는 아직 없다.

```mermaid
flowchart TB
  V["방문자"] --> PAGES
  subgraph CF["Cloudflare 엣지 · workaround.co.kr"]
    PAGES["Pages · 정적 화면<br/>집 PC 가 꺼져도 열림"]
    GATE["Worker 게이트 /api/*<br/>등급 · 속도 제한 · 킬 스위치"]
    R2["R2 · 유로트럭 최신 프레임"]
    PAGES --> GATE
  end
  subgraph HOME[".100 집 PC · RTX 5070"]
    CFD["cloudflared<br/>바깥으로만 연결"]
    GW["Spring gateway<br/>로컬 LLM 은 내부망만"]
    ETS["유로트럭 2 자율주행"]
    CFD --> GW
  end
  GATE -- "Tunnel" --> CFD
  ETS -- "2초마다 업로드" --> R2
  subgraph MAC["PO 맥북 · 어디서나"]
    PM["PM 세션 · Claude Opus 5.5"]
    DEV["구현 서브에이전트<br/>Sonnet · Haiku"]
    X9["codex-9 교차검증<br/>GPT-6.1 Sol"]
    PM --> DEV
    PM --> X9
  end
  GH["GitHub<br/>작업 브랜치 → main"]
  DEV --> GH
  GH -- "main 머지 시 자동 배포" --> PAGES
  MAC -. "Tailscale SSH" .-> HOME
```

- 운영 원칙: 출시 기본값은 실시간 LLM 호출 0, 집 PC 가 꺼지면 동적 화면은 "쉬는 중"으로 퇴화한다. 상세는 공개 운영 노트 [`/work`](https://lim-it-err.github.io/workaround.co.kr-platform/work) 와 [docs/llm-gate.md](docs/llm-gate.md).

## 릴리스 예정

목표일은 PO 선행 작업에 따라 밀릴 수 있다. 상세·보류·닫기 후보는 [docs/release-plan.md](docs/release-plan.md). 버전 체계는 D-045(v1.0.0 = 정적 공개본 완성판, 배포 파이프라인 = v2.0.0).

| 버전 | 구분 | 상태 | 테마 |
|---|---|---|---|
| v0.8.0 ~ v0.8.3 ✅ | 마이너·패치 | 태그 · 배포 (10-25 ~ 11-15) | 톤 정리·공개 범위 조정, 손질, App.vue 분해 |
| v0.8.4 ✅ | 패치 | main 병합 11-21 | 접근성 패치 — 키보드 포커스·모바일 터치 타깃 |
| v0.9.0 ~ v0.9.9 ✅ | 마이너·패치 | main 병합 11-22 ~ 11-29 | 검은 기본 화면·lite, Advisor 코드 주고받기·온라인 실습, 종합 정리, 일일 5지 |
| **v1.0.0** | 메이저 | 후보 | 정적 공개본 완성판 — 최종 점검(격납고 이름·로컬 전용 카드, 보안·의존성, 문서, 일일 5지 사실 검증) |
| v1.x | 마이너 | 후보 | 화이트채플(격납고 편입)·손질 |
| v2.0.0 | 메이저 | 계획 | 배포 파이프라인 — 도메인 이전 · GHCR · 집 PC 배포 · LLM 게이트 |
| v2.1 · v2.2 | 마이너 | 계획 | 동적 기능(LLM·유로트럭 실시간·밥상 요청) · Work Manager 백엔드 |

v0.8.4 이후 태그는 PO 대기다(마지막 태그 `v0.8.3`).

## 릴리스 노트

### v1.0.0 — 정적 공개본 완성판 (후보)

- 지금 공개 사이트(환승 홀·여행·Advisor·일일 5지·격납고·유로트럭 샘플·자취 밥상·운영 노트)를 1.0 으로 묶는다(D-045).
- 최종 점검: 격납고 이름 통일·공개본에서 로컬 전용 카드 숨김(TKT-256), 보안 보강·Vue/Spring Boot 올리기(TKT-257), 문서 정리, 일일 5지 사실 검증 19건.

### v0.9.9 — 일일 5지 개통 (2026-11-29)

- 하루 5문제(서로 다른 주제)·선택지 2개·정답 뒤 한 줄·더 펼치기·연속 기록. 20주제 × 10문제 = 200문제, 40일에 한 바퀴. 기록은 방문자 브라우저에만.

### v0.9.7 · v0.9.8 — 정리 (2026-11-29)

- 화면 변화 없는 종합 리팩토링: 게이트웨이 책임별 분리, styles.css 정리, Advisor store 분리, Windows 스크립트 정리, 로컬에서도 `7000/advisor/`. 게이트웨이 하드코딩 폴백 보드 삭제(빈 보드로).

### v0.9.3 ~ v0.9.6 — Developer Advisor (2026-11-28 ~ 29)

- 미션 코드를 zip 으로 받고(이지 = 테스트 포함 / 하드 = 뼈대만) 파일·폴더로 제출. 로컬 모드(내 맥 백엔드 + LLM)와 배포 버전(연습 리뷰)을 배지로 구분.
- 온라인 실습: Codespaces 에서 열고 `lab/**` 브랜치에 push 하면 Actions 가 채점, 결과 카드가 공개 페이지에 뜬다.
- Advisor 셸을 모선 v0.9 테마로.

### v0.9.0 ~ v0.9.2 — 검은 기본 화면과 lite (2026-11-22)

- 검은 기본 화면, 라이트 테마 폐지. 환승 홀 부팅 로그 → 출발 안내판, 노선도.
- lite 보기(`?view=lite`): 여행·자취 밥상·운영 노트, 조작은 ↑↓·Enter·Esc.
- 버전 표시는 루트 `VERSION` 파일 하나. 집 PC 웹 이미지도 Pages 와 같은 정적 모드.

### v0.8.4 — 접근성 패치 (2026-11-21)

- 숨은 파일 입력 Tab 제외, 모바일 지도 도시 터치 영역 40px 이상, 자취 밥상 끝 칩 가시성.

### v0.8.3 — 리팩토링과 밥상 손질 (패치)

- **App.vue 분해**: 5,127줄짜리 화면 파일을 357줄 셸과 화면별 파일(스플래시·시뮬·기지선·블로그·환승 홀)로 나눴다. 화면과 동작은 그대로다(캡처 전후 바이트 동일). 옛 v0.4~0.5 프로토타입 테스트 화면은 지웠다.
- **자취 밥상**: 메뉴 13 → 31세트(양식·일식·중식·동남아·분식), 태그 49 → 36개로 정리(삼겹살·스팸 → 돼지고기 등), 시간 태그는 조리 시간에서 자동. 태그 두 개 조합이 맞는 비율 25% → 71%. 고른 재료가 든 상을 "가까운 상"으로 보여 준다.
- **안정화**: 배포 경로 규칙을 한 모듈로, 티커 고정 문구를 원문으로, 스플래시 테스트에 재현 가능한 시드.

### v0.8.2 — 손질·테스트·배포 검증 (2026-10-25)

- **깊은 주소 200**: `/voyage`·`/pantry`·`/advisor/today` 같은 주소가 404 셸을 거치지 않고 바로 열린다.
- **배포 후 자동 점검**: `main` 배포 직후 공개·잠금 경로와 배포 SHA 를 확인하고, 문제가 있으면 Actions 가 빨갛게 표시된다.
- **운영 노트 모바일**: 375 에서 절을 접어 길이를 4,700px → 1,263px 로 줄였다.
- **자취 밥상**: 세트마다 태그를 늘려 태그 두 개를 골랐을 때 맞는 상이 나오는 비율이 25% → 51%.
- **스플래시 티커**: 첫 방문 4번째 문구는 항상 `관리자 몰래 내맘대로 홈페이지 로딩하는 중.`
- 블로그 목업을 공개본에서 제외, 테스트는 `npm run e2e:all` 한 명령으로.

### v0.8.1 — 0.8 손질 (패치)

- **스플래시 문 열림 수정**: 문이 열릴 때 뒤에 `DOORS OPENING` 화면이 보이던 문제를 고쳤다. 이제 문 사이로 환승 홀이 보인다.
- **노선도 정리**: 작은 역 이름은 작고 흐리게, 큰 역은 굵고 밝게 — 역은 다 보이되 눈은 큰 역부터 간다. 블로그가 빠진 빈 공간을 정리하고 지도를 가운데로 옮겼다.
- README 에 운영 방안 그래프, 릴리스 예정 표, 릴리스 노트를 넣었다.

### v0.8.0 — 톤 정리와 공개 범위 조정 (2026-10-25)

- **블로그 본선 운행 중단**: 홈·주소에서 내렸다. 옛 주소는 환승 홀로 돌아간다. 코드는 보존하고 스위치 하나로 복귀한다.
- **운영 노트 공개**: Work Manager 첫 화면에 개발·운영 구조 10절. 명령 실행은 계속 보호.
- **유로트럭 관제**: 공개 뷰어 `/ets2`(지금은 샘플 화면), 개발자 페이지 `/ets2/dev`(보호).
- **자취 밥상 개통**: 오늘의 한 상·대안·술 페어링, 태그 4묶음, 무알코올 기본 칩.
- **스플래시**: 5.5초, 문 열림·닫힘 전환, 옛 멘트 39개를 1.5초마다 무작위로.
- **여행**: 중부유럽 2026 결산(777.1만원) 노출.
- **홈 노선도**: 실험선 수직 지선, 작은 역 클릭 영역 40px.
- 기타: 저장 실패 시 응급 백업, E2E 시간대 고정.

### v0.7.0 — 톤 전환 (2026-09-28)

- 전 화면 톤 전환(면은 조작부만·주인공 하나·노선색은 선과 배지), 홈 노선도 세 노선 직선 통과, 순환선 심볼과 파비콘.
- 여행 노선 회고 모드·정차역 시트·백업 반영 스크립트, Developer Advisor 시즌·코스·리뷰 개선.
- 트렁크를 `main` 으로 승격.

이전 버전과 상세 기록은 [docs/releases.md](docs/releases.md).

## 목표

이 저장소의 기본 구조는 다음과 같다.

- Vue는 최종 사용자 UI를 담당한다.
- Spring Boot는 API 게이트웨이, 라우터, 티켓 발행기 역할에 집중한다.
- 실제 기능은 `services/` 아래의 독립 서브서비스가 맡는다.
- 워커는 티켓을 구독하고 작업을 수행한다.
- Ollama는 외부 RTX5070 노드에서 내려갈 수 있는 런타임으로 취급한다.

PM 은 Claude(Opus 5.5) 세션이고, 구현은 그 세션 안의 Claude Sonnet/Haiku 서브에이전트, Codex 는 `codex-9` 하나(GPT-6.1 Sol)가 UX 검수·릴리스 감사·조사를 맡는다(D-029·D-030). 어디서 무엇이 도는지는 아래 "개발 구조" 절.

## 저장소 구조

```text
workaround.co.kr-platform/
|- frontend/                  # Vue 최종 사용자 화면
|- gateway/                   # Spring Boot API Gateway / Router / Ticket Issuer
|- services/                  # 언어 독립 서브서비스
|  |- advisor/                # Developer Advisor (Vue 프런트 + Java 21 백엔드, 백엔드는 로컬 전용)
|  |- arcade/whitechapel/     # 화이트채플 추리 게임 (편입 예정, v1.x 후보)
|  |- elevator-service/       # 엘리베이터 시뮬 서비스
|  |- ets2-adas/              # 유로트럭 2 주행 보조 PoC (.100 에서 실행)
|  |- public-site/            # 공개 소개 페이지 정적 서비스
|  `- sample-spring-service/  # 예시 서비스
|- labs/advisor/              # Advisor 온라인 실습 안내 (실습 폴더는 lab/** 브랜치에만)
|- workers/                   # 티켓 subscriber / 작업 실행자 / 오케스트레이터 보조 루프
|  |- ion2-worker/
|  `- orchestrator-heartbeat/
|- llm/
|  `- ollama/                 # 외부 RTX5070 Ollama 연결 정책
|- infra/
|  |- home/                   # 집 PC(.100) 웹 — Docker Compose + Cloudflare Tunnel (D-037)
|  |- nginx/
|  |- public-site/            # Pages 빌드 준비·배포 경로 규칙·스모크
|  |- redis/
|  `- rtx5070-host/
|- tools/                     # 로컬 시작/종료, 실습 채점, 문서 인코딩·PR 메타 검사
|- design/                    # UI/UX 기준선, 감사 기록, 오케스트레이터-디자이너 협업 문서
|- docs/                      # 구조, 운영 정책, 릴리즈, 티켓, 히스토리
`- README.md
```

## 핵심 흐름

```text
사용자 -> Vue 프런트엔드 -> Spring Gateway -> 각 서브서비스
Codex -> Spring Gateway Ticket API -> Redis Streams -> 워커
워커 -> 필요 시 외부 RTX5070 Ollama 호출
```

Spring은 무거운 비즈니스 로직을 쌓는 곳이 아니라, 게이트웨이와 라우팅, 티켓 조정, 헬스 집계 계층으로 유지한다.

## 개발 구조 — 어디서 무엇이 도는가

코드는 GitHub 한 곳에만 있고, 개발은 맥북에서(집이든 카페든) 하고, 실행은 세 곳(맥북 · 집의 Windows PC `.100` · Cloudflare)으로 나뉜다. 결정 근거는 [docs/decisions.md](docs/decisions.md) D-011(호스팅)·D-025/D-028(유로트럭)·D-029(역할).

```mermaid
flowchart LR
  subgraph MAC["맥북 — 집·카페 어디서나 (코드는 여기서만 고친다)"]
    PM["PM 세션 · Claude Opus 5.5<br/>티켓 발행·판정·커밋"]
    DEV["dev 서브에이전트 · Claude Sonnet/Haiku<br/>티켓 구현 (PM 세션 안)"]
    CDX["codex-9 · GPT-6.1 Sol<br/>UX 검수·릴리스 감사·조사"]
    WT["버전별 작업 브랜치<br/>release/vX.Y.Z"]
    PM -- "티켓 디스패치" --> DEV
    DEV --> WT
    PM -- "판정·커밋" --> WT
    CDX -. 읽기·보고 .-> WT
  end
  GH["GitHub<br/>main = 트렁크 · Actions CI/배포"]
  WT -- "push (main 은 PO 가)" --> GH
  subgraph CF["Cloudflare — workaround.co.kr (v2.0.0 목표, D-011)"]
    PAGES["Pages · 정적 프런트 + Advisor"]
    TUN["Tunnel · /api/* → 집 서버 gateway"]
    R2["R2 · 유로트럭 latest.jpg / meta.json"]
    STREAM["Stream Live · 2단계 스트리밍(선택)"]
  end
  GH -- "main 배포" --> PAGES
  subgraph W100[".100 — 집 LAN 의 Windows PC · RTX 5070 (배포 대상, 코드 없음)"]
    ETS["유로트럭 2 자율주행 PoC<br/>services/ets2-adas"]
    GW["Docker 스택 · Spring gateway"]
    OLL["Ollama · 내부망 전용"]
  end
  MAC -- "SSH 22 (외부에서는 Tailscale)" --> W100
  ETS -- "2초 캡처 푸시 (아웃바운드만)" --> R2
  GW -- "cloudflared (아웃바운드만)" --> TUN
```

### 세 실행 장소

- **맥북** — 개발·판정·커밋이 전부 여기서 일어난다. 작업 브랜치는 버전마다 하나(`release/v1.0.1` 처럼, `main` 에서 분기, 한 폴더에서 브랜치만 전환)이고, PM 세션(Claude Opus 5.5)이 티켓을 내고 판정·커밋하며, 구현은 PM 세션이 띄우는 dev 서브에이전트(Claude Sonnet 기본, 단순 건 Haiku 5.5)가 티켓 단위로 한다. Codex 는 `codex-9` 하나(GPT-6.1 Sol)로, 코드를 고치지 않고 UX 실화면 검수·릴리스 감사·조사 보고만 한다. 역할표는 [AGENTS.md](AGENTS.md). 카페에서는 인터넷만 있으면 GitHub·공개본·Cloudflare 작업이 되고, `.100` 은 LAN 밖이라 SSH 가 Tailscale 을 거쳐야 한다. 네트워크가 없을 때는 아래 "비행기에서" 절.
- **`.100` (Windows · RTX 5070)** — 유로트럭 2(ETS2)와 자율주행 PoC(`services/ets2-adas/`)가 돈다. 코드는 두지 않는다: 맥에서 SSH 로 동기화·기동·중지·로그 수집을 하는 **배포 대상**이다(D-028). 화면 캡처·게임 입력은 로그온 세션이 필요해 작업 스케줄러 태스크로 띄운다. PoC 는 2초마다 캡처를 R2 로 밀어 올리기만 하고(아웃바운드), 외부에서 들어오는 포트는 없다. Ollama 는 gateway 뒤 내부망에만 있다.
- **Cloudflare (v2.0.0 목표 호스팅, `workaround.co.kr`)** — 지금은 `.100` 의 Docker + Tunnel 직접 서빙 구성(D-037)까지 되어 있다. 목표 구조는 정적 프런트는 Pages, 동적 `/api/*` 는 Tunnel 로 집 서버 gateway 에 연결, 유로트럭 프레임은 R2 공개 버킷, 실시간 스트리밍이 필요해지면 Stream Live 또는 Tunnel 뒤 MediaMTX(2단계). 집 회선이 죽어도 정적 콘텐츠는 살아 있다. 전환 티켓은 TKT-085(도메인·Tunnel)·TKT-167(R2 퍼블리셔). **지금 공개본은 GitHub Pages** 다(아래 절).

### 코드 흐름

```text
dev 서브에이전트 구현 → need_review → PM 판정(빌드·단위·E2E·실화면) → PM 커밋 → release/vX.Y.Z push
→ main 으로 PR → PO 머지 → Actions 가 Pages 배포 → PM 라이브 스모크 → PO 태그
```

버전 태그 전에는 Codex 감사(`reports/advisory/`)가 한 번 더 본다. 비밀값(R2 키·토큰·프로필 경로)은 `.100` 의 `.env` 에만 두고 저장소·문서·채팅에 적지 않는다.

## 현재 릴리즈 기준

- `v1.0.0` 후보: 정적 공개본 완성판(D-045). 마지막 태그는 `v0.8.3`, `v0.8.4`~`v0.9.9` 는 `main` 병합(태그 대기).
- 다음: `v1.x`(화이트채플·손질) → `v2.0.0`(배포 파이프라인) → `v2.x`(동적 기능·Work Manager 백엔드).
- `infra`·`chore`: 버전과 무관하게 진행하는 인프라·정비 트랙.

세부 목표는 [docs/releases.md](docs/releases.md) 에 정리한다.
버전 진행 상한은 [docs/version-policy.md](docs/version-policy.md) 를 따른다.
제품 방향과 다음 단계는 [docs/roadmap.md](docs/roadmap.md) 에 정리한다.

## GitHub Pages 여행 우선 공개

- 공개 주소: <https://lim-it-err.github.io/workaround.co.kr-platform/>
- 트렁크는 `main`(2026-09-28 승격, v0.7.0). `main`에 반영되면 `.github/workflows/deploy-github-pages.yml`이 `frontend`와 Advisor를 Pages base로 빌드해 자동 배포한다.
- 수동 배포는 GitHub의 **Actions → Deploy GitHub Pages → Run workflow**에서 `main`을 선택한다.
- Line V는 첫 화면의 `Line V / Voyage`에서 준비·일일 안내·도시 기록으로 들어간다.
- 블로그 본선(공개 아카이브·글 상세·Writing Studio)은 **운행 중단**이다(D-031, 2026-10-25). 코드는 보존하고 홈·주소에서만 내렸다.
- 여행 메모는 현재 같은 브라우저의 `localStorage`에만 남는다. 다른 기기와 동기화되지 않고 브라우저 데이터 삭제 시 복구되지 않는다.
- Pages 배포 SHA와 빌드 시각은 배포 산출물의 `deployment.json`과 Actions 실행 요약에서 확인한다.

## 비행기에서(오프라인) 홈페이지 켜기

GitHub Pages 공개본은 네트워크가 있어야 열리고 오프라인 캐시(서비스 워커)가 없다. 기내에서는 **맥북에서 로컬로 빌드해 연다.** 폰 단독으로는 기내 Wi-Fi 없이 열 수 없다. 아래 절차는 2026-09-17 에 macOS · Node 20 에서 직접 돌려 확인했다.

### 탑승 전 — 네트워크가 있을 때 한 번

1. 최신 받기: `git pull`
2. 의존성 확인(`node_modules` 가 이미 있으면 생략): `npm --prefix frontend ci` 와 `npm --prefix services/advisor/frontend ci`
3. 아래 "기내에서" 명령을 미리 한 번 돌려 화면이 뜨는지 본다. 빌드까지 해 두면 기내에서는 마지막 `preview` 한 줄이면 된다.
4. 폰에 적어 둔 여행 기록을 맥북에서도 보려면: 폰의 여행 화면에서 `내 기록 백업` → 내려받은 JSON 을 AirDrop 으로 맥북에 → 로컬 화면에서 `백업 복원`. 브라우저 저장소는 주소(origin)별이라 공개본에서 쓴 기록이 `localhost` 에 자동으로 보이지 않는다.

### 기내에서 — 네트워크 불필요

저장소 루트(`workaround.co.kr-platform/`)에서:

```bash
npm --prefix frontend run build -- --base=/workaround.co.kr-platform/
npm --prefix services/advisor/frontend run build -- --base=/workaround.co.kr-platform/advisor/
node infra/public-site/prepare-github-pages.mjs --dist frontend/dist --advisor-dist services/advisor/frontend/dist --base /workaround.co.kr-platform/ --sha local-offline
npm --prefix frontend run preview -- --base=/workaround.co.kr-platform/ --port 4180
```

브라우저에서 <http://localhost:4180/workaround.co.kr-platform/> 을 연다. 끌 때는 터미널에서 `Ctrl+C`.

- 환승 홀·여행(`/voyage`)·자취 밥상(`/pantry`)·일일 5지(`/daily5`)·격납고(`/sim`, 심야 택시)·운영 노트(`/work`)는 직접 주소와 새로고침 모두 동작한다. 블로그·글쓰기는 운행 중단(D-031).
- Developer Advisor 는 <http://localhost:4180/workaround.co.kr-platform/advisor/> 로 들어간다. 이 방식에서는 Advisor 안쪽 주소(`/advisor/today` 등)에서 **새로고침하면 메인 홈이 뜬다** — 다시 `/advisor/` 로 들어가면 된다(공개본은 `404.html` 이 처리하지만 `vite preview` 는 그렇지 않다). 새로고침이 자유로워야 하면 Advisor 만 따로 띄운다: `npm --prefix services/advisor/frontend run dev` → <http://localhost:5173>.
- 이 빌드는 공개본과 같은 **정적 모드**다(base 경로가 `/` 가 아니면 정적 모드). Runtime·유로트럭 개발자는 잠김, 엘리베이터는 `준비 중` 으로 보이는 것이 정상이다(운영 노트 `/work` 는 D-033 으로 열려 있다).
- 가장 빠른 대안(여행 등 메인 화면만, Advisor 제외): `VITE_STATIC_MODE=true npm --prefix frontend run dev` → <http://localhost:7000>. 빌드 없이 바로 뜬다.
- 기내에서 적은 여행 메모는 **그 브라우저의 `localStorage` 에만** 남는다. 착륙 후 `내 기록 백업`(여행)으로 JSON 을 내려받아 둔다. 데이터 파일 반영 절차는 [`docs/voyage-record-import.md`](docs/voyage-record-import.md).

## 테스트 / 커버리지

- Node/npm 기준선 점검: `node --version && npm --version`
- 프런트엔드 의존성 설치: `npm --prefix frontend install`
- 프런트엔드 빌드: `npm --prefix frontend run build`
- 프런트엔드 개발 서버: `npm --prefix frontend run dev -- --host 0.0.0.0 --port 7000`
- 통합 프리뷰 한 번에 기동: `tools/local-start.sh all`
- 통합 프리뷰 중지: `tools/local-stop.sh`
- 게이트웨이 테스트 + JaCoCo 리포트: `cd gateway && mvn -B test`
- PR 제목·본문 버전 메타 검사: `node tools/check-pr-version-metadata.mjs --title "[v0.x.y] ..." --body "<PR 본문>"`
- 문서 인코딩 검사(UTF-8, BOM 선택): `node tools/check-docs-encoding.mjs --quiet`
- 전체 E2E 게이트: `npm --prefix frontend run e2e:all`
- GitHub Actions CI: [`.github/workflows/ci.yml`](.github/workflows/ci.yml)
- 로컬 게이트웨이 커버리지 HTML 리포트: `gateway/target/site/jacoco/index.html`
- GitHub Actions 커버리지 산출물: `gateway-jacoco-report` artifact

로컬 서버를 백그라운드로 띄우려면 `tools/local-start.sh [main|advisor|all] [--profile mock|claude|ollama]` (기본 `main`·`mock`). 실제 주소를 출력하고, 이미 떠 있으면 「이미 실행 중」으로 끝낸다. 로그·pid 는 `.local/` (gitignore). `node_modules` 가 없으면 설치 안내만 하고 실패한다. `claude` 는 환경 변수 `ANTHROPIC_API_KEY` 가 필요하다.

`tools/local-start.sh all` 로 띄우면 Advisor 도 Pages 와 같은 주소 구조로 <http://127.0.0.1:7000/advisor/> 에서 열린다(메인 dev 서버가 `/advisor` 를 Advisor vite 5173 으로 프록시, 꺼져 있으면 안내 한 장). 5173 단독은 <http://127.0.0.1:5173/advisor/>.

떠 있는 로컬 서버(7000·7001·4173~4175·5173·8080·8003 과 `infra/home` compose)를 한 번에 내리려면 `tools/local-stop.sh` (`--dry-run` 은 대상만 출력). 이 저장소 경로에서 띄운 프로세스만 내리고 다른 프로젝트의 것은 「건너뜀」으로 남긴다. Advisor 만은 `services/advisor/local.sh stop`.

## 로컬 Node / npm 기준

- 프런트엔드의 정식 로컬 기준선은 `Node.js 20+` 와 함께 설치되는 `npm`, `npx` 가 PATH 에 잡힌 상태다(macOS 기준).
- 표준 실행 흐름은 저장소 루트에서 `npm --prefix frontend install`, `npm --prefix frontend run dev -- --host 0.0.0.0 --port 7000`, `npm --prefix frontend run build` 순서를 따른다.

## 문서 읽기 규칙

작업 전에는 `AGENTS.md`, 관련 `docs/*`, 관련 `docs/history/*` 를 먼저 읽는다. UI/UX 작업이라면 `design/*` 와 최신 `design/orchestrator_review/*` 도 함께 읽는다. 구현과 문서가 어긋나면 작업을 끝내기 전에 둘을 다시 맞춘다.

## 문서 공개 규칙

- 저장소가 공개이므로 `docs/`(티켓·히스토리 포함)도 그대로 공개된다(D-014-4, PO 2026-09-11 「docs는 공개해도 돼」).
- 그래서 문서에도 코드와 같은 기준을 적용한다: 비밀값·개인 식별 정보·내부 IP 는 쓰지 않는다.
- 공개 릴리스 기록의 기준 문서는 `docs/releases.md` 다.
