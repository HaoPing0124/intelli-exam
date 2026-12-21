<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElDialog } from 'element-plus'
import {
  PhArrowLeft,
  PhPlus,
  PhPencilSimple,
  PhUserPlus,
  PhCopy,
  PhArrowsClockwise,
  PhTreeStructure,
  PhBooks,
  PhUsersThree,
} from '@phosphor-icons/vue'
import { get, post, put, type Page } from '../../api/client'
import { useAction, confirmAction, promptText } from '../../api/actions'
import { useAuth } from '../../stores/auth'
import {
  type Course,
  type Person,
  type Room,
  type Bank,
  type Point,
  outline,
  visibility,
} from '../../api/courses'
import { useAssistantPage } from '../../api/assistant'
import CourseForm from '../../components/CourseForm.vue'
import PagerNav from '../../components/PagerNav.vue'
const auth = useAuth(),
  route = useRoute()
const id = String(route.params.id),
  path = '/courses/' + id,
  teacher = auth.has('course.manage')
const course = ref<Course>(),
  rooms = ref<Room[]>([]),
  points = ref<Point[]>([]),
  banks = ref<Bank[]>([])
const owner = computed(() => course.value?.createdBy === auth.profile?.id)
const tree = computed(() => outline(points.value))
const { run, busy, error } = useAction()
const form = ref<InstanceType<typeof CourseForm>>()
const binding = ref(false),
  sources = ref<Course[]>([]),
  source = ref(''),
  sourceRooms = ref<Room[]>([]),
  bound = ref('')
const publishing = ref(false),
  publishIds = ref<string[]>([])
const roster = ref(false),
  selected = ref<Room>(),
  members = ref<Page<Person>>(),
  accounts = ref('')
const editor = ref(false),
  point = ref<Point>(),
  node = ref({ name: '', parentId: null as string | null, sortNo: 1 })
const load = async () => {
  const params = { courseId: id }
  const [c, p] = await Promise.all([get<Course>(path), get<Point[]>('/knowledge-points', params)])
  course.value = c
  points.value = p
  if (teacher) {
    rooms.value = await get('/classes', params)
    if (auth.has('question.manage')) banks.value = await get('/question-banks', params)
  }
}
const reload = () => run(load)
let ready: Promise<boolean>
onMounted(() => { ready = reload() })
watch(() => route.query.refresh, reload)
const addRoom = async (initial = '') => {
  const name = await promptText('创建班级', '请输入教学班名称', initial)
  if (name)
    await run(async () => {
      await post('/classes', { courseId: id, name })
      await load()
    }, '已创建空班级')
}
const manageClass = async (r: Room, action: string) => {
  const rotate = action === 'rotate'
  const name = action === 'rename' ? await promptText('编辑班级', '班级名称', r.name) : r.name
  if (!name || (rotate && !(await confirmAction('原邀请码将立即失效，确认生成新的邀请码？'))))
    return
  await run(async () => {
    await put('/classes/' + r.id, {
      name,
      inviteEnabled: action === 'toggle' ? !r.inviteEnabled : r.inviteEnabled,
      rotate,
      version: r.version,
    })
    await load()
  }, '班级已更新')
}
async function bindOpen() {
  await run(async () => {
    sources.value = (await get<Page<Course>>('/courses', { size: 100 })).items.filter(
      (c) => c.createdBy === auth.profile?.id && c.id !== id,
    )
    source.value = ''
    sourceRooms.value = []
    bound.value = ''
    binding.value = true
  })
}
function chooseSource() {
  return run(async () => {
    bound.value = ''
    sourceRooms.value = (await get<Room[]>('/classes', { courseId: source.value })).filter(
      (r) => r.courseId === source.value,
    )
  })
}
async function bind() {
  if (!(await confirmAction('班级的学生名单会随原班级同步，暂不向学生开放本课程。', '关联教学班')))
    return
  await run(async () => {
    await post(path + '/classes/' + bound.value)
    binding.value = false
    await load()
  }, '已关联班级')
}
function openPublish() {
  publishIds.value = rooms.value.filter((r) => !r.published).map((r) => r.id)
  publishing.value = true
}
function publish() {
  return run(async () => {
    await post(path + '/publish', { classIds: publishIds.value, version: course.value?.version })
    publishing.value = false
    await load()
  }, '已按选择开放班级')
}
async function readRoster(page = 1) {
  members.value = await get('/classes/' + selected.value?.id + '/members', { page })
}
const viewMembers = (r: Room) =>
  run(async () => {
    selected.value = r
    accounts.value = ''
    await readRoster()
    roster.value = true
  })
async function changeMembers(person?: Person) {
  if (
    person &&
    !(await confirmAction('确定从班级移除 ' + person.displayName + '？已发布考试的名单不会改变。'))
  )
    return
  await run(async () => {
    await post('/classes/' + selected.value?.id + '/members', {
      accounts: person ? [person.account] : accounts.value.split(/[，,\s]+/).filter(Boolean),
      remove: !!person,
    })
    accounts.value = ''
    await readRoster()
    await load()
  }, '名单已更新')
}
async function addTeacher(person?: Person) {
  const account =
    person?.account ||
    (await promptText('添加协作教师', '输入教师账号。协作教师可以管理本课程的班级、题库和考试。'))
  if (
    !account ||
    (person && !(await confirmAction('撤销 ' + person.displayName + ' 的授课权限？')))
  )
    return
  await run(async () => {
    await post(path + '/teachers', { account, remove: !!person })
    await load()
  }, '协作权限已更新')
}
function edit(p?: Point, parentId: string | null = null) {
  point.value = p
  node.value = p
    ? { name: p.name, parentId: p.parentId, sortNo: p.sortNo }
    : {
        name: '',
        parentId,
        sortNo:
          Math.max(0, ...points.value.filter((x) => x.parentId === parentId).map((x) => x.sortNo)) +
          1,
      }
  editor.value = true
}
function savePoint() {
  return run(async () => {
    const data = { ...node.value, courseId: id, version: point.value?.version }
    if (point.value) await put('/knowledge-points/' + point.value.id, data)
    else await post('/knowledge-points', data)
    editor.value = false
    await load()
  }, '知识点已保存')
}
async function addBank(initial = '') {
  const name = await promptText('创建题库', '输入题库名称', initial)
  if (name)
    await run(async () => {
      await post('/question-banks', { courseId: id, name })
      await load()
    }, '已创建题库')
}
function copy(text: string) {
  return run(() => navigator.clipboard.writeText(text), '邀请码已复制')
}
const hasDraft = () => !!form.value?.visible || binding.value || publishing.value || roster.value || editor.value
useAssistantPage({
  current: () => course.value && {type:'course',id,name:course.value.name,term:course.value.term},
  editing: () => busy.value || hasDraft(),
  refresh: reload,
  async prefill(hint) {
    await ready
    if (!teacher || !course.value || id!==hint.courseId || busy.value || hasDraft()) return
    if(hint.action==='class.createEmpty') await addRoom(hint.name)
    if(hint.action==='bank.createEmpty' && auth.has('question.manage')) await addBank(hint.name)
    if(hint.action==='chapter.add') {
      edit()
      node.value.name=hint.name || ''
    }
    if(hint.action==='course.bindClass' && owner.value) await bindOpen()
    if(hint.action==='course.publish' && owner.value && rooms.value.some(r=>!r.published)) {
      // 手工接续时不把“一个班”扩大成默认全选。
      publishIds.value=[]
      publishing.value=true
    }
  },
})
defineExpose({ form, reload })
</script>
<template>
  <div class="stack">
    <RouterLink class="row" :to="teacher ? '/teach' : '/study/courses'"
      ><PhArrowLeft />全部课程</RouterLink
    >
    <p v-if="error" class="alert error">
      {{ error }} <button class="link" @click="reload">重新读取</button>
    </p>
    <div v-if="!course && busy" class="empty">加载课程…</div>
    <template v-if="course">
      <section class="panel overview">
        <div class="bar">
          <div>
            <div class="row">
              <span class="tag">{{ visibility[course.visibility] }}</span><small
                >{{ course.term || '未设置学期' }} · {{ course.code }}</small
              >
            </div>
            <h1>{{ course.name }}</h1>
          </div>
          <div class="actions" v-if="teacher">
            <button class="btn" @click="form?.show(course)"><PhPencilSimple />编辑课程</button
            ><button
              class="btn primary"
              v-if="owner"
              :disabled="!rooms.some((r) => !r.published)"
              @click="openPublish"
            >
              开放班级
            </button>
          </div>
        </div>
        <p v-if="course.description">{{ course.description }}</p>
        <div v-if="teacher" class="row team">
          <small>任课教师</small
          ><span v-for="p in course.teachers" :key="p.id"
            >{{ p.displayName }} <small v-if="p.id === course.createdBy">负责人</small
            ><button v-else-if="owner" class="link danger" @click="addTeacher(p)">
              移除
            </button></span
          >
          <button v-if="owner" class="link" @click="addTeacher()"><PhUserPlus /> 添加教师</button>
        </div>
      </section>
      <div :class="teacher ? 'grid split' : 'stack'">
        <div class="stack" v-if="teacher">
          <section class="panel">
            <div class="bar">
              <h2 class="row"><PhUsersThree />教学班</h2>
              <div class="actions">
                <button class="link" v-if="owner" @click="bindOpen">关联已有班级</button
                ><button class="btn" @click="addRoom()"><PhPlus />创建班级</button>
              </div>
            </div>
            <p class="empty" v-if="!rooms.length">先创建班级，向学生开放后即可使用邀请码。</p>
            <article class="room" v-for="r in rooms" :key="r.id">
              <div class="bar">
                <h3>
                  {{ r.name }}
                  <span class="tag" :class="{ neutral: !r.published }">{{
                    r.published ? '已开放' : '未开放'
                  }}</span>
                </h3>
                <button class="link" v-if="r.courseId === id" @click="viewMembers(r)">
                  学生名单 · {{ r.memberCount }} 人</button
                ><small v-else>关联班级 · {{ r.memberCount }} 人</small>
              </div>
              <template v-if="r.courseId === id">
                <div class="row">
                  <small class="muted">邀请码</small
                  ><code v-if="r.inviteEnabled">{{ r.inviteCode }}</code
                  ><span v-else>已停用</span>
                  <button
                    v-if="r.inviteEnabled"
                    class="icon"
                    aria-label="复制邀请码"
                    @click="copy(r.inviteCode!)"
                  >
                    <PhCopy />
                  </button>
                </div>
                <div class="actions">
                  <button class="link" @click="manageClass(r, 'rename')">改名</button
                  ><button class="link" @click="manageClass(r, 'toggle')">
                    {{ r.inviteEnabled ? '停用' : '启用' }}邀请</button
                  ><button class="link" @click="manageClass(r, 'rotate')">
                    <PhArrowsClockwise /> 换码
                  </button>
                </div>
              </template>
            </article>
          </section>
          <section class="panel" v-if="auth.has('question.manage')">
            <div class="bar">
              <h2 class="row"><PhBooks />题库</h2>
              <button class="btn" @click="addBank()"><PhPlus />创建题库</button>
            </div>
            <p v-if="!banks.length" class="muted">暂无题库</p>
            <div class="row">
              <RouterLink
                class="tag"
                v-for="b in banks"
                :key="b.id"
                :to="{ path: '/teach/banks', query: { course: id, bank: b.id } }"
                >{{ b.name }}</RouterLink
              >
            </div>
          </section>
        </div>
        <section class="panel" style="align-self: start">
          <div class="bar">
            <h2 class="row"><PhTreeStructure />课程大纲</h2>
            <button v-if="teacher" class="link" @click="edit()">新增章节</button>
          </div>
          <div v-if="!tree.length" class="empty">还没有知识点</div>
          <div
            v-for="p in tree"
            :key="p.id"
            class="point"
            :style="{ paddingLeft: Math.min(4, p.level) * 16 + 'px' }"
          >
            <span>{{ p.index }} · {{ p.name }}</span>
            <div v-if="teacher" class="actions">
              <button class="icon" :aria-label="'编辑' + p.name" @click="edit(p)">
                <PhPencilSimple /></button
              ><button
                class="icon"
                :aria-label="'添加' + p.name + '子节点'"
                @click="edit(undefined, p.id)"
              >
                <PhPlus />
              </button>
            </div>
          </div>
        </section>
      </div>
    </template>
  </div>
  <CourseForm ref="form" @saved="reload" />
  <ElDialog v-model="editor" :title="point ? '编辑知识点' : '添加知识点'" width="460px">
    <form class="form" @submit.prevent="savePoint">
      <label>知识点名称<input v-model.trim="node.name" required maxlength="100" /></label>
      <label
        >上级节点<select v-model="node.parentId">
          <option :value="null">一级章节</option>
          <option v-for="p in tree.filter((p) => p.id !== point?.id)" :value="p.id" :key="p.id">
            {{ p.path }}
          </option>
        </select></label
      >
      <label>同级排序<input type="number" v-model.number="node.sortNo" min="0" required /></label>
      <button class="btn primary" :disabled="busy">保存知识点</button>
    </form></ElDialog
  >
  <ElDialog title="关联已有班级" width="480px" v-model="binding">
    <form class="form" @submit.prevent="bind">
      <label
        >来源课程<select v-model="source" required @change="chooseSource">
          <option value="" disabled>选择本人负责的课程</option>
          <option v-for="c in sources" :key="c.id" :value="c.id">{{ c.name }} {{ c.term }}</option>
        </select></label
      >
      <label
        >教学班<select v-model="bound" required>
          <option value="" disabled>选择教学班</option>
          <option v-for="r in sourceRooms" :key="r.id" :value="r.id">
            {{ r.name }} · {{ r.memberCount }} 人
          </option>
        </select></label
      >
      <button class="btn primary" :disabled="!bound || busy">关联班级</button>
    </form></ElDialog
  >
  <ElDialog title="确认开放范围" width="480px" v-model="publishing">
    <div class="form">
      <p>《{{ course?.name }}》将对所选班级的现有和后续学生开放，不额外发送通知。</p>
      <label class="check" v-for="r in rooms.filter((r) => !r.published)" :key="r.id"
        ><input type="checkbox" :value="r.id" v-model="publishIds" />{{ r.name }} ·
        {{ r.memberCount }} 人</label
      >
      <button class="btn primary" :disabled="!publishIds.length || busy" @click="publish">
        确认开放
      </button>
    </div></ElDialog
  >
  <ElDialog v-model="roster" :title="selected?.name + ' · 学生名单'" width="630px">
    <form class="form" @submit.prevent="changeMembers()">
      <label
        >学生账号<textarea
          v-model="accounts"
          required
          placeholder="用换行或逗号分隔，每批最多 200 人"
        ></textarea></label
      ><button class="btn primary" :disabled="busy">添加到班级</button>
    </form>
    <div class="stack" style="margin-top: 18px">
      <p v-if="!members?.total" class="muted">班级中还没有学生。</p>
      <div class="bar" v-for="m in members?.items" :key="m.id">
        <span>{{ m.displayName }} · {{ m.account }} {{ m.studentNo }}</span
        ><button class="link danger" @click="changeMembers(m)">移除</button>
      </div>
    </div>
    <PagerNav :page="members" @change="(p) => run(() => readRoster(p))"
  /></ElDialog>
</template>
<style scoped>
.overview {
  border-top: 4px solid var(--accent);
}
.overview h1 {
  margin-top: 10px;
}
.overview p {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.team {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--line);
}
small {
  color: var(--muted);
}
.room,
.point {
  padding: 14px 0;
  border-top: 1px solid var(--line);
}
.room .bar {
  margin-bottom: 2px;
}
.point {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  padding-block: 5px;
}
.point span {
  min-width: 0;
  overflow-wrap: anywhere;
}
.point .actions {
  flex-wrap: nowrap;
}
.point button {
  width: 32px;
}
code {
  color: var(--ink);
  font-size: 15px;
  background: #f3f6fa;
  padding: 4px 8px;
  border-radius: 6px;
}
</style>
