<script setup lang="ts">
import { computed, ref, onMounted } from 'vue'
import {
  PhArrowLeft,
  PhCheckCircle,
  PhCalendarBlank,
  PhNotebook,
  PhShieldCheck,
} from '@phosphor-icons/vue'
import { type Room, type Course } from '../api/courses'
import { type Head } from '../api/papers'
import { atZone, localInput, type Plan, type TeacherExam, allPages } from '../api/exams'
import { useAction, confirmAction } from '../api/actions'
import { get, post, put } from '../api/client'
const props = defineProps<{ course: Course; source?: TeacherExam }>()
const emit = defineEmits<{ saved: [id: string]; back: [] }>()
const { run, busy, error } = useAction()
const origin = props.source
const rooms = ref<Room[]>([]),
  papers = ref<Head[]>([]),
  ready = ref(false)
const zone = props.course.timezone
const draft = ref<Plan>({
  courseId: props.course.id,
  title: origin?.title || '',
  classIds: origin?.classes?.map((c) => c.classId) || [],
  paperVersionId: origin?.paperVersionId || '',
  startsAt: localInput(origin?.startsAt, zone),
  endsAt: localInput(origin?.endsAt, zone),
  minutes: origin?.minutes ?? 90,
  passScore: origin?.passScore ?? 0,
  lateMinutes: origin?.lateMinutes ?? null,
  minSubmitMinutes: origin?.minSubmitMinutes ?? 0,
  maxAttempts: origin?.maxAttempts ?? 1,
  selection: origin?.selection || 'HIGHEST',
  shuffleQuestions: !!origin?.shuffleQuestions,
  shuffleOptions: !!origin?.shuffleOptions,
  switchPolicy: origin?.switchPolicy || 'WARN',
  switchLimit: origin?.switchLimit ?? null,
  allowForce: !!origin?.allowForce,
  scoresAt: localInput(origin?.scoresAt, zone),
  answersAt: localInput(origin?.answersAt, zone),
  instructions: origin?.instructions || '',
  policyVersion: origin?.policyVersion,
})
const original = JSON.stringify(draft.value)
const selected = computed(() =>
  papers.value.find((p) => p.versionId === draft.value.paperVersionId),
)
const selectedRooms = computed(() => rooms.value.filter((c) => draft.value.classIds.includes(c.id)))
const count = computed(() => selectedRooms.value.reduce((sum, c) => sum + c.memberCount, 0))
async function load() {
  await run(async () => {
    const params = { courseId: props.course.id }
    const [classes, versions] = await Promise.all([
      get<Room[]>('/classes', params),
      allPages<Head>('/papers', { ...params, published: true }),
    ])
    rooms.value = classes.filter((c) => c.published)
    papers.value = versions
    ready.value = true
  })
}
function selectPaper() {
  const p = selected.value
  if (!p) return
  if (!draft.value.title) draft.value.title = p.title
  draft.value.minutes = p.minutes
  draft.value.passScore = Math.round(p.total * 60) / 100
}
async function save() {
  if (selectedRooms.value.length !== draft.value.classIds.length || !selectedRooms.value.length) {
    error.value = '请选择已开放且有效的班级'
    return
  }
  const d = draft.value
  await run(async () => {
    const plan = {
      ...d,
      startsAt: atZone(d.startsAt, zone),
      endsAt: atZone(d.endsAt, zone),
      lateMinutes: d.lateMinutes || null,
      switchLimit: d.switchPolicy === 'FORCE' ? d.switchLimit : null,
      scoresAt: d.scoresAt ? atZone(d.scoresAt, zone) : null,
      answersAt: d.answersAt ? atZone(d.answersAt, zone) : null,
    }
    const row = origin
      ? await put<{ id: string }>('/exams/' + origin.id, plan)
      : await post<{ id: string }>('/exams', plan)
    emit('saved', row.id)
  }, '已保存草稿，请核对后发布')
}
async function back() {
  if (
    original === JSON.stringify(draft.value) ||
    (await confirmAction('未保存的修改将丢失，确定退出？'))
  )
    emit('back')
}
onMounted(load)
</script>
<template>
  <form class="stack" @submit.prevent="save">
    <div class="bar">
      <div>
        <button type="button" class="link" @click="back" :disabled="busy">
          <PhArrowLeft /> 返回考试列表
        </button>
        <h1>{{ source ? '编辑草稿' : '安排考试' }}</h1>
      </div>
      <strong>{{ course.name }} · {{ course.term || course.code }}</strong>
    </div>
    <div class="panel empty" v-if="!ready">
      {{ error || '正在读取班级和冻结试卷…' }}
      <button class="link" v-if="error" type="button" @click="load">重试</button>
    </div>
    <div v-else-if="!papers.length || !rooms.length" class="panel empty">
      <h2>先完成考前准备</h2>
      <p v-if="!papers.length">
        请在
        <RouterLink :to="{ path: '/teach/papers', query: { course: course.id } }"
          >试卷库</RouterLink
        >
        冻结一套试卷。
      </p>
      <p v-if="!rooms.length">
        请在
        <RouterLink :to="'/teach/course/' + course.id">课程工作台</RouterLink> 开放至少一个教学班。
      </p>
    </div>
    <div class="grid split" v-else>
      <div class="stack">
        <section class="panel form">
          <h2 class="row"><PhNotebook :size="21" />试卷与考生</h2>
          <label
            >冻结试卷<select required v-model="draft.paperVersionId" @change="selectPaper">
              <option value="">选择试卷版本</option>
              <option v-for="p in papers" :value="p.versionId" :key="p.versionId">
                {{ p.title }} · v{{ p.version }} · {{ p.total }} 分
              </option>
            </select></label
          >
          <label
            >考试名称<input
              v-model.trim="draft.title"
              maxlength="120"
              required
              placeholder="学生将看到这个场次名称"
          /></label>
          <div class="field">
            参加班级
            <div class="class-list">
              <label class="check" v-for="c in rooms" :key="c.id"
                ><input type="checkbox" v-model="draft.classIds" :value="c.id" />{{ c.name
                }}<small>{{ c.memberCount }} 人</small></label
              >
            </div>
            <small>发布时跨班去重并固定名单。之后调整班级成员不会改变考试资格。</small>
          </div>
          <div class="alert warn" v-if="selectedRooms.length !== draft.classIds.length">
            原班级中有不再开放的班级，<button
              type="button"
              class="link"
              @click="draft.classIds = selectedRooms.map((c) => c.id)"
            >
              清除失效选择
            </button>
          </div>
        </section>
        <section class="panel form">
          <div class="bar">
            <h2 class="row"><PhCalendarBlank :size="21" />开放时间</h2>
            <small>课程时区 · {{ zone }}</small>
          </div>
          <div class="grid two">
            <label
              >开考时间<input type="datetime-local" step="1" required v-model="draft.startsAt"
            /></label>
            <label
              >统一结束时间<input type="datetime-local" step="1" required v-model="draft.endsAt"
            /></label>
          </div>
          <div class="grid three">
            <label
              >作答时长（分钟）<input
                type="number"
                required
                v-model.number="draft.minutes"
                min="1"
                max="1440"
            /></label>
            <label
              >允许迟到（分钟）<input
                type="number"
                v-model.number="draft.lateMinutes"
                min="1"
                max="1440"
                placeholder="不限制"
            /></label>
            <label
              >最短作答（分钟）<input
                type="number"
                required
                v-model.number="draft.minSubmitMinutes"
                min="0"
                :max="draft.minutes - 1"
            /></label>
          </div>
          <small>结束时间和个人作答时限，先到者生效。允许迟到留空时，统一结束前均可入场。</small>
        </section>
        <section class="panel form">
          <h2 class="row"><PhShieldCheck :size="21" />考场规则</h2>
          <div class="grid two">
            <label
              >最多作答次数<input
                type="number"
                required
                v-model.number="draft.maxAttempts"
                min="1"
                max="20"
            /></label>
            <label
              >最终取分<select v-model="draft.selection" :disabled="draft.maxAttempts === 1">
                <option value="HIGHEST">最高分</option>
                <option value="LAST">最后一次</option>
              </select></label
            >
            <label
              >切屏处理<select v-model="draft.switchPolicy">
                <option value="WARN">提示并记录</option>
                <option value="FORCE">达到次数后强制交卷</option>
              </select></label
            >
            <label v-if="draft.switchPolicy === 'FORCE'"
              >触发次数<input
                v-model.number="draft.switchLimit"
                type="number"
                min="1"
                max="100"
                required
            /></label>
          </div>
          <div v-if="draft.switchPolicy === 'FORCE'" class="alert warn">
            失焦、切出、退出全屏和多标签冲突也可能由系统操作触发。达到指定次数会立即收卷，请谨慎启用。
          </div>
          <div class="row">
            <label class="check"
              ><input type="checkbox" v-model="draft.shuffleQuestions" />分区内随机题序</label
            >
            <label class="check"
              ><input type="checkbox" v-model="draft.shuffleOptions" />随机选项顺序</label
            >
            <label class="check"
              ><input type="checkbox" v-model="draft.allowForce" />授权教师手动强制收卷</label
            >
          </div>
          <label
            >考试须知<textarea
              maxlength="2000"
              v-model.trim="draft.instructions"
              placeholder="补充可使用的资料、作答要求和考场纪律"
            ></textarea>
          </label>
        </section>
        <section class="panel form">
          <h2>成绩与答案</h2>
          <label
            >及格线<input
              type="number"
              step=".01"
              required
              min="0"
              :max="selected?.total"
              v-model.number="draft.passScore"
          /></label>
          <div class="grid two">
            <label
              >最早查分时间<input type="datetime-local" step="1" v-model="draft.scoresAt" /><small
                >留空则教师正式公布后可见</small
              ></label
            >
            <label
              >最早查看答案时间<input
                type="datetime-local"
                step="1"
                v-model="draft.answersAt"
              /><small>留空则不公开参考答案</small></label
            >
          </div>
        </section>
      </div>
      <aside class="panel stack">
        <h2>场次概览</h2>
        <div class="chosen">
          <b>{{ draft.title || '待命名考试' }}</b
          ><small class="muted">{{
            selected ? selected.title + ' · v' + selected.version : '待选择试卷'
          }}</small>
        </div>
        <p v-if="selected">
          {{ selected.questionCount }} 题 · {{ selected.total }} 分 · {{ draft.minutes }} 分钟
        </p>
        <p>{{ selectedRooms.length }} 个班级 · 去重前 {{ count }} 人</p>
        <p class="row"><PhCheckCircle />保存草稿后核对并发布</p>
        <div class="alert error" role="alert" v-if="error">{{ error }}</div>
        <button
          type="submit"
          class="btn primary"
          :disabled="busy || !selected || !selectedRooms.length"
        >
          {{ busy ? '正在保存…' : '保存草稿' }}
        </button>
      </aside>
    </div>
  </form>
</template>
<style scoped>
.split {
  align-items: start;
  grid-template-columns: minmax(0, 1.9fr) minmax(265px, 1fr);
}
.class-list {
  display: flex;
  gap: 14px;
  flex-wrap: wrap;
}
.class-list label {
  padding: 7px 12px;
  border: 1px solid var(--line);
  border-radius: 10px;
}
.class-list label:has(input:checked) {
  border-color: var(--accent);
  background: var(--tint);
}
aside {
  position: sticky;
  top: 20px;
  overflow-wrap: anywhere;
}
.chosen {
  padding: 16px;
  border-radius: 10px;
  background: #edf5f7;
  display: grid;
  gap: 8px;
}
.chosen b {
  font-size: 18px;
}
.row svg {
  color: var(--accent);
}
.bar {
  margin: 0;
}
@media (max-width: 1160px) {
  .split {
    grid-template-columns: 1fr;
  }
  aside {
    position: static;
  }
}
</style>
