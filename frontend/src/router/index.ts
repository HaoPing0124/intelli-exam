import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { useAuth, type Profile } from '../stores/auth'

// 仅加载该身份获授权的业务页面。授权最终由服务端逐请求核对。
const pages: RouteRecordRaw[] = [
  {
    path: '/teach/grading',
    meta: { grant: 'grading.manage' },
    component: () => import('../views/teacher/GradingView.vue'),
  },
  {
    path: '/teach/results',
    meta: { grant: 'score.analyze' },
    component: () => import('../views/teacher/StatisticsView.vue'),
  },
  {
    path: '/study/results',
    meta: { grant: 'score.read' },
    component: () => import('../views/student/ResultsView.vue'),
  },
  {
    path: '/study/review',
    meta: { grant: 'wrong.review' },
    component: () => import('../views/student/ReviewView.vue'),
  },
  {
    path: '/study/report',
    meta: { grant: 'ai.study' },
    component: () => import('../views/student/StudyReportView.vue'),
  },
  {
    path: '/teach/exams/:id/monitor',
    meta: { grant: 'exam.manage', parent: '/teach/exams' },
    component: () => import('../views/teacher/MonitorView.vue'),
  },
  {
    path: '/admin/operations',
    meta: { grant: 'exam.operate' },
    component: () => import('../views/admin/OperationsView.vue'),
  },
  {
    path: '/admin/ai',
    meta: { grant: 'ai.manage' },
    component: () => import('../views/admin/AiUsageView.vue'),
  },
  {
    path: '/teach/ai',
    meta: { grant: 'ai.teach' },
    component: () => import('../views/teacher/AiPrepView.vue'),
  },
  {
    path: '/teach/exams',
    meta: { grant: 'exam.manage' },
    component: () => import('../views/teacher/ExamsView.vue'),
  },
  {
    path: '/study',
    meta: { grant: 'exam.take' },
    component: () => import('../views/student/ExamsView.vue'),
  },
  {
    path: '/study/attempts/:id',
    meta: { grant: 'exam.take', independent: true },
    component: () => import('../views/student/AttemptView.vue'),
  },
  {
    path: '/teach/papers',
    meta: { grant: 'paper.manage' },
    component: () => import('../views/teacher/PapersView.vue'),
  },
  {
    path: '/teach/banks',
    meta: { grant: 'question.manage' },
    component: () => import('../views/teacher/BanksView.vue'),
  },
  {
    path: '/teach',
    meta: { grant: 'course.manage' },
    component: () => import('../views/teacher/CoursesView.vue'),
  },
  {
    path: '/admin/courses',
    meta: { grant: 'course.inspect' },
    component: () => import('../views/teacher/CoursesView.vue'),
  },
  {
    path: '/study/courses',
    meta: { grant: 'course.join' },
    component: () => import('../views/teacher/CoursesView.vue'),
  },
  {
    path: '/teach/course/:id',
    meta: { grant: 'course.manage', parent: '/teach' },
    component: () => import('../views/teacher/CourseDetail.vue'),
  },
  {
    path: '/study/courses/:id',
    meta: { grant: 'course.join', parent: '/study/courses' },
    component: () => import('../views/teacher/CourseDetail.vue'),
  },
  { path: '/profile', component: () => import('../views/ProfileView.vue') },
  {
    path: '/admin',
    meta: { grant: 'system.overview' },
    component: () => import('../views/admin/OverviewView.vue'),
  },
  {
    path: '/admin/users',
    meta: { grant: 'user.manage' },
    component: () => import('../views/admin/UserView.vue'),
  },
  {
    path: '/admin/roles',
    meta: { grant: 'role.manage' },
    component: () => import('../views/admin/RoleView.vue'),
  },
  {
    path: '/admin/settings',
    meta: { grant: 'config.manage' },
    component: () => import('../views/admin/SettingsView.vue'),
  },
  {
    path: '/admin/logs',
    meta: { grant: 'log.read' },
    component: () => import('../views/admin/LogsView.vue'),
  },
]
export const router = createRouter({
  history: createWebHistory(),
  routes: [
    ...pages,
    { path: '/:pathMatch(.*)*', component: () => import('../views/UnavailableView.vue') },
  ],
  scrollBehavior: () => ({ top: 0 }),
})
export const available = (path: string) => pages.some((p) => p.path === path)
export function homeOf(profile: Profile) {
  return profile.menus.find((m) => available(m.route))?.route || '/profile'
}
export function canOpen(profile: Profile, path: string) {
  const to = router.resolve(path)
  return !to.meta.grant || profile.grants.includes(String(to.meta.grant))
}
router.beforeEach((to) => {
  const profile = useAuth().profile
  if (!profile) return true
  if (to.path === '/') return homeOf(profile)
  if (!canOpen(profile, to.fullPath)) return '/denied'
  return true
})
