# 서비스 정책

## 원칙

서브서비스는 독립 프로젝트다. 플랫폼 계약만 지키면 언어는 자유롭게 선택할 수 있다.

Spring Boot는 게이트웨이에 사용하고, 필요하면 서브서비스에도 사용할 수 있다. 다만 서브서비스는 게이트웨이 내부 구현에 의존하면 안 된다.

서브서비스의 기본 배포 단위는 Docker다. 로컬 개발 편의 때문에 컨테이너 없이 돌리는 경우가 있더라도, 최종 계약은 `Dockerfile` 과 컨테이너 실행 경로를 포함해야 한다.

## 필수 서비스 계약

`services/` 아래의 모든 서비스는 아래 요소를 제공해야 한다.

- 자체 `README.md`
- 자체 `Dockerfile`
- `/health` 엔드포인트
- 노출 API의 HTTP 문서
- 환경 변수 문서

## 정적 자산 서비스 계약 (D-005, 2026-08-16)

빌드 산출물이 순수 정적 파일(HTML/CSS/JS)이라 자기 프로세스가 없는 서비스는, 위 필수 계약 대신 아래 4개로 계약을 만족한 것으로 본다.

- 빌드 명령과 산출물 경로 (자체 `README.md` 에 표로)
- reverse proxy(Caddy) 라우트 prefix
- `/health` — 정적 서버 컨테이너가 대신 응답한다 (개별 정적 서비스는 자기 헬스를 갖지 않는다)
- 자산 출처·권리 표기

첫 적용 사례: `services/arcade/whitechapel/` (TKT-028 게임 공간의 첫 입주자).

## 독립성

서비스는 혼자서도 빌드와 실행이 가능해야 한다. 기본적인 로컬 테스트를 위해 프런트엔드나 게이트웨이 기동을 강제하면 안 된다.

## 통신

서비스 간 통신은 HTTP를 기본으로 한다. MVP 단계에서는 직접적인 공유 DB 결합을 피한다. 예외가 필요하면 별도 문서로 계약을 정의한다.

## 게이트웨이 등록 정보

플랫폼에 서비스를 추가할 때는 아래 정보를 함께 문서화한다.

- 서비스 ID
- compose 내부 hostname
- 헬스 엔드포인트
- 게이트웨이 route prefix
- 필요한 환경 변수

## LLM 접근 규칙

서비스는 Ollama에 직접 의존하면 안 된다. LLM 작업은 워커/티켓 경로 또는 게이트웨이 정책 엔드포인트를 통해 처리해야 하며, 그래야 RTX5070 다운타임을 플랫폼이 흡수할 수 있다.

## 현재 서비스 (`services/`, 2026-11-29)

- `services/advisor/` — Developer Advisor. Vue 프런트(`frontend/`, Pages `/advisor/` 로 정적 빌드)와 Java 21 백엔드(`service/`, 로컬 모드 전용 — D-039·D-041).
- `services/arcade/whitechapel/` — 화이트채플 추리 게임(순수 JS). 편입 예정(TKT-078·107, v1.x 후보).
- `services/elevator-service/` — 엘리베이터 시뮬 서비스(Python, Dockerfile 포함).
- `services/ets2-adas/` — 유로트럭 2 주행 보조 PoC. `.100` 에서 실행하는 배포 대상(D-028).
- `services/public-site/` — 공개 소개 페이지 정적 서비스.
- `services/sample-spring-service/` — 플랫폼 계약 예시(Spring Boot).

예시 서비스(`elevator-service`·`sample-spring-service`)는 실제 비즈니스 기능보다 언어 독립성과 Docker 격리를 증명하는 것이 목적이다. 옛 `sample-python-service` 는 TKT-249(v0.9.7)에서 삭제됐다.
