import { computed, ref, onMounted, onBeforeUnmount, reactive } from 'vue'
import { get, http, normalizeError, post, type Envelope } from './client'
import { describeError } from './actions'
import {
  deviceId,
  filled,
  sameAnswer,
  values,
  type Answer,
  type Attempt,
  type Change,
  type Conflict,
  type EventKind,
  type Item,
  type Receipt,
} from './exams'

/** 每题独立串行保存。仅服务器已确认的响应才能推进版本，未确认内容保留在当前标签。 */
export function useAttempt(id: string, user: string) {
  const endpoint = '/attempts/' + id
  const prefix = 'ie:attempt:' + user + ':' + id + ':'
  const attempt = ref<Attempt>()
  const receipt = ref<Receipt>()
  const items = ref<Item[]>([])
  const index = ref(0),
    loading = ref(true),
    submitting = ref(false),
    taking = ref(false)
  const offline = ref(!navigator.onLine),
    networkIssue = ref(''),
    problem = ref(''),
    notice = ref(''),
    storageIssue = ref(false)
  const pending = reactive(new Map<string, Change>())
  const conflicts = reactive(new Map<string, Conflict>())
  const failures = reactive(new Map<string, string>())
  const sending = reactive(new Set<string>())
  const jobs = new Map<string, Promise<void>>()
  const timers = new Map<string, number>()
  let interval = 0,
    heartbeat = 0,
    anchored = 0,
    ended = false,
    beating = false
  let channel: BroadcastChannel | undefined
  const remaining = ref(0),
    clock = ref(0)
  const current = computed(() => items.value[index.value])
  const answered = computed(() => items.value.filter(filled).length)
  const live = computed(() => !!attempt.value && !receipt.value)
  const writable = computed(
    () =>
      live.value &&
      attempt.value?.writable &&
      remaining.value > 0 &&
      !submitting.value &&
      !taking.value,
  )
  const conflictIndex = computed(() => items.value.findIndex((q) => conflicts.has(q.id)))
  const blockedUntil = computed(() =>
    attempt.value
      ? Date.parse(attempt.value.startedAt) + attempt.value.minSubmitMinutes * 60000 - clock.value
      : 0,
  )

  function remember(key: string, data?: string) {
    try {
      if (data !== undefined) sessionStorage.setItem(prefix + key, data)
      else sessionStorage.removeItem(prefix + key)
    } catch {
      storageIssue.value = true
    }
  }
  function recall(key: string) {
    try {
      return sessionStorage.getItem(prefix + key)
    } catch {
      storageIssue.value = true
      return null
    }
  }
  function setPosition(i: number) {
    if (i >= 0 && i < items.value.length) {
      index.value = i
      remember('position', String(i))
    }
  }
  function finish(result: Receipt) {
    receipt.value = result
    pending.clear()
    conflicts.clear()
    failures.clear()
    items.value = []
    for (const timer of timers.values()) clearTimeout(timer)
    timers.clear()
    clearInterval(interval)
    clearInterval(heartbeat)
    try {
      for (const k of Object.keys(sessionStorage))
        if (k.startsWith(prefix)) sessionStorage.removeItem(k)
    } catch {
      storageIssue.value = true
    }
    channel?.postMessage('submitted')
  }
  function tick() {
    if (!live.value) return
    // 用单调时钟推进显示，修改系统时间不会改变截止时刻。倒计时到零也需服务端复核加时。
    clock.value = performance.now() + anchored
    const before = remaining.value
    remaining.value = Math.max(0, Date.parse(attempt.value!.deadlineAt) - clock.value)
    if (before > 0 && !remaining.value) void activity('HEARTBEAT')
  }
  function update(data: Attempt) {
    if (ended || receipt.value) return
    if (data.receipt) {
      attempt.value = data
      finish(data.receipt)
      return
    }
    const previous = attempt.value
    if (
      previous &&
      (data.generation < previous.generation ||
        data.deadlineVersion < previous.deadlineVersion ||
        Date.parse(data.serverTime) < Date.parse(previous.serverTime))
    )
      return
    if (previous && data.deadlineVersion > previous.deadlineVersion)
      notice.value = '个人截止时间已更新，请留意顶部倒计时。'
    anchored = Date.parse(data.serverTime) - performance.now()
    attempt.value = data
    tick()
  }
  function stash(q: Item, change: Change) {
    pending.set(q.id, change)
    remember('item:' + q.id, JSON.stringify(change))
  }
  function clean(item: string) {
    pending.delete(item)
    conflicts.delete(item)
    failures.delete(item)
    remember('item:' + item)
  }
  function hydrate(rows: Item[]) {
    items.value = rows
    setPosition(Math.min(Math.max(0, Number(recall('position')) || 0), items.value.length - 1))
    for (const q of items.value) {
      const saved = recall('item:' + q.id)
      if (!saved) continue
      try {
        const local: Change = JSON.parse(saved)
        if (
          local.itemId !== q.id ||
          typeof local.freeText !== 'string' ||
          !Array.isArray(local.selectedOptionIds)
        )
          throw Error()
        if (sameAnswer(q, local)) {
          clean(q.id)
          continue
        }
        if (local.expectedVersion !== q.version)
          conflicts.set(q.id, {
            ...values(q),
            itemId: q.id,
            version: q.version,
            savedAt: q.savedAt,
          })
        Object.assign(q, values(local))
        pending.set(q.id, local)
      } catch {
        storageIssue.value = true
      }
    }
    if (pending.size) notice.value = '已恢复当前标签的待同步作答，提交前请确认保存状态。'
  }
  async function load() {
    loading.value = true
    problem.value = ''
    try {
      const data = await get<Attempt>(endpoint)
      if (ended) return
      update(data)
      if (!receipt.value && data.items) {
        hydrate(data.items)
        await retry()
      }
      networkIssue.value = ''
    } catch (e) {
      problem.value = describeError(e)
    } finally {
      loading.value = false
    }
  }

  function failure(e: unknown) {
    const err = normalizeError(e)
    if (err.code === 'ANSWER_VERSION_CONFLICT') {
      const list = (err.data as { conflicts: Conflict[] }).conflicts
      for (const row of list) {
        const q = items.value.find((item) => item.id === row.itemId)
        if (!q) continue
        if (sameAnswer(q, row)) {
          q.version = row.version
          q.savedAt = row.savedAt
          clean(q.id)
        } else conflicts.set(row.itemId, row)
      }
      if (conflictIndex.value >= 0) setPosition(conflictIndex.value)
      return true
    }
    if (err.code === 'EXAM_EXPIRED' && (err.data as Attempt)?.receipt) {
      update(err.data as Attempt)
      return true
    }
    if (err.code === 'ATTEMPT_READ_ONLY' && attempt.value) {
      attempt.value.writable = false
      void activity('HEARTBEAT')
      return true
    }
    return false
  }
  function schedule(q: Item, delay = 550) {
    clearTimeout(timers.get(q.id))
    timers.set(
      q.id,
      window.setTimeout(() => void send(q), delay),
    )
  }
  function changed(q: Item) {
    if (!writable.value) return
    failures.delete(q.id)
    stash(q, {
      ...values(q),
      itemId: q.id,
      expectedVersion: q.version,
      requestId: crypto.randomUUID(),
    })
    schedule(q)
  }
  function send(q: Item) {
    if (ended || !writable.value || offline.value || conflicts.has(q.id) || jobs.has(q.id)) return
    const payload = pending.get(q.id)
    if (!payload) return
    const generation = attempt.value!.generation
    sending.add(q.id)
    const job = http
      .put<Envelope<Pick<Answer, 'version' | 'savedAt'>>>(endpoint + '/answers/' + q.id, payload, {
        headers: { 'X-Attempt-Generation': generation },
      })
      .then(({ data }) => {
        if (ended || !live.value || generation !== attempt.value?.generation) return
        failures.delete(q.id)
        q.version = data.data.version
        q.savedAt = data.data.savedAt
        const current = pending.get(q.id)
        if (!current || current.requestId === payload.requestId || sameAnswer(current, payload))
          clean(q.id)
        else {
          // 请求途中又修改了本题，保留后一次输入，并基于刚确认的版本继续保存。
          stash(q, { ...current, expectedVersion: q.version })
          schedule(q, 80)
        }
      })
      .catch((e) => {
        if (ended || !live.value) return
        if (!failure(e)) failures.set(q.id, describeError(e))
      })
      .finally(() => {
        jobs.delete(q.id)
        sending.delete(q.id)
      })
    jobs.set(q.id, job)
    return job
  }
  function resolve(q: Item, keepLocal: boolean) {
    const remote = conflicts.get(q.id)
    if (!remote || !writable.value) return
    q.version = remote.version
    q.savedAt = remote.savedAt
    conflicts.delete(q.id)
    if (keepLocal) changed(q)
    else {
      Object.assign(q, values(remote))
      clean(q.id)
    }
  }
  async function retry() {
    if (!writable.value || offline.value) return
    // 恢复连接时限制并发，避免大批离线题目瞬间打满服务。
    const queue = items.value.filter((q) => pending.has(q.id) && !jobs.has(q.id))
    for (let i = 0; i < queue.length && writable.value; i += 2)
      await Promise.all(queue.slice(i, i + 2).map(send))
  }
  async function submit() {
    if (!writable.value || conflicts.size || offline.value) return
    submitting.value = true
    problem.value = ''
    try {
      await Promise.all(jobs.values())
      if (conflicts.size || !live.value || !attempt.value?.writable) return
      const key = recall('submit') || crypto.randomUUID()
      remember('submit', key)
      const result = await post<Receipt>(
        endpoint + '/submit',
        { generation: attempt.value.generation, changes: [...pending.values()] },
        { 'Idempotency-Key': key },
      )
      if (!ended) finish(result)
    } catch (e) {
      if (!failure(e)) problem.value = describeError(e) + '。若未看到回执，请重新查询或重试交卷。'
    } finally {
      submitting.value = false
    }
  }
  async function takeover(password: string) {
    if (!attempt.value || taking.value || !live.value) return
    taking.value = true
    problem.value = ''
    try {
      const data = await post<Attempt>(endpoint + '/takeover', {
        deviceId: deviceId(),
        password,
        expectedGeneration: attempt.value.generation,
      })
      update(data)
      if (live.value) await load()
    } catch (e) {
      problem.value = describeError(e)
    } finally {
      taking.value = false
      void retry()
    }
  }
  let lastEvent = -Infinity
  async function activity(kind: EventKind = 'HEARTBEAT') {
    if (!live.value || ended || offline.value) return
    const beat = kind === 'HEARTBEAT'
    if (beat && beating) return
    if (!beat) {
      if (!attempt.value!.writable || performance.now() - lastEvent < 2600) return
      lastEvent = performance.now()
      notice.value =
        kind === 'TAB_CONFLICT'
          ? '检测到另一个考试标签，请仅在一个窗口作答。'
          : '检测到切出或失焦，请保持在本页作答。'
    } else beating = true
    try {
      const data = await post<Attempt>(endpoint + '/activity', {
        kind,
        generation: attempt.value!.generation,
      })
      if (ended) return
      update(data)
      networkIssue.value = ''
      if (beat && pending.size) void retry()
    } catch (e) {
      networkIssue.value = '无法确认考场状态。' + describeError(e)
    } finally {
      if (beat) beating = false
    }
  }
  function visibility() {
    if (document.hidden) void activity('HIDDEN')
    else void activity()
  }
  function blur() {
    void activity('BLUR')
  }
  function fullscreen() {
    if (!document.fullscreenElement) void activity('EXIT_FULLSCREEN')
  }
  function disconnect() {
    offline.value = true
  }
  function reconnect() {
    offline.value = false
    if (attempt.value) void activity()
    else if (!loading.value) void load()
  }
  function leaving(e: BeforeUnloadEvent) {
    if (live.value && pending.size) {
      e.preventDefault()
      e.returnValue = true
    }
  }
  onMounted(async () => {
    document.title = '在线作答 · 智考云'
    window.addEventListener('offline', disconnect)
    window.addEventListener('online', reconnect)
    window.addEventListener('beforeunload', leaving)
    window.addEventListener('blur', blur)
    document.addEventListener('visibilitychange', visibility)
    document.addEventListener('fullscreenchange', fullscreen)
    interval = window.setInterval(tick, 250)
    heartbeat = window.setInterval(() => void activity(), 12000)
    await load()
    if (ended || !live.value) return
    if ('BroadcastChannel' in window) {
      channel = new BroadcastChannel(prefix)
      channel.onmessage = (e) => {
        if (!live.value) return
        if (e.data === 'hello') {
          channel?.postMessage('present')
          notice.value = '检测到另一个考试标签，请仅在一个窗口作答。'
        }
        if (e.data === 'present') void activity('TAB_CONFLICT')
        if (e.data === 'submitted') void activity()
      }
      channel.postMessage('hello')
    }
  })
  onBeforeUnmount(() => {
    ended = true
    channel?.close()
    clearInterval(interval)
    clearInterval(heartbeat)
    for (const timer of timers.values()) clearTimeout(timer)
    window.removeEventListener('offline', disconnect)
    window.removeEventListener('online', reconnect)
    window.removeEventListener('beforeunload', leaving)
    window.removeEventListener('blur', blur)
    document.removeEventListener('visibilitychange', visibility)
    document.removeEventListener('fullscreenchange', fullscreen)
  })
  return {
    attempt,
    receipt,
    items,
    index,
    current,
    loading,
    submitting,
    taking,
    offline,
    networkIssue,
    problem,
    notice,
    storageIssue,
    pending,
    conflicts,
    failures,
    sending,
    remaining,
    answered,
    writable,
    conflictIndex,
    blockedUntil,
    load,
    changed,
    resolve,
    retry,
    submit,
    takeover,
    activity,
    setPosition,
  }
}
