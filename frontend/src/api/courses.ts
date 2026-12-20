import { ref, computed, onMounted } from 'vue'
import { get, type Page } from './client'
import { useAssistantPage } from './assistant'
import { describeError } from './actions'
export interface Course {
  id: string
  code: string
  name: string
  term: string
  timezone: string
  description: string
  visibility: 'PRIVATE' | 'SHARED' | 'PUBLISHED' | 'ARCHIVED'
  createdBy: string
  version: number
  teacher: string
  classCount: number
  studentCount: number
  pointCount: number
  bankCount: number
  classNames?: string
  teachers?: Person[]
}
export interface Person {
  id: string
  account: string
  displayName: string
  studentNo?: string
}
export interface Room {
  id: string
  courseId: string
  name: string
  published: boolean
  inviteCode?: string
  inviteEnabled: boolean
  memberCount: number
  version: number
}
export interface Point {
  id: string
  name: string
  courseId: string
  parentId: string | null
  sortNo: number
  version: number
}
export interface Bank {
  id: string
  courseId: string
  name: string
  version: number
}
export const visibility = {
  PRIVATE: '私有草稿',
  SHARED: '教师协作',
  PUBLISHED: '已开放',
  ARCHIVED: '已归档',
}
export function outline(items: Point[]) {
  const children = new Map<string | null, Point[]>()
  for (const p of items) {
    const group = children.get(p.parentId) || []
    group.push(p)
    children.set(p.parentId, group)
  }
  const result: (Point & { level: number; path: string; index: string })[] = []
  function visit(parent: string | null, level: number, path: string, index: string) {
    children.get(parent)?.forEach((p, i) => {
      const key = index + (i + 1)
      const name = path + p.name
      result.push({ ...p, level, path: name, index: key })
      visit(p.id, level + 1, name + ' / ', key + '.')
    })
  }
  visit(null, 0, '', '')
  return result
}

export function useCourses(initial = '', hasDraft: () => boolean = () => false) {
  const choices = ref<Course[]>([]),
    courseId = ref(''),
    failure = ref(''),
    loading = ref(true)
  const course = computed(() => choices.value.find((c) => c.id === courseId.value))
  async function refresh() {
    loading.value = true
    failure.value = ''
    try {
      const list: Course[] = []
      for (let n = 1; ; n++) {
        const page = await get<Page<Course>>('/courses', { page: n, size: 100 })
        list.push(...page.items)
        if (!page.items.length || list.length >= page.total) break
      }
      choices.value = list
      const id = courseId.value || initial
      courseId.value = list.find((c) => c.id === id)?.id || list[0]?.id || ''
    } catch (e) {
      failure.value = describeError(e)
    } finally {
      loading.value = false
    }
  }
  // 助手仅刷新课程选项。不得因回执切换用户正在编辑的试卷、题目或阅卷对象。
  useAssistantPage({
    current: () =>
      course.value && {
        type: 'course',
        id: course.value.id,
        name: course.value.name,
        term: course.value.term,
      },
    editing: () => loading.value || hasDraft(),
    refresh: async () => {
      const selected = courseId.value
      await refresh()
      return !failure.value && (!selected || selected === courseId.value)
    },
  })
  onMounted(refresh)
  return { choices, course, courseId, loading, failure, refresh }
}
