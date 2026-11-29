// 학습자 기록의 localStorage 입출력 — 키·저장 JSON 모양의 단일 정의.
export const STORAGE_KEY = 'advisor.learner.v1'

// 제출 이력은 { files, submittedAt, by } 배열. 과거(단일 객체) 저장분을 배열로 감싸 마이그레이션한다.
export function migrateSubmissions(raw) {
  const result = {}
  for (const [id, val] of Object.entries(raw ?? {})) {
    if (Array.isArray(val)) result[id] = val
    else if (val && typeof val === 'object') result[id] = [val]
  }
  return result
}

export function hasLegacySubmission(raw) {
  return Object.values(raw ?? {}).some(
    (value) => value && typeof value === 'object' && !Array.isArray(value),
  )
}

export function loadPersisted() {
  try {
    return JSON.parse(localStorage.getItem(STORAGE_KEY)) ?? {}
  } catch {
    return {}
  }
}

export const JOURNAL_KEYS = [
  'chats',
  'meetingChats',
  'projectSubmissions',
  'routineHistory',
  'routineChecks',
  'swipeSessions',
  'probeSessions',
  'boundarySessions',
  'findingsDrafts',
  'endingPredictions',
  'endingPredictionDates',
  'explainChipSelections',
  'caseProgress',
  'cardForkChoices',
  'cardForkChoiceDates',
  'seasons',
]

export function saveLearner(state, journalUpdatedAt) {
  localStorage.setItem(
    STORAGE_KEY,
    JSON.stringify({
      submissions: state.submissions,
      explanations: state.explanations,
      chats: state.chats,
      meetingChats: state.meetingChats,
      plannerSubmissions: state.plannerSubmissions,
      learner: state.learner,
      advisorToken: state.advisorToken,
      projectSubmissions: state.projectSubmissions,
      reviews: state.reviews,
      routineHistory: state.routineHistory,
      routineChecks: state.routineChecks,
      swipeSessions: state.swipeSessions,
      probeSessions: state.probeSessions,
      boundarySessions: state.boundarySessions,
      findingsDrafts: state.findingsDrafts,
      endingPredictions: state.endingPredictions,
      endingPredictionDates: state.endingPredictionDates,
      explainChipSelections: state.explainChipSelections,
      caseProgress: state.caseProgress,
      cardForkChoices: state.cardForkChoices,
      cardForkChoiceDates: state.cardForkChoiceDates,
      seasons: state.seasons,
      _sync: { journalUpdatedAt },
    }),
  )
}
