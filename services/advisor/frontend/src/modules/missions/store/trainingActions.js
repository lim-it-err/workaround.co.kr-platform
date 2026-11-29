// 오늘의 훈련·게임·시즌·사건 파일·입력 원칙 액션 — useMissions() 가 펼쳐 쓴다.
// 공개 메서드 이름·동작은 missions.js 에 있던 그대로다.
import seasons from '../data/sampleSeasons.js'
import {
  activeSeason,
  buildSeasonOverview,
  lifetimeTotals,
  lockSeasonEnding,
  startNewSeason as createNewSeason,
} from './seasonStats.js'
import {
  buildRoutineForDate,
  computeStreak,
  localDateStr,
  ongoingCaseBanner,
} from './dailyRoutine.js'

export function createTrainingActions({
  state,
  persist,
  gainSeasonStat,
  reviewVersions,
  getProbeAssets,
  getBoundaryAssets,
}) {
  return {
    // ---- 오늘의 훈련(데일리 루틴) ----
    // { date, name, tagline, slots: [...], streak } — 요일마다 다른 테마(월~금 3슬롯, 주말 2슬롯).
    // 콘텐츠가 아직 덜 채워져 있어도(특정 missionType이 하나도 없어도) 항상 안전하게 폴백한다.
    routineToday() {
      const dateStr = localDateStr()
      const built = buildRoutineForDate(state, dateStr, reviewVersions)

      const doneCount = built.slots.filter((s) => s.done).length
      if (state.routineHistory[dateStr] !== doneCount) {
        state.routineHistory[dateStr] = doneCount
        persist()
      }

      const streak = computeStreak(state, doneCount)

      return { date: dateStr, name: built.name, tagline: built.tagline, slots: built.slots, streak }
    },

    // 다른 요일 미리보기 — 그 요일이 다음에 돌아오는 날짜 기준으로 덱을 빌드한다.
    // routineToday()와 달리 히스토리 기록 부수효과가 없다. 체크·완료 판정은 당일에만 의미가 있다.
    routineForWeekday(weekday) {
      const cursor = new Date()
      const diff = (weekday - cursor.getDay() + 7) % 7
      cursor.setDate(cursor.getDate() + diff)
      const dateStr = localDateStr(cursor)
      const built = buildRoutineForDate(state, dateStr, reviewVersions)
      return { date: dateStr, name: built.name, tagline: built.tagline, slots: built.slots, isToday: diff === 0 }
    },

    ongoingCaseBanner() {
      return ongoingCaseBanner(state, localDateStr())
    },

    // 슬롯 하나의 수동 체크('읽었어요' 등). checkIndex는 routineToday()가 돌려준 slot.checkIndex.
    checkRoutineSlot(checkIndex) {
      const dateStr = localDateStr()
      const entry = (state.routineChecks[dateStr] ??= {})
      entry[checkIndex] = true
      gainSeasonStat('culture', 1, `routine-check:${checkIndex}`)
      persist()
    },

    completeSwipeSession() {
      const dateStr = localDateStr()
      if (state.swipeSessions[dateStr]) return false
      state.swipeSessions[dateStr] = true
      persist()
      return true
    },

    probeRoundForDate(dateStr = localDateStr()) {
      const dailyProbeRounds = getProbeAssets()?.rounds ?? []
      const savedRoundId = state.probeSessions[dateStr]?.roundId
      return dailyProbeRounds.find((round) => round.id === savedRoundId)
        ?? getProbeAssets()?.pickProbeRound(dailyProbeRounds, dateStr)
    },

    chooseProbe(probeKey) {
      const dateStr = localDateStr()
      if (state.probeSessions[dateStr]) return false
      const dailyProbeRounds = getProbeAssets()?.rounds ?? []
      const round = dailyProbeRounds.find(
        (candidate) => candidate.id === getProbeAssets()?.pickProbeRound(dailyProbeRounds, dateStr)?.id,
      )
      const session = getProbeAssets()?.beginProbeSession(round, probeKey)
      if (!session) return false

      state.probeSessions[dateStr] = session
      persist()
      return true
    },

    chooseProbeVerdict(verdictKey) {
      const dateStr = localDateStr()
      const session = state.probeSessions[dateStr]
      const dailyProbeRounds = getProbeAssets()?.rounds ?? []
      const round = dailyProbeRounds.find((candidate) => candidate.id === session?.roundId)
      const settled = getProbeAssets()?.settleProbeSession(round, session, verdictKey)
      if (!session || settled === session) return false

      state.probeSessions[dateStr] = settled
      gainSeasonStat('judgment', 2, `probe-verdict:${round.id}`)
      if (session.probeKey === round.bestProbeKey) {
        gainSeasonStat('vision', 1, `probe-best:${round.id}`)
      }
      persist()
      return true
    },

    boundaryRoundForDate(dateStr = localDateStr()) {
      const dailyBoundaryRounds = getBoundaryAssets()?.rounds ?? []
      const savedRoundId = state.boundarySessions[dateStr]?.roundId
      return dailyBoundaryRounds.find((round) => round.id === savedRoundId)
        ?? getBoundaryAssets()?.pickBoundaryRound(dailyBoundaryRounds, dateStr)
    },

    chooseBoundary(boundaryKey) {
      const dateStr = localDateStr()
      if (state.boundarySessions[dateStr]) return false
      const dailyBoundaryRounds = getBoundaryAssets()?.rounds ?? []
      const round = getBoundaryAssets()?.pickBoundaryRound(dailyBoundaryRounds, dateStr)
      const session = getBoundaryAssets()?.beginBoundarySession(round, boundaryKey)
      if (!session) return false

      state.boundarySessions[dateStr] = session
      gainSeasonStat('vision', 2, `boundary-choice:${round.id}`)
      if (boundaryKey === round.recommendedKey) {
        gainSeasonStat('judgment', 1, `boundary-recommended:${round.id}`)
      }
      persist()
      return true
    },

    seasonOverview(seasonId = state.seasons.activeId) {
      const season = seasonId ? state.seasons.byId[seasonId] ?? null : null
      if (lockSeasonEnding(season, state.routineHistory, seasons.seasonEndings)) persist()
      return buildSeasonOverview(season, state.routineHistory, seasons.seasonEndings)
    },

    pastSeasonOverviews() {
      return Object.values(state.seasons.byId)
        .filter((season) => season.id !== state.seasons.activeId && season.closedAt)
        .sort((a, b) => b.start.localeCompare(a.start))
        .map((season) => buildSeasonOverview(
          season,
          state.routineHistory,
          seasons.seasonEndings,
        ))
    },

    lifetimeSeasonTotals() {
      return lifetimeTotals(state.seasons)
    },

    seasonGain(source) {
      return [...(activeSeason(state.seasons)?.gains ?? [])]
        .reverse()
        .find((gain) => gain.source === source) ?? null
    },

    startNewSeason() {
      const current = activeSeason(state.seasons)
      if (lockSeasonEnding(current, state.routineHistory, seasons.seasonEndings)) persist()
      const result = createNewSeason(state.seasons)
      if (result.ok) persist()
      return result
    },

    chooseCardFork(cardId, choiceKey) {
      if (!cardId || !choiceKey || state.cardForkChoices[cardId]) return false
      state.cardForkChoices[cardId] = choiceKey
      state.cardForkChoiceDates[cardId] = localDateStr()
      gainSeasonStat('culture', 1, `card-fork:${cardId}`)
      persist()
      return true
    },

    // ---- 사건 파일(장애 포스트모템 추리 연속극) ----

    openCase(caseId, totalDays) {
      const today = localDateStr()
      const maximum = Math.max(1, Number(totalDays) || 1)
      const existing = state.caseProgress[caseId]
      if (!existing) {
        state.caseProgress[caseId] = { openedDays: 1, lastOpenedDate: today, lastViewedDate: today }
        persist()
        return state.caseProgress[caseId]
      }

      const openedDays = Math.min(maximum, Math.max(1, Number(existing.openedDays) || 1))
      const next = { ...existing, openedDays, lastViewedDate: today }
      if (!existing.lastOpenedDate) {
        next.lastOpenedDate = today
      } else if (existing.lastOpenedDate < today && openedDays < maximum) {
        next.openedDays = openedDays + 1
        next.lastOpenedDate = today
      }

      if (JSON.stringify(next) !== JSON.stringify(existing)) {
        state.caseProgress[caseId] = next
        persist()
      }
      return state.caseProgress[caseId]
    },

    bingeCase(caseId, totalDays) {
      const maximum = Math.max(1, Number(totalDays) || 1)
      const existing = state.caseProgress[caseId] ?? {}
      state.caseProgress[caseId] = {
        ...existing,
        openedDays: maximum,
        lastOpenedDate: localDateStr(),
      }
      persist()
    },

    chooseCaseVerdict(caseId, verdict, answerKey, totalDays) {
      const progress = state.caseProgress[caseId]
      if (!progress || progress.verdict || !verdict || progress.openedDays < totalDays) return false

      progress.verdict = verdict
      gainSeasonStat('judgment', 2, `case-verdict:${caseId}`)
      if (verdict === answerKey) gainSeasonStat('judgment', 1, `case-correct:${caseId}`)
      persist()
      return true
    },

    // ---- 입력 원칙: 선택 우선, 타이핑은 선택 ----

    // findings/critique 구조화 빌더 — 카드 초안을 미션별로 저장(제출 전까지 유지).
    getFindingsDraft(missionId) {
      return state.findingsDrafts[missionId] ?? []
    },

    setFindingsDraft(missionId, cards) {
      state.findingsDrafts[missionId] = cards
      persist()
    },

    // 결말 예측 투표 — 원탭, 제출 전 한 번만 의미가 있다.
    getEndingPrediction(missionId) {
      return state.endingPredictions[missionId] ?? null
    },

    predictEnding(missionId, grade) {
      state.endingPredictions[missionId] = grade
      state.endingPredictionDates[missionId] = localDateStr()
      persist()
    },

    chooseExplainStarter(missionId, chipIndex) {
      if (!missionId || !Number.isInteger(chipIndex)) return false
      const dateStr = localDateStr()
      state.explainChipSelections[dateStr] = { missionId, chipIndex }
      persist()
      return true
    },

    settleEndingPrediction(missionId, actualGrade) {
      if (!actualGrade || state.endingPredictions[missionId] !== actualGrade) return false
      const gained = gainSeasonStat('judgment', 2, `ending-prediction:${missionId}`)
      if (gained.ok || ['ended', 'no-season'].includes(gained.reason)) persist()
      return gained.ok
    },
  }
}
