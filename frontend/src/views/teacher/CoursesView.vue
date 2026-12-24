<script setup lang="ts">
import CourseAgenda from '../../components/CourseAgenda.vue'
import ScopeSlot from '../../components/ScopeSlot.vue'
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import {
  PhPlus,
  PhArrowUpRight,
  PhBookOpen,
  PhUsersThree,
  PhTreeStructure,
  PhStudent,
  PhKey,
  PhBooks,
  PhMagnifyingGlass,
  PhFileText,
  PhClipboardText,
  PhExam,
  PhSparkle,
  PhCaretRight,
} from '@phosphor-icons/vue'
import { useAuth } from '../../stores/auth'
import { get, post, type Page } from '../../api/client'
import { useAction, promptText } from '../../api/actions'
import { type Course, type Room, visibility } from '../../api/courses'
import { useAssistantPage } from '../../api/assistant'
import CourseForm from '../../components/CourseForm.vue'
import PagerNav from '../../components/PagerNav.vue'

const auth = useAuth()
const router = useRouter()
const mode = auth.profile!.kind
const student = mode === 'STUDENT'
const admin = mode === 'ADMIN'
const form = ref<InstanceType<typeof CourseForm>>()
const list = ref<Page<Course>>()
const q = ref('')
const inspect = ref('')
const rooms = ref<Room[]>([])
const { run, error, busy } = useAction()

async function load(page = 1) {
  list.value = await get('/courses', { page, q: q.value })
}
function reload() {
  return run(() => load())
}

onMounted(() => {
  reload()
})
watch(() => router.currentRoute.value.query.refresh, reload)

const totals = computed(() => [
  {label:'教学班',value:totalClasses.value},
  {label:'选课人次',value:totalStudents.value},
  {label:'知识节点',value:list.value?.items.reduce((sum,c)=>sum+(c.pointCount??0),0)},
  {label:'题库',value:list.value?.items.reduce((sum,c)=>sum+(c.bankCount??0),0)},
])
const totalClasses = computed(
  () => list.value?.items.reduce((acc, c) => acc + (c.classCount ?? 0), 0) ?? 0,
)
const greeting = computed(() => {
  const h = new Date().getHours()
  if (h < 12) return '上午好'
  if (h < 18) return '下午好'
  return '晚上好'
})
const totalBanks = computed(
  () => list.value?.items.reduce((sum, c) => sum + (c.bankCount ?? 0), 0) ?? 0,
)
const ringRatio = computed(() => {
  const total = list.value?.total ?? 0
  if (!total) return 0
  const active = list.value?.items.filter((c) => (c.classCount ?? 0) > 0 || (c.bankCount ?? 0) > 0).length ?? 0
  return Math.min(100, Math.round((active / Math.max(1, list.value?.items.length ?? total)) * 100))
})
const totalStudents = computed(
  () => list.value?.items.reduce((acc, c) => acc + (c.studentCount ?? 0), 0) ?? 0,
)

async function join() {
  const code = await promptText('加入班级', '输入教师提供的班级邀请码')
  if (code)
    await run(async () => {
      await post('/classes/join', { code })
      await load()
    }, '已加入班级')
}

async function open(c: Course) {
  if (admin) {
    await run(async () => {
      rooms.value = await get('/classes', { courseId: c.id })
      inspect.value = c.name
    })
  } else await router.push((student ? '/study/courses/' : '/teach/course/') + c.id)
}

useAssistantPage({
  current: () => undefined,
  editing: () => busy.value || !!form.value?.visible,
  refresh: reload,
})
defineExpose({ reload, form })
</script>

<template>
  <section class="ui-page">
    <ScopeSlot>
      <div class="ie-scope-bar">
        <button v-if="student" class="ui-btn ui-btn-accent" type="button" @click="join">
          <PhKey :size="15" />
          <span>加入班级</span>
        </button>
        <button
          v-else-if="auth.has('course.manage')"
          class="ui-btn ui-btn-accent"
          type="button"
          @click="form?.show()"
        >
          <PhPlus :size="15" />
          <span>创建课程</span>
        </button>
      </div>
    </ScopeSlot>

    <div class="ie-asym">
      <div class="ie-main">
        <section class="solar-summary solar-focus-hero">
          <div class="solar-focus-copy">
            <div class="solar-live">
              <i aria-hidden="true"></i>
              <span>{{ admin ? '教务管理' : student ? '学习空间' : '教师工作台' }}</span>
              <b aria-hidden="true"></b>
              <span>智考云在线考务</span>
            </div>
            <div class="solar-focus-heading">
              <h2>{{ greeting }}，{{ auth.profile?.displayName }}</h2>
              <p v-if="student">选择课程进入班级，查看学习大纲与近期考试。</p>
              <p v-else>安排考试、批阅答卷，随时掌握每个班级的教学进展。</p>
            </div>
            <div class="solar-inline-metrics">
              <div>
                <strong>{{ list?.total ?? 0 }}</strong>
                <span>{{ q ? '匹配课程' : '课程总数' }}</span>
              </div>
              <div v-if="!student">
                <strong>{{ totalClasses }}</strong>
                <span>教学班</span>
              </div>
              <div v-if="!student">
                <strong>{{ totalStudents }}</strong>
                <span>选课人次</span>
              </div>
              <div v-if="!student">
                <strong>{{ totalBanks }}</strong>
                <span>题库数</span>
              </div>
            </div>
            <div v-if="mode === 'TEACHER'" class="demo-hero-actions">
              <button
                v-if="auth.has('course.manage')"
                type="button"
                class="demo-hero-btn white"
                @click="form?.show()"
              >
                <PhPlus :size="15" weight="bold" />
                <span>新建课程</span>
              </button>
              <button
                v-if="auth.has('ai.teach')"
                type="button"
                class="demo-hero-btn outline"
                @click="router.push('/teach/ai')"
              >
                <PhSparkle :size="15" weight="fill" />
                <span>智能备课</span>
              </button>
            </div>
          </div>

          <div class="solar-ring-wrap" aria-hidden="true">
            <div class="solar-ring">
              <svg viewBox="0 0 120 120">
                <defs>
                  <linearGradient id="solarArcGrad" x1="0%" y1="0%" x2="100%" y2="100%">
                    <stop offset="0%" stop-color="#ffdfcf" />
                    <stop offset="100%" stop-color="#ffffff" />
                  </linearGradient>
                </defs>
                <circle class="solar-ring-track" cx="60" cy="60" r="48" />
                <circle
                  class="solar-ring-arc"
                  cx="60"
                  cy="60"
                  r="48"
                  :stroke-dasharray="301.59"
                  :stroke-dashoffset="301.59 * (1 - (student ? (list?.total ? 1 : 0.2) : ringRatio / 100))"
                />
              </svg>
              <div class="solar-ring-meter">
                <strong>{{ student ? (list?.total ?? 0) : ringRatio + '%' }}</strong>
                <span>{{ student ? '已加入课程' : '开课活跃度' }}</span>
              </div>
            </div>
          </div>
        </section>

        <section v-if="mode === 'TEACHER'" class="demo-metrics" aria-label="教学概览">
          <button type="button" class="demo-metric panel" @click="form?.show()">
            <span class="dm-top">
              <span class="dm-ico"><PhBookOpen :size="19" weight="duotone" /></span>
              <span class="dm-tag">在册课程</span>
            </span>
            <strong class="dm-num tabular-nums">{{ list?.total ?? 0 }}</strong>
            <span class="dm-foot">
              <span><b>课程总数</b><small>点击快速新建</small></span>
              <svg class="dm-spark" viewBox="0 0 64 22" aria-hidden="true"><path d="M2 17 Q16 14 26 11 T46 8 T62 4" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"/></svg>
            </span>
          </button>
          <button type="button" class="demo-metric panel" @click="router.push('/teach/banks')">
            <span class="dm-top">
              <span class="dm-ico"><PhBooks :size="19" weight="duotone" /></span>
              <span class="dm-tag">课程题库</span>
            </span>
            <strong class="dm-num tabular-nums">{{ totalBanks }}</strong>
            <span class="dm-foot">
              <span><b>题库数量</b><small>管理与 AI 出题</small></span>
              <svg class="dm-spark" viewBox="0 0 64 22" aria-hidden="true"><path d="M2 16 Q18 18 30 12 T48 9 T62 5" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"/></svg>
            </span>
          </button>
          <button type="button" class="demo-metric panel" @click="router.push('/teach/results')">
            <span class="dm-top">
              <span class="dm-ico"><PhUsersThree :size="19" weight="duotone" /></span>
              <span class="dm-tag">授课覆盖</span>
            </span>
            <strong class="dm-num tabular-nums">{{ totalStudents }}</strong>
            <span class="dm-foot">
              <span><b>选课人次</b><small>{{ totalClasses }} 个教学班</small></span>
              <svg class="dm-spark" viewBox="0 0 64 22" aria-hidden="true"><path d="M2 15 Q16 10 28 13 T48 7 T62 6" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"/></svg>
            </span>
          </button>
          <button type="button" class="demo-metric coral" @click="router.push('/teach/grading')">
            <span class="dm-top">
              <span class="dm-ico"><PhClipboardText :size="19" weight="duotone" /></span>
              <span class="dm-tag">教学进度</span>
            </span>
            <strong class="dm-num tabular-nums">{{ ringRatio }}%</strong>
            <span class="dm-foot">
              <span><b>开课活跃度</b><small>前往阅卷工作台</small></span>
              <svg class="dm-spark" viewBox="0 0 64 22" aria-hidden="true"><path d="M2 16 Q18 12 32 10 T50 6 T62 3" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"/></svg>
            </span>
          </button>
        </section>

        <section v-if="mode === 'TEACHER'" class="demo-shortcuts" aria-label="快捷操作">
          <button type="button" class="demo-shortcut" @click="form?.show()">
            <span class="ds-ico"><PhPlus :size="18" weight="bold" /></span>
            <span class="ds-copy"><b>新建课程</b><small>创建私有或公开课程</small></span>
            <PhCaretRight :size="15" />
          </button>
          <button type="button" class="demo-shortcut" @click="router.push('/teach/banks')">
            <span class="ds-ico"><PhBooks :size="18" weight="duotone" /></span>
            <span class="ds-copy"><b>题库管理</b><small>录入试题与分类管理</small></span>
            <PhCaretRight :size="15" />
          </button>
          <button type="button" class="demo-shortcut" @click="router.push('/teach/papers')">
            <span class="ds-ico"><PhFileText :size="18" weight="duotone" /></span>
            <span class="ds-copy"><b>试卷中心</b><small>手工或智能组卷</small></span>
            <PhCaretRight :size="15" />
          </button>
          <button type="button" class="demo-shortcut" @click="router.push('/teach/exams')">
            <span class="ds-ico"><PhExam :size="18" weight="duotone" /></span>
            <span class="ds-copy"><b>考试管理</b><small>安排考试与监考监控</small></span>
            <PhCaretRight :size="15" />
          </button>
          <button type="button" class="demo-shortcut" @click="router.push('/teach/grading')">
            <span class="ds-ico"><PhClipboardText :size="18" weight="duotone" /></span>
            <span class="ds-copy"><b>阅卷工作台</b><small>AI 辅助批阅主观题</small></span>
            <PhCaretRight :size="15" />
          </button>
          <button type="button" class="demo-shortcut" @click="router.push('/teach/ai')">
            <span class="ds-ico"><PhSparkle :size="18" weight="fill" /></span>
            <span class="ds-copy"><b>智能备课</b><small>上传课件自动出题</small></span>
            <PhCaretRight :size="15" />
          </button>
        </section>

        <div class="stat-grid" v-else-if="!student && list?.items.length">
          <article v-for="item in totals" :key="item.label">
            <small>本页{{item.label}}</small>
            <strong>{{item.value}}</strong>
          </article>
        </div>
        <section class="ui-card">
          <form class="bar" @submit.prevent="reload">
            <div class="row" style="flex: 1">
              <input
                v-model.trim="q"
                type="search"
                style="width: min(320px, 100%)"
                placeholder="查找课程名称…"
                aria-label="搜索课程名称"
              />
              <button class="btn" :disabled="busy"><PhMagnifyingGlass :size="15" /> 搜索</button>
            </div>
            <span class="tag neutral tabular-nums">共 {{ list?.total ?? 0 }} 门课程</span>
          </form>

          <div v-if="error" class="alert error">
            {{ error }} <button class="link" @click="reload">重试</button>
          </div>

          <div v-else-if="busy && !list" class="shelf">
            <div v-for="i in 3" :key="i" class="ie-skeleton" style="height: 220px; border-radius: 22px" />
          </div>

          <div v-else-if="!list?.total" class="empty">
            <PhBookOpen :size="36" weight="duotone" style="margin-bottom: 8px; opacity: 0.65" />
            <div style="font-weight: 600; color: var(--ink); margin-bottom: 4px">
              {{ busy ? '正在读取…' : '暂无课程' }}
            </div>
            <p v-if="!busy" style="margin: 0">
              {{
                q
                  ? '尝试更换搜索词'
                  : student
                    ? '向老师索取邀请码，即可加入教学班。'
                    : admin
                      ? '教师创建课程后将在这里显示。'
                      : '创建第一门课程，开始安排教学。'
              }}
            </p>
          </div>

          <div v-else class="shelf ie-stagger">
            <button
              v-for="(c, i) in list.items"
              :key="c.id"
              type="button"
              class="course-card"
              @click="open(c)"
            >
              <div class="cover" :class="'tone' + (i % 4)">
                <div>
                  <small>{{ c.term || '待设置学期' }}</small>
                  <h3>{{ c.name }}</h3>
                </div>
                <span class="cover-arr"><PhArrowUpRight :size="16" /></span>
              </div>
              <div class="facts">
                <div class="bar" style="margin-bottom: 10px">
                  <span class="muted">{{ c.teacher }} · 任课教师</span>
                  <span class="tag" :class="{ neutral: c.visibility === 'PRIVATE' }">
                    {{ visibility[c.visibility] }}
                  </span>
                </div>
                <p v-if="student" class="row" style="margin: 0"><PhStudent />{{ c.classNames }}</p>
                <div v-else class="stats tabular-nums">
                  <span><PhUsersThree />{{ c.classCount }} 班</span>
                  <span><PhStudent />{{ c.studentCount }} 人</span>
                  <span><PhTreeStructure />{{ c.pointCount }} 节点</span>
                  <span><PhBooks />{{ c.bankCount }} 题库</span>
                </div>
              </div>
            </button>
          </div>
          <PagerNav :page="list" @change="(p) => run(() => load(p))" />
        </section>

        <section v-if="inspect" class="ui-card stack">
          <div class="bar" style="margin-bottom: 0">
            <h3>{{ inspect }} · 教学班明细</h3>
            <button class="link" type="button" @click="inspect = ''">收起</button>
          </div>
          <div v-if="!rooms.length" class="empty">暂未建班</div>
          <div v-else class="ie-well stack" style="gap: 8px">
            <div v-for="r in rooms" :key="r.id" class="bar" style="margin: 0; padding: 6px 8px">
              <strong>{{ r.name }}</strong>
              <div class="row">
                <span class="muted tabular-nums">{{ r.memberCount }} 人</span>
                <span class="tag" :class="r.published ? 'ok' : 'neutral'">
                  {{ r.published ? '已开放' : '未开放' }}
                </span>
              </div>
            </div>
          </div>
        </section>
      </div>

      <CourseAgenda v-if="mode==='TEACHER' && auth.has('exam.manage')" :courses="list?.items ?? []"/>
      <aside v-else class="ie-vpanel">
        <div class="ie-vp-head">
          <span class="ie-vp-tag">
            <PhBookOpen :size="14" weight="duotone" />
            <span>课程班级纵览</span>
          </span>
        </div>

        <div>
          <span class="ie-vp-eyebrow">智考云 · 教学组织</span>
          <h2 class="ie-vp-title">{{ student ? "我的学习空间" : "教学概览" }}</h2>
          <div class="ie-vp-num-row">
            <strong class="tabular-nums">{{ list?.total ?? 0 }}</strong>
            <span>门在册课程</span>
          </div>
        </div>

        <div class="ie-vp-list">
          <div class="ie-vp-item">
            <div class="ie-vp-item-top">
              <strong>本页教学班总数</strong>
              <span class="tabular-nums">{{ totalClasses }} 个班级</span>
            </div>
          </div>
          <div class="ie-vp-item">
            <div class="ie-vp-item-top">
              <strong>本页覆盖学生</strong>
              <span class="tabular-nums">{{ totalStudents }} 人次</span>
            </div>
          </div>
        </div>

        <div class="ie-vp-foot">
          <button
            v-if="student"
            class="ie-vp-btn ie-vp-btn-white"
            type="button"
            @click="join"
          >
            加入班级
          </button>
          <button
            v-else-if="auth.has('course.manage')"
            class="ie-vp-btn ie-vp-btn-white"
            type="button"
            @click="form?.show()"
          >
            <PhPlus :size="14" /> 创建课程
          </button>
          <button class="ie-vp-btn ie-vp-btn-glass" type="button" :disabled="busy" @click="reload">
            刷新课程 →
          </button>
        </div>
      </aside>
    </div>

    <CourseForm ref="form" @saved="open" />
  </section>
</template>

<style scoped>
.stat-grid{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:12px}
.stat-grid article{display:grid;gap:8px;border:1px solid #fff;border-radius:22px;padding:18px;background:#ffffffce;box-shadow:var(--shadow-card)}
.stat-grid small{color:var(--ink-secondary);font-size:13px}
.stat-grid strong{font-size:clamp(24px,2vw,36px);font-weight:560}
@media(max-width:650px){.stat-grid{gap:6px}.stat-grid article{padding:12px 6px;text-align:center;border-radius:16px}.stat-grid small{font-size:11px}.stat-grid strong{font-size:20px}}
@media(max-width:380px){.stat-grid{grid-template-columns:repeat(2,minmax(0,1fr))}}
.shelf {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(290px, 100%), 1fr));
  gap: 16px;
}

.course-card {
  padding: 0;
  overflow: hidden;
  border-radius: 20px;
  border: 1px solid rgba(20, 32, 26, 0.07);
  background: #ffffff;
  text-align: left;
  cursor: pointer;
  display: grid;
  grid-template-rows: auto 1fr;
  box-shadow: 0 2px 12px -4px rgba(15, 23, 42, 0.045);
  transition:
    transform 0.24s var(--ease-spring),
    box-shadow 0.24s var(--ease-smooth),
    border-color 0.2s var(--ease-smooth);
}

.course-card:hover {
  transform: translateY(-3px);
  border-color: rgba(20, 32, 26, 0.14);
  box-shadow: 0 16px 32px -14px rgba(15, 23, 42, 0.12);
}

.cover {
  min-height: 126px;
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  padding: 18px 20px;
  color: #ffffff;
}

.tone0 {
  background: linear-gradient(145deg, #2d6c86 0%, #3d8797 100%);
}
.tone1 {
  background: linear-gradient(145deg, #5e6d92 0%, #7d89ab 100%);
}
.tone2 {
  background: linear-gradient(145deg, #3c7a62 0%, #599c7e 100%);
}
.tone3 {
  background: linear-gradient(145deg, #9f677f 0%, #ba837e 100%);
}

.cover small {
  color: rgba(255, 255, 255, 0.78);
  font-size: 11.5px;
}

.cover h3 {
  margin: 8px 0 0;
  font-size: 18px;
  font-weight: 580;
  line-height: 1.35;
  color: #ffffff;
}

.cover-arr {
  width: 30px;
  height: 30px;
  border-radius: 999px;
  display: grid;
  place-items: center;
  background: rgba(255, 255, 255, 0.18);
  flex-shrink: 0;
}

.facts {
  padding: 14px 18px 16px;
  font-size: 12.8px;
}

.stats {
  display: flex;
  gap: 8px 14px;
  flex-wrap: wrap;
  border-top: 1px solid rgba(20, 32, 26, 0.06);
  padding-top: 12px;
  color: var(--ink-secondary);
}

.stats span {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  font-size: 12px;
}

/* === Demo Workspace Parity: Hero Actions, 4 KPI Cards & 6 Shortcuts === */
.demo-hero-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 14px;
}
.demo-hero-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 9px 16px;
  border-radius: 999px;
  font-size: 13.5px;
  font-weight: 600;
  cursor: pointer;
  transition: transform 0.18s ease, box-shadow 0.18s ease, background 0.18s ease;
}
.demo-hero-btn.white {
  background: #ffffff;
  color: #b4432a;
  border: 1px solid rgba(255, 255, 255, 0.95);
  box-shadow: 0 8px 20px -8px rgba(102, 24, 10, 0.35);
}
.demo-hero-btn.outline {
  background: rgba(255, 255, 255, 0.18);
  color: #ffffff;
  border: 1px solid rgba(255, 255, 255, 0.55);
}
.demo-hero-btn:hover {
  transform: translateY(-1px);
}

.demo-metrics {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
}
.demo-metric {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 12px;
  padding: 16px 18px;
  border-radius: 22px;
  text-align: left;
  cursor: pointer;
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}
.demo-metric.panel {
  background: rgba(255, 255, 255, 0.88);
  border: 1px solid rgba(255, 255, 255, 0.95);
  box-shadow: 0 10px 26px -14px rgba(14, 48, 78, 0.2);
  color: #0b2942;
}
.demo-metric.coral {
  background: linear-gradient(135deg, #ff7a59, #f45d48 55%, #e64963);
  border: 1px solid rgba(255, 255, 255, 0.35);
  box-shadow: 0 14px 30px -12px rgba(230, 73, 99, 0.45);
  color: #ffffff;
}
.demo-metric:hover {
  transform: translateY(-2px);
}
.dm-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.dm-ico {
  width: 36px;
  height: 36px;
  border-radius: 12px;
  display: grid;
  place-items: center;
  background: rgba(11, 41, 66, 0.06);
  color: #0e6b8e;
}
.demo-metric.coral .dm-ico {
  background: rgba(255, 255, 255, 0.22);
  color: #ffffff;
}
.dm-tag {
  font-size: 11.5px;
  font-weight: 600;
  padding: 3px 9px;
  border-radius: 999px;
  background: rgba(11, 41, 66, 0.06);
  color: #46657d;
}
.demo-metric.coral .dm-tag {
  background: rgba(255, 255, 255, 0.22);
  color: #ffffff;
}
.dm-num {
  font-size: 28px;
  line-height: 1.1;
  font-weight: 720;
  letter-spacing: -0.02em;
}
.dm-foot {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 8px;
}
.dm-foot b {
  display: block;
  font-size: 13px;
  font-weight: 640;
}
.dm-foot small {
  display: block;
  font-size: 11.5px;
  opacity: 0.72;
  margin-top: 2px;
}
.dm-spark {
  width: 56px;
  height: 20px;
  color: #1690ba;
  flex-shrink: 0;
}
.demo-metric.coral .dm-spark {
  color: rgba(255, 255, 255, 0.9);
}

.demo-shortcuts {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}
.demo-shortcut {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 13px 15px;
  border-radius: 18px;
  background: rgba(255, 255, 255, 0.86);
  border: 1px solid rgba(255, 255, 255, 0.95);
  box-shadow: 0 8px 20px -14px rgba(14, 48, 78, 0.22);
  color: #0b2942;
  text-align: left;
  cursor: pointer;
  transition: transform 0.18s ease, border-color 0.18s ease, background 0.18s ease;
}
.demo-shortcut:hover {
  transform: translateY(-2px);
  border-color: #8fd2ec;
  background: #ffffff;
}
.ds-ico {
  width: 38px;
  height: 38px;
  border-radius: 12px;
  background: linear-gradient(135deg, #e7f6fd, #f3f9fc);
  color: #0c6c8f;
  display: grid;
  place-items: center;
  flex-shrink: 0;
}
.ds-copy {
  flex: 1;
  min-width: 0;
}
.ds-copy b {
  display: block;
  font-size: 13.5px;
  font-weight: 640;
}
.ds-copy small {
  display: block;
  font-size: 11.5px;
  color: #5b768c;
  margin-top: 2px;
}
@media (max-width: 1100px) {
  .demo-metrics {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .demo-shortcuts {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 640px) {
  .demo-metrics,
  .demo-shortcuts {
    grid-template-columns: 1fr;
  }
}

</style>
