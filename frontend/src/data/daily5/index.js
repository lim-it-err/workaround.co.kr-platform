// 일일 5지 순수 함수 (TKT-255, D-044) — 출제 규칙·주제 필터·연속 일수.
// 주제 배열(T)은 인자로 받는다. 난수·현재 시각은 쓰지 않는다(날짜는 호출하는 쪽이 넘긴다).
//
// 출제: T 가 20주제 × 10문제일 때 n = 0..199 번째 문제 = T[n % 20].items[floor(n / 20)].
// 날짜 d(기준일 2026-12-01 = 0일)의 문제 = n ∈ [5·(d mod 40), 5·(d mod 40)+4] → 하루 5문제는 서로 다른 주제,
// 40일 동안 200문제가 정확히 한 번씩 나온다.

export const MIXED = 'mixed'
export const PER_DAY = 5

// 기준일 2026-12-01 의 UTC 자정 기준 일수. 로컬 달력 날짜를 UTC 자정으로 옮겨 세므로 서머타임에 흔들리지 않는다.
const BASE_DAY = Math.floor(Date.UTC(2026, 11, 1) / 86400000)

export function mod(value, size) {
  return ((value % size) + size) % size
}

// 로컬 날짜 → 'YYYY-MM-DD'
export function dateKeyOf(date) {
  const year = String(date.getFullYear()).padStart(4, '0')
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

// 'YYYY-MM-DD' → 기준일 대비 일수(기준일 = 0, 이전은 음수). 형식이 틀리면 NaN.
export function dayNumberOfKey(key) {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(key || ''))
  if (!match) return NaN
  return Math.floor(Date.UTC(Number(match[1]), Number(match[2]) - 1, Number(match[3])) / 86400000) - BASE_DAY
}

// 로컬 Date → 기준일 대비 일수
export function dayNumberOf(date) {
  return dayNumberOfKey(dateKeyOf(date))
}

export function keyOfDayNumber(day) {
  return new Date((day + BASE_DAY) * 86400000).toISOString().slice(0, 10)
}

// n 번째 문제 (0-based). 주제 수가 T.length, 주제마다 items 길이는 같다고 본다.
export function questionAt(topics, n) {
  const count = topics.length
  const topic = topics[mod(n, count)]
  const item = topic.items[Math.floor(mod(n, count * topic.items.length) / count)]
  return withTopic(topic, item)
}

function withTopic(topic, item) {
  return { ...item, topicId: topic.id, topicLabel: topic.label }
}

// 「섞어서」: 날짜 d 의 5문제 (서로 다른 주제)
export function mixedQuestions(topics, day) {
  const start = PER_DAY * mod(day, Math.floor((topics.length * (topics[0]?.items.length || 0)) / PER_DAY) || 1)
  return Array.from({ length: PER_DAY }, (_, offset) => questionAt(topics, start + offset))
}

// 주제 하나: 그 주제 10문제 중 날짜로 정해지는 5개 (d mod 2 로 앞 5개/뒤 5개)
export function topicQuestions(topics, topicId, day) {
  const topic = topics.find((entry) => entry.id === topicId)
  if (!topic) return mixedQuestions(topics, day)
  const half = mod(day, 2)
  return topic.items.slice(half * PER_DAY, half * PER_DAY + PER_DAY).map((item) => withTopic(topic, item))
}

export function questionsForDay(topics, topicId, day) {
  return !topicId || topicId === MIXED ? mixedQuestions(topics, day) : topicQuestions(topics, topicId, day)
}

// 저장된 주제 값이 유효한지 확인하고 아니면 「섞어서」
export function normalizeTopic(topics, value) {
  return value === MIXED || topics.some((topic) => topic.id === value) ? value : MIXED
}

// 기록 한 줄이 쓸 만한 모양인지
function validEntry(entry) {
  return Boolean(entry) && typeof entry.date === 'string' && Number.isFinite(dayNumberOfKey(entry.date))
}

// 연속 일수: 오늘(없으면 어제)부터 거꾸로 하루도 빠짐없이 기록이 있는 날 수.
export function streakDays(history, todayKey) {
  const today = dayNumberOfKey(todayKey)
  if (!Number.isFinite(today) || !Array.isArray(history)) return 0
  const days = new Set(history.filter(validEntry).map((entry) => dayNumberOfKey(entry.date)))
  let cursor = days.has(today) ? today : today - 1
  let count = 0
  while (days.has(cursor)) {
    count += 1
    cursor -= 1
  }
  return count
}

// 같은 날 같은 주제의 기록(있으면 다시 풀지 않고 결과를 보여 준다)
export function findResult(history, dateKey, topicId) {
  if (!Array.isArray(history)) return null
  return history.find((entry) => validEntry(entry) && entry.date === dateKey && entry.topic === topicId) || null
}

// 기록 추가(같은 날 같은 주제는 교체). 원본은 건드리지 않는다.
export function addResult(history, entry) {
  const rest = (Array.isArray(history) ? history : []).filter((item) => !(item?.date === entry.date && item?.topic === entry.topic))
  return [...rest, entry]
}

// 「다른 주제로 풀기」: 현재 다음부터 돌며 오늘 아직 안 푼 첫 주제. 모두 풀었으면 바로 다음 것.
export function nextUnsolvedTopic(topics, currentId, history, dateKey) {
  const order = [MIXED, ...topics.map((topic) => topic.id)]
  const at = Math.max(0, order.indexOf(currentId))
  for (let step = 1; step <= order.length; step += 1) {
    const id = order[(at + step) % order.length]
    if (!findResult(history, dateKey, id)) return id
  }
  return order[(at + 1) % order.length]
}
