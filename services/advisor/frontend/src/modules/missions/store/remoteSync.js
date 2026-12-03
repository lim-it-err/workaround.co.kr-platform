// 서버 기록 동기화 — 쓰기 큐, 초기 병합, 로컬 업로드. state·persist 는 missions.js 가 주입한다.
// 의존 방향: missionsApi · learnerStorage ← remoteSync ← missions.
import { normalizeSeasons } from './seasonStats.js'
import { fireAndForget, learnerPath, missionRecordPath, requestRecord } from './missionsApi.js'
import { JOURNAL_KEYS } from './learnerStorage.js'

export function createRemoteSync({ state, persist, initialJournalUpdatedAt = null }) {
  let journalUpdatedAt = initialJournalUpdatedAt

  let syncBarrierNickname = ''
  let syncBarrier = Promise.resolve(false)
  const writeChains = new Map()

  function afterInitialSync(nickname, operation) {
    const barrier = syncBarrierNickname === nickname ? syncBarrier : Promise.resolve(false)
    return barrier.catch(() => false).then(() => {
      if (!nickname || state.learner.nickname !== nickname) return null
      return operation()
    })
  }

  function queueWrite(key, operation) {
    const previous = writeChains.get(key) ?? Promise.resolve()
    const next = previous.catch(() => {}).then(operation)
    writeChains.set(key, next)
    next.finally(() => {
      if (writeChains.get(key) === next) writeChains.delete(key)
    }).catch(() => {})
    return fireAndForget(next)
  }

  function journalSnapshot() {
    return Object.fromEntries(JOURNAL_KEYS.map((key) => [key, state[key]]))
  }

  function queueJournalWrite() {
    const nickname = state.learner.nickname
    if (!nickname) return
    const payload = { updatedAt: journalUpdatedAt, data: journalSnapshot() }
    queueWrite(`journal:${nickname}`, () => afterInitialSync(
      nickname,
      () => requestRecord(learnerPath(nickname, '/journal'), { method: 'PUT', body: payload }),
    ))
  }

  function queueRecordWrite(nickname, missionId, kind, value) {
    if (!nickname) return Promise.resolve(null)
    const path = missionRecordPath(nickname, missionId, `/records/${encodeURIComponent(kind)}`)
    return queueWrite(`record:${nickname}:${missionId}:${kind}`, () => afterInitialSync(
      nickname,
      () => requestRecord(path, { method: 'PUT', body: value }),
    ))
  }

  async function postSubmissionNow(nickname, missionId, entry) {
    if (entry.serverId) return entry.serverId
    const saved = await requestRecord(
      missionRecordPath(nickname, missionId, '/submissions'),
      { method: 'POST', body: { files: entry.files, explanation: null } },
    )
    entry.serverId = saved.id
    persist({ syncJournal: false })
    return saved.id
  }

  function queueSubmissionWrite(nickname, missionId, entry) {
    if (!nickname) return Promise.resolve(null)
    return afterInitialSync(nickname, () => {
      if (entry.serverId) return entry.serverId
      return postSubmissionNow(nickname, missionId, entry)
    }).catch(() => null)
  }

  async function postReviewNow(nickname, missionId, submissionId, entry) {
    if (!submissionId || entry.serverId) return entry.serverId ?? null
    const saved = await requestRecord(
      missionRecordPath(nickname, missionId, '/reviews'),
      { method: 'POST', body: { submissionId, content: entry.content } },
    )
    entry.serverId = saved.id
    entry.submissionId = saved.submissionId
    persist({ syncJournal: false })
    return saved.id
  }

  function queueReviewWrite(nickname, missionId, submissionPromise, entry) {
    if (!nickname) return
    fireAndForget(Promise.resolve(submissionPromise)
      .then((submissionId) => afterInitialSync(
        nickname,
        () => postReviewNow(nickname, missionId, submissionId, entry),
      )))
  }

  function objectHasValues(value) {
    return value && typeof value === 'object' && Object.keys(value).length > 0
  }

  function hasLocalRecords() {
    const versioned = [state.submissions, state.reviews]
      .some((records) => Object.values(records).some((versions) => versions?.length))
    if (versioned || objectHasValues(state.explanations) || objectHasValues(state.plannerSubmissions)) return true
    return JOURNAL_KEYS.some((key) => {
      if (key === 'seasons') {
        return Object.keys(state.seasons?.byId ?? {}).length > 0
          || (state.seasons?.pendingGains?.length ?? 0) > 0
      }
      return objectHasValues(state[key])
    })
  }

  function mergeVersions(local, remote, timeKey) {
    const merged = []
    const byServerId = new Map()
    const byTime = new Map()
    for (const entry of [...(local ?? []), ...(remote ?? [])]) {
      const serverId = entry?.serverId
      const time = entry?.[timeKey]
      const existingIndex = (serverId && byServerId.get(serverId)) ?? (time && byTime.get(time))
      if (existingIndex != null) {
        merged[existingIndex] = { ...merged[existingIndex], ...entry }
        continue
      }
      const index = merged.push(entry) - 1
      if (serverId) byServerId.set(serverId, index)
      if (time) byTime.set(time, index)
    }
    return merged.sort((a, b) => new Date(a?.[timeKey] ?? 0) - new Date(b?.[timeKey] ?? 0))
  }

  function latestBy(valueA, valueB, timeKey = 'submittedAt') {
    if (!objectHasValues(valueA)) return valueB
    if (!objectHasValues(valueB)) return valueA
    return new Date(valueB[timeKey] ?? 0) > new Date(valueA[timeKey] ?? 0) ? valueB : valueA
  }

  function remoteJournalParts(remote) {
    if (!objectHasValues(remote)) return { updatedAt: null, data: {} }
    if (objectHasValues(remote.data)) return { updatedAt: remote.updatedAt ?? null, data: remote.data }
    return { updatedAt: remote.updatedAt ?? null, data: remote }
  }

  function applyRemoteJournal(remote) {
    const { updatedAt, data } = remoteJournalParts(remote)
    const localTime = new Date(journalUpdatedAt ?? 0).getTime()
    const remoteTime = new Date(updatedAt ?? 0).getTime()
    const localHasJournal = JOURNAL_KEYS.some((key) => key === 'seasons'
      ? Object.keys(state.seasons?.byId ?? {}).length > 0
        || (state.seasons?.pendingGains?.length ?? 0) > 0
      : objectHasValues(state[key]))
    if (remoteTime < localTime || (remoteTime === localTime && localHasJournal)) return
    if (!('seasons' in data) && data.seasonStats) {
      state.seasons = normalizeSeasons(undefined, data.seasonStats)
    }
    for (const key of JOURNAL_KEYS) {
      if (!(key in data)) continue
      state[key] = key === 'seasons' ? normalizeSeasons(data[key]) : data[key]
    }
    journalUpdatedAt = updatedAt ?? journalUpdatedAt
  }

  function mapRemoteSubmission(nickname, entry) {
    return {
      files: entry.files ?? [],
      submittedAt: entry.submittedAt,
      by: nickname,
      serverId: entry.id,
    }
  }

  function mapRemoteReview(entry) {
    return {
      content: entry.content,
      overall: entry.overall,
      reviewedAt: entry.reviewedAt,
      serverId: entry.id,
      submissionId: entry.submissionId,
    }
  }

  async function readRemoteRecords(nickname) {
    const journal = await requestRecord(learnerPath(nickname, '/journal'))
    const missions = await Promise.all(state.missions.map(async (mission) => {
      const base = missionRecordPath(nickname, mission.id, '')
      const [submissions, reviews, explanation, planner] = await Promise.all([
        requestRecord(`${base}/submissions`),
        requestRecord(`${base}/reviews`),
        requestRecord(`${base}/records/explanation`),
        requestRecord(`${base}/records/planner`),
      ])
      return { missionId: mission.id, submissions, reviews, explanation, planner }
    }))
    return { journal, missions }
  }

  function remoteHasRecords(remote) {
    if (objectHasValues(remote.journal)) return true
    return remote.missions.some((mission) =>
      mission.submissions.length || mission.reviews.length ||
      objectHasValues(mission.explanation) || objectHasValues(mission.planner))
  }

  async function uploadLocalRecords(nickname) {
    if (!journalUpdatedAt) journalUpdatedAt = new Date().toISOString()
    for (const mission of state.missions) {
      const missionId = mission.id
      const submissions = state.submissions[missionId] ?? []
      for (const entry of submissions) await postSubmissionNow(nickname, missionId, entry)
      const reviews = state.reviews[missionId] ?? []
      for (const review of reviews) {
        const reviewTime = new Date(review.reviewedAt ?? 0).getTime()
        const submission = [...submissions]
          .reverse()
          .find((entry) => new Date(entry.submittedAt ?? 0).getTime() <= reviewTime)
          ?? submissions[submissions.length - 1]
        await postReviewNow(nickname, missionId, submission?.serverId, review)
      }
      if (objectHasValues(state.explanations[missionId])) {
        await requestRecord(missionRecordPath(nickname, missionId, '/records/explanation'), {
          method: 'PUT', body: state.explanations[missionId],
        })
      }
      if (objectHasValues(state.plannerSubmissions[missionId])) {
        await requestRecord(missionRecordPath(nickname, missionId, '/records/planner'), {
          method: 'PUT', body: state.plannerSubmissions[missionId],
        })
      }
    }
    await requestRecord(learnerPath(nickname, '/journal'), {
      method: 'PUT', body: { updatedAt: journalUpdatedAt, data: journalSnapshot() },
    })
    persist({ syncJournal: false })
  }

  function mergeRemoteRecords(nickname, remote) {
    applyRemoteJournal(remote.journal)
    for (const mission of remote.missions) {
      const missionId = mission.missionId
      const submissions = mergeVersions(
        state.submissions[missionId],
        mission.submissions.map((entry) => mapRemoteSubmission(nickname, entry)),
        'submittedAt',
      )
      if (submissions.length) state.submissions[missionId] = submissions
      else delete state.submissions[missionId]

      const reviews = mergeVersions(
        state.reviews[missionId],
        mission.reviews.map(mapRemoteReview),
        'reviewedAt',
      )
      if (reviews.length) state.reviews[missionId] = reviews
      else delete state.reviews[missionId]
      if (objectHasValues(mission.explanation)) {
        state.explanations[missionId] = latestBy(state.explanations[missionId], mission.explanation)
      }
      if (objectHasValues(mission.planner)) {
        const local = state.plannerSubmissions[missionId] ?? {}
        state.plannerSubmissions[missionId] = {
          meeting: latestBy(local.meeting, mission.planner.meeting),
          review: latestBy(local.review, mission.planner.review),
        }
      }
    }
    persist({ syncJournal: false })
  }

  async function synchronizeRecords(nickname = state.learner.nickname) {
    if (!nickname || state.learner.nickname !== nickname) return false
    try {
      const remote = await readRemoteRecords(nickname)
      if (state.learner.nickname !== nickname) return false
      if (!remoteHasRecords(remote)) {
        if (hasLocalRecords()) await uploadLocalRecords(nickname)
      } else {
        mergeRemoteRecords(nickname, remote)
      }
      return true
    } catch {
      return false
    }
  }

  function startRecordSync(nickname = state.learner.nickname) {
    syncBarrierNickname = nickname
    syncBarrier = synchronizeRecords(nickname)
    return syncBarrier
  }

  return {
    touchJournal() { journalUpdatedAt = new Date().toISOString() },
    getJournalUpdatedAt() { return journalUpdatedAt },
    queueJournalWrite,
    queueRecordWrite,
    queueSubmissionWrite,
    queueReviewWrite,
    startRecordSync,
    // 앱 시작/닉네임 변경 때 자동 실행되며, 테스트와 수동 복구에서도 같은 진입점을 쓴다.
    syncRecords() {
      const nickname = state.learner.nickname
      return syncBarrierNickname === nickname ? syncBarrier : startRecordSync(nickname)
    },
  }
}
