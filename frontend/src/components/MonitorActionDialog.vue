<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElDialog } from 'element-plus'
import { describeError } from '../api/actions'
import { atZone, reasons, when } from '../api/exams'
import {
  monitorApi,
  type Extension,
  type ExtensionPreview,
  type MonitorSnapshot,
  type MonitorStudent,
} from '../api/monitor'
import SafeRich from './SafeRich.vue'

const props = defineProps<{
  examId: string
  snapshot: MonitorSnapshot
  action: 'notice' | 'extension' | 'force'
  selected: MonitorStudent[]
  target?: MonitorStudent
  forceAvailable: boolean
  snapshotValid: boolean
}>()
const emit = defineEmits<{ close: []; saved: [message: string]; refresh: [] }>()

const title = computed(
  () =>
    ({ notice: '发布公告或勘误', extension: '调整考试时间', force: '确认强制交卷' })[props.action],
)
const reason = ref('')
const content = ref('')
const questionId = ref('')
const minutes = ref<number | string>('')
const newEnd = ref('')
const confirmed = ref(false)
const acceptLimited = ref(false)
const scope = ref<'window' | 'personal'>(props.selected.length ? 'personal' : 'window')
const busy = ref(false)
const error = ref('')
const draft = ref<{ plan: Extension; result: ExtensionPreview }>()
const selectedQuestion = computed(() =>
  props.snapshot.questions.find((question) => question.id === questionId.value),
)
const policyOpen = computed(
  () => props.snapshot.status === 'ACTIVE' || props.snapshot.status === 'SCHEDULED',
)
const canApply = computed(() => {
  if (busy.value || !props.snapshotValid) return false
  if (props.action === 'notice') return policyOpen.value && !!content.value.trim()
  if (!reason.value.trim()) return false
  if (props.action === 'force') return props.forceAvailable && confirmed.value
  if (!policyOpen.value) return false
  if (draft.value) return !draft.value.result.limited || acceptLimited.value
  if (scope.value === 'window') return !!newEnd.value
  return (
    !!props.selected.length &&
    typeof minutes.value === 'number' &&
    Number.isInteger(minutes.value) &&
    minutes.value >= 1 &&
    minutes.value <= 1440
  )
})

function changePlan() {
  draft.value = undefined
  acceptLimited.value = false
  error.value = ''
}
watch(
  [
    () => props.snapshot.policyVersion,
    () => props.selected.map(({ attemptId }) => attemptId).join(','),
  ],
  ([version], [previous]) => {
    if (!draft.value || (draft.value.plan.attemptIds.length === 0 && version === previous)) return
    changePlan()
    error.value = '考试策略或所选名单已更新，请重新预览。'
  },
)

function attemptLabel(id: string) {
  const student =
    props.selected.find((item) => item.attemptId === id) ||
    props.snapshot.students.items.find((item) => item.attemptId === id)
  return student
    ? student.displayName + ' · ' + (student.studentNo || student.account)
    : '作答 ' + id
}

async function submit() {
  if (!canApply.value) return
  busy.value = true
  error.value = ''
  const { examId, snapshot, action } = props
  const policyVersion = snapshot.policyVersion
  const applying = action !== 'extension' || !!draft.value
  try {
    if (action === 'notice') {
      await monitorApi.announce(examId, {
        policyVersion,
        content: content.value.trim(),
        paperQuestionId: questionId.value || undefined,
      })
      emit('saved', questionId.value ? '题目勘误已发布' : '考场公告已发布')
    } else if (action === 'force' && props.target?.attemptId) {
      const receipt = await monitorApi.force(examId, {
        attemptId: props.target.attemptId,
        reason: reason.value.trim(),
        policyVersion,
      })
      emit('saved', reasons[receipt.reason] + '成功 · 回执 ' + receipt.receiptNo)
    } else if (action === 'extension' && draft.value) {
      await monitorApi.extend(examId, draft.value.plan, draft.value.result, acceptLimited.value)
      emit('saved', '考试时间已更新')
    } else if (action === 'extension') {
      const plan: Extension = {
        policyVersion,
        newEnd: newEnd.value ? atZone(newEnd.value, snapshot.timezone) : undefined,
        minutes: scope.value === 'personal' ? Number(minutes.value) : undefined,
        attemptIds:
          scope.value === 'personal' ? props.selected.map(({ attemptId }) => attemptId!) : [],
        reason: reason.value.trim(),
      }
      const result = await monitorApi.preview(examId, plan)
      const selectionChanged =
        scope.value === 'personal' &&
        plan.attemptIds.join(',') !== props.selected.map(({ attemptId }) => attemptId).join(',')
      if (policyVersion !== props.snapshot.policyVersion || selectionChanged)
        error.value = '考试策略或所选名单已更新，请重新预览。'
      else draft.value = { plan, result }
    }
  } catch (e) {
    if (action === 'extension') changePlan()
    error.value = describeError(e)
    if (applying) emit('refresh')
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <ElDialog
    :model-value="true"
    :title="title"
    width="min(710px, 94vw)"
    :show-close="!busy"
    :close-on-click-modal="false"
    :close-on-press-escape="!busy"
    @update:model-value="emit('close')"
  >
    <form class="form" @submit.prevent="submit">
      <p class="alert error" v-if="error" role="alert">{{ error }}</p>
      <p class="alert warn" v-if="!snapshotValid">暂时无法核对场次，请等待监考数据刷新后继续。</p>

      <template v-if="action === 'notice'">
        <label>
          通知类型
          <select v-model="questionId" :disabled="busy">
            <option value="">考场公告</option>
            <option v-for="q in snapshot.questions" :key="q.id" :value="q.id">
              题目勘误 · {{ q.sectionTitle }}第 {{ q.sortNo }} 题
            </option>
          </select>
        </label>
        <section v-if="selectedQuestion" class="question">
          <strong>原题题干</strong>
          <SafeRich :html="selectedQuestion.stem" />
        </section>
        <p class="help-text" v-if="selectedQuestion">系统保留原题，考生会收到带版本的勘误通知。</p>
        <label>
          通知正文
          <textarea v-model="content" maxlength="1000" required :disabled="busy" />
        </label>
      </template>

      <template v-if="action === 'force' && target">
        <div class="alert warn">
          <strong>{{ target.displayName }} · {{ target.studentNo || target.account }}</strong>
          <p>第 {{ target.attemptsUsed }} 次作答，已保存 {{ target.answeredCount ?? 0 }} 题。</p>
          <p>此操作立即收卷并按已保存答案结算，考生将无法继续当前作答。</p>
        </div>
        <p class="help-text">
          本场已发布的考试规则允许授权监考教师强制交卷。请依据已发布规则填写原因。
        </p>
        <p v-if="!forceAvailable" class="alert warn">
          当前作答或考试规则已变化，请关闭窗口并刷新名单。
        </p>
      </template>

      <template v-if="action === 'extension'">
        <fieldset class="scope" :disabled="busy || !!draft">
          <legend>时间调整范围</legend>
          <label class="check">
            <input type="radio" v-model="scope" value="window" @change="newEnd = ''" />
            延长开放窗口
          </label>
          <label class="check">
            <input type="radio" v-model="scope" value="personal" @change="newEnd = ''" />
            给选定的在考者加时
          </label>
        </fieldset>

        <p class="help-text">
          当前统一结束 {{ when(snapshot.endsAt, snapshot.timezone) }}（{{ snapshot.timezone }}）。
          延长开放窗口保留个人规定时长。个人加时仍受统一结束时间限制，已到期或已交卷的作答保持原状态。
        </p>

        <template v-if="scope === 'personal'">
          <div class="selection">
            <strong>适用名单 · {{ selected.length }} 人</strong>
            <p v-if="!selected.length">请先在考生名单中勾选仍在作答的考生。</p>
            <ul v-else>
              <li v-for="person in selected" :key="person.id">
                {{ person.displayName }}（{{ person.studentNo || person.account }}）
              </li>
            </ul>
          </div>
          <label>
            每人增加分钟数
            <input
              v-model.number="minutes"
              type="number"
              min="1"
              max="1440"
              step="1"
              required
              :disabled="busy || !!draft"
            />
          </label>
        </template>

        <label>
          {{ scope === 'window' ? '新的统一结束时间' : '同时延长统一结束时间（选填）' }}
          <input
            v-model="newEnd"
            type="datetime-local"
            step="1"
            :required="scope === 'window'"
            :disabled="busy || !!draft"
          />
        </label>
      </template>

      <label v-if="action !== 'notice'">
        {{ action === 'force' ? '强制交卷原因' : '调整原因' }}
        <textarea v-model="reason" maxlength="300" required :disabled="busy || !!draft" />
      </label>
      <label v-if="action === 'force'" class="check">
        <input type="checkbox" v-model="confirmed" :disabled="busy || !forceAvailable" />
        我已核对考生、规则与影响，确认立即收卷
      </label>

      <section v-if="draft" class="stack" aria-labelledby="extension-preview-title">
        <h3 id="extension-preview-title">时间调整预览</h3>
        <p>
          影响 {{ draft.result.affected }} 份作答，其中
          {{ draft.result.limited }} 份受统一结束时间限制。
        </p>
        <p class="help-text">
          统一结束时间 {{ when(draft.result.oldEnd, snapshot.timezone) }} →
          {{ when(draft.result.newEnd, snapshot.timezone) }}
        </p>
        <p class="alert warn" v-if="draft.result.affected > draft.result.preview.length">
          下方显示前 {{ draft.result.preview.length }} 份，确认将按预览影响范围更新全部
          {{ draft.result.affected }} 份作答。
        </p>
        <div
          v-if="draft.result.preview.length"
          class="scroll"
          tabindex="0"
          role="region"
          aria-label="作答影响明细"
        >
          <table class="data preview-table">
            <thead>
              <tr>
                <th scope="col">作答</th>
                <th scope="col">截止时间 前 → 后</th>
                <th scope="col">累计加时 前 → 后</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in draft.result.preview" :key="row.attemptId">
                <td>{{ attemptLabel(row.attemptId) }}</td>
                <td>
                  {{ when(row.oldDeadline, snapshot.timezone) }} →
                  {{ when(row.newDeadline, snapshot.timezone) }}
                </td>
                <td>{{ row.oldExtra }} → {{ row.newExtra }} 分钟</td>
              </tr>
            </tbody>
          </table>
        </div>
        <label v-if="draft.result.limited" class="check">
          <input type="checkbox" v-model="acceptLimited" :disabled="busy" />
          我确认受统一结束时间限制的作答可能获得少于申请的加时
        </label>
      </section>

      <div class="actions push">
        <button class="btn" type="button" :disabled="busy" @click="emit('close')">取消</button>
        <button v-if="draft" class="btn" type="button" :disabled="busy" @click="changePlan">
          修改方案
        </button>
        <button
          class="btn"
          :class="action === 'force' ? 'danger' : 'primary'"
          :disabled="!canApply"
        >
          <template v-if="busy">正在处理…</template>
          <template v-else-if="action === 'notice'">确认发布</template>
          <template v-else-if="action === 'force'">强制交卷</template>
          <template v-else>{{ draft ? '确认调整' : '预览影响' }}</template>
        </button>
      </div>
    </form>
  </ElDialog>
</template>

<style scoped>
.scope {
  border: 1px solid var(--line);
  border-radius: 9px;
  display: flex;
  gap: 8px 24px;
  flex-wrap: wrap;
  padding: 8px 12px;
}
.scope legend {
  padding: 0 4px;
  font-weight: 650;
}
.question,
.selection {
  padding: 12px 16px;
  border-radius: 9px;
  background: #eff6f8;
  overflow-wrap: anywhere;
}
.selection ul {
  padding: 0 0 0 22px;
  margin: 6px 0 0;
  max-height: 140px;
  overflow: auto;
}
.preview-table {
  min-width: 450px;
}
</style>
