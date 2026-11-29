import test from 'node:test'
import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'
import { validate } from '../check-pr-version-metadata.mjs'

const CLI = fileURLToPath(new URL('../check-pr-version-metadata.mjs', import.meta.url))
const body = (o = {}) =>
  [
    `Target Version: ${o.version ?? '`v0.9.6`'}`,
    `Feature Theme: ${o.theme ?? '`Developer Advisor`'}`,
    '',
    o.c1 ?? '- [x] single target version or track only',
    o.c2 ?? '- [x] no unrelated feature mixed in',
  ].join(o.eol ?? '\n')

// PR #17 의 실제 제목·본문 형태(템플릿 + 한글 본문 + CRLF 없는 LF).
const PR17_TITLE = '[v0.9.6] Advisor 테마 재정비 + 리팩토링 미션 이지 테스트 마무리'
const PR17_BODY = `## Target Version

Target Version: \`v0.9.6\`

## Feature Theme

Feature Theme: \`Developer Advisor\`

## Verification

- [x] local or CI verification is documented — 통과

## Checklist

- [x] single target version or track only
- [x] no unrelated feature mixed in
- [x] docs and history updated
`

test('PR #17 형태는 통과', () => {
  const r = validate(PR17_TITLE, PR17_BODY)
  assert.deepEqual(r.errors, [])
  assert.equal(r.titleVersion, 'v0.9.6')
  assert.equal(r.themeValue, 'Developer Advisor')
})

test('infra/chore 접두와 CRLF 본문 통과', () => {
  assert.deepEqual(validate('[infra] x', body({ version: 'infra', eol: '\r\n' })).errors, [])
  assert.deepEqual(validate('[chore] x', body({ version: '`chore`' })).errors, [])
})

test('제목 접두 오류', () => {
  assert.deepEqual(validate('v0.9.6 x', body()).errors, ['PR title must start with [v0.x.y], [infra], or [chore].'])
  assert.equal(validate('[v0.9.6]x', body()).errors.length, 1) // 공백 필수
  assert.equal(validate('[V0.9.6] x', body()).errors.length, 1) // 제목은 대소문자 구분
})

test('빈 제목·본문', () => {
  assert.deepEqual(validate('', '  ').errors, ['PR title is required.', 'PR body is required.'])
  assert.deepEqual(validate(undefined, undefined).errors.length, 2)
})

test('본문 누락 항목', () => {
  const e = validate('[v0.9.6] x', '').errors
  assert.deepEqual(e, ['PR body is required.'])
  assert.match(validate('[v0.9.6] x', 'hello').errors.join('|'), /Target Version/)
  assert.match(validate('[v0.9.6] x', 'hello').errors.join('|'), /Feature Theme/)
})

test('Feature Theme 플레이스홀더(대소문자 무시)', () => {
  for (const t of ['TBD', 'tbd', 'todo', '`Work Manager`', 'work manager'])
    assert.match(validate('[v0.9.6] x', body({ theme: t })).errors.join('|'), /not a placeholder/, t)
})

test('체크리스트 미체크', () => {
  assert.deepEqual(validate('[v0.9.6] x', body({ c1: '- [ ] single target version or track only' })).errors, [
    'Required checklist item is not checked: single target version or track only',
  ])
  assert.equal(validate('[v0.9.6] x', body({ c2: '- [X] no unrelated feature mixed in' })).errors.length, 0)
})

test('제목·본문 버전 불일치', () => {
  assert.deepEqual(validate('[v0.9.7] x', body()).errors, ["Title version 'v0.9.7' does not match body version 'v0.9.6'."])
})

test('CLI: 환경변수 입력, 통과 0 / 실패 1 + 메시지', () => {
  const run = (t, b) => spawnSync('node', [CLI], { env: { ...process.env, PR_TITLE: t, PR_BODY: b }, encoding: 'utf8' })
  const ok = run(PR17_TITLE, PR17_BODY)
  assert.equal(ok.status, 0)
  assert.match(ok.stdout, /validation passed\.\n- title version: v0\.9\.6\n- body version: v0\.9\.6\n- feature theme: Developer Advisor/)
  const bad = run('[v0.9.6] x', 'Target Version: v0.9.6\nFeature Theme: TBD\n')
  assert.equal(bad.status, 1)
  assert.match(bad.stdout, /validation failed\./)
  assert.match(bad.stdout, /- Required checklist item is not checked: single target version or track only/)
})

test('CLI: --title/--body 인자', () => {
  const r = spawnSync(process.execPath, [CLI, '--title', PR17_TITLE, '--body', PR17_BODY], { encoding: 'utf8', env: {} })
  assert.equal(r.status, 0)
})
