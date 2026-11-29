import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { createRequire } from 'node:module'
import { createServer } from 'node:http'
import { mkdir, readFile, stat } from 'node:fs/promises'
import { extname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { newSeoulContext } from '../e2eContext.mjs'
import { DAILY5_TOPICS } from '../data/daily5/questions.js'
import { dayNumberOfKey, questionsForDay } from '../data/daily5/index.js'

// TKT-255: 일일 5지. 날짜를 2026-12-10(기준일 + 9일) 한낮으로 고정해 기대 문제를 콘텐츠에서 계산한다.
const { chromium } = createRequire(import.meta.url)('playwright')
const publicBase = '/workaround.co.kr-platform/'
const distRoot = fileURLToPath(new URL('../../dist/', import.meta.url))
const TODAY = '2026-12-10'
const TODAY_AT = new Date('2026-12-10T12:00:00+09:00')
const DAY = dayNumberOfKey(TODAY)
let base = process.env.DAILY5_TEST_URL || ''
let browser
let server

before(async () => {
  if (!base) {
    server = createServer(serveStaticBuild)
    await new Promise((resolve, reject) => {
      server.once('error', reject)
      server.listen(0, '127.0.0.1', resolve)
    })
    base = `http://127.0.0.1:${server.address().port}${publicBase}`
  }
  browser = await chromium.launch({ headless: true })
})

after(async () => {
  await browser?.close()
  if (server) await new Promise(resolve => server.close(resolve))
})

async function serveStaticBuild(request, response) {
  const url = new URL(request.url, 'http://127.0.0.1')
  const decodedPath = decodeURIComponent(url.pathname)
  const relativePath = decodedPath.startsWith(publicBase)
    ? decodedPath.slice(publicBase.length)
    : decodedPath.replace(/^\/+/, '')
  let filePath = join(distRoot, relativePath || 'index.html')
  try {
    if ((await stat(filePath)).isDirectory()) filePath = join(filePath, 'index.html')
  } catch {
    filePath = join(distRoot, 'index.html')
  }
  const contentTypes = { '.css': 'text/css', '.html': 'text/html; charset=utf-8', '.js': 'text/javascript', '.json': 'application/json', '.svg': 'image/svg+xml' }
  response.writeHead(200, { 'content-type': contentTypes[extname(filePath)] || 'application/octet-stream' })
  response.end(await readFile(filePath))
}

// seed: 시작할 때 한 번만 넣는 localStorage 값(새로고침해도 다시 덮어쓰지 않는다). noStorage: 저장소가 막힌 환경.
async function setup(t, { width = 375, height = 812, seed = {}, noStorage = false, path = 'daily5' } = {}) {
  const context = await newSeoulContext(browser, { viewport: { width, height }, reducedMotion: 'reduce' })
  const page = await context.newPage()
  page.setDefaultTimeout(5000)
  const errors = []
  page.on('pageerror', error => errors.push(error.message))
  page.on('console', message => {
    if (['error', 'warning'].includes(message.type())) errors.push(message.text())
  })
  await page.clock.setFixedTime(TODAY_AT)
  await page.addInitScript(({ values, blocked }) => {
    if (blocked) {
      // 일일 5지 키만 막는다(저장 공간 가득 참·차단과 같은 효과). 다른 화면의 저장은 건드리지 않는다.
      for (const method of ['getItem', 'setItem']) {
        const original = Storage.prototype[method]
        Storage.prototype[method] = function (key, ...rest) {
          if (String(key).startsWith('daily5:')) throw new DOMException('blocked', 'QuotaExceededError')
          return original.call(this, key, ...rest)
        }
      }
      return
    }
    if (!sessionStorage.getItem('daily5-test-ready')) {
      localStorage.removeItem('daily5:topic')
      localStorage.removeItem('daily5:history')
      for (const [key, value] of Object.entries(values)) localStorage.setItem(key, value)
      sessionStorage.setItem('daily5-test-ready', '1')
    }
  }, { values: seed, blocked: noStorage })
  t.after(async () => {
    await context.close()
    assert.deepEqual(errors, [], '브라우저 오류나 경고가 없어야 한다')
  })
  await page.goto(`${base}${path}`)
  await page.locator('.daily5-page').waitFor()
  return page
}

async function assertNoOverflow(page) {
  const { values, bounds, viewportWidth } = await page.evaluate(() => ({
    values: ['html', 'body', '.portal-stage', '.page-scroller', '.daily5-page'].map(selector => {
      const element = document.querySelector(selector)
      return [selector, element ? Math.max(0, element.scrollWidth - element.clientWidth) : 0]
    }),
    bounds: document.querySelector('.daily5-page')?.getBoundingClientRect().toJSON(),
    viewportWidth: window.innerWidth
  }))
  for (const [selector, overflow] of values) assert.equal(overflow, 0, `${selector} 가로 넘침이 없어야 한다`)
  assert.ok(bounds.left >= 0 && bounds.right <= viewportWidth, '일일 5지 화면이 뷰포트 안에 있어야 한다')
}

async function capture(page, name) {
  if (!process.env.DAILY5_SCREENSHOT_DIR) return
  await mkdir(process.env.DAILY5_SCREENSHOT_DIR, { recursive: true })
  await page.screenshot({ path: `${process.env.DAILY5_SCREENSHOT_DIR}/${name}.png`, fullPage: true })
}

const text = async (page, selector) => (await page.locator(selector).first().textContent()).replace(/\s+/g, ' ').trim()
const storage = (page, key) => page.evaluate(k => localStorage.getItem(k), key)

// 보이는 문제를 expected[index] 와 대조하고 정답이면 맞는 쪽, 아니면 틀린 쪽을 누른다.
async function answer(page, expected, index, correct) {
  const question = expected[index]
  assert.equal(await text(page, '[data-daily5-progress]'), `${index + 1}/5`)
  assert.equal(await text(page, '.daily5-question'), question.q)
  assert.equal(await page.locator('.daily5-choice').count(), 2, '선택지는 2개')
  assert.deepEqual((await page.locator('.daily5-choice-text').allTextContents()).map(value => value.trim()), question.choices)
  await page.locator(`.daily5-choice[data-choice="${correct ? question.answer : 1 - question.answer}"]`).click()
}

test('섞어서: 하루 5문제를 풀고 결과 · 기록 · 다시 열면 같은 결과', async t => {
  const expected = questionsForDay(DAILY5_TOPICS, 'mixed', DAY)
  assert.equal(new Set(expected.map(question => question.topicId)).size, 5, '하루 5문제는 주제가 서로 다르다')
  const page = await setup(t, { width: 375, height: 812 })
  assert.equal(await page.locator('.daily5-chip.active').textContent(), '섞어서')
  assert.equal(await text(page, '.station-topbar h2'), '일일 5지')
  assert.match(await text(page, '.daily5-kicker'), new RegExp(`^1/5 · ${expected[0].topicLabel}$`))
  await capture(page, 'daily5-375-question')
  const firstScreen = await page.locator('.daily5-choices').boundingBox()
  assert.ok(firstScreen.y + firstScreen.height <= 812, '375 첫 화면에 질문과 선택지가 보여야 한다')
  assert.equal(await page.locator('.daily5-quip').count(), 0, '고르기 전에는 정답·한 줄이 없다')
  await assertNoOverflow(page)

  // 1번: 틀리게 — 내 선택과 정답이 둘 다 보인다.
  await answer(page, expected, 0, false)
  const wrongIndex = 1 - expected[0].answer
  assert.match(await page.locator(`.daily5-choice[data-choice="${wrongIndex}"]`).getAttribute('class'), /is-wrong/)
  assert.match(await text(page, `.daily5-choice[data-choice="${wrongIndex}"]`), /내 선택/)
  assert.match(await page.locator(`.daily5-choice[data-choice="${expected[0].answer}"]`).getAttribute('class'), /is-correct/)
  assert.match(await text(page, `.daily5-choice[data-choice="${expected[0].answer}"]`), /정답/)
  assert.equal(await text(page, '.daily5-quip'), expected[0].quip.replace(/\s+/g, ' ').trim())
  // 다시 고를 수 없다
  await page.locator(`.daily5-choice[data-choice="${expected[0].answer}"]`).click({ force: true })
  assert.match(await page.locator(`.daily5-choice[data-choice="${wrongIndex}"]`).getAttribute('class'), /is-wrong/, '답은 한 번만 고른다')
  // 더 펼치기 토글
  const more = page.getByRole('button', { name: '더 펼치기', exact: true })
  assert.equal(await more.getAttribute('aria-expanded'), 'false')
  assert.equal(await page.locator('.daily5-more').count(), 0)
  await more.click()
  assert.equal(await text(page, '.daily5-more'), expected[0].more.replace(/\s+/g, ' ').trim())
  await assertNoOverflow(page)
  await capture(page, 'daily5-375-revealed-more')
  await page.getByRole('button', { name: '접기', exact: true }).click()
  assert.equal(await page.locator('.daily5-more').count(), 0)
  await page.getByRole('button', { name: '다음 문제', exact: true }).click()

  for (const index of [1, 2, 3]) {
    await answer(page, expected, index, true)
    assert.match(await text(page, `.daily5-choice[data-choice="${expected[index].answer}"]`), /정답 · 내 선택/)
    await page.getByRole('button', { name: '다음 문제', exact: true }).click()
  }
  await answer(page, expected, 4, true)
  await page.getByRole('button', { name: '결과 보기', exact: true }).click()

  // 결과: 오늘 4/5 · 연속 1일
  assert.equal(await text(page, '.daily5-score'), '오늘 4/5 · 연속 1일')
  assert.deepEqual((await page.locator('.daily5-mark').allTextContents()).map(value => value.trim()), ['틀림', '맞음', '맞음', '맞음', '맞음'])
  assert.deepEqual((await page.locator('.daily5-list-q').allTextContents()).map(value => value.trim()), expected.map(question => question.q))
  await assertNoOverflow(page)
  await capture(page, 'daily5-375-result')
  const saved = JSON.parse(await storage(page, 'daily5:history'))
  assert.equal(saved.length, 1)
  assert.equal(saved[0].date, TODAY)
  assert.equal(saved[0].topic, 'mixed')
  assert.equal(saved[0].score, 4)

  // 다시 열면 이미 푼 결과(답 다시 고르기 불가)
  await page.reload()
  await page.locator('.daily5-page').waitFor()
  assert.equal(await text(page, '.daily5-score'), '오늘 4/5 · 연속 1일')
  assert.equal(await page.locator('.daily5-choice').count(), 0)
  assert.equal(JSON.parse(await storage(page, 'daily5:history')).length, 1, '다시 열어도 기록이 늘지 않는다')
})

test('주제 칩: 고른 주제의 10문제 중 날짜로 5개, 새로고침해도 기억', async t => {
  const target = DAILY5_TOPICS[0]
  const expected = questionsForDay(DAILY5_TOPICS, target.id, DAY)
  assert.deepEqual(expected.map(question => question.id), target.items.slice(5, 10).map(item => item.id), '9일은 홀수 → 뒤 5개')
  const page = await setup(t, { width: 1280, height: 900 })
  assert.equal(await page.locator('.daily5-chip').count(), 21, '섞어서 + 주제 20개')
  await page.locator('.daily5-chip', { hasText: new RegExp(`^${target.label}$`) }).click()
  assert.equal(await storage(page, 'daily5:topic'), target.id)
  assert.equal(await page.locator('.daily5-chip.active').textContent(), target.label)
  assert.match(await text(page, '.daily5-kicker'), new RegExp(`^1/5 · ${target.label}$`))
  await answer(page, expected, 0, true)
  await capture(page, 'daily5-1280-revealed')
  await page.reload()
  await page.locator('.daily5-page').waitFor()
  assert.equal(await page.locator('.daily5-chip.active').textContent(), target.label, '고른 주제는 기억한다')
  assert.equal(await text(page, '.daily5-question'), expected[0].q)
  await assertNoOverflow(page)
  await capture(page, 'daily5-1280-topic')
})

test('연속 일수: 어제까지 6일 + 오늘 = 연속 7일, 다른 주제로 풀기', async t => {
  const history = ['2026-12-09', '2026-12-08', '2026-12-07', '2026-12-06', '2026-12-05', '2026-12-04']
    .map(date => ({ date, topic: 'mixed', score: 3 }))
  const page = await setup(t, { width: 1280, height: 900, seed: { 'daily5:history': JSON.stringify(history) } })
  const expected = questionsForDay(DAILY5_TOPICS, 'mixed', DAY)
  for (let index = 0; index < 5; index += 1) {
    await answer(page, expected, index, index < 4)
    await page.getByRole('button', { name: index === 4 ? '결과 보기' : '다음 문제', exact: true }).click()
  }
  assert.equal(await text(page, '.daily5-score'), '오늘 4/5 · 연속 7일')
  await capture(page, 'daily5-1280-result')
  await page.getByRole('button', { name: '다른 주제로 풀기', exact: true }).click()
  assert.equal(await page.locator('.daily5-chip.active').textContent(), DAILY5_TOPICS[0].label, '섞어서 다음 = 첫 주제')
  assert.equal(await page.locator('.daily5-choice').count(), 2, '새 주제는 풀이 화면')
  assert.equal(await storage(page, 'daily5:topic'), DAILY5_TOPICS[0].id)
})

test('연속 일수: 하루 비면 오늘부터 다시 센다', async t => {
  const history = ['2026-12-08', '2026-12-07'].map(date => ({ date, topic: 'mixed', score: 3 }))
  const page = await setup(t, { seed: { 'daily5:history': JSON.stringify(history) } })
  const expected = questionsForDay(DAILY5_TOPICS, 'mixed', DAY)
  for (let index = 0; index < 5; index += 1) {
    await answer(page, expected, index, true)
    await page.getByRole('button', { name: index === 4 ? '결과 보기' : '다음 문제', exact: true }).click()
  }
  assert.equal(await text(page, '.daily5-score'), '오늘 5/5 · 연속 1일')
})

test('키보드: 1·2 와 ←→ 로 고르고 Enter 로 다음', async t => {
  const expected = questionsForDay(DAILY5_TOPICS, 'mixed', DAY)
  const page = await setup(t)
  await page.keyboard.press(expected[0].answer === 0 ? '1' : '2')
  assert.match(await page.locator(`.daily5-choice[data-choice="${expected[0].answer}"]`).getAttribute('class'), /is-correct is-mine/)
  await page.keyboard.press('Enter')
  assert.equal(await text(page, '[data-daily5-progress]'), '2/5', 'Enter 로 다음 문제')
  await page.keyboard.press('ArrowLeft')
  assert.match(await page.locator('.daily5-choice[data-choice="0"]').getAttribute('class'), /is-(correct|wrong) is-mine/)
  // 더 펼치기에 포커스가 있을 땐 Enter 가 그 버튼을 누른다(다음으로 넘어가지 않는다)
  await page.getByRole('button', { name: '더 펼치기', exact: true }).focus()
  await page.keyboard.press('Enter')
  assert.equal(await page.locator('.daily5-more').count(), 1)
  assert.equal(await text(page, '[data-daily5-progress]'), '2/5')
  await page.getByRole('button', { name: '다음 문제', exact: true }).focus()
  await page.keyboard.press('Enter')
  assert.equal(await text(page, '[data-daily5-progress]'), '3/5')
  await page.keyboard.press('ArrowRight')
  assert.match(await page.locator('.daily5-choice[data-choice="1"]').getAttribute('class'), /is-mine/)
})

test('저장소를 쓸 수 없어도 끝까지 풀 수 있다', async t => {
  const expected = questionsForDay(DAILY5_TOPICS, 'mixed', DAY)
  const page = await setup(t, { noStorage: true })
  for (let index = 0; index < 5; index += 1) {
    await answer(page, expected, index, true)
    await page.getByRole('button', { name: index === 4 ? '결과 보기' : '다음 문제', exact: true }).click()
  }
  assert.equal(await text(page, '.daily5-score'), '오늘 5/5 · 연속 1일')
})

test('주소 /daily5 로 바로 들어오고 환승 홀 → 일일 5지 → 환승 홀 로 오간다', async t => {
  const page = await setup(t, { width: 1280, height: 900, path: 'daily5' })
  assert.equal(new URL(page.url()).pathname, `${publicBase}daily5`)
  assert.equal(await text(page, '.station-topbar h2'), '일일 5지')
  await page.getByRole('button', { name: '환승 홀', exact: true }).click()
  await page.locator('.hall-row').filter({ hasText: '일일 5지' }).waitFor()
  assert.match(await text(page, '[data-hall-row="daily5"]'), /운행/)
  await page.locator('.hall-row').filter({ hasText: '일일 5지' }).click()
  await page.locator('.daily5-page').waitFor()
  assert.equal(new URL(page.url()).pathname, `${publicBase}daily5`)
})
