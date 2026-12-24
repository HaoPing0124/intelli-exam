<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, provide, ref, shallowRef, type Component, watch } from 'vue'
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
  PhCaretRight,
} from '@phosphor-icons/vue'
import { ElDrawer } from 'element-plus'
import { useAuth, type Profile } from '../stores/auth'
import { available, homeOf } from '../router'
import { get, post, type Page } from '../api/client'
import { formatTime, useAction } from '../api/actions'
import BrandMark from './BrandMark.vue'
import UserAvatar from './UserAvatar.vue'
import PagerNav from './PagerNav.vue'
import { coursePage, type CoursePage } from '../api/assistant'
import UnifiedAiModal from './UnifiedAiModal.vue'
provide(coursePage, shallowRef<CoursePage>())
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
const railExpanded = ref(false)
const railAnimating = ref(false)
const wsEntering = ref(true)
let railAnimTimer: ReturnType<typeof setTimeout> | undefined
let enterTimer: ReturnType<typeof setTimeout> | undefined
function setRailExpanded(next: boolean) {
  if (railExpanded.value === next) return
  railAnimating.value = true
  railExpanded.value = next
  if (railAnimTimer) clearTimeout(railAnimTimer)
  railAnimTimer = setTimeout(() => {
    railAnimating.value = false
  }, 340)
}
function expandRailOnNav() {
  if (!railExpanded.value) setRailExpanded(true)
}
const unifiedAiRef = ref<{ open: () => void | Promise<void> }>()
const links = computed(() => props.profile.menus.filter((m) => available(m.route)))

function triggerAiOrb() {
  expandRailOnNav()
  void unifiedAiRef.value?.open()
}

// Group rail icons with subtle horizontal dividers
const groupOrder: Record<string, number> = {
  'system.overview': 0,
  'course.inspect': 0,
  'exam.operate': 0,
  'user.manage': 1,
  'role.manage': 1,
  'ai.manage': 1,
  'log.read': 2,
  'config.manage': 2,
  'course.manage': 0,
  'question.manage': 0,
  'paper.manage': 0,
  'exam.manage': 1,
  'grading.manage': 1,
  'score.analyze': 1,
  'ai.teach': 2,
  'exam.take': 0,
  'course.join': 0,
  'score.read': 1,
  'wrong.review': 1,
  'ai.study': 2,
}

const groupedLinks = computed(() => {
  const buckets = new Map<number, typeof links.value>()
  for (const item of links.value) {
    const g = groupOrder[item.code] ?? 9
    const arr = buckets.get(g) ?? []
    arr.push(item)
    buckets.set(g, arr)
  }
  return Array.from(buckets.entries())
    .sort((a, b) => a[0] - b[0])
    .map(([, items]) => items)
})

const area = computed(
  () => ({ ADMIN: '管理中心', TEACHER: '教师空间', STUDENT: '学习空间' })[props.profile.kind],
)
const active = computed(() => route.meta.parent || route.path)
const title = computed(
  () =>
    links.value.find((m) => m.route === active.value)?.name ||
    (route.path === '/profile' ? '个人中心' : '工作台'),
)
const switching = ref(false)
let switchTimer: ReturnType<typeof setTimeout> | undefined
watch(
  () => route.path,
  () => {
    open.value = false
    document.title = title.value + ' · 智考云'
    switching.value = true
    if (switchTimer) clearTimeout(switchTimer)
  if (railAnimTimer) clearTimeout(railAnimTimer)
    switchTimer = setTimeout(() => {
      switching.value = false
    }, 340)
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
const scrolled = ref(false)
function updateBar() {
  scrolled.value = window.scrollY > 10
}
onMounted(() => {
  void load()
  updateBar()
  window.addEventListener('scroll', updateBar, { passive: true })
  enterTimer = setTimeout(() => {
    wsEntering.value = false
  }, 850)
})
onBeforeUnmount(() => {
  window.removeEventListener('scroll', updateBar)
  if (switchTimer) clearTimeout(switchTimer)
  if (railAnimTimer) clearTimeout(railAnimTimer)
  if (enterTimer) clearTimeout(enterTimer)
})
async function mark(n: Notice) {
  if (!n.readAt)
    await run(async () => {
      await post('/notifications/' + n.id + '/read')
      n.readAt = new Date().toISOString()
    })
}
</script>
<template>
  <div class="workspace" :class="{ 'rail-expanded': railExpanded, 'rail-animating': railAnimating, 'ws-entering': wsEntering }">
    <div class="route-loader" :class="{ active: switching }" aria-hidden="true" />
    <button v-if="open" class="scrim" aria-label="收起导航" @click="open = false"></button>

    <!-- Solar Wind Frosted Floating Icon Rail -->
    <aside class="side" :class="{ expanded: open || railExpanded }">
      <button
        type="button"
        class="rail-expand"
        :aria-label="railExpanded ? '收起导航栏' : '展开导航栏'"
        :aria-expanded="railExpanded"
        @click="setRailExpanded(!railExpanded)"
      >
        <PhCaretRight :size="12" weight="bold" />
      </button>

      <RouterLink class="wordmark rail-item" :to="homeOf(profile)" aria-label="智考云首页" @click="expandRailOnNav">
        <BrandMark icon-only />
        <span class="rail-brand-text">
          <b>智考云</b>
          <small>{{ area }}</small>
        </span>
        <span class="rail-tip" role="tooltip">智考云 · {{ area }}</span>
      </RouterLink>

      <!-- Iridescent AI Orb (Solar Wind signature) -->
      <button
        type="button"
        class="solar-orb-btn rail-item"
        aria-label="AI 智能助手"
        @click="triggerAiOrb"
      >
        <span class="solar-orb" aria-hidden="true">
          <i></i>
          <PhSparkle :size="16" weight="fill" />
        </span>
        <span class="rail-label">AI 助手</span>
        <span class="rail-tip" role="tooltip">AI 智能助手</span>
      </button>

      <nav aria-label="快捷图标导航">
        <template v-for="(group, gi) in groupedLinks" :key="`g-${gi}`">
          <span v-if="gi > 0" class="rail-divider" role="separator" aria-hidden="true" />
          <RouterLink
            v-for="link in group"
            :key="link.code"
            :to="link.route"
            :aria-label="link.name"
            class="rail-item"
            :class="{ active: active === link.route }"
            @click="expandRailOnNav"
          >
            <component
              :is="icons[link.code] || PhBookOpen"
              :weight="active === link.route ? 'fill' : 'regular'"
              :size="20"
            />
            <span class="rail-label">{{ link.name }}</span>
            <span class="rail-tip" role="tooltip">{{ link.name }}</span>
          </RouterLink>
        </template>
      </nav>
      <div class="identity">
        <span class="rail-divider" role="separator" aria-hidden="true" />
        <RouterLink to="/profile" class="rail-item" aria-label="个人中心" @click="expandRailOnNav">
          <UserAvatar :kind="profile.kind" :size="36" :name="profile.displayName" />
          <span class="id-text">
            <b>{{ profile.displayName }}</b>
            <small>{{ profile.account }}</small>
          </span>
          <span class="rail-tip" role="tooltip">{{ profile.displayName }} · 个人中心</span>
        </RouterLink>
        <button class="icon rail-item" aria-label="退出登录" @click="logout">
          <PhSignOut :size="19" />
          <span class="rail-label">退出登录</span>
          <span class="rail-tip" role="tooltip">退出登录</span>
        </button>
      </div>
    </aside>

    <!-- Floating Frosted Glass Stage -->
    <div class="stage">
      <header class="topbar" :class="{ scrolled }">
        <button class="icon toggle" aria-label="打开导航" @click="open = !open">
          <component :is="open ? PhX : PhList" :size="20" />
        </button>
        <div class="stage-title-bar">
          <h1 :key="route.path" class="stage-page-title">{{ title }}</h1>
          <div id="ie-scope-slot" class="stage-scope-slot" />
        </div>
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
            <UserAvatar :kind="profile.kind" :size="24" :name="profile.displayName" />
            <span>{{ profile.displayName }}</span>
          </RouterLink>
        </div>
      </header>

      <main class="page">
        <Transition name="ie-skel-fade">
          <div v-if="switching" class="route-skeleton" aria-hidden="true">
            <div class="rs-main">
              <div class="rs-bar ie-shimmer-block" />
              <div class="rs-kpis">
                <div class="rs-card rs-card-tall ie-shimmer-block" />
                <div class="rs-card-grid">
                  <div class="rs-card ie-shimmer-block" />
                  <div class="rs-card ie-shimmer-block" />
                  <div class="rs-card ie-shimmer-block" />
                  <div class="rs-card ie-shimmer-block" />
                </div>
              </div>
              <div class="rs-table ie-shimmer-block">
                <span class="rs-line w-35" />
                <span class="rs-line w-100" />
                <span class="rs-line w-92" />
                <span class="rs-line w-86" />
              </div>
            </div>
            <div class="rs-side ie-shimmer-side" />
          </div>
        </Transition>

        <RouterView v-slot="{ Component }">
          <div
            v-if="Component"
            :key="route.path"
            class="page-transition-shell"
            :class="{ 'is-revealing': switching }"
          >
            <component :is="Component" />
          </div>
        </RouterView>
      </main>
    </div>

    <UnifiedAiModal ref="unifiedAiRef" :key="profile.id" :profile="profile" />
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
