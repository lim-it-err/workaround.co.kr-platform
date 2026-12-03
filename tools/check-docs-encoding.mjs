#!/usr/bin/env node
// docs/·design/·README.md·AGENTS.md 의 .md 인코딩 검사. 규칙: (a) 엄격 UTF-8 디코딩 가능 (b) mojibake 흔적 없음. BOM 은 있어도 없어도 통과(PM 2026-11-29).
// 사용: node tools/check-docs-encoding.mjs [--quiet] [--root <저장소 루트>]. 통과 0 / 실패 1.
import { readFileSync, readdirSync, statSync, existsSync } from 'node:fs'
import { join, relative, dirname, resolve } from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'

const walk = (dir) =>
  readdirSync(dir).flatMap((n) => {
    const p = join(dir, n)
    return statSync(p).isDirectory() ? walk(p) : p.endsWith('.md') ? [p] : []
  })

// 한글 문서에 정상적으로 나올 수 없는 조합만 본다.
const MOJIBAKE = [
  [/\uFFFD/, 'U+FFFD'],
  [/\u00C3[\u0080-\u00BF]/, 'Ã+라틴'],
  [/\u00E2\u20AC/, 'â€'],
  [/\u00EC[\u0080-\u00FF\u0152\u0153\u0160\u0161\u0178\u017D\u017E\u0192\u02C6\u02DC\u2013\u2014\u2018-\u201E\u2020-\u2022\u2026\u2030\u2039\u203A\u20AC\u2122][\u0080-\u00FF\u0152\u0153\u0160\u0161\u0178\u017D\u017E\u0192\u02C6\u02DC\u2013\u2014\u2018-\u201E\u2020-\u2022\u2026\u2030\u2039\u203A\u20AC\u2122]/, 'ì+라틴 확장'],
]
export function findMojibake(text) {
  for (const [re, name] of MOJIBAKE) if (re.test(text)) return name
  return null
}

export function check(root, { quiet = true, log = console.log } = {}) {
  const targets = new Set([join(root, 'README.md'), join(root, 'AGENTS.md')])
  for (const d of ['docs', 'design']) {
    const p = join(root, d)
    if (existsSync(p)) walk(p).forEach((f) => targets.add(f))
  }
  const decoder = new TextDecoder('utf-8', { fatal: true })
  const failures = []
  let checked = 0
  for (const path of [...targets].sort()) {
    if (!existsSync(path)) continue
    checked += 1
    const rel = relative(root, path)
    const bytes = readFileSync(path)
    const hasBom = bytes.length >= 3 && bytes[0] === 0xef && bytes[1] === 0xbb && bytes[2] === 0xbf
    let text
    try {
      text = decoder.decode(hasBom ? bytes.subarray(3) : bytes)
    } catch {
      failures.push(`[FAIL] invalid UTF-8 byte sequence :: ${rel}`)
      continue
    }
    const hit = findMojibake(text)
    if (hit) {
      failures.push(`[FAIL] mojibake (${hit}) :: ${rel}`)
      continue
    }
    if (!quiet) log(`[OK] ${rel}`)
  }
  return { failures, checked }
}

export function main(argv = process.argv.slice(2), log = console.log) {
  const ri = argv.indexOf('--root')
  const root = ri >= 0 ? resolve(argv[ri + 1]) : resolve(dirname(fileURLToPath(import.meta.url)), '..')
  const { failures, checked } = check(root, { quiet: argv.includes('--quiet'), log })
  if (failures.length) {
    log('')
    log(`Encoding check failed: ${failures.length} file(s)`)
    failures.forEach((f) => log(f))
    log('')
    log('Expected:')
    log('- docs/, design/, README.md, AGENTS.md must be valid UTF-8 (BOM optional) without mojibake.')
    log('- Always specify UTF-8 explicitly when rewriting documents.')
    return 1
  }
  log(`Encoding check passed: ${checked} file(s)`)
  return 0
}

if (import.meta.url === pathToFileURL(process.argv[1] ?? '').href) process.exit(main())
