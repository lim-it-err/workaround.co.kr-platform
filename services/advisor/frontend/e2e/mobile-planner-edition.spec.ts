import { expect, test, type Page } from '@playwright/test'

// TKT-262: 모바일(767px 이하)은 코딩 전용 미션을 「PC에서 열기」로 두고 기획자 에디션을 앞세운다.
const DEV_ONLY = 's4-saber-01'
const PLANNER = 's4-ktx-01'
const NOTICE = '이 미션은 코드를 직접 고치는 실습이라 PC에서 열 수 있습니다'

test.beforeEach(async ({ page }) => {
  await page.route('http://localhost:8080/**', route => route.abort())
  await page.goto('/learn')
  await page.evaluate(() => localStorage.clear())
})

async function openMissionList(page: Page) {
  await page.goto('/learn')
  await page.getByRole('combobox', { name: '형식', exact: true }).selectOption('mission')
  await expect(page.locator('[data-content-index]')).toBeVisible()
}

test('375: 코딩 전용 미션은 흐리게 「PC에서 열기」, 눌러도 이동하지 않고 안내만 나온다', async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 812 })
  await openMissionList(page)
  const rows = page.locator('[data-pc-only]')
  expect(await rows.count()).toBeGreaterThan(20)
  const first = rows.first()
  await expect(first).toHaveAttribute('aria-disabled', 'true')
  await expect(first.getByText('PC에서 열기', { exact: true })).toBeVisible()
  expect(await first.locator('.row-copy').evaluate(el => Number(getComputedStyle(el).opacity))).toBeLessThan(1)

  const url = page.url()
  await first.click({ force: true })
  await expect(page.getByRole('status').filter({ hasText: NOTICE })).toBeVisible()
  expect(page.url()).toBe(url)
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
})

test('375: 기획자 에디션이 있는 미션은 같은 목록에서 링크로 열린다', async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 812 })
  await openMissionList(page)
  await page.getByRole('searchbox').fill('KTX')
  const row = page.locator('.index-row', { hasText: 'KTX' }).first()
  await expect(row).not.toHaveAttribute('data-pc-only', /.*/)
  await row.click()
  await expect(page).toHaveURL(new RegExp(`/missions/${PLANNER}`))
})

test('375: 기획자 미션은 기획자 모드로 바로 열리고 개발자 선택지가 없다', async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 812 })
  await page.goto(`/missions/${PLANNER}`)
  await expect(page.locator('.mode-btn', { hasText: '개발자' })).toHaveCount(0)
  await expect(page.locator('.mode-btn.active')).toContainText('기획자 · 회의')
  await expect(page.locator('.mode-btn')).toHaveCount(2)
  await expect(page.locator('.tabs')).toHaveCount(0)
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
})

test('375: 직접 URL 로 코딩 전용 미션에 들어오면 본문 대신 안내와 목록으로', async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 812 })
  await page.goto(`/missions/${DEV_ONLY}`)
  await expect(page.locator('[data-pc-only-mission]')).toBeVisible()
  await expect(page.getByRole('status').filter({ hasText: NOTICE })).toBeVisible()
  await expect(page.locator('.tabs')).toHaveCount(0)
  await page.getByRole('link', { name: '목록으로' }).click()
  await expect(page).toHaveURL(/\/learn/)
})

test('375: 코스 안 코딩 미션도 같은 처리, 게임·시뮬은 그대로 열린다', async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 812 })
  await page.goto('/courses/vienna-1900')
  const pc = page.locator('[data-pc-only]')
  await expect(pc.first()).toBeVisible()
  await expect(pc.first()).toHaveAttribute('aria-disabled', 'true')
  const url = page.url()
  await pc.first().click({ force: true })
  await expect(page.getByRole('status').filter({ hasText: NOTICE })).toBeVisible()
  expect(page.url()).toBe(url)
  const open = await page.locator('a.mission-row').count()
  expect(open).toBeGreaterThan(0)
})

test('창을 넓히면 PC 와 같아진다 (768 경계)', async ({ page }) => {
  await page.setViewportSize({ width: 767, height: 900 })
  await openMissionList(page)
  await expect(page.locator('[data-pc-only]').first()).toBeVisible()
  await page.setViewportSize({ width: 768, height: 900 })
  await expect(page.locator('[data-pc-only]')).toHaveCount(0)
})

test('1440 회귀: 코딩 미션도 그대로 열리고 개발자 모드 선택지가 남는다', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 })
  await openMissionList(page)
  await expect(page.locator('[data-pc-only]')).toHaveCount(0)
  await page.goto(`/missions/${DEV_ONLY}`)
  await expect(page.locator('.tabs')).toBeVisible()
  await expect(page.locator('[data-pc-only-mission]')).toHaveCount(0)
  await page.goto(`/missions/${PLANNER}`)
  await expect(page.locator('.mode-btn', { hasText: '개발자' })).toHaveCount(1)
  await expect(page.locator('.mode-btn')).toHaveCount(3)
  await expect(page.locator('.tabs')).toBeVisible()
})

// 정류장 복귀 링크는 base 가 /advisor/ 일 때만 생긴다(dev 서버는 base '/'). 그 흐름은 루트 VoyageAdvisorTransfer.e2e.mjs 가 본다.
test('375: 정류장과 이어지지 않은 코딩 미션의 직접 URL 안내에는 복귀 링크 대신 목록으로만 있다', async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 812 })
  await page.goto(`/missions/${DEV_ONLY}`)
  await expect(page.locator('[data-pc-only-mission]')).toBeVisible()
  await expect(page.locator('[data-voyage-back]')).toHaveCount(0)
  await expect(page.getByRole('link', { name: '목록으로' })).toBeVisible()
})
