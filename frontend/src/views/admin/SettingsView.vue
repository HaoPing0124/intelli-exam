<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { get, put } from '../../api/client'
import { useAction } from '../../api/actions'
interface Setting {
  configKey: string
  configValue: string
  description: string
  version: number
}
const settings = ref<Setting[]>([])
const { busy, run } = useAction()
async function load() {
  settings.value = await get('/system/settings')
}
onMounted(() => run(load))
const save = (s: Setting) =>
  run(async () => {
    await put('/system/settings/' + s.configKey, { value: s.configValue, version: s.version })
    s.version++
  }, '已保存')
</script>
<template>
  <div class="heading">
    <h1>系统设置</h1>
    <button class="btn" @click="run(load)">重新读取</button>
  </div>
  <section class="panel stack narrow">
    <form v-for="s in settings" :key="s.configKey" @submit.prevent="save(s)" class="form">
      <label
        >{{ s.description
        }}<span class="row"
          ><input style="flex: 1" v-model="s.configValue" /><button class="btn" :disabled="busy">
            保存
          </button></span
        ></label
      >
    </form>
  </section>
</template>
