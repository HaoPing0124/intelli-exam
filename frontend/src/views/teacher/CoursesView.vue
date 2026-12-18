<script setup lang="ts">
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
import CourseForm from '../../components/CourseForm.vue'
import PagerNav from '../../components/PagerNav.vue'
const auth = useAuth(),
  router = useRouter()
const mode = auth.profile!.kind,
  student = mode === 'STUDENT',
  admin = mode === 'ADMIN'
const title = computed(() => (student ? '我的课程' : admin ? '课程与班级' : '课程工作台'))
const form = ref<InstanceType<typeof CourseForm>>()
const list = ref<Page<Course>>(),
  q = ref(''),
  inspect = ref(''),
  rooms = ref<Room[]>([])
const { run, error, busy } = useAction()
async function load(page = 1) {
  list.value = await get('/courses', { page, q: q.value })
}
function reload() {
  return run(() => load())
}
onMounted(reload)
watch(() => router.currentRoute.value.query.refresh, reload)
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
defineExpose({ reload, form })
</script>
<template>
  <div class="heading">
    <div>
      <h1>{{ title }}</h1>
      <p>
        {{ list?.total ?? '—' }} 门课程 ·
        {{
          admin
            ? '查看开课与教学班情况'
            : student
              ? '查看已加入的班级与课程大纲'
              : '管理教学班、知识点与题库'
        }}
      </p>
    </div>
    <button v-if="student" class="btn primary" @click="join"><PhKey :size="18" />加入班级</button>
    <button v-else-if="auth.has('course.manage')" class="btn primary" @click="form?.show()">
      <PhPlus :size="18" />创建课程
    </button>
  </div>
  <div class="bar">
    <form class="row" @submit.prevent="reload">
      <input v-model.trim="q" type="search" placeholder="查找课程" aria-label="搜索课程名称" /><button
        class="btn"
        :disabled="busy"
      >
        <PhMagnifyingGlass />搜索
      </button>
    </form>
  </div>
  <div class="alert error" v-if="error">
    {{ error }} <button class="link" @click="reload">重试</button>
  </div>
  <div v-else-if="!list?.total" class="panel empty">
    <PhBookOpen :size="48" weight="duotone" />
    <h2>{{ busy ? '正在读取…' : '暂无课程' }}</h2>
    <p v-if="!busy">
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
  <div v-else class="shelf">
    <button class="sheet course" v-for="(c, i) in list.items" :key="c.id" @click="open(c)">
      <div class="cover" :class="'color' + (i % 4)">
        <div>
          <small>{{ c.term || '待设置学期' }}</small>
          <h2>{{ c.name }}</h2>
        </div>
        <PhArrowUpRight :size="22" />
      </div>
      <div class="facts">
        <div class="bar">
          <span class="muted">{{ c.teacher }} · 任课教师</span
          ><span class="tag" :class="{ neutral: c.visibility === 'PRIVATE' }">{{
            visibility[c.visibility]
          }}</span>
        </div>
        <p v-if="student" class="row"><PhStudent />{{ c.classNames }}</p>
        <div v-else class="stats">
          <span><PhUsersThree />{{ c.classCount }} 班</span
          ><span><PhStudent />{{ c.studentCount }} 人</span
          ><span><PhTreeStructure />{{ c.pointCount }} 节点</span
          ><span><PhBooks />{{ c.bankCount }} 题库</span>
        </div>
      </div>
    </button>
  </div>
  <PagerNav :page="list" @change="(p) => run(() => load(p))" />
  <CourseForm ref="form" @saved="open" />
  <section v-if="inspect" class="panel stack" style="margin-top: 20px">
    <div class="bar">
      <h2>{{ inspect }} · 班级</h2>
      <button class="link" @click="inspect = ''">收起</button>
    </div>
    <div v-if="!rooms.length">暂未建班</div>
    <div v-for="r in rooms" :key="r.id" class="row">
      {{ r.name }} · {{ r.memberCount }} 人
      <span class="tag">{{ r.published ? '已开放' : '未开放' }}</span>
    </div>
  </section>
</template>
<style scoped>
.shelf {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(315px, 100%), 1fr));
  gap: 22px;
}
.course {
  text-align: left;
  transition:
    border-color 0.2s,
    box-shadow 0.2s;
  display: grid;
  grid-template-rows: auto 1fr;
}
.course:hover {
  border-color: #73aea8;
  box-shadow: 0 8px 24px #164c5e12;
}
.cover {
  min-height: 152px;
  display: flex;
  justify-content: space-between;
  gap: 12px;
  padding: 23px 24px;
  color: white;
  isolation: isolate;
  position: relative;
  overflow: hidden;
  background: #194365;
}
.cover:after {
  content: '';
  position: absolute;
  inset: 0 0 0 20%;
  z-index: -1;
  background: url(/campus.svg) no-repeat right 57% / cover;
  opacity: 0.34;
  mask-image: linear-gradient(to right, transparent, #000 99%);
}
.color1 {
  background: #176560;
}
.color2 {
  background: #305477;
}
.color3 {
  background: #435573;
}
.cover small {
  color: #dbeded;
  letter-spacing: 0.04em;
}
.cover h2 {
  font-size: 22px;
  line-height: 1.45;
  overflow-wrap: anywhere;
  margin-top: 12px;
}
.facts {
  padding: 18px 20px;
  font-size: 13px;
}
.stats {
  display: flex;
  gap: 10px 16px;
  flex-wrap: wrap;
  border-top: 1px solid var(--line);
  padding-top: 16px;
}
.stats span {
  display: flex;
  gap: 4px;
  align-items: center;
}
.stats svg {
  color: var(--muted);
  font-size: 17px;
}
</style>
