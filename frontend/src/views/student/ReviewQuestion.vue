<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { PhArrowBendDownRight, PhFloppyDisk } from '@phosphor-icons/vue'
import { get, normalizeError, post, put } from '../../api/client'
import { describeError, formatTime } from '../../api/actions'
import { optionLabel } from '../../api/grading'
import { levels, kinds } from '../../api/questions'
import {
  wrongPath,
  selectedLabels,
  type Feedback,
  type Practice,
  type PracticeAnswer,
  type RecordInfo,
  type Wrong,
  type WrongDetail,
} from '../../api/analysis'
import PrivateImage from '../../components/PrivateImage.vue'
import SafeRich from '../../components/SafeRich.vue'

const props = defineProps<{ id: string }>()
const emit = defineEmits<{ updated: []; busy: [busy: boolean] }>()
const item = ref<WrongDetail>()
const loading = ref(false)
const active = ref<'note' | 'practice' | 'rate' | 'feedback' | 'variant'>()
const error = ref('')
const notice = ref('')
const needsRefresh = ref(false)
const note = ref('')
const mastered = ref(false)
const editBase = ref({ note: '', mastered: false, version: 0 })
const noteChanged = computed(() => note.value !== editBase.value.note)
const masteredChanged = computed(() => mastered.value !== editBase.value.mastered)
const dirty = computed(() => noteChanged.value || masteredChanged.value)
const feedback = ref<Feedback>()
const practicing = ref(false)
const selected = ref<string[]>([])
const single = ref('')
const freeText = ref('')
const pending = ref<PracticeAnswer>()
const result = ref<RecordInfo>()
const rateTarget = ref<RecordInfo>()
const submittedAnswer = ref<{ id: string; text: string }>()
const score = ref<number | string>('')
const practiceHeading = ref<HTMLElement>()
const ratingInput = ref<HTMLInputElement>()
const practiceText = computed(() => item.value?.kind === 'SHORT' || item.value?.kind === 'FILL')
const allowed = computed(() =>
  practiceText.value
    ? Boolean(freeText.value.trim())
    : item.value?.kind === 'MULTIPLE'
      ? selected.value.length > 0
      : Boolean(single.value),
)
const validRating = computed(
  () =>
    score.value !== '' &&
    Number.isFinite(Number(score.value)) &&
    Number(score.value) >= 0 &&
    Number(score.value) <= (rateTarget.value?.points ?? 0),
)
const locked = computed(() => Boolean(active.value || loading.value || needsRefresh.value))
const estimatedIntervals = [1, 1, 3, 7, 15]
watch(
  active,
  (action) => emit('busy', Boolean(action && action !== 'feedback' && action !== 'variant')),
  { flush: 'sync' },
)

function setEditBase(progress: Wrong) {
  editBase.value = {
    note: progress.note ?? '',
    mastered: Boolean(progress.mastered),
    version: progress.version,
  }
}
function restoreEdit() {
  note.value = editBase.value.note
  mastered.value = editBase.value.mastered
}
function resetPractice() {
  practicing.value = false
  selected.value = []
  single.value = ''
  freeText.value = ''
  pending.value = undefined
  result.value = undefined
  rateTarget.value = undefined
  submittedAnswer.value = undefined
  score.value = ''
  feedback.value = undefined
}
function applyDetail(detail: WrongDetail, keepDraft = false) {
  const noteDraft = keepDraft && noteChanged.value ? note.value : undefined
  const masteryDraft = keepDraft && masteredChanged.value ? mastered.value : undefined
  item.value = detail
  setEditBase(detail)
  note.value = noteDraft ?? editBase.value.note
  mastered.value = masteryDraft ?? editBase.value.mastered
  needsRefresh.value = false
}
function applyProgress(progress: Wrong, record?: RecordInfo) {
  if (!item.value) return
  const history = record
    ? [record, ...item.value.history.filter((entry) => entry.id !== record.id)].slice(0, 10)
    : item.value.history
  item.value = { ...item.value, ...progress, history }
  if (!dirty.value) {
    setEditBase(progress)
    restoreEdit()
  }
  emit('updated')
}

async function reload(id = item.value?.id ?? props.id, keepDraft = false) {
  loading.value = true
  error.value = ''
  notice.value = ''
  feedback.value = undefined
  try {
    const detail = await get<WrongDetail>(wrongPath + '/' + id)
    if (!keepDraft) resetPractice()
    applyDetail(detail, keepDraft)
  } catch (e) {
    error.value = describeError(e)
    needsRefresh.value = true
    const code = normalizeError(e).code
    if (code === 'NOT_FOUND' || code === 'FORBIDDEN') {
      item.value = undefined
      resetPractice()
      emit('updated')
    }
  } finally {
    loading.value = false
  }
}
void reload(props.id)

async function handleError(e: unknown) {
  const code = normalizeError(e).code
  const message = describeError(e)
  if (code === 'CONFLICT' || code === 'NOT_FOUND' || code === 'FORBIDDEN') {
    await reload(undefined, true)
    if (!error.value) {
      error.value = message
      notice.value = dirty.value
        ? '已读取最新进度，并保留你的修改。请核对后再保存。'
        : '已读取最新进度。'
    }
  } else {
    error.value = message
  }
}

async function saveNote() {
  if (!item.value || locked.value || !dirty.value || pending.value) return
  active.value = 'note'
  error.value = ''
  notice.value = ''
  try {
    const progress = await put<Wrong>(wrongPath + '/' + item.value.id, {
      version: editBase.value.version,
      note: note.value,
      mastered: mastered.value,
    })
    setEditBase(progress)
    restoreEdit()
    applyProgress(progress)
    notice.value = '笔记与掌握状态已保存。'
  } catch (e) {
    await handleError(e)
  } finally {
    active.value = undefined
  }
}

async function showFeedback() {
  if (!item.value || locked.value || pending.value) return
  if (feedback.value) {
    feedback.value = undefined
    return
  }
  active.value = 'feedback'
  error.value = ''
  try {
    feedback.value = await get<Feedback>(wrongPath + '/' + item.value.id + '/explanation')
  } catch (e) {
    await handleError(e)
  } finally {
    active.value = undefined
  }
}

async function startPractice() {
  resetPractice()
  error.value = ''
  notice.value = ''
  practicing.value = true
  await nextTick()
  practiceHeading.value?.focus()
}
async function submitPractice() {
  if (!item.value || locked.value || (!pending.value && !allowed.value)) return
  const current = item.value
  const answer = pending.value ?? {
    itemId: current.itemId,
    resultsVersion: current.resultsVersion,
    requestKey: crypto.randomUUID(),
    selectedOptionIds:
      current.kind === 'MULTIPLE' ? selected.value.slice() : single.value ? [single.value] : [],
    freeText: practiceText.value ? freeText.value : '',
  }
  pending.value = answer
  active.value = 'practice'
  error.value = ''
  notice.value = ''
  try {
    const response = await post<Practice>(wrongPath + '/' + current.id + '/practice', answer)
    pending.value = undefined
    practicing.value = false
    feedback.value = response.feedback
    result.value = response
    submittedAnswer.value = { id: response.id, text: answer.freeText }
    applyProgress(response.progress, response)
    if (response.score === null) void startRating(response)
  } catch (e) {
    const code = normalizeError(e).code
    if (code !== 'NETWORK' && code !== 'TIMEOUT' && code !== 'INTERNAL_ERROR')
      pending.value = undefined
    await handleError(e)
    if (pending.value) notice.value = '提交结果尚未确认。请重试本次提交以核对重练记录。'
  } finally {
    active.value = undefined
  }
}

async function startRating(record: RecordInfo) {
  rateTarget.value = record
  score.value = ''
  await nextTick()
  ratingInput.value?.focus()
}

async function submitRating() {
  if (!item.value || !rateTarget.value || !validRating.value || locked.value || pending.value)
    return
  active.value = 'rate'
  error.value = ''
  notice.value = ''
  try {
    const response = await post<Practice>(
      wrongPath + '/' + item.value.id + '/practice/' + rateTarget.value.id + '/rate',
      { score: Number(score.value) },
    )
    result.value = response
    feedback.value = response.feedback
    rateTarget.value = undefined
    applyProgress(response.progress, response)
    notice.value = '自评分已保存。'
  } catch (e) {
    await handleError(e)
  } finally {
    active.value = undefined
  }
}

async function variant() {
  if (!item.value || locked.value || pending.value || dirty.value) return
  active.value = 'variant'
  error.value = ''
  notice.value = ''
  try {
    const response = await get<WrongDetail>(wrongPath + '/' + item.value.id + '/variant')
    resetPractice()
    applyDetail(response)
    notice.value = '已切换到同题型、同知识点的错题。'
  } catch (e) {
    if (normalizeError(e).code === 'NO_VARIANT') notice.value = describeError(e)
    else await handleError(e)
  } finally {
    active.value = undefined
  }
}
</script>

<template>
  <div class="stack question-detail">
    <p v-if="loading" class="muted" role="status">正在读取题目与复习进度…</p>
    <div v-if="error" class="alert error" role="alert">
      {{ error }}
      <button
        v-if="needsRefresh || !item"
        type="button"
        class="link"
        @click="reload(undefined, Boolean(item))"
      >
        重新读取
      </button>
    </div>
    <p v-if="notice" class="alert" role="status">{{ notice }}</p>
    <template v-if="item">
      <section class="question">
        <div class="bar">
          <div class="row">
            <span class="tag neutral">{{ kinds[item.kind] }}</span>
            <span class="tag neutral">{{ levels[item.difficulty] }}</span>
          </div>
          <strong class="original-score">原考 {{ item.score }} / {{ item.points }} 分</strong>
        </div>
        <SafeRich :html="item.stem" />
        <PrivateImage v-for="id in item.fileIds" :key="id" :id="id" />
        <ol v-if="!practicing && item.options.length" class="option-list">
          <li v-for="(option, index) in item.options" :key="option.id">
            <b>{{ optionLabel(index) }}.</b> {{ option.content }}
          </li>
        </ol>
        <p class="muted">
          {{ item.courseName }} · {{ item.examTitle
          }}<span v-if="item.tags.length">
            · {{ item.tags.map((tag) => tag.pointPath).join('、') }}</span
          >
        </p>
      </section>

      <section class="progress-panel" aria-labelledby="review-progress-heading">
        <div>
          <h3 id="review-progress-heading">复习安排</h3>
          <p v-if="item.mastered">已掌握</p>
          <p v-else-if="item.dueAt">
            {{ item.due ? '已到期' : '下次复习' }} · {{ formatTime(item.dueAt) }}
            <span v-if="item.reviewStage > 0">
              · {{ estimatedIntervals[item.reviewStage] }} 天间隔</span
            >
          </p>
          <p v-else>暂无复习日期</p>
          <p class="muted">连续满分按 1、3、7、15 天安排复习，未满分后次日复习。</p>
        </div>
      </section>

      <div class="actions">
        <button
          type="button"
          class="btn primary"
          :disabled="locked || Boolean(pending)"
          @click="startPractice"
        >
          重练此题
        </button>
        <button
          type="button"
          class="btn"
          :disabled="locked || Boolean(pending)"
          :aria-expanded="Boolean(feedback)"
          @click="showFeedback"
        >
          {{ active === 'feedback' ? '正在读取…' : feedback ? '收起答案与解析' : '查看答案与解析' }}
        </button>
        <button
          type="button"
          class="btn"
          :disabled="locked || Boolean(pending) || dirty"
          @click="variant"
        >
          <PhArrowBendDownRight aria-hidden="true" />{{
            active === 'variant' ? '正在寻找…' : '同知识点练习'
          }}
        </button>
        <button
          v-if="item.id !== id"
          type="button"
          class="link"
          :disabled="locked || Boolean(pending) || dirty"
          @click="reload(id)"
        >
          返回原错题
        </button>
      </div>

      <form v-if="practicing" class="panel form" @submit.prevent="submitPractice">
        <h3 ref="practiceHeading" tabindex="-1">重练作答</h3>
        <p class="muted">重练独立记分。</p>
        <label v-if="practiceText">
          {{ item.kind === 'SHORT' ? '简答作答' : '填空作答' }}
          <textarea
            v-model="freeText"
            rows="4"
            maxlength="20000"
            :disabled="locked || Boolean(pending)"
            required
          />
        </label>
        <fieldset v-else class="option-list" :disabled="locked || Boolean(pending)">
          <legend>{{ item.kind === 'MULTIPLE' ? '选择一个或多个选项' : '选择一个选项' }}</legend>
          <label v-for="(option, index) in item.options" :key="option.id" class="check">
            <input
              v-if="item.kind === 'MULTIPLE'"
              v-model="selected"
              type="checkbox"
              :value="option.id"
            />
            <input
              v-else
              v-model="single"
              type="radio"
              name="practice-option"
              :value="option.id"
              required
            />
            <span
              ><b>{{ optionLabel(index) }}.</b> {{ option.content }}</span
            >
          </label>
        </fieldset>
        <div class="actions">
          <button type="submit" class="btn primary" :disabled="locked || (!pending && !allowed)">
            {{ active === 'practice' ? '正在提交…' : pending ? '重试本次提交' : '提交重练' }}
          </button>
          <button
            type="button"
            class="btn"
            :disabled="locked || Boolean(pending)"
            @click="resetPractice"
          >
            取消重练
          </button>
        </div>
      </form>

      <div v-if="result" class="alert practice-result" role="status">
        {{
          result.score === null
            ? '重练已记录，请对照参考答案与采分点进行自评。'
            : '本次重练 ' + result.score + ' / ' + result.points + ' 分'
        }}
      </div>

      <section v-if="feedback" class="panel stack feedback" aria-labelledby="review-answer-heading">
        <h3 id="review-answer-heading">答案与解析</h3>
        <p v-if="feedback.correctionId" class="tag warn">答案已更正</p>
        <div v-if="item.options.length">
          <p>
            <b>原考试作答</b> ·
            {{
              feedback.originalSelected.length
                ? item.options
                    .filter((option) => feedback?.originalSelected.includes(option.id))
                    .map((option) => option.content)
                    .join('、')
                : '未作答'
            }}
          </p>
          <p><b>正确选项</b> · {{ selectedLabels(item.options, feedback.correct) }}</p>
          <p v-if="feedback.partialCredit" class="muted">少选按比例计分。</p>
        </div>
        <div v-else>
          <h4>原考试作答</h4>
          <p>{{ feedback.freeText || '未作答' }}</p>
          <h4>参考答案</h4>
          <p>
            {{
              (item.kind === 'FILL' ? feedback.correct.join('、') : feedback.referenceText) ||
              '暂无参考答案'
            }}
          </p>
        </div>
        <div v-if="feedback.rubric.length">
          <h4>原题采分点</h4>
          <ul class="rubrics">
            <li v-for="rule in feedback.rubric" :key="rule.id">
              <b>{{ rule.label }} · {{ rule.points }} 分</b>
              <p v-if="rule.equivalents">{{ rule.equivalents }}</p>
              <p v-if="rule.deduction">{{ rule.deduction }} · 最多扣 {{ rule.maxDeduction }} 分</p>
            </li>
          </ul>
        </div>
        <div v-if="feedback.explanation">
          <h4>解析</h4>
          <SafeRich :html="feedback.explanation" />
        </div>
        <div v-if="feedback.commentText">
          <h4>教师评语</h4>
          <p>{{ feedback.commentText }}</p>
        </div>
      </section>

      <form v-if="rateTarget" class="panel form" @submit.prevent="submitRating">
        <h3>简答重练自评</h3>
        <div v-if="submittedAnswer?.id === rateTarget.id">
          <h4>本次重练作答</h4>
          <p class="practice-original">{{ submittedAnswer.text }}</p>
        </div>
        <label>
          自评分数（0–{{ rateTarget.points }} 分）
          <input
            ref="ratingInput"
            v-model.number="score"
            type="number"
            min="0"
            :max="rateTarget.points"
            step="0.01"
            required
            :disabled="locked"
          />
        </label>
        <div class="actions">
          <button type="submit" class="btn primary" :disabled="locked || !validRating">
            保存自评
          </button>
          <button type="button" class="btn" :disabled="locked" @click="rateTarget = undefined">
            稍后自评
          </button>
        </div>
      </form>

      <form class="panel form" @submit.prevent="saveNote">
        <h3>复习笔记</h3>
        <label
          >我的笔记
          <textarea
            v-model="note"
            rows="3"
            maxlength="4000"
            :disabled="locked || Boolean(pending)"
          />
          <small>{{ note.length }} / 4000</small>
        </label>
        <label class="check"
          ><input
            v-model="mastered"
            type="checkbox"
            :disabled="locked || Boolean(pending)"
          />标记为已掌握</label
        >
        <div class="actions">
          <button
            type="submit"
            class="btn primary"
            :disabled="locked || Boolean(pending) || !dirty"
          >
            <PhFloppyDisk aria-hidden="true" />{{
              active === 'note' ? '正在保存…' : '保存笔记与状态'
            }}
          </button>
          <button v-if="dirty" type="button" class="link" :disabled="locked" @click="restoreEdit">
            还原修改
          </button>
        </div>
      </form>

      <section aria-labelledby="review-history-heading">
        <h3 id="review-history-heading">最近重练</h3>
        <p v-if="!item.history.length" class="muted">暂无重练记录。</p>
        <ul v-else class="history">
          <li v-for="record in item.history" :key="record.id" class="row">
            <span>{{ formatTime(record.practicedAt) }}</span>
            <span v-if="record.score !== null"
              >{{ record.score }} / {{ record.points }} 分{{
                record.selfRated ? ' · 自评' : ''
              }}</span
            >
            <button
              v-else
              type="button"
              class="link"
              :disabled="locked || Boolean(pending)"
              @click="startRating(record)"
            >
              待自评
            </button>
          </li>
        </ul>
      </section>
    </template>
  </div>
</template>

<style scoped>
.question-detail {
  color: var(--ink);
  overflow-wrap: anywhere;
}
.question-detail h3 {
  font-size: 16px;
}
.question .bar {
  margin-bottom: 8px;
}
.question > .muted {
  margin-top: 8px;
}
.original-score {
  color: #895204;
}
.progress-panel {
  background: #ecf7f3;
  border-radius: 10px;
  padding: 12px 16px;
}
.progress-panel .muted {
  font-size: 13px;
}
.option-list,
.history,
.rubrics {
  display: grid;
  gap: 6px;
  padding: 0;
  margin: 8px 0;
  list-style: none;
}
.option-list {
  border: 0;
  min-width: 0;
}
.option-list legend {
  margin-bottom: 6px;
  font-weight: 600;
}
.option-list li,
.option-list label {
  padding: 7px 10px;
  border-radius: 8px;
  background: #f2f6f9;
}
.option-list input {
  flex-shrink: 0;
}
.option-list b {
  margin-right: 4px;
}
.option-list li,
.option-list span,
.feedback p {
  white-space: pre-wrap;
}
.feedback {
  background: #f6fbfa;
}
.feedback h4 {
  margin-bottom: 4px;
}
.feedback .tag,
.retry {
  justify-self: start;
}
.history li {
  border-bottom: 1px solid var(--line);
  min-height: 42px;
  justify-content: space-between;
}
.practice-original {
  white-space: pre-wrap;
}
.practice-result {
  font-weight: 650;
}
</style>
