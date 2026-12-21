<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElDrawer } from 'element-plus'
import {
  PhPlus,
  PhArrowClockwise,
  PhUsersThree,
  PhExam,
  PhMagnifyingGlass,
  PhBroadcast,
} from '@phosphor-icons/vue'
import { get, post, put, type Page } from '../../api/client'
import {
  type TeacherExam,
  type Candidate,
  examStates,
  candidateStates,
  when,
} from '../../api/exams'
import { useAction, confirmAction, promptText, describeError } from '../../api/actions'
import { useCourses } from '../../api/courses'
import { useAuth } from '../../stores/auth'
import { available } from '../../router'
import ExamComposer from '../../components/ExamComposer.vue'
import ExamPolicy from '../../components/ExamPolicy.vue'
import PagerNav from '../../components/PagerNav.vue'

const { choices, courseId, course, loading, failure, refresh } = useCourses(
  String(useRoute().query.course || ''),
)
const auth = useAuth()
const { run, busy, error } = useAction()
const exams = ref<Page<TeacherExam>>(),
  active = ref<TeacherExam>()
const roster = ref<Page<Candidate>>(),
  q = ref('')
const editing = ref(false),
  opened = ref(false),
  fetching = ref(false),
  loadError = ref('')
let sequence = 0
async function load(page = 1) {
  if (!courseId.value) return
  const key = ++sequence
  fetching.value = true
  loadError.value = ''
  try {
    const data = await get<Page<TeacherExam>>('/exams', { courseId: courseId.value, page })
    if (sequence === key) exams.value = data
  } catch (e) {
    if (sequence === key) loadError.value = describeError(e)
  } finally {
    if (sequence === key) fetching.value = false
  }
}
watch(courseId, () => {
  exams.value = undefined
  load()
})
async function list(id: string, page = 1) {
  roster.value = await get('/exams/' + id + '/candidates', { page, q: q.value })
}
async function show(id: string, page = 1) {
  const exam = await get<TeacherExam>('/exams/' + id)
  active.value = exam
  opened.value = true
  if (exam.status !== 'DRAFT') await list(id, page)
}
async function open(id: string) {
  roster.value = undefined
  q.value = ''
  await run(() => show(id))
}
function edit(newPlan = false) {
  if (newPlan) active.value = undefined
  opened.value = false
  editing.value = true
}
async function saved(id: string) {
  editing.value = false
  await load()
  await open(id)
}
async function publish() {
  const exam = active.value!
  if (
    !(await confirmAction(
      '将按已选班级生成去重名单并通知考生。发布后试卷和规则将固定，确认已核对场次及时间？',
      '发布考试',
      '确认发布',
    ))
  )
    return
  await run(async () => {
    await post('/exams/' + exam.id + '/publish', { policyVersion: exam.policyVersion })
    await Promise.all([show(exam.id), load(exams.value?.page)])
  }, '考试已发布')
}
async function cancel() {
  const exam = active.value!
  const reason = await promptText('取消考试', '填写通知考生的取消原因，当前场次将关闭。')
  if (!reason) return
  await run(async () => {
    await post('/exams/' + exam.id + '/cancel', { policyVersion: exam.policyVersion, reason })
    await Promise.all([show(exam.id), load(exams.value?.page)])
  }, '考试已取消')
}
async function eligibility(c: Candidate) {
  const exam = active.value!
  const reason = await promptText(
    (c.enabled ? '撤销' : '恢复') + '考试资格',
    c.displayName + '（' + c.account + '），请填写原因，系统将通知此考生。',
  )
  if (!reason) return
  await run(async () => {
    await put('/exams/' + exam.id + '/candidates/' + c.id, {
      enabled: !c.enabled,
      version: c.version,
      reason,
    })
    await Promise.all([show(exam.id, roster.value?.page), load(exams.value?.page)])
  }, '考试资格已更新')
}
function canMonitor(exam: TeacherExam) {
  return (
    auth.profile?.kind === 'TEACHER' &&
    auth.has('exam.manage') &&
    ['SCHEDULED', 'ACTIVE', 'ENDED', 'GRADING', 'READY', 'PUBLISHED', 'ARCHIVED'].includes(
      exam.status,
    )
  )
}
function monitoringLink(exam: TeacherExam) {
  return { path: '/teach/exams/' + exam.id + '/monitor', query: { course: exam.courseId } }
}
function search(page = 1) {
  if (active.value) return run(() => list(active.value!.id, page))
}
</script>
<template>
  <ExamComposer
    v-if="editing && course"
    :course="course"
    :source="active"
    @back="editing = false"
    @saved="saved"
  />
  <div v-else>
    <div class="heading">
      <div>
        <h1>课程考试</h1>
        <p>安排场次、发布须知和核对考生名单</p>
      </div>
      <div class="actions">
        <select aria-label="选择课程" v-model="courseId" :disabled="busy">
          <option v-for="c in choices" :key="c.id" :value="c.id">
            {{ c.name }} · {{ c.term || c.code }}
          </option>
        </select>
        <button class="btn primary" :disabled="!courseId || busy" @click="edit(true)">
          <PhPlus />安排考试
        </button>
      </div>
    </div>
    <div class="stack">
      <div v-if="failure || loadError || error" class="alert error">
        {{ failure || loadError || error }}
        <button class="link" @click="failure ? refresh() : load()">重试</button>
      </div>
      <div v-if="!course" class="panel empty">{{ loading ? '正在加载…' : '请先创建课程' }}</div>
      <section v-else class="sheet">
        <div class="bar">
          <h2>{{ course.name }} · {{ exams?.total || 0 }} 场</h2>
          <button class="btn" :disabled="busy || fetching" @click="load(exams?.page)">
            <PhArrowClockwise />刷新
          </button>
        </div>
        <div v-if="exams?.total" class="scroll">
          <table class="data">
            <thead>
              <tr>
                <th>考试 / 试卷</th>
                <th>开放时间</th>
                <th>时长</th>
                <th>考生</th>
                <th>状态</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="e in exams.items" :key="e.id">
                <td>
                  <strong>{{ e.title }}</strong><small
                    >{{ e.paperTitle }} · v{{ e.paperRevision }}</small
                  >
                </td>
                <td class="date">
                  {{ when(e.startsAt, e.timezone)
                  }}<small>至 {{ when(e.endsAt, e.timezone) }} · {{ e.timezone }}</small>
                </td>
                <td>{{ e.minutes }} 分钟</td>
                <td>{{ e.status === 'DRAFT' ? '—' : e.candidateCount + ' 人' }}</td>
                <td>
                  <span
                    class="tag"
                    :class="{
                      warn: e.status === 'SCHEDULED',
                      neutral: e.status === 'DRAFT' || e.status === 'ARCHIVED',
                      bad: e.status === 'CANCELLED',
                    }"
                    >{{ examStates[e.status] }}</span
                  >
                </td>
                <td>
                  <div class="actions">
                    <button class="link" :disabled="busy" @click="open(e.id)">
                      {{ e.status === 'DRAFT' ? '核对并发布' : '详情与名单' }}
                    </button>
                    <RouterLink class="link" :to="monitoringLink(e)" v-if="canMonitor(e)"
                      ><PhBroadcast aria-hidden="true" />
                      {{
                        e.status === 'ACTIVE' || e.status === 'SCHEDULED' ? '监考' : '监考记录'
                      }}</RouterLink
                    >
                    <RouterLink
                      class="link"
                      v-if="
                        auth.has('grading.manage') &&
                        available('/teach/grading') &&
                        ['ENDED', 'GRADING', 'READY'].includes(e.status)
                      "
                      :to="{ path: '/teach/grading', query: { course: e.courseId, exam: e.id } }"
                      >阅卷</RouterLink
                    >
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-else class="empty">
          <PhExam :size="46" weight="duotone" />
          <h2>{{ fetching ? '正在加载…' : '还没有考试' }}</h2>
          <p v-if="!fetching">安排考试前，请先开放教学班并冻结试卷。</p>
        </div>
        <PagerNav :page="exams" @change="load" />
      </section>
    </div>
    <ElDrawer v-model="opened" :title="active?.title" size="min(740px,100%)">
      <div class="stack" v-if="active">
        <div class="bar">
          <span class="tag">{{ examStates[active.status] }}</span><strong
            >{{ active.paperTitle }} · v{{ active.paperRevision }}</strong
          >
        </div>
        <ExamPolicy :exam="active" />
        <div v-if="canMonitor(active)" class="actions">
          <RouterLink class="btn" :to="monitoringLink(active)">
            <PhBroadcast aria-hidden="true" />查看监考
          </RouterLink>
        </div>
        <div class="row">
          <b>参加班级</b
          ><span v-for="item in active.classes" class="tag neutral" :key="item.classId">{{
            item.className
          }}</span>
        </div>
        <p v-if="active.cancelledReason" class="alert warn">
          取消原因 · {{ active.cancelledReason }}
        </p>
        <div v-if="error" class="alert error">{{ error }}</div>
        <div class="actions" v-if="active.status === 'DRAFT'">
          <button class="btn" :disabled="busy" @click="edit()">编辑草稿</button>
          <button class="btn primary" :disabled="busy" @click="publish">发布考试</button>
        </div>
        <template v-else>
          <form class="bar form" @submit.prevent="search()">
            <h2 class="row"><PhUsersThree />考生名单 · {{ active.candidateCount }} 人</h2>
            <div class="actions">
              <input
                type="search"
                placeholder="账号、姓名或学号"
                v-model.trim="q"
                aria-label="查找考生"
              /><button class="btn" :disabled="busy"><PhMagnifyingGlass />查询</button>
            </div>
          </form>
          <div class="scroll sheet">
            <table class="data">
              <thead>
                <tr>
                  <th>考生</th>
                  <th>班级</th>
                  <th>状态</th>
                  <th>已考</th>
                  <th v-if="active.status === 'SCHEDULED'">资格调整</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="c in roster?.items" :key="c.id">
                  <td>
                    {{ c.displayName }}<small>{{ c.studentNo || c.account }}</small>
                  </td>
                  <td>{{ c.classes }}</td>
                  <td>{{ c.enabled ? candidateStates[c.status] : '已撤销' }}</td>
                  <td>{{ c.attemptsUsed }} 次</td>
                  <td v-if="active.status === 'SCHEDULED'">
                    <button class="link" :disabled="busy" @click="eligibility(c)">
                      {{ c.enabled ? '撤销资格' : '恢复资格' }}
                    </button>
                  </td>
                </tr>
              </tbody>
            </table>
            <div v-if="!roster?.total" class="empty">{{ busy ? '正在加载…' : '暂无匹配考生' }}</div>
            <PagerNav :page="roster" @change="search" />
          </div>
          <div v-if="active.status === 'SCHEDULED'">
            <button class="link danger" :disabled="busy" @click="cancel">取消考试</button>
          </div>
        </template>
      </div>
    </ElDrawer>
  </div>
</template>
<style scoped>
.date {
  white-space: nowrap;
}
.empty svg {
  color: var(--accent);
  margin-bottom: 12px;
}
.bar.form {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}
</style>
