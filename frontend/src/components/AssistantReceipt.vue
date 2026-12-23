<script setup lang="ts">
import { computed } from 'vue'
import {
  PhCheckCircle,
  PhWarningCircle,
  PhArrowUpRight,
  PhClock,
  PhListChecks,
  PhNotePencil,
} from '@phosphor-icons/vue'
import { statuses, type Decision, type FormHint, type Receipt } from '../api/assistant'
import { formatTime } from '../api/actions'
import { visibility } from '../api/courses'

const props = defineProps<{ result: Receipt; latest: boolean; disabled: boolean }>()
const emit = defineEmits<{
  decision: [decision: Decision, choice?: string]
  visit: [courseId: string]
  compose: [text: string]
  manual: [hint: FormHint]
}>()
const course = computed(() => props.result.resources?.find((r) => r.type === 'course'))
const card = computed(
  () => props.result.status === 'PENDING_CONFIRMATION' || props.result.status === 'CLARIFY',
)
const problematic = computed(() =>
  ['BLOCKED', 'FAILED', 'EXPIRED', 'MANUAL'].includes(props.result.status),
)
const scope = computed(() =>
  props.result.plan?.visibility?.replace(
    /PRIVATE|SHARED|PUBLISHED|ARCHIVED/g,
    (code) => visibility[code as keyof typeof visibility],
  ),
)
const labels: Record<string, string> = {
  'course.create': '预填建课表单',
  'course.update': '编辑课程资料',
  'chapter.add': '预填章节名称',
  'class.createEmpty': '预填班级名称',
  'bank.createEmpty': '预填题库名称',
  'course.publish': '选择开放范围',
  'course.bindClass': '关联教学班',
  'chapter.update': '核对课程大纲',
}
</script>

<template>
  <div class="reply">
    <div class="state" :class="{ warn: problematic }">
      <PhCheckCircle v-if="result.status === 'SUCCEEDED'" weight="fill" />
      <PhWarningCircle v-else-if="problematic" weight="fill" />
      <PhListChecks v-else weight="bold" />
      {{ card && !latest ? '历史预览' : statuses[result.status] }}
    </div>
    <p>{{ result.message }}</p>
    <div v-if="card && latest">
      <div v-if="result.status === 'PENDING_CONFIRMATION' && result.plan" class="plan">
        <ol>
          <li v-for="(step, index) in result.plan.steps" :key="index">{{ step }}</li>
        </ol>
        <div v-if="result.plan.classes?.length" class="scope">
          <strong>涉及班级 · 去重后 {{ result.plan.memberCount }} 人</strong>
          <p v-for="(label, index) in result.plan.classes" :key="index">{{ label }}</p>
        </div>
        <p>{{ scope }}</p>
        <p>{{ result.plan.notification }}</p>
        <small><PhClock />{{ formatTime(result.plan.expiresAt) }} 前有效（北京时间）</small>
        <div class="buttons">
          <button
            class="ui-btn ui-btn-primary"
            :disabled="disabled"
            @click="emit('decision', 'confirm')"
          >
            确认执行
          </button>
          <button class="ui-btn" :disabled="disabled" @click="emit('decision', 'cancel')">
            取消
          </button>
        </div>
      </div>
      <template v-else-if="result.choices?.length">
        <button
          v-for="choice in result.choices"
          :key="choice.value"
          class="choice"
          :disabled="disabled"
          @click="emit('decision', 'choose', choice.value)"
        >
          {{ choice.label }}<PhArrowUpRight />
        </button>
        <button class="link" :disabled="disabled" @click="emit('decision', 'cancel')">
          取消操作
        </button>
      </template>
    </div>
    <div v-if="(result.status === 'SUCCEEDED' || result.status === 'INFO') && course" class="saved">
      <strong>{{ course.name }}</strong>
      <small
        >{{ course.term || '待设学期' }} ·
        {{ visibility[course.visibility as keyof typeof visibility] || '课程' }}</small
      >
      <div class="buttons">
        <button class="ui-btn ui-btn-sm ui-btn-primary" @click="emit('visit', course.id)">
          打开课程<PhArrowUpRight />
        </button>
        <template v-if="latest">
          <button
            class="ui-btn ui-btn-sm"
            :disabled="disabled"
            @click="emit('compose', '给它添加章节')"
          >
            添加章节
          </button>
          <button
            class="ui-btn ui-btn-sm"
            :disabled="disabled"
            @click="emit('compose', '给它创建一个')"
          >
            创建班级
          </button>
        </template>
      </div>
    </div>
    <button
      v-if="result.status === 'MANUAL' && result.prefill && latest"
      class="ui-btn ui-btn-primary"
      :disabled="disabled"
      @click="emit('manual', result.prefill)"
    >
      <PhNotePencil />{{
        result.prefill.action !== 'course.create' && !result.prefill.courseId
          ? '前往选择课程'
          : labels[result.prefill.action] || '转手工操作'
      }}
    </button>
    <small v-if="problematic && result.traceId">追踪号 {{ result.traceId }}</small>
  </div>
</template>
<style scoped>
.reply {
  display: grid;
  gap: 9px;
  justify-items: start;
  white-space: pre-wrap;
  line-height: 1.7;
}
.state,
.buttons,
small,
.choice {
  display: flex;
  align-items: center;
  gap: 6px;
}
.state {
  font-weight: 620;
  font-size: 12px;
  color: var(--accent);
}
.state svg {
  font-size: 16px;
}
.state.warn {
  color: #91540c;
}
.buttons {
  flex-wrap: wrap;
  margin-top: 10px;
}
small {
  font-size: 11.5px;
  color: var(--ink-secondary);
  overflow-wrap: anywhere;
}
.plan,
.saved {
  padding: 14px;
  border-radius: 18px;
  border: 1px solid #c9e3f3;
  box-shadow: var(--shadow-card);
  background: linear-gradient(145deg, #fff, #f6fcff);
  width: 100%;
}
.plan {
  font-size: 13px;
}
.plan ol {
  margin: 0 0 10px;
  padding: 0 0 10px 18px;
  border-bottom: 1px solid var(--line);
}
.plan small {
  margin-top: 7px;
}
.scope {
  padding: 10px 12px;
  border-radius: 12px;
  background: #e5f5ff;
  margin-bottom: 7px;
}
.choice {
  text-align: left;
  width: 100%;
  justify-content: space-between;
  color: var(--ink);
  background: white;
  padding: 10px 13px;
  margin-bottom: 8px;
  border: 1px solid var(--line);
  border-radius: 14px;
}
.choice:hover {
  border-color: var(--accent);
}
</style>
