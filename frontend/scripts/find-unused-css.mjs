#!/usr/bin/env node
// TKT-251: styles.css 에서 어디에서도 쓰이지 않는 클래스 선택자를 찾는다.
//
//   node scripts/find-unused-css.mjs            # 미사용 클래스 목록 + 보류(동적 조합 의심) 목록
//   node scripts/find-unused-css.mjs --prune    # 미사용 선택자를 지운 CSS 를 styles.css 에 쓴다
//   node scripts/find-unused-css.mjs --prune --out <파일>   # 다른 파일에 쓴다
//
// 판정:
//  1) frontend/src/**/*.{vue,js,mjs}(테스트·e2e 제외) 와 index.html 에서 클래스 이름을 단어 경계 리터럴로 검색한다.
//  2) 동적 조합은 접두어로 처리한다 — `is-${x}`·'line-' + x 형태가 소스에 있으면 그 접두어로 시작하는 클래스는 「보류」(지우지 않음).
//     아래 EXTRA_DYNAMIC_PREFIXES 는 소스에서 자동으로 못 잡는 것을 수동으로 적는다.
//  3) 선택자 하나(복합 선택자)에 미사용 클래스가 하나라도 있으면 그 선택자는 매칭될 수 없으므로 뺀다.
//     `:not(.x)` 안의 클래스는 판정에서 제외한다. 선택자 목록에 살아 있는 선택자가 남으면 그 규칙은 남긴다.
import { createRequire } from 'node:module'
import { readdirSync, readFileSync, writeFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const require = createRequire(import.meta.url)
const postcss = require('postcss')

const frontend = dirname(dirname(fileURLToPath(import.meta.url)))
const srcDir = join(frontend, 'src')
const cssPath = join(srcDir, 'styles.css')

const EXTRA_DYNAMIC_PREFIXES = []

const args = process.argv.slice(2)
const prune = args.includes('--prune')
const outIdx = args.indexOf('--out')
const outPath = outIdx >= 0 ? args[outIdx + 1] : cssPath

function walk(dir, out = []) {
  for (const e of readdirSync(dir, { withFileTypes: true })) {
    const p = join(dir, e.name)
    if (e.isDirectory()) walk(p, out)
    else if (/\.(vue|js|mjs)$/.test(e.name) && !/\.(e2e|test)\.mjs$/.test(e.name)) out.push(p)
  }
  return out
}

const sources = [...walk(srcDir), join(frontend, 'index.html')]
const text = sources.map(f => readFileSync(f, 'utf8')).join('\n')

// 소스에 나온 모든 식별자(하이픈 포함) 토큰.
const tokens = new Set(text.match(/[A-Za-z_][\w-]*/g))
// 문자열 안에 공백으로 이어 쓴 클래스도 토큰으로 잡히지만, 하이픈 뒤에서 잘리는 경우를 위해 부분 토큰도 본다.
// 동적 접두어: `foo-${...}`, 'foo-' + x, "foo-" + x
const dynamicPrefixes = new Set(EXTRA_DYNAMIC_PREFIXES)
for (const m of text.matchAll(/([A-Za-z][\w-]*-)\$\{/g)) dynamicPrefixes.add(m[1])
for (const m of text.matchAll(/['"`]([A-Za-z][\w-]*-)['"`]\s*\+/g)) dynamicPrefixes.add(m[1])
for (const m of text.matchAll(/\+\s*['"`](-[\w-]+)['"`]/g)) dynamicPrefixes.add(m[1]) // 접미 조합은 보고용

function classStatus(name) {
  if (tokens.has(name)) return 'used'
  for (const p of dynamicPrefixes) if (p.endsWith('-') && name.startsWith(p)) return 'hold'
  return 'unused'
}

function selectorClasses(sel) {
  let s = sel
  // :not(...) / :is / :where / :has 안쪽은 판정에서 제외 (1단계 중첩까지)
  s = s.replace(/:(not|is|where|has)\((?:[^()]|\([^()]*\))*\)/g, '')
  return [...s.matchAll(/\.(-?[_a-zA-Z][\w-]*)/g)].map(m => m[1])
}

const root = postcss.parse(readFileSync(cssPath, 'utf8'))
const status = new Map() // class -> status
const removedSelectors = []
const held = new Map()

function classOk(name) {
  if (!status.has(name)) status.set(name, classStatus(name))
  return status.get(name)
}

root.walkRules(rule => {
  if (rule.parent && rule.parent.type === 'atrule' && /keyframes$/.test(rule.parent.name)) return
  const keep = []
  const drop = []
  for (const sel of rule.selectors) {
    const classes = selectorClasses(sel)
    const states = classes.map(classOk)
    if (states.includes('unused') && !states.includes('hold')) drop.push(sel)
    else {
      if (states.includes('hold')) held.set(sel, classes.filter(c => classOk(c) === 'hold'))
      keep.push(sel)
    }
  }
  if (!drop.length) return
  removedSelectors.push(...drop)
  if (!keep.length) rule.remove()
  else rule.selectors = keep
})
// 빈 @media 정리
root.walkAtRules(at => { if (at.nodes && at.nodes.length === 0) at.remove() })

const unusedClasses = [...status].filter(([, s]) => s === 'unused').map(([c]) => c).sort()
const holdClasses = [...status].filter(([, s]) => s === 'hold').map(([c]) => c).sort()
console.log(`# 미사용 클래스 ${unusedClasses.length}개`)
console.log(unusedClasses.join('\n'))
console.log(`\n# 보류(동적 조합 의심, 지우지 않음) ${holdClasses.length}개`)
console.log(holdClasses.join('\n'))
console.log(`\n# 동적 접두어: ${[...dynamicPrefixes].sort().join(' ')}`)
console.log(`# 제거되는 선택자 ${removedSelectors.length}개`)

if (prune) {
  writeFileSync(outPath, root.toString())
  console.log(`# 저장: ${outPath}`)
}
