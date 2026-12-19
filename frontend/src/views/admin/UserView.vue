<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElDialog } from 'element-plus'
import { PhPlus, PhUploadSimple, PhMagnifyingGlass, PhUsersThree } from '@phosphor-icons/vue'
import { get, post, put, type Page } from '../../api/client'
import { useAction, confirmAction, promptText } from '../../api/actions'
import { useAuth } from '../../stores/auth'
import PagerNav from '../../components/PagerNav.vue'

type User = {
  id: string
  displayName: string
  account: string
  studentNo?: string
  role: string
  roleName: string
  enabled: boolean
  version: number
}

const auth = useAuth()
const { run, busy, error } = useAction()
const roles = ref<{ code: string; name: string }[]>([])
const result = ref<Page<User>>()
const q = ref('')
const dialog = ref(false)
const batch = ref(false)
const raw = ref('')
const hasScopeSlot = ref(typeof document !== 'undefined' && Boolean(document.getElementById('ie-scope-slot')))
const editing = ref<User>()

const blank = () => ({
  account: '',
  password: '',
  studentNo: '',
  displayName: '',
  role: 'STUDENT',
  enabled: true,
})
const form = ref(blank())

async function load(page = 1) {
  result.value = await get('/users', { q: q.value, page })
}

onMounted(() => {
  hasScopeSlot.value = Boolean(document.getElementById('ie-scope-slot'))
  run(async () => {
    roles.value = await get('/roles')
    await load()
  })
})

const enabledOnPage = computed(
  () => result.value?.items.filter((u) => u.enabled).length ?? 0,
)
const disabledOnPage = computed(
  () => result.value?.items.filter((u) => !u.enabled).length ?? 0,
)

function show(u?: User) {
  editing.value = u
  form.value = u
    ? {
        account: u.account,
        displayName: u.displayName,
        studentNo: u.studentNo || '',
        role: u.role,
        password: '',
        enabled: u.enabled,
      }
    : blank()
  dialog.value = true
}

const save = () =>
  run(async () => {
    const { account, displayName, studentNo, password, role, enabled } = form.value
    if (editing.value)
      await put('/users/' + editing.value.id, {
        displayName,
        studentNo,
        role,
        enabled,
        version: editing.value.version,
      })
    else await post('/users', { account, displayName, studentNo, password, role })
    dialog.value = false
    form.value = blank()
    await load(editing.value ? result.value?.page : 1)
  }, '账号已保存')

async function revoke(u: User) {
  if (await confirmAction('确定退出 ' + u.displayName + ' 的所有设备？', '撤销会话'))
    await run(() => post('/users/' + u.id + '/revoke'), '会话已撤销')
}

async function reset(u: User) {
  const password = await promptText(
    '重置 ' + u.displayName + ' 的密码',
    '请输入至少 10 个字符的新密码。重置后所有设备将退出登录。',
    '',
    true,
  )
  if (password)
    await run(async () => {
      await post('/users/' + u.id + '/reset-password', { password })
      await load(result.value?.page)
    }, '已重置并撤销会话')
}

const imports = computed(() =>
  raw.value
    .split(/\r?\n/)
    .filter((x) => x.trim())
    .map((line) => {
      const [account, displayName, role, password, studentNo, ...rest] = line.split('\t')
      return {
        account,
        displayName,
        role,
        password,
        studentNo,
        valid:
          !!account &&
          !!displayName &&
          roles.value.some((r) => r.code === role) &&
          password?.length >= 10 &&
          !rest.length,
      }
    }),
)

const submitBatch = () =>
  run(async () => {
    await post(
      '/users/import',
      {
        users: imports.value.map(({ account, displayName, role, password, studentNo }) => ({
          account,
          displayName,
          role,
          password,
          studentNo,
        })),
      },
      {},
    )
    batch.value = false
    raw.value = ''
    await load()
  }, '已完成整批导入')
</script>

<template>
  <section class="ui-page">
    <Teleport to="#ie-scope-slot" :disabled="!hasScopeSlot">
      <div class="ie-scope-bar">
        <button class="ui-btn" type="button" @click="batch = true">
          <PhUploadSimple :size="15" />
          <span>批量导入</span>
        </button>
        <button class="ui-btn ui-btn-accent" type="button" @click="show()">
          <PhPlus :size="15" />
          <span>新建账号</span>
        </button>
      </div>
    </Teleport>

    <div class="ie-asym">
      <!-- LEFT MAIN COLUMN -->
      <div class="ie-main">
        <div class="ie-ticker">
          <div class="ie-ticker-left">
            <span class="ie-ticker-dot" />
            <strong class="ie-ticker-hi">共 {{ result?.total ?? '—' }} 个系统账号</strong>
            <span>支持按姓名、登录账号或学号即时检索，单次批量导入上限 100 人</span>
          </div>
          <div class="ie-ticker-right">
            <span>{{ roles.length }} 种可分配角色</span>
          </div>
        </div>

        <section class="ui-card">
          <form class="bar" @submit.prevent="run(() => load())">
            <div class="row" style="flex: 1">
              <input
                type="search"
                style="width: min(340px, 100%)"
                v-model="q"
                placeholder="搜索姓名、账号或学号…"
                aria-label="搜索账号"
              />
              <button class="btn" :disabled="busy">
                <PhMagnifyingGlass :size="15" /> 搜索
              </button>
            </div>
            <span class="tag neutral tabular-nums">本页 {{ result?.items.length ?? 0 }} 条</span>
          </form>

          <div v-if="busy && !result" class="stack" style="gap: 8px">
            <div v-for="i in 5" :key="i" class="ie-skeleton" style="height: 44px; border-radius: 12px" />
          </div>

          <div v-else-if="result?.items.length" class="ie-well">
            <div class="scroll">
              <table class="data">
                <thead>
                  <tr>
                    <th>姓名 / 账号</th>
                    <th>学号</th>
                    <th>角色</th>
                    <th>状态</th>
                    <th>操作</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="u in result.items" :key="u.id">
                    <td>
                      <div class="user-cell">
                        <span class="user-ava">{{ u.displayName[0] }}</span>
                        <div>
                          <b>{{ u.displayName }}</b>
                          <small class="muted" style="display: block">{{ u.account }}</small>
                        </div>
                      </div>
                    </td>
                    <td class="tabular-nums">{{ u.studentNo || '—' }}</td>
                    <td><span class="tag neutral">{{ u.roleName }}</span></td>
                    <td>
                      <span class="tag" :class="u.enabled ? 'ok' : 'neutral'">
                        {{ u.enabled ? '启用' : '已停用' }}
                      </span>
                    </td>
                    <td>
                      <span v-if="u.id === auth.profile?.id" class="muted">当前账号</span>
                      <div v-else class="actions">
                        <button class="link" type="button" @click="show(u)">编辑</button>
                        <button class="link" type="button" @click="reset(u)">重置密码</button>
                        <button class="link danger" type="button" @click="revoke(u)">撤销会话</button>
                      </div>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>

          <div v-else class="empty">
            {{ busy ? '正在加载…' : error || '没有匹配的账号' }}
          </div>
          <PagerNav :page="result" @change="(page) => run(() => load(page))" />
        </section>
      </div>

      <!-- RIGHT INDEPENDENT VERTICAL PANEL -->
      <aside class="ie-vpanel">
        <div class="ie-vp-head">
          <span class="ie-vp-tag">
            <PhUsersThree :size="14" weight="duotone" />
            <span>账号与安全纵览</span>
          </span>
        </div>

        <div>
          <span class="ie-vp-eyebrow">智考云 · 身份目录</span>
          <h2 class="ie-vp-title">全院账号，集中管控。</h2>
          <div class="ie-vp-num-row">
            <strong class="tabular-nums">{{ result?.total ?? 0 }}</strong>
            <span>总账号数</span>
          </div>
        </div>

        <div class="ie-vp-list">
          <div class="ie-vp-item">
            <div class="ie-vp-item-top">
              <strong>本页启用状态</strong>
              <span class="tabular-nums">{{ enabledOnPage }} 启用 · {{ disabledOnPage }} 停用</span>
            </div>
            <div class="ie-vp-track">
              <div
                class="ie-vp-fill"
                :style="{
                  width: `${Math.round((enabledOnPage / Math.max(1, enabledOnPage + disabledOnPage)) * 100)}%`,
                }"
              />
            </div>
          </div>

          <div v-for="r in roles" :key="r.code" class="ie-vp-item">
            <div class="ie-vp-item-top">
              <strong>{{ r.name }}</strong>
              <span>{{ r.code }}</span>
            </div>
          </div>
        </div>

        <div class="ie-vp-foot">
          <button class="ie-vp-btn ie-vp-btn-white" type="button" @click="show()">
            <PhPlus :size="14" /> 新建账号
          </button>
          <button class="ie-vp-btn ie-vp-btn-glass" type="button" @click="batch = true">
            批量导入 →
          </button>
        </div>
      </aside>
    </div>

    <ElDialog
      v-model="dialog"
      :title="editing ? '编辑账号' : '新建账号'"
      width="480px"
      :close-on-click-modal="false"
      @closed="form = blank()"
    >
      <form class="form" @submit.prevent="save">
        <label>
          账号
          <input
            v-model.trim="form.account"
            required
            minlength="2"
            maxlength="60"
            :disabled="!!editing"
            autocomplete="off"
            placeholder="字母、数字或 . _ @ -"
          />
        </label>
        <label>姓名<input v-model.trim="form.displayName" required maxlength="60" /></label>
        <label>
          角色
          <select v-model="form.role">
            <option v-for="r in roles" :key="r.code" :value="r.code">{{ r.name }}</option>
          </select>
        </label>
        <label>学号（选填）<input v-model.trim="form.studentNo" maxlength="40" /></label>
        <label v-if="!editing">
          初始密码
          <input
            type="password"
            v-model="form.password"
            required
            minlength="10"
            autocomplete="new-password"
            placeholder="至少 10 个字符"
          />
        </label>
        <label class="check" v-else>
          <input v-model="form.enabled" type="checkbox" />启用账号，取消后所有设备将退出
        </label>
        <button class="btn primary" :disabled="busy">保存账号</button>
      </form>
    </ElDialog>

    <ElDialog
      v-model="batch"
      title="从表格批量导入"
      width="620px"
      :close-on-click-modal="false"
      @closed="raw = ''"
    >
      <form class="form" @submit.prevent="submitBatch">
        <p>
          从 Excel 复制数据行，按账号、姓名、角色编码、初始密码、学号的顺序粘贴。最后一列可空，每批最多 100 行。
        </p>
        <small class="muted">{{ roles.map((r) => r.name + ' ' + r.code).join(' · ') }}</small>
        <textarea
          v-model="raw"
          aria-label="导入数据"
          rows="5"
          autocomplete="off"
          spellcheck="false"
        ></textarea>
        <div style="max-height: 170px; overflow: auto">
          <p v-for="(r, i) in imports" :key="i" :class="{ error: !r.valid }">
            {{ i + 1 }} · {{ r.account }} · {{ r.displayName }} · {{ r.role }}
            {{ r.valid ? '' : '请检查列数、角色或密码长度' }}
          </p>
        </div>
        <button
          class="btn primary"
          :disabled="busy || !imports.length || imports.length > 100 || imports.some((r) => !r.valid)"
        >
          {{ busy ? '正在导入…' : '确认导入 ' + imports.length + ' 人' }}
        </button>
      </form>
    </ElDialog>
  </section>
</template>

<style scoped>
.user-cell {
  display: flex;
  align-items: center;
  gap: 10px;
}

.user-ava {
  width: 32px;
  height: 32px;
  border-radius: 999px;
  display: grid;
  place-items: center;
  background: #eaf7dc;
  color: #285736;
  font-weight: 640;
  font-size: 12.5px;
  flex-shrink: 0;
}
</style>
