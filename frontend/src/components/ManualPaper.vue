<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import Sortable from 'sortablejs'
import {
  PhPlus,
  PhDotsSixVertical,
  PhArrowUp,
  PhArrowDown,
  PhTrash,
  PhMagnifyingGlass,
  PhCheck,
} from '@phosphor-icons/vue'
import type { Bank } from '../api/courses'
import { type QuestionRow, kinds, levels } from '../api/questions'
import {
  type Generated,
  type PaperDetail,
  type PaperDraft,
  type PaperSection,
  toManual,
} from '../api/papers'
import { post, put, get, type Page } from '../api/client'
import { confirmAction, useAction, describeError } from '../api/actions'
import PagerNav from './PagerNav.vue'
import SafeRich from './SafeRich.vue'
const props = defineProps<{
  courseId: string
  banks: Bank[]
  source?: PaperDetail
  clone?: boolean
}>()
const emit = defineEmits<{ saved: [row: Generated]; back: [] }>()
const { run, busy, error } = useAction()
const initial = props.source
const editing = !!initial && !props.clone
const draft = ref<PaperDraft>({
  courseId: props.courseId,
  title: initial ? initial.title + (props.clone ? ' 副本' : '') : '',
  minutes: initial?.minutes || 90,
  sourceVersionId: initial?.versionId,
  expectedVersion: editing ? initial?.latestVersion : undefined,
  sections: initial
    ? JSON.parse(JSON.stringify(initial.sections))
    : [{ title: '第一部分', items: [] }],
})
const selected = ref(0),
  bank = ref(props.banks[0]?.id || ''),
  keyword = ref(''),
  kind = ref(''),
  questions = ref<Page<QuestionRow>>()
const active = computed(() => draft.value.sections[selected.value])
const preview = computed(() => toManual(draft.value))
const included = computed(
  () => new Set(draft.value.sections.flatMap((s) => s.items.map((i) => i.questionId))),
)
const fetchError = ref(''),
  fetching = ref(false)
let generation = 0
async function search(page = 1) {
  if (!bank.value) return
  const key = ++generation
  fetching.value = true
  fetchError.value = ''
  try {
    const rows = await get<Page<QuestionRow>>('/questions', {
      page,
      size: 8,
      bankId: bank.value,
      kind: kind.value,
      q: keyword.value,
      status: 'APPROVED',
    })
    if (key === generation) questions.value = rows
  } catch (e) {
    if (key === generation) fetchError.value = describeError(e)
  } finally {
    if (key === generation) fetching.value = false
  }
}
watch([bank, kind], () => search(), { immediate: true })
function add(q: QuestionRow) {
  if (included.value.has(q.id)) return
  active.value.items.push({ ...q, questionId: q.id })
}
function selectNew() {
  selected.value =
    draft.value.sections.push({
      title: '第 ' + (draft.value.sections.length + 1) + ' 部分',
      items: [],
    }) - 1
}
async function removeSection() {
  if (
    active.value.items.length &&
    !(await confirmAction('将从试卷移除当前分区及其中题目，确定继续？'))
  )
    return
  draft.value.sections.splice(selected.value, 1)
  selected.value = Math.min(selected.value, draft.value.sections.length - 1)
}
function swap<T>(array: T[], from: number, to: number) {
  if (from === to || to < 0 || to >= array.length) return
  array.splice(to, 0, array.splice(from, 1)[0])
}
function moveSection(offset: number) {
  const i = selected.value
  swap(draft.value.sections, i, i + offset)
  selected.value = i + offset
}
function moveTo(event: Event, i: number) {
  const to = Number((event.target as HTMLSelectElement).value)
  if (to !== selected.value) draft.value.sections[to].items.push(active.value.items.splice(i, 1)[0])
}
const container = ref<HTMLElement>()
let sortable: Sortable | undefined
watch(container, (element) => {
  sortable?.destroy()
  if (!element) return
  sortable = Sortable.create(element, {
    handle: '.grip',
    animation: 150,
    onEnd(e) {
      if (e.oldIndex === undefined || e.newIndex === undefined || e.oldIndex === e.newIndex) return
      // 先恢复 DOM 顺序，再修改数组，由 Vue 一次性重排并保持各题输入值。
      const list = e.from
      list.removeChild(e.item)
      list.insertBefore(e.item, list.children[e.oldIndex] || null)
      swap(active.value.items, e.oldIndex, e.newIndex)
    },
  })
})
onBeforeUnmount(() => sortable?.destroy())
async function save() {
  const empty = draft.value.sections.findIndex(
    (s: PaperSection) => !s.items.length || !s.title.trim(),
  )
  if (empty >= 0) {
    selected.value = empty
    await nextTick()
    error.value = '请为各分区设置标题并加入至少一道题'
    return
  }
  return run(async () => {
    const result = editing
      ? await put<Generated>('/papers/' + initial!.id, preview.value)
      : await post<Generated>('/papers', preview.value)
    emit('saved', result)
  }, '试卷草稿已保存')
}
async function back() {
  if (await confirmAction('退出后会丢失未保存的调整，确定退出？')) emit('back')
}
</script>
<template>
  <div class="stack">
    <div class="bar">
      <div>
        <h1>{{ editing ? '修订试卷' : clone ? '复制试卷' : '手工组卷' }}</h1>
        <p>从已审核题目中选题，按分区设置顺序和卷面分。</p>
      </div>
      <div class="row">
        <button class="btn" @click="back">取消</button
        ><button
          type="submit"
          form="compose"
          class="btn primary"
          :disabled="busy || !included.size"
        >
          保存并预览
        </button>
      </div>
    </div>
    <div class="grid compose">
      <section class="panel stack bank">
        <div class="bar">
          <h2>可选题目</h2>
          <small>{{ questions?.total || 0 }} 题</small>
        </div>
        <form class="form" @submit.prevent="search()">
          <div class="grid two">
            <select v-model="bank" aria-label="题库">
              <option v-for="b in banks" :key="b.id" :value="b.id">{{ b.name }}</option>
            </select>
            <select v-model="kind" aria-label="题型">
              <option value="">全部题型</option>
              <option v-for="(v, k) in kinds" :key="k" :value="k">{{ v }}</option>
            </select>
          </div>
          <div class="search">
            <input v-model.trim="keyword" type="search" placeholder="题干或外部题号" /><button
              class="btn"
              :disabled="fetching"
              aria-label="查询"
            >
              <PhMagnifyingGlass />
            </button>
          </div>
        </form>
        <div v-if="fetchError" class="alert error">{{ fetchError }}</div>
        <div v-else-if="!questions?.items.length" class="empty">
          {{ fetching ? '加载中…' : '没有匹配的已审核题目' }}
        </div>
        <div v-else class="pick-list">
          <article v-for="q in questions.items" :key="q.id">
            <div class="bar">
              <small>{{ kinds[q.kind] }} · {{ levels[q.difficulty] }} · {{ q.points }} 分</small>
              <button class="link" :disabled="included.has(q.id)" @click="add(q)">
                <template v-if="included.has(q.id)"><PhCheck />已选</template
                ><template v-else><PhPlus />加入</template>
              </button>
            </div>
            <SafeRich :html="q.stem" />
          </article>
        </div>
        <PagerNav :page="questions" @change="search" />
      </section>
      <form class="panel form" id="compose" @submit.prevent="save">
        <div class="bar">
          <h2>卷面结构</h2>
          <strong>{{ included.size }} 题 · {{ preview.total }} 分</strong>
        </div>
        <div class="grid meta">
          <label>试卷名称<input v-model.trim="draft.title" required maxlength="160" /></label
          ><label
            >时长（分钟）<input
              type="number"
              v-model.number="draft.minutes"
              min="1"
              max="1440"
              required
          /></label>
        </div>
        <div class="row">
          <div class="segment">
            <button
              type="button"
              v-for="(s, i) in draft.sections"
              :key="i"
              :class="{ chosen: selected === i }"
              @click="selected = i"
            >
              {{ s.title || '未命名' }}（{{ s.items.length }}）
            </button>
          </div>
          <button type="button" class="link" @click="selectNew"><PhPlus />分区</button>
        </div>
        <div class="section-title">
          <input v-model="active.title" aria-label="分区标题" maxlength="160" required />
          <button
            class="icon"
            type="button"
            aria-label="分区前移"
            :disabled="selected === 0"
            @click="moveSection(-1)"
          >
            <PhArrowUp />
          </button>
          <button
            class="icon"
            type="button"
            aria-label="分区后移"
            :disabled="selected === draft.sections.length - 1"
            @click="moveSection(1)"
          >
            <PhArrowDown />
          </button>
          <button
            class="icon"
            type="button"
            aria-label="删除分区"
            :disabled="draft.sections.length === 1"
            @click="removeSection"
          >
            <PhTrash />
          </button>
        </div>
        <div ref="container" class="stack">
          <article v-for="(item, i) in active.items" :key="item.versionId" class="item">
            <div class="bar">
              <div class="row">
                <PhDotsSixVertical class="grip" :size="22" /><strong>{{ i + 1 }}.</strong
                >{{ kinds[item.kind] }} · v{{ item.version }}
              </div>
              <div class="row">
                <input
                  required
                  type="number"
                  min=".01"
                  step=".01"
                  max="10000"
                  :aria-label="'第' + (i + 1) + '题分值'"
                  v-model.number="item.points"
                />分
              </div>
            </div>
            <SafeRich :html="item.stem" />
            <div class="actions">
              <select
                v-if="draft.sections.length > 1"
                :value="selected"
                :aria-label="'移到分区' + (i + 1)"
                @change="moveTo($event, i)"
              >
                <option v-for="(s, j) in draft.sections" :key="j" :value="j">{{ s.title }}</option>
              </select>
              <button
                type="button"
                class="icon"
                aria-label="上移题目"
                :disabled="!i"
                @click="swap(active.items, i, i - 1)"
              >
                <PhArrowUp />
              </button>
              <button
                type="button"
                class="icon"
                aria-label="下移题目"
                :disabled="i === active.items.length - 1"
                @click="swap(active.items, i, i + 1)"
              >
                <PhArrowDown />
              </button>
              <button
                type="button"
                class="icon"
                aria-label="移出试卷"
                @click="active.items.splice(i, 1)"
              >
                <PhTrash />
              </button>
            </div>
          </article>
        </div>
        <div class="drop empty" v-if="!active.items.length">选择题目加入当前分区</div>
        <div class="alert error" v-if="error">{{ error }}</div>
      </form>
    </div>
  </div>
</template>
<style scoped>
.compose {
  grid-template-columns: minmax(310px, 0.8fr) minmax(0, 1.35fr);
  align-items: start;
}
.bank {
  position: sticky;
  top: 80px;
  max-height: calc(100dvh - 104px);
  display: flex;
  flex-direction: column;
}
.pick-list {
  overflow: auto;
  padding-right: 6px;
}
.pick-list article {
  padding: 16px 2px;
  border-bottom: 1px solid #dae5eb;
}
.pick-list article .bar {
  margin-bottom: 6px;
}
.search,
.section-title,
.meta {
  display: grid;
  gap: 10px;
  align-items: center;
  grid-template-columns: minmax(0, 1fr) auto;
}
.section-title {
  grid-template-columns: minmax(0, 1fr) repeat(3, auto);
}
.meta {
  grid-template-columns: minmax(0, 1fr) 125px;
}
.item,
.drop {
  border: 1px solid #dce6ee;
  border-radius: 12px;
  padding: 16px;
  overflow-wrap: anywhere;
}
.drop {
  border-style: dashed;
  padding: 70px 16px;
}
.item .actions {
  margin-top: 10px;
  justify-content: flex-end;
}
.item input {
  max-width: 86px;
}
.item select {
  max-width: 155px;
}
.grip {
  cursor: grab;
  touch-action: none;
}
@media (max-width: 950px) {
  .compose {
    grid-template-columns: 1fr;
  }
  .bank {
    position: static;
    max-height: 500px;
  }
}
</style>
