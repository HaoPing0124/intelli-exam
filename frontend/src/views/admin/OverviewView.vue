<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  PhUsersThree,
  PhCheckCircle,
  PhDevices,
  PhArrowClockwise,
  PhArrowUpRight,
} from '@phosphor-icons/vue'
import { get } from '../../api/client'
import { formatTime, useAction } from '../../api/actions'
import { useAuth } from '../../stores/auth'
interface Overview {
  accounts: number
  active: number
  sessions: number
  loginTrend: { day: string; success: number; failure: number }[]
  roles: { name: string; total: number }[]
  serverTime: string
}
const auth = useAuth()
const summary = ref<Overview>()
const { run, error, busy } = useAction()
const load = () =>
  run(async () => {
    summary.value = await get('/system/overview')
  })
onMounted(load)
const days = computed(() =>
  Array.from({ length: 7 }, (_, i) => {
    const data = summary.value
    const day = new Date(
      Date.parse(data?.serverTime || new Date().toISOString()) - (6 - i) * 86400000,
    )
      .toISOString()
      .slice(0, 10)
    const item = data?.loginTrend.find((x) => x.day === day)
    return item || { day, success: 0, failure: 0 }
  }),
)
const peak = computed(() => Math.max(1, ...days.value.map((d) => d.success + d.failure)))
const stats = computed(() => [
  { title: '全部账号', value: summary.value?.accounts, icon: PhUsersThree },
  { title: '已启用账号', value: summary.value?.active, icon: PhCheckCircle },
  { title: '未过期会话', value: summary.value?.sessions, icon: PhDevices },
])
</script>
<template>
  <div class="heading">
    <div>
      <h1>运行总览</h1>
      <p v-if="summary">更新于 {{ formatTime(summary.serverTime) }}</p>
    </div>
    <button class="btn" :disabled="busy" @click="load"><PhArrowClockwise />刷新数据</button>
  </div>
  <p v-if="error" class="alert error">{{ error }}</p>
  <div class="stack" v-if="summary">
    <section class="metrics">
      <article v-for="s in stats" :key="s.title">
        <component :is="s.icon" :size="28" weight="duotone" />
        <div>
          <p>{{ s.title }}</p>
          <strong>{{ s.value }}</strong>
        </div>
      </article>
    </section>
    <div class="grid split">
      <article class="panel">
        <div class="bar">
          <div>
            <h2>登录趋势</h2>
            <p>最近 7 个自然日 · UTC</p>
          </div>
          <small><i></i> 成功 &nbsp;<i class="fail"></i> 失败</small>
        </div>
        <div class="trend">
          <div
            v-for="d in days"
            :key="d.day"
            :title="d.day + ' 成功 ' + d.success + ' 次，失败 ' + d.failure + ' 次'"
          >
            <small>{{ d.success + d.failure }}</small><i
              class="fail"
              :style="{ height: (d.failure / peak) * 75 + '%' }"
            ></i
            ><i :style="{ height: (d.success / peak) * 75 + '%' }"></i
            ><time>{{ d.day.slice(5).replace('-', '/') }}</time>
          </div>
        </div>
      </article>
      <article class="panel">
        <div class="bar">
          <h2>角色分布</h2>
          <RouterLink class="link" v-if="auth.has('user.manage')" to="/admin/users"
            >管理账号 <PhArrowUpRight
          /></RouterLink>
        </div>
        <div class="role" v-for="r in summary.roles" :key="r.name">
          <p>
            {{ r.name }}<b>{{ r.total }}</b>
          </p>
          <div><i :style="{ width: (100 * r.total) / summary.accounts + '%' }"></i></div>
        </div>
      </article>
    </div>
  </div>
  <div class="empty" v-else-if="busy">正在汇总账号和登录记录…</div>
</template>
<style scoped>
.metrics {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  background: #103752;
  color: #e6f3f9;
  border-radius: 16px;
  padding: 28px 0;
}
.metrics article {
  display: flex;
  gap: 18px;
  padding-inline: clamp(18px, 3vw, 52px);
  border-right: 1px solid #ffffff32;
}
.metrics article:last-child {
  border: 0;
}
.metrics svg {
  color: #82e2d5;
}
.metrics p {
  font-size: 14px;
}
.metrics strong {
  font-size: 36px;
  color: white;
  font-weight: 650;
}
i {
  display: inline-block;
  background: #16877c;
  border-radius: 2px;
  width: 10px;
  height: 10px;
}
.fail {
  background: #d8a04b;
}
.trend {
  height: 254px;
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  background: repeating-linear-gradient(#e7eef1 0 1px, transparent 1px 55px);
}
.trend > div {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: end;
}
.trend i {
  width: clamp(15px, 3vw, 36px);
}
.trend small {
  margin-bottom: 6px;
}
time {
  font-size: 12px;
  color: var(--muted);
  margin-top: 8px;
}
.role {
  margin: 18px 0;
}
.role p {
  display: flex;
  justify-content: space-between;
  font-size: 14px;
}
.role > div {
  margin-top: 6px;
  display: flex;
  background: #edf2f6;
  border-radius: 6px;
}
.role i {
  height: 7px;
  border-radius: 6px;
}
@media (max-width: 640px) {
  .metrics article {
    padding: 0 10px;
  }
  .metrics svg {
    display: none;
  }
  .metrics p {
    font-size: 12px;
  }
  .metrics strong {
    font-size: 26px;
  }
  .metrics {
    padding: 16px 0;
  }
  time {
    font-size: 10px;
  }
}
</style>
