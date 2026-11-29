<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { DAILY5_TOPICS } from '../data/daily5/questions.js'
import {
  MIXED,
  PER_DAY,
  addResult,
  dateKeyOf,
  dayNumberOfKey,
  findResult,
  nextUnsolvedTopic,
  normalizeTopic,
  questionsForDay,
  streakDays
} from '../data/daily5/index.js'

// TKT-255 (D-044): 하루 5문제 · 둘 중 하나 · 정답 뒤 한 줄 · 더 펼치기 · 연속 기록.
// 날짜는 마운트 때 한 번만 읽는다(자정을 넘겨도 이 화면은 그날 문제를 끝까지 보여 준다).
const TOPIC_KEY = 'daily5:topic'
const HISTORY_KEY = 'daily5:history'

const topics = DAILY5_TOPICS
const todayKey = dateKeyOf(new Date())
const today = dayNumberOfKey(todayKey)

const topicId = ref(normalizeTopic(topics, readText(TOPIC_KEY)))
const history = ref(readArray(HISTORY_KEY))
const index = ref(0)
const picks = ref([])
const finished = ref(false)
const moreOpen = ref(false)
const heading = ref(null)
const nextButton = ref(null)

const questions = computed(() => questionsForDay(topics, topicId.value, today))
const current = computed(() => questions.value[index.value])
const pick = computed(() => (picks.value[index.value] ?? null))
const revealed = computed(() => pick.value !== null)
const isLast = computed(() => index.value === questions.value.length - 1)
const score = computed(() => questions.value.filter((question, at) => picks.value[at] === question.answer).length)
const streak = computed(() => streakDays(history.value, todayKey))
const hasDetail = computed(() => picks.value.length === questions.value.length)
// 저장된 풀이(picks)가 없는 옛 기록이면 저장된 점수만 보여 준다.
const shownScore = computed(() => (hasDetail.value ? score.value : (findResult(history.value, todayKey, topicId.value)?.score ?? 0)))
const chips = computed(() => [{ id: MIXED, label: '섞어서' }, ...topics.map((topic) => ({ id: topic.id, label: topic.label }))])

function readText(key) {
  try {
    return localStorage.getItem(key) || ''
  } catch {
    return ''
  }
}

function readArray(key) {
  try {
    const value = JSON.parse(localStorage.getItem(key) || '[]')
    return Array.isArray(value) ? value : []
  } catch {
    return []
  }
}

function persist(key, value) {
  try {
    localStorage.setItem(key, typeof value === 'string' ? value : JSON.stringify(value))
  } catch {
    // 저장 공간을 쓸 수 없어도 문제 풀이는 그대로 동작한다.
  }
}

// 같은 날 같은 주제를 이미 풀었으면 결과 화면부터(답은 다시 고를 수 없다).
function loadTopic() {
  index.value = 0
  moreOpen.value = false
  const saved = findResult(history.value, todayKey, topicId.value)
  if (saved) {
    picks.value = Array.isArray(saved.picks) && saved.picks.length === PER_DAY ? saved.picks : []
    finished.value = true
  } else {
    picks.value = []
    finished.value = false
  }
}
loadTopic()

function chooseTopic(id) {
  if (id === topicId.value) return
  topicId.value = id
  persist(TOPIC_KEY, id)
  loadTopic()
}

function choose(at) {
  if (finished.value || revealed.value) return
  picks.value = Object.assign([...picks.value], { [index.value]: at })
  moreOpen.value = false
  nextTick(() => nextButton.value?.focus({ preventScroll: true }))
}

function next() {
  if (!revealed.value) return
  if (!isLast.value) {
    index.value += 1
    moreOpen.value = false
    nextTick(() => heading.value?.focus({ preventScroll: true }))
    return
  }
  history.value = addResult(history.value, { date: todayKey, topic: topicId.value, score: score.value, picks: [...picks.value] })
  persist(HISTORY_KEY, history.value)
  finished.value = true
  nextTick(() => heading.value?.focus({ preventScroll: true }))
}

function otherTopic() {
  chooseTopic(nextUnsolvedTopic(topics, topicId.value, history.value, todayKey))
  nextTick(() => heading.value?.focus({ preventScroll: true }))
}

// 키보드: ←→ / 1·2 로 고르고, 풀이 뒤 Enter 로 다음. 버튼·링크에 포커스가 있을 땐 그 버튼의 기본 동작을 존중한다.
function onKeydown(event) {
  if (event.ctrlKey || event.metaKey || event.altKey || finished.value) return
  const tag = event.target instanceof Element ? event.target.tagName : ''
  if (['INPUT', 'TEXTAREA', 'SELECT'].includes(tag)) return
  if (!revealed.value) {
    if (event.key === 'ArrowLeft' || event.key === '1') {
      event.preventDefault()
      choose(0)
    } else if (event.key === 'ArrowRight' || event.key === '2') {
      event.preventDefault()
      choose(1)
    }
    return
  }
  if (event.key === 'Enter' && !['BUTTON', 'A', 'SUMMARY'].includes(tag)) {
    event.preventDefault()
    next()
  }
}

onMounted(() => window.addEventListener('keydown', onKeydown))
onBeforeUnmount(() => window.removeEventListener('keydown', onKeydown))

function choiceState(at) {
  if (!revealed.value) return ''
  const answer = current.value.answer
  if (at === answer) return pick.value === at ? 'is-correct is-mine' : 'is-correct'
  return pick.value === at ? 'is-wrong is-mine' : 'is-rest'
}

function choiceNote(at) {
  if (!revealed.value) return ''
  const answer = current.value.answer
  if (at === answer) return pick.value === at ? '정답 · 내 선택' : '정답'
  return pick.value === at ? '내 선택' : ''
}
</script>

<template>
  <section class="daily5-page line-d" aria-labelledby="daily5-title">
    <nav class="daily5-topics" aria-label="주제">
      <div class="daily5-chips">
        <button
          v-for="chip in chips"
          :key="chip.id"
          type="button"
          class="daily5-chip"
          :class="{ active: topicId === chip.id }"
          :aria-pressed="topicId === chip.id"
          @click="chooseTopic(chip.id)"
        >{{ chip.label }}</button>
      </div>
    </nav>

    <section v-if="!finished" class="daily5-card" :data-question="current.id">
      <p class="daily5-kicker"><span data-daily5-progress>{{ index + 1 }}/{{ questions.length }}</span> · {{ current.topicLabel }}</p>
      <h1 id="daily5-title" ref="heading" class="daily5-question" tabindex="-1">{{ current.q }}</h1>

      <div class="daily5-choices" role="group" aria-label="선택지">
        <button
          v-for="(choice, at) in current.choices"
          :key="at"
          type="button"
          class="daily5-choice"
          :class="choiceState(at)"
          :aria-disabled="revealed"
          :data-choice="at"
          @click="choose(at)"
        >
          <span class="daily5-choice-key" aria-hidden="true">{{ at + 1 }}</span>
          <span class="daily5-choice-text">{{ choice }}</span>
          <small v-if="choiceNote(at)" class="daily5-choice-note">{{ choiceNote(at) }}</small>
        </button>
      </div>

      <div class="daily5-after" aria-live="polite">
        <template v-if="revealed">
          <p class="daily5-quip">{{ current.quip }}</p>
          <div v-if="moreOpen" id="daily5-more" class="daily5-more">{{ current.more }}</div>
          <div class="daily5-actions">
            <button
              type="button"
              class="daily5-btn"
              :aria-expanded="moreOpen"
              aria-controls="daily5-more"
              @click="moreOpen = !moreOpen"
            >{{ moreOpen ? '접기' : '더 펼치기' }}</button>
            <button ref="nextButton" type="button" class="daily5-btn daily5-btn-main" @click="next">{{ isLast ? '결과 보기' : '다음 문제' }}</button>
          </div>
        </template>
      </div>
    </section>

    <section v-else class="daily5-card daily5-result">
      <p class="daily5-kicker">다 풀었어요</p>
      <h1 id="daily5-title" ref="heading" class="daily5-question daily5-score" tabindex="-1">오늘 {{ shownScore }}/{{ questions.length }} · 연속 {{ streak }}일</h1>
      <ol v-if="hasDetail" class="daily5-list">
        <li v-for="(question, at) in questions" :key="question.id" :class="picks[at] === question.answer ? 'is-ok' : 'is-miss'">
          <span class="daily5-mark">{{ picks[at] === question.answer ? '맞음' : '틀림' }}</span>
          <span class="daily5-list-q">{{ question.q }}</span>
        </li>
      </ol>
      <div class="daily5-actions">
        <button type="button" class="daily5-btn daily5-btn-main" @click="otherTopic">다른 주제로 풀기</button>
      </div>
    </section>
  </section>
</template>
