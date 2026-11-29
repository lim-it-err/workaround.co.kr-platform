// missions 모듈 상태 조립. 프로토타입: 콘텐츠는 정적 샘플, 제출물은 localStorage.
// 실제 서비스에서는 백엔드 호출(missionsApi.js)·동기화(remoteSync.js)가 중심이 된다 (모듈 밖 인터페이스는 동일).
import { reactive } from 'vue'
import sampleCatalog from '../data/missionCatalog.js'
import projectSample from '../data/sampleProjects.js'
import seasons from '../data/sampleSeasons.js'
import { extraMissions } from '../data/inflightContent.js'
import {
  activeSeason,
  localDateKey,
  lockSeasonEnding,
  normalizeSeasons,
  recordSeasonGain,
} from './seasonStats.js'
import { createCourseCatalog, findCourse } from './courseCatalog.js'
import { syncLearnerNickname } from './learnerIdentity.js'
import { currentReviewSource, refreshMode } from './advisorMode.js'
import {
  fireAndForget,
  mockChatReply,
  requestChatPreview,
  requestReviewPreview,
  setAdvisorTokenGetter,
} from './missionsApi.js'
import { localDateStr, projectSubMissionUnlocked } from './dailyRoutine.js'
import {
  hasLegacySubmission,
  loadPersisted,
  migrateSubmissions,
  saveLearner,
} from './learnerStorage.js'
import { createRemoteSync } from './remoteSync.js'
import { createTrainingActions } from './trainingActions.js'

let fullSample = { sampleReviews: {}, sampleExplainFeedback: {}, sampleReputation: {} }
let courseCodingMissions = []
let probeAssets = null
let boundaryAssets = null

const baseMissions = [...sampleCatalog.missions, ...extraMissions]

function clampScore(n) {
  return Math.max(0, Math.min(100, Math.round(Number(n) || 0)))
}

export const PARTS = [
  { no: 1, title: '분리와 계약', tagline: '코드 안의 전쟁 — 책임을 나누고, 계약을 긋고, 레거시를 길들인다' },
  { no: 2, title: '구조와 세계', tagline: '시스템과 사람 — 경계는 코드가 아니라 세계에 긋는 것이다' },
  { no: 3, title: '현실의 압력', tagline: '테스트, 실패, 동시성, 데이터, 그리고 단순함 — 운영이 가르치는 것들' },
]

export const STAGES = [
  { no: 1, part: 1, title: '분리의 감각', question: '이 코드가 변경되는 이유는 몇 개인가?' },
  { no: 2, part: 1, title: '인터페이스는 계약', question: '호출자는 무엇을 알아야 하고, 무엇을 몰라야 하는가?' },
  { no: 3, part: 1, title: '의존성 역전', question: '도메인 로직이 DB 없이 테스트되는가?' },
  { no: 4, part: 1, title: '레거시 길들이기', question: '무엇이 부서질지 모른 채 어떻게 고치는가?' },
  { no: 5, part: 2, title: '거대한 구조', question: '어디서 모델을 갈라야 하는가?' },
  { no: 6, part: 2, title: '구조로 세상 읽기', question: '이 시스템의 세계관은 무엇인가?' },
  { no: 7, part: 3, title: '테스트가 설계를 이끈다', question: '테스트가 괴로운 건 테스트 탓인가, 설계 탓인가?' },
  { no: 8, part: 3, title: '실패를 설계하다', question: '이 시스템은 어떻게 죽고, 어떻게 다시 일어나는가?' },
  { no: 9, part: 3, title: '동시성의 감각', question: '이 코드에 두 명이 동시에 들어오면 무슨 일이 벌어지는가?' },
  { no: 10, part: 3, title: '데이터가 흐르는 길', question: '진실은 어디에 있고, 사본은 언제 거짓말하는가?' },
  { no: 11, part: 3, title: '단순함의 철학', question: '이 복잡함은 문제의 것인가, 우리가 만든 것인가?' },
]

const persisted = loadPersisted()
const submissionMigrationNeeded = hasLegacySubmission(persisted.submissions)
const seasonMigrationNeeded = !persisted.seasons && !!persisted.seasonStats
const state = reactive({
  missions: baseMissions,
  courses: createCourseCatalog(baseMissions),
  submissions: migrateSubmissions(persisted.submissions), // missionId -> [{ files, submittedAt, by }] (버전별, 재제출 시 append)
  explanations: persisted.explanations ?? {}, // missionId -> { text, submittedAt, by }
  chats: persisted.chats ?? {},               // missionId -> [{ role: 'me'|'agent', text, at }]
  // 기획자 모드: 회의 채팅 로그. missionId -> [{ role: 'me'|'stakeholder', text, at }]
  meetingChats: persisted.meetingChats ?? {},
  // 기획자 모드: 합의문/검토서 제출. missionId -> { meeting?: {text, submittedAt, by}, review?: {text, submittedAt, by} }
  plannerSubmissions: persisted.plannerSubmissions ?? {},
  // 학습자: 기록 구분용 닉네임. 인증 아님 — 단순 식별자.
  learner: persisted.learner ?? { nickname: '' },
  // 엔진 토큰은 기기별 localStorage 전용이며 journal 동기화 대상에 넣지 않는다.
  advisorToken: persisted.advisorToken ?? '',
  // 프로젝트 모드(맨땅에서): 캠페인 데이터.
  projects: projectSample.projects ?? [],
  // 프로젝트 모드 제출물. subMissionId -> { files, submittedAt, by }
  projectSubmissions: persisted.projectSubmissions ?? {},
  // 실서비스 리뷰 결과. missionId -> [{ content, overall, reviewedAt }] (버전별, 성공한 리뷰만 append)
  reviews: persisted.reviews ?? {},
  // 오늘의 훈련: 날짜별 완료 슬롯 수(0~3). { 'YYYY-MM-DD': number }
  routineHistory: persisted.routineHistory ?? {},
  // 오늘의 훈련: 읽기 전용 슬롯의 수동 체크('읽었어요' 등). { 'YYYY-MM-DD': { [slotCheckIndex]: boolean } }
  routineChecks: persisted.routineChecks ?? {},
  // 머지 or 반려 게임을 끝낸 날짜. { 'YYYY-MM-DD': true }
  swipeSessions: persisted.swipeSessions ?? {},
  // 한 번만 물어본다면: 날짜별 단 한 번의 관측·가설 지목.
  // { 'YYYY-MM-DD': { roundId, probeKey, verdictKey } }
  probeSessions: persisted.probeSessions ?? {},
  // 경계선 한 칸: 날짜별 최초 트랜잭션 경계 선택. 비교 열람은 저장하지 않는다.
  // { 'YYYY-MM-DD': { roundId, chosenKey } }
  boundarySessions: persisted.boundarySessions ?? {},
  // 입력 원칙 — 선택 우선: 코드 판독/설계 리뷰 제출의 구조화 빌더 카드 초안.
  // missionId -> [{ location, severity, symptom, cause, fix }]
  findingsDrafts: persisted.findingsDrafts ?? {},
  // 입력 원칙 — 결말 예측 투표(원탭). missionId -> 'calm' | 'hotfix' | 'dawn'
  endingPredictions: persisted.endingPredictions ?? {},
  // 결말 예측을 선택한 로컬 날짜. 일일 루틴 완료 판정에만 사용한다.
  endingPredictionDates: persisted.endingPredictionDates ?? {},
  // 설명 시작 칩을 고른 날짜별 기록. { 'YYYY-MM-DD': { missionId, chipIndex } }
  explainChipSelections: persisted.explainChipSelections ?? {},
  // 사건 파일 진행도. caseId -> { openedDays, lastOpenedDate, lastViewedDate, verdict? }
  caseProgress: persisted.caseProgress ?? {},
  // 독서·시사회 카드 갈래 질문의 최초 선택. cardId -> choice key
  cardForkChoices: persisted.cardForkChoices ?? {},
  // 카드 갈래를 최초 선택한 로컬 날짜. 당일 루틴 완료 판정에 사용한다.
  cardForkChoiceDates: persisted.cardForkChoiceDates ?? {},
  // 4주 시즌은 반복 인스턴스다. 구 seasonStats가 있으면 한 시즌으로 보존하고, 첫 방문은 명시적 시작을 기다린다.
  seasons: normalizeSeasons(persisted.seasons, persisted.seasonStats),
})

setAdvisorTokenGetter(() => state.advisorToken)

const sync = createRemoteSync({
  state,
  persist: (options) => persist(options),
  initialJournalUpdatedAt: persisted._sync?.journalUpdatedAt ?? null,
})

function persist({ syncJournal = true } = {}) {
  if (syncJournal) sync.touchJournal()
  saveLearner(state, sync.getJournalUpdatedAt())
  if (syncJournal) sync.queueJournalWrite()
}

// 단일 객체였던 구버전 제출은 메모리에서만 감싸 두지 않고, 로드 직후 배열 형태로 한 번 확정한다.
// 서버 동기화는 앱 시작 루틴이 담당하므로 이 마이그레이션 쓰기에서는 journal 전송을 만들지 않는다.
if (submissionMigrationNeeded || seasonMigrationNeeded) persist({ syncJournal: false })

function gainSeasonStat(stat, amount, source) {
  const gain = { date: localDateKey(), stat, amount, source }
  const current = activeSeason(state.seasons)
  const result = recordSeasonGain(current, gain)
  if (result.reason === 'ended') {
    lockSeasonEnding(current, state.routineHistory, seasons.seasonEndings)
  }
  if (['ended', 'no-season'].includes(result.reason)) {
    const duplicate = state.seasons.pendingGains.some((pending) =>
      pending.stat === stat && pending.source === source)
    if (!duplicate) state.seasons.pendingGains.push(gain)
  }
  return result
}

// 리뷰 조회 공통 헬퍼: 실제 저장된 리뷰가 있으면 그걸, 없으면(그리고 제출 이력이 있으면) 샘플로 폴백.
// 반환 형태는 항상 [{ content, overall, reviewedAt }] 배열.
function reviewVersions(missionId) {
  const stored = state.reviews[missionId]
  if (stored?.length) return stored
  if (state.submissions[missionId]?.length && fullSample.sampleReviews[missionId]) {
    const sampleReview = fullSample.sampleReviews[missionId]
    return [
      {
        content: { ...sampleReview, reputation: fullSample.sampleReputation?.[missionId] ?? null },
        overall: sampleReview.overall,
        reviewedAt: null, // null = 샘플(프로토타입) 리뷰라는 표식
      },
    ]
  }
  return []
}

export function useMissions() {
  return {
    state,
    stages: STAGES,

    getMission(id) {
      return state.missions.find((m) => m.id === id)
        ?? courseCodingMissions.find((mission) => mission.id === id)
    },

    hydrateMissionContent(sample, codingMissions = []) {
      if (sample?.missions?.length) {
        fullSample = sample
        const detailed = new Map(sample.missions.map((mission) => [mission.id, mission]))
        state.missions = state.missions.map((mission) => detailed.get(mission.id) ?? mission)
      }
      courseCodingMissions = codingMissions
    },

    hydrateProbeGame(rounds, engine) {
      probeAssets = { rounds: rounds ?? [], ...engine }
    },

    hydrateBoundaryGame(rounds, engine) {
      boundaryAssets = { rounds: rounds ?? [], ...engine }
    },

    getCourse(id) {
      return findCourse(state.courses, id)
    },

    missionStatus(id) {
      if (state.submissions[id]?.length) return '제출됨'
      return '진행 가능'
    },

    ...createTrainingActions({
      state,
      persist,
      gainSeasonStat,
      reviewVersions,
      getProbeAssets: () => probeAssets,
      getBoundaryAssets: () => boundaryAssets,
    }),

    // ---- 프로젝트 모드(맨땅에서): 여정 지도 캠페인 ----

    getProject(id) {
      return state.projects.find((p) => p.id === id)
    },

    // 소미션 i는 i===0 이거나 직전 소미션이 제출되어 있으면 해금.
    isSubMissionUnlocked(project, index) {
      return projectSubMissionUnlocked(state, project, index)
    },

    // { done, total, currentIndex } — currentIndex는 "지금 해야 할" 소미션 인덱스.
    // 전부 끝났으면 마지막 인덱스를 가리킨다(완료 표시용).
    projectProgress(projectId) {
      const project = state.projects.find((p) => p.id === projectId)
      const subMissions = project?.subMissions ?? []
      const total = subMissions.length
      const done = subMissions.filter((sm) => !!state.projectSubmissions[sm.id]).length
      const firstIncomplete = subMissions.findIndex((sm) => !state.projectSubmissions[sm.id])
      const currentIndex = total === 0 ? -1 : firstIncomplete === -1 ? total - 1 : firstIncomplete
      return { done, total, currentIndex }
    },

    submitSubMission(subMissionId, files) {
      const project = state.projects.find((candidate) =>
        candidate.subMissions?.some((subMission) => subMission.id === subMissionId))
      const index = project?.subMissions?.findIndex((subMission) => subMission.id === subMissionId) ?? -1
      if (!projectSubMissionUnlocked(state, project, index)) return false

      state.projectSubmissions[subMissionId] = {
        files: files.filter((f) => f.path.trim() && f.content.trim()),
        submittedAt: new Date().toISOString(),
        by: state.learner.nickname || null,
      }
      persist()
      return true
    },

    // 프로토타입: 소미션 리뷰는 사전 생성된 샘플.
    getSubReview(subMissionId) {
      if (!state.projectSubmissions[subMissionId]) return null
      return projectSample.sampleSubReviews?.[subMissionId] ?? null
    },

    setNickname(name) {
      const nickname = String(name ?? '').trim().slice(0, 12)
      state.learner.nickname = nickname
      syncLearnerNickname(nickname)
      persist({ syncJournal: false })
      return sync.startRecordSync(nickname)
    },

    setAdvisorToken(token) {
      state.advisorToken = String(token ?? '').trim()
      persist({ syncJournal: false })
    },

    // 앱 시작/닉네임 변경 때 자동 실행되며, 테스트와 수동 복구에서도 같은 진입점을 쓴다.
    syncRecords() {
      return sync.syncRecords()
    },

    // 코드 제출 + 실제 Reviewer 백엔드 호출. 제출 자체는 항상 저장되고(재제출은 새 버전으로 append),
    // 리뷰는 백엔드가 성공적으로 응답했을 때만 저장된다 — 실패 시 가짜 리뷰를 만들지 않는다.
    async submitCode(missionId, files) {
      const mission = state.missions.find((m) => m.id === missionId)
      const versions = (state.submissions[missionId] ??= [])
      const entry = {
        files: files.filter((f) => f.path.trim() && f.content.trim()),
        submittedAt: new Date().toISOString(),
        by: state.learner.nickname || null,
      }
      versions.push(entry)
      gainSeasonStat('vision', 3, `mission-submit:${missionId}`)
      persist()

      const nickname = state.learner.nickname
      const submissionSync = sync.queueSubmissionWrite(nickname, missionId, entry)

      if (!mission) return false

      try {
        const chatLog = state.chats[missionId] ?? []
        const chatTranscript = chatLog.length
          ? chatLog.map((m) => `[${m.role === 'me' ? '학습자' : '에이전트'}] ${m.text}`).join('\n')
          : null

        const payload = {
          mission: {
            title: mission.title,
            scenario: mission.scenario,
            requirements: mission.requirements ?? [],
            constraints: mission.constraints ?? [],
            rubric: mission.rubric ?? [],
            hiddenCases: mission.hiddenCases ?? [],
            endings: mission.endings ?? [],
            hiddenQuest: mission.hiddenQuest ?? null,
          },
          files: entry.files,
          chatTranscript,
        }

        const content = await requestReviewPreview(payload)
        const overall = clampScore((content.items ?? []).reduce((sum, it) => sum + (Number(it.score) || 0), 0))

        const reviews = (state.reviews[missionId] ??= [])
        await refreshMode() // 응답이 온 시점의 백엔드 프로필로 출처 표시
        const reviewEntry = { content, overall, reviewedAt: new Date().toISOString(), source: currentReviewSource() }
        reviews.push(reviewEntry)
        persist()
        sync.queueReviewWrite(nickname, missionId, submissionSync, reviewEntry)
        return true
      } catch {
        return false // 백엔드 불가/실패 — 저장된 리뷰 없음. UI는 이를 정직하게 드러낸다.
      }
    },

    submitExplanation(missionId, text) {
      state.explanations[missionId] = {
        text,
        submittedAt: new Date().toISOString(),
        by: state.learner.nickname || null,
      }
      gainSeasonStat('voice', 3, `explanation:${missionId}`)
      persist()
      sync.queueRecordWrite(
        state.learner.nickname,
        missionId,
        'explanation',
        state.explanations[missionId],
      )
    },

    // 저장된 실제 리뷰 버전 전체(최신순 아님 — 제출 순). 재제출 이력 셀렉터용.
    getReviews(missionId) {
      return reviewVersions(missionId).map((r) => ({ ...r.content, overall: r.overall, reviewedAt: r.reviewedAt, source: r.source ?? (r.reviewedAt ? null : 'practice') }))
    },

    // index 미지정 시 최신 리뷰. 실제 저장된 리뷰가 있으면 그것을, 없으면(s1-wine-01 한정) 샘플로 폴백, 그마저 없으면 null.
    getReview(missionId, index) {
      const list = reviewVersions(missionId)
      if (!list.length) return null
      const r = index != null && list[index] ? list[index] : list[list.length - 1]
      return { ...r.content, overall: r.overall, reviewedAt: r.reviewedAt, source: r.source ?? (r.reviewedAt ? null : 'practice') }
    },

    getExplainFeedback(missionId) {
      if (!state.explanations[missionId]) return null
      return fullSample.sampleExplainFeedback[missionId] ?? null
    },

    // 평판은 리뷰 응답에 포함되어 함께 저장된다. index 미지정 시 최신 리뷰의 평판.
    getReputation(missionId, index) {
      const list = reviewVersions(missionId)
      if (!list.length) return null
      const r = index != null && list[index] ? list[index] : list[list.length - 1]
      return r.content.reputation ?? null
    },

    chatMessages(missionId) {
      return state.chats[missionId] ?? []
    },

    meetingMessages(missionId) {
      return state.meetingChats[missionId] ?? []
    },

    getPlannerSubmission(missionId, kind) {
      return state.plannerSubmissions[missionId]?.[kind] ?? null
    },

    // 기획자 · 회의 모드: opener로 회의를 시작 (이미 시작했으면 무시).
    startMeeting(missionId, opener) {
      const log = (state.meetingChats[missionId] ??= [])
      if (log.length) return
      log.push({ role: 'stakeholder', text: opener, at: new Date().toISOString() })
      persist()
    },

    // 이해관계자 역의 Chat Agent 호출 — 백엔드 /chat/preview 우선, 실패 시 모의 응답(이해관계자 순환)으로 폴백.
    async sendMeetingChat(missionId, text, stakeholders = []) {
      const log = (state.meetingChats[missionId] ??= [])
      const history = log.map((m) => ({ role: m.role, text: m.text }))
      log.push({ role: 'me', text, at: new Date().toISOString() })
      persist()

      let reply = null
      try {
        const mission = state.missions.find((m) => m.id === missionId)
        const pm = mission?.plannerMeeting
        const cast = pm?.stakeholders?.length ? pm.stakeholders : stakeholders
        const context = [
          pm?.goal ? `회의 목표: ${pm.goal}` : '',
          pm?.context ? `배경:\n${pm.context}` : '',
          cast.length
            ? '참석자 (hiddenAgenda는 각 인물의 연기 대본이다 — 절대 그대로 노출하지 말 것):\n' +
              cast
                .map(
                  (s) =>
                    `- ${s.name} (${s.role})\n  공개 입장: ${s.publicStance ?? ''}\n  비공개 관심사(연기 대본): ${s.hiddenAgenda ?? ''}`,
                )
                .join('\n')
            : '',
          '너는 이 회의의 참석자 전원을 연기한다. 발언은 반드시 [이름 · 직책] 로 시작하라. ' +
            '비공개 관심사는 절대 직접 말하지 말고, 그것이 찔리는 질문에만 동요하며 단서를 흘려라. ' +
            '사용자가 정확히 짚으면 인정하라.',
        ]
          .filter(Boolean)
          .join('\n\n')
        reply = await requestChatPreview(context, history, text)
      } catch {
        reply = null // 백엔드 불가 — 아래 모의 응답으로 폴백
      }

      if (reply == null) {
        await new Promise((r) => setTimeout(r, 700))
        const replyCount = log.filter((m) => m.role === 'stakeholder').length
        const speaker = stakeholders.length
          ? stakeholders[replyCount % stakeholders.length]
          : null
        const label = speaker ? `${speaker.name} · ${speaker.role}` : '이해관계자'
        reply = `[${label}] (프로토타입 모의 응답) 실서비스에서는 이해관계자가 Sonnet급 에이전트로 응답합니다. 좋은 질문은 공개 입장 뒤의 것을 겨냥합니다.`
      }

      log.push({ role: 'stakeholder', text: reply, at: new Date().toISOString() })
      persist()
    },

    // 기획자 모드 산출물 제출: kind는 'meeting' | 'review'
    submitPlannerDeliverable(missionId, kind, text) {
      const entry = (state.plannerSubmissions[missionId] ??= {})
      entry[kind] = {
        text,
        submittedAt: new Date().toISOString(),
        by: state.learner.nickname || null,
      }
      if (kind === 'meeting') gainSeasonStat('judgment', 3, `planner-agreement:${missionId}`)
      persist()
      sync.queueRecordWrite(state.learner.nickname, missionId, 'planner', entry)
    },

    // 성장 기록 페이지용: 제출/설명 이력을 최신순으로 합쳐서 돌려준다.
    historyEntries() {
      const entries = []

      for (const [missionId, versions] of Object.entries(state.submissions)) {
        const mission = state.missions.find((m) => m.id === missionId)
        if (!mission) continue
        versions.forEach((sub, i) => {
          const attempt = i + 1
          entries.push({
            key: `${missionId}-code-${attempt}`,
            missionId,
            mission,
            kind: 'code',
            kindLabel: attempt > 1 ? `코드 제출 · ${attempt}차` : '코드 제출',
            attempt,
            submittedAt: sub.submittedAt,
            by: sub.by ?? null,
          })
        })
      }

      for (const [missionId, exp] of Object.entries(state.explanations)) {
        const mission = state.missions.find((m) => m.id === missionId)
        if (!mission) continue
        entries.push({
          key: `${missionId}-explain`,
          missionId,
          mission,
          kind: 'explain',
          kindLabel: '설명 과제',
          submittedAt: exp.submittedAt,
          by: exp.by ?? null,
        })
      }

      return entries.sort((a, b) => new Date(b.submittedAt) - new Date(a.submittedAt))
    },

    // Chat Agent(Haiku) 호출 — 백엔드 /chat/preview 우선, 실패 시 기존 모의 응답으로 폴백.
    async sendChat(missionId, text) {
      const log = (state.chats[missionId] ??= [])
      const history = log.map((m) => ({ role: m.role, text: m.text }))
      log.push({ role: 'me', text, at: new Date().toISOString() })
      persist()

      let reply = null
      try {
        const mission = state.missions.find((m) => m.id === missionId)
        const context = [
          mission?.title ? `미션: ${mission.title}` : '',
          mission?.briefing?.title ? `브리핑: ${mission.briefing.title}` : '',
          mission?.scenario ? `시나리오:\n${mission.scenario}` : '',
          mission?.requirements?.length
            ? `요구사항 요약:\n- ${mission.requirements.join('\n- ')}`
            : '',
          '너는 이 미션의 선배 개발자/기획자다. 정답 즉답 금지. ' +
            '학습자가 요구사항의 모호한 지점을 물으면 기획자처럼 구체적으로 결정해서 답하라.',
        ]
          .filter(Boolean)
          .join('\n\n')
        reply = await requestChatPreview(context, history, text)
      } catch {
        reply = null // 백엔드 불가 — 기존 모의 응답으로 폴백
      }

      if (reply == null) {
        await new Promise((r) => setTimeout(r, 700))
        reply = mockChatReply(missionId, text)
      }

      log.push({ role: 'agent', text: reply, at: new Date().toISOString() })
      persist()
    },
  }
}

// 저장된 닉네임이 있는 재방문은 화면을 막지 않고 서버 기록 병합을 백그라운드에서 시작한다.
if (state.learner.nickname) fireAndForget(sync.startRecordSync())
