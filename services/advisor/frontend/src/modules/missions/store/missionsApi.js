// 백엔드 클라이언트 + 채팅 모의 응답 — 상태(state)를 모른다. 엔진 토큰만 getter 로 받는다.
import { API_BASE, canContactBackend } from './advisorMode.js'

// 엔진 토큰은 learner state 에 있다 — missions.js 가 조립 시점에 getter 를 등록한다.
let advisorTokenGetter = () => ''
export function setAdvisorTokenGetter(getter) {
  advisorTokenGetter = typeof getter === 'function' ? getter : () => ''
}

// 백엔드 채팅 프리뷰 API(API_BASE 는 advisorMode.js). 백엔드가 죽어 있으면 mock 응답으로 폴백하고, 화면 배지가 그 사실을 알린다.
const CHAT_TIMEOUT_MS = 30_000
// 실제 리뷰는 코드를 읽고 루브릭 기준으로 채점하므로 30~90초가 걸린다.
const REVIEW_TIMEOUT_MS = 120_000
const RECORD_TIMEOUT_MS = 5_000

// 공개 호스트에서는 백엔드를 시도하지 않는다 — throw 하면 호출부가 기존 mock 폴백 경로를 탄다(TKT-239).
function assertBackendReachable() {
  if (!canContactBackend()) throw new Error('backend not contacted on public host')
}

export function backendHeaders({ json = false } = {}) {
  const headers = {}
  if (json) headers['Content-Type'] = 'application/json'
  const token = advisorTokenGetter()
  if (token) headers['X-Advisor-Token'] = token
  return Object.keys(headers).length ? headers : undefined
}

export function learnerPath(nickname, suffix = '') {
  return `/learners/${encodeURIComponent(nickname)}${suffix}`
}

export async function requestRecord(path, { method = 'GET', body } = {}) {
  assertBackendReachable()
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), RECORD_TIMEOUT_MS)
  try {
    const res = await fetch(`${API_BASE}${path}`, {
      method,
      headers: backendHeaders({ json: body !== undefined }),
      body: body === undefined ? undefined : JSON.stringify(body),
      signal: controller.signal,
    })
    if (!res.ok) throw new Error(`learner record HTTP ${res.status}`)
    return await res.json()
  } finally {
    clearTimeout(timer)
  }
}

export function fireAndForget(promise) {
  promise.catch(() => {})
  return promise
}

// POST /chat/preview — 실패(네트워크/타임아웃/비정상 응답)는 전부 throw, 호출부에서 폴백.
export async function requestChatPreview(context, history, text) {
  assertBackendReachable()
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), CHAT_TIMEOUT_MS)
  try {
    const res = await fetch(`${API_BASE}/chat/preview`, {
      method: 'POST',
      headers: backendHeaders({ json: true }),
      body: JSON.stringify({ context, history, text }),
      signal: controller.signal,
    })
    if (!res.ok) throw new Error(`chat/preview HTTP ${res.status}`)
    const data = await res.json()
    if (typeof data?.text !== 'string' || !data.text.trim()) {
      throw new Error('chat/preview returned empty text')
    }
    return data.text
  } finally {
    clearTimeout(timer)
  }
}

// POST /review/preview — 실패(네트워크/타임아웃/비정상 응답)는 전부 throw, 호출부는 가짜 리뷰를 만들지 않고 조용히 포기한다.
// 응답에는 overall이 없다 — items[].score 합으로 클라이언트에서 계산한다.
export async function requestReviewPreview(payload) {
  assertBackendReachable()
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), REVIEW_TIMEOUT_MS)
  try {
    const res = await fetch(`${API_BASE}/review/preview`, {
      method: 'POST',
      headers: backendHeaders({ json: true }),
      body: JSON.stringify(payload),
      signal: controller.signal,
    })
    if (!res.ok) throw new Error(`review/preview HTTP ${res.status}`)
    const data = await res.json()
    if (!data || !Array.isArray(data.items)) {
      throw new Error('review/preview returned malformed content')
    }
    return data
  } finally {
    clearTimeout(timer)
  }
}

export function missionRecordPath(nickname, missionId, suffix) {
  return learnerPath(
    nickname,
    `/missions/${encodeURIComponent(missionId)}${suffix}`,
  )
}

export function mockChatReply(missionId, text) {
  if (missionId === 's1-wine-01') {
    if (/(예산|budget|초과|이하)/.test(text)) {
      return '좋은 지점을 짚으셨어요. 예산은 "이하"가 원칙이지만, 초과 폭이 10% 이내면서 점수가 확연히 높은 와인은 보여주고 싶다는 게 운영팀 의견입니다. 이 규칙, 어디에 두실 건가요?'
    }
    if (/(등급|GOLD|골드|할인)/.test(text)) {
      return '등급 할인은 복지몰 전체 정책이라 앞으로 등급이 늘어날 수 있어요(VIP 논의 중). 그걸 감안해서 설계해 주세요.'
    }
  }
  return '[프로토타입 모의 응답] 질문이 기록되었습니다. 실서비스에서는 미션 컨텍스트를 아는 에이전트(Haiku)가 답하고, 이 대화는 리뷰 때 평판 평가에 반영됩니다. 요구사항 중 일부러 모호하게 둔 항목이 있으니, 그걸 짚는 질문이면 가장 좋습니다.'
}

// 저장된 닉네임이 있는 재방문은 화면을 막지 않고 서버 기록 병합을 백그라운드에서 시작한다.
