<script setup lang="ts">
import { computed } from 'vue'
import { stopLabels, type PaperDetail } from '../api/papers'
import type { Point } from '../api/courses'
const props = defineProps<{ generation: NonNullable<PaperDetail['generation']>; points: Point[] }>()
const report = computed(() => props.generation.report)
const labels = computed(() =>
  report.value.optimization?.targets.map(
    (t) => props.points.find((p) => String(t.pointId) === p.id)?.name || '#' + t.pointId,
  ),
)
const percent = (n: number) => (n * 100).toFixed(1) + '%'
function values(numbers: number[], index: number) {
  return numbers.map((n) => (index === 1 ? String(n) : percent(n))).join(' / ') || '未设置'
}
</script>
<template>
  <section v-if="report.quality" class="panel stack">
    <div class="bar">
      <h2>质量报告</h2>
      <strong>损失 {{ report.quality.loss.toFixed(4) }}</strong>
    </div>
    <small v-if="report.stop" :class="{ 'alert warn': report.stop === 'TIMEOUT' }"
      >{{ stopLabels[report.stop] }} · {{ report.generations }} 代</small
    >
    <small class="muted"
      >损失越低越好。难度按{{
        generation.rule.basis === 'COUNT' ? '题量' : '分值'
      }}统计，顺序为易、中、难。</small
    >
    <div v-for="(m, i) in report.quality.metrics" :key="m.name" class="metric">
      <div class="bar">
        <strong>{{ m.name }}</strong
        ><small>{{ m.excluded || '权重 ' + percent(m.weight) }}</small>
      </div>
      <small v-if="i === 2 && labels?.length">{{ labels.join(' / ') }} / 其他</small>
      <template v-if="(i !== 1 && i !== 2) || labels?.length">
        <div>实际 {{ values(m.actual, i) }}</div>
        <div>目标 {{ values(m.target, i) }}</div>
        <div v-if="m.target.length">偏差 {{ percent(m.loss) }}</div>
      </template>
    </div>
    <details v-if="generation.rule.quotas.length">
      <summary>硬配额验卷明细</summary>
      <p v-for="q in generation.rule.quotas" :key="q.pointId">
        #{{ q.pointId }} ·
        {{ report.verification.credits[q.pointId] / (q.basis === 'COUNT' ? 1 : 100) }} ≥
        {{ q.minimum }} {{ q.basis === 'COUNT' ? '题' : '分' }}
      </p>
    </details>
  </section>
</template>
<style scoped>
.metric {
  border-top: 1px solid #dde7ea;
  padding-top: 12px;
  font-size: 14px;
  line-height: 1.8;
  overflow-wrap: anywhere;
  font-variant-numeric: tabular-nums;
}
summary {
  cursor: pointer;
}
</style>
