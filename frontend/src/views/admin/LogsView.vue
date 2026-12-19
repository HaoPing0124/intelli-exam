<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { PhClipboardText, PhArrowsClockwise } from '@phosphor-icons/vue'
import { get, type Page } from '../../api/client'
import { useAction, formatTime } from '../../api/actions'
import PagerNav from '../../components/PagerNav.vue'
import BenchoSegmented from '../../components/BenchoSegmented.vue'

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

const rows = ref<Page<Log>>()
const kind = ref<'operation' | 'login'>('operation')
const hasScopeSlot = ref(typeof document !== 'undefined' && Boolean(document.getElementById('ie-scope-slot')))
const { busy, run, error } = useAction()

const kindOptions = [
  { label: '操作记录', value: 'operation' },
  { label: '登录记录', value: 'login' },
]

function load(page = 1, type: 'operation' | 'login' = kind.value) {
  return run(async () => {
    rows.value = await get('/system/logs', { type, page })
    kind.value = type
  })
}

onMounted(() => {
  hasScopeSlot.value = Boolean(document.getElementById('ie-scope-slot'))
  load()
})
</script>

<template>
  <section class="ui-page">
    <Teleport to="#ie-scope-slot" :disabled="!hasScopeSlot">
      <div class="ie-scope-bar">
        <BenchoSegmented
          :model-value="kind"
          :options="kindOptions"
          @update:model-value="(v) => load(1, v as 'operation' | 'login')"
        />
        <button class="ui-btn ui-btn-accent" type="button" :disabled="busy" @click="load(1, kind)">
          <PhArrowsClockwise :size="15" :class="{ 'ie-spin': busy }" />
          <span>刷新日志</span>
        </button>
      </div>
    </Teleport>

    <div class="ie-asym">
      <div class="ie-main">
        <div class="ie-ticker">
          <div class="ie-ticker-left">
            <span class="ie-ticker-dot" />
            <strong class="ie-ticker-hi">
              {{ kind === 'operation' ? '系统操作审计' : '身份登录审计' }} · 共 {{ rows?.total ?? 0 }} 条
            </strong>
            <span>全链路附带 TraceID 追踪号，关键变更不可篡改留痕</span>
          </div>
        </div>

        <section class="ui-card">
          <div v-if="busy && !rows" class="stack" style="gap: 8px">
            <div v-for="i in 5" :key="i" class="ie-skeleton" style="height: 40px; border-radius: 12px" />
          </div>

          <div v-else-if="rows?.items.length" class="ie-well">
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
                  <tr v-for="r in rows.items" :key="r.id">
                    <td class="muted tabular-nums">{{ formatTime(r.createdAt) }}</td>
                    <td><strong>{{ r.displayName || '未匹配账号' }}</strong></td>
                    <td v-if="kind === 'operation'">
                      <strong>{{ r.action }}</strong>
                      <small class="muted" style="display: block">对象 {{ r.target }}</small>
                    </td>
                    <td v-else>
                      <span class="tag" :class="r.success ? 'ok' : 'danger'">
                        {{ r.success ? '成功' : '失败' }}
                      </span>
                    </td>
                    <td v-if="kind === 'operation'">{{ r.details }}</td>
                    <td>
                      <small class="muted" style="font-family: ui-monospace, monospace">{{ r.traceId }}</small>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>

          <div v-else class="empty">{{ busy ? '正在读取…' : error || '暂无日志' }}</div>
          <PagerNav :page="rows" @change="load" />
        </section>
      </div>

      <aside class="ie-vpanel">
        <div class="ie-vp-head">
          <span class="ie-vp-tag">
            <PhClipboardText :size="14" weight="duotone" />
            <span>审计追踪纵览</span>
          </span>
        </div>

        <div>
          <span class="ie-vp-eyebrow">智考云 · 安全合规日志</span>
          <h2 class="ie-vp-title">每次操作，全程可溯。</h2>
          <div class="ie-vp-num-row">
            <strong class="tabular-nums">{{ rows?.total ?? 0 }}</strong>
            <span>条{{ kind === 'operation' ? '操作' : '登录' }}记录</span>
          </div>
        </div>

        <div class="ie-vp-list">
          <div class="ie-vp-item">
            <div class="ie-vp-item-top">
              <strong>当前视图</strong>
              <span>{{ kind === 'operation' ? '管理与业务操作' : '账号登录鉴权' }}</span>
            </div>
          </div>
          <div class="ie-vp-item">
            <div class="ie-vp-item-top">
              <strong>分页位置</strong>
              <span class="tabular-nums">第 {{ rows?.page ?? 1 }} 页 · 每页 {{ rows?.size ?? 20 }} 条</span>
            </div>
          </div>
        </div>

        <div class="ie-vp-foot">
          <button
            class="ie-vp-btn ie-vp-btn-white"
            type="button"
            @click="load(1, kind === 'operation' ? 'login' : 'operation')"
          >
            切至{{ kind === 'operation' ? '登录记录' : '操作记录' }}
          </button>
          <button class="ie-vp-btn ie-vp-btn-glass" type="button" :disabled="busy" @click="load(1, kind)">
            刷新 →
          </button>
        </div>
      </aside>
    </div>
  </section>
</template>
