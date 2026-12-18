<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElDrawer } from 'element-plus'
import { PhPlus, PhTrash, PhImage } from '@phosphor-icons/vue'
import { type Point, outline } from '../api/courses'
import {
  type Draft,
  type Question,
  asDraft,
  blankQuestion,
  newCriterion,
  upload,
  kinds,
  levels,
} from '../api/questions'
import { post, put } from '../api/client'
import { useAction, confirmAction } from '../api/actions'
import RichEditor from './RichEditor.vue'
import QuestionPreview from './QuestionPreview.vue'
import PrivateImage from './PrivateImage.vue'
const props = defineProps<{
  courseId: string
  bankId: string
  points: Point[]
  draftMode?: boolean
}>()
const emit = defineEmits<{ saved: [draft: Draft] }>()
const q = ref(blankQuestion('')),
  id = ref(''),
  visible = ref(false),
  preview = ref(false)
const { run, busy } = useAction()
const tree = computed(() => outline(props.points))
function show(item?: Question, draft?: Draft) {
  id.value = item?.id || ''
  q.value = item
    ? asDraft(item)
    : draft
      ? JSON.parse(JSON.stringify(draft))
      : blankQuestion(props.bankId)
  visible.value = true
  preview.value = false
}
const cryptoKey = () => crypto.randomUUID()
function reset() {
  const v = q.value
  v.options =
    v.kind === 'TRUE_FALSE'
      ? [
          { id: 'T', content: '正确' },
          { id: 'F', content: '错误' },
        ]
      : ['SINGLE', 'MULTIPLE'].includes(v.kind)
        ? blankQuestion(v.bankId).options
        : []
  v.correct = v.kind === 'FILL' ? [''] : []
  v.rubric = v.kind === 'SHORT' ? [newCriterion(v.points)] : []
  v.partialCredit = false
  v.referenceText = ''
}
function choose(key: string) {
  const a = q.value.correct
  q.value.correct =
    q.value.kind === 'MULTIPLE'
      ? a.includes(key)
        ? a.filter((x) => x !== key)
        : [...a, key]
      : [key]
}
function remove(i: number) {
  const option = q.value.options.splice(i, 1)[0]
  q.value.correct = q.value.correct.filter((key) => key !== option.id)
}
function image(e: Event) {
  const target = e.target as HTMLInputElement
  const file = target.files?.[0]
  if (file)
    void run(async () => {
      q.value.fileIds.push(await upload<string>('/files/images?courseId=' + props.courseId, file))
    })
  target.value = ''
}
function save() {
  return run(
    async () => {
      const data = q.value
      if (data.kind === 'FILL') data.referenceText = data.correct.join('；')
      if (!props.draftMode) {
        if (id.value) await put('/questions/' + id.value, data)
        else await post('/questions', data)
      }
      visible.value = false
      emit('saved', data)
    },
    props.draftMode ? '已更新草稿' : '已保存新版本，等待审核',
  )
}
async function close(done: () => void) {
  if (!busy.value && (await confirmAction('未保存的更改会丢失，确定退出编辑？'))) done()
}
defineExpose({ show, visible })
</script>
<template>
  <ElDrawer
    v-model="visible"
    :title="id ? '编辑题目 · 新版本' : draftMode ? '编辑 AI 草稿' : '新建题目'"
    size="min(790px,100%)"
    :close-on-click-modal="false"
    destroy-on-close
    :before-close="close"
  >
    <QuestionPreview v-if="preview" :item="q" />
    <form v-else class="form" id="question-edit" @submit.prevent="save">
      <div class="grid three">
        <label
          >题型<select v-model="q.kind" @change="reset">
            <option v-for="(name, k) in kinds" :key="k" :value="k">{{ name }}</option>
          </select></label
        >
        <label
          >难度<select v-model="q.difficulty">
            <option v-for="(name, k) in levels" :key="k" :value="k">{{ name }}</option>
          </select></label
        >
        <label
          >分值<input type="number" v-model.number="q.points" min=".01" step=".01" required
        /></label>
      </div>
      <div class="field">题干<RichEditor label="题干" v-model="q.stem" /></div>
      <div class="actions">
        <label class="btn"
          ><PhImage />添加配图<input
            type="file"
            hidden
            accept="image/png,image/jpeg"
            @change="image" /></label
        ><small>PNG / JPEG，每张最多 5 MB</small>
      </div>
      <div v-for="(file, i) in q.fileIds" :key="file">
        <PrivateImage :id="file" /><button
          type="button"
          class="link danger"
          @click="q.fileIds.splice(i, 1)"
        >
          移除配图
        </button>
      </div>
      <div v-if="q.options.length" class="stack">
        <b>选项与答案 <small>勾选正确项</small></b>
        <div v-for="(o, i) in q.options" :key="o.id" class="row">
          <label class="check"
            ><input
              :type="q.kind === 'MULTIPLE' ? 'checkbox' : 'radio'"
              :checked="q.correct.includes(o.id)"
              @change="choose(o.id)"
              :aria-label="'正确答案' + String.fromCharCode(65 + i)"
            />{{ String.fromCharCode(65 + i) }}</label
          >
          <input
            v-model="o.content"
            style="flex: 1"
            required
            :aria-label="'选项' + String.fromCharCode(65 + i)"
            :disabled="q.kind === 'TRUE_FALSE'"
          />
          <button
            type="button"
            class="icon"
            :disabled="q.options.length <= 2"
            @click="remove(i)"
            title="移除选项"
          >
            <PhTrash />
          </button>
        </div>
        <div class="bar">
          <button
            type="button"
            v-if="q.kind !== 'TRUE_FALSE'"
            class="link"
            :disabled="q.options.length >= 12"
            @click="q.options.push({ id: cryptoKey(), content: '' })"
          >
            <PhPlus /> 增加选项
          </button>
          <label v-if="q.kind === 'MULTIPLE'" class="check"
            ><input type="checkbox" v-model="q.partialCredit" />少选按比例得分</label
          >
        </div>
      </div>
      <template v-if="q.kind === 'SHORT'">
        <label>参考答案<textarea v-model="q.referenceText" required></textarea></label>
        <div class="bar">
          <b
            >采分点 · 合计 {{ q.rubric.reduce((n, r) => n + Number(r.points), 0) }} /
            {{ q.points }} 分</b
          ><button class="link" type="button" @click="q.rubric.push(newCriterion())">
            添加采分点
          </button>
        </div>
        <div class="panel stack" v-for="(r, i) in q.rubric" :key="r.id">
          <div class="grid two">
            <label>标准<input v-model="r.label" required /></label
            ><label
              >分值<input type="number" v-model.number="r.points" step=".01" min=".01" required
            /></label>
          </div>
          <label class="field">等价表述<input v-model="r.equivalents" /></label>
          <div class="grid two">
            <label>扣分触发条件<input v-model="r.deduction" /></label
            ><label
              >扣分上限<input v-model.number="r.maxDeduction" type="number" min="0" step=".01"
            /></label>
          </div>
          <button
            type="button"
            class="link danger"
            :disabled="q.rubric.length < 2"
            @click="q.rubric.splice(i, 1)"
          >
            移除本项
          </button>
        </div>
      </template>
      <template v-if="q.kind === 'FILL'">
        <label v-for="(_, i) in q.correct" :key="i"
          >第 {{ i + 1 }} 空<input v-model="q.correct[i]" required
        /></label>
        <div class="actions">
          <button type="button" class="link" @click="q.correct.push('')">添加一空</button
          ><button
            type="button"
            class="link"
            :disabled="q.correct.length <= 1"
            @click="q.correct.pop()"
          >
            减少一空
          </button>
        </div>
      </template>
      <div class="field">解析<RichEditor label="解析" v-model="q.explanation" /></div>
      <div v-if="tree.length" class="field">
        关联知识点
        <div class="grid two">
          <label class="check" v-for="p in tree" :key="p.id"
            ><input type="checkbox" v-model="q.pointIds" :value="p.id" />{{ p.path }}</label
          >
        </div>
      </div>
      <div class="grid two">
        <label>来源<input v-model="q.source" maxlength="500" /></label
        ><label>外部题号<input v-model="q.externalNo" maxlength="80" /></label>
      </div>
    </form>
    <template #footer
      ><div class="bar">
        <button class="btn" @click="preview = !preview">
          {{ preview ? '继续编辑' : '预览题目' }}
        </button>
        <button
          class="btn primary"
          v-if="!preview"
          type="submit"
          form="question-edit"
          :disabled="busy"
        >
          {{ draftMode ? '更新草稿' : '保存待审核' }}
        </button>
      </div></template
    >
  </ElDrawer>
</template>
