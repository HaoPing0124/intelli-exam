<template>
  <section class="page">
    <header class="page-head">
      <div>
        <h1 class="page-title">个人 AI 学情诊断</h1>
        <p class="page-sub">
          仅基于您本人已公布成绩与个人错题统计生成诊断建议，所有数值均由后端权威统计注入，不涉及未公开答案。
        </p>
      </div>
      <div class="head-controls">
        <select v-model="courseId" class="input">
          <option v-for="c in choices" :key="c.id" :value="c.id">{{ c.name }}</option>
        </select>
        <button class="btn primary" type="button" :disabled="busy || !courseId" @click="generate(false)">
          {{ busy ? '分析中…' : '生成/查看报告' }}
        </button>
        <button class="btn" type="button" :disabled="busy || !courseId" @click="generate(true)">
          强制刷新
        </button>
      </div>
    </header>

    <p v-if="error" class="banner warn">{{ error }}</p>

    <div v-if="!result && !busy" class="panel empty">
      选择课程后点击“生成/查看报告”，即可查看基于您已公布成绩与错题分布的个人巩固建议。
    </div>

    <div v-if="result" class="stack">
      <section class="panel">
        <header class="report-head">
          <div>
            <h2>{{ result.report.headline || '个人学习诊断报告' }}</h2>
            <p class="meta">
              模型：{{ result.model }} · 模板：{{ result.templateVersion }} ·
              {{ result.cached ? '命中缓存' : '实时生成' }}
            </p>
          </div>
          <span v-if="result.insufficientSample" class="badge warn">样本量不足（仅供参考）</span>
        </header>
        <p class="overview">{{ result.report.overview }}</p>

        <div v-if="metricList.length" class="metric-grid">
          <div v-for="m in metricList" :key="m.id" class="metric-chip">
            <small>{{ m.label }}</small>
            <strong>{{ m.value }}{{ m.unit }}</strong>
          </div>
        </div>
      </section>

      <section v-if="result.report.findings?.length" class="panel">
        <h3>核心诊断发现</h3>
        <div class="finding-list">
          <article v-for="(f, i) in result.report.findings" :key="i" class="finding-card">
            <h4>{{ f.title }}</h4>
            <p>{{ f.detail }}</p>
            <div v-if="f.metricIds?.length" class="tags">
              <span v-for="id in f.metricIds" :key="id" class="badge">
                {{ result.metrics[id]?.label || id }}：{{ result.metrics[id]?.value }}{{ result.metrics[id]?.unit }}
              </span>
            </div>
          </article>
        </div>
      </section>

      <section v-if="result.report.recommendations?.length" class="panel">
        <h3>后续巩固建议</h3>
        <ol class="rec-list">
          <li v-for="(rec, i) in result.report.recommendations" :key="i">{{ rec }}</li>
        </ol>
      </section>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { describeError } from '../../api/actions'
import { useCourses } from '../../api/courses'
import { learningReportApi, type AiLearningReportResponse } from '../../api/ai'

const { choices, courseId } = useCourses()
const busy = ref(false)
const error = ref('')
const result = ref<AiLearningReportResponse | null>(null)

const metricList = computed(() => (result.value ? Object.values(result.value.metrics || {}) : []))

watch(courseId, () => {
  result.value = null
  error.value = ''
})

async function generate(refresh: boolean) {
  if (!courseId.value) return
  busy.value = true
  error.value = ''
  try {
    result.value = await learningReportApi.student(courseId.value, refresh)
  } catch (e) {
    error.value = describeError(e)
  } finally {
    busy.value = false
  }
}
</script>

<style scoped>
.page, .stack { display: flex; flex-direction: column; gap: 1rem; }
.page-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 1rem; flex-wrap: wrap; }
.page-title { margin: 0; font-size: 1.35rem; }
.page-sub { margin: 0.25rem 0 0; color: var(--muted, #5c667a); font-size: 0.9rem; }
.head-controls { display: flex; gap: 0.5rem; align-items: center; flex-wrap: wrap; }
.panel { background: var(--surface, #fff); border: 1px solid var(--border, #e2e6ef); border-radius: 10px; padding: 1rem; }
.report-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 0.75rem; flex-wrap: wrap; }
.report-head h2, .panel h3, .finding-card h4 { margin: 0 0 0.4rem; }
.meta { margin: 0; color: var(--muted, #5c667a); font-size: 0.84rem; }
.overview { margin: 0.75rem 0; line-height: 1.65; }
.metric-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(150px, 1fr)); gap: 0.6rem; margin-top: 0.75rem; }
.metric-chip { background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 8px; padding: 0.6rem; display: flex; flex-direction: column; gap: 0.2rem; }
.metric-chip small { color: #64748b; font-size: 0.78rem; }
.metric-chip strong { font-size: 1.05rem; }
.finding-list { display: flex; flex-direction: column; gap: 0.65rem; }
.finding-card { background: #f8fafc; border-left: 3px solid #2563eb; padding: 0.65rem 0.85rem; border-radius: 6px; }
.finding-card p { margin: 0 0 0.4rem; font-size: 0.92rem; line-height: 1.55; }
.tags { display: flex; gap: 0.35rem; flex-wrap: wrap; }
.badge { display: inline-block; padding: 0.14rem 0.5rem; border-radius: 999px; font-size: 0.76rem; background: #eef2ff; color: #3730a3; }
.badge.warn { background: #fef3c7; color: #92400e; }
.rec-list { margin: 0.25rem 0 0; padding-left: 1.25rem; display: flex; flex-direction: column; gap: 0.4rem; }
.banner.warn { background: #fef2f2; color: #991b1b; border: 1px solid #fecaca; padding: 0.65rem 0.85rem; border-radius: 8px; margin: 0; }
.empty { color: var(--muted, #667085); }
.input { padding: 0.45rem 0.6rem; border: 1px solid #cbd5e1; border-radius: 6px; font: inherit; }
.btn { padding: 0.45rem 0.8rem; border: 1px solid #cbd5e1; background: #fff; border-radius: 6px; cursor: pointer; font: inherit; }
.btn.primary { background: #2563eb; border-color: #2563eb; color: #fff; }
.btn:disabled { opacity: 0.55; cursor: not-allowed; }
</style>
