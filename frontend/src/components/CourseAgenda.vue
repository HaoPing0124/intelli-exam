<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { PhCalendarBlank, PhArrowUpRight } from '@phosphor-icons/vue'
import { get, normalizeError, type Page } from '../api/client'
import { type Course } from '../api/courses'
import { examStates, type TeacherExam, when } from '../api/exams'

const props = defineProps<{ courses: Course[] }>()
const choice = ref('')
const current = computed(() => props.courses.find((c) => c.id === choice.value) ?? props.courses[0])
const schedule = ref<Page<TeacherExam>>()
const problem = ref('')
const reload = ref(0)

watch(
  [current, reload],
  async ([course], _, onCleanup) => {
    let valid = true
    onCleanup(() => {
      valid = false
    })
    schedule.value = undefined
    problem.value = ''
    if (!course) return
    try {
      const data = await get<Page<TeacherExam>>('/exams', { courseId: course.id, page: 1 })
      if (valid) schedule.value = data
    } catch (e) {
      if (valid) problem.value = normalizeError(e).message
    }
  },
  { immediate: true },
)

const today = new Date()
const dayNum = String(today.getDate()).padStart(2, '0')
const weekdayName = today.toLocaleDateString('zh-CN', { weekday: 'long' })
const yearMonth = `${today.getFullYear()} 年 ${today.getMonth() + 1} 月`
const todayIdx = (today.getDay() + 6) % 7
const selectedDay = ref(todayIdx)

const week = Array.from({ length: 7 }, (_, i) => {
  const day = new Date(today)
  day.setDate(today.getDate() - todayIdx + i)
  return {
    idx: i,
    label: '一二三四五六日'[i],
    date: String(day.getDate()).padStart(2, '0'),
    isToday: i === todayIdx,
  }
})
</script>

<template>
  <aside class="agenda ui-card solar-calendar">
    <div class="cal-heading">
      <div class="cal-title">
        <strong>{{ dayNum }}</strong>
        <div>
          <b>{{ weekdayName }}</b>
          <span>{{ yearMonth }}</span>
        </div>
      </div>
      <RouterLink
        v-if="current"
        class="cal-icon-btn"
        aria-label="查看全部考试日历"
        :to="{ path: '/teach/exams', query: { course: current.id } }"
      >
        <PhCalendarBlank :size="20" />
      </RouterLink>
      <span v-else class="cal-icon-btn" aria-hidden="true">
        <PhCalendarBlank :size="20" />
      </span>
    </div>

    <div class="cal-week" role="group" aria-label="本周日期">
      <i class="cal-day-bg" :style="{ '--idx': selectedDay }" aria-hidden="true"></i>
      <button
        v-for="day in week"
        :key="day.idx"
        type="button"
        class="cal-day"
        :aria-pressed="selectedDay === day.idx"
        @click="selectedDay = day.idx"
      >
        <span>{{ day.label }}</span>
        <b>{{ day.date }}</b>
        <i v-if="day.isToday" aria-hidden="true"></i>
      </button>
    </div>

    <template v-if="current">
      <select
        class="cal-select"
        aria-label="考试安排所属课程"
        :value="current.id"
        @change="choice = ($event.target as HTMLSelectElement).value"
      >
        <option v-for="c in courses" :key="c.id" :value="c.id">{{ c.name }}</option>
      </select>

      <div v-if="problem" class="cal-empty" role="alert">
        {{ problem }} <button class="link" @click="reload++">重试</button>
      </div>
      <p v-else-if="!schedule" class="cal-empty" role="status">正在读取安排…</p>
      <p v-else-if="!schedule.total" class="cal-empty">该课程暂无考试安排。</p>

      <div v-else class="cal-events">
        <RouterLink
          v-for="exam in schedule.items.slice(0, 4)"
          :key="exam.id"
          class="cal-event"
          :to="{ path: '/teach/exams', query: { course: current.id } }"
        >
          <div class="cal-event-body">
            <strong>{{ exam.title }}</strong>
            <small>{{ when(exam.startsAt, exam.timezone) }} · {{ exam.minutes }} 分钟</small>
          </div>
          <em>{{ examStates[exam.status] }}</em>
        </RouterLink>
      </div>

      <RouterLink
        class="ui-btn ui-btn-primary cal-more"
        :to="{ path: '/teach/exams', query: { course: current.id } }"
      >
        查看全部场次 <PhArrowUpRight :size="15" />
      </RouterLink>
    </template>
    <p v-else class="cal-empty">有可用课程后，可在这里查看考试安排。</p>
  </aside>
</template>

<style scoped>
.workspace .solar-calendar {
  align-self: start;
  display: grid;
  gap: 16px;
  padding: 24px;
  min-width: 0;
  grid-template-columns: minmax(0, 1fr);
  border-radius: 28px;
  background: linear-gradient(124deg, #ffffffd9, #d6f1ff88 55%, #f8faffcc);
  box-shadow:
    inset 0 0 0 1px rgba(255, 255, 255, 0.85),
    0 12px 32px -18px rgba(18, 101, 147, 0.24);
}
.cal-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.cal-title {
  display: flex;
  align-items: center;
  gap: 14px;
}
.cal-title strong {
  color: #0b2942;
  font-size: clamp(42px, 3.6vw, 56px);
  font-weight: 560;
  line-height: 1;
  letter-spacing: -0.06em;
  font-variant-numeric: tabular-nums;
}
.cal-title div {
  display: grid;
  gap: 3px;
}
.cal-title b {
  font-size: 18px;
  font-weight: 640;
  color: #0b2942;
  letter-spacing: -0.02em;
}
.cal-title span {
  font-size: 13px;
  color: #415c72;
}
.cal-icon-btn {
  width: 42px;
  height: 42px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  color: #0b2942;
  background: rgba(255, 255, 255, 0.82);
  box-shadow:
    inset 0 0 0 1px rgba(255, 255, 255, 0.9),
    0 4px 12px -4px rgba(12, 41, 69, 0.14);
  text-decoration: none;
  flex: none;
  transition: transform 0.22s cubic-bezier(0.25, 1.38, 0.45, 1), background 0.2s;
}
.cal-icon-btn:hover {
  background: #ffffff;
  transform: translateY(-1px);
}
.cal-week {
  position: relative;
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  padding: 4px;
  border-radius: 20px;
  background: rgba(255, 255, 255, 0.82);
  box-shadow:
    inset 0 0 0 1px rgba(255, 255, 255, 0.88),
    0 2px 8px rgba(12, 41, 69, 0.05);
}
.cal-day-bg {
  position: absolute;
  left: 4px;
  top: 4px;
  bottom: 4px;
  width: calc((100% - 8px) / 7);
  border-radius: 15px;
  background: linear-gradient(140deg, #0879ae, #025679);
  box-shadow:
    inset 0 0 0 1px rgba(255, 255, 255, 0.3),
    0 6px 14px -5px rgba(19, 93, 169, 0.42);
  transform: translateX(calc(var(--idx, 0) * 100%));
  transition: transform 0.44s cubic-bezier(0.25, 1.38, 0.45, 1);
  pointer-events: none;
}
.cal-day {
  position: relative;
  z-index: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 5px;
  padding: 10px 0 12px;
  border: 0;
  background: transparent;
  border-radius: 15px;
  color: #39556a;
  cursor: pointer;
  transition: color 0.2s;
}
.cal-day span {
  font-size: 11px;
  opacity: 0.8;
}
.cal-day b {
  font-size: 15px;
  font-weight: 620;
  font-variant-numeric: tabular-nums;
}
.cal-day i {
  position: absolute;
  bottom: 5px;
  width: 4px;
  height: 4px;
  border-radius: 50%;
  background: #1294ba;
}
.cal-day[aria-pressed='true'] {
  color: #ffffff;
}
.cal-day[aria-pressed='true'] i {
  background: #ffb29e;
}
.cal-select {
  background: rgba(255, 255, 255, 0.88);
  color: var(--ink);
  padding: 10px 14px;
  border: 1px solid rgba(22, 62, 92, 0.12);
  border-radius: 14px;
  font: inherit;
  font-size: 13.5px;
  width: 100%;
  min-width: 0;
  text-overflow: ellipsis;
}
.cal-events {
  display: grid;
  gap: 10px;
}
.cal-event {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 13px 14px 13px 18px;
  border-radius: 18px;
  background: rgba(255, 255, 255, 0.86);
  box-shadow:
    inset 0 0 0 1px rgba(255, 255, 255, 0.9),
    0 3px 10px -4px rgba(12, 41, 69, 0.08);
  text-decoration: none;
  color: inherit;
  transition: transform 0.22s ease, background 0.2s, box-shadow 0.22s;
}
.cal-event::before {
  content: '';
  position: absolute;
  left: 8px;
  top: 14px;
  bottom: 14px;
  width: 3px;
  border-radius: 99px;
  background: #199fc4;
}
.cal-event:nth-child(even)::before {
  background: #ff857e;
}
.cal-event:hover {
  background: #ffffff;
  transform: translateY(-1px);
  box-shadow:
    inset 0 0 0 1px #ffffff,
    0 8px 18px -8px rgba(12, 41, 69, 0.16);
}
.cal-event-body {
  display: grid;
  gap: 3px;
  min-width: 0;
}
.cal-event-body strong {
  font-size: 14.5px;
  font-weight: 620;
  color: #0b2942;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.cal-event-body small {
  font-size: 12px;
  color: #537086;
}
.cal-event em {
  flex: none;
  font-style: normal;
  font-size: 11.5px;
  font-weight: 600;
  padding: 4px 10px;
  border-radius: 999px;
  color: #03597d;
  background: #def5ff;
}
.cal-empty {
  margin: 0;
  font-size: 13.5px;
  color: #537086;
  padding: 8px 4px;
}
.cal-more {
  justify-content: center;
  border-radius: 999px;
}
</style>
