<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { onBeforeRouteLeave, useRoute } from 'vue-router'
import { ElDialog } from 'element-plus'
import {
  PhBookOpenText,
  PhTimer,
  PhArrowsOut,
  PhArrowsIn,
  PhBookmarkSimple,
  PhCaretLeft,
  PhCaretRight,
  PhCheck,
  PhCheckCircle,
  PhCloudCheck,
  PhCloudSlash,
  PhArrowClockwise,
  PhWarningCircle,
  PhSquaresFour,
  PhX,
  PhArrowLeft,
  PhPaperPlaneRight,
} from '@phosphor-icons/vue'
import { useAuth } from '../../stores/auth'
import { kinds } from '../../api/questions'
import { type Item, type Values, filled, when, duration, reasons } from '../../api/exams'
import { confirmAction, promptText } from '../../api/actions'
import { useAttempt } from '../../api/attemptSession'
import SafeRich from '../../components/SafeRich.vue'
import PrivateImage from '../../components/PrivateImage.vue'
import AttemptNotices from '../../components/AttemptNotices.vue'

const auth = useAuth()
const {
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
} = useAttempt(String(useRoute().params.id), auth.profile!.id)
const openCard = ref(false),
  confirming = ref(false),
  full = ref(false)
const cardButton = ref<HTMLButtonElement>()
const conflict = computed(() => (current.value ? conflicts.get(current.value.id) : undefined))
const saved = computed(() => items.value.filter((q) => q.version > 0 && !pending.has(q.id)).length)
const marked = computed(() => items.value.filter((q) => q.marked).length)
const sections = computed(() => {
  const groups = new Map<string, { name: string; entries: { q: Item; i: number }[] }>()
  items.value.forEach((q, i) => {
    if (!groups.has(q.sectionId)) groups.set(q.sectionId, { name: q.sectionTitle, entries: [] })
    groups.get(q.sectionId)!.entries.push({ q, i })
  })
  return [...groups.entries()]
})
const firstEmpty = computed(() => items.value.findIndex((q) => !filled(q)))
const firstProblem = computed(() => items.value.findIndex((q) => failures.has(q.id)))
const canSubmit = computed(
  () => !!writable.value && !offline.value && !conflicts.size && blockedUntil.value <= 0,
)
const multiple = computed(() => current.value?.kind === 'MULTIPLE')
const currentSaved = computed(() => {
  const q = current.value
  if (!q) return ''
  if (conflict.value) return '本题存在版本冲突'
  if (failures.has(q.id)) return '本题保存失败'
  if (pending.has(q.id)) return sending.has(q.id) ? '正在保存本题…' : '本题待同步'
  return q.version ? '本题已保存' : '本题尚未作答'
})
function describe(v: Values) {
  const options = current.value.options
  const text = options.length
    ? options
        .filter((o) => v.selectedOptionIds.includes(o.id))
        .map((o) => o.content)
        .join('、')
    : v.freeText
  return (text || '未作答') + (v.marked ? ' · 已标记' : '')
}
function goto(i: number) {
  if (i < 0 || i >= items.value.length) return
  openCard.value = false
  confirming.value = false
  setPosition(i)
  window.scrollTo({ top: 0 })
  nextTick(() => document.getElementById('question-heading')?.focus({ preventScroll: true }))
}
function toggle(id: string) {
  if (!writable.value || conflict.value) return
  const q = current.value
  q.selectedOptionIds = multiple.value
    ? q.selectedOptionIds.includes(id)
      ? q.selectedOptionIds.filter((x) => x !== id)
      : [...q.selectedOptionIds, id]
    : [id]
  changed(q)
}
function mark() {
  const q = current.value
  if (!writable.value || conflict.value) return
  q.marked = !q.marked
  changed(q)
}
function clear() {
  if (!writable.value || conflict.value) return
  current.value.selectedOptionIds = []
  changed(current.value)
}
async function take() {
  const password = await promptText(
    '接管本次考试',
    '请再次输入登录密码。接管后，原设备将变为只读，未同步的内容不会自动转移。',
    '',
    true,
  )
  if (password) await takeover(password)
}
function fullscreenChange() {
  full.value = !!document.fullscreenElement
}
async function fullscreen() {
  try {
    if (full.value) await document.exitFullscreen()
    else await document.documentElement.requestFullscreen()
  } catch {
    notice.value = '浏览器不支持全屏，可在当前窗口继续作答。'
  }
}
function key(e: KeyboardEvent) {
  if (
    !current.value ||
    confirming.value ||
    e.ctrlKey ||
    e.metaKey ||
    e.altKey ||
    taking.value ||
    e.target instanceof HTMLTextAreaElement ||
    e.target instanceof HTMLInputElement ||
    document.querySelector('.el-message-box')
  )
    return
  if (e.key === 'ArrowRight' || e.key === 'ArrowLeft') {
    e.preventDefault()
    goto(index.value + (e.key === 'ArrowRight' ? 1 : -1))
  }
  if (e.key.toLowerCase() === 'm') mark()
  if (e.key === 'Escape' && openCard.value) {
    openCard.value = false
    cardButton.value?.focus()
  }
}
function requestSubmit() {
  openCard.value = false
  confirming.value = true
}
async function send() {
  confirming.value = false
  await submit()
}
onBeforeRouteLeave(async () => {
  if (receipt.value || !attempt.value) return true
  if (submitting.value) return false
  return confirmAction(
    pending.size
      ? '仍有未同步作答。离开后计时继续，请尽快在当前标签恢复并确认同步。'
      : '离开后考试计时仍将继续，确定回到考试列表？',
    '暂离考试',
    '暂离',
  )
})
onMounted(() => {
  document.addEventListener('fullscreenchange', fullscreenChange)
  document.addEventListener('keydown', key)
})
onBeforeUnmount(() => {
  document.removeEventListener('fullscreenchange', fullscreenChange)
  document.removeEventListener('keydown', key)
})
</script>
<template>
  <div class="exam-shell">
    <section class="center-page" v-if="!attempt">
      <section class="stack">
        <PhBookOpenText :size="38" weight="duotone" color="var(--accent)" />
        <h1>{{ loading ? '正在读取作答…' : '暂时无法进入' }}</h1>
        <p v-if="problem" class="alert error" role="alert">{{ problem }}</p>
        <button v-if="!loading" class="btn primary" @click="load">重试</button>
        <RouterLink to="/study" class="link">返回我的考试</RouterLink>
      </section>
    </section>
    <main class="center-page" v-else-if="receipt">
      <section class="stack receipt">
        <PhCheckCircle :size="58" weight="duotone" color="var(--accent)" />
        <div>
          <span class="tag">{{ reasons[receipt.reason] }}</span>
          <h1>交卷成功</h1>
          <p>{{ attempt.title }} · 第 {{ attempt.attemptNo }} 次</p>
        </div>
        <dl>
          <dt>已提交作答</dt>
          <dd>{{ receipt.answeredCount }} 题</dd>
          <dt>收卷时间</dt>
          <dd>{{ when(receipt.submittedAt, attempt.timezone) }} · {{ attempt.timezone }}</dd>
          <dt>交卷回执</dt>
          <dd>{{ receipt.receiptNo }}</dd>
        </dl>
        <p v-if="receipt.reason !== 'ACTIVE'" class="alert warn">
          仅已同步到服务器的答案计入本次考试。
        </p>
        <p v-else class="muted">请保存回执编号。成绩将在教师公布后按开放时间显示。</p>
        <RouterLink class="btn primary" to="/study">返回我的考试</RouterLink>
      </section>
    </main>
    <template v-else>
      <header class="mast">
        <div class="mast-inner">
          <div class="caption">
            <PhBookOpenText weight="duotone" :size="32" />
            <div>
              <h1>{{ attempt.title }}</h1>
              <small>{{ auth.profile?.displayName }} · 第 {{ attempt.attemptNo }} 次作答</small>
            </div>
          </div>
          <div class="count" :class="{ urgent: remaining <= 300000 }">
            <PhTimer :size="23" /><span>剩余时间</span
            ><strong role="timer" aria-label="剩余时间">{{ duration(remaining) }}</strong>
          </div>
          <button
            class="icon full"
            :title="full ? '退出全屏会记录切屏' : '进入全屏'"
            :aria-label="full ? '退出全屏' : '进入全屏'"
            @click="fullscreen"
          >
            <component :is="full ? PhArrowsIn : PhArrowsOut" :size="20" />
          </button>
        </div>
      </header>
      <div class="attempt-body">
        <div class="notices">
          <AttemptNotices
            :exam-id="attempt.examId"
            :attempt-id="attempt.id"
            @refresh="activity()"
          />
          <div class="alert warn actionable" role="alert" v-if="offline || networkIssue">
            <span>{{
              offline ? '网络已断开。未同步的答案不会计分，请在截止前恢复网络。' : networkIssue
            }}</span
            ><button class="link" @click="activity()">重新连接</button>
          </div>
          <div class="alert error" v-if="storageIssue" role="alert">
            浏览器暂存受限，请保持网络连接，在确认同步前不要刷新或关闭页面。
          </div>
          <div class="alert error actionable" v-if="problem" role="alert">
            <span>{{ problem }}</span
            ><button class="link" @click="activity()">查询状态</button>
          </div>
          <div class="alert warn actionable" v-if="notice">
            <span>{{ notice }}</span
            ><button class="dismiss" aria-label="关闭提示" @click="notice = ''"><PhX /></button>
          </div>
          <div class="alert warn actionable" role="alert" v-if="!remaining">
            <span>正在核对最新截止时间与收卷状态，暂不能编辑。</span
            ><button class="link" @click="activity()">查询回执</button>
          </div>
          <div v-else-if="!attempt.writable" class="alert warn actionable">
            <span>当前设备只读。其他设备正在作答，如需在这里继续请先接管。</span
            ><button class="btn" :disabled="taking" @click="take">验证并接管</button>
          </div>
          <div class="alert error actionable" v-if="conflicts.size && !conflict">
            <span>有 {{ conflicts.size }} 题在其他窗口被修改，需逐题选择保留哪份答案。</span
            ><button class="link" @click="goto(conflictIndex)">处理冲突</button>
          </div>
          <div class="alert error actionable" v-if="firstProblem >= 0">
            <span>第 {{ firstProblem + 1 }} 题 · {{ failures.get(items[firstProblem].id) }}</span
            ><button class="link" :disabled="offline" @click="retry">重试保存</button>
          </div>
        </div>
        <div v-if="current" class="work">
          <main class="main">
            <div class="context">
              <b>{{ current.sectionTitle }}</b
              ><small>第 {{ index + 1 }} / {{ items.length }} 题</small>
              <button
                ref="cardButton"
                class="btn compact"
                :aria-expanded="openCard"
                @click="openCard = !openCard"
              >
                <PhSquaresFour />答题卡
              </button>
            </div>
            <article class="panel question" :key="current.id">
              <div class="bar">
                <div class="row">
                  <span class="tag">{{ kinds[current.kind] }}</span
                  ><span class="value">{{ current.points }} 分</span>
                </div>
                <button
                  class="bookmark"
                  :class="{ flagged: current.marked }"
                  :aria-pressed="current.marked"
                  :disabled="!writable || !!conflict"
                  @click="mark"
                >
                  <PhBookmarkSimple :weight="current.marked ? 'fill' : 'regular'" :size="18" />{{
                    current.marked ? '已标记' : '标记本题'
                  }}
                </button>
              </div>
              <div class="stem" id="question-heading" tabindex="-1">
                <strong>{{ index + 1 }}.</strong><SafeRich :html="current.stem" />
              </div>
              <PrivateImage v-for="f in current.fileIds" :key="f" :id="f" />
              <div
                class="choices"
                v-if="current.options.length"
                :role="multiple ? 'group' : 'radiogroup'"
                aria-labelledby="question-heading"
              >
                <label
                  class="option"
                  v-for="(o, i) in current.options"
                  :key="o.id"
                  :class="{
                    on: current.selectedOptionIds.includes(o.id),
                    multi: multiple,
                    locked: !writable || conflict,
                  }"
                >
                  <input
                    :type="multiple ? 'checkbox' : 'radio'"
                    :name="current.id"
                    :value="o.id"
                    :checked="current.selectedOptionIds.includes(o.id)"
                    :disabled="!writable || !!conflict"
                    @change="toggle(o.id)"
                  />
                  <span class="letter">{{ String.fromCharCode(65 + i) }}</span><span
                    class="content"
                    >{{ o.content }}</span
                  >
                  <PhCheck
                    v-if="current.selectedOptionIds.includes(o.id)"
                    :size="21"
                    weight="bold"
                  />
                </label>
                <button
                  class="link clear"
                  v-if="current.selectedOptionIds.length"
                  :disabled="!writable || !!conflict"
                  @click="clear"
                >
                  清除选择
                </button>
              </div>
              <label v-else class="written">
                <span class="muted">{{
                  current.kind === 'FILL'
                    ? '按空格顺序作答，每空一行，首尾空白会被忽略。'
                    : '请在下方输入作答内容'
                }}</span>
                <textarea
                  maxlength="20000"
                  v-model="current.freeText"
                  aria-label="作答内容"
                  :disabled="!writable || !!conflict"
                  @input="changed(current)"
                  rows="9"
                ></textarea>
                <small>{{ current.freeText.length }} / 20000</small>
              </label>
              <div v-if="conflict" class="alert warn stack">
                <div>
                  <b>本题发生版本冲突</b>
                  <p>请选择需要保留的答案。确认前不会覆盖服务器上的作答。</p>
                </div>
                <div class="grid two">
                  <div>
                    <b>此窗口{{ current.marked ? ' · 已标记' : '' }}</b>
                    <p class="diff">{{ describe(current) }}</p>
                  </div>
                  <div>
                    <b>服务器版本 {{ conflict.version }}</b>
                    <p class="diff">{{ describe(conflict) }}</p>
                  </div>
                </div>
                <div class="actions">
                  <button class="btn" :disabled="!writable" @click="resolve(current, false)">
                    使用服务器答案</button
                  ><button
                    class="btn primary"
                    :disabled="!writable"
                    @click="resolve(current, true)"
                  >
                    保留此窗口答案
                  </button>
                </div>
              </div>
            </article>
            <div class="hints">
              <span>按 ← → 切换题目，M 键标记</span
              ><RouterLink to="/study" class="link"><PhArrowLeft /> 暂离考试</RouterLink>
            </div>
          </main>
          <button
            v-if="openCard"
            class="cover"
            aria-label="收起答题卡"
            @click="openCard = false"
          ></button>
          <aside class="panel card" :class="{ expanded: openCard }" aria-label="答题卡">
            <div class="bar">
              <h2>答题卡</h2>
              <strong>{{ answered }} / {{ items.length }} 已答</strong
              ><button class="icon compact" aria-label="关闭答题卡" @click="openCard = false">
                <PhX />
              </button>
            </div>
            <progress :value="answered" :max="items.length">
              {{ answered }} / {{ items.length }}
            </progress>
            <div class="legend">
              <span><i class="complete"></i>已答</span><span><i></i>未答</span
              ><span><i class="flagged"></i>标记 {{ marked }}</span>
            </div>
            <div class="navigator">
              <div v-for="[id, group] in sections" :key="id">
                <h3>{{ group.name }}</h3>
                <div class="numbers">
                  <button
                    v-for="{ q, i } in group.entries"
                    :key="q.id"
                    :class="{
                      complete: filled(q),
                      selected: i === index,
                      attention: conflicts.has(q.id) || failures.has(q.id),
                    }"
                    :aria-current="i === index ? 'step' : undefined"
                    :aria-label="
                      '第' +
                      (i + 1) +
                      '题，' +
                      (filled(q) ? '已答' : '未答') +
                      (q.marked ? '，已标记' : '') +
                      (pending.has(q.id) ? '，待同步' : '')
                    "
                    @click="goto(i)"
                  >
                    {{ i + 1 }}<PhBookmarkSimple v-if="q.marked" weight="fill" /><i
                      v-if="pending.has(q.id)"
                    ></i>
                  </button>
                </div>
              </div>
            </div>
            <div class="meta">
              <span
                >截止 {{ when(attempt.deadlineAt, attempt.timezone) }} ·
                {{ attempt.timezone }}</span
              >
              <span
                >已记录 {{ attempt.switchCount }} 次切屏{{
                  attempt.switchPolicy === 'FORCE'
                    ? '，累计 ' + attempt.switchLimit + ' 次强制交卷'
                    : '，仅作提示'
                }}</span
              >
              <span v-if="blockedUntil > 0">{{ duration(blockedUntil) }} 后可提前交卷</span>
            </div>
            <button class="btn primary submit" :disabled="!canSubmit" @click="requestSubmit">
              <PhPaperPlaneRight />{{ submitting ? '正在交卷…' : '交卷' }}
            </button>
            <button class="link" v-if="conflicts.size" @click="goto(conflictIndex)">
              处理 {{ conflicts.size }} 个冲突
            </button>
          </aside>
        </div>
      </div>
      <footer v-if="current" class="foot">
        <div class="foot-inner">
          <div
            class="sync"
            :class="{ risk: offline || pending.size || !attempt.writable }"
            aria-live="polite"
          >
            <component
              :is="
                offline
                  ? PhCloudSlash
                  : failures.size || conflicts.size
                    ? PhWarningCircle
                    : pending.size
                      ? PhArrowClockwise
                      : PhCloudCheck
              "
              :size="23"
            />
            <div>
              <b>{{ !attempt.writable ? '只读模式' : offline ? '离线 · 未确认' : currentSaved }}</b>
              <small>{{
                pending.size
                  ? pending.size + ' 题待同步'
                  : saved
                    ? '已确认 ' + saved + ' 题记录'
                    : '修改后自动保存'
              }}</small>
            </div>
          </div>
          <div class="actions">
            <button class="btn" :disabled="!index" @click="goto(index - 1)">
              <PhCaretLeft />上一题
            </button>
            <button class="btn primary" v-if="index < items.length - 1" @click="goto(index + 1)">
              下一题<PhCaretRight />
            </button>
            <button class="btn primary" v-else :disabled="!canSubmit" @click="requestSubmit">
              检查交卷
            </button>
          </div>
        </div>
      </footer>
      <ElDialog
        v-model="confirming"
        title="交卷前检查"
        width="min(460px,94%)"
        :close-on-click-modal="false"
      >
        <div class="stack">
          <div>共 {{ items.length }} 题，已答 {{ answered }} 题，标记 {{ marked }} 题。</div>
          <div class="alert warn" v-if="firstEmpty >= 0">
            还有 {{ items.length - answered }} 题未作答。<button
              class="link"
              @click="goto(firstEmpty)"
            >
              返回首道未答题
            </button>
          </div>
          <div class="alert warn" v-if="pending.size">
            还有 {{ pending.size }} 题未确认，将随交卷一起提交。超时收卷仅计已同步答案。
          </div>
          <p>交卷后本次答案无法再修改。收到服务器回执后方为成功。</p>
          <div class="actions">
            <button class="btn" @click="confirming = false">继续检查</button
            ><button class="btn primary" :disabled="!canSubmit" @click="send">确认交卷</button>
          </div>
        </div>
      </ElDialog>
    </template>
  </div>
</template>
<style scoped>
.exam-shell {
  --width: 1240px;
  --pad: clamp(18px, 4vw, 56px);
  min-height: 100dvh;
}
.mast {
  position: sticky;
  top: 0;
  z-index: 9;
  background:linear-gradient(100deg,#042643 15%,#003659bc),var(--prism);
  color: #fff;
}
.mast-inner,
.foot-inner,
.attempt-body {
  width: min(100%, calc(var(--width) + 2 * var(--pad)));
  margin: auto;
  padding-inline: var(--pad);
}
.mast-inner,
.foot-inner,
.caption,
.count,
.context,
.sync,
.actionable,
.hints,
.bookmark,
.legend,
.legend span,
.dismiss {
  display: flex;
  align-items: center;
  gap: 12px;
}
.mast-inner {
  height: 78px;
}
.caption {
  flex: 1;
  min-width: 0;
}
.caption svg {
  color: #73dfcd;
}
.caption div {
  min-width: 0;
}
.caption h1 {
  font-size: 19px;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}
.caption small {
  color: #c6d9e4;
}
.count {
  font-size: 14px;
  gap: 8px;
  color: #c6d9e4;
  font-variant-numeric: tabular-nums;
  padding-right: 16px;
  border-right: 1px solid #ffffff38;
}
.count strong {
  font-size: 23px;
  color: white;
  letter-spacing: 0.04em;
}
.count svg {
  color: #85e6cf;
}
.urgent,
.urgent strong,
.urgent svg {
  color: #ffd294;
}
.full:hover {
  background: #ffffff16;
  color: white;
}
.attempt-body {
  padding-top: 32px;
  padding-bottom: 126px;
}
.notices {
  display: grid;
  gap: 12px;
  margin-bottom: 20px;
}
.notices:empty {
  display: none;
}
.actionable,
.hints,
.foot-inner {
  justify-content: space-between;
}
.actionable .link {
  flex: none;
}
.dismiss {
  padding: 5px;
}
.work {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 332px;
  gap: 26px;
  align-items: start;
}
.context {
  padding: 0 0 15px;
  justify-content: space-between;
}
.context small,
.value,
.hints,
.written,
.meta,
.legend {
  color: var(--muted);
  font-size: 14px;
}
.question {
  padding: clamp(20px, 3vw, 38px);
  overflow-wrap: anywhere;
}
.question .tag {
  font-size: 14px;
  padding: 5px 11px;
}
.bookmark {
  gap: 6px;
  padding: 7px 10px;
  border-radius: 8px;
  font-size: 14px;
  color: var(--muted);
}
.bookmark:hover,
.bookmark.flagged {
  color: #97530d;
  background: #fff3df;
}
.stem {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  gap: 10px;
  font-size: 19px;
  line-height: 1.85;
  margin-bottom: 24px;
}
.stem:focus {
  outline: none;
}
.question img {
  display: block;
  margin-bottom: 16px;
}
.choices,
.written {
  display: grid;
  gap: 14px;
}
.option {
  border: 1px solid #d6e1e8;
  border-radius: 11px;
  padding: 15px 20px;
  display: grid;
  gap: 16px;
  grid-template-columns: 34px minmax(0, 1fr) auto;
  align-items: center;
  position: relative;
  cursor: pointer;
  min-height: 68px;
  transition:
    background 0.16s,
    border-color 0.16s;
}
.option:not(.locked):hover {
  border-color: #5ea99d;
  background: #f7fbfb;
}
.option.on {
  background: #e6f7ff;
  border-color: #087fa7;
  box-shadow: inset 0 0 0 1px #087fa7;
}
.option:focus-within {
  outline: 3px solid #1683ba;
  outline-offset: 2px;
}
.locked {
  cursor: default;
}
.option input {
  position: absolute;
  width: 1px;
  height: 1px;
  opacity: 0;
}
.letter {
  border-radius: 50%;
  width: 34px;
  height: 34px;
  display: grid;
  place-items: center;
  background: #f0f4f7;
  color: #496074;
  font-weight: 700;
}
.multi .letter {
  border-radius: 7px;
}
.on .letter {
  background: var(--accent);
  color: white;
}
.on svg {
  color: var(--accent);
}
.content {
  white-space: pre-wrap;
  font-size: 16px;
}
.clear,
.written small {
  justify-self: end;
}
.written textarea {
  padding: 18px;
  resize: vertical;
  border: 1px solid #bfd0dd;
  border-radius: 10px;
  color: var(--ink);
  font-size: 16px;
  line-height: 1.8;
  min-height: 175px;
}
.question .alert {
  margin-top: 20px;
}
.diff {
  white-space: pre-wrap;
  max-height: 200px;
  overflow: auto;
}
.hints {
  margin-top: 14px;
}
.card {
  position: sticky;
  top: 102px;
  display: flex;
  flex-direction: column;
  max-height: calc(100dvh - 212px);
  padding: 22px;
  overflow: auto;
}
.card .bar {
  margin-bottom: 10px;
}
.card .bar strong {
  font-size: 14px;
  color: var(--accent);
}
.card h3 {
  font-size: 14px;
  margin: 0 0 12px;
  overflow-wrap: anywhere;
}
.card h2 {
  font-size: 18px;
}
progress {
  border: 0;
  width: 100%;
  height: 6px;
  display: block;
  border-radius: 6px;
  overflow: hidden;
  flex-shrink: 0;
  accent-color: var(--accent);
}
progress::-webkit-progress-bar {
  background: #e9f0f4;
}
progress::-webkit-progress-value {
  background: var(--accent);
}
.legend {
  font-size: 13px;
  gap: 15px;
  padding: 16px 0;
  border-bottom: 1px solid var(--line);
}
.legend span {
  gap: 6px;
}
.legend i {
  display: block;
  width: 12px;
  height: 12px;
  border-radius: 3px;
  border: 1px solid #b9c9d4;
  background: white;
}
.legend i.flagged {
  background: #e59f36;
  border-color: #e59f36;
}
.navigator {
  display: grid;
  gap: 20px;
  padding: 18px 3px 16px;
  margin: 0 -3px;
  overflow: auto;
  min-height: 100px;
}
.numbers {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 10px;
}
.numbers button {
  height: 40px;
  min-width: 0;
  color: #536678;
  border: 1px solid #d5e1e8;
  border-radius: 8px;
  position: relative;
  font-weight: 600;
  font-size: 14px;
}
.numbers button.complete,
.legend i.complete {
  color: #026858;
  border-color: #9dd8ca;
  background: #dff4ed;
}
.numbers button.selected {
  color: #fff;
  background: var(--accent);
  border-color: var(--accent);
}
.numbers button.attention {
  border: 2px solid #c43d33;
}
.numbers svg {
  position: absolute;
  right: 1px;
  top: -3px;
  color: #d68b19;
  font-size: 14px;
}
.numbers i {
  width: 6px;
  height: 6px;
  position: absolute;
  bottom: 2px;
  left: calc(50% - 3px);
  border-radius: 100%;
  background: #da8d17;
}
.meta {
  display: grid;
  gap: 5px;
  border-top: 1px solid var(--line);
  padding: 14px 0;
  font-size: 12px;
}
.submit {
  width: 100%;
  min-height: 46px;
}
.foot {
  position: fixed;
  z-index: 8;
  bottom: 0;
  left: 0;
  right: 0;
  background: white;
  border-top: 1px solid var(--line);
  padding-bottom: env(safe-area-inset-bottom);
}
.foot-inner {
  height: 80px;
}
.sync {
  font-size: 14px;
  gap: 10px;
  color: var(--accent);
}
.sync.risk {
  color: #9e5b0d;
}
.sync small {
  display: block;
  color: var(--muted);
}
.foot .btn {
  min-width: 108px;
}
.compact,
.cover {
  display: none;
}
.center-page .receipt {
  width: min(100%, 570px);
  padding: clamp(22px, 4vw, 42px);
}
.receipt dl {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  gap: 12px 18px;
  background: #f3f7fa;
  padding: 18px;
  border-radius: 12px;
  margin: 0;
  overflow-wrap: anywhere;
}
.receipt dt {
  color: var(--muted);
}
.receipt dd {
  margin: 0;
  font-size: 14px;
  font-variant-numeric: tabular-nums;
}
@media (max-width: 960px) {
  .work {
    display: block;
  }
  .compact {
    display: inline-flex;
  }
  .context b {
    margin-right: auto;
  }
  .card {
    display: none;
  }
  .card.expanded {
    display: flex;
    position: fixed;
    z-index: 12;
    bottom: 0;
    top: auto;
    left: 0;
    right: 0;
    max-height: 86dvh;
    border-radius: 20px 20px 0 0;
    padding: 12px 22px max(18px, env(safe-area-inset-bottom));
  }
  .cover {
    position: fixed;
    display: block;
    inset: 0;
    background: #09253670;
    z-index: 11;
  }
  .navigator {
    grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  }
}
@media (max-width: 650px) {
  .exam-shell {
    --pad: 14px;
  }
  .mast-inner {
    height: 68px;
    gap: 6px;
  }
  .caption h1 {
    font-size: 16px;
  }
  .caption small,
  .context small,
  .value,
  .hints {
    font-size: 12px;
  }
  .caption svg,
  .count span,
  .count svg,
  .sync svg,
  .foot .btn svg {
    display: none;
  }
  .count {
    margin-left: auto;
    border: 0;
    padding: 0;
  }
  .count strong {
    font-size: 18px;
  }
  .full {
    width: 32px;
  }
  .context {
    gap: 8px;
  }
  .context b {
    font-size: 14px;
    max-width: 40%;
    overflow-wrap: anywhere;
  }
  .attempt-body {
    padding-top: 14px;
  }
  .stem {
    font-size: 17px;
    gap: 6px;
    margin-bottom: 18px;
  }
  .question {
    padding: 16px;
  }
  .bookmark {
    padding: 4px;
    font-size: 13px;
  }
  .option {
    padding: 12px;
    gap: 10px;
    min-height: 56px;
  }
  .foot .btn {
    min-width: 0;
    padding: 9px 12px;
  }
  .foot .actions {
    flex-wrap: nowrap;
  }
  .sync {
    font-size: 12px;
  }
  .foot-inner {
    height: 70px;
    gap: 4px;
  }
  .hints {
    font-size: 11px;
  }
  .actionable {
    flex-wrap: wrap;
  }
}
</style>
