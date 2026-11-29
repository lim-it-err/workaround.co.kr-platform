/**
 * 일일 5지 — 문제 원장 (PM 전담 콘텐츠, D-044 · TKT-255)
 * 주제 20개 × 10문제 = 200문제. 하루 5문제(서로 다른 주제) × 40일이면 한 바퀴 돈다.
 *
 * 문제 하나: { id, q, choices: [두 개], answer: 0|1, quip(정답 뒤 한 줄), more(더 펼치기 설명) }
 * - 값이 해마다 바뀌는 사실(요금·환율·순위)은 넣지 않는다. 숫자는 출처가 흔들리지 않는 것만.
 * - 주제 순서 = 출제 순서. 바꾸면 날짜별 문제가 통째로 바뀌므로 맨 뒤에만 추가한다.
 */
import economy from './topics/economy.js'
import science from './topics/science.js'
import history from './topics/history.js'
import life from './topics/life.js'
import it from './topics/it.js'
import geography from './topics/geography.js'
import space from './topics/space.js'
import animals from './topics/animals.js'
import body from './topics/body.js'
import food from './topics/food.js'
import language from './topics/language.js'
import art from './topics/art.js'
import music from './topics/music.js'
import sports from './topics/sports.js'
import psychology from './topics/psychology.js'
import law from './topics/law.js'
import finance from './topics/finance.js'
import semiconductor from './topics/semiconductor.js'
import environment from './topics/environment.js'
import math from './topics/math.js'

export const DAILY5_TOPICS = [
  economy, science, history, life, it,
  geography, space, animals, body, food,
  language, art, music, sports, psychology,
  law, finance, semiconductor, environment, math
]
