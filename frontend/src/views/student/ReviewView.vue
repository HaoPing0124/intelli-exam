<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElDialog } from 'element-plus'
import {
  PhArrowClockwise,
  PhArrowRight,
  PhBookOpenText,
  PhCalendarCheck,
} from '@phosphor-icons/vue'
import { get, type Page } from '../../api/client'
import { describeError, formatTime } from '../../api/actions'
import {
  reviewStates,
  wrongPath,
  type Filters,
  type ReviewState,
  type Wrong,
} from '../../api/analysis'
import { kinds } from '../../api/questions'
import PagerNav from '../../components/PagerNav.vue'
import SafeRich from '../../components/SafeRich.vue'
import ReviewQuestion from './ReviewQuestion.vue'

const route = useRoute()
const courseId = ref('')
const pointId = ref('')
const state = ref<ReviewState>('ALL')
const filters = ref<Filters>()
const rows = ref<Page<Wrong>>()
const loading = ref(false)
const filterError = ref('')
const listError = ref('')
const selected = ref('')
const opened = ref(false)
const detailBusy = ref(false)
const coursePoints = computed(() =>
  (filters.value?.points ?? []).filter(
    (point) => !courseId.value || point.courseId === courseId.value,
  ),
)
const total = computed(() => filters.value?.total ?? '—')
let listRequest = 0
let filterRequest = 0

async function loadFilters() {
  const request = ++filterRequest
  filterError.value = ''
  try {
    const response = await get<Filters>(wrongPath + '/filters')
    if (request === filterRequest) filters.value = response
  } catch (e) {
    if (request === filterRequest) filterError.value = describeError(e)
  }
}

async function load(page = 1) {
  const request = ++listRequest
  loading.value = true
  listError.value = ''
  const params = {
    courseId: courseId.value || undefined,
    pointId: pointId.value || undefined,
    state: state.value,
    page,
    size: 12,
  }
  try {
    let response = await get<Page<Wrong>>(wrongPath, params)
    if (request !== listRequest) return
    const last = Math.max(1, Math.ceil(response.total / response.size))
    if (page > last) response = await get<Page<Wrong>>(wrongPath, { ...params, page: last })
    if (request === listRequest) rows.value = response
  } catch (e) {
    if (request === listRequest) {
      rows.value = undefined
      listError.value = describeError(e)
    }
  } finally {
    if (request === listRequest) loading.value = false
  }
}

watch(
  () => route.query.course,
  (course) => {
    courseId.value = typeof course === 'string' && /^\d{1,19}$/.test(course) ? course : ''
    pointId.value = ''
  },
  { immediate: true },
)
watch(
  courseId,
  () => {
    pointId.value = ''
  },
  { flush: 'sync' },
)
watch(
  [courseId, pointId, state],
  () => {
    rows.value = undefined
    void load()
  },
  { immediate: true },
)
void loadFilters()

function refresh() {
  void loadFilters()
  void load(rows.value?.page ?? 1)
}
function show(id: string) {
  selected.value = id
  opened.value = true
}
</script>

<template>
  <div class="stack review-page">
    <header class="bar">
      <div>
        <h1>错题本</h1>
        <p>答案开放后收录失分题，按课程和知识点复习。</p>
      </div>
      <button class="btn" type="button" :disabled="loading" @click="refresh">
        <PhArrowClockwise aria-hidden="true" />刷新错题
      </button>
    </header>

    <dl class="panel overview" aria-label="全部错题统计">
      <div>
        <dt>已收录</dt>
        <dd>{{ total }}</dd>
      </div>
      <div>
        <dt>到期复习</dt>
        <dd>{{ filters?.due ?? '—' }}</dd>
      </div>
      <div>
        <dt>已掌握</dt>
        <dd>{{ filters?.mastered ?? '—' }}</dd>
      </div>
    </dl>

    <section class="panel stack" aria-labelledby="review-filters-heading">
      <div class="bar">
        <div>
          <h2 id="review-filters-heading">筛选错题</h2>
          <p v-if="rows" role="status">共 {{ rows.total }} 题符合条件</p>
        </div>
        <div class="row filters">
          <label class="field">
            课程
            <select v-model="courseId">
              <option value="">全部课程</option>
              <option
                v-if="courseId && !filters?.courses.some((course) => course.courseId === courseId)"
                :value="courseId"
              >
                当前课程
              </option>
              <option
                v-for="course in filters?.courses"
                :key="course.courseId"
                :value="course.courseId"
              >
                {{ course.name }}
              </option>
            </select>
          </label>
          <label class="field">
            知识点
            <select v-model="pointId">
              <option value="">全部知识点</option>
              <option v-for="point in coursePoints" :key="point.pointId" :value="point.pointId">
                {{ point.pointPath }}
              </option>
            </select>
          </label>
          <label class="field">
            复习状态
            <select v-model="state">
              <option v-for="(label, key) in reviewStates" :key="key" :value="key">
                {{ label }}
              </option>
            </select>
          </label>
        </div>
      </div>
      <div v-if="filterError" class="alert warn" role="alert">
        {{ filterError }}
        <button class="link" type="button" @click="loadFilters">重试读取筛选项</button>
      </div>
    </section>

    <div v-if="listError" class="alert error" role="alert">
      {{ listError }} <button class="link" type="button" @click="refresh">重试</button>
    </div>
    <div v-else-if="loading && !rows" class="panel empty" role="status">正在读取错题…</div>
    <div v-else-if="!rows?.total" class="panel empty">
      <PhBookOpenText :size="42" weight="duotone" aria-hidden="true" />
      <h2>
        {{ courseId || pointId || state !== 'ALL' ? '没有符合筛选条件的错题' : '错题本暂无记录' }}
      </h2>
      <p v-if="!courseId && !pointId && state === 'ALL'">
        已公布成绩且答案开放的失分题会自动收录。
      </p>
    </div>
    <template v-else>
      <ul class="grid review-grid" :aria-busy="loading">
        <li v-for="wrong in rows.items" :key="wrong.id" class="panel stack review-card">
          <div class="bar">
            <span class="tag neutral">{{ kinds[wrong.kind] }}</span>
            <span
              class="tag"
              :class="{
                warn: !wrong.mastered && wrong.due,
                neutral: !wrong.mastered && !wrong.due,
              }"
            >
              {{ wrong.mastered ? '已掌握' : wrong.due ? '到期复习' : '待复习' }}
            </span>
          </div>
          <div>
            <SafeRich class="preview" :html="wrong.stem" />
            <p class="source">{{ wrong.courseName }} · {{ wrong.examTitle }}</p>
          </div>
          <div class="card-meta">
            <span
              >原考 {{ wrong.score }} / {{ wrong.points }} 分<span
                v-if="wrong.occurrences && wrong.occurrences > 1"
              >
                · 失分 {{ wrong.occurrences }} 次</span
              ></span
            >
            <span v-if="wrong.dueAt"
              ><PhCalendarCheck aria-hidden="true" />{{ formatTime(wrong.dueAt) }} 复习</span
            >
          </div>
          <button class="btn" type="button" @click="show(wrong.id)">
            查看错题<PhArrowRight aria-hidden="true" />
          </button>
        </li>
      </ul>
      <PagerNav :page="rows" @change="load" />
    </template>

    <ElDialog
      v-model="opened"
      title="错题详情"
      width="min(900px, 96%)"
      top="5vh"
      append-to-body
      destroy-on-close
      :close-on-click-modal="false"
      :close-on-press-escape="!detailBusy"
      :show-close="!detailBusy"
    >
      <ReviewQuestion
        v-if="opened"
        :key="selected"
        :id="selected"
        @updated="refresh"
        @busy="detailBusy = $event"
      />
    </ElDialog>
  </div>
</template>

<style scoped>
.review-page > .bar,
.panel .bar {
  margin: 0;
}
.overview {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  margin: 0;
}
.overview > div {
  padding: 0 clamp(6px, 2vw, 22px);
}
.overview > div + div {
  border-left: 1px solid var(--line);
}
.overview dt {
  color: var(--muted);
  font-size: 13px;
}
.overview dd {
  margin: 3px 0 0;
  color: var(--accent);
  font-size: 25px;
  font-weight: 750;
}
.filters {
  align-items: end;
}
.filters select {
  max-width: min(72vw, 235px);
}
.review-grid {
  list-style: none;
  padding: 0;
  margin: 0;
  grid-template-columns: repeat(auto-fill, minmax(min(298px, 100%), 1fr));
}
.review-card {
  grid-template-rows: auto 1fr auto auto;
  overflow-wrap: anywhere;
}
.review-card .btn {
  justify-self: start;
}
.preview {
  color: var(--ink);
  font-weight: 650;
  max-height: 7.3em;
  overflow: hidden;
}
.source,
.card-meta {
  color: var(--muted);
  font-size: 13px;
}
.source {
  margin-top: 6px;
}
.card-meta {
  display: grid;
  gap: 4px;
}
.card-meta span svg {
  margin-right: 5px;
  vertical-align: text-bottom;
}
.empty svg {
  color: var(--accent);
  margin-bottom: 8px;
}
</style>
