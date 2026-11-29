import test from 'node:test'
import assert from 'node:assert/strict'
import { mkdtempSync, mkdirSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { check, main } from '../check-docs-encoding.mjs'

const BOM = Buffer.from([0xef, 0xbb, 0xbf])
const mk = () => {
  const root = mkdtempSync(join(tmpdir(), 'docs-enc-'))
  mkdirSync(join(root, 'docs', 'sub'), { recursive: true })
  mkdirSync(join(root, 'design'))
  return root
}
const put = (root, p, bytes) => writeFileSync(join(root, p), bytes)

test('BOM + 유효 UTF-8 은 통과, 대상 수는 존재하는 파일만', () => {
  const root = mk()
  put(root, 'README.md', Buffer.concat([BOM, Buffer.from('한글')]))
  put(root, 'docs/sub/a.md', Buffer.concat([BOM, Buffer.from('x')]))
  put(root, 'docs/ignored.txt', 'no bom')
  const r = check(root)
  assert.deepEqual(r.failures, [])
  assert.equal(r.checked, 2) // AGENTS.md 없음
})

test('BOM 없는 정상 UTF-8 도 통과', () => {
  const root = mk()
  put(root, 'docs/nobom.md', Buffer.from('한글 문서'))
  assert.deepEqual(check(root).failures, [])
})

test('잘못된 UTF-8 / mojibake 는 실패', () => {
  const root = mk()
  put(root, 'design/bad.md', Buffer.concat([BOM, Buffer.from([0xff, 0xfe, 0x41])]))
  put(root, 'docs/moji1.md', Buffer.from('\u00ec\u0095\u0088\u00eb\u0085\u0095'))
  put(root, 'docs/moji2.md', Buffer.from('it\u00e2\u20acs'))
  put(root, 'docs/moji3.md', Buffer.from('x \u00c3\u00a9 y'))
  put(root, 'docs/moji4.md', Buffer.from('깨짐 \uFFFD'))
  const r = check(root)
  assert.deepEqual(r.failures.map((f) => f.split(' :: ')[1]).sort(), [
    'design/bad.md', 'docs/moji1.md', 'docs/moji2.md', 'docs/moji3.md', 'docs/moji4.md',
  ])
  assert.match(r.failures.find((f) => f.endsWith('bad.md')), /invalid UTF-8/)
  const out = []
  assert.equal(main(['--root', root], (x) => out.push(x)), 1)
  assert.match(out.join('\n'), /Encoding check failed: 5 file\(s\)/)
})
