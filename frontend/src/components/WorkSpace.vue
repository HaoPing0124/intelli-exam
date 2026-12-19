<script setup lang="ts">
import { computed, ref, onMounted, watch, type Component } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  PhSquaresFour,
  PhUsersThree,
  PhShieldCheck,
  PhSlidersHorizontal,
  PhClipboardText,
  PhBookOpen,
  PhFileText,
  PhExam,
  PhChartBar,
  PhSparkle,
  PhSignOut,
  PhList,
  PhBell,
  PhPencilLine,
  PhNotepad,
  PhStudent,
  PhBookBookmark,
  PhFirstAidKit,
  PhCpu,
  PhX,
} from '@phosphor-icons/vue'
import { ElDrawer } from 'element-plus'
import { useAuth, type Profile } from '../stores/auth'
import { available, homeOf } from '../router'
import { get, post, type Page } from '../api/client'
import { formatTime, useAction } from '../api/actions'
import BrandMark from './BrandMark.vue'
import PagerNav from './PagerNav.vue'
const props = defineProps<{ profile: Profile }>()
const auth = useAuth(),
  route = useRoute(),
  router = useRouter()
const icons: Record<string, Component> = {
  'system.overview': PhSquaresFour,
  'user.manage': PhUsersThree,
  'role.manage': PhShieldCheck,
  'course.inspect': PhBookOpen,
  'exam.operate': PhFirstAidKit,
  'ai.manage': PhCpu,
  'log.read': PhClipboardText,
  'config.manage': PhSlidersHorizontal,
  'course.manage': PhBookOpen,
  'question.manage': PhBookBookmark,
  'paper.manage': PhFileText,
  'exam.manage': PhExam,
  'grading.manage': PhPencilLine,
  'score.analyze': PhChartBar,
  'ai.teach': PhSparkle,
  'exam.take': PhExam,
  'course.join': PhStudent,
  'score.read': PhChartBar,
  'wrong.review': PhNotepad,
  'ai.study': PhSparkle,
}
const open = ref(false)
const links = computed(() => props.profile.menus.filter((m) => available(m.route)))
const area = computed(
  () => ({ ADMIN: '管理中心', TEACHER: '教师空间', STUDENT: '学习空间' })[props.profile.kind],
)
const active = computed(() => route.meta.parent || route.path)
const title = computed(
  () =>
    links.value.find((m) => m.route === active.value)?.name ||
    (route.path === '/profile' ? '个人中心' : '工作台'),
)
watch(
  () => route.path,
  () => {
    open.value = false
    document.title = title.value + ' · 智考云'
  },
  { immediate: true },
)
async function logout() {
  try {
    await auth.logout()
  } finally {
    await router.replace('/')
  }
}
interface Notice {
  id: string
  title: string
  content: string
  readAt?: string
  createdAt: string
}
const drawer = ref(false)
const notes = ref<Page<Notice>>()
const { run, busy } = useAction()
const load = (page = 1) =>
  run(async () => {
    notes.value = await get('/notifications', { page })
  })
onMounted(() => load())
async function mark(n: Notice) {
  if (!n.readAt)
    await run(async () => {
      await post('/notifications/' + n.id + '/read')
      n.readAt = new Date().toISOString()
    })
}
</script>
<template>
  <div class="workspace">
    <button v-if="open" class="scrim" aria-label="收起导航" @click="open = false"></button>
    <aside class="side" :class="{ expanded: open }">
      <RouterLink class="wordmark" :to="homeOf(profile)" title="智考云"><BrandMark /></RouterLink>
      <div class="side-caption">{{ area }}</div>
      <nav aria-label="快捷图标导航">
        <RouterLink
          v-for="link in links"
          :key="link.code"
          :to="link.route"
          :title="link.name"
          :aria-label="link.name"
          :class="{ active: active === link.route }"
          ><component
            :is="icons[link.code] || PhBookOpen"
            :weight="active === link.route ? 'fill' : 'regular'"
            :size="20"
          />{{ link.name }}</RouterLink
        >
      </nav>
      <div class="identity">
        <RouterLink to="/profile" title="个人中心"
          ><span class="avatar">{{ profile.displayName[0] }}</span
          ><span
            ><b>{{ profile.displayName }}</b
            ><small>{{ profile.account }}</small></span
          ></RouterLink
        >
        <button class="icon" title="退出登录" aria-label="退出登录" @click="logout">
          <PhSignOut :size="19" />
        </button>
      </div>
    </aside>
    <div class="stage">
      <header class="topbar">
        <button class="icon toggle" aria-label="打开导航" @click="open = !open">
          <component :is="open ? PhX : PhList" :size="20" />
        </button>
        <nav class="top-pills" aria-label="主导航">
          <RouterLink
            v-for="link in links"
            :key="`top-${link.code}`"
            :to="link.route"
            class="top-pill"
            :class="{ active: active === link.route }"
          >
            <component
              :is="icons[link.code] || PhBookOpen"
              :weight="active === link.route ? 'fill' : 'regular'"
              :size="16"
            />
            <span>{{ link.name }}</span>
          </RouterLink>
        </nav>
        <div class="top-right">
          <span class="crumb-chip">{{ profile.institution }}</span>
          <button
            class="icon bell"
            aria-label="通知"
            title="通知"
            @click="
              () => {
                drawer = true
                load()
              }
            "
          >
            <PhBell :size="19" /><i v-if="notes?.items.some((x) => !x.readAt)"></i>
          </button>
          <RouterLink class="top-user" to="/profile">
            <span class="top-user-dot">{{ profile.displayName[0] }}</span>
            <span>{{ profile.displayName }}</span>
          </RouterLink>
        </div>
      </header>
      <main class="page">
        <RouterView v-slot="{ Component }">
          <Transition name="page-glide" mode="out-in">
            <component :is="Component" :key="route.path" />
          </Transition>
        </RouterView>
      </main>
    </div>
    <ElDrawer v-model="drawer" title="通知" size="min(100%,420px)">
      <div v-if="!notes?.total" class="empty">{{ busy ? '正在读取…' : '暂无通知' }}</div>
      <button class="note" v-for="n in notes?.items" :key="n.id" @click="mark(n)">
        <b>{{ n.title }}</b>
        <p>{{ n.content }}</p>
        <small>{{ formatTime(n.createdAt) }} · {{ n.readAt ? '已读' : '点击标记已读' }}</small>
      </button>
      <PagerNav :page="notes" @change="load" />
    </ElDrawer>
  </div>
</template>
