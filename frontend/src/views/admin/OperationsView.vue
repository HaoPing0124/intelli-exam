<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElDialog } from 'element-plus'
import { PhArrowsClockwise, PhClock, PhQueue, PhWarningCircle, PhPulse } from '@phosphor-icons/vue'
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
const hasScopeSlot = ref(typeof document !== 'undefined' && Boolean(document.getElementById('ie-scope-slot')))
let newest = 0
let stopped = false

const filters: DeliveryStatus[] = ['DEAD', 'PENDING', 'SENDING', 'SENT']
const authorized = computed(() => auth.has('exam.operate'))
const counts = computed(() => new Map(snapshot.value?.summary.map(({ status, n }) => [status, n])))
const totalEvents = computed(() =>
  filters.reduce((acc, k) => acc + (counts.value.get(k) ?? 0), 0),
)
const deadCount = computed(() => counts.value.get('DEAD') ?? 0)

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

onMounted(() => {
  hasScopeSlot.value = Boolean(document.getElementById('ie-scope-slot'))
  void load()
})
onBeforeUnmount(() => {
  stopped = true
})
</script>

<template>
  <section class="ui-page">
    <Teleport to="#ie-scope-slot" :disabled="!hasScopeSlot">
      <div class="ie-scope-bar">
        <button
          class="ui-btn ui-btn-accent"
          type="button"
          :disabled="!authorized || busy || replayBusy"
          @click="load()"
        >
          <PhArrowsClockwise :size="15" :class="{ 'ie-spin': busy }" />
          <span>{{ busy ? '刷新中…' : '刷新数据' }}</span>
        </button>
      </div>
    </Teleport>

    <p v-if="!authorized" class="alert error" role="alert">当前账号没有考试运维权限。</p>
    <p v-if="error" class="alert error" role="alert">
      {{ error }} <button class="link" @click="load()">重试</button>
    </p>
    <p v-if="message" class="alert" role="status">{{ message }}</p>

    <div v-if="authorized" class="ie-asym">
      <div class="ie-main">
        <div class="ie-ticker">
          <div class="ie-ticker-left">
            <span class="ie-ticker-dot" :class="{ warn: deadCount > 0 }" />
            <strong class="ie-ticker-hi">
              {{ deadCount > 0 ? `${deadCount} 条死信事件待处理` : '事件投递通道零死信' }}
            </strong>
            <span>实时巡检收卷积压、评分队列与异步消息投递状态</span>
          </div>
          <div class="ie-ticker-right">
            <span class="tabular-nums">累计追踪 {{ totalEvents }} 条事件</span>
          </div>
        </div>

        <!-- 3 Crisp Pure-White KPI Cards -->
        <div class="ops-kpi-row ie-stagger">
          <article class="ui-card ui-card-interactive ops-kpi" :class="{ 'is-loading': busy }">
            <div class="ops-kpi-top">
              <span>到期未收卷</span>
              <span class="ops-ico"><PhClock :size="15" weight="duotone" /></span>
            </div>
            <strong class="tabular-nums">{{ snapshot?.overdue ?? '—' }}</strong>
            <small>超过交卷截止时间尚未封卷</small>
          </article>

          <article class="ui-card ui-card-interactive ops-kpi" :class="{ 'is-loading': busy }">
            <div class="ops-kpi-top">
              <span>待评分作答</span>
              <span class="ops-ico"><PhQueue :size="15" weight="duotone" /></span>
            </div>
            <strong class="tabular-nums">{{ snapshot?.ungraded ?? '—' }}</strong>
            <small>等待自动或人工判分队列</small>
          </article>

          <article
            class="ui-card ui-card-interactive ops-kpi"
            :class="{ 'is-loading': busy }"
            @click="filter('DEAD')"
          >
            <div class="ops-kpi-top">
              <span>投递死信</span>
              <span class="ops-ico ops-ico-warn"><PhWarningCircle :size="15" weight="duotone" /></span>
            </div>
            <strong class="tabular-nums" :class="{ 'ops-amber': deadCount > 0 }">
              {{ snapshot ? deadCount : '—' }}
            </strong>
            <small>支持核对原因后安全重放</small>
          </article>
        </div>

        <!-- Delivery Events Card -->
        <section class="ui-card" aria-labelledby="delivery-list">
          <div class="bar">
            <div>
              <h3 id="delivery-list">事件投递记录</h3>
              <p class="sub-note">按投递状态筛选异步评分、统计与模型任务事件</p>
            </div>
            <div class="segment" role="group" aria-label="投递状态筛选">
              <button
                v-for="item in filters"
                :key="item"
                type="button"
                :class="{ chosen: status === item }"
                :aria-pressed="status === item"
                @click="filter(item)"
              >
                {{ deliveryLabels[item] }}
                <span v-if="snapshot" class="tabular-nums">{{ counts.get(item) ?? 0 }}</span>
              </button>
            </div>
          </div>

          <div v-if="busy && !snapshot" class="stack" style="gap: 8px">
            <div v-for="i in 4" :key="i" class="ie-skeleton" style="height: 44px; border-radius: 12px" />
          </div>

          <div
            v-else-if="snapshot?.events.items.length && snapshot.events.items[0].status === status"
            class="ie-well"
          >
            <div class="scroll" tabindex="0" role="region" aria-label="事件投递表">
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
                      <small class="muted" style="display: block">
                        {{ event.topic }} · v{{ event.version }}
                      </small>
                      <small class="muted" style="display: block">事件 {{ event.eventId }}</small>
                    </td>
                    <td class="tabular-nums">
                      {{ formatTime(event.occurredAt) }}
                      <small v-if="event.sentAt" class="muted" style="display: block">
                        发送 {{ formatTime(event.sentAt) }}
                      </small>
                      <small
                        v-else-if="event.status === 'PENDING' && event.nextAt"
                        class="muted"
                        style="display: block"
                      >
                        下次 {{ formatTime(event.nextAt) }}
                      </small>
                    </td>
                    <td>
                      <span
                        class="tag"
                        :class="{
                          danger: event.status === 'DEAD',
                          warn: event.status === 'PENDING',
                          neutral: event.status === 'SENDING',
                          ok: event.status === 'SENT',
                        }"
                      >
                        {{ deliveryLabels[event.status] }}
                      </span>
                      <small class="muted" style="display: block; margin-top: 4px">
                        尝试 {{ event.tries }} 次
                      </small>
                    </td>
                    <td>
                      <details v-if="event.lastError" class="event-error">
                        <summary>查看错误</summary>
                        <p>{{ event.lastError }}</p>
                      </details>
                      <span v-else class="muted">—</span>
                    </td>
                    <td>
                      <button
                        v-if="canReplay(event)"
                        class="link danger"
                        type="button"
                        :disabled="busy || replayBusy || !!error"
                        @click="openReplay(event)"
                      >
                        重放死信
                      </button>
                      <span v-else-if="event.status === 'DEAD'" class="muted">
                        {{ event.processedAt ? '已处理' : '需先核实任务' }}
                      </span>
                      <span v-else class="muted">—</span>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>

          <div v-else class="empty">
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
      </div>

      <!-- RIGHT INDEPENDENT VERTICAL PANEL -->
      <aside class="ie-vpanel">
        <div class="ie-vp-head">
          <span class="ie-vp-tag">
            <PhPulse :size="14" weight="duotone" />
            <span>运维投递纵览</span>
          </span>
        </div>

        <div>
          <span class="ie-vp-eyebrow">智考云 · 考试运维中心</span>
          <h2 class="ie-vp-title">异步队列，实时护航。</h2>
          <div class="ie-vp-num-row">
            <strong class="tabular-nums">{{ totalEvents }}</strong>
            <span>事件总数</span>
          </div>
        </div>

        <div class="ie-vp-list">
          <div v-for="item in filters" :key="`vp-${item}`" class="ie-vp-item">
            <div class="ie-vp-item-top">
              <strong>{{ deliveryLabels[item] }}</strong>
              <span class="tabular-nums">{{ counts.get(item) ?? 0 }} 条</span>
            </div>
            <div class="ie-vp-track">
              <div
                class="ie-vp-fill"
                :style="{
                  width: `${Math.round(((counts.get(item) ?? 0) / Math.max(1, totalEvents)) * 100)}%`,
                }"
              />
            </div>
          </div>
        </div>

        <div class="ie-vp-foot">
          <button class="ie-vp-btn ie-vp-btn-white" type="button" @click="filter('DEAD')">
            查看死信
          </button>
          <button class="ie-vp-btn ie-vp-btn-glass" type="button" :disabled="busy" @click="load()">
            立即刷新 →
          </button>
        </div>
      </aside>
    </div>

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
          <div>
            <strong>{{ topics[target.topic] ?? target.topic }}</strong>
            <p style="margin: 4px 0 0">事件 {{ target.eventId }} · 业务 {{ target.aggregateId }}</p>
            <p style="margin: 4px 0 0">重放会把原事件放回待投递队列，并记录操作原因。</p>
          </div>
        </div>
        <p v-if="replayError" class="alert error" role="alert">{{ replayError }}</p>
        <label>
          重放原因
          <textarea v-model="reason" maxlength="300" :disabled="replayBusy" required />
        </label>
        <label class="check">
          <input type="checkbox" v-model="confirmed" :disabled="replayBusy" />
          我已核对事件并确认重新投递
        </label>
        <div class="actions">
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
  </section>
</template>

<style scoped>
.ops-kpi-row {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
}

.ops-kpi {
  padding: 18px 20px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.ops-kpi-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12.2px;
  color: var(--muted);
}

.ops-ico {
  width: 30px;
  height: 30px;
  border-radius: 10px;
  display: grid;
  place-items: center;
  background: #f3f6f4;
  color: var(--ink-secondary);
}

.ops-ico-warn {
  background: #fdf5e4;
  color: #c4841d;
}

.ops-kpi strong {
  font-size: 32px;
  font-weight: 500;
  letter-spacing: -0.03em;
  line-height: 1.1;
  color: var(--ink);
}

.ops-kpi strong.ops-amber {
  color: #d08c1e;
}

.ops-kpi small {
  font-size: 11.5px;
  color: var(--muted);
}

.sub-note {
  margin: 3px 0 0;
  font-size: 12px;
  color: var(--muted);
}

.delivery-table {
  min-width: 680px;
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

@media (max-width: 720px) {
  .ops-kpi-row {
    grid-template-columns: 1fr;
  }
}
</style>
