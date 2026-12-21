import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { normalizeError } from './client'

export function formatTime(value?: string | null, zone = 'Asia/Shanghai') {
  if (!value) return '—'
  return new Intl.DateTimeFormat('zh-CN', {
    timeZone: zone,
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(new Date(value))
}
export function describeError(e: unknown) {
  const error = normalizeError(e)
  return error.message + (error.traceId ? ' · 追踪号 ' + error.traceId.slice(0, 8) : '')
}
export function useAction() {
  const busy = ref(false)
  const error = ref('')
  async function run(fn: () => Promise<unknown>, success = '') {
    if (busy.value) return false
    busy.value = true
    error.value = ''
    try {
      await fn()
      if (success) {
        ElMessage.closeAll('success')
        ElMessage.success({ message: success, duration: 1800 })
      }
      return true
    } catch (e) {
      error.value = describeError(e)
      ElMessage.error(error.value)
      return false
    } finally {
      busy.value = false
    }
  }
  return { busy, error, run }
}
export function confirmAction(message: string, title = '确认操作', confirmButtonText = '确认') {
  return ElMessageBox.confirm(message, title, {
    type: 'warning',
    confirmButtonText,
    cancelButtonText: '取消',
    closeOnClickModal: false,
  })
    .then(() => true)
    .catch(() => false)
}
export async function promptText(title: string, message: string, initial = '', secret = false) {
  try {
    const { value } = await ElMessageBox.prompt(message, title, {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      inputValue: initial,
      inputType: secret ? 'password' : 'text',
      inputValidator: (v) => !!v?.trim() || '请输入内容',
      closeOnClickModal: false,
    })
    return secret ? value : value.trim()
  } catch {
    return null
  }
}
