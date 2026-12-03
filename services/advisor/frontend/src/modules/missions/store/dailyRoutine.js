// 오늘의 훈련(데일리 루틴) 엔진 — 순수 함수. state 와 reviewVersions(조회 함수)를 인자로 받는다.
import { routineCards, routineCases } from '../data/routineCatalog.js'
import { localDateKey } from './seasonStats.js'

// 로컬 자정 기준 'YYYY-MM-DD'. 커밋 시각 판정(오늘 제출/설명 여부)에 UTC를 쓰면
// 자정 근처에서 하루가 밀릴 수 있어 항상 로컬 기준으로 통일한다.
export function localDateStr(d = new Date()) {
  return localDateKey(d)
}

// 날짜 문자열을 회전 인덱스로 — 같은 날엔 항상 같은 미션이 뽑히고, 날짜가 바뀌면 순환한다.
function dateSeed(dateStr) {
  let h = 0
  for (let i = 0; i < dateStr.length; i++) h = (h * 31 + dateStr.charCodeAt(i)) >>> 0
  return h
}

function pickBySeed(list, seed) {
  if (!list.length) return null
  return list[seed % list.length]
}

const NO_CODE_TYPES = ['코드 판독', '설계 리뷰']

function hasSubmissionOn(state, missionId, dateStr) {
  const versions = state.submissions[missionId]
  if (!versions?.length) return false
  return versions.some((v) => v.submittedAt && localDateStr(new Date(v.submittedAt)) === dateStr)
}

function hasExplanationOn(state, missionId, dateStr) {
  const exp = state.explanations[missionId]
  if (!exp?.submittedAt) return false
  return localDateStr(new Date(exp.submittedAt)) === dateStr
}

function hasProjectSubmissionOn(state, subMissionId, dateStr) {
  const sub = state.projectSubmissions[subMissionId]
  if (!sub?.submittedAt) return false
  return localDateStr(new Date(sub.submittedAt)) === dateStr
}

function submittedWithinDays(state, missionId, days) {
  const versions = state.submissions[missionId]
  if (!versions?.length) return false
  const cutoff = Date.now() - days * 86_400_000
  return versions.some((v) => v.submittedAt && new Date(v.submittedAt).getTime() >= cutoff)
}

function missionsWithoutSubmission(state, pool) {
  return pool.filter((m) => !state.submissions[m.id]?.length)
}

function missionsWithoutExplanation(pool, state) {
  return pool.filter((m) => !state.explanations[m.id])
}

// 우선순위대로 pool을 훑다가, 비어있지 않은 첫 pool에서 날짜-시드로 하나 뽑는다.
// 콘텐츠가 아직 덜 채워진 상태(예: 특정 missionType이 하나도 없음)에서도 항상 뭔가를 반환하려는 방어적 선택기.
function pickFromPools(pools, seed) {
  for (const pool of pools) {
    if (pool?.length) return pickBySeed(pool, seed)
  }
  return null
}

// 저녁 슬롯(설명 훈련) 공통 픽커: 제출은 했지만 설명이 없는 미션 우선, 소진 시 설명 없는 아무 미션.
function pickExplainMission(state, seed) {
  const submittedNoExplain = state.missions.filter(
    (m) => state.submissions[m.id]?.length && !state.explanations[m.id],
  )
  const noExplainAny = missionsWithoutExplanation(state.missions, state)
  return pickFromPools([submittedNoExplain, noExplainAny, state.missions], seed)
}

// 주말 슬롯: 다음에 풀어야 할 프로젝트 소미션(해금됐지만 미제출) — 여러 프로젝트가 있으면 날짜-시드로 순환.
function nextProjectSubMission(state, seed) {
  const candidates = []
  for (const project of state.projects ?? []) {
    const subs = project.subMissions ?? []
    for (let i = 0; i < subs.length; i++) {
      const sm = subs[i]
      const unlocked = i === 0 || !!state.projectSubmissions[subs[i - 1].id]
      if (unlocked && !state.projectSubmissions[sm.id]) {
        candidates.push({ project, subMission: sm })
        break
      }
    }
  }
  return candidates.length ? candidates[seed % candidates.length] : null
}

export function projectSubMissionUnlocked(state, project, index) {
  if (!project?.subMissions?.length || index < 0 || index >= project.subMissions.length) return false
  if (index === 0) return true
  return !!state.projectSubmissions[project.subMissions[index - 1].id]
}

// 슬롯 하나의 표준 모양을 만든다. mission이 주어지면 title/링크를 미션 기준으로 채우고,
// title/linkTo를 직접 넘기면(자유 슬롯 등 특정 미션에 안 묶이는 경우) 그걸 우선한다.
function makeRoutineSlot(state, {
  kind,
  mission = null,
  title = null,
  linkTo,
  emoji,
  time,
  label,
  done,
  dateStr,
  manualCheckable = false,
  checkIndex = null,
  checkLabel = '읽었어요 ✓',
}) {
  const manualChecked = checkIndex != null ? !!state.routineChecks[dateStr]?.[checkIndex] : false
  return {
    kind,
    missionId: mission?.id ?? null,
    title: title ?? mission?.title ?? null,
    linkTo: linkTo !== undefined ? linkTo : mission ? `/missions/${mission.id}` : null,
    emoji,
    time,
    label,
    done,
    manualCheckable,
    manualChecked,
    checkIndex,
    checkLabel,
  }
}

// 월/화 아침 슬롯 공통 픽커: 원하는 missionType을 우선하되, 없으면 코드 판독/설계 리뷰 어느 쪽이든,
// 그마저 없으면 아무 미션으로 물러난다. 라벨은 실제로 뽑힌 미션의 종류를 따른다 —
// 콘텐츠가 덜 채워진 상태(예: 코드 판독이 아직 없음)에서 엉뚱한 라벨을 붙이지 않기 위해서다.
function pickNoCodeMorningMission(state, preferredType, seed) {
  const typed = state.missions.filter((m) => m.missionType === preferredType)
  return pickFromPools(
    [
      missionsWithoutSubmission(state, typed),
      typed,
      state.missions.filter((m) => NO_CODE_TYPES.includes(m.missionType)),
      missionsWithoutSubmission(state, state.missions),
      state.missions,
    ],
    seed,
  )
}

function noCodeReadLabel(mission) {
  if (!mission) return '브리핑 읽기'
  if (mission.missionType === '코드 판독') return '코드 판독 읽기'
  if (mission.missionType === '설계 리뷰') return '설계 리뷰 미션 읽기'
  return '브리핑 읽기' // 폴백: 코드 판독/설계 리뷰가 하나도 없어 아무 미션이나 뽑힌 경우
}

function pickForkCard(seed) {
  return pickBySeed(routineCards.readingCards, seed)
}

function pickCaseFile(state, seed, dateStr) {
  const viewedToday = routineCases.find(
    (caseFile) => state.caseProgress[caseFile.id]?.lastViewedDate === dateStr,
  )
  if (viewedToday) return viewedToday

  const ongoing = routineCases.filter((caseFile) => {
    const progress = state.caseProgress[caseFile.id]
    return progress && !progress.verdict && (progress.openedDays ?? 0) < caseFile.days.length
  })
  return pickBySeed(ongoing, seed) ?? routineCases[0] ?? null
}

function caseClueTitle(state, caseFile, dateStr) {
  if (!caseFile) return null
  const progress = state.caseProgress[caseFile.id]
  const opened = Math.min(caseFile.days.length, Math.max(0, Number(progress?.openedDays) || 0))
  const canAdvance = progress?.lastOpenedDate && progress.lastOpenedDate < dateStr
  const day = Math.min(caseFile.days.length, opened + (canAdvance || opened === 0 ? 1 : 0))
  return `${caseFile.title} · ${Math.max(1, day)}일차`
}

function caseClueDone(state, caseFile, dateStr) {
  if (!caseFile) return false
  const progress = state.caseProgress[caseFile.id]
  return progress?.lastOpenedDate === dateStr || progress?.lastViewedDate === dateStr
}

export function ongoingCaseBanner(state, dateStr) {
  const caseFile = routineCases.find((entry) => {
    const progress = state.caseProgress[entry.id]
    return progress && !progress.verdict
  })
  if (!caseFile) return null

  const progress = state.caseProgress[caseFile.id]
  const opened = Math.min(caseFile.days.length, Math.max(0, Number(progress.openedDays) || 0))
  const canAdvance = !progress.lastOpenedDate || progress.lastOpenedDate < dateStr
  const day = Math.min(caseFile.days.length, opened + (canAdvance && opened < caseFile.days.length ? 1 : 0))
  return {
    caseId: caseFile.id,
    title: caseFile.title,
    day: Math.max(1, day),
    linkTo: `/games/case/${caseFile.id}`,
  }
}

function makeCardForkRoutineSlot(state, {
  card,
  dateStr,
  emoji,
  time,
  label,
  checkIndex,
}) {
  const alreadyChosen = !!(card && state.cardForkChoices[card.id])
  const chosenToday = !!(card && state.cardForkChoiceDates[card.id] === dateStr)
  const rereadChecked = !!state.routineChecks[dateStr]?.[checkIndex]
  const canCheckReread = alreadyChosen && !chosenToday

  return makeRoutineSlot(state, {
    kind: 'cardFork',
    title: card?.bookTitle ?? null,
    linkTo: card ? `/games/practice/reading/${card.id}` : '/games',
    emoji: card?.emoji ?? emoji,
    time,
    label,
    done: chosenToday || (canCheckReread && rereadChecked),
    dateStr,
    manualCheckable: canCheckReread,
    checkIndex,
    checkLabel: '다시 읽었어요 ✓',
  })
}

function pickEndingMission(state, seed, dateStr) {
  const endingMissions = state.missions.filter(
    (mission) => mission.endings?.some((ending) => ending.grade !== 'hidden'),
  )
  const pickedToday = endingMissions.find(
    (mission) => state.endingPredictionDates[mission.id] === dateStr,
  )
  if (pickedToday) return pickedToday
  return pickFromPools(
    [endingMissions.filter((mission) => !state.endingPredictions[mission.id]), endingMissions],
    seed,
  )
}

function pickExplainStarterMission(state, seed, dateStr) {
  const pickedToday = state.explainChipSelections[dateStr]?.missionId
  if (pickedToday) {
    const mission = state.missions.find((entry) => entry.id === pickedToday)
    if (mission) return mission
  }
  return pickExplainMission(state, seed)
}

function pickMeetingMission(state, seed) {
  const meetingMissions = state.missions.filter(
    (mission) => mission.modes?.includes('plannerMeeting') && mission.plannerMeeting,
  )
  return pickBySeed(meetingMissions, seed)
}

function meetingQuestionCountOn(state, missionId, dateStr) {
  if (!missionId) return 0
  return (state.meetingChats[missionId] ?? []).filter(
    (message) => message.role === 'me'
      && message.at
      && localDateStr(new Date(message.at)) === dateStr,
  ).length
}

// ---- 요일별 루틴 템플릿 ----
// 월~금은 3슬롯(출근길/점심/저녁), 주말은 2슬롯(오전/오후) — "3칸 강요 없음"의 주말 버전.

function buildMonday(state, seed, dateStr) {
  const caseFile = pickCaseFile(state, seed, dateStr)
  const forkCard = pickForkCard(seed)

  return {
    name: '수사의 월요일',
    tagline: '단서를 열고, 판정을 내리고, 마지막엔 한 갈래를 고릅니다.',
    slots: [
      makeRoutineSlot(state, {
        kind: 'caseClue',
        title: caseClueTitle(state, caseFile, dateStr),
        linkTo: caseFile ? `/games/case/${caseFile.id}` : '/games',
        emoji: '🚆',
        time: '출근길 · ~11시',
        label: '사건 파일 오늘 단서',
        done: caseClueDone(state, caseFile, dateStr),
        dateStr,
      }),
      makeRoutineSlot(state, { kind: 'swipeReview', title: '오늘의 판정 5장', linkTo: '/routine/swipe', emoji: '🍜', time: '점심 · 11~17시', label: '머지 or 반려', done: !!state.swipeSessions[dateStr], dateStr }),
      makeCardForkRoutineSlot(state, { card: forkCard, dateStr, emoji: '📖', time: '저녁 · 17시~', label: '카드 갈래 1장', checkIndex: 2 }),
    ],
  }
}

function buildTuesday(state, seed, dateStr) {
  const mission = pickNoCodeMorningMission(state, '설계 리뷰', seed)
  const predictionMission = pickEndingMission(state, seed, dateStr)

  return {
    name: '판정의 화요일',
    tagline: '읽고 예측하고 판정합니다 — 키보드 없이도 판단은 쌓입니다.',
    slots: [
      makeRoutineSlot(state, { kind: 'read', mission, linkTo: mission ? `/missions/${mission.id}?tab=briefing#mission-briefing` : '/missions', emoji: '🚆', time: '출근길 · ~11시', label: noCodeReadLabel(mission), done: !!state.routineChecks[dateStr]?.[0], dateStr, manualCheckable: true, checkIndex: 0 }),
      makeRoutineSlot(state, { kind: 'endingPrediction', mission: predictionMission, linkTo: predictionMission ? `/missions/${predictionMission.id}?tab=mission#ending-prediction` : '/missions', emoji: '🍜', time: '점심 · 11~17시', label: '결말 예측 1건', done: !!(predictionMission && state.endingPredictionDates[predictionMission.id] === dateStr), dateStr }),
      makeRoutineSlot(state, { kind: 'swipeReview', title: '오늘의 판정 5장', linkTo: '/routine/swipe', emoji: '🌙', time: '저녁 · 17시~', label: '머지 or 반려', done: !!state.swipeSessions[dateStr], dateStr }),
    ],
  }
}

function buildWednesday(state, seed, dateStr) {
  const card = pickForkCard(seed)
  const caseFile = pickCaseFile(state, seed, dateStr)
  const explainMission = pickExplainStarterMission(state, seed, dateStr)

  return {
    name: '교양의 수요일',
    tagline: '읽고 수사하고 문장의 첫 단추만 고릅니다.',
    slots: [
      makeCardForkRoutineSlot(state, { card, dateStr, emoji: '📖', time: '출근길 · ~11시', label: '독서 카드 + 갈래', checkIndex: 0 }),
      makeRoutineSlot(state, { kind: 'caseClue', title: caseClueTitle(state, caseFile, dateStr), linkTo: caseFile ? `/games/case/${caseFile.id}` : '/games', emoji: '🍜', time: '점심 · 11~17시', label: '사건 파일 오늘 단서', done: caseClueDone(state, caseFile, dateStr), dateStr }),
      makeRoutineSlot(state, { kind: 'explainStarter', mission: explainMission, linkTo: explainMission ? `/missions/${explainMission.id}?tab=explain#explain-starters` : '/missions', emoji: '🌙', time: '저녁 · 17시~', label: '설명 시작 칩 고르기 (문장 완성은 선택)', done: state.explainChipSelections[dateStr]?.missionId === explainMission?.id, dateStr }),
    ],
  }
}

function buildThursday(state, seed, dateStr) {
  const plannerCapable = state.missions.filter((m) => (m.modes?.length ?? 0) > 1)
  const mission = pickFromPools(
    [plannerCapable.filter((m) => !state.plannerSubmissions[m.id]?.review), plannerCapable, state.missions],
    seed,
  )
  const meetingMission = pickMeetingMission(state, seed)
  const forkCard = pickForkCard(seed)

  return {
    name: '기획자의 목요일',
    tagline: '코드가 아니라 결정을 씁니다 — 검토서로 여는 하루.',
    slots: [
      makeRoutineSlot(state, { kind: 'read', mission, emoji: '🚆', time: '출근길 · ~11시', label: mission ? '기획자 브리핑 읽기' : '브리핑 읽기', done: !!state.routineChecks[dateStr]?.[0], dateStr, manualCheckable: true, checkIndex: 0 }),
      makeRoutineSlot(state, { kind: 'plannerMeeting', mission: meetingMission, linkTo: meetingMission ? `/missions/${meetingMission.id}?mode=plannerMeeting#meeting-room` : '/missions', emoji: '🍜', time: '점심 · 11~17시', label: '회의 질문 칩 1개 던지기', done: meetingQuestionCountOn(state, meetingMission?.id, dateStr) >= 1, dateStr }),
      makeCardForkRoutineSlot(state, { card: forkCard, dateStr, emoji: '📖', time: '저녁 · 17시~', label: '카드 갈래 1장', checkIndex: 2 }),
    ],
  }
}

function buildFriday(state, seed, dateStr, reviewVersions) {
  const reviewedMissions = state.missions.filter((mission) => reviewVersions(mission.id).length)
  const recentlySubmitted = reviewedMissions.filter((mission) => submittedWithinDays(state, mission.id, 7))
  const recapMission = pickFromPools([recentlySubmitted, reviewedMissions], seed)
  const recapVersion = recapMission ? reviewVersions(recapMission.id).length : 0
  const recapChecked = !!state.routineChecks[dateStr]?.[0]
  const explainMission = pickExplainMission(state, seed)
  const explainDone = explainMission ? hasExplanationOn(state, explainMission.id, dateStr) : false

  return {
    name: '회고의 금요일',
    tagline: '한 주를 되짚고, 미뤄둔 것 하나를 메웁니다.',
    slots: [
      makeRoutineSlot(state, {
        kind: 'recapRead',
        mission: recapMission,
        linkTo: recapMission ? `/missions/${recapMission.id}/review?version=${recapVersion}#review-v${recapVersion}` : '/missions',
        emoji: '🚆',
        time: '출근길 · ~11시',
        label: recapMission ? '이번 주 리뷰 다시 읽기' : '아직 되짚을 리뷰가 없습니다',
        done: recapChecked,
        dateStr,
        manualCheckable: true,
        checkIndex: 0,
      }),
      makeRoutineSlot(state, { kind: 'swipeReview', title: '오늘의 판정 5장', linkTo: '/routine/swipe', emoji: '🍜', time: '점심 · 11~17시', label: '머지 or 반려', done: !!state.swipeSessions[dateStr], dateStr }),
      makeRoutineSlot(state, { kind: 'explain', mission: explainMission, linkTo: explainMission ? `/missions/${explainMission.id}?tab=explain` : '/missions', emoji: '🌙', time: '저녁 · 17시~', label: '설명 훈련 (선택·주중 유일 타이핑)', done: explainDone, dateStr }),
    ],
  }
}

function buildWeekend(state, seed, dateStr) {
  const card = pickBySeed(routineCards.cinemaCards, seed)
  const cardDone = !!state.routineChecks[dateStr]?.[0]

  const projectPick = nextProjectSubMission(state, seed)
  const projectDone = projectPick ? hasProjectSubmissionOn(state, projectPick.subMission.id, dateStr) : false

  return {
    name: '몰입의 주말',
    tagline: '슬롯은 두 개뿐입니다 — 코드 하나, 그리고 프로젝트 한 걸음.',
    slots: [
      makeRoutineSlot(state, {
        kind: 'cinemaCard',
        title: card?.filmTitle ?? null,
        linkTo: card ? `/games/practice/cinema/${card.id}` : '/games',
        emoji: card?.emoji ?? '🎬',
        time: '오전 세션',
        label: '시사회 카드 보기',
        done: cardDone,
        dateStr,
        manualCheckable: true,
        checkIndex: 0,
      }),
      makeRoutineSlot(state, {
        kind: 'project',
        mission: projectPick ? { id: projectPick.subMission.id, title: projectPick.subMission.title } : null,
        linkTo: projectPick ? `/projects/${projectPick.project.id}` : '/projects',
        emoji: '🚲',
        time: '오후 세션',
        label: projectPick ? '프로젝트 소미션 진행' : '오늘은 이어갈 소미션이 없습니다',
        done: projectDone,
        dateStr,
      }),
    ],
  }
}

// 요일(0=일~6=토)에 맞는 템플릿 빌더로 분기.
// reviewVersions(missionId) 는 금요일 슬롯이 리뷰 버전 수를 읽는 데 쓴다(missions.js 의 조회 헬퍼).
export function buildRoutineForDate(state, dateStr, reviewVersions) {
  const seed = dateSeed(dateStr)
  const weekday = new Date(`${dateStr}T00:00:00`).getDay()
  switch (weekday) {
    case 1: return buildMonday(state, seed, dateStr)
    case 2: return buildTuesday(state, seed, dateStr)
    case 3: return buildWednesday(state, seed, dateStr)
    case 4: return buildThursday(state, seed, dateStr)
    case 5: return buildFriday(state, seed, dateStr, reviewVersions)
    default: return buildWeekend(state, seed, dateStr) // 0=일, 6=토
  }
}

// 오늘(또는 어제까지)을 종점으로 하는 연속일 스트릭. routineHistory[date] >= 1 인 날이 연속됐는지 센다.
export function computeStreak(state, todayCount) {
  let streak = todayCount >= 1 ? 1 : 0
  const cursor = new Date()
  cursor.setDate(cursor.getDate() - 1)
  // 안전장치: 무한루프 방지용 최대 탐색 일수.
  for (let i = 0; i < 3650; i++) {
    const ds = localDateStr(cursor)
    const c = state.routineHistory[ds] ?? 0
    if (c < 1) break
    streak++
    cursor.setDate(cursor.getDate() - 1)
  }
  return streak
}
