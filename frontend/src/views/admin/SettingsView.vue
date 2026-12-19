<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { PhSlidersHorizontal, PhArrowsClockwise, PhCheck } from '@phosphor-icons/vue'
import { get, put } from '../../api/client'
import { useAction } from '../../api/actions'

interface Setting {
  configKey: string
  configValue: string
  description: string
  version: number
}

const settings = ref<Setting[]>([])
const hasScopeSlot = ref(typeof document !== 'undefined' && Boolean(document.getElementById('ie-scope-slot')))
const { busy, run } = useAction()

async function load() {
  settings.value = await get('/system/settings')
}

onMounted(() => {
  hasScopeSlot.value = Boolean(document.getElementById('ie-scope-slot'))
  run(load)
})

const save = (s: Setting) =>
  run(async () => {
    await put('/system/settings/' + s.configKey, { value: s.configValue, version: s.version })
    s.version++
  }, '已保存')
</script>

<template>
  <section class="ui-page">
    <Teleport to="#ie-scope-slot" :disabled="!hasScopeSlot">
      <div class="ie-scope-bar">
        <button class="ui-btn ui-btn-accent" type="button" :disabled="busy" @click="run(load)">
          <PhArrowsClockwise :size="15" :class="{ 'ie-spin': busy }" />
          <span>重新读取</span>
        </button>
      </div>
    </Teleport>

    <div class="ie-asym">
      <div class="ie-main">
        <div class="ie-ticker">
          <div class="ie-ticker-left">
            <span class="ie-ticker-dot" />
            <strong class="ie-ticker-hi">共 {{ settings.length }} 项全局运行配置</strong>
            <span>每项配置均启用乐观锁版本校验，避免多人同时修改覆盖</span>
          </div>
        </div>

        <div v-if="busy && !settings.length" class="stack">
          <div v-for="i in 4" :key="i" class="ie-skeleton" style="height: 92px; border-radius: 22px" />
        </div>

        <div v-else class="stack ie-stagger">
          <form
            v-for="s in settings"
            :key="s.configKey"
            class="ui-card ui-card-interactive setting-card"
            @submit.prevent="save(s)"
          >
            <div class="setting-top">
              <div>
                <h3>{{ s.description }}</h3>
                <small class="setting-key">{{ s.configKey }}</small>
              </div>
              <span class="tag neutral tabular-nums">v{{ s.version }}</span>
            </div>
            <div class="row">
              <input v-model="s.configValue" class="ui-input" style="flex: 1" />
              <button class="btn primary" :disabled="busy">
                <PhCheck :size="14" /> 保存配置
              </button>
            </div>
          </form>
        </div>
      </div>

      <aside class="ie-vpanel">
        <div class="ie-vp-head">
          <span class="ie-vp-tag">
            <PhSlidersHorizontal :size="14" weight="duotone" />
            <span>配置中心纵览</span>
          </span>
        </div>

        <div>
          <span class="ie-vp-eyebrow">智考云 · 参数治理</span>
          <h2 class="ie-vp-title">全局参数，即时生效。</h2>
          <div class="ie-vp-num-row">
            <strong class="tabular-nums">{{ settings.length }}</strong>
            <span>项受控配置</span>
          </div>
        </div>

        <div class="ie-vp-list">
          <div class="ie-vp-item">
            <div class="ie-vp-item-top">
              <strong>并发保护</strong>
              <span>乐观锁版本号</span>
            </div>
          </div>
          <div class="ie-vp-item">
            <div class="ie-vp-item-top">
              <strong>审计留痕</strong>
              <span>自动写入操作日志</span>
            </div>
          </div>
        </div>

        <div class="ie-vp-foot">
          <button class="ie-vp-btn ie-vp-btn-white" type="button" :disabled="busy" @click="run(load)">
            重新读取
          </button>
          <RouterLink class="ie-vp-btn ie-vp-btn-glass" to="/admin/logs">
            查看日志 →
          </RouterLink>
        </div>
      </aside>
    </div>
  </section>
</template>

<style scoped>
.setting-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 18px 22px;
}

.setting-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.setting-top h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--ink);
}

.setting-key {
  font-size: 11.5px;
  color: var(--muted);
  font-family: ui-monospace, SFMono-Regular, monospace;
}
</style>
