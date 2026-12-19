<template>
  <section class="page">
    <header class="page-head">
      <div>
        <h1 class="page-title">AI 备课与课件溯源出题</h1>
        <p class="page-sub">
          上传课程课件并切分索引，基于授权片段检索与严格引文校验生成待审核题目草稿，人工审核通过后入库。
        </p>
      </div>
      <div class="head-controls">
        <select v-model="courseId" class="input">
          <option v-for="c in choices" :key="c.id" :value="c.id">{{ c.name }}</option>
        </select>
        <button class="btn" type="button" :disabled="busy" @click="reloadAll">刷新</button>
      </div>
    </header>

    <p v-if="notice" class="banner ok">{{ notice }}</p>
    <p v-if="error" class="banner warn">{{ error }}</p>

    <div class="grid-two">
      <section class="panel">
        <header class="panel-head">
          <h2>课件库（R18 私有存储与版本检索）</h2>
          <span class="meta">仅对本课程有效；删除/撤回后立即不可检索</span>
        </header>

        <form class="upload-row" @submit.prevent="uploadMaterial">
          <input v-model="uploadTitle" class="input" placeholder="课件标题（可选，默认文件名）" />
          <input ref="fileInput" type="file" accept=".pdf,.doc,.docx,.ppt,.pptx" @change="onFile" />
          <button class="btn primary" type="submit" :disabled="uploading || !pickedFile || !courseId">
            {{ uploading ? '索引中…' : '上传并索引' }}
          </button>
        </form>

        <div v-if="!materials.length" class="empty">当前课程暂无有效课件</div>
        <table v-else class="table">
          <thead>
            <tr>
              <th>标题 / 文件</th>
              <th>版本</th>
              <th>分片数</th>
              <th>索引模式</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="m in materials" :key="m.id">
              <td>
                <strong>{{ m.title }}</strong>
                <div class="sub">{{ m.fileName }}</div>
              </td>
              <td>v{{ m.versionNo ?? 1 }}</td>
              <td>{{ m.chunkCount ?? 0 }}</td>
              <td>{{ m.embeddingModel ? 'VECTOR' : 'LEXICAL' }}</td>
              <td>
                <button class="btn danger sm" type="button" @click="revokeMaterial(m)">撤回删除</button>
              </td>
            </tr>
          </tbody>
        </table>

        <div class="search-box">
          <h3>片段检索验证</h3>
          <div class="row">
            <input
              v-model="searchQuery"
              class="input"
              placeholder="输入知识点或关键词检索已索引课件片段"
              @keyup.enter="runSearch"
            />
            <button class="btn" type="button" :disabled="searching || !searchQuery.trim()" @click="runSearch">
              {{ searching ? '检索中…' : '检索' }}
            </button>
          </div>
          <p v-if="searchMode" class="meta">检索模式：{{ searchMode }}（命中 {{ hits.length }} 条）</p>
          <ul v-if="hits.length" class="hit-list">
            <li v-for="h in hits" :key="h.chunkId" class="hit-item">
              <div class="hit-head">
                <strong>{{ h.title || '课件片段' }}</strong>
                <span class="badge">{{ h.location }}</span>
                <span class="meta">相关度 {{ h.score.toFixed(3) }}</span>
              </div>
              <p class="hit-text">{{ h.content }}</p>
            </li>
          </ul>
        </div>
      </section>

      <section class="panel">
        <header class="panel-head">
          <h2>AI 溯源出题（R10 草稿审核入库）</h2>
          <span class="meta">每题附带课件原句引文，审核通过后进入正式题库</span>
        </header>

        <form class="gen-form" @submit.prevent="generateDrafts">
          <label class="field">
            <span>目标题库</span>
            <select v-model="bankId" class="input" required>
              <option value="" disabled>请选择题库</option>
              <option v-for="b in banks" :key="b.id" :value="b.id">{{ b.name }}</option>
            </select>
          </label>
          <div class="row">
            <label class="field">
              <span>题型</span>
              <select v-model="genKind" class="input">
                <option value="SINGLE">单选题</option>
                <option value="MULTIPLE">多选题</option>
                <option value="TRUE_FALSE">判断题</option>
                <option value="SHORT">简答题</option>
              </select>
            </label>
            <label class="field">
              <span>难度</span>
              <select v-model="genDifficulty" class="input">
                <option value="EASY">简单</option>
                <option value="MEDIUM">中等</option>
                <option value="HARD">困难</option>
              </select>
            </label>
            <label class="field">
              <span>检索片段数</span>
              <input v-model.number="genTopK" class="input" type="number" min="1" max="10" />
            </label>
          </div>
          <label class="field">
            <span>出题主题 / 考察要点</span>
            <textarea
              v-model="genQuery"
              class="input"
              rows="2"
              placeholder="例如：操作系统死锁产生的四个必要条件与银行家算法"
            />
          </label>
          <div class="row">
            <button
              class="btn primary"
              type="submit"
              :disabled="generating || !courseId || !bankId || !genQuery.trim()"
            >
              {{ generating ? '生成草稿中…' : '基于课件生成草稿' }}
            </button>
          </div>
        </form>

        <div class="drafts-head">
          <h3>题目草稿箱（{{ drafts.length }}）</h3>
          <select v-model="statusFilter" class="input sm-select" @change="loadDrafts">
            <option value="">全部状态</option>
            <option value="DRAFT">待审核</option>
            <option value="APPROVED">已入库</option>
            <option value="REJECTED">已驳回</option>
          </select>
        </div>

        <div v-if="!drafts.length" class="empty">暂无 AI 生成草稿</div>
        <div v-else class="draft-list">
          <article v-for="d in drafts" :key="d.id" class="draft-card">
            <header class="draft-top">
              <div>
                <span class="badge">{{ kindLabel[d.kind] || d.kind }}</span>
                <span class="badge">{{ d.difficulty }}</span>
                <span class="badge">{{ d.payload?.points ?? 2 }} 分</span>
                <span class="badge" :class="d.status.toLowerCase()">{{ statusLabel[d.status] }}</span>
              </div>
              <span v-if="d.duplicateWarning" class="warn-tag">检测到相似题干，入库前请核对</span>
            </header>

            <div v-if="editingId === d.id" class="edit-box">
              <label class="field">
                <span>题干</span>
                <textarea v-model="editForm.stem" class="input" rows="3" />
              </label>
              <label class="field">
                <span>参考答案 / 解析</span>
                <textarea v-model="editForm.explanation" class="input" rows="2" />
              </label>
              <div class="row">
                <button class="btn primary sm" type="button" @click="saveEdit(d)">保存修改</button>
                <button class="btn sm" type="button" @click="editingId = ''">取消</button>
              </div>
            </div>
            <div v-else>
              <p class="stem">{{ d.payload?.stem || '（草稿题干待补充）' }}</p>
              <ul v-if="d.payload?.options?.length" class="opts">
                <li v-for="opt in d.payload.options" :key="opt.id">
                  <strong>{{ opt.id }}.</strong> {{ opt.content }}
                  <span v-if="d.payload?.correct?.includes(opt.id)" class="correct-tag">（正确答案）</span>
                </li>
              </ul>
              <p v-if="d.payload?.referenceText" class="meta"><strong>参考答案：</strong>{{ d.payload.referenceText }}</p>
              <p v-if="d.payload?.explanation" class="meta"><strong>解析：</strong>{{ d.payload.explanation }}</p>
            </div>

            <div v-if="d.citations?.length" class="citations">
              <div class="meta"><strong>课件溯源引文（{{ d.citations.length }} 条）：</strong></div>
              <div v-for="(c, idx) in d.citations" :key="idx" class="cite-row">
                <span class="badge">{{ c.title || '课件' }} · {{ c.location || c.chunkId }}</span>
                <span v-if="c.accessible === false" class="warn-tag">（原课件已撤权，出处不可访问）</span>
                <span v-else>“{{ c.quoteText || c.quote }}”</span>
              </div>
            </div>

            <footer v-if="d.status === 'DRAFT'" class="draft-actions">
              <button class="btn sm" type="button" @click="startEdit(d)">编辑</button>
              <button class="btn primary sm" type="button" @click="approveDraft(d)">审核通过并入库</button>
              <button class="btn danger sm" type="button" @click="rejectDraft(d)">驳回</button>
            </footer>
          </article>
        </div>
      </section>
    </div>
  </section>
</template>

<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { get } from '../../api/client'
import { describeError } from '../../api/actions'
import { useCourses, type Bank } from '../../api/courses'
import {
  materialApi,
  questionGenApi,
  type GeneratedDraftRow,
  type MaterialChunkHit,
  type MaterialItem,
} from '../../api/ai'

const { choices, courseId } = useCourses()
const banks = ref<Bank[]>([])
const bankId = ref('')
const materials = ref<MaterialItem[]>([])
const drafts = ref<GeneratedDraftRow[]>([])
const hits = ref<MaterialChunkHit[]>([])
const searchMode = ref('')

const busy = ref(false)
const uploading = ref(false)
const searching = ref(false)
const generating = ref(false)
const notice = ref('')
const error = ref('')

const uploadTitle = ref('')
const pickedFile = ref<File | null>(null)
const fileInput = ref<HTMLInputElement | null>(null)
const searchQuery = ref('')

const genKind = ref<'SINGLE' | 'MULTIPLE' | 'TRUE_FALSE' | 'SHORT'>('SINGLE')
const genDifficulty = ref<'EASY' | 'MEDIUM' | 'HARD'>('MEDIUM')
const genTopK = ref(5)
const genQuery = ref('')
const statusFilter = ref('')

const editingId = ref('')
const editForm = reactive({
  stem: '',
  explanation: '',
})

const kindLabel: Record<string, string> = {
  SINGLE: '单选',
  MULTIPLE: '多选',
  TRUE_FALSE: '判断',
  SHORT: '简答',
}
const statusLabel: Record<string, string> = {
  DRAFT: '待审核',
  APPROVED: '已入库',
  REJECTED: '已驳回',
}

function onFile(ev: Event) {
  const input = ev.target as HTMLInputElement
  pickedFile.value = input.files?.[0] || null
}

async function loadBanks() {
  if (!courseId.value) return
  banks.value = await get<Bank[]>('/question-banks', { courseId: courseId.value })
  if (!banks.value.some((b) => b.id === bankId.value)) {
    bankId.value = banks.value[0]?.id || ''
  }
}

async function loadMaterials() {
  if (!courseId.value) return
  materials.value = await materialApi.list(courseId.value)
}

async function loadDrafts() {
  if (!courseId.value) return
  drafts.value = await questionGenApi.listDrafts(courseId.value, statusFilter.value || undefined)
}

async function reloadAll() {
  if (!courseId.value) return
  busy.value = true
  error.value = ''
  try {
    await Promise.all([loadBanks(), loadMaterials(), loadDrafts()])
  } catch (e) {
    error.value = describeError(e)
  } finally {
    busy.value = false
  }
}

watch(courseId, () => {
  hits.value = []
  searchMode.value = ''
  reloadAll()
})

async function uploadMaterial() {
  if (!courseId.value || !pickedFile.value) return
  uploading.value = true
  error.value = ''
  notice.value = ''
  try {
    await materialApi.upload(courseId.value, pickedFile.value, {
      title: uploadTitle.value.trim() || undefined,
    })
    uploadTitle.value = ''
    pickedFile.value = null
    if (fileInput.value) fileInput.value.value = ''
    notice.value = '课件上传并切分索引完成'
    await loadMaterials()
  } catch (e) {
    error.value = describeError(e)
  } finally {
    uploading.value = false
  }
}

async function revokeMaterial(m: MaterialItem) {
  error.value = ''
  notice.value = ''
  try {
    await materialApi.revoke(m.id)
    notice.value = `已撤回课件「${m.title}」，关联片段已停止检索`
    await loadMaterials()
  } catch (e) {
    error.value = describeError(e)
  }
}

async function runSearch() {
  if (!courseId.value || !searchQuery.value.trim()) return
  searching.value = true
  error.value = ''
  try {
    const res = await materialApi.search(courseId.value, searchQuery.value.trim(), 5)
    searchMode.value = res.mode
    hits.value = res.chunks || []
  } catch (e) {
    error.value = describeError(e)
  } finally {
    searching.value = false
  }
}

async function generateDrafts() {
  if (!courseId.value || !bankId.value || !genQuery.value.trim()) return
  generating.value = true
  error.value = ''
  notice.value = ''
  try {
    const res = await questionGenApi.generate({
      courseId: courseId.value,
      bankId: bankId.value,
      topic: genQuery.value.trim(),
      kind: genKind.value,
      difficulty: genDifficulty.value,
      topK: genTopK.value,
      requireEvidence: true,
    })
    notice.value = `已生成待审核草稿 #${res.draftId}（模型：${res.model}）`
    await loadDrafts()
  } catch (e) {
    error.value = describeError(e)
  } finally {
    generating.value = false
  }
}

function startEdit(d: GeneratedDraftRow) {
  editingId.value = d.id
  editForm.stem = d.payload?.stem || ''
  editForm.explanation = d.payload?.explanation || ''
}

async function saveEdit(d: GeneratedDraftRow) {
  error.value = ''
  try {
    await questionGenApi.updateDraft(d.id, {
      kind: d.payload?.kind || d.kind,
      stem: editForm.stem,
      difficulty: d.payload?.difficulty || d.difficulty,
      points: d.payload?.points ?? 2,
      options: d.payload?.options || [],
      correct: d.payload?.correct || [],
      referenceText: d.payload?.referenceText || '',
      explanation: editForm.explanation,
      partialCredit: d.payload?.partialCredit ?? null,
      rubric: d.payload?.rubric || [],
    })
    editingId.value = ''
    notice.value = '草稿修改已保存'
    await loadDrafts()
  } catch (e) {
    error.value = describeError(e)
  }
}

async function approveDraft(d: GeneratedDraftRow) {
  error.value = ''
  notice.value = ''
  try {
    await questionGenApi.approve(d.id, [])
    notice.value = '审核通过，题目及溯源引文已写入题库'
    await loadDrafts()
  } catch (e) {
    error.value = describeError(e)
  }
}

async function rejectDraft(d: GeneratedDraftRow) {
  error.value = ''
  notice.value = ''
  try {
    await questionGenApi.reject(d.id)
    notice.value = '已驳回该草稿'
    await loadDrafts()
  } catch (e) {
    error.value = describeError(e)
  }
}
</script>

<style scoped>
.page { display: flex; flex-direction: column; gap: 1rem; }
.page-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 1rem; flex-wrap: wrap; }
.page-title { margin: 0; font-size: 1.35rem; }
.page-sub { margin: 0.25rem 0 0; color: var(--muted, #5c667a); font-size: 0.9rem; }
.head-controls { display: flex; gap: 0.5rem; align-items: center; }
.grid-two { display: grid; grid-template-columns: repeat(auto-fit, minmax(360px, 1fr)); gap: 1rem; align-items: start; }
.panel { background: var(--surface, #fff); border: 1px solid var(--border, #e2e6ef); border-radius: 10px; padding: 1rem; display: flex; flex-direction: column; gap: 0.85rem; }
.panel-head { display: flex; justify-content: space-between; align-items: baseline; flex-wrap: wrap; gap: 0.5rem; }
.panel-head h2 { margin: 0; font-size: 1.05rem; }
.meta { color: var(--muted, #5c667a); font-size: 0.85rem; }
.upload-row, .row { display: flex; gap: 0.5rem; align-items: center; flex-wrap: wrap; }
.gen-form { display: flex; flex-direction: column; gap: 0.65rem; }
.field { display: flex; flex-direction: column; gap: 0.25rem; flex: 1; min-width: 110px; font-size: 0.85rem; }
.input { padding: 0.45rem 0.6rem; border: 1px solid var(--border, #d0d7e2); border-radius: 6px; font: inherit; }
.table { width: 100%; border-collapse: collapse; font-size: 0.88rem; }
.table th, .table td { text-align: left; padding: 0.5rem 0.4rem; border-bottom: 1px solid var(--border, #edf0f5); }
.sub { color: var(--muted, #667085); font-size: 0.8rem; }
.search-box { border-top: 1px solid var(--border, #edf0f5); padding-top: 0.75rem; display: flex; flex-direction: column; gap: 0.5rem; }
.search-box h3, .drafts-head h3 { margin: 0; font-size: 0.95rem; }
.hit-list { list-style: none; padding: 0; margin: 0; display: flex; flex-direction: column; gap: 0.5rem; }
.hit-item { background: #f8fafc; border: 1px solid #e6ebf2; border-radius: 8px; padding: 0.6rem; }
.hit-head { display: flex; gap: 0.5rem; align-items: center; flex-wrap: wrap; margin-bottom: 0.25rem; }
.hit-text { margin: 0; font-size: 0.86rem; white-space: pre-wrap; }
.drafts-head { display: flex; justify-content: space-between; align-items: center; border-top: 1px solid var(--border, #edf0f5); padding-top: 0.75rem; }
.sm-select { width: auto; }
.draft-list { display: flex; flex-direction: column; gap: 0.75rem; }
.draft-card { border: 1px solid #e2e8f0; border-radius: 8px; padding: 0.75rem; display: flex; flex-direction: column; gap: 0.5rem; }
.draft-top { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 0.4rem; }
.badge { display: inline-block; padding: 0.12rem 0.45rem; border-radius: 999px; font-size: 0.75rem; background: #eef2ff; color: #3730a3; margin-right: 0.25rem; }
.badge.approved { background: #dcfce7; color: #166534; }
.badge.rejected { background: #fee2e2; color: #991b1b; }
.warn-tag { font-size: 0.78rem; color: #b45309; background: #fef3c7; padding: 0.12rem 0.45rem; border-radius: 6px; }
.stem { margin: 0; font-weight: 500; }
.opts { margin: 0; padding-left: 1.2rem; font-size: 0.88rem; }
.correct-tag { color: #15803d; font-weight: 600; }
.citations { background: #f8fafc; border-left: 3px solid #6366f1; padding: 0.5rem 0.65rem; border-radius: 4px; display: flex; flex-direction: column; gap: 0.35rem; font-size: 0.84rem; }
.cite-row { display: flex; flex-direction: column; gap: 0.2rem; }
.draft-actions { display: flex; gap: 0.4rem; justify-content: flex-end; }
.edit-box { display: flex; flex-direction: column; gap: 0.5rem; }
.banner { padding: 0.6rem 0.85rem; border-radius: 8px; margin: 0; font-size: 0.9rem; }
.banner.ok { background: #ecfdf5; color: #065f46; border: 1px solid #a7f3d0; }
.banner.warn { background: #fef2f2; color: #991b1b; border: 1px solid #fecaca; }
.empty { color: var(--muted, #667085); font-size: 0.9rem; padding: 0.75rem 0; }
.btn { padding: 0.45rem 0.8rem; border: 1px solid #cbd5e1; background: #fff; border-radius: 6px; cursor: pointer; font: inherit; }
.btn.primary { background: #2563eb; border-color: #2563eb; color: #fff; }
.btn.danger { background: #fff; border-color: #fca5a5; color: #b91c1c; }
.btn.sm { padding: 0.28rem 0.55rem; font-size: 0.82rem; }
.btn:disabled { opacity: 0.55; cursor: not-allowed; }
</style>
