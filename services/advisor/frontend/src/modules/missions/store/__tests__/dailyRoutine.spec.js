import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import {
  buildRoutineForDate,
  computeStreak,
  localDateStr,
  ongoingCaseBanner,
  projectSubMissionUnlocked,
} from '../dailyRoutine.js'
import { routineCases } from '../../data/routineCatalog.js'

// 2026-08-03 = 월요일. 엔진이 요일·날짜 시드로만 결정하는 순수 함수라는 점을 고정한다.
const MON = '2026-08-03'
const FRI = '2026-08-07'
const SAT = '2026-08-08'
const SUN = '2026-08-09'

function emptyState(overrides = {}) {
  return {
    missions: [],
    projects: [],
    submissions: {},
    explanations: {},
    meetingChats: {},
    plannerSubmissions: {},
    projectSubmissions: {},
    routineHistory: {},
    routineChecks: {},
    swipeSessions: {},
    endingPredictions: {},
    endingPredictionDates: {},
    explainChipSelections: {},
    caseProgress: {},
    cardForkChoices: {},
    cardForkChoiceDates: {},
    ...overrides,
  }
}

const noReviews = () => []

describe('dailyRoutine 엔진', () => {
  beforeEach(() => {
    vi.useFakeTimers()
    vi.setSystemTime(new Date('2026-08-03T09:00:00+09:00'))
  })
  afterEach(() => vi.useRealTimers())

  it('요일마다 이름이 다르고 평일은 3슬롯, 주말은 2슬롯이다', () => {
    const state = emptyState()
    const mon = buildRoutineForDate(state, MON, noReviews)
    const sat = buildRoutineForDate(state, SAT, noReviews)
    const sun = buildRoutineForDate(state, SUN, noReviews)
    expect(mon.name).toBe('수사의 월요일')
    expect(mon.slots).toHaveLength(3)
    expect(sat.name).toBe('몰입의 주말')
    expect(sat.slots).toHaveLength(2)
    expect(sun.name).toBe('몰입의 주말')
    expect(sun.slots).toHaveLength(2)
  })

  it('같은 날짜·같은 상태면 항상 같은 결과를 낸다(날짜 시드)', () => {
    const state = emptyState()
    const a = buildRoutineForDate(state, MON, noReviews)
    const b = buildRoutineForDate(state, MON, noReviews)
    expect(JSON.stringify(a)).toBe(JSON.stringify(b))
  })

  it('빈 상태(미션·프로젝트 없음)에서도 던지지 않고 안전한 폴백 슬롯을 만든다', () => {
    const state = emptyState()
    for (const date of ['2026-08-03', '2026-08-04', '2026-08-05', '2026-08-06', FRI, SAT, SUN]) {
      const built = buildRoutineForDate(state, date, noReviews)
      expect(built.slots.length).toBeGreaterThanOrEqual(2)
      expect(built.slots.every((slot) => typeof slot.done === 'boolean')).toBe(true)
    }
    const tue = buildRoutineForDate(state, '2026-08-04', noReviews)
    expect(tue.slots[0].label).toBe('브리핑 읽기')
    expect(tue.slots[0].missionId).toBeNull()
    const sat = buildRoutineForDate(state, SAT, noReviews)
    expect(sat.slots[1].label).toBe('오늘은 이어갈 소미션이 없습니다')
  })

  it('머지 or 반려를 끝낸 날짜는 해당 슬롯이 완료로 보인다', () => {
    const state = emptyState({ swipeSessions: { [MON]: true } })
    const swipe = buildRoutineForDate(state, MON, noReviews).slots.find((s) => s.kind === 'swipeReview')
    expect(swipe.done).toBe(true)
    const other = buildRoutineForDate(emptyState(), MON, noReviews).slots.find((s) => s.kind === 'swipeReview')
    expect(other.done).toBe(false)
  })

  it('금요일 회고는 주입된 reviewVersions 의 최신 버전 앵커로 연결한다', () => {
    const missions = [{ id: 'm1', title: '첫 미션', missionType: '구현' }]
    const state = emptyState({ missions, submissions: { m1: [{ submittedAt: new Date().toISOString() }] } })
    const none = buildRoutineForDate(state, FRI, noReviews).slots[0]
    expect(none.label).toBe('아직 되짚을 리뷰가 없습니다')
    const two = buildRoutineForDate(state, FRI, (id) => (id === 'm1' ? [{}, {}] : [])).slots[0]
    expect(two.linkTo).toBe('/missions/m1/review?version=2#review-v2')
    expect(two.manualCheckable).toBe(true)
  })

  it('computeStreak: 오늘 완료분을 더해 어제부터 연속된 날만 센다', () => {
    const state = emptyState({
      routineHistory: { '2026-08-02': 2, '2026-08-01': 1, '2026-07-30': 3 }, // 7/31 공백
    })
    expect(computeStreak(state, 1)).toBe(3)
    expect(computeStreak(state, 0)).toBe(2)
  })

  it('computeStreak: 어제가 비면 오늘 기록만 1일로 센다', () => {
    expect(computeStreak(emptyState(), 2)).toBe(1)
    expect(computeStreak(emptyState(), 0)).toBe(0)
  })

  it('localDateStr 은 UTC 가 아니라 로컬 자정 기준으로 날짜가 바뀐다', () => {
    expect(localDateStr(new Date(2026, 7, 3, 23, 59, 59))).toBe('2026-08-03')
    expect(localDateStr(new Date(2026, 7, 4, 0, 0, 0))).toBe('2026-08-04')
  })

  it('ongoingCaseBanner: 진행 중 사건이 없으면 null, 있으면 다음 일차를 가리킨다', () => {
    const caseFile = routineCases[0]
    expect(ongoingCaseBanner(emptyState(), MON)).toBeNull()
    const state = emptyState({
      caseProgress: { [caseFile.id]: { openedDays: 1, lastOpenedDate: '2026-08-02' } },
    })
    const banner = ongoingCaseBanner(state, MON)
    expect(banner.caseId).toBe(caseFile.id)
    expect(banner.day).toBe(Math.min(caseFile.days.length, 2))
    expect(banner.linkTo).toBe(`/games/case/${caseFile.id}`)
    const sameDay = ongoingCaseBanner(state, '2026-08-02')
    expect(sameDay.day).toBe(1)
    const finished = emptyState({
      caseProgress: { [caseFile.id]: { openedDays: 1, verdict: 'x' } },
    })
    expect(ongoingCaseBanner(finished, MON)).toBeNull()
  })

  it('projectSubMissionUnlocked: 첫 소미션은 열려 있고 다음은 직전 제출 뒤에 열린다', () => {
    const project = { subMissions: [{ id: 's1' }, { id: 's2' }] }
    const state = emptyState()
    expect(projectSubMissionUnlocked(state, project, 0)).toBe(true)
    expect(projectSubMissionUnlocked(state, project, 1)).toBe(false)
    state.projectSubmissions.s1 = { files: [] }
    expect(projectSubMissionUnlocked(state, project, 1)).toBe(true)
    expect(projectSubMissionUnlocked(state, project, 2)).toBe(false)
    expect(projectSubMissionUnlocked(state, project, -1)).toBe(false)
    expect(projectSubMissionUnlocked(state, null, 0)).toBe(false)
  })
})
