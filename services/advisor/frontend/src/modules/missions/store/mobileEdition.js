// 모바일(폭 767px 이하)에서는 코드를 직접 고치는 실습을 PC 로 미루고 기획자 에디션을 앞세운다 (TKT-262·D-047).
import { getCurrentScope, onScopeDispose, ref } from 'vue'

export const MOBILE_QUERY = '(max-width: 767px)'
export const PC_ONLY_LABEL = 'PC에서 열기'
export const PC_ONLY_NOTICE = '이 미션은 코드를 직접 고치는 실습이라 PC에서 열 수 있습니다'

// 여행(Voyage) 정류장과 이어진 코딩 미션 → 정류장 id. 모바일 PC 안내 화면에서 정류장으로 돌아가는 링크에 쓴다.
export const VOYAGE_STOPS = {
  'v1900-f-belvedere-route': 'day-6-belvedere',
  'v1900-6-salt-mine': 'day-4-hallstatt',
}
export const VOYAGE_BACK_LABEL = '이 미션의 정류장으로 ←'

const PLANNER_MODES = ['plannerMeeting', 'plannerReview']

// 기획자 에디션이 하나라도 있으면 true (mission.modes 기준 — 목록용 요약 미션에도 modes 는 있다).
export function hasPlannerEdition(mission) {
  return !!mission?.modes?.some((mode) => PLANNER_MODES.includes(mode))
}

// 코딩 에디션만 있는 미션. 미션 자체를 모르면(undefined) false — 막을 근거가 없다.
export function isDeveloperOnly(mission) {
  return !!mission && !hasPlannerEdition(mission)
}

// 모바일 기본 모드: plannerMeeting 우선, 없으면 plannerReview, 둘 다 없으면 null.
export function plannerModeFor(mission) {
  if (mission?.modes?.includes('plannerMeeting')) return 'plannerMeeting'
  if (mission?.modes?.includes('plannerReview')) return 'plannerReview'
  return null
}

// 오늘 루틴 칸: 모바일에서 코딩 전용 미션을 가리키면 PC 안내 대상.
export function isSlotPcOnly(slot, missions) {
  if (!slot?.missionId) return false
  return isDeveloperOnly(missions.find((mission) => mission.id === slot.missionId))
}

// 모바일 판정은 matchMedia 하나로 — 창 크기가 바뀌면 따라간다.
export function useIsMobile() {
  const isMobile = ref(false)
  if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') return isMobile
  const query = window.matchMedia(MOBILE_QUERY)
  isMobile.value = query.matches
  const onChange = (event) => { isMobile.value = event.matches }
  query.addEventListener('change', onChange)
  if (getCurrentScope()) onScopeDispose(() => query.removeEventListener('change', onChange))
  return isMobile
}
