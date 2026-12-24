<script setup lang="ts">
import { onMounted, watch } from 'vue'
import LoginView from './views/LoginView.vue'
import { useAuth } from './stores/auth'
import { useRoute, useRouter } from 'vue-router'
import { canOpen, homeOf } from './router'
import WorkSpace from './components/WorkSpace.vue'
const auth = useAuth()
const router = useRouter()
const route = useRoute()
onMounted(async () => {
  await router.isReady()
  await auth.restore()
})
watch(
  () => auth.profile,
  (profile) => {
    if (!profile) {
      void router.replace('/')
      return
    }
    if (route.path === '/') void router.replace(homeOf(profile))
    else if (!canOpen(profile, route.fullPath)) void router.replace('/denied')
  },
)
</script>
<template>
  <main v-if="!auth.ready" class="center-page boot-blank" aria-live="polite"></main>
  <main v-else-if="auth.unavailable" class="center-page">
    <section>
      <p class="error">{{ auth.unavailable }}</p>
      <button class="btn" @click="auth.restore">重新连接</button>
    </section>
  </main>
  <LoginView v-else-if="!auth.profile" />
  <RouterView v-else-if="route.meta.independent" />
  <WorkSpace v-else :profile="auth.profile" />
</template>

<style>
.center-page.boot-blank {
  background: #ffffff;
}
</style>
