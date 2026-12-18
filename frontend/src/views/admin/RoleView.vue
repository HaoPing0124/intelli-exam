<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { ElDialog } from 'element-plus'
import { PhPlus } from '@phosphor-icons/vue'
import { get, post, put } from '../../api/client'
import { useAction } from '../../api/actions'
interface Role {
  code: string
  kind: string
  name: string
  builtin?: boolean
  version?: number
  permissions: string[]
}
interface Grant {
  id: string
  code: string
  kind: string
  route?: string
  name: string
  visible: boolean
  sortNo: number
}
const roles = ref<Role[]>([]),
  grants = ref<Grant[]>([])
const kinds: Record<string, string> = { ADMIN: '管理', TEACHER: '教师', STUDENT: '学生' }
const menu = ref(false),
  modal = ref(false)
const blank = (): Role => ({ code: '', name: '', kind: 'TEACHER', permissions: [] })
const draft = ref(blank())
const { run, busy } = useAction()
async function load() {
  ;[roles.value, grants.value] = await Promise.all([
    get<Role[]>('/roles'),
    get<Grant[]>('/permissions'),
  ])
}
onMounted(() => run(load))
function edit(role?: Role) {
  draft.value = role
    ? {
        code: role.code,
        kind: role.kind,
        name: role.name,
        version: role.version,
        permissions: [...role.permissions],
      }
    : blank()
  modal.value = true
}
const save = () =>
  run(async () => {
    await post('/roles', draft.value)
    modal.value = false
    await load()
  }, '权限已更新')
const update = (g: Grant) =>
  run(async () => {
    await put('/permissions/' + g.id, { name: g.name, sortNo: g.sortNo, visible: g.visible })
  }, '菜单已保存，重新加载后生效')
</script>
<template>
  <div class="heading">
    <h1>角色与菜单</h1>
    <button class="btn primary" @click="edit()"><PhPlus />新建角色</button>
  </div>
  <div class="bar">
    <div class="segment">
      <button :class="{ chosen: !menu }" @click="menu = false">角色权限</button
      ><button :class="{ chosen: menu }" @click="menu = true">菜单设置</button>
    </div>
  </div>
  <section v-if="!menu" class="grid three">
    <article class="panel stack" v-for="r in roles" :key="r.code">
      <div class="bar">
        <h2>{{ r.name }}</h2>
        <span class="tag neutral">{{ kinds[r.kind] }}</span>
      </div>
      <div class="row">
        <span
          class="tag"
          v-for="g in grants.filter((g) => r.permissions.includes(g.id))"
          :key="g.id"
          >{{ g.name }}</span
        >
      </div>
      <div class="bar">
        <small class="muted">{{ r.code }}</small><button
          v-if="!r.builtin"
          class="link"
          @click="edit(r)"
        >
          编辑权限</button
        ><small v-else class="muted">内置角色</small>
      </div>
    </article>
  </section>
  <section v-else class="sheet scroll">
    <table class="data">
      <thead>
        <tr>
          <th>身份</th>
          <th>入口名称</th>
          <th>排序</th>
          <th>显示</th>
          <th>操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="g in grants.filter((x) => x.route)" :key="g.id">
          <td>{{ kinds[g.kind] }}</td>
          <td><input aria-label="名称" v-model="g.name" maxlength="40" /></td>
          <td>
            <input aria-label="排序" v-model.number="g.sortNo" type="number" min="0" max="999" />
          </td>
          <td><input aria-label="显示" type="checkbox" v-model="g.visible" /></td>
          <td><button class="link" :disabled="busy" @click="update(g)">保存</button></td>
        </tr>
      </tbody>
    </table>
  </section>
  <ElDialog
    v-model="modal"
    :title="draft.version === undefined ? '新建角色' : '编辑角色'"
    width="540px"
    :close-on-click-modal="false"
  >
    <form class="form" @submit.prevent="save">
      <label
        >身份范围<select
          v-model="draft.kind"
          :disabled="draft.version !== undefined"
          @change="draft.permissions = []"
        >
          <option v-for="(n, k) in kinds" :value="k" :key="k">{{ n }}</option>
        </select></label
      >
      <label>名称<input v-model="draft.name" required maxlength="60" /></label
      ><label
        >角色编码<input
          v-model="draft.code"
          :disabled="draft.version !== undefined"
          required
          pattern="[A-Z][A-Z0-9_]{1,39}"
          placeholder="大写字母开头，支持数字和下划线"
      /></label>
      <div class="grid two">
        <label class="check" v-for="g in grants.filter((g) => g.kind === draft.kind)" :key="g.id"
          ><input type="checkbox" v-model="draft.permissions" :value="g.id" />{{ g.name }}</label
        >
      </div>
      <button class="btn primary" :disabled="busy || !draft.permissions.length">保存角色</button>
    </form>
  </ElDialog>
</template>
