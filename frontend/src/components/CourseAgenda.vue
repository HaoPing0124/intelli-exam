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
const week = Array.from({ length: 7 }, (_, i) => {
  const day = new Date(today)
  day.setDate(today.getDate() - ((today.getDay() + 6) % 7) + i)
  return { label: '一二三四五六日'[i], date: day.getDate(), now: day.getDay() === today.getDay() }
})
</script>
<template>
  <aside class="agenda ui-card">
    <div class="bar">
      <h2>考试安排</h2>
      <PhCalendarBlank :size="23" />
    </div>
    <div class="date">
      {{
        today.toLocaleDateString('zh-CN', {
          year: 'numeric',
          month: 'long',
          day: 'numeric',
          weekday: 'long',
        })
      }}
    </div>
    <div class="week">
      <div v-for="day in week" :key="day.label" :class="{ today: day.now }">
        <small>{{ day.label }}</small>{{ day.date }}
      </div>
    </div>
    <template v-if="current">
      <select
        aria-label="考试安排所属课程"
        :value="current.id"
        @change="choice = ($event.target as HTMLSelectElement).value"
      >
        <option v-for="c in courses" :key="c.id" :value="c.id">{{ c.name }}</option>
      </select>
      <div v-if="problem" role="alert">
        {{ problem }} <button class="link" @click="reload++">重试</button>
      </div>
      <p v-else-if="!schedule" role="status">正在读取安排…</p>
      <p v-else-if="!schedule.total">该课程暂无考试安排。</p>
      <article v-for="exam in schedule?.items.slice(0, 4)" :key="exam.id">
        <small>{{ examStates[exam.status] }} · {{ exam.minutes }} 分钟</small>
        <strong>{{ exam.title }}</strong>
        <small>{{ when(exam.startsAt, exam.timezone) }} · {{ exam.timezone }}</small>
      </article>
      <RouterLink
        class="ui-btn ui-btn-primary"
        :to="{ path: '/teach/exams', query: { course: current.id } }"
        >查看全部场次 <PhArrowUpRight
      /></RouterLink>
    </template>
    <p v-else>有可用课程后，可在这里查看考试安排。</p>
  </aside>
</template>
<style scoped>
.workspace .agenda {
  align-self: start;
  display: grid;
  gap: 16px;
  padding: 24px;
  min-width: 0;
  grid-template-columns: minmax(0, 1fr);
  background: linear-gradient(135deg, #ffffffec, #ffffffad);
}
.bar {
  margin: 0;
}
.date {
  font-size: 18px;
  font-weight: 550;
}
.week {
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  gap: 3px;
  text-align: center;
}
.week div {
  display: grid;
  gap: 6px;
  border-radius: 16px;
  padding: 9px 0;
  font-weight: 600;
}
.today {
  background: #0d3654;
  color: white;
}
select {
  background: #f5faff;
  color: var(--ink);
  padding: 11px 14px;
  border: 1px solid var(--line);
  border-radius: 14px;
  font: inherit;
  width: 100%;
  min-width: 0;
  text-overflow: ellipsis;
}
article {
  display: grid;
  gap: 5px;
  padding: 15px;
  border-radius: 17px;
  background: linear-gradient(125deg, #d8f4ff, #fbfeff);
  overflow-wrap: anywhere;
}
article:nth-of-type(even) {
  background: linear-gradient(120deg, #ffe5df, #fffbfb);
}
strong {
  font-size: 16px;
}
small {
  opacity: 0.83;
}
</style>
