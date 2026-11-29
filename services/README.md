# 서비스

독립 서브서비스를 두는 디렉터리다. 각 서비스는 언어와 런타임을 자율적으로 선택할 수 있다.

## 필수 계약

모든 서비스는 아래 항목을 포함해야 한다.

- `README.md`
- `Dockerfile`
- `/health` 엔드포인트
- HTTP 엔드포인트 문서
- 환경 변수 문서

## 운영 원칙

- 서비스는 게이트웨이 없이도 개별 빌드와 실행이 가능해야 한다.
- 서비스 간 통신은 기본적으로 HTTP 를 사용한다.
- 서비스는 Ollama에 직접 의존하지 않고 워커 또는 게이트웨이 정책 경로를 사용한다.

## 현재 서비스 (폴더 기준)

| 폴더 | 내용 | 실행 위치 |
|---|---|---|
| `advisor/` | Developer Advisor — Vue 프런트(`frontend/`) + Java 21 백엔드(`service/`). 자체 `README.md`·`local.sh`·`docker-compose.yml` | 프런트는 Pages `/advisor/` 정적 빌드, 백엔드·LLM 리뷰는 내 맥 로컬 모드 전용(D-039·D-041) |
| `arcade/whitechapel/` | 화이트채플 추리 게임(순수 JS) | 편입 예정 — TKT-078·107, v1.x 후보 |
| `elevator-service/` | 엘리베이터 시뮬 서비스(Python) | 로컬 |
| `ets2-adas/` | 유로트럭 2 주행 보조 PoC | `.100` (배포 대상, D-028) |
| `public-site/` | `workaround.co.kr` 공개 소개 페이지용 정적 서비스 | 로컬 |
| `sample-spring-service/` | 플랫폼 계약 예시 서비스(Spring Boot) | 로컬 |

- `public-site` 는 최종 사용자 화면 `frontend/` 와 역할을 분리해 운영한다.
- `advisor/`·`arcade/whitechapel/`·`ets2-adas/` 는 편입된 저장소라 위 필수 계약(Dockerfile·`/health`)을 아직 다 갖추지 않은 곳이 있다. 각 폴더의 `README.md` 를 먼저 본다.

서비스를 추가하거나 변경하기 전에 `docs/service-policy.md` 를 먼저 읽는다.
