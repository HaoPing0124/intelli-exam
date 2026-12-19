<script setup lang="ts">
import { computed, ref, onMounted } from 'vue'
import { ElDialog } from 'element-plus'
import { PhPlus, PhShieldCheck, PhSlidersHorizontal, PhPencilSimple } from '@phosphor-icons/vue'
import { get, post, put } from '../../api/client'
import { useAction } from '../../api/actions'
import BenchoSegmented from '../../components/BenchoSegmented.vue'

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

const roles = ref<Role[]>([])
const grants = ref<Grant[]>([])
const kinds: Record<string, string> = { ADMIN: '管理', TEACHER: '教师', STUDENT: '学生' }
const tab = ref<'roles' | 'menus'>('roles')
const tabOptions = [
  { label: '角色权限', value: 'roles' },
  { label: '菜单设置', value: 'menus' },
]
const modal = ref(false)
const hasScopeSlot = ref(typeof document !== 'undefined' && Boolean(document.getElementById('ie-scope-slot')))
const blank = (): Role => ({ code: '', name: '', kind: 'TEACHER', permissions: [] })
const draft = ref(blank())
const { run, busy } = useAction()

async function load() {
  ;[roles.value, grants.value] = await Promise.all([
    get<Role[]>('/roles'),
    get<Grant[]>('/permissions'),
  ])
}

onMounted(() => {
  hasScopeSlot.value = Boolean(document.getElementById('ie-scope-slot'))
  run(load)
})

const routeGrants = computed(() => grants.value.filter((x) => x.route))
const visibleMenus = computed(() => routeGrants.value.filter((x) => x.visible).length)
const kindBreakdown = computed(() =>
  (['ADMIN', 'TEACHER', 'STUDENT'] as const).map((k) => {
    const count = roles.value.filter((r) => r.kind === k).length
    const gCount = grants.value.filter((g) => g.kind === k).length
    return {
      key: k,
      label: kinds[k],
      roles: count,
      grants: gCount,
      pct: Math.min(100, Math.round((gCount / Math.max(1, grants.value.length)) * 100)),
    }
  }),
)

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
  <section class="ui-page">
    <Teleport to="#ie-scope-slot" :disabled="!hasScopeSlot">
      <div class="ie-scope-bar">
        <BenchoSegmented
          :model-value="tab"
          :options="tabOptions"
          @update:model-value="(v) => (tab = v as 'roles' | 'menus')"
        />
        <button class="ui-btn ui-btn-accent" type="button" @click="edit()">
          <PhPlus :size="15" />
          <span>新建角色</span>
        </button>
      </div>
    </Teleport>

    <!-- Skeleton while first loading -->
    <div v-if="busy && !roles.length" class="ie-asym">
      <div class="ie-main">
        <div class="ie-skeleton" style="height: 40px; border-radius: 14px" />
        <div class="grid three">
          <div v-for="i in 3" :key="i" class="ie-skeleton" style="height: 220px; border-radius: 22px" />
        </div>
      </div>
      <div class="ie-skeleton" style="height: 540px; border-radius: 28px" />
    </div>

    <div v-else class="ie-asym">
      <!-- LEFT MAIN COLUMN -->
      <div class="ie-main">
        <div class="ie-ticker">
          <div class="ie-ticker-left">
            <span class="ie-ticker-dot" />
            <strong class="ie-ticker-hi">共 {{ roles.length }} 类角色 · {{ grants.length }} 项权限节点</strong>
            <span>内置管理员、教师、学生三端最小权限隔离，支持自定义教务角色</span>
          </div>
          <div class="ie-ticker-right">
            <span>可见导航入口 {{ visibleMenus }} / {{ routeGrants.length }}</span>
          </div>
        </div>

        <!-- Role Cards Grid -->
        <section v-if="tab === 'roles'" class="role-grid ie-stagger">
          <article v-for="r in roles" :key="r.code" class="ui-card ui-card-interactive role-card">
            <div class="role-card-top">
              <div class="role-title-wrap">
                <span class="role-ico"><PhShieldCheck :size="17" weight="duotone" /></span>
                <div>
                  <h3>{{ r.name }}</h3>
                  <small class="role-code">{{ r.code }}</small>
                </div>
              </div>
              <span class="tag neutral">{{ kinds[r.kind] }}</span>
            </div>

            <div class="role-perms">
              <span
                v-for="g in grants.filter((g) => r.permissions.includes(g.id))"
                :key="g.id"
                class="perm-pill"
              >
                {{ g.name }}
              </span>
            </div>

            <div class="role-card-foot">
              <span class="tabular-nums">
                已授权 {{ r.permissions.length }} 项权限
              </span>
              <button v-if="!r.builtin" class="link" type="button" @click="edit(r)">
                <PhPencilSimple :size="13" /> 编辑权限
              </button>
              <span v-else class="builtin-badge">系统内置</span>
            </div>
          </article>
        </section>

        <!-- Menu Settings Table -->
        <section v-else class="ui-card">
          <div class="ui-card-head">
            <div>
              <h3>导航菜单配置</h3>
              <p class="sub-note">调整各身份入口名称、排序权重及显示开关</p>
            </div>
            <span class="tag">{{ visibleMenus }} 项已显示</span>
          </div>
          <div class="ie-well">
            <div class="scroll">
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
                  <tr v-for="g in routeGrants" :key="g.id">
                    <td><span class="tag neutral">{{ kinds[g.kind] }}</span></td>
                    <td><input aria-label="名称" v-model="g.name" maxlength="40" /></td>
                    <td>
                      <input
                        aria-label="排序"
                        v-model.number="g.sortNo"
                        type="number"
                        min="0"
                        max="999"
                        style="width: 84px"
                      />
                    </td>
                    <td><input aria-label="显示" type="checkbox" v-model="g.visible" /></td>
                    <td>
                      <button class="link" type="button" :disabled="busy" @click="update(g)">
                        保存
                      </button>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </section>
      </div>

      <!-- RIGHT INDEPENDENT ATMOSPHERIC VERTICAL PANEL -->
      <aside class="ie-vpanel">
        <div class="ie-vp-head">
          <span class="ie-vp-tag">
            <PhSlidersHorizontal :size="14" weight="duotone" />
            <span>权限架构纵览</span>
          </span>
        </div>

        <div>
          <span class="ie-vp-eyebrow">智考云 · 角色与菜单中心</span>
          <h2 class="ie-vp-title">三端权限，边界清晰。</h2>
          <div class="ie-vp-num-row">
            <strong class="tabular-nums">{{ roles.length }}</strong>
            <span>活跃角色 / {{ grants.length }} 权限项</span>
          </div>
        </div>

        <div class="ie-vp-list">
          <div v-for="b in kindBreakdown" :key="b.key" class="ie-vp-item">
            <div class="ie-vp-item-top">
              <strong>{{ b.label }}端</strong>
              <span class="tabular-nums">{{ b.roles }} 角色 · {{ b.grants }} 权限</span>
            </div>
            <div class="ie-vp-track">
              <div class="ie-vp-fill" :style="{ width: `${Math.max(10, b.pct)}%` }" />
            </div>
          </div>
        </div>

        <div class="ie-vp-foot">
          <button class="ie-vp-btn ie-vp-btn-white" type="button" @click="edit()">
            <PhPlus :size="14" /> 新建角色
          </button>
          <button
            class="ie-vp-btn ie-vp-btn-glass"
            type="button"
            @click="tab = tab === 'roles' ? 'menus' : 'roles'"
          >
            {{ tab === 'roles' ? '菜单设置 →' : '返回角色 →' }}
          </button>
        </div>
      </aside>
    </div>

    <ElDialog
      v-model="modal"
      :title="draft.version === undefined ? '新建角色' : '编辑角色'"
      width="540px"
      :close-on-click-modal="false"
    >
      <form class="form" @submit.prevent="save">
        <label>
          身份范围
          <select
            v-model="draft.kind"
            :disabled="draft.version !== undefined"
            @change="draft.permissions = []"
          >
            <option v-for="(n, k) in kinds" :value="k" :key="k">{{ n }}</option>
          </select>
        </label>
        <label>名称<input v-model="draft.name" required maxlength="60" /></label>
        <label>
          角色编码
          <input
            v-model="draft.code"
            :disabled="draft.version !== undefined"
            required
            pattern="[A-Z][A-Z0-9_]{1,39}"
            placeholder="大写字母开头，支持数字和下划线"
          />
        </label>
        <div class="grid two">
          <label
            class="check"
            v-for="g in grants.filter((g) => g.kind === draft.kind)"
            :key="g.id"
          >
            <input type="checkbox" v-model="draft.permissions" :value="g.id" />{{ g.name }}
          </label>
        </div>
        <button class="btn primary" :disabled="busy || !draft.permissions.length">保存角色</button>
      </form>
    </ElDialog>
  </section>
</template>

<style scoped>
.role-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(290px, 1fr));
  gap: 16px;
}

.role-card {
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 20px 22px;
}

.role-card-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
}

.role-title-wrap {
  display: flex;
  align-items: center;
  gap: 12px;
}

.role-ico {
  width: 38px;
  height: 38px;
  border-radius: 12px;
  display: grid;
  place-items: center;
  background: #f3f6f4;
  color: var(--ink);
  flex-shrink: 0;
}

.role-title-wrap h3 {
  margin: 0;
  font-size: 16px;
  font-weight: 620;
  color: var(--ink);
}

.role-code {
  font-size: 11.5px;
  color: var(--muted);
  font-family: ui-monospace, SFMono-Regular, monospace;
}

.role-perms {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  flex: 1;
  align-content: flex-start;
  padding: 12px;
  border-radius: 14px;
  background: #f6f9f7;
  border: 1px solid rgba(20, 32, 26, 0.045);
}

.perm-pill {
  font-size: 11.8px;
  font-weight: 520;
  padding: 4px 10px;
  border-radius: 999px;
  background: #ffffff;
  border: 1px solid rgba(20, 32, 26, 0.07);
  color: var(--ink-secondary);
}

.role-card-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-top: 10px;
  border-top: 1px solid rgba(20, 32, 26, 0.06);
  font-size: 12px;
  color: var(--muted);
}

.builtin-badge {
  font-size: 11.5px;
  color: var(--muted);
  padding: 3px 9px;
  border-radius: 999px;
  background: rgba(20, 32, 26, 0.045);
}

.sub-note {
  margin: 3px 0 0;
  font-size: 12px;
  color: var(--muted);
}
</style>
