<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { ElDialog } from 'element-plus'
import { PhArrowClockwise, PhArrowRight, PhChartLineUp, PhLockKey } from '@phosphor-icons/vue'
import { get, type Page } from '../../api/client'
import { describeError, formatTime } from '../../api/actions'
import { useCourses } from '../../api/courses'
import { reasons } from '../../api/exams'
import { selectionLabel, type PersonalResult } from '../../api/grading'
import { useAuth } from '../../stores/auth'
import GradedAnswer from '../../components/GradedAnswer.vue'
import PagerNav from '../../components/PagerNav.vue'
import StudentTrends from '../../components/StudentTrends.vue'

const route = useRoute()
const auth = useAuth()
const { choices, failure: courseError, refresh: refreshCourses } = useCourses()
const courseId = ref('')
const examId = computed(() =>
  typeof route.query.exam === 'string' && /^\d{1,19}$/.test(route.query.exam)
    ? route.query.exam
    : '',
)
const scores = ref<Page<PersonalResult>>()
const loading = ref(false)
const error = ref('')
const opened = ref(false)
const selectedId = ref('')
const detail = ref<PersonalResult>()
const detailLoading = ref(false)
const detailError = ref('')
const lossOnly = ref(false)
const trendVersion = ref(0)
const trendCourse = computed(() =>
  examId.value ? scores.value?.items[0]?.courseId : courseId.value,
)
const answers = computed(() =>
  detail.value?.answersVisible
    ? (detail.value.items ?? []).filter(
        (item) => !lossOnly.value || (item.score ?? 0) < item.points,
      )
    : [],
)
let listRequest = 0
let detailRequest = 0

async function load(page = 1, openFinal = false) {
  const request = ++listRequest
  scores.value = undefined
  loading.value = true
  error.value = ''
  const exam = examId.value
  try {
    const response = await get<Page<PersonalResult>>('/scores', {
      examId: exam || undefined,
      courseId: exam ? undefined : courseId.value || undefined,
      page,
      size: exam ? 20 : 12,
    })
    if (request !== listRequest) return
    scores.value = response
    const final = response.items.find((score) => score.finalResult) ?? response.items[0]
    if (openFinal && final) void show(final.id)
  } catch (e) {
    if (request === listRequest) error.value = describeError(e)
  } finally {
    if (request === listRequest) loading.value = false
  }
}

async function show(id: string) {
  const request = ++detailRequest
  selectedId.value = id
  opened.value = true
  detailLoading.value = true
  detailError.value = ''
  detail.value = undefined
  lossOnly.value = false
  try {
    const response = await get<PersonalResult>('/scores/' + id)
    if (request === detailRequest) detail.value = response
  } catch (e) {
    if (request === detailRequest) detailError.value = describeError(e)
  } finally {
    if (request === detailRequest) detailLoading.value = false
  }
}

watch(
  [courseId, examId],
  () => {
    opened.value = false
    void load(1, Boolean(examId.value))
  },
  { immediate: true },
)
watch(opened, (value) => {
  if (value) return
  detailRequest++
  detail.value = undefined
})
function refresh() {
  trendVersion.value++
  void load(scores.value?.page ?? 1)
}
</script>

<template>
  <div class="stack results">
    <header class="bar">
      <div>
        <h1>我的成绩</h1>
        <p>查看已公布的分数、作答明细与个人成绩趋势。</p>
      </div>
      <div class="actions">
        <RouterLink v-if="examId" to="/study/results" class="btn">返回全部成绩</RouterLink>
        <button type="button" class="btn" :disabled="loading" @click="refresh">
          <PhArrowClockwise aria-hidden="true" />刷新成绩
        </button>
      </div>
    </header>

    <section class="panel stack" aria-labelledby="score-list-heading">
      <div class="bar">
        <div>
          <h2 id="score-list-heading">{{ examId ? '本场考试' : '成绩记录' }}</h2>
          <p v-if="scores?.total" role="status">共 {{ scores.total }} 次已公布的作答</p>
        </div>
        <label v-if="!examId && choices.length" class="field">
          课程
          <select v-model="courseId">
            <option value="">全部课程</option>
            <option v-for="course in choices" :key="course.id" :value="course.id">
              {{ course.name }}{{ course.term ? ' · ' + course.term : '' }}
            </option>
          </select>
        </label>
      </div>
      <div v-if="courseError && !examId" class="alert warn" role="alert">
        {{ courseError }}
        <button class="link" type="button" @click="refreshCourses">重试读取课程</button>
      </div>
      <div v-if="error" class="alert error" role="alert">
        {{ error }} <button class="link" type="button" @click="refresh">重试</button>
      </div>
      <div v-else-if="loading" class="empty" role="status">正在读取成绩…</div>
      <div v-else-if="!scores?.total" class="empty">
        <PhChartLineUp :size="40" weight="duotone" aria-hidden="true" />
        <h2>暂无已公布的成绩</h2>
        <p>
          {{
            examId ? '这场考试的个人成绩开放后可在此查看。' : '教师公布成绩后，分数会显示在这里。'
          }}
        </p>
      </div>
      <template v-else>
        <ul class="records">
          <li v-for="score in scores.items" :key="score.id" class="record">
            <div>
              <div class="row">
                <h3>{{ score.title }}</h3>
                <span v-if="score.finalResult" class="tag">最终成绩</span>
              </div>
              <p class="muted">
                {{ score.courseName }} · 第 {{ score.attemptNo }} 次作答 ·
                {{ formatTime(score.endsAt, score.timezone) }} 结束
              </p>
            </div>
            <div class="score">
              <div>
                <strong>{{ score.total }}</strong
                ><span> / {{ score.fullScore }} 分</span>
              </div>
              <small :class="score.total >= score.passScore ? 'pass' : 'under'">{{
                score.total >= score.passScore ? '及格' : '未及格'
              }}</small>
            </div>
            <button
              type="button"
              class="btn"
              :aria-label="'查看 ' + score.title + ' 第 ' + score.attemptNo + ' 次作答的成绩详情'"
              @click="show(score.id)"
            >
              查看详情<PhArrowRight aria-hidden="true" />
            </button>
          </li>
        </ul>
        <PagerNav :page="scores" @change="load" />
      </template>
    </section>

    <StudentTrends v-if="!examId || trendCourse" :key="trendVersion" :course-id="trendCourse" />

    <ElDialog
      v-model="opened"
      title="成绩详情"
      width="min(820px, 96%)"
      top="5vh"
      :close-on-click-modal="false"
      append-to-body
    >
      <div v-if="detailLoading" class="empty" role="status">正在读取成绩详情…</div>
      <div v-else-if="detailError" class="alert error" role="alert">
        {{ detailError }} <button class="link" type="button" @click="show(selectedId)">重试</button>
      </div>
      <div v-else-if="detail" class="stack score-detail">
        <section class="score-banner">
          <div>
            <div class="row">
              <h2>{{ detail.title }}</h2>
              <span v-if="detail.finalResult" class="tag">最终成绩</span>
            </div>
            <p>{{ detail.courseName }} · 第 {{ detail.attemptNo }} 次作答</p>
          </div>
          <div class="score">
            <strong>{{ detail.total }}</strong
            ><span> / {{ detail.fullScore }} 分</span>
          </div>
        </section>
        <dl class="score-meta">
          <div>
            <dt>及格线</dt>
            <dd>
              {{ detail.passScore }} 分 · {{ detail.total >= detail.passScore ? '及格' : '未及格' }}
            </dd>
          </div>
          <div>
            <dt>取分规则</dt>
            <dd>取{{ selectionLabel(detail.selection) }}</dd>
          </div>
          <div>
            <dt>公布版本</dt>
            <dd>第 {{ detail.resultsVersion }} 版</dd>
          </div>
          <div>
            <dt>开始作答</dt>
            <dd>{{ formatTime(detail.startedAt, detail.timezone) }}</dd>
          </div>
          <div>
            <dt>交卷</dt>
            <dd>
              {{ formatTime(detail.submittedAt, detail.timezone) }} ·
              {{ reasons[detail.reason] ?? '已交卷' }}
            </dd>
          </div>
          <div>
            <dt>考试时区</dt>
            <dd>{{ detail.timezone }}</dd>
          </div>
        </dl>
        <section v-if="!detail.answersVisible" class="alert" aria-labelledby="locked-answer-title">
          <h3 id="locked-answer-title"><PhLockKey aria-hidden="true" />答案与解析暂未开放</h3>
          <p v-if="detail.restricted">当前有共用试题仍处于保密期，开放后可查看逐题明细。</p>
          <p v-else-if="detail.answersAt">
            计划开放时间为 {{ formatTime(detail.answersAt, detail.timezone) }}（{{
              detail.timezone
            }}）。
          </p>
          <p v-else>开放时间以教师设置为准。</p>
          <button class="link" type="button" @click="show(detail.id)">刷新开放状态</button>
        </section>
        <section v-else class="stack" aria-labelledby="graded-answer-heading">
          <div class="bar answer-heading">
            <h3 id="graded-answer-heading">作答与解析</h3>
            <div class="actions">
              <label class="check"><input v-model="lossOnly" type="checkbox" />仅看失分题</label>
              <RouterLink
                v-if="auth.has('wrong.review')"
                class="btn"
                :to="{ path: '/study/review', query: { course: detail.courseId } }"
              >
                前往错题本<PhArrowRight aria-hidden="true" />
              </RouterLink>
            </div>
          </div>
          <p v-if="!answers.length" class="muted" role="status">
            {{ lossOnly ? '本次作答没有失分题。' : '暂无逐题明细。' }}
          </p>
          <div v-for="item in answers" :key="item.itemId" class="panel graded-question">
            <GradedAnswer :item="item" />
          </div>
        </section>
      </div>
    </ElDialog>
  </div>
</template>

<style scoped>
.results {
  font-variant-numeric: tabular-nums;
}
.results > .bar,
.answer-heading {
  margin: 0;
}
.field select {
  max-width: min(70vw, 310px);
}
.records {
  list-style: none;
  margin: 0;
  padding: 0;
}
.record {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(104px, auto) auto;
  align-items: center;
  gap: 8px 22px;
  padding: 16px 0;
  border-top: 1px solid var(--line);
}
.record h3,
.score-detail h2,
.score-meta dd {
  overflow-wrap: anywhere;
}
.record p {
  margin-top: 4px;
  font-size: 13px;
}
.record .row {
  gap: 6px 10px;
}
.score {
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}
.score strong {
  color: var(--accent);
  font-size: 25px;
}
.score span {
  color: var(--muted);
  font-size: 13px;
}
.pass {
  color: var(--accent);
}
.under {
  color: #895204;
}
.empty svg {
  color: var(--accent);
  margin-bottom: 8px;
}
.score-banner {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 6px 16px;
  border: 1px solid #c9e3de;
  border-radius: 12px;
  background: #edf8f5;
  padding: 16px 18px;
  color: var(--ink);
}
.score-banner p {
  color: var(--muted);
  margin-top: 5px;
}
.score-banner strong {
  font-size: 32px;
}
.score-meta {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  margin: 0;
}
.score-meta dt {
  color: var(--muted);
  font-size: 13px;
}
.score-meta dd {
  margin: 2px 0 0;
  color: var(--ink);
  font-weight: 600;
}
.score-detail .alert h3 {
  display: flex;
  align-items: center;
  gap: 6px;
}
.graded-question {
  color: var(--ink);
}
@media (max-width: 640px) {
  .record {
    grid-template-columns: minmax(0, 1fr) auto;
  }
  .record > button {
    grid-column: 1 / -1;
    justify-self: start;
  }
  .score-meta {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
