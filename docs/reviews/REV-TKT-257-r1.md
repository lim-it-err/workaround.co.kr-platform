# REV-TKT-257-r1 — 보안 보강 · 의존성 올리기

- 판정: **통과** (블로커 0 · 중요 0 · 제안 1) · 2026-11-29 · PM
- PM 게이트(최종 트리): frontend build · unit 66/0 · `e2e:all` 157/20/0 · gateway `mvn -o test` 50/0(Spring Boot **3.5.16**) · advisor vitest 150/0 · advisor build · advisor playwright 76 · `npm audit --omit=dev` 두 프런트 모두 **0건**(전: high 5 / 4).
- 설정 검증: `docker compose -f infra/public-site/docker-compose.public-site.yml config -q` rc 0(필수 env 주입 시). public-site Caddyfile 은 env 를 넣으면 `caddy adapt` 성공 — 변경 전 파일과 같은 결과(빈 env 로는 둘 다 실패, 기존 동작).
- `.gitignore`: `.env*` 무시 + 예제 3개 추적 유지 확인. `release.yml` 태그 값은 `env:` 경유.
- PM 서브에이전트 수정 대신 PM 직접 1줄: `infra/public-site/.env.public-site.example` 에 새로 필수가 된 `WORK_MANAGER_PASSWORD_SHA256=`(빈 값) 추가 — 예제 파일, 비밀값 없음.
- [제안] public-site 스택은 지금 배포 경로가 아니다(D-037 은 infra/home). 실제 기동 검증은 v2.0 파이프라인 때.
