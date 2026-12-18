<script setup lang="ts">
import { useAuth } from '../stores/auth'
import { homeOf } from '../router'
const auth = useAuth()
</script>
<template>
  <section class="panel empty">
    <h2>{{ $route.path === '/denied' ? '当前账号无权访问' : '没有找到这个页面' }}</h2>
    <RouterLink v-if="auth.profile" :to="homeOf(auth.profile)">返回工作台</RouterLink>
  </section>
</template>
