<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElDialog } from 'element-plus'
import {
  PhCalendarBlank,
  PhTimer,
  PhArrowClockwise,
  PhArrowRight,
  PhExam,
  PhBookOpen,
} from '@phosphor-icons/vue'
import { useAuth } from '../../stores/auth'
import { available } from '../../router'
import { get } from '../../api/client'
import { useAction, describeError } from '../../api/actions'
import {
  type StudentExam,
  allPages,
  candidateStates,
  examStates,
  when,
  enter,
  canJoin,
} from '../../api/exams'
import ExamPolicy from '../../components/ExamPolicy.vue'
import PagerNav from '../../components/PagerNav.vue'
const tabs = { all: '全部', active: '进行中', scheduled: '待开始', closed: '已结束' }
type Filter = keyof typeof tabs
const router = useRouter(),
  auth = useAuth()
const tests = ref<StudentExam[]>([]),
  loading = ref(true),
  failure = ref(''),
  current = ref<StudentExam>(),
  agreed = ref(false),
  opened = ref(false),
  keyword = ref('')
const tab = ref<Filter>('all'),
  page = ref(1)
const { run, busy, error } = useAction()
function category(e: StudentExam) {
  if (e.status === 'ACTIVE') return 'active'
  if (e.status === 'SCHEDULED') return 'scheduled'
  return 'closed'
}
const groups: Record<Filter, number> = { active: 0, scheduled: 1, closed: 2, all: 3 }
const filtered = computed(() =>
  tests.value.filter(
    (e) =>
      (tab.value === 'all' || category(e) === tab.value) &&
      (e.title + e.courseName).toLowerCase().includes(keyword.value.toLowerCase()),
  ),
)
const view = computed(() => ({
  page: page.value,
  size: 9,
  total: filtered.value.length,
  items: filtered.value.slice((page.value - 1) * 9, page.value * 9),
}))
watch([tab, keyword], () => (page.value = 1))
let ticker: number | undefined
async function load() {
  clearTimeout(ticker)
  loading.value = true
  failure.value = ''
  try {
    const rows = await allPages<StudentExam>('/exams')
    rows.sort(
      (a, b) =>
        groups[category(a)] - groups[category(b)] ||
        (category(a) === 'closed'
          ? Date.parse(b.endsAt) - Date.parse(a.endsAt)
          : Date.parse(a.startsAt) - Date.parse(b.startsAt)),
    )
    tests.value = rows
    if (current.value && opened.value) {
      current.value = rows.find((t) => t.id === current.value?.id)
      if (!current.value) opened.value = false
    }
    if (page.value > Math.ceil(filtered.value.length / 9)) page.value = 1
    let delay = 45000
    for (const e of rows) {
      const transition =
        e.status === 'SCHEDULED' ? e.startsAt : e.status === 'ACTIVE' ? e.endsAt : null
      if (transition)
        delay = Math.max(
          1000,
          Math.min(delay, Date.parse(transition) - Date.parse(e.serverTime) + 100),
        )
    }
    ticker = window.setTimeout(load, delay)
  } catch (e) {
    failure.value = describeError(e)
  } finally {
    loading.value = false
  }
}
onMounted(load)
onBeforeUnmount(() => clearTimeout(ticker))
function open(id: string) {
  return run(async () => {
    current.value = await get<StudentExam>('/exams/' + id)
    agreed.value = false
    opened.value = true
  })
}
function join(next: boolean) {
  const exam = current.value!
  return run(async () => {
    const result = await enter(exam, next)
    opened.value = false
    await router.push('/study/attempts/' + result.id)
  })
}
function action(e: StudentExam) {
  return e.candidateStatus === 'IN_PROGRESS'
    ? '继续作答'
    : e.attemptsUsed
      ? '开始下一次作答'
      : '进入考试'
}
</script>
<template>
  <div>
    <section class="solar-summary">
      <div>
        <small>学习空间</small>
        <h2>你好，{{auth.profile?.displayName}}</h2>
        <p>待开始 {{ tests.filter(e=>category(e)==='scheduled').length }} 场 · 请按场次时区准时参加</p>
      </div>
      <div class="solar-count"><b>{{loading && !tests.length?'—':tests.filter(e=>category(e)==='active').length}}</b><small>进行中</small></div>
    </section>
    <div class="heading">
      <div>
        <h1>我的考试</h1>
        <p>个人时间从成功入场开始计算，请按场次时区准时参加。</p>
      </div>
      <button class="btn" @click="load" :disabled="loading"><PhArrowClockwise />刷新安排</button>
    </div>
    <div class="bar">
      <div class="segment">
        <button
          v-for="(label, key) in tabs"
          :key="key"
          :class="{ chosen: tab === key }"
          :aria-pressed="tab === key"
          @click="tab = key"
        >
          {{ label }} ·
          {{ key === 'all' ? tests.length : tests.filter((e) => category(e) === key).length }}
        </button>
      </div>
      <input
        type="search"
        v-model.trim="keyword"
        aria-label="搜索考试"
        placeholder="搜索考试或课程"
      />
    </div>
    <div role="alert" class="alert error" v-if="failure || (!opened && error)">
      {{ failure || error }} <button class="link" @click="load">重新加载</button>
    </div>
    <div class="panel empty" v-if="!view.total">
      <PhExam :size="46" weight="duotone" />
      <h2>{{ loading ? '正在读取安排…' : tests.length ? '没有匹配的考试' : '还没有考试安排' }}</h2>
      <p v-if="!tests.length && !loading">教师发布考试后，符合资格的场次会在这里显示。</p>
    </div>
    <div v-else class="grid cards">
      <article class="panel stack" v-for="e in view.items" :key="e.id" :class="category(e)">
        <div class="bar">
          <span class="course"><PhBookOpen />{{ e.courseName }}</span>
          <span
            class="tag"
            :class="{ neutral: category(e) === 'closed', warn: e.status === 'SCHEDULED' }"
            >{{ examStates[e.status] }}</span
          >
        </div>
        <div>
          <h2>{{ e.title }}</h2>
          <small class="muted">{{ e.fullScore }} 分 · 最多 {{ e.maxAttempts }} 次</small>
        </div>
        <div class="schedule">
          <div>
            <PhCalendarBlank />
            <div>
              {{ when(e.startsAt, e.timezone) }} 开始<br />{{ when(e.endsAt, e.timezone) }} 结束
            </div>
          </div>
          <div><PhTimer />{{ e.minutes }} 分钟 · {{ e.timezone }}</div>
        </div>
        <footer class="bar">
          <small class="muted"
            >{{ e.status === 'CANCELLED' ? '场次已取消' : candidateStates[e.candidateStatus]
            }}<span v-if="e.attemptsUsed"> · 第 {{ e.attemptsUsed }} 次</span></small
          >
          <button :class="canJoin(e) ? 'btn primary' : 'btn'" :disabled="busy" @click="open(e.id)">
            {{ canJoin(e) ? '查看须知' : e.attemptsUsed ? '详情与回执' : '查看详情'
            }}<PhArrowRight />
          </button>
        </footer>
      </article>
    </div>
    <PagerNav :page="view" @change="page = $event" />
    <ElDialog
      v-model="opened"
      title="考试须知"
      width="min(620px,96%)"
      :close-on-click-modal="false"
    >
      <template v-if="current">
        <div class="bar">
          <h2>{{ current.title }}</h2>
          <span class="tag">{{ examStates[current.status] }}</span>
        </div>
        <ExamPolicy :exam="current" />
        <div class="alert warn" v-if="current.cancelledReason">
          取消原因 · {{ current.cancelledReason }}
        </div>
        <div class="alert warn" v-if="current.status === 'ACTIVE' && !canJoin(current)">
          {{
            current.attemptsUsed >= current.maxAttempts ? '作答机会已用完' : '已超过允许入场时间'
          }}
        </div>
        <div class="alert" v-if="current.status === 'SCHEDULED'">
          尚未开考，开考后可在这里入场。
        </div>
        <label class="check" v-if="canJoin(current) && current.candidateStatus !== 'IN_PROGRESS'"
          ><input type="checkbox" v-model="agreed" />我已阅读并理解考试须知</label
        >
        <div class="alert error" role="alert" v-if="error">{{ error }}</div>
        <div class="actions actions-end">
          <RouterLink
            v-if="current.resultsAt && auth.has('score.read') && available('/study/results')"
            :to="{ path: '/study/results', query: { exam: current.id } }"
            class="btn"
            >查看成绩</RouterLink
          >
          <button
            v-if="
              current.attemptsUsed &&
              (!canJoin(current) || current.candidateStatus !== 'IN_PROGRESS')
            "
            class="btn"
            :disabled="busy"
            @click="join(false)"
          >
            查看交卷回执
          </button>
          <button
            v-if="canJoin(current)"
            class="btn primary"
            :disabled="busy || (!agreed && current.candidateStatus !== 'IN_PROGRESS')"
            @click="join(current.attemptsUsed > 0 && current.candidateStatus !== 'IN_PROGRESS')"
          >
            {{ action(current) }}
          </button>
        </div>
      </template>
    </ElDialog>
  </div>
</template>
<style scoped>
.cards {
  grid-template-columns: repeat(auto-fill, minmax(min(325px, 100%), 1fr));
}
.cards .panel {
  position: relative;
  grid-template-rows: auto 1fr auto auto;
  overflow-wrap: anywhere;
}
.active {
  border-color: #9dcfc8;
  box-shadow: 0 6px 16px #0e595509;
}
.active:before {
  content: '';
  position: absolute;
  top: 0;
  left: 22px;
  width: 48px;
  height: 3px;
  background: var(--accent);
  border-radius: 4px;
}
.cards .bar {
  margin: 0;
}
.course,
.schedule > div {
  display: flex;
  gap: 8px;
  align-items: center;
  color: var(--muted);
  font-size: 14px;
}
.course {
  max-width: 70%;
}
.course svg,
.schedule svg,
.empty svg {
  color: var(--accent);
}
.cards h2 {
  font-size: 21px;
  margin-bottom: 3px;
}
.empty svg {
  margin-bottom: 12px;
}
.schedule {
  display: grid;
  gap: 8px;
  font-variant-numeric: tabular-nums;
}
.schedule > div {
  align-items: flex-start;
}
.schedule svg {
  margin-top: 4px;
}
footer {
  border-top: 1px solid var(--line);
  padding-top: 15px;
}
.actions-end {
  justify-content: flex-end;
  margin-top: 18px;
}
</style>
