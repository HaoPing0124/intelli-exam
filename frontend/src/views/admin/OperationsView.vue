<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElDialog } from 'element-plus'
import { PhArrowClockwise, PhClock, PhQueue, PhWarningCircle } from '@phosphor-icons/vue'
import { describeError, formatTime } from '../../api/actions'
import {
  canReplay,
  deliveryApi,
  deliveryLabels,
  type DeliveryEvent,
  type DeliverySnapshot,
  type DeliveryStatus,
} from '../../api/monitor'
import { useAuth } from '../../stores/auth'
import PagerNav from '../../components/PagerNav.vue'

const auth = useAuth()
const status = ref<DeliveryStatus>('DEAD')
const page = ref(1)
const snapshot = ref<DeliverySnapshot>()
const target = ref<DeliveryEvent>()
const replayOpen = ref(false)
const reason = ref('')
const confirmed = ref(false)
const busy = ref(false)
const replayBusy = ref(false)
const error = ref('')
const replayError = ref('')
const message = ref('')
let newest = 0
let stopped = false

const filters: DeliveryStatus[] = ['DEAD', 'PENDING', 'SENDING', 'SENT']
const authorized = computed(() => auth.has('exam.operate'))
const counts = computed(() => new Map(snapshot.value?.summary.map(({ status, n }) => [status, n])))
const topics: Record<string, string> = {
  'attempt.submitted.v1': '交卷后评分',
  'grade.completed.v1': '评分后统计',
  'rubric.requested.v1': '评分规则模型任务',
  'report.requested.v1': '报告模型任务',
}

async function load(next = page.value) {
  if (!authorized.value) return
  const request = ++newest
  page.value = next
  busy.value = true
  error.value = ''
  try {
    const data = await deliveryApi.list(status.value, next)
    if (stopped || request !== newest) return
    const lastPage = Math.max(1, Math.ceil(data.events.total / data.events.size))
    if (next > lastPage) {
      void load(lastPage)
      return
    }
    snapshot.value = data
  } catch (e) {
    if (!stopped && request === newest) error.value = describeError(e)
  } finally {
    if (request === newest) busy.value = false
  }
}
function filter(next: DeliveryStatus) {
  if (status.value === next) return
  status.value = next
  void load(1)
}
function openReplay(event: DeliveryEvent) {
  if (!authorized.value || !canReplay(event)) return
  target.value = event
  reason.value = ''
  confirmed.value = false
  replayError.value = ''
  replayOpen.value = true
}
async function replay() {
  const event = target.value
  if (
    !event ||
    !canReplay(event) ||
    !authorized.value ||
    !confirmed.value ||
    !reason.value.trim() ||
    replayBusy.value
  )
    return
  replayBusy.value = true
  replayError.value = ''
  message.value = ''
  try {
    await deliveryApi.replay(event.eventId, reason.value.trim())
    replayOpen.value = false
    message.value = '事件已重新进入待投递队列 · ' + event.eventId
    await load()
  } catch (e) {
    replayError.value = describeError(e)
    void load()
  } finally {
    replayBusy.value = false
  }
}
onMounted(() => void load())
onBeforeUnmount(() => {
  stopped = true
})
</script>

<template>
  <div class="stack operations">
    <header class="operations-hero">
      <div class="bar">
        <div>
          <h1>考试运维</h1>
          <p>检查收卷、评分积压和事件投递状态</p>
        </div>
        <button class="btn" :disabled="!authorized || busy || replayBusy" @click="load()">
          <PhArrowClockwise aria-hidden="true" />刷新数据
        </button>
      </div>
      <dl v-if="snapshot" class="operations-metrics" aria-label="运维概况">
        <div>
          <PhClock aria-hidden="true" />
          <div>
            <dt>到期未收卷</dt>
            <dd>{{ snapshot.overdue }}</dd>
          </div>
        </div>
        <div>
          <PhQueue aria-hidden="true" />
          <div>
            <dt>待评分作答</dt>
            <dd>{{ snapshot.ungraded }}</dd>
          </div>
        </div>
        <div>
          <PhWarningCircle aria-hidden="true" />
          <div>
            <dt>投递死信</dt>
            <dd>{{ counts.get('DEAD') ?? 0 }}</dd>
          </div>
        </div>
      </dl>
    </header>

    <p v-if="!authorized" class="alert error" role="alert">当前账号没有考试运维权限。</p>
    <p v-if="error" class="alert error" role="alert">
      {{ error }} <button class="link" @click="load()">重试</button>
    </p>
    <p v-if="message" class="alert" role="status">{{ message }}</p>
    <section v-if="authorized" class="sheet" aria-labelledby="delivery-list">
      <div class="bar">
        <h2 id="delivery-list">事件投递</h2>
        <div class="segment" role="group" aria-label="投递状态筛选">
          <button
            v-for="item in filters"
            :key="item"
            type="button"
            :class="{ chosen: status === item }"
            :aria-pressed="status === item"
            @click="filter(item)"
          >
            {{ deliveryLabels[item] }} <span v-if="snapshot">{{ counts.get(item) ?? 0 }}</span>
          </button>
        </div>
      </div>
      <div
        v-if="snapshot?.events.items.length && snapshot.events.items[0].status === status"
        class="scroll"
        tabindex="0"
        role="region"
        aria-label="事件投递表"
      >
        <table class="data delivery-table">
          <thead>
            <tr>
              <th scope="col">事件 / 业务标识</th>
              <th scope="col">时间</th>
              <th scope="col">投递状态</th>
              <th scope="col">最近错误</th>
              <th scope="col">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="event in snapshot.events.items" :key="event.eventId">
              <td>
                <strong>{{ topics[event.topic] ?? event.topic }}</strong>
                <small>{{ event.topic }} · 版本 {{ event.version }}</small>
                <small>事件 {{ event.eventId }}</small>
                <small>业务 {{ event.aggregateId }} · 追踪 {{ event.traceId }}</small>
              </td>
              <td>
                {{ formatTime(event.occurredAt) }}
                <small v-if="event.sentAt">发送 {{ formatTime(event.sentAt) }}</small>
                <small v-else-if="event.status === 'PENDING' && event.nextAt"
                  >下次投递 {{ formatTime(event.nextAt) }}</small
                >
                <small v-if="event.processedAt">处理 {{ formatTime(event.processedAt) }}</small>
              </td>
              <td>
                <span
                  class="tag"
                  :class="{
                    bad: event.status === 'DEAD',
                    warn: event.status === 'PENDING',
                    neutral: event.status === 'SENDING',
                  }"
                  >{{ deliveryLabels[event.status] }}</span
                >
                <small>投递尝试 {{ event.tries }} 次</small>
              </td>
              <td>
                <details v-if="event.lastError" class="event-error">
                  <summary>查看错误</summary>
                  <p>{{ event.lastError }}</p>
                </details>
                <span v-else>—</span>
              </td>
              <td>
                <button
                  class="link danger"
                  v-if="canReplay(event)"
                  :disabled="busy || replayBusy || !!error"
                  @click="openReplay(event)"
                >
                  重放死信
                </button>
                <span v-else-if="event.status === 'DEAD'" class="help-text">
                  {{ event.processedAt ? '已处理' : '需先核实模型任务' }}
                </span>
                <span v-else>—</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="empty" v-else>
        {{
          busy
            ? '正在读取投递记录…'
            : error
              ? '当前投递记录不可用'
              : '暂无' + deliveryLabels[status] + '事件'
        }}
      </div>
      <PagerNav
        v-if="snapshot?.events.items[0]?.status === status"
        :page="snapshot.events"
        @change="load"
      />
    </section>

    <ElDialog
      v-model="replayOpen"
      title="确认重放死信"
      width="min(570px, 94vw)"
      :close-on-click-modal="false"
      :close-on-press-escape="!replayBusy"
      :show-close="!replayBusy"
    >
      <form class="form" v-if="target" @submit.prevent="replay">
        <div class="alert warn">
          <strong>{{ topics[target.topic] ?? target.topic }}</strong>
          <p>事件 {{ target.eventId }} · 业务 {{ target.aggregateId }}</p>
          <p>重放会把原事件放回待投递队列，保留原事件标识、业务标识和版本，并记录操作原因。</p>
        </div>
        <p v-if="replayError" class="alert error" role="alert">{{ replayError }}</p>
        <label>
          重放原因
          <textarea v-model="reason" maxlength="300" :disabled="replayBusy" required />
        </label>
        <label class="check">
          <input
            type="checkbox"
            v-model="confirmed"
            :disabled="replayBusy"
          />我已核对事件并确认重新投递
        </label>
        <div class="actions push">
          <button class="btn" type="button" :disabled="replayBusy" @click="replayOpen = false">
            取消
          </button>
          <button
            class="btn danger"
            :disabled="replayBusy || !authorized || !confirmed || !reason.trim()"
          >
            {{ replayBusy ? '正在提交…' : '确认重放' }}
          </button>
        </div>
      </form>
    </ElDialog>
  </div>
</template>

<style scoped>
.operations-hero {
  border-radius: 17px;
  padding: clamp(18px, 3vw, 34px);
  color: #eff8fa;
  background: linear-gradient(128deg, #102c47 28%, #10535a 135%);
}
.operations-hero p {
  color: #d5e5ee;
}
.operations-metrics {
  margin: 22px 0 0;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
}
.operations-metrics > div {
  display: flex;
  align-items: start;
  gap: 9px;
  padding: clamp(9px, 2vw, 18px);
  border-radius: 9px;
  background: #ffffff16;
}
.operations-metrics svg {
  flex: none;
  color: #a4eedb;
  font-size: 21px;
}
.operations-metrics dt {
  font-size: 13px;
}
.operations-metrics dd {
  margin: 2px 0 0;
  color: #a4eedb;
  font-size: clamp(21px, 3vw, 32px);
  font-variant-numeric: tabular-nums;
  font-weight: 700;
}
.delivery-table {
  min-width: 700px;
}
.event-error summary {
  cursor: pointer;
  color: var(--accent);
}
.event-error p {
  margin-top: 6px;
  max-width: 320px;
  white-space: pre-wrap;
}
@media (max-width: 530px) {
  .operations-metrics svg {
    display: none;
  }
}
</style>
