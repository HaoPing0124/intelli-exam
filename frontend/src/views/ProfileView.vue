<script setup lang="ts">
import { ref } from 'vue'
import { useAuth } from '../stores/auth'
import { useAction } from '../api/actions'
import { post } from '../api/client'
const auth = useAuth()
const old = ref(''),
  next = ref('')
const { run, busy } = useAction()
const change = () =>
  run(async () => {
    await post('/auth/password', { oldPassword: old.value, newPassword: next.value })
    auth.clear(true)
  }, '已更新密码，请重新登录')
</script>
<template>
  <div class="heading"><h1>个人中心</h1></div>
  <form class="panel form narrow" @submit.prevent="change">
    <h2>{{ auth.profile?.displayName }}</h2>
    <p class="muted">
      账号 {{ auth.profile?.account }}
      <span v-if="auth.profile?.studentNo"> · 学号 {{ auth.profile.studentNo }}</span>
    </p>
    <label
      >当前密码<input v-model="old" type="password" required autocomplete="current-password"
    /></label>
    <label
      >新密码<input
        v-model="next"
        type="password"
        required
        minlength="10"
        autocomplete="new-password"
        placeholder="至少 10 个字符"
    /></label>
    <button class="btn primary" :disabled="busy">更新密码并退出所有设备</button>
  </form>
</template>
