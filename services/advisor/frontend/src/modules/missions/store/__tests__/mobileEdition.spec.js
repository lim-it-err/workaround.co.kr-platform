import { describe, expect, it, vi } from 'vitest'
import {
  MOBILE_QUERY,
  hasPlannerEdition,
  isDeveloperOnly,
  isSlotPcOnly,
  plannerModeFor,
  useIsMobile,
} from '../mobileEdition.js'
import catalog from '../../data/missionCatalog.js'

const dev = { id: 'a', modes: ['developer'] }
const both = { id: 'b', modes: ['developer', 'plannerMeeting', 'plannerReview'] }
const reviewOnly = { id: 'c', modes: ['developer', 'plannerReview'] }

describe('mobileEdition — 미션 분류', () => {
  it('코딩만 있는 미션만 developer 전용', () => {
    expect(isDeveloperOnly(dev)).toBe(true)
    expect(isDeveloperOnly(both)).toBe(false)
    expect(isDeveloperOnly(reviewOnly)).toBe(false)
    expect(isDeveloperOnly({ id: 'x' })).toBe(true)
    expect(isDeveloperOnly(undefined)).toBe(false)
    expect(hasPlannerEdition(dev)).toBe(false)
  })

  it('기획자 모드 우선순위: 회의 → 검토 → 없음', () => {
    expect(plannerModeFor(both)).toBe('plannerMeeting')
    expect(plannerModeFor(reviewOnly)).toBe('plannerReview')
    expect(plannerModeFor(dev)).toBeNull()
    expect(plannerModeFor(undefined)).toBeNull()
  })

  it('실제 카탈로그: 기획자 에디션이 있는 미션은 ktx·homeplus 2개', () => {
    const planner = catalog.missions.filter(hasPlannerEdition)
    expect(planner).toHaveLength(2)
    planner.forEach((m) => expect(plannerModeFor(m)).not.toBeNull())
  })

  it('루틴 칸: 코딩 전용 미션 칸만 PC 안내', () => {
    const missions = [dev, both]
    expect(isSlotPcOnly({ missionId: 'a' }, missions)).toBe(true)
    expect(isSlotPcOnly({ missionId: 'b' }, missions)).toBe(false)
    expect(isSlotPcOnly({ missionId: null }, missions)).toBe(false)
    expect(isSlotPcOnly({ missionId: 'zzz' }, missions)).toBe(false)
  })
})

describe('mobileEdition — useIsMobile', () => {
  it('768px 경계 쿼리를 쓰고 변경 이벤트를 따라간다', () => {
    let listener = null
    const mql = {
      matches: true,
      addEventListener: (_, fn) => { listener = fn },
      removeEventListener: vi.fn(),
    }
    const matchMedia = vi.fn(() => mql)
    vi.stubGlobal('window', { matchMedia })
    const isMobile = useIsMobile()
    expect(matchMedia).toHaveBeenCalledWith('(max-width: 767px)')
    expect(MOBILE_QUERY).toBe('(max-width: 767px)')
    expect(isMobile.value).toBe(true)
    listener({ matches: false })
    expect(isMobile.value).toBe(false)
    vi.unstubAllGlobals()
  })

  it('matchMedia 가 없으면 PC 로 본다', () => {
    vi.stubGlobal('window', {})
    expect(useIsMobile().value).toBe(false)
    vi.unstubAllGlobals()
  })
})
