<script setup lang="ts">
import ScopeSlot from '../../components/ScopeSlot.vue'
import { ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  PhPlus,
  PhShuffle,
  PhMagnifyingGlass,
  PhArrowLeft,
  PhCopy,
  PhCheckCircle,
  PhFileText,
  PhPencilSimple,
} from '@phosphor-icons/vue'
import { get, post, type Page } from '../../api/client'
import { useAction, describeError, formatTime, confirmAction } from '../../api/actions'
import { type Bank, type Point, useCourses } from '../../api/courses'
import {
  type Summary,
  paper,
  type Head,
  type Generated,
  type PaperDetail,
  type RuleDraft,
} from '../../api/papers'
import PagerNav from '../../components/PagerNav.vue'
import ManualPaper from '../../components/ManualPaper.vue'
import PaperRules from '../../components/PaperRules.vue'
import PaperQuality from '../../components/PaperQuality.vue'
import QuestionPreview from '../../components/QuestionPreview.vue'
import SafeRich from '../../components/SafeRich.vue'
import PrivateImage from '../../components/PrivateImage.vue'
const route = useRoute(),
  router = useRouter()
const { choices, courseId, failure, loading } = useCourses(String(route.query.course || ''))
const mode = ref<'list' | 'manual' | 'rules' | 'preview'>('list')
const stock = ref<Summary>(),
  banks = ref<Bank[]>([]),
  points = ref<Point[]>([]),
  rows = ref<Page<Head>>(),
  q = ref('')
const { busy, run, error } = useAction()
const current = ref<PaperDetail>(),
  other = ref<Generated>(),
  clone = ref(false),
  answers = ref(false),
  initial = ref<RuleDraft>()
const loadError = ref(''),
  fetching = ref(false)
let sequence = 0
async function load(page = 1) {
  const n = ++sequence
  const id = courseId.value
  if (!id) return
  loadError.value = ''
  fetching.value = true
  const params = { courseId: id }
  try {
    const [list, stats, b, p] = await Promise.all([
      get<Page<Head>>('/papers', { ...params, page, q: q.value }),
      get<Summary>('/papers/inventory', params),
      get<Bank[]>('/question-banks', params),
      get<Point[]>('/knowledge-points', params),
    ])
    if (n !== sequence) return
    rows.value = list
    stock.value = stats
    banks.value = b
    points.value = p
    if (route.query.paper && mode.value === 'list')
      await show(String(route.query.paper), Number(route.query.version) || undefined)
  } catch (e) {
    loadError.value = describeError(e)
  } finally {
    if (n === sequence) fetching.value = false
  }
}
watch(courseId, () => {
  rows.value = undefined
  stock.value = undefined
  q.value = ''
  load()
})
function back() {
  mode.value = 'list'
  current.value = undefined
  initial.value = undefined
  other.value = undefined
  router.replace({ query: { course: courseId.value } }).then(() => load())
}
function show(id: string, version?: number) {
  return run(async () => {
    const data = await paper(id, version)
    if (data.courseId !== courseId.value) return
    current.value = data
    mode.value = 'preview'
    answers.value = false
    await router.replace({ query: { course: courseId.value, paper: id, version: data.version } })
  })
}
function saved(row: Generated) {
  other.value = row.alternate
  show(row.id, row.version)
}
function manual(copy = false) {
  clone.value = copy
  mode.value = 'manual'
}
function rules() {
  const c = current.value
  initial.value = c?.generation
    ? {
        title: c.title,
        minutes: c.minutes,
        rule: c.generation.rule,
        seed: c.generation.seed,
        optimization: c.generation.report.optimization,
      }
    : undefined
  mode.value = 'rules'
}
async function publish() {
  const c = current.value!
  if (
    !(await confirmAction(
      '冻结后可用于考试。再修改会创建新版本，并保留当前试卷。',
      '冻结试卷',
      '确认冻结',
    ))
  )
    return
  await run(async () => {
    await post('/papers/' + c.id + '/publish', { versionId: c.versionId })
    current.value = await paper(c.id, c.version)
  }, '已冻结试卷')
}
</script>
<template>
  <div class="stack">
    <div class="alert error" v-if="failure || loadError || error">
      {{ failure || loadError || error }} <button class="link" @click="load()">重试</button>
    </div>
    <template v-if="mode === 'list'">
      <div class="heading">
        <div>
          <h1>试卷库</h1>
          <p>协作编排试题，冻结版本后可用于考试。</p>
        </div>
        <ScopeSlot>
          <div class="actions ie-scope-bar">
            <select v-model="courseId" aria-label="选择课程">
              <option v-for="c in choices" :key="c.id" :value="c.id">
                {{ c.name }} · {{ c.term || c.code }}
              </option>
            </select>
          </div>
        </ScopeSlot>
      </div>
      <div class="panel empty" v-if="!stock">
        {{ loading || fetching ? '正在载入…' : '请先创建一门课程' }}
      </div>
      <template v-else>
        <div class="grid two">
          <button type="button" class="panel method accent" @click="rules">
            <PhShuffle :size="26" /><span
              ><b>规则组卷</b><small>按题型、难度和知识点生成，也可创建 A / B 卷</small></span
            ><PhPlus />
          </button>
          <button type="button" class="panel method" @click="manual()">
            <PhFileText :size="26" /><span
              ><b>手工组卷</b
              ><small>从 {{ stock.count }} 道已审核题中挑选，自由分区与改分</small></span
            ><PhPlus />
          </button>
        </div>
        <div class="sheet">
          <form class="bar" @submit.prevent="load()">
            <h2>课程试卷 · {{ rows?.total || 0 }}</h2>
            <div class="actions">
              <input v-model.trim="q" type="search" placeholder="搜索试卷名称" /><button
                class="btn"
                :disabled="fetching"
              >
                <PhMagnifyingGlass />查询
              </button>
            </div>
          </form>
          <div class="scroll" v-if="rows?.total">
            <table class="data">
              <thead>
                <tr>
                  <th>试卷名称</th>
                  <th>卷面</th>
                  <th>时长</th>
                  <th>创建时间</th>
                  <th>状态</th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="r in rows.items" :key="r.id">
                  <td>
                    <strong>{{ r.title }}</strong><small>v{{ r.version }}</small>
                  </td>
                  <td>{{ r.questionCount }} 题 · {{ r.total }} 分</td>
                  <td>{{ r.minutes }} 分钟</td>
                  <td>{{ formatTime(r.createdAt) }}</td>
                  <td>
                    <span class="tag" :class="{ neutral: r.state === 'DRAFT' }">{{
                      r.state === 'DRAFT' ? '草稿' : '已冻结'
                    }}</span>
                  </td>
                  <td>
                    <button class="link" :disabled="busy" @click="show(r.id)">查看试卷</button>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div v-else class="empty">{{ fetching ? '加载中…' : '暂无匹配的试卷' }}</div>
          <PagerNav :page="rows" @change="load" />
        </div>
      </template>
    </template>
    <ManualPaper
      v-else-if="mode === 'manual'"
      :source="current"
      :clone="clone"
      :course-id="courseId"
      :banks="banks"
      @back="back"
      @saved="saved"
    />
    <PaperRules
      v-else-if="mode === 'rules' && stock"
      :stock="stock"
      :course-id="courseId"
      :points="points"
      :banks="banks"
      :initial="initial"
      @back="back"
      @saved="saved"
    />
    <template v-else-if="current">
      <div class="bar">
        <button class="link" @click="back"><PhArrowLeft />试卷库</button>
        <div class="actions">
          <button v-if="other" class="btn" @click="show(other.id, other.version)">查看 B 卷</button>
          <button class="btn" @click="manual(true)"><PhCopy />复制</button>
          <button v-if="current.generation" class="btn" @click="rules">复用规则</button>
          <button v-if="current.version === current.latestVersion" class="btn" @click="manual()">
            <PhPencilSimple />修订
          </button>
          <button
            v-if="current.state === 'DRAFT' && current.version === current.latestVersion"
            class="btn primary"
            :disabled="busy"
            @click="publish"
          >
            <PhCheckCircle />冻结试卷
          </button>
        </div>
      </div>
      <div class="grid preview">
        <section class="panel paper">
          <header>
            <h1>{{ current.title }}</h1>
            <p>
              共 {{ current.questionCount }} 道题&emsp;满分 {{ current.total }} 分&emsp;建议
              {{ current.minutes }} 分钟
            </p>
          </header>
          <section v-for="(part, index) in current.sections" :key="index">
            <h2>
              {{ index + 1 }}&emsp;{{ part.title }} <small>{{ part.items.length }} 题</small>
            </h2>
            <div v-for="(item, i) in part.items" :key="item.versionId" class="problem">
              <strong>{{ i + 1 }}.</strong>
              <div class="stack">
                <div v-if="item.archived" class="alert warn">原题已归档</div>
                <QuestionPreview v-if="answers" :item="item" />
                <template v-else>
                  <SafeRich :html="item.stem" /><PrivateImage
                    v-for="id in item.fileIds"
                    :id="id"
                    :key="id"
                  />
                  <div>
                    <p v-for="(o, j) in item.options" :key="o.id">
                      {{ String.fromCharCode(65 + j) }}. {{ o.content }}
                    </p>
                  </div>
                </template>
                <small v-if="answers && item.points !== item.originalPoints" class="muted"
                  >原题 {{ item.originalPoints }} 分，卷面按比例折算至 {{ item.points }} 分</small
                >
              </div>
              <small>{{ item.points }} 分</small>
            </div>
          </section>
        </section>
        <aside class="stack">
          <section class="panel form">
            <div class="bar">
              <h2>预览设置</h2>
              <span class="tag" :class="{ neutral: current.state === 'DRAFT' }">{{
                current.state === 'DRAFT' ? '草稿' : '已冻结'
              }}</span>
            </div>
            <label
              >版本<select
                :value="current.version"
                @change="show(current.id, Number(($event.target as HTMLSelectElement).value))"
              >
                <option v-for="v in current.history" :key="v.id" :value="v.version">
                  v{{ v.version }} · {{ v.state === 'DRAFT' ? '草稿' : '已冻结' }}
                </option>
              </select></label
            >
            <label class="check"
              ><input type="checkbox" v-model="answers" />显示参考答案与解析</label
            >
          </section>
          <section v-if="current.generation" class="panel stack">
            <h2>组卷记录</h2>
            <div v-if="current.generation.report.verification.valid" class="alert">
              <PhCheckCircle /> 已通过独立验卷
            </div>
            <div>候选版本&emsp;{{ current.generation.candidates }} 道</div>
            <div>
              易 / 中 / 难&emsp;{{
                current.generation.report.verification.difficultyCounts.join(' / ')
              }}
              题
            </div>
            <div>
              难度分值&emsp;{{
                current.generation.report.verification.difficultyCents
                  .map((v) => v / 100)
                  .join(' / ')
              }}
              分
            </div>
            <div v-if="current.generation.report.comparison">
              两卷重复率&emsp;{{ (current.generation.report.comparison.overlap * 100).toFixed(1) }}%
            </div>
            <small>种子&emsp;{{ current.generation.seed }}</small>
            <small
              >{{ current.generation.algorithm }} · {{ current.generation.report.millis }} ms</small
            >
          </section>
          <PaperQuality
            v-if="current.generation?.report.quality"
            :generation="current.generation"
            :points="points"
          />
        </aside>
      </div>
    </template>
  </div>
</template>
<style scoped>
.method {
  display: grid;
  align-items: center;
  text-align: left;
  color: inherit;
  grid-template-columns: auto 1fr auto;
  gap: 18px;
  transition: box-shadow 0.15s;
}
.method:hover {
  box-shadow: 0 5px 16px #19354913;
}
.method b,
.method small {
  display: block;
}
.method b {
  margin-bottom: 6px;
  font-size: 17px;
}
.accent {
  background: #e4f4ef;
  border-color: #c2e5da;
  color: #005e55;
}
.accent small {
  color: #3a706b;
}
.preview {
  grid-template-columns: minmax(0, 1fr) 300px;
  align-items: start;
}
aside {
  position: sticky;
  top: 85px;
}
.paper {
  padding: clamp(16px, 3vw, 52px);
}
.paper header {
  text-align: center;
  margin-bottom: 32px;
}
.paper header p {
  color: #60758a;
}
.paper h2 {
  background: #eef4f7;
  padding: 12px 16px;
  border-radius: 8px;
  font-size: 16px;
}
.paper h2 small {
  float: right;
}
.problem {
  display: grid;
  grid-template-columns: 26px minmax(0, 1fr) auto;
  align-items: start;
  gap: 10px;
  padding: 22px 0;
}
.problem + .problem {
  border-top: 1px dashed #dce4eb;
}
.problem p {
  margin: 6px 0;
}
@media (max-width: 960px) {
  .preview {
    grid-template-columns: 1fr;
  }
  aside {
    grid-row: 1;
    position: static;
  }
}
</style>
