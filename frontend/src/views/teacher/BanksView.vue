<script setup lang="ts">
import ScopeSlot from '../../components/ScopeSlot.vue'
import { ref, watch, computed } from 'vue'
import { useRoute } from 'vue-router'
import { ElDrawer, ElDialog } from 'element-plus'
import { PhPlus, PhDownloadSimple, PhUploadSimple, PhMagnifyingGlass } from '@phosphor-icons/vue'
import { type Point, type Bank, useCourses, outline } from '../../api/courses'
import {
  type Question,
  type QuestionRow,
  findQuestion,
  download,
  kinds,
  levels,
  reviews,
} from '../../api/questions'
import { get, post, type Page } from '../../api/client'
import { useAction, promptText, confirmAction, describeError } from '../../api/actions'
import QuestionEditor from '../../components/QuestionEditor.vue'
import QuestionPreview from '../../components/QuestionPreview.vue'
import ImportDialog from '../../components/ImportDialog.vue'
import PagerNav from '../../components/PagerNav.vue'
import SafeRich from '../../components/SafeRich.vue'
const route = useRoute()
const { choices, courseId, loading, failure, refresh } = useCourses(
  String(route.query.course || ''),
)
const banks = ref<Bank[]>([]),
  points = ref<Point[]>([]),
  bank = ref(''),
  list = ref<Page<QuestionRow>>()
const filter = ref({ q: '', kind: '', status: '', difficulty: '', pointId: '' })
const tree = computed(() => outline(points.value))
const form = ref<InstanceType<typeof QuestionEditor>>(),
  importer = ref<InstanceType<typeof ImportDialog>>()
const selected = ref<Question>(),
  opened = ref(false),
  history = ref<{ id: string; version: number }[]>([])
const { run, busy, error } = useAction()
const fetching = ref(false),
  fetchError = ref('')
let generation = 0
async function query(page = 1) {
  if (!bank.value) return
  const n = ++generation
  fetching.value = true
  fetchError.value = ''
  try {
    const result = await get<Page<QuestionRow>>('/questions', {
      bankId: bank.value,
      ...filter.value,
      pointId: filter.value.pointId || undefined,
      page,
    })
    if (n === generation) list.value = result
  } catch (e) {
    if (n === generation) fetchError.value = describeError(e)
  } finally {
    if (n === generation) fetching.value = false
  }
}
async function load(prefer = '') {
  const id = courseId.value
  generation++
  bank.value = ''
  list.value = undefined
  filter.value.pointId = ''
  banks.value = []
  points.value = []
  if (!id) return
  try {
    const params = { courseId: id }
    const [b, p] = await Promise.all([
      get<Bank[]>('/question-banks', params),
      get<Point[]>('/knowledge-points', params),
    ])
    if (id !== courseId.value) return
    banks.value = b
    points.value = p
    bank.value = b.find((x) => x.id === (prefer || route.query.bank))?.id || b[0]?.id || ''
    await query()
  } catch (e) {
    fetchError.value = describeError(e)
  }
}
watch(courseId, () => load())
async function createBank() {
  const name = await promptText('创建题库', '请输入题库名称')
  if (name)
    await run(async () => {
      const b = await post<Bank>('/question-banks', { name, courseId: courseId.value })
      await load(b.id)
    })
}
function detail(id: string, version?: number) {
  return run(async () => {
    selected.value = await findQuestion(id, version)
    history.value = await get('/questions/' + id + '/versions')
    opened.value = true
  })
}
async function review(approve: boolean) {
  const q = selected.value!
  const note = approve ? '' : await promptText('退回题目', '填写退回原因')
  if (note === null) return
  await run(
    async () => {
      await post('/questions/' + q.id + '/review', { versionId: q.versionId, approve, note })
      opened.value = false
      await query(list.value?.page)
    },
    approve ? '审核通过' : '已退回',
  )
}
async function archive(q: QuestionRow) {
  if (await confirmAction('归档后不能再用于新试卷，历史卷不受影响。', '归档题目'))
    await run(async () => {
      await post('/questions/' + q.id + '/archive')
      await query()
    })
}
type Range = { firstId: string; lastId: string; firstRow: number; lastRow: number }
const ranges = ref<Range[]>([]),
  exporting = ref(false)
function saveRange(r: Range) {
  const after = BigInt(r.firstId) - 1n
  return download(
    '/questions/export?bankId=' +
      bank.value +
      '&after=' +
      after +
      '&through=' +
      r.lastId +
      '&expected=' +
      (r.lastRow - r.firstRow + 1),
    '题库_' + r.firstRow + '-' + r.lastRow + '.xlsx',
  )
}
function plan() {
  return run(async () => {
    ranges.value = await get<Range[]>('/questions/export-plan', { bankId: bank.value })
    if (ranges.value.length === 1) await saveRange(ranges.value[0]!)
    else exporting.value = true
  })
}
function edit() {
  opened.value = false
  form.value?.show(selected.value)
}
</script>
<template>
  <div class="stack">
    <div class="heading" style="margin-bottom: 0">
      <div>
        <h1>课程题库</h1>
        <p>只允许已审核版本进入组卷范围</p>
      </div>
      <ScopeSlot>
        <div class="actions ie-scope-bar">
          <select aria-label="选择课程" v-model="courseId">
            <option v-for="c in choices" :key="c.id" :value="c.id">
              {{ c.name }} · {{ c.term || c.code }}
            </option>
          </select>
          <button class="btn" :disabled="!courseId" @click="createBank"><PhPlus />创建题库</button>
        </div>
      </ScopeSlot>
    </div>
    <div v-if="failure || fetchError || error" class="alert error">
      {{ failure || fetchError || error }}
      <button class="link" @click="failure ? refresh() : load()">重试</button>
    </div>
    <div v-if="!courseId || !bank" class="panel empty">
      {{
        loading ? '正在加载…' : !courseId ? '请先创建课程' : '为当前课程创建题库后即可录入题目。'
      }}
    </div>
    <template v-else>
      <div class="bar" style="margin: 0">
        <div class="segment">
          <button
            v-for="b in banks"
            :key="b.id"
            :class="{ chosen: b.id === bank }"
            @click="
              () => {
                bank = b.id
                query()
              }
            "
          >
            {{ b.name }}
          </button>
        </div>
        <div class="actions">
          <button class="btn" @click="importer?.show()"><PhUploadSimple />导入</button>
          <button class="btn" :disabled="busy" @click="plan"><PhDownloadSimple />导出</button>
          <button class="btn primary" @click="form?.show()"><PhPlus />新建题目</button>
        </div>
      </div>
      <section class="sheet">
        <form class="bar" @submit.prevent="query()">
          <div class="actions">
            <input
              type="search"
              v-model.trim="filter.q"
              placeholder="题干或外部题号"
              aria-label="搜索题目"
            />
            <select
              v-for="(items, k) in { kind: kinds, difficulty: levels, status: reviews }"
              :key="k"
              v-model="filter[k]"
              :aria-label="k"
              @change="query()"
            >
              <option value="">
                {{ { kind: '全部题型', difficulty: '全部难度', status: '全部状态' }[k] }}
              </option>
              <option v-for="(label, key) in items" :key="key" :value="key">{{ label }}</option>
            </select>
            <select v-model="filter.pointId" aria-label="知识点" @change="query()">
              <option value="">全部知识点</option>
              <option v-for="p in tree" :key="p.id" :value="p.id">{{ p.path }}</option>
            </select>
            <button class="btn" :disabled="fetching"><PhMagnifyingGlass />查询</button>
          </div>
          <small class="muted">共 {{ list?.total || 0 }} 题</small>
        </form>
        <div class="scroll">
          <table class="data">
            <thead>
              <tr>
                <th>题目</th>
                <th>题型</th>
                <th>难度</th>
                <th>分值</th>
                <th>审核</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="q in list?.items" :key="q.id">
                <td style="min-width: 240px">
                  <div class="clamp"><SafeRich :html="q.stem" /></div>
                  <small
                    >{{ q.externalNo || '#' + q.id }} · v{{ q.version }} · 选用
                    {{ q.exposure }} 次</small
                  >
                </td>
                <td>{{ kinds[q.kind] }}</td>
                <td>{{ levels[q.difficulty] }}</td>
                <td>{{ q.points }}</td>
                <td>
                  <span
                    class="tag"
                    :class="{
                      warn: q.reviewStatus === 'PENDING',
                      bad: q.reviewStatus === 'REJECTED',
                    }"
                    >{{ reviews[q.reviewStatus] }}</span
                  >
                </td>
                <td>
                  <div class="actions">
                    <button class="link" @click="detail(q.id)">详情与审核</button
                    ><button class="link danger" @click="archive(q)">归档</button>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="empty" v-if="!list?.total">
          {{ fetching ? '加载题目中…' : '没有匹配的题目，可新建题目或导入文件。' }}
        </div>
        <PagerNav :page="list" @change="query" />
      </section>
      <QuestionEditor
        :bank-id="bank"
        :course-id="courseId"
        :points="points"
        ref="form"
        @saved="query()"
      />
      <ImportDialog :bank-id="bank" ref="importer" @saved="query()" />
    </template>
    <ElDialog v-model="exporting" title="分批导出题库" width="min(500px,94%)">
      <p class="muted">每份工作簿最多包含 1,000 题，按原题编号升序排列。</p>
      <div class="stack">
        <p class="alert error" v-if="error">{{ error }}</p>
        <button
          v-for="r in ranges"
          :key="r.firstId"
          class="btn"
          :disabled="busy"
          @click="run(() => saveRange(r))"
        >
          <PhDownloadSimple />第 {{ r.firstRow }} 至 {{ r.lastRow }} 题
        </button>
        <div v-if="!ranges.length" class="empty">题库中还没有题目</div>
      </div>
    </ElDialog>
    <ElDrawer v-model="opened" title="题目详情与版本" size="min(680px,100%)">
      <div v-if="selected" class="stack">
        <div class="bar">
          <div class="segment">
            <button
              v-for="v in history"
              :key="v.id"
              :class="{ chosen: v.version === selected.version }"
              @click="detail(selected.id, v.version)"
            >
              v{{ v.version }}
            </button>
          </div>
          <span class="tag">{{ reviews[selected.reviewStatus] }}</span>
        </div>
        <div class="row">
          <small v-for="tag in selected.tags" :key="tag.pointId" class="tag neutral">{{
            tag.pointPath
          }}</small>
        </div>
        <QuestionPreview :item="selected" />
        <p v-if="selected.reviewNote" class="alert warn">{{ selected.reviewNote }}</p>
        <div v-if="selected.versionId === history[0]?.id" class="actions">
          <button class="btn" @click="edit">编辑新版本</button>
          <template v-if="selected.reviewStatus === 'PENDING'"
            ><button class="btn" :disabled="busy" @click="review(false)">退回</button
            ><button class="btn primary" :disabled="busy" @click="review(true)">
              审核通过
            </button></template
          >
        </div>
      </div></ElDrawer
    >
  </div>
</template>
<style scoped>
.clamp {
  max-height: 58px;
  overflow: hidden;
}
.actions select {
  max-width: 185px !important;
}
</style>
