<script setup lang="ts">
import ServiceStatus from './components/ServiceStatus.vue'
</script>
<template>
  <main class="center-page">
    <section>
      <h1>智考云</h1>
      <p class="muted">接口与数据库连接检查</p>
      <ServiceStatus />
    </section>
  </main>
</template>
