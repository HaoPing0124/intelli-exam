<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElDialog } from 'element-plus'
import { PhPlus, PhUploadSimple, PhMagnifyingGlass } from '@phosphor-icons/vue'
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
const q = ref(''),
  dialog = ref(false),
  batch = ref(false),
  raw = ref('')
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
onMounted(() =>
  run(async () => {
    roles.value = await get('/roles')
    await load()
  }),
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
  <div class="heading">
    <div>
      <h1>账号管理</h1>
      <p>共 {{ result?.total ?? '—' }} 个账号</p>
    </div>
    <div class="actions">
      <button class="btn" @click="batch = true"><PhUploadSimple :size="18" />批量导入</button
      ><button class="btn primary" @click="show()"><PhPlus :size="18" />新建账号</button>
    </div>
  </div>
  <div class="sheet">
    <form class="bar" @submit.prevent="run(() => load())">
      <div class="row">
        <input
          type="search"
          style="width: min(300px, 100%)"
          v-model="q"
          placeholder="姓名、账号或学号"
          aria-label="搜索账号"
        /><button class="btn" :disabled="busy"><PhMagnifyingGlass />搜索</button>
      </div>
    </form>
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
          <tr v-for="u in result?.items" :key="u.id">
            <td>
              <b>{{ u.displayName }}</b><small>{{ u.account }}</small>
            </td>
            <td>{{ u.studentNo || '—' }}</td>
            <td>{{ u.roleName }}</td>
            <td>
              <span class="tag" :class="{ neutral: !u.enabled }">{{
                u.enabled ? '启用' : '已停用'
              }}</span>
            </td>
            <td>
              <span v-if="u.id === auth.profile?.id" class="muted">当前账号</span>
              <div class="actions" v-else>
                <button class="link" @click="show(u)">编辑</button
                ><button class="link" @click="reset(u)">重置密码</button
                ><button class="link danger" @click="revoke(u)">撤销会话</button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <div v-if="!result?.total" class="empty">
      {{ busy ? '正在加载…' : error || '没有匹配的账号' }}
    </div>
    <PagerNav :page="result" @change="(page) => run(() => load(page))" />
  </div>
  <ElDialog
    v-model="dialog"
    :title="editing ? '编辑账号' : '新建账号'"
    width="480px"
    :close-on-click-modal="false"
    @closed="form = blank()"
  >
    <form class="form" @submit.prevent="save">
      <label
        >账号<input
          v-model.trim="form.account"
          required
          minlength="2"
          maxlength="60"
          :disabled="!!editing"
          autocomplete="off"
          placeholder="字母、数字或 . _ @ -"
      /></label>
      <label>姓名<input v-model.trim="form.displayName" required maxlength="60" /></label>
      <label
        >角色<select v-model="form.role">
          <option v-for="r in roles" :key="r.code" :value="r.code">{{ r.name }}</option>
        </select></label
      >
      <label>学号（选填）<input v-model.trim="form.studentNo" maxlength="40" /></label>
      <label v-if="!editing"
        >初始密码<input
          type="password"
          v-model="form.password"
          required
          minlength="10"
          autocomplete="new-password"
          placeholder="至少 10 个字符"
      /></label>
      <label class="check" v-else
        ><input v-model="form.enabled" type="checkbox" />启用账号，取消后所有设备将退出</label
      >
      <button class="btn primary" :disabled="busy">保存账号</button>
    </form></ElDialog
  >
  <ElDialog
    v-model="batch"
    title="从表格批量导入"
    width="620px"
    :close-on-click-modal="false"
    @closed="raw = ''"
  >
    <form class="form" @submit.prevent="submitBatch">
      <p>
        从 Excel
        复制数据行，按账号、姓名、角色编码、初始密码、学号的顺序粘贴。最后一列可空，每批最多 100
        行。
      </p>
      <small>{{ roles.map((r) => r.name + ' ' + r.code).join(' · ') }}</small>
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
    </form></ElDialog
  >
</template>
