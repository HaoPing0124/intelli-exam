<script setup lang="ts">
import { ref, computed } from 'vue'
import { ElDialog } from 'element-plus'
import { download, upload } from '../api/questions'
import { post } from '../api/client'
import { useAction } from '../api/actions'
const props = defineProps<{ bankId: string }>()
const emit = defineEmits<{ saved: [] }>()
type Line = {
  row: number
  fields: string[]
  reason: string
  field: string
  duplicate: boolean
  warning: string
}
type Preview = { id: string; columns: string[]; lines: Line[]; confirmed: boolean }
const visible = ref(false),
  preview = ref<Preview>(),
  selected = ref<number[]>([]),
  editing = ref<Line>()
const { busy, run } = useAction()
const lines = computed(
  () => preview.value?.lines.filter((l) => selected.value.includes(l.row)) || [],
)
function show() {
  visible.value = true
  preview.value = undefined
  editing.value = undefined
  selected.value = []
}
function check(e: Event) {
  const target = e.target as HTMLInputElement
  const file = target.files?.[0]
  target.value = ''
  if (file)
    void run(async () => {
      preview.value = undefined
      editing.value = undefined
      const result = await upload<Preview>('/questions/import-preview?bankId=' + props.bankId, file)
      preview.value = result
      selected.value = result.lines
        .filter((l) => !l.duplicate && !l.reason && !l.warning)
        .map((l) => l.row)
    })
}
function submit() {
  return run(async () => {
    const data = { rows: lines.value.map(({ row, fields }) => ({ row, fields })) }
    await post('/imports/' + preview.value!.id + '/confirm', data)
    visible.value = false
    emit('saved')
  }, '所选题目已导入待审区')
}
defineExpose({ show })
</script>
<template>
  <ElDialog v-model="visible" title="导入题目" width="920px" :close-on-click-modal="false">
    <div class="stack">
      <div class="row">
        <label class="btn primary"
          >选择文件<input
            type="file"
            @change="check"
            accept=".xlsx,.doc,.docx,.pdf"
            :disabled="busy"
            hidden
        /></label>
        <button
          class="link"
          @click="run(() => download('/questions/template', '题目导入模板.xlsx'))"
        >
          下载 Excel 模板
        </button>
      </div>
      <p class="help-text">
        支持 XLSX、Word 和文本 PDF。选项用 A:内容|B:内容，答案用 A|B，多个知识点路径以 |
        分隔。简答题采分点用 名称:分值。文档提取的内容需逐行核对。
      </p>
      <p v-if="busy">正在处理，请稍候…</p>
      <p v-if="preview?.confirmed" class="alert">此文件已确认导入，无需重复操作。</p>
      <template v-else-if="preview">
        <div class="scroll" style="max-height: 310px">
          <table class="data">
            <thead>
              <tr>
                <th>导入</th>
                <th>行号</th>
                <th>题型</th>
                <th>题干</th>
                <th>原始预检结果</th>
                <th>核对</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="l in preview.lines" :key="l.row">
                <td>
                  <input
                    type="checkbox"
                    v-model="selected"
                    :value="l.row"
                    :aria-label="'选择第' + l.row + '行'"
                  />
                </td>
                <td>{{ l.row }}</td>
                <td>{{ l.fields[1] }}</td>
                <td>{{ l.fields[2].slice(0, 60) }}</td>
                <td :class="{ error: l.reason }">
                  {{
                    l.reason
                      ? l.field + ' · ' + l.reason
                      : l.duplicate
                        ? '疑似重复'
                        : l.warning || '可导入'
                  }}
                </td>
                <td><button class="link" @click="editing = l">修正</button></td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="grid two form" v-if="editing">
          <label v-for="(col, i) in preview.columns" :key="col"
            >{{ col }}<input v-model="editing.fields[i]"
          /></label>
        </div>
        <div class="bar">
          <p>已选 {{ selected.length }} / {{ preview.lines.length }}，提交时会重新校验。</p>
          <button class="btn primary" :disabled="busy || !lines.length" @click="submit">
            确认导入
          </button>
        </div>
      </template>
    </div></ElDialog
  >
</template>
