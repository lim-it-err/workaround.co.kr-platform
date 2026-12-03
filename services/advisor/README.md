# Developer Advisor

> 세상을 거대한 디지털 구조로 본다.

에이전트가 도메인 기반 코딩 미션을 출제하고, 학습자가 로컬 IDE에서 구현해 제출하면 리뷰·평판·시나리오로 피드백하는 학습 서비스. 알고리즘 문제가 아니라 **도메인 기반 설계 훈련** — 미션은 항상 비즈니스 시나리오(와인, 제빵, 건축, 금융, 철도…)에서 출발하고, 그 도메인을 공부해야만 짤 수 있는 규칙(과세, 이자, 베이커스 퍼센트, 건폐율)을 다룬다.

`workaround.co.kr-platform`의 `services/advisor/`에 편입된 서브서비스다.

## 플랫폼 서비스 계약

| 항목 | 값 |
| --- | --- |
| 서비스 ID | `advisor` |
| 모선 Compose hostname | `advisor` |
| 컨테이너 포트 | `8080` |
| 헬스 | `GET /health` |
| 공개 화면 진입 | `/advisor/` (정적 빌드, 같은 오리진) |
| 게이트웨이 API prefix | `/api/services/advisor` |
| 서비스 API base | `/api/advisor` |
| 기본 프로필 | `mock` (외부 네트워크·키 불필요) |

게이트웨이를 통한 실제 API 경로는 `/api/services/advisor/api/advisor/**`다. 공개 화면은 `/advisor/`에서 별도 정적 빌드로 제공되며, 운영 브라우저 요청은 같은 오리진 게이트웨이 경로를 사용한다. CORS 허용 목록은 `localhost:5173` 프런트 단독 개발에만 필요한 기본값이다.

### 환경 변수

| 변수 | 필수 여부 | 용도 |
| --- | --- | --- |
| `ADVISOR_PROFILE` | 선택 | `mock`(기본), `claude`, `ollama` 중 실행 프로필 선택 |
| `ANTHROPIC_API_KEY` | `claude`에서 필수 | Anthropic API 키. 저장소·이미지·로그에 넣지 않는다. |
| `ADVISOR_AUTH_TOKEN` | 선택 | 변경 API의 `X-Advisor-Token` 검증 활성화 |
| `ADVISOR_CORS_ALLOWED_ORIGINS` | 선택 | 프런트 단독 개발 origin 목록. 쉼표로 여러 개 지정 가능 |

Advisor의 `claude` 프로필은 서비스 내부에서 Anthropic API를 직접 호출하는 편입 당시 구조(D-008)를 유지한다. 이는 공개 Ollama 직접 노출을 허용하는 예외가 아니며, 기본 Compose는 네트워크 없는 `mock` 프로필로 기동한다. `claude`는 명시적으로 선택하고 키는 환경 변수로만 주입하며, 호출 장애는 서비스 안에서 mock provider로 격리한다.

## 구조

```
frontend/   Vue 3 + Vite 프로토타입 (이식 단위: src/modules/missions/)
service/    Spring Boot 백엔드 (Java 21 + Maven, hexagonal-lite)
docs/       기획서 · 커리큘럼 · 백엔드 설계 · 도메인 카탈로그 · 학습자 과제
```

## 실행

```bash
# 프론트 (미션 39개 + 기내 팩, http://127.0.0.1:5173)
cd frontend && npm install && npm run dev -- --host 127.0.0.1

# 백엔드 (mock 프로필 — API 키 불필요, http://localhost:8080/api/advisor)
cd service && ./run.sh test    # 전체 테스트
cd service && ./run.sh start   # 서버 기동
cd service && ./run.sh demo    # 트랙→미션→제출→리뷰 full cycle 시연
```

모선 전체 스택에서는 저장소 루트의 `infra/docker-compose.yml`이 Advisor를 함께 기동한다. 독립 개발용 `services/advisor/docker-compose.yml`은 그대로 유지한다.

프런트 빌드의 지원 기준은 Node.js `>=20.12.0`이다. `frontend/package.json`의 `engines.node`가 같은 기준을 선언한다.

### 로컬 모드 · 배포 버전 (D-039)

같은 화면이 어디에 붙었는지에 따라 모드가 갈리고, 미션·리뷰 화면 오른쪽 위 배지가 항상 알려준다.

| 모드 | 백엔드 | 리뷰 | 배지 |
| --- | --- | --- | --- |
| 로컬 · LLM | 내 맥 `./local.sh claude` / `ollama` | 실제 LLM | `로컬 · Claude 리뷰` / `로컬 · Ollama 리뷰` |
| 로컬 · 연습 | 내 맥 `./local.sh` (mock) | 백엔드 mock | `로컬 · 연습 리뷰` |
| 배포 | 없음(Pages 정적 빌드) | 브라우저 안 샘플 | `배포 · 연습 리뷰` |

```bash
cd services/advisor
./local.sh              # mock — 키 불필요
export ANTHROPIC_API_KEY=...   # 이 터미널에서만. 파일에 저장하지 않는다
./local.sh claude       # 실제 Claude 리뷰. Ctrl-C 로 백엔드·프런트 함께 종료
./local.sh stop         # 터미널을 닫았거나 백그라운드로 띄웠을 때 — 다른 셸에서 백엔드·프런트 정리
```

`local.sh` 는 프런트를 `--base /advisor/` 로 띄운다(Pages 와 같은 주소). 열 주소는 <http://127.0.0.1:5173/advisor/>이고, 메인(`tools/local-start.sh all`)과 함께면 <http://127.0.0.1:7000/advisor/> 로도 열린다(메인 vite 가 프록시, CORS 기본값에 7000·7001 포함). 상단 「환승 홀」은 `/`(메인)로 간다. `npm run dev` 만 직접 띄우면 base `/` 그대로(playwright 전제).

판별은 화면 진입 시 `VITE_ADVISOR_API` 오리진의 `/health`(`profile`: mock|claude|ollama)를 1.5초 안에 조회한 결과다(이후 탭이 보일 때 60초마다). 나중에 Cloudflare Worker 가 생기면 배포 빌드의 `VITE_ADVISOR_API` 만 그 주소로 바꾸면 배포 버전도 LLM 모드가 된다(별도 티켓).

### 기내 오프라인 실행

인터넷이 있을 때 한 번 `npm install`과 빌드를 마친 뒤 출발한다. 비행 중에는 백엔드나 외부 LLM 없이 정적 콘텐츠와 로컬 진행 기록만 사용한다.

```bash
cd services/advisor/frontend
npm run build
npm run preview -- --host 127.0.0.1
```

브라우저에서 `http://127.0.0.1:4173/inflight`를 연다. 노트북을 재부팅해도 같은 preview 명령으로 다시 열 수 있고, 이어보기·연습 기록·글자 설정은 브라우저 `localStorage`에서 복원된다. 코드 제출과 mock 리뷰가 필요할 때만 출발 전에 별도 터미널에서 `cd services/advisor/service && ./run.sh start`를 추가 실행한다.

## 핵심 개념

- **2축 난이도**: Easy/Normal/Hard(규칙 복잡도) × 단일 파일/여러 파일/모듈 경계(구조 스코프)
- **히든 케이스**: 요구사항에 없는 입력(오버플로, 타입 오염)이 리뷰에서 공개된다 — 현실의 입력은 명세를 읽지 않으니까
- **히든 퀘스트**: 지문에 문장으로만 심어진 과제. "어떤 문장은 힌트였습니다"
- **결말 분기**: ☕ 평온 / 🔧 핫픽스 / 🚨 새벽 3시 / 🔒 ??? — 리뷰의 시나리오가 도달한 결말에 도장을 찍는다
- **질문 창 + 평판**: 요구사항의 의도적 모호함은 되물어야 풀리고, 그 소통이 "3년차 중상" 같은 평판으로 평가된다
- **기획자 모드**: 같은 문제를 다른 의자에서 — 이해관계자 회의(비공개 관심사를 캐내라), 다차원 검토서
- **기내 모드**: 130개 신규 단위를 시간·취향별로 골라 오프라인에서 학습하고 로컬 이어보기
- **전체 다시하기**: 모든 정적 게임 판을 무제한 연습하되 데일리·스트릭·시즌 보상과 상태를 분리
- **엔진 코드 원칙**: 인프라 내부 구현은 항상 제공된다. 연습 대상은 인터페이스 정의이지 `db.insert()` 구현이 아니다

## 문서

- [docs/PLAN.md](docs/PLAN.md) — 제품 기획 (도메인 모델, 아키텍처, 에이전트 설계)
- [docs/CURRICULUM.md](docs/CURRICULUM.md) — 커리큘럼과 콘텐츠 원칙 (유머·감성 원칙 포함)
- [docs/M1-BACKEND-PLAN.md](docs/M1-BACKEND-PLAN.md) — 백엔드 구현 계획 + 구현 노트
- [docs/DOMAIN-POOL.md](docs/DOMAIN-POOL.md) — 도메인 후보군 카탈로그
- [docs/EXERCISE-LLMCLIENT.md](docs/EXERCISE-LLMCLIENT.md) — 학습자 과제: LlmClient 인터페이스를 스스로 설계하라

## 상태

prototype v0.1 — 미션 39개 (S1~S6 전 스테이지), 기내 정적 콘텐츠 130개 신규 단위(사건 파일은 일차별 집계). 콘텐츠는 합성 학습 샘플이며 실제 의료·재난·시설 운영 지침이 아니다. 백엔드 M1 완료 (테스트 그린, mock full cycle 동작). 다음: 프론트-백엔드 연결(M3), 실 LLM provider 튜닝(M2), platform 편입(M5).
