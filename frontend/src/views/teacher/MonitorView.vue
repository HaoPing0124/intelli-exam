<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElDialog } from 'element-plus'
import {
  PhArrowClockwise,
  PhArrowLeft,
  PhBroadcast,
  PhCaretRight,
  PhClock,
  PhListChecks,
  PhMagnifyingGlass,
  PhMegaphone,
  PhWarningCircle,
} from '@phosphor-icons/vue'
import { describeError } from '../../api/actions'
import { candidateStates, duration, examStates, reasons, when } from '../../api/exams'
import type { Page } from '../../api/client'
import {
  inProgress,
  monitorApi,
  useMonitorLive,
  type MonitorEvent,
  type MonitorNotice,
  type MonitorSnapshot,
  type MonitorStats,
  type MonitorStudent,
} from '../../api/monitor'
import { useAuth } from '../../stores/auth'
import MonitorActionDialog from '../../components/MonitorActionDialog.vue'
import PagerNav from '../../components/PagerNav.vue'

const route = useRoute()
const auth = useAuth()
const examId = String(route.params.id)
const snapshot = ref<MonitorSnapshot>()
const notices = ref<MonitorNotice[]>([])
const search = ref('')
const query = ref('')
const page = ref(1)
const busy = ref(false)
const noticeBusy = ref(false)
const error = ref('')
const noticeError = ref('')
const message = ref('')
const clock = ref(0)
const action = ref<'notice' | 'extension' | 'force'>()
const target = ref<MonitorStudent>()
const selected = ref(new Map<string, MonitorStudent>())
const historySubject = ref<MonitorStudent>()
const history = ref<Page<MonitorEvent>>()
const historyOpen = ref(false)
const historyBusy = ref(false)
const historyError = ref('')

let anchor = 0
let timer = 0
let stopped = false
let snapshotRequest = 0
let noticesQueued = false
let snapshotQueued = false
let historyRequest = 0

const metrics: { key: keyof MonitorStats; title: string }[] = [
  { key: 'expected', title: '应考' },
  { key: 'entered', title: '已入场' },
  { key: 'working', title: '作答中' },
  { key: 'submitted', title: '已交卷' },
  { key: 'online', title: '在线' },
  { key: 'flagged', title: '有异常提示' },
  { key: 'overdue', title: '待收卷' },
  { key: 'absent', title: '确认缺考' },
]
const noticeLabels = {
  NOTICE: '公告',
  CORRECTION: '勘误',
  EXTENSION: '时间调整',
  FORCED: '强制交卷',
}
const stateLabels: Record<string, string> = {
  ENTER: '入场',
  HIDDEN: '切出页面',
  BLUR: '窗口失焦',
  EXIT_FULLSCREEN: '退出全屏',
  TAB_CONFLICT: '标签页冲突',
  TAKEOVER: '设备接管',
  RESUME: '恢复作答',
  SUBMITTED: '已交卷',
}

const canManage = computed(() => auth.profile?.kind === 'TEACHER' && auth.has('exam.manage'))
const canWrite = computed(
  () =>
    canManage.value &&
    !error.value &&
    (snapshot.value?.status === 'ACTIVE' || snapshot.value?.status === 'SCHEDULED'),
)
const forceConfigured = computed(() => canManage.value && !!snapshot.value?.allowForce)
const forceAvailable = computed(() => {
  const student = snapshot.value?.students.items.find(
    (row) => row.attemptId === target.value?.attemptId,
  )
  return !!student && canWrite.value && forceConfigured.value && inProgress(student, clock.value)
})
const questionCount = computed(() => snapshot.value?.questions.length ?? 0)
const selectedStudents = computed(() => [...selected.value.values()])
const historical = computed(() =>
  ['ENDED', 'GRADING', 'READY', 'PUBLISHED', 'ARCHIVED'].includes(snapshot.value?.status ?? ''),
)

function updateClock() {
  if (anchor) clock.value = performance.now() + anchor
}

async function loadSnapshot(force = false) {
  if (stopped) return
  if (busy.value && !force) {
    snapshotQueued = true
    return
  }
  const request = ++snapshotRequest
  busy.value = true
  try {
    const data = await monitorApi.snapshot(examId, page.value, query.value)
    if (stopped || request !== snapshotRequest) return
    const lastPage = Math.max(1, Math.ceil(data.students.total / data.students.size))
    if (page.value > lastPage) {
      page.value = lastPage
      void loadSnapshot(true)
      return
    }
    snapshot.value = data
    error.value = ''
    anchor = Date.parse(data.serverTime) - performance.now()
    updateClock()
    for (const row of data.students.items) {
      const selection = selected.value.get(row.id)
      if (selection && (selection.attemptId !== row.attemptId || !inProgress(row, clock.value)))
        selected.value.delete(row.id)
    }
  } catch (e) {
    if (request === snapshotRequest && !stopped) error.value = describeError(e)
  } finally {
    if (request === snapshotRequest) {
      busy.value = false
      if (snapshotQueued) {
        snapshotQueued = false
        void loadSnapshot()
      }
    }
  }
}

async function loadNotices() {
  if (stopped) return
  if (noticeBusy.value) {
    noticesQueued = true
    return
  }
  noticeBusy.value = true
  try {
    const data = await monitorApi.notices(examId)
    if (!stopped) {
      notices.value = data.items
      noticeError.value = ''
    }
  } catch (e) {
    if (!stopped) noticeError.value = describeError(e)
  } finally {
    noticeBusy.value = false
    if (noticesQueued) {
      noticesQueued = false
      void loadNotices()
    }
  }
}

function refresh() {
  void loadSnapshot()
  void loadNotices()
}
const connection = useMonitorLive(examId, refresh)

function findStudents() {
  query.value = search.value.trim()
  turnPage(1)
}
function turnPage(next: number) {
  page.value = next
  void loadSnapshot(true)
}
function toggle(student: MonitorStudent, checked: boolean) {
  if (!student.attemptId) return
  if (checked && inProgress(student, clock.value)) selected.value.set(student.id, student)
  else selected.value.delete(student.id)
}
function studentState(student: MonitorStudent) {
  const status = student.status
  if (status === 'ABSENT' && !historical.value) return candidateStates.NOT_ENTERED
  if (status === 'IN_PROGRESS' && !inProgress(student, clock.value)) return '待收卷'
  return candidateStates[status] ?? status
}
function correctionTarget(questionId: string) {
  const question = snapshot.value?.questions.find((item) => item.id === questionId)
  return question
    ? question.sectionTitle + '第 ' + question.sortNo + ' 题'
    : '题目标识 ' + questionId
}
function openForce(student: MonitorStudent) {
  target.value = student
  action.value = 'force'
}
function saved(text: string) {
  message.value = text
  if (action.value === 'extension') selected.value.clear()
  if (action.value === 'force' && target.value?.attemptId) selected.value.delete(target.value.id)
  action.value = undefined
  refresh()
}
function openHistory(student: MonitorStudent) {
  history.value = undefined
  historySubject.value = student
  historyOpen.value = true
  void loadHistory(1)
}
async function loadHistory(next = 1) {
  const attemptId = historySubject.value?.attemptId
  if (!attemptId) return
  const request = ++historyRequest
  historyBusy.value = true
  historyError.value = ''
  try {
    const data = await monitorApi.events(examId, attemptId, next)
    if (request === historyRequest && !stopped) history.value = data
  } catch (e) {
    if (request === historyRequest && !stopped) historyError.value = describeError(e)
  } finally {
    if (request === historyRequest) historyBusy.value = false
  }
}

onMounted(() => {
  timer = window.setInterval(updateClock, 1000)
})
onBeforeUnmount(() => {
  stopped = true
  clearInterval(timer)
})
</script>

<template>
  <div class="stack monitor">
    <header class="monitor-hero">
      <RouterLink
        class="back"
        :to="{ path: '/teach/exams', query: { course: route.query.course } }"
      >
        <PhArrowLeft aria-hidden="true" />课程考试
      </RouterLink>
      <div class="bar hero-heading">
        <div>
          <h1>实时监考</h1>
          <p v-if="snapshot" class="exam-title">{{ snapshot.title }}</p>
        </div>
        <button class="btn" :disabled="busy && noticeBusy" @click="refresh">
          <PhArrowClockwise aria-hidden="true" />刷新数据
        </button>
      </div>
      <div class="status-line">
        <span class="connection" :class="{ active: connection === 'live' }" role="status">
          <PhBroadcast aria-hidden="true" />
          {{
            connection === 'live'
              ? '实时连接'
              : connection === 'connecting'
                ? '正在建立实时连接'
                : '定时刷新 · 正在重连'
          }}
        </span>
        <template v-if="snapshot">
          <span>{{ examStates[snapshot.status] }}</span>
          <span
            ><PhClock aria-hidden="true" />统一结束
            {{ when(snapshot.endsAt, snapshot.timezone) }}</span
          >
          <span>考场时区 {{ snapshot.timezone }} · 策略 v{{ snapshot.policyVersion }}</span>
        </template>
      </div>
      <dl v-if="snapshot" class="metrics" aria-label="考场概况">
        <div v-for="item in metrics" :key="item.key">
          <dt>{{ item.title }}</dt>
          <dd
            :class="{
              attention: ['flagged', 'overdue'].includes(item.key) && snapshot.stats[item.key],
            }"
          >
            {{ snapshot.stats[item.key] }}
          </dd>
        </div>
      </dl>
    </header>

    <p v-if="error" class="alert error" role="alert">
      {{ error }}<span v-if="snapshot"> · 名单保留上次更新的数据。</span>
      <button class="link" @click="refresh">重试</button>
    </p>
    <p v-if="message" class="alert" role="status">{{ message }}</p>
    <div v-if="!snapshot && busy" class="empty panel" role="status">正在读取考场…</div>

    <template v-if="snapshot">
      <section class="sheet" aria-labelledby="monitor-students">
        <div class="bar roster-heading">
          <div>
            <h2 id="monitor-students" class="row"><PhListChecks aria-hidden="true" />考生状态</h2>
            <p>
              更新于 {{ when(snapshot.serverTime, snapshot.timezone) }} ·
              <template v-if="snapshot.switchPolicy === 'FORCE'">
                已发布规则：切屏类异常累计 {{ snapshot.switchLimit }} 次时自动收卷
              </template>
              <template v-else>已发布规则：异常仅提示</template>
            </p>
          </div>
          <div class="actions">
            <button v-if="selected.size" class="btn" @click="selected.clear()">
              清除已选 {{ selected.size }} 人
            </button>
            <button class="btn primary" :disabled="!canWrite" @click="action = 'extension'">
              <PhClock aria-hidden="true" />调整考试时间
            </button>
          </div>
        </div>
        <form class="bar" @submit.prevent="findStudents">
          <div class="actions">
            <input
              v-model="search"
              type="search"
              aria-label="搜索考生"
              placeholder="姓名、账号或学号"
            />
            <button class="btn"><PhMagnifyingGlass aria-hidden="true" />查询</button>
          </div>
          <small class="help-text" v-if="forceConfigured">已发布规则允许授权教师手动强制交卷</small>
        </form>
        <div
          v-if="snapshot.students.items.length"
          class="scroll"
          tabindex="0"
          role="region"
          aria-label="考生状态表"
        >
          <table class="data roster">
            <thead>
              <tr>
                <th scope="col">加时</th>
                <th scope="col">考生</th>
                <th scope="col">作答状态</th>
                <th scope="col">答题进度</th>
                <th scope="col">剩余时间</th>
                <th scope="col">异常</th>
                <th scope="col">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="student in snapshot.students.items" :key="student.id">
                <td>
                  <input
                    v-if="student.attemptId"
                    type="checkbox"
                    :checked="selected.has(student.id)"
                    :disabled="
                      !canWrite || (!selected.has(student.id) && !inProgress(student, clock))
                    "
                    :aria-label="'选择 ' + student.displayName + ' 加时'"
                    @change="toggle(student, ($event.target as HTMLInputElement).checked)"
                  />
                  <span v-else>—</span>
                </td>
                <td>
                  <strong>{{ student.displayName }}</strong>
                  <small>{{ student.studentNo || student.account }}</small>
                </td>
                <td>
                  <span
                    class="tag"
                    :class="{
                      neutral: !student.online,
                      warn: student.status === 'IN_PROGRESS' && !inProgress(student, clock),
                    }"
                  >
                    {{ studentState(student) }}
                  </span>
                  <small v-if="student.submittedAt && student.reason">
                    {{ reasons[student.reason] }} ·
                    {{ when(student.submittedAt, snapshot.timezone) }}
                  </small>
                  <small v-else-if="student.status === 'IN_PROGRESS'">
                    {{ student.online ? '在线' : '离线'
                    }}<template v-if="student.seenAt">
                      · {{ when(student.seenAt, snapshot.timezone) }}</template
                    >
                  </small>
                </td>
                <td>
                  <div v-if="student.attemptId && questionCount" class="progress">
                    <progress
                      :max="questionCount"
                      :value="student.answeredCount ?? 0"
                      :aria-label="student.displayName + ' 的答题进度'"
                    />
                    <span>{{ student.answeredCount ?? 0 }} / {{ questionCount }}</span>
                  </div>
                  <span v-else>—</span>
                </td>
                <td class="countdown">
                  {{
                    student.deadlineAt && student.status === 'IN_PROGRESS'
                      ? duration(Date.parse(student.deadlineAt) - clock)
                      : '—'
                  }}
                </td>
                <td>
                  <span v-if="student.switchCount" class="tag warn">
                    <PhWarningCircle aria-hidden="true" />{{ student.switchCount }} 次
                  </span>
                  <span v-else>{{ student.attemptId ? '0 次' : '—' }}</span>
                </td>
                <td>
                  <div class="actions" v-if="student.attemptId">
                    <button class="link" @click="openHistory(student)">活动记录</button>
                    <button
                      v-if="forceConfigured && inProgress(student, clock)"
                      class="link danger"
                      :disabled="!canWrite"
                      @click="openForce(student)"
                    >
                      强制交卷
                    </button>
                  </div>
                  <span v-else>—</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="empty">{{ query ? '未找到匹配的考生' : '本场暂无考生' }}</p>
        <PagerNav :page="snapshot.students" @change="turnPage" />
      </section>

      <section class="panel" aria-labelledby="monitor-notices">
        <div class="bar">
          <h2 id="monitor-notices" class="row"><PhMegaphone aria-hidden="true" />考场通知</h2>
          <button class="btn primary" :disabled="!canWrite" @click="action = 'notice'">
            发布公告或勘误
          </button>
        </div>
        <p v-if="noticeError" class="alert error" role="alert">
          {{ noticeError }} <button class="link" @click="loadNotices">重新读取</button>
        </p>
        <p v-else-if="!notices.length" class="help-text">
          {{ noticeBusy ? '正在读取通知…' : '本场暂无已发布通知。' }}
        </p>
        <ol v-if="notices.length" class="notices">
          <li v-for="notice in notices" :key="notice.sequenceNo">
            <div class="row">
              <span
                class="tag"
                :class="{
                  warn: notice.eventType === 'FORCED',
                  neutral: notice.eventType === 'EXTENSION',
                }"
              >
                {{ noticeLabels[notice.eventType] ?? notice.eventType }}
              </span>
              <strong v-if="notice.paperQuestionId">{{
                correctionTarget(notice.paperQuestionId)
              }}</strong>
              <small class="help-text"
                >第 {{ notice.sequenceNo }} 条 · 策略 v{{ notice.policyVersion }} ·
                {{ when(notice.createdAt, snapshot.timezone) }}</small
              >
            </div>
            <p>{{ notice.content }}</p>
          </li>
        </ol>
      </section>

      <MonitorActionDialog
        v-if="action"
        :action="action"
        :exam-id="examId"
        :snapshot="snapshot"
        :snapshot-valid="canManage && !error"
        :selected="selectedStudents"
        :target="target"
        :force-available="forceAvailable"
        @close="action = undefined"
        @saved="saved"
        @refresh="refresh"
      />

      <ElDialog
        v-model="historyOpen"
        :title="'活动记录 · ' + (historySubject?.displayName ?? '')"
        width="min(680px, 94vw)"
      >
        <div class="stack">
          <div class="bar">
            <p class="help-text">
              {{ historySubject?.studentNo || historySubject?.account }} · 第
              {{ historySubject?.attemptsUsed }} 次作答
            </p>
            <button class="btn" :disabled="historyBusy" @click="loadHistory(history?.page)">
              <PhArrowClockwise aria-hidden="true" />刷新记录
            </button>
          </div>
          <p v-if="historyError" class="alert error" role="alert">{{ historyError }}</p>
          <ol v-if="history?.items.length" class="history">
            <li v-for="item in history.items" :key="item.id">
              <PhCaretRight aria-hidden="true" />
              <div>
                <strong>{{ stateLabels[item.kind] ?? item.kind }}</strong>
                <p>
                  {{
                    item.kind === 'SUBMITTED'
                      ? (reasons[item.reason as keyof typeof reasons] ?? item.reason)
                      : item.reason
                  }}
                </p>
                <small class="help-text"
                  >{{ when(item.occurredAt, snapshot.timezone) }} · 会话代次
                  {{ item.generation }}</small
                >
              </div>
            </li>
          </ol>
          <p v-else-if="!historyError" class="empty">
            {{ historyBusy ? '正在读取活动记录…' : '暂无活动记录' }}
          </p>
          <PagerNav :page="history" @change="loadHistory" />
        </div>
      </ElDialog>
    </template>
  </div>
</template>

<style scoped>
.monitor-hero {
  border-radius: 17px;
  padding: clamp(18px, 3vw, 34px);
  color: #eff8fa;
  background: linear-gradient(128deg, #102c47 28%, #10535a 135%);
}
.back,
.status-line,
.status-line span {
  display: flex;
  align-items: center;
  gap: 8px;
}
.back {
  color: #9be4d8;
  width: fit-content;
  font-size: 14px;
  margin-bottom: 14px;
}
.back:hover {
  text-decoration: underline;
}
.hero-heading {
  margin-bottom: 12px;
}
.hero-heading .exam-title {
  color: #d5e5ee;
  overflow-wrap: anywhere;
}
.status-line {
  flex-wrap: wrap;
  color: #d5e5ee;
  font-size: 13px;
  gap: 8px 14px;
}
.connection {
  padding: 4px 9px;
  border-radius: 6px;
  background: #ffffff19;
  color: #fff2cc;
}
.connection.active {
  color: #a7f3db;
  background: #18816c42;
}
.metrics {
  margin: 22px 0 0;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  border: 1px solid #ffffff36;
  border-radius: 10px;
  overflow: hidden;
  gap: 1px;
  background: #ffffff33;
}
.metrics div {
  background: #173d53;
  padding: 12px clamp(11px, 2vw, 21px);
}
.metrics dt {
  font-size: 13px;
  color: #d3e1eb;
}
.metrics dd {
  margin: 2px 0 0;
  color: #a4eedb;
  font-size: clamp(20px, 3vw, 31px);
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}
.metrics dd.attention {
  color: #ffdb91;
}
.roster-heading {
  border-bottom: 1px solid var(--line);
}
.roster {
  min-width: 705px;
}
.roster td,
.roster th {
  padding-inline: 12px;
}
.roster td:first-child {
  text-align: center;
  min-width: 50px;
}
.progress,
.countdown {
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}
.progress {
  display: grid;
  gap: 4px;
}
.progress progress {
  accent-color: #0c766b;
  width: 100%;
  min-width: 74px;
}
.notices,
.history {
  list-style: none;
  padding: 0;
  margin: 0;
}
.notices li {
  padding: 12px 0;
  border-top: 1px solid var(--line);
  overflow-wrap: anywhere;
}
.notices p {
  white-space: pre-wrap;
  margin-top: 7px;
}
.history li {
  display: grid;
  grid-template-columns: auto 1fr;
  align-items: center;
  gap: 8px;
  padding: 10px 0;
  border-top: 1px solid var(--line);
}
.history svg {
  color: var(--accent);
}
@media (max-width: 540px) {
  .metrics {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .status-line {
    gap: 6px 11px;
  }
}
</style>
