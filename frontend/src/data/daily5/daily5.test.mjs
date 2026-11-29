import assert from 'node:assert/strict'
import test from 'node:test'

import {
  MIXED,
  addResult,
  dateKeyOf,
  dayNumberOf,
  dayNumberOfKey,
  findResult,
  keyOfDayNumber,
  mixedQuestions,
  nextUnsolvedTopic,
  normalizeTopic,
  questionAt,
  questionsForDay,
  streakDays,
  topicQuestions
} from './index.js'

// 가짜 주제 20개 × 10문제 — 문제 id 가 `t{주제}-{번호}` 라 어떤 문제가 나왔는지 바로 읽힌다.
const TOPICS = Array.from({ length: 20 }, (_, t) => ({
  id: `t${t}`,
  label: `주제${t}`,
  items: Array.from({ length: 10 }, (_, i) => ({ id: `t${t}-${i}`, q: `질문 ${t}-${i}`, choices: ['가', '나'], answer: i % 2, quip: '한 줄', more: '설명' }))
}))

test('n 번째 문제 = T[n % 20].items[floor(n / 20)]', () => {
  assert.equal(questionAt(TOPICS, 0).id, 't0-0')
  assert.equal(questionAt(TOPICS, 19).id, 't19-0')
  assert.equal(questionAt(TOPICS, 20).id, 't0-1')
  assert.equal(questionAt(TOPICS, 199).id, 't19-9')
  assert.equal(questionAt(TOPICS, 7).topicLabel, '주제7')
})

test('기준일 2026-12-01 이 0일이다', () => {
  assert.equal(dayNumberOfKey('2026-12-01'), 0)
  assert.equal(dayNumberOfKey('2026-12-02'), 1)
  assert.equal(dayNumberOfKey('2026-11-30'), -1)
  assert.equal(dayNumberOf(new Date(2027, 0, 10)), 40)
  assert.equal(keyOfDayNumber(0), '2026-12-01')
  assert.equal(keyOfDayNumber(-1), '2026-11-30')
  assert.equal(dateKeyOf(new Date(2026, 11, 1, 23, 59)), '2026-12-01')
  assert.ok(Number.isNaN(dayNumberOfKey('잘못')))
})

test('40일 × 5문제 = 200문제가 중복 없이 한 번씩, 하루 5문제는 주제가 서로 다르다', () => {
  const ids = []
  for (let day = 0; day < 40; day += 1) {
    const questions = mixedQuestions(TOPICS, day)
    assert.equal(questions.length, 5)
    assert.equal(new Set(questions.map((question) => question.topicId)).size, 5, `${day}일: 주제 5개가 서로 달라야 한다`)
    ids.push(...questions.map((question) => question.id))
  }
  assert.equal(ids.length, 200)
  assert.equal(new Set(ids).size, 200)
})

test('d=40 은 d=0 과 같고 음수 날짜도 안전하다', () => {
  const ids = (day) => mixedQuestions(TOPICS, day).map((question) => question.id)
  assert.deepEqual(ids(40), ids(0))
  assert.deepEqual(ids(81), ids(1))
  assert.deepEqual(ids(-1), ids(39))
  assert.deepEqual(ids(-40), ids(0))
  assert.deepEqual(ids(-41), ids(39))
  for (const day of [-1000, -41, -1, 0, 39, 40, 12345]) {
    assert.equal(mixedQuestions(TOPICS, day).every((question) => question && question.id), true, `${day}일`)
  }
})

test('주제를 고르면 그 주제 10문제 중 d mod 2 로 앞 5개/뒤 5개', () => {
  const front = topicQuestions(TOPICS, 't3', 0).map((question) => question.id)
  const back = topicQuestions(TOPICS, 't3', 1).map((question) => question.id)
  assert.deepEqual(front, ['t3-0', 't3-1', 't3-2', 't3-3', 't3-4'])
  assert.deepEqual(back, ['t3-5', 't3-6', 't3-7', 't3-8', 't3-9'])
  assert.deepEqual(topicQuestions(TOPICS, 't3', 2).map((question) => question.id), front)
  assert.deepEqual(topicQuestions(TOPICS, 't3', -1).map((question) => question.id), back, '음수 날짜도 홀수 쪽')
  assert.deepEqual(topicQuestions(TOPICS, 't3', -2).map((question) => question.id), front)
  assert.equal(topicQuestions(TOPICS, 't3', 0).every((question) => question.topicId === 't3'), true)
})

test('questionsForDay: 섞어서·주제·알 수 없는 주제', () => {
  assert.deepEqual(questionsForDay(TOPICS, MIXED, 3).map((question) => question.id), mixedQuestions(TOPICS, 3).map((question) => question.id))
  assert.deepEqual(questionsForDay(TOPICS, '', 3).map((question) => question.id), mixedQuestions(TOPICS, 3).map((question) => question.id))
  assert.equal(questionsForDay(TOPICS, 't5', 0)[0].topicId, 't5')
  assert.deepEqual(questionsForDay(TOPICS, 'nope', 3).map((question) => question.id), mixedQuestions(TOPICS, 3).map((question) => question.id))
  assert.equal(normalizeTopic(TOPICS, 't9'), 't9')
  assert.equal(normalizeTopic(TOPICS, 'nope'), MIXED)
  assert.equal(normalizeTopic(TOPICS, null), MIXED)
})

test('연속 일수: 빈 기록·오늘만·어제까지·하루 빔', () => {
  const entry = (date) => ({ date, topic: MIXED, score: 3 })
  assert.equal(streakDays([], '2026-12-10'), 0)
  assert.equal(streakDays(null, '2026-12-10'), 0)
  assert.equal(streakDays([entry('2026-12-10')], '2026-12-10'), 1, '오늘만')
  assert.equal(streakDays([entry('2026-12-09'), entry('2026-12-08')], '2026-12-10'), 2, '오늘 안 풀었으면 어제부터')
  assert.equal(streakDays([entry('2026-12-10'), entry('2026-12-09'), entry('2026-12-08')], '2026-12-10'), 3)
  assert.equal(streakDays([entry('2026-12-10'), entry('2026-12-08'), entry('2026-12-07')], '2026-12-10'), 1, '하루 빔')
  assert.equal(streakDays([entry('2026-12-08')], '2026-12-10'), 0, '그저께가 마지막이면 끊김')
  assert.equal(streakDays([entry('2026-12-10'), entry('2026-12-10')], '2026-12-10'), 1, '같은 날 두 기록은 하루')
  assert.equal(streakDays([entry('2026-12-31'), entry('2027-01-01')], '2027-01-01'), 2, '해를 넘겨도 이어진다')
  assert.equal(streakDays([null, { date: 'x' }, entry('2026-12-10')], '2026-12-10'), 1, '깨진 줄은 무시')
})

test('기록 추가는 같은 날 같은 주제를 교체하고 원본을 바꾸지 않는다', () => {
  const first = [{ date: '2026-12-10', topic: 't1', score: 2 }]
  const next = addResult(first, { date: '2026-12-10', topic: 't1', score: 5 })
  assert.equal(first[0].score, 2)
  assert.equal(next.length, 1)
  assert.equal(next[0].score, 5)
  assert.equal(addResult(next, { date: '2026-12-10', topic: MIXED, score: 1 }).length, 2)
  assert.equal(addResult(null, { date: '2026-12-10', topic: MIXED, score: 1 }).length, 1)
  assert.equal(findResult(next, '2026-12-10', 't1').score, 5)
  assert.equal(findResult(next, '2026-12-11', 't1'), null)
})

test('다른 주제로 풀기: 오늘 안 푼 다음 주제', () => {
  const done = (...topics) => topics.map((topic) => ({ date: '2026-12-10', topic, score: 3 }))
  assert.equal(nextUnsolvedTopic(TOPICS, MIXED, done(MIXED), '2026-12-10'), 't0')
  assert.equal(nextUnsolvedTopic(TOPICS, MIXED, done(MIXED, 't0', 't1'), '2026-12-10'), 't2')
  assert.equal(nextUnsolvedTopic(TOPICS, 't19', done('t19'), '2026-12-10'), MIXED)
  assert.equal(nextUnsolvedTopic(TOPICS, 't4', [], '2026-12-10'), 't5')
  const all = done(MIXED, ...TOPICS.map((topic) => topic.id))
  assert.equal(nextUnsolvedTopic(TOPICS, 't4', all, '2026-12-10'), 't5', '다 풀었으면 바로 다음')
})

// 콘텐츠 검사 — 실제 주제 파일이 20개 다 있어야 통과한다(PM 이 콘텐츠를 채운 뒤).
test('실제 DAILY5_TOPICS: 20주제 × 10문제, 형식과 id 중복', async () => {
  const { DAILY5_TOPICS } = await import('./questions.js')
  assert.equal(DAILY5_TOPICS.length, 20, '주제 20개')
  assert.equal(new Set(DAILY5_TOPICS.map((topic) => topic.id)).size, 20, '주제 id 중복 없음')
  const ids = new Set()
  for (const topic of DAILY5_TOPICS) {
    assert.ok(topic.id && topic.label, `${topic.id}: id·label 필요`)
    assert.equal(topic.items.length, 10, `${topic.id}: 10문제`)
    for (const item of topic.items) {
      assert.ok(item.id && !ids.has(item.id), `${item.id}: id 중복`)
      ids.add(item.id)
      assert.equal(item.choices?.length, 2, `${item.id}: 선택지 2개`)
      assert.ok(item.choices.every((choice) => typeof choice === 'string' && choice.trim()), `${item.id}: 선택지 문구`)
      assert.ok(item.answer === 0 || item.answer === 1, `${item.id}: answer 는 0|1`)
      for (const field of ['q', 'quip', 'more']) {
        assert.ok(typeof item[field] === 'string' && item[field].trim(), `${item.id}: ${field} 비어 있음`)
      }
    }
  }
  assert.equal(ids.size, 200)
  // 실제 콘텐츠로도 40일 한 바퀴가 겹치지 않는다
  const seen = new Set()
  for (let day = 0; day < 40; day += 1) mixedQuestions(DAILY5_TOPICS, day).forEach((question) => seen.add(question.id))
  assert.equal(seen.size, 200)
})
