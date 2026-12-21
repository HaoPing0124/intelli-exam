<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { PhPlus, PhTrash, PhShuffle, PhCheckCircle } from '@phosphor-icons/vue'
import { type Bank, type Point, outline } from '../api/courses'
import { kinds, levels } from '../api/questions'
import {
  type Summary,
  type RuleDraft,
  defaultRules,
  defaultOptimization,
  sum,
  targets,
  toList,
  type Generated,
} from '../api/papers'
import { post } from '../api/client'
import { describeError, useAction } from '../api/actions'
import { nlPaperApi, type NlPaperProposal } from '../api/ai'
const props = defineProps<{
  courseId: string
  stock: Summary
  points: Point[]
  banks: Bank[]
  initial?: RuleDraft
}>()
const emit = defineEmits<{ saved: [row: Generated]; back: [] }>()
const { run, busy, error } = useAction()
const model = ref<RuleDraft>(
  props.initial ? JSON.parse(JSON.stringify(props.initial)) : defaultRules(),
)
const rule = computed(() => model.value.rule)
const pair = ref(false),
  ratioOn = ref(!!rule.value.ratios?.length),
  include = ref(rule.value.include?.join(',') || ''),
  exclude = ref(rule.value.exclude?.join(',') || '')
if (!ratioOn.value) rule.value.ratios = [30, 50, 20]
const initialBands = rule.value.bands
rule.value.bands = defaultRules().rule.bands.map((b) => {
  const s = initialBands.find((q) => q.kind === b.kind)
  return s ? { ...b, ...s, minimum: s.minimum?.length ? s.minimum : [0, 0, 0] } : { ...b, count: 0 }
})
const optimization = ref(model.value.optimization || defaultOptimization())
const soft = ref(!!optimization.value.difficulty.length)
if (soft.value) rule.value.ratios = [...optimization.value.difficulty]
const usesRatio = computed(() => ratioOn.value || soft.value)
const tree = computed(() => outline(props.points))
const count = computed(() => rule.value.bands.reduce((s, k) => s + Number(k.count), 0))
const total = computed(() => sum(rule.value.bands.map((b) => b.points * b.count)))
const ratioSum = computed(() => sum(rule.value.ratios))
const expected = computed(() => {
  const byCount = rule.value.basis === 'COUNT'
  const values = targets(rule.value.ratios, byCount ? count.value : Math.round(total.value * 100))
  return values.map((v) => (byCount ? v : v / 100)).join(' / ') + (byCount ? ' 题' : ' 分')
})

const nlText = ref('')
const nlAvailable = ref<boolean | null>(null)
const nlBusy = ref(false)
const nlError = ref('')
const nlProposal = ref<NlPaperProposal>()

onMounted(async () => {
  try {
    const r = await nlPaperApi.status()
    nlAvailable.value = r.available
  } catch {
    nlAvailable.value = false
  }
})

async function parseNlBlueprint() {
  if (!nlText.value.trim() || nlBusy.value) return
  nlBusy.value = true
  nlError.value = ''
  try {
    const res = await nlPaperApi.blueprint(
      props.courseId,
      nlText.value.trim(),
      optimization.value.algorithm === 'GENETIC',
    )
    nlProposal.value = res
    model.value.title = res.title
    model.value.minutes = res.minutes
    rule.value.total = res.rule.total
    rule.value.basis = res.rule.basis
    if (res.rule.ratios?.length === 3) {
      ratioOn.value = true
      soft.value = false
      rule.value.ratios = [...res.rule.ratios]
    }
    rule.value.bands = defaultRules().rule.bands.map((b) => {
      const hit = res.rule.bands.find((q) => q.kind === b.kind)
      return hit
        ? { ...b, ...hit, minimum: hit.minimum?.length ? hit.minimum : [0, 0, 0] }
        : { ...b, count: 0 }
    })
    rule.value.quotas = (res.rule.quotas || []).map((q) => ({
      pointId: String(q.pointId),
      basis: q.basis,
      minimum: Number(q.minimum),
    }))
    if (res.optimization) {
      optimization.value = { ...defaultOptimization(), ...res.optimization }
    }
  } catch (e) {
    nlError.value = describeError(e)
  } finally {
    nlBusy.value = false
  }
}

function generate() {
  return run(
    async () => {
      const body = {
        courseId: props.courseId,
        title: model.value.title,
        minutes: model.value.minutes,
        pair: pair.value,
        seed: model.value.seed || undefined,
        optimization: {
          ...optimization.value,
          difficulty: !ratioOn.value && soft.value ? rule.value.ratios : [],
        },
        rule: {
          ...rule.value,
          bands: rule.value.bands.filter((b) => b.count > 0),
          ratios: ratioOn.value ? rule.value.ratios : [],
          include: toList(include.value),
          exclude: toList(exclude.value),
        },
      }
      const row = await post<Generated>('/papers/generate', body)
      emit('saved', row)
    },
    pair.value ? '两套试卷已生成' : '已生成试卷草稿',
  )
}
</script>
<template>
  <form class="stack" @submit.prevent="generate">
    <div class="bar">
      <div>
        <h1>规则组卷</h1>
        <p>组卷前会重新检查库存。每道题只计入一个知识点配额。</p>
      </div>
      <button type="button" class="btn" :disabled="busy" @click="emit('back')">返回试卷库</button>
    </div>
    <div class="grid blueprint">
      <div class="stack">
        <section class="panel form" aria-label="自然语言组卷">
          <div class="bar">
            <h2>自然语言解析蓝图（AI）</h2>
            <small v-if="nlAvailable === false">AI 未配置，请直接使用下方规则表单手动组卷</small>
            <small v-else>解析后可逐项修改，确认后再由确定性引擎组卷</small>
          </div>
          <div class="actions">
            <input
              v-model.trim="nlText"
              maxlength="2000"
              placeholder="例：C 语言期末 100 分、90 分钟，重点数组与指针，困难题 20%，尽量避开上次试题"
              :disabled="nlBusy || nlAvailable === false"
            />
            <button
              type="button"
              class="btn"
              :disabled="nlBusy || nlAvailable === false || !nlText.trim()"
              @click="parseNlBlueprint"
            >
              {{ nlBusy ? '解析中…' : '解析蓝图' }}
            </button>
          </div>
          <div v-if="nlError" class="alert error">{{ nlError }}</div>
          <div v-if="nlProposal" class="stack">
            <div v-if="nlProposal.ambiguities.length" class="alert">
              <strong>需确认的歧义口径：</strong>
              <ul>
                <li v-for="(item, idx) in nlProposal.ambiguities" :key="'amb-' + idx">{{ item }}</li>
              </ul>
            </div>
            <div v-if="nlProposal.assumptions.length" class="alert">
              <strong>默认补全假设：</strong>
              <ul>
                <li v-for="(item, idx) in nlProposal.assumptions" :key="'ass-' + idx">{{ item }}</li>
              </ul>
            </div>
            <div v-if="nlProposal.inventoryWarnings.length" class="alert error">
              <strong>库存预检提示：</strong>
              <ul>
                <li v-for="(item, idx) in nlProposal.inventoryWarnings" :key="'warn-' + idx">{{ item }}</li>
              </ul>
            </div>
          </div>
        </section>
        <section class="panel form">
          <div class="grid three">
            <label
              >试卷名称<input
                required
                maxlength="158"
                v-model.trim="model.title"
                placeholder="填写考试科目和用途"
            /></label>
            <label
              >时长（分钟）<input
                required
                type="number"
                min="1"
                max="1440"
                v-model.number="model.minutes"
            /></label>
            <label
              >目标总分<input
                required
                type="number"
                min="0.01"
                step=".01"
                v-model.number="rule.total"
            /></label>
          </div>
          <div>
            <h2>题型与分值</h2>
            <p class="muted">题数填 0 即跳过。后三列可单独指定各难度至少要多少题。</p>
          </div>
          <div class="scroll">
            <table class="data">
              <thead>
                <tr>
                  <th>题型</th>
                  <th>题数</th>
                  <th>每题分值</th>
                  <th v-for="name in levels" :key="name">{{ name }}下限</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="b in rule.bands" :key="b.kind">
                  <td>{{ kinds[b.kind] }}</td>
                  <td>
                    <input
                      type="number"
                      min="0"
                      max="500"
                      required
                      v-model.number="b.count"
                      :aria-label="kinds[b.kind] + '题数'"
                    />
                  </td>
                  <td>
                    <input
                      type="number"
                      min="0.01"
                      max="10000"
                      step=".01"
                      required
                      v-model.number="b.points"
                      :aria-label="kinds[b.kind] + '每题分值'"
                    />
                  </td>
                  <td v-for="(name, i) in Object.values(levels)" :key="name">
                    <input
                      :aria-label="kinds[b.kind] + name + '下限'"
                      :disabled="!b.count"
                      type="number"
                      required
                      min="0"
                      :max="b.count"
                      v-model.number="b.minimum[i]"
                    />
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div class="bar">
            <h2>难度比例</h2>
            <label class="check"><input type="checkbox" v-model="ratioOn" />启用硬约束</label>
          </div>
          <label v-if="!ratioOn" class="check"
            ><input type="checkbox" v-model="soft" />尽量接近难度比例（软目标）</label
          >
          <div v-if="usesRatio" class="grid ratios">
            <label
              >分配口径<select v-model="rule.basis">
                <option value="COUNT">按题量</option>
                <option value="SCORE">按分值</option>
              </select></label
            >
            <label v-for="(name, i) in Object.values(levels)" :key="name"
              >{{ name }} %<input
                min="0"
                max="100"
                type="number"
                required
                v-model.number="rule.ratios[i]"
            /></label>
          </div>
          <div v-if="usesRatio" class="alert" :class="{ warn: ratioSum !== 100 }">
            {{
              ratioSum === 100
                ? ratioOn
                  ? '从易到难分配为 ' + expected
                  : '按原始比例评分，允许偏差'
                : '比例之和应为 100%'
            }}
          </div>
        </section>
        <section class="panel form">
          <div class="bar">
            <h2>知识点配额</h2>
            <button
              class="btn"
              type="button"
              :disabled="rule.quotas.length >= tree.length"
              @click="rule.quotas.push({ pointId: '', basis: 'SCORE', minimum: 1 })"
            >
              <PhPlus />添加配额
            </button>
          </div>
          <p v-if="!tree.length" class="muted">可在课程大纲中先维护知识点。</p>
          <div class="grid quota" v-for="(q, i) in rule.quotas" :key="i">
            <label
              >知识点<select v-model="q.pointId" required>
                <option value="">选择知识点</option>
                <option v-for="p in tree" :key="p.id" :value="p.id">{{ p.path }}</option>
              </select></label
            >
            <label
              >口径<select v-model="q.basis">
                <option value="SCORE">分值</option>
                <option value="COUNT">题量</option>
              </select></label
            >
            <label
              >至少<input
                type="number"
                v-model.number="q.minimum"
                :min="q.basis === 'COUNT' ? 1 : 0.01"
                :step="q.basis === 'COUNT' ? 1 : 0.01"
                required
            /></label>
            <button
              type="button"
              class="icon"
              aria-label="删除配额"
              @click="rule.quotas.splice(i, 1)"
            >
              <PhTrash />
            </button>
          </div>
          <details>
            <summary>限定题库、必选与排除</summary>
            <div class="stack" style="margin-top: 14px">
              <small>未勾选时使用全部课程题库</small>
              <div class="row">
                <label v-for="b in banks" :key="b.id" class="check"
                  ><input type="checkbox" v-model="rule.bankIds" :value="b.id" />{{ b.name }}</label
                >
              </div>
              <div class="grid two">
                <label
                  >必选原题编号<input v-model="include" placeholder="多个编号用逗号分隔" /></label
                ><label>排除原题编号<input v-model="exclude" /></label>
                <label
                  >排除最近使用（天）<input
                    type="number"
                    min="0"
                    max="3650"
                    required
                    v-model.number="rule.recentDays"
                /></label>
                <label
                  >随机种子<input
                    v-model.trim="model.seed"
                    pattern="-?[0-9]{1,19}"
                    placeholder="留空自动生成"
                /></label>
              </div>
            </div>
          </details>
        </section>
        <section class="panel form">
          <h2>质量优化</h2>
          <label
            >组卷算法<select v-model="optimization.algorithm">
              <option value="RULE">分层抽样与回溯</option>
              <option value="GENETIC">遗传优化</option>
              <option value="RANDOM">随机基线</option>
            </select></label
          >
          <p v-if="optimization.algorithm === 'RANDOM'" class="alert warn">
            仅抽样一次，可能无法通过验卷。失败时不会保存草稿。
          </p>
          <p v-else class="muted">规则求解先满足硬约束。选择遗传优化后，还会尝试降低加权损失。</p>
          <label class="check"
            ><input
              type="checkbox"
              v-model="optimization.avoidLast"
            />尽量避开本课程最近冻结卷</label
          >
          <small v-if="pair">B 卷以 A 卷为重复率参照。</small>
          <div class="bar">
            <h3>目标知识点</h3>
            <button
              type="button"
              class="btn"
              :disabled="optimization.targets.length >= Math.min(50, tree.length)"
              @click="optimization.targets.push({ pointId: '', share: 1 })"
            >
              <PhPlus />添加目标
            </button>
          </div>
          <p class="muted">
            按份额分配目标分值，多标签题在命中的目标之间均分。硬配额仍只抵扣一次。
          </p>
          <div v-for="(target, i) in optimization.targets" :key="i" class="grid goal">
            <label
              >目标<select v-model="target.pointId" required>
                <option value="">选择知识点</option>
                <option v-for="p in tree" :key="p.id" :value="p.id">
                  {{ p.path }}（库存 {{ stock.tags[p.id] || 0 }}）
                </option>
              </select></label
            >
            <label
              >份额<input v-model.number="target.share" type="number" min="1" max="10000" required
            /></label>
            <button
              type="button"
              class="icon"
              aria-label="删除目标"
              @click="optimization.targets.splice(i, 1)"
            >
              <PhTrash />
            </button>
          </div>
          <details>
            <summary>指标权重与搜索预算</summary>
            <p class="muted">
              已锁定和无历史的指标不参与评分。剩余权重按比例换算，至少一个可用指标需大于零。
            </p>
            <div class="grid three">
              <label v-for="(label, i) in ['难度', '覆盖', '分值分布', '曝光', '重复']" :key="label"
                >{{ label }}权重<input
                  type="number"
                  v-model.number="optimization.weights[i]"
                  min="0"
                  max="10000"
                  required
              /></label>
            </div>
            <div v-if="optimization.algorithm === 'GENETIC'" class="grid three">
              <label
                >种群规模<input
                  type="number"
                  min="2"
                  max="100"
                  v-model.number="optimization.population"
                  required
              /></label>
              <label
                >代数上限<input
                  type="number"
                  min="1"
                  max="200"
                  v-model.number="optimization.generations"
                  required
              /></label>
              <label
                >停滞代数<input
                  type="number"
                  min="1"
                  max="200"
                  v-model.number="optimization.patience"
                  required
              /></label>
            </div>
          </details>
        </section>
      </div>
      <aside class="panel stack">
        <div>
          <small class="muted">当前组卷方案</small>
          <div class="paper-count">{{ count }} 题 <span>·</span> {{ total }} 分</div>
        </div>
        <div class="alert warn" v-if="total !== rule.total">
          目标 {{ rule.total }} 分，差 {{ Math.round((rule.total - total) * 100) / 100 }} 分
        </div>
        <div v-else class="row"><PhCheckCircle />题型分值之和符合目标</div>
        <h2>已审核库存</h2>
        <table class="stock">
          <thead>
            <tr>
              <th>题型</th>
              <th v-for="name in levels" :key="name">{{ name }}</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(name, k) in kinds" :key="k">
              <td>{{ name }}</td>
              <td v-for="(_, d) in levels" :key="d">{{ stock.breakdown[k]?.[d] || 0 }}</td>
            </tr>
          </tbody>
        </table>
        <small class="muted"
          >课程共 {{ stock.count }} 题，平均曝光
          {{
            stock.averageExposure.toFixed(1)
          }}
          次。库存未扣除排除条件，也不能保证联合配额可行。</small
        >
        <label class="check"
          ><input type="checkbox" v-model="pair" />同时生成 A / B 卷并比较重复率</label
        >
        <p v-if="error" class="alert error" role="alert">{{ error }}</p>
        <button
          class="btn primary"
          :disabled="busy || !count || total !== rule.total || (usesRatio && ratioSum !== 100)"
        >
          <PhShuffle />{{ busy ? '正在验卷…' : '确认规则并生成' }}
        </button>
      </aside>
    </div>
  </form>
</template>
<style scoped>
.blueprint {
  grid-template-columns: minmax(0, 1fr) 320px;
  align-items: start;
}
aside {
  position: sticky;
  top: 85px;
}
.paper-count {
  font-size: 26px;
  font-weight: 750;
  margin-top: 6px;
  font-variant-numeric: tabular-nums;
}
.paper-count span {
  color: #97abae;
}
.ratios {
  grid-template-columns: 1.25fr repeat(3, 1fr);
}
.goal {
  grid-template-columns: minmax(0, 2fr) minmax(0, 1fr) auto;
  align-items: end;
}
.quota {
  grid-template-columns: 2fr 1fr 1fr auto;
  align-items: end;
}
.data input {
  min-width: 66px;
  max-width: 105px;
  padding: 7px;
}
.data :is(td, th) {
  padding: 10px 7px;
}
.stock {
  border-collapse: collapse;
  font-variant-numeric: tabular-nums;
  font-size: 14px;
}
.stock :is(td, th) {
  padding: 9px 4px;
  border-bottom: 1px solid #e5edf0;
  text-align: right;
}
.stock :is(td, th):first-child {
  text-align: left;
}
.stock th {
  font-size: 12px;
  color: #60758a;
}
.stack > * {
  min-width: 0;
}
summary {
  cursor: pointer;
}
@media (max-width: 1200px) {
  .blueprint {
    grid-template-columns: 1fr;
  }
  aside {
    position: static;
  }
}
@media (max-width: 640px) {
  .ratios,
  .quota {
    grid-template-columns: 1fr 1fr;
  }
}
</style>
