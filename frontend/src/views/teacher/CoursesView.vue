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
        <section class="solar-summary">
          <div>
            <small>{{admin?'教务管理':student?'我的学习':'教师工作台'}}</small>
            <h2>你好，{{auth.profile?.displayName}}</h2>
            <p v-if="student">选择课程，查看班级与学习大纲。</p>
            <p v-else>管理课程、教学班与题库，查看考试安排。</p>
          </div>
          <div class="solar-count"><b>{{list?.total ?? '—'}}</b><small>{{q?'匹配课程':'课程总数'}}</small></div>
        </section>

        <div class="stat-grid" v-if="!student && list?.items.length">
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
</style>
