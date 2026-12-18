<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { get, type Page } from '../../api/client'
import { useAction, formatTime } from '../../api/actions'
import PagerNav from '../../components/PagerNav.vue'
interface Log {
  id: string
  displayName?: string
  action: string
  target: string
  details: string
  success: boolean
  createdAt: string
  traceId: string
}
const rows = ref<Page<Log>>(),
  kind = ref('operation')
const { busy, run, error } = useAction()
function load(page = 1, type = kind.value) {
  return run(async () => {
    rows.value = await get('/system/logs', { type, page })
    kind.value = type
  })
}
onMounted(() => load())
</script>
<template>
  <div class="heading">
    <h1>审计日志</h1>
    <div class="segment">
      <button
        v-for="(title, k) in { operation: '操作记录', login: '登录记录' }"
        :key="k"
        :class="{ chosen: kind === k }"
        @click="load(1, k)"
      >
        {{ title }}
      </button>
    </div>
  </div>
  <section class="sheet">
    <div class="scroll">
      <table class="data">
        <thead>
          <tr>
            <th>时间</th>
            <th>操作人</th>
            <th>操作</th>
            <th v-if="kind === 'operation'">变更摘要</th>
            <th>追踪号</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="r in rows?.items" :key="r.id">
            <td>{{ formatTime(r.createdAt) }}</td>
            <td>{{ r.displayName || '未匹配账号' }}</td>
            <td v-if="kind === 'operation'">
              {{ r.action }}<small>对象 {{ r.target }}</small>
            </td>
            <td v-else>
              <span class="tag" :class="{ bad: !r.success }">{{
                r.success ? '成功' : '失败'
              }}</span>
            </td>
            <td v-if="kind === 'operation'">{{ r.details }}</td>
            <td>
              <small>{{ r.traceId }}</small>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <div v-if="!rows?.total" class="empty">{{ busy ? '正在读取…' : error || '暂无日志' }}</div>
    <PagerNav :page="rows" @change="load" />
  </section>
</template>
