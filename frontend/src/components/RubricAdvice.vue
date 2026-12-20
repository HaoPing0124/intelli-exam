<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { advise, signals, type Advice, type Evidence, type RubricAccess } from '../api/rubric'
import { normalizeError } from '../api/client'
import { scaledCriteria, type ReviewItem } from '../api/grading'

const props = defineProps<{ examId: string; item: ReviewItem; access: RubricAccess }>()
const emit = defineEmits<{ locate: [entry?: Evidence] }>()
const selected = ref<string>()
const hasAnswer = computed(() => !!props.item.freeText?.trim())
const enabled = computed(() => props.access === 'available' && hasAnswer.value)
function locate(entry: Evidence) {
  selected.value = selected.value === entry.id ? undefined : entry.id
  emit('locate', selected.value ? entry : undefined)
}
const busy = ref(false)
const advice = ref<Advice>()
const error = ref('')
const criteria = computed(
  () =>
    new Map(
      scaledCriteria(props.item.rubric, props.item.originalPoints, props.item.points).map((c) => [
        c.id,
        c,
      ]),
    ),
)
let generation = 0
watch(
  () => [props.examId, props.item.itemId, props.item.version, props.access],
  () => {
    generation++
    advice.value = undefined
    error.value = ''
    busy.value = false
    selected.value = undefined
    emit('locate')
  },
)
async function load() {
  if (busy.value || !enabled.value || advice.value?.status === 'REVIEW') return
  const loading = ++generation
  busy.value = true
  error.value = ''
  try {
    const response = await advise(props.examId, props.item.itemId, props.item.version)
    if (generation === loading) advice.value = response
  } catch (e) {
    if (generation === loading) error.value = normalizeError(e).message + '。请继续人工评分。'
  } finally {
    if (generation === loading) busy.value = false
  }
}
</script>
<template>
  <section class="panel stack rubric" aria-label="AI 辅助阅卷" :aria-busy="busy">
    <div class="bar">
      <h2>AI 辅助阅卷</h2>
      <button
        v-if="enabled && (!advice || advice.signal === 'IN_PROGRESS')"
        type="button"
        class="btn"
        :disabled="busy"
        @click="load"
      >
        {{ busy ? '核对证据中…' : '查看分项建议' }}
      </button>
    </div>
    <small class="muted"
      >仅在你点击后分析本题脱敏作答。建议不会写入成绩，请独立核对并手动签认。</small
    >
    <p v-if="!hasAnswer" class="muted">{{ signals.EMPTY }}</p>
    <p v-else-if="access === 'checking'" role="status" class="muted">
      正在检查模型配置，可直接人工评分。
    </p>
    <p v-else-if="access !== 'available'" class="muted" role="status">
      {{ access === 'offline' ? signals.NOT_CONFIGURED : signals.UNAVAILABLE }}
    </p>
    <p v-else-if="error" class="alert warn" role="alert">{{ error }}</p>
    <template v-else-if="advice">
      <p v-if="signals[advice.signal]" class="alert warn" role="status">
        {{ signals[advice.signal] }}
      </p>
      <template v-if="advice.status === 'REVIEW'">
        <div class="bar">
          <strong>建议合计 {{ advice.total }} / {{ item.points }} 分</strong>
          <small class="muted"
            >题目版本 {{ advice.questionVersionId }} · 评分表
            {{ advice.rubricVersion.slice(0, 8) }}</small
          >
        </div>
        <article v-for="entry in advice.items" :key="entry.id">
          <div class="bar">
            <strong>{{ criteria.get(entry.id)?.label }}</strong>
            <span class="tag" :class="{ warn: entry.review || !entry.hit }">
              {{ entry.hit ? '命中' : '未命中' }} · {{ entry.score }} /
              {{ criteria.get(entry.id)?.points }} 分
              {{ entry.deduction ? ' · 已扣 ' + entry.deduction + ' 分' : '' }}
              {{ entry.review ? ' · 需复核' : '' }}
            </span>
          </div>
          <blockquote v-if="entry.start !== null && entry.end !== null">
            <div class="bar">
              <small>原文位置 {{ entry.start + 1 }} 至 {{ entry.end }}</small>
              <button
                class="link"
                type="button"
                :aria-pressed="selected === entry.id"
                @click="locate(entry)"
              >
                {{ selected === entry.id ? '取消高亮' : '定位原文' }}
              </button>
            </div>
            <p>{{ entry.quote }}</p>
          </blockquote>
          <p v-else class="muted">未找到对应原文</p>
          <p>依据 · {{ entry.reason }}</p>
          <p>建议 · {{ entry.suggestion }}</p>
        </article>
      </template>
    </template>
  </section>
</template>
<style scoped>
.rubric {
  font-size: 14px;
  overflow-wrap: anywhere;
  gap: 12px;
}
.bar {
  margin: 0;
}
article {
  display: grid;
  gap: 8px;
  border-top: 1px solid var(--line);
  padding-top: 12px;
}
blockquote p {
  margin-top: 6px;
  line-height: 1.75;
}
blockquote button {
  font-size: 13px;
}
blockquote {
  background: #edf6f5;
  border-left: 3px solid #267966;
  padding: 10px 14px;
  margin: 0;
  white-space: pre-wrap;
}
</style>
