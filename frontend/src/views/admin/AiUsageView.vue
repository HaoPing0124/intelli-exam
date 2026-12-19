<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { PhArrowClockwise, PhWarningCircle } from '@phosphor-icons/vue'
import { describeError, formatTime } from '../../api/actions'
import { aiAdminApi, type AiAdminOverview, type AiCallLog } from '../../api/ai'
import type { Page } from '../../api/client'
import PagerNav from '../../components/PagerNav.vue'
import { useAuth } from '../../stores/auth'

const auth = useAuth()
const authorized = computed(() => auth.has('ai.manage'))
const days = ref(7)
const pendingOnly = ref(false)
const page = ref(1)
const busy = ref(false)
const error = ref('')
const overview = ref<AiAdminOverview>()
const calls = ref<Page<AiCallLog>>()

async function load(nextPage = page.value) {
  if (!authorized.value) return
  busy.value = true
  error.value = ''
  page.value = nextPage
  try {
    const [ov, list] = await Promise.all([
      aiAdminApi.overview(days.value),
      aiAdminApi.calls({ page: nextPage, size: 20, pendingCostOnly: pendingOnly.value || undefined }),
    ])
    overview.value = ov
    calls.value = list
  } catch (e) {
    error.value = describeError(e)
  } finally {
    busy.value = false
  }
}

function setWindow(next: number) {
  if (days.value === next) return
  days.value = next
  void load(1)
}

function togglePending() {
  pendingOnly.value = !pendingOnly.value
  void load(1)
}

onMounted(() => void load(1))
</script>

<template>
  <div class="stack">
    <header class="bar">
      <div>
        <h1>模型与用量</h1>
        <p>查看 AI 供应商状态、熔断情况、每日预算、费用核销与调用审计</p>
      </div>
      <div class="row">
        <button class="btn" :class="{ primary: days === 1 }" @click="setWindow(1)">近 1 天</button>
        <button class="btn" :class="{ primary: days === 7 }" @click="setWindow(7)">近 7 天</button>
        <button class="btn" :class="{ primary: days === 30 }" @click="setWindow(30)">近 30 天</button>
        <button class="btn" :disabled="!authorized || busy" @click="load()">
          <PhArrowClockwise aria-hidden="true" />刷新
        </button>
      </div>
    </header>

    <div v-if="error" class="notice error">
      <PhWarningCircle aria-hidden="true" />{{ error }}
    </div>

    <div v-if="overview && !overview.configured" class="notice">
      当前尚未配置可用的 AI 模型供应商（无密钥安全降级模式）。常规组卷、人工阅卷、统计图表均可正常使用；配置环境变量后即可启用 AI 能力。
    </div>

    <section v-if="overview" class="grid cols-4">
      <div class="card">
        <div class="muted">总调用次数</div>
        <div class="kpi">{{ overview.summary.totalCalls }}</div>
        <div class="muted">成功 {{ overview.summary.successCalls }} · 失败 {{ overview.summary.failedCalls }}</div>
      </div>
      <div class="card">
        <div class="muted">已确认费用</div>
        <div class="kpi">{{ Number(overview.summary.confirmedCost || 0).toFixed(4) }}</div>
        <div class="muted">待核对调用 {{ overview.summary.pendingCostCalls }} 次</div>
      </div>
      <div class="card">
        <div class="muted">Token 消耗</div>
        <div class="kpi">{{ Number(overview.summary.inputTokens || 0) + Number(overview.summary.outputTokens || 0) }}</div>
        <div class="muted">输入 {{ overview.summary.inputTokens }} · 输出 {{ overview.summary.outputTokens }}</div>
      </div>
      <div class="card">
        <div class="muted">平均耗时</div>
        <div class="kpi">{{ Math.round(Number(overview.summary.avgElapsedMs || 0)) }} ms</div>
        <div class="muted">日预算上限 {{ overview.budgets.dailyBudget }} / 限流 {{ overview.budgets.rpm }} RPM</div>
      </div>
    </section>

    <section v-if="overview" class="card stack">
      <h2>已配置供应商与熔断状态</h2>
      <p v-if="!overview.providers.length" class="muted">暂无已启用的供应商。</p>
      <table v-else class="table">
        <thead>
          <tr>
            <th>供应商</th>
            <th>模型</th>
            <th>能力</th>
            <th>允许数据类型</th>
            <th>数据政策</th>
            <th>日预算</th>
            <th>超时 / 并发</th>
            <th>熔断状态</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="p in overview.providers" :key="p.id">
            <td>{{ p.id }}</td>
            <td>{{ p.model }}</td>
            <td>{{ p.capabilities.join(', ') }}</td>
            <td>{{ p.allowedData.join(', ') }}</td>
            <td>{{ p.policy || '默认' }}</td>
            <td>{{ p.dailyBudget }}</td>
            <td>{{ p.timeoutMs }} ms / {{ p.concurrency }}</td>
            <td>{{ p.circuitState }}</td>
          </tr>
        </tbody>
      </table>
    </section>

    <section v-if="calls" class="card stack">
      <div class="bar">
        <h2>调用审计记录</h2>
        <button class="btn" :class="{ primary: pendingOnly }" @click="togglePending">
          {{ pendingOnly ? '查看全部调用' : '仅看费用待核对' }}
        </button>
      </div>
      <p v-if="!calls.items.length" class="muted">暂无调用记录。</p>
      <table v-else class="table">
        <thead>
          <tr>
            <th>时间</th>
            <th>任务 / 模板</th>
            <th>供应商 / 模型</th>
            <th>能力 / 数据类</th>
            <th>Token (入/出)</th>
            <th>费用 (确认/预留)</th>
            <th>耗时</th>
            <th>结果</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="c in calls.items" :key="c.id">
            <td>{{ formatTime(c.createdAt) }}</td>
            <td>{{ c.task }} / {{ c.templateVersion }}</td>
            <td>{{ c.provider }} · {{ c.model }}</td>
            <td>{{ c.capability }} · {{ c.dataType }}</td>
            <td>{{ c.inputTokens ?? '-' }} / {{ c.outputTokens ?? '-' }}</td>
            <td>{{ c.cost == null ? '待核对' : Number(c.cost).toFixed(4) }} ({{ Number(c.reserved).toFixed(4) }})</td>
            <td>{{ c.elapsedMs == null ? '-' : c.elapsedMs + ' ms' }}</td>
            <td>{{ c.failure || 'OK' }}</td>
          </tr>
        </tbody>
      </table>
      <PagerNav :page="calls" @change="load" />
    </section>
  </div>
</template>
