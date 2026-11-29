#!/usr/bin/env node
// PR 제목/본문 버전 메타데이터 검사 — check-pr-version-metadata.ps1 의 node 포팅(TKT-250).
// 입력: 환경변수 PR_TITLE·PR_BODY, 또는 --title "<제목>" --body "<본문>". 통과 0 / 실패 1.
import { pathToFileURL } from 'node:url'

const ALLOWED = 'v\\d+\\.\\d+\\.\\d+|infra|chore'
const blank = (s) => s == null || String(s).trim() === ''

export function validate(title, body) {
  const errors = []
  if (blank(title)) errors.push('PR title is required.')
  if (blank(body)) errors.push('PR body is required.')

  let titleVersion = null
  let bodyVersion = null
  let themeValue = null

  if (!blank(title)) {
    const m = new RegExp(`^\\[(${ALLOWED})\\]\\s+`).exec(title)
    if (!m) errors.push('PR title must start with [v0.x.y], [infra], or [chore].')
    else titleVersion = m[1]
  }

  if (!blank(body)) {
    const versionRe = new RegExp('^Target Version\\s*:\\s*`?(' + ALLOWED + ')`?\\s*$', 'im')
    const themeRe = /^Feature Theme\s*:\s*`?(.+?)`?\s*$/im

    const vm = versionRe.exec(body)
    if (!vm) errors.push("PR body must include a 'Target Version: ...' line from the template.")
    else bodyVersion = vm[1]

    const tm = themeRe.exec(body)
    if (!tm) errors.push("PR body must include a 'Feature Theme: ...' line from the template.")
    else {
      themeValue = tm[1].trim()
      // PowerShell -in 은 대소문자 무시.
      if (themeValue === '' || ['tbd', 'todo', 'work manager'].includes(themeValue.toLowerCase())) {
        errors.push('Feature Theme must be filled with the actual feature theme, not a placeholder.')
      }
    }

    for (const check of ['single target version or track only', 'no unrelated feature mixed in']) {
      if (!new RegExp(`^- \\[[xX]\\] ${check}\\s*$`, 'im').test(body)) {
        errors.push(`Required checklist item is not checked: ${check}`)
      }
    }
  }

  // PowerShell -ne 은 대소문자 무시.
  if (titleVersion && bodyVersion && titleVersion.toLowerCase() !== bodyVersion.toLowerCase()) {
    errors.push(`Title version '${titleVersion}' does not match body version '${bodyVersion}'.`)
  }
  return { errors, titleVersion, bodyVersion, themeValue }
}

function arg(argv, name) {
  const i = argv.indexOf(name)
  return i >= 0 ? argv[i + 1] : undefined
}

export function main(argv = process.argv.slice(2), env = process.env, log = console.log) {
  const title = arg(argv, '--title') ?? env.PR_TITLE
  const body = arg(argv, '--body') ?? env.PR_BODY
  const r = validate(title, body)
  if (r.errors.length) {
    log('PR version metadata validation failed.')
    for (const e of r.errors) log(`- ${e}`)
    return 1
  }
  log('PR version metadata validation passed.')
  log(`- title version: ${r.titleVersion}`)
  log(`- body version: ${r.bodyVersion}`)
  log(`- feature theme: ${r.themeValue}`)
  return 0
}

if (import.meta.url === pathToFileURL(process.argv[1] ?? '').href) process.exit(main())
