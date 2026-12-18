<script setup lang="ts">
import { onMounted } from 'vue'
import LoginView from './views/LoginView.vue'
import { useAuth } from './stores/auth'
const auth = useAuth()
onMounted(auth.restore)
</script>
<template>
  <main v-if="!auth.ready" class="center-page" aria-live="polite">正在读取账号信息…</main>
  <main v-else-if="auth.unavailable" class="center-page">
    <section>
      <p class="error">{{ auth.unavailable }}</p>
      <button @click="auth.restore">重新连接</button>
    </section>
  </main>
  <LoginView v-else-if="!auth.profile" />
  <main v-else class="center-page">
    <section>
      <h1>{{ auth.profile.displayName }}</h1>
      <p>{{ auth.profile.institution }}</p>
      <button @click="auth.logout">退出登录</button>
    </section>
  </main>
</template>
