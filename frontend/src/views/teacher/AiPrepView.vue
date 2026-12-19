<template>
  <section class="ui-page">
    <header class="ui-hero-head">
      <div>
        <h1>AI 备课与课件溯源出题</h1>
        <p>上传课程课件并切分索引，基于授权片段检索与严格引文校验生成待审核题目草稿，人工审核通过后入库。</p>
      </div>
      <Teleport to="#ie-scope-slot" :disabled="!hasScopeSlot">
        <div class="head-controls">
        <select v-model="courseId" class="ui-select course-select" aria-label="选择课程">
          <option v-for="c in choices" :key="c.id" :value="c.id">{{ c.name }}</option>
        </select>
        <button class="ui-btn" type="button" :disabled="busy" @click="reloadAll">
          <PhArrowsClockwise :size="16" :class="{ 'ie-spin': busy }" />
          <span>刷新</span>
        </button>
      </div>
      </Teleport>
    </header>

    <div v-if="notice" class="ui-banner ui-banner-info">
      <PhCheckCircle :size="18" weight="duotone" />
      <span>{{ notice }}</span>
    </div>
    <div v-if="error" class="ui-banner ui-banner-danger">
      <PhWarningCircle :size="18" weight="duotone" />
      <span>{{ error }}</span>
    </div>

    <div class="prep-kpis ie-stagger">
      <BoardKpiCard
        label="有效课件"
        :value="materials.length"
        suffix=" 份"
        :sub="`共索引 ${totalChunks} 个知识片段`"
        :loading="busy && !materials.length"
        :icon="PhBookOpenText"
        tone="accent"
      />
      <BoardKpiCard
        label="待审核草稿"
        :value="pendingCount"
        suffix=" 题"
        sub="附带原句引文，待人工核验"
        :loading="busy && !drafts.length"
        :icon="PhSparkle"
        tone="warn"
      />
      <BoardKpiCard
        label="已审核入库"
        :value="approvedCount"
        suffix=" 题"
        :sub="`当前筛选列表共 ${drafts.length} 条草稿`"
        :loading="busy && !drafts.length"
        :icon="PhCheckCircle"
        tone="success"
      />
    </div>

    <div class="bento-two">
      <!-- Left: Courseware Library & Retrieval -->
      <section class="ui-card prep-panel">
        <header class="ui-card-head">
          <div>
            <h2>
              <PhFolderOpen :size="18" weight="duotone" class="head-ico" />
              <span>课件库（R18 私有存储与版本检索）</span>
            </h2>
            <p class="panel-sub">仅对本课程有效；撤回或删除后关联片段立即停止检索</p>
          </div>
          <span class="ui-pill ui-pill-accent tabular-nums">{{ materials.length }} 份</span>
        </header>

        <form class="upload-box" @submit.prevent="uploadMaterial">
          <div class="upload-top">
            <input
              v-model="uploadTitle"
              class="ui-input"
              placeholder="课件标题（可选，默认使用文件名）"
            />
            <label class="file-picker ui-btn" :class="{ picked: !!pickedFile }">
              <PhUploadSimple :size="16" />
              <span class="file-label">{{ pickedFile ? pickedFile.name : '选择课件文件' }}</span>
              <input
                ref="fileInput"
                class="sr-file"
                type="file"
                accept=".pdf,.doc,.docx,.ppt,.pptx"
                @change="onFile"
              />
            </label>
          </div>
          <div class="upload-foot">
            <span class="meta">支持 PDF / Word / PPT，自动切分并建立索引</span>
            <button
              class="ui-btn ui-btn-primary ui-btn-sm"
              type="submit"
              :disabled="uploading || !pickedFile || !courseId"
            >
              <PhCircleNotch v-if="uploading" :size="15" class="ie-spin" />
              <PhUploadSimple v-else :size="15" />
              <span>{{ uploading ? '索引中…' : '上传并索引' }}</span>
            </button>
          </div>
        </form>

        <div v-if="busy && !materials.length" class="skel-list">
          <div class="ie-skeleton skel-row" />
          <div class="ie-skeleton skel-row" />
        </div>
        <div v-else-if="!materials.length" class="empty-box">
          <PhFileText :size="28" weight="duotone" />
          <span>当前课程暂无有效课件</span>
        </div>
        <div v-else :key="`mat-${refreshTick}`" class="ui-table-wrap ie-refresh-enter">
          <table class="ui-table">
            <thead>
              <tr>
                <th>标题 / 文件</th>
                <th>版本</th>
                <th>分片</th>
                <th>模式</th>
                <th class="col-act">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="m in materials" :key="m.id">
                <td>
                  <div class="mat-title">{{ m.title }}</div>
                  <div class="mat-file">{{ m.fileName }}</div>
                </td>
                <td><span class="ui-pill tabular-nums">v{{ m.versionNo ?? 1 }}</span></td>
                <td class="tabular-nums">{{ m.chunkCount ?? 0 }}</td>
                <td>
                  <span class="ui-pill" :class="m.embeddingModel ? 'ui-pill-accent' : ''">
                    {{ m.embeddingModel ? 'VECTOR' : 'LEXICAL' }}
                  </span>
                </td>
                <td class="col-act">
                  <button
                    class="ui-btn ui-btn-danger ui-btn-sm"
                    type="button"
                    @click="revokeMaterial(m)"
                  >
                    撤回删除
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <div class="search-section">
          <div class="sub-head">
            <h3>
              <PhMagnifyingGlass :size="16" weight="duotone" class="head-ico" />
              <span>片段检索验证</span>
            </h3>
            <span v-if="searchMode" class="ui-pill ui-pill-accent">
              {{ searchMode }} · 命中 {{ hits.length }} 条
            </span>
          </div>
          <div class="search-row">
            <input
              v-model="searchQuery"
              class="ui-input"
              placeholder="输入知识点或关键词检索已索引课件片段"
              @keyup.enter="runSearch"
            />
            <button
              class="ui-btn"
              type="button"
              :disabled="searching || !searchQuery.trim()"
              @click="runSearch"
            >
              <PhCircleNotch v-if="searching" :size="15" class="ie-spin" />
              <PhMagnifyingGlass v-else :size="15" />
              <span>{{ searching ? '检索中…' : '检索' }}</span>
            </button>
          </div>
          <div v-if="searching" class="skel-list">
            <div class="ie-skeleton skel-hit" />
          </div>
          <ul v-else-if="hits.length" :key="`hits-${searchTick}`" class="hit-list ie-stagger">
            <li v-for="h in hits" :key="h.chunkId" class="hit-card">
              <div class="hit-head">
                <strong>{{ h.title || '课件片段' }}</strong>
                <span class="ui-pill ui-pill-accent">{{ h.location }}</span>
                <span class="meta tabular-nums">相关度 {{ h.score.toFixed(3) }}</span>
              </div>
              <p class="hit-text">{{ h.content }}</p>
            </li>
          </ul>
        </div>
      </section>

      <!-- Right: Grounded Question Generation & Draft Review -->
      <section class="ui-card prep-panel">
        <header class="ui-card-head">
          <div>
            <h2>
              <PhSparkle :size="18" weight="duotone" class="head-ico" />
              <span>AI 溯源出题（R10 草稿审核入库）</span>
            </h2>
            <p class="panel-sub">每题附带课件原句引文，审核通过后进入正式题库</p>
          </div>
        </header>

        <form class="gen-form" @submit.prevent="generateDrafts">
          <div class="form-grid-4">
            <label class="field span-2">
              <span>目标题库</span>
              <select v-model="bankId" class="ui-select" required>
                <option value="" disabled>请选择题库</option>
                <option v-for="b in banks" :key="b.id" :value="b.id">{{ b.name }}</option>
              </select>
            </label>
            <label class="field">
              <span>题型</span>
              <select v-model="genKind" class="ui-select">
                <option value="SINGLE">单选题</option>
                <option value="MULTIPLE">多选题</option>
                <option value="TRUE_FALSE">判断题</option>
                <option value="SHORT">简答题</option>
              </select>
            </label>
            <label class="field">
              <span>难度</span>
              <select v-model="genDifficulty" class="ui-select">
                <option value="EASY">简单</option>
                <option value="MEDIUM">中等</option>
                <option value="HARD">困难</option>
              </select>
            </label>
          </div>

          <div class="form-grid-topic">
            <label class="field">
              <span>出题主题 / 考察要点</span>
              <textarea
                v-model="genQuery"
                class="ui-textarea"
                rows="2"
                placeholder="例如：操作系统死锁产生的四个必要条件与银行家算法"
              />
            </label>
            <label class="field topk-field">
              <span>检索片段数</span>
              <input v-model.number="genTopK" class="ui-input tabular-nums" type="number" min="1" max="10" />
            </label>
          </div>

          <div class="gen-actions">
            <span class="meta">强制启用原句溯源校验</span>
            <button
              class="ui-btn ui-btn-primary"
              type="submit"
              :disabled="generating || !courseId || !bankId || !genQuery.trim()"
            >
              <PhCircleNotch v-if="generating" :size="16" class="ie-spin" />
              <PhSparkle v-else :size="16" weight="duotone" />
              <span>{{ generating ? '生成草稿中…' : '基于课件生成草稿' }}</span>
            </button>
          </div>
        </form>

        <div class="drafts-section">
          <div class="drafts-head">
            <h3>题目草稿箱（{{ drafts.length }}）</h3>
            <BenchoSegmented
              :model-value="statusFilter"
              :options="statusOptions"
              @update:model-value="changeStatusFilter"
            />
          </div>

          <div v-if="draftLoading" class="skel-list">
            <div class="ie-skeleton skel-draft" />
            <div class="ie-skeleton skel-draft" />
          </div>
          <div v-else-if="!drafts.length" class="empty-box">
            <PhClipboardText :size="28" weight="duotone" />
            <span>暂无 AI 生成草稿</span>
          </div>
          <div v-else :key="`drafts-${draftTick}`" class="draft-list ie-stagger">
            <article v-for="d in drafts" :key="d.id" class="draft-card">
              <header class="draft-top">
                <div class="pill-row">
                  <span class="ui-pill ui-pill-accent">{{ kindLabel[d.kind] || d.kind }}</span>
                  <span class="ui-pill">{{ difficultyLabel[d.difficulty] || d.difficulty }}</span>
                  <span class="ui-pill tabular-nums">{{ d.payload?.points ?? 2 }} 分</span>
                  <span class="ui-pill" :class="statusPillClass[d.status] || ''">
                    {{ statusLabel[d.status] || d.status }}
                  </span>
                </div>
                <span v-if="d.duplicateWarning" class="ui-pill ui-pill-warn">
                  <PhWarningCircle :size="13" />
                  <span>检测到相似题干，入库前请核对</span>
                </span>
              </header>

              <div v-if="editingId === d.id" class="edit-box">
                <label class="field">
                  <span>题干</span>
                  <textarea v-model="editForm.stem" class="ui-textarea" rows="3" />
                </label>
                <label class="field">
                  <span>参考答案 / 解析</span>
                  <textarea v-model="editForm.explanation" class="ui-textarea" rows="2" />
                </label>
                <div class="draft-actions">
                  <button class="ui-btn ui-btn-sm" type="button" @click="editingId = ''">取消</button>
                  <button class="ui-btn ui-btn-primary ui-btn-sm" type="button" @click="saveEdit(d)">
                    保存修改
                  </button>
                </div>
              </div>
              <div v-else class="draft-body">
                <p class="stem">{{ d.payload?.stem || '（草稿题干待补充）' }}</p>
                <ul v-if="d.payload?.options?.length" class="opts">
                  <li
                    v-for="opt in d.payload.options"
                    :key="opt.id"
                    :class="{ 'opt-correct': d.payload?.correct?.includes(opt.id) }"
                  >
                    <span class="opt-key">{{ opt.id }}</span>
                    <span class="opt-text">{{ opt.content }}</span>
                    <span v-if="d.payload?.correct?.includes(opt.id)" class="ui-pill ui-pill-success">
                      正确答案
                    </span>
                  </li>
                </ul>
                <p v-if="d.payload?.referenceText" class="meta-line">
                  <strong>参考答案：</strong>{{ d.payload.referenceText }}
                </p>
                <p v-if="d.payload?.explanation" class="meta-line">
                  <strong>解析：</strong>{{ d.payload.explanation }}
                </p>
              </div>

              <div v-if="d.citations?.length" class="citations">
                <div class="cite-title">
                  <PhQuotes :size="14" weight="duotone" />
                  <span>课件溯源引文（{{ d.citations.length }} 条）</span>
                </div>
                <div v-for="(c, idx) in d.citations" :key="idx" class="cite-row">
                  <span class="ui-pill">{{ c.title || '课件' }} · {{ c.location || c.chunkId }}</span>
                  <span v-if="c.accessible === false" class="ui-pill ui-pill-warn">
                    原课件已撤权，出处不可访问
                  </span>
                  <span v-else class="cite-quote">“{{ c.quoteText || c.quote }}”</span>
                </div>
              </div>

              <footer v-if="d.status === 'DRAFT'" class="draft-actions">
                <button class="ui-btn ui-btn-sm" type="button" @click="startEdit(d)">编辑</button>
                <button
                  class="ui-btn ui-btn-danger ui-btn-sm"
                  type="button"
                  @click="rejectDraft(d)"
                >
                  驳回
                </button>
                <button
                  class="ui-btn ui-btn-primary ui-btn-sm"
                  type="button"
                  @click="approveDraft(d)"
                >
                  审核通过并入库
                </button>
              </footer>
            </article>
          </div>
        </div>
      </section>
    </div>
  </section>
</template>

<script setup lang="ts">
import { onMounted, computed, reactive, ref, watch } from 'vue'
import {
  PhArrowsClockwise,
  PhBookOpenText,
  PhCheckCircle,
  PhCircleNotch,
  PhClipboardText,
  PhFileText,
  PhFolderOpen,
  PhMagnifyingGlass,
  PhQuotes,
  PhSparkle,
  PhUploadSimple,
  PhWarningCircle,
} from '@phosphor-icons/vue'
import BoardKpiCard from '../../components/BoardKpiCard.vue'
import BenchoSegmented from '../../components/BenchoSegmented.vue'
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
const hasScopeSlot = ref(typeof document !== 'undefined' && Boolean(document.getElementById('ie-scope-slot')))
onMounted(() => {
  hasScopeSlot.value = Boolean(document.getElementById('ie-scope-slot'))
})
const banks = ref<Bank[]>([])
const bankId = ref('')
const materials = ref<MaterialItem[]>([])
const drafts = ref<GeneratedDraftRow[]>([])
const hits = ref<MaterialChunkHit[]>([])
const searchMode = ref('')

const busy = ref(false)
const draftLoading = ref(false)
const uploading = ref(false)
const searching = ref(false)
const generating = ref(false)
const notice = ref('')
const error = ref('')

const refreshTick = ref(0)
const draftTick = ref(0)
const searchTick = ref(0)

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

const statusOptions = [
  { label: '全部', value: '' },
  { label: '待审核', value: 'DRAFT' },
  { label: '已入库', value: 'APPROVED' },
  { label: '已退回', value: 'REJECTED' },
]

const kindLabel: Record<string, string> = {
  SINGLE: '单选',
  MULTIPLE: '多选',
  TRUE_FALSE: '判断',
  SHORT: '简答',
}
const difficultyLabel: Record<string, string> = {
  EASY: '简单',
  MEDIUM: '中等',
  HARD: '困难',
}
const statusLabel: Record<string, string> = {
  DRAFT: '待审核',
  APPROVED: '已入库',
  REJECTED: '已驳回',
}
const statusPillClass: Record<string, string> = {
  DRAFT: 'ui-pill-warn',
  APPROVED: 'ui-pill-success',
  REJECTED: 'ui-pill-danger',
}

const totalChunks = computed(() =>
  materials.value.reduce((acc, m) => acc + (m.chunkCount ?? 0), 0),
)
const pendingCount = computed(() => drafts.value.filter((d) => d.status === 'DRAFT').length)
const approvedCount = computed(() => drafts.value.filter((d) => d.status === 'APPROVED').length)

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
  draftLoading.value = true
  try {
    drafts.value = await questionGenApi.listDrafts(courseId.value, statusFilter.value || undefined)
    draftTick.value += 1
  } finally {
    draftLoading.value = false
  }
}

function changeStatusFilter(val: string | number) {
  statusFilter.value = String(val)
  loadDrafts()
}

async function reloadAll() {
  if (!courseId.value) return
  busy.value = true
  error.value = ''
  try {
    await Promise.all([loadBanks(), loadMaterials(), loadDrafts()])
    refreshTick.value += 1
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
    refreshTick.value += 1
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
    refreshTick.value += 1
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
    searchTick.value += 1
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
    refreshTick.value += 1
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
    refreshTick.value += 1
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
    refreshTick.value += 1
  } catch (e) {
    error.value = describeError(e)
  }
}
</script>

<style scoped>
.head-controls {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.course-select {
  width: 220px;
}
.prep-kpis {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
}
.bento-two {
  display: grid;
  grid-template-columns: minmax(0, 5fr) minmax(0, 7fr);
  gap: 18px;
  align-items: start;
}
.prep-panel {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.panel-sub {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--muted);
}
.head-ico {
  color: var(--accent);
}
.upload-box {
  background: var(--bg-subtle);
  border: 1px dashed rgba(79, 70, 229, 0.28);
  border-radius: var(--radius-panel);
  padding: 14px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  transition: border-color var(--dur-fast) var(--ease-smooth), background var(--dur-fast) var(--ease-smooth);
}
.upload-box:hover {
  border-color: var(--accent);
  background: rgba(79, 70, 229, 0.03);
}
.upload-top {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 10px;
  align-items: center;
}
.file-picker {
  cursor: pointer;
  max-width: 200px;
}
.file-picker.picked {
  border-color: rgba(79, 70, 229, 0.35);
  background: var(--accent-soft);
  color: var(--accent);
}
.file-label {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.sr-file {
  display: none;
}
.upload-foot {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.mat-title {
  font-weight: 600;
  color: var(--ink);
}
.mat-file {
  font-size: 12px;
  color: var(--muted);
  margin-top: 2px;
}
.col-act {
  text-align: right;
  white-space: nowrap;
}
.search-section,
.drafts-section {
  border-top: 1px solid var(--border-hairline);
  padding-top: 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.sub-head,
.drafts-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.sub-head h3,
.drafts-head h3 {
  margin: 0;
  font-size: 14.5px;
  font-weight: 650;
  display: flex;
  align-items: center;
  gap: 6px;
}
.search-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 10px;
}
.hit-list {
  list-style: none;
  padding: 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.hit-card {
  background: var(--bg-subtle);
  border: 1px solid var(--border-hairline);
  border-radius: 14px;
  padding: 12px 14px;
}
.hit-head {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 6px;
  font-size: 13px;
}
.hit-text {
  margin: 0;
  font-size: 13px;
  line-height: 1.6;
  color: var(--ink-secondary);
  white-space: pre-wrap;
}
.gen-form {
  background: var(--bg-subtle);
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-panel);
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.form-grid-4 {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
}
.span-2 {
  grid-column: span 2;
}
.form-grid-topic {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 110px;
  gap: 10px;
  align-items: start;
}
.field {
  display: flex;
  flex-direction: column;
  gap: 5px;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--ink-secondary);
}
.gen-actions {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.draft-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.draft-card {
  background: var(--bg-surface);
  border: 1px solid var(--border-hairline);
  border-radius: var(--radius-panel);
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  box-shadow: var(--shadow-xs);
  transition:
    border-color var(--dur-fast) var(--ease-smooth),
    box-shadow var(--dur-fast) var(--ease-smooth);
}
.draft-card:hover {
  border-color: var(--border-strong);
  box-shadow: var(--shadow-card);
}
.draft-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.pill-row {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
.draft-body {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.stem {
  margin: 0;
  font-size: 14.5px;
  font-weight: 600;
  line-height: 1.55;
  color: var(--ink);
}
.opts {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.opts li {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 10px;
  border-radius: 10px;
  background: var(--bg-subtle);
  font-size: 13.5px;
}
.opts li.opt-correct {
  background: var(--success-soft);
  border: 1px solid rgba(5, 150, 105, 0.22);
}
.opt-key {
  width: 22px;
  height: 22px;
  border-radius: 999px;
  background: var(--bg-surface);
  border: 1px solid var(--border-strong);
  display: grid;
  place-items: center;
  font-size: 12px;
  font-weight: 700;
  flex: none;
}
.opt-text {
  flex: 1;
}
.meta-line {
  margin: 0;
  font-size: 13px;
  line-height: 1.55;
  color: var(--ink-secondary);
}
.citations {
  background: rgba(79, 70, 229, 0.045);
  border-left: 3px solid var(--accent);
  border-radius: 0 12px 12px 0;
  padding: 10px 12px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.cite-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  font-weight: 650;
  color: var(--accent);
}
.cite-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: var(--ink-secondary);
}
.cite-quote {
  line-height: 1.5;
}
.draft-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 4px;
}
.edit-box {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.empty-box {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 28px 16px;
  color: var(--muted);
  font-size: 13.5px;
  background: var(--bg-subtle);
  border-radius: var(--radius-panel);
}
.meta {
  font-size: 12.5px;
  color: var(--muted);
}
.skel-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.skel-row {
  height: 44px;
}
.skel-hit {
  height: 76px;
}
.skel-draft {
  height: 140px;
}

@media (max-width: 1080px) {
  .bento-two {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 720px) {
  .prep-kpis {
    grid-template-columns: 1fr;
  }
  .form-grid-4 {
    grid-template-columns: 1fr 1fr;
  }
  .form-grid-topic,
  .upload-top {
    grid-template-columns: 1fr;
  }
}
</style>
