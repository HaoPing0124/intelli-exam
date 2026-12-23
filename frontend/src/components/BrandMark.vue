<script setup lang="ts">
defineProps<{ iconOnly?: boolean }>()
</script>
<template>
  <span class="brand-lockup">
    <img src="/solar-wind.svg" alt="Solar Wind" width="44" height="44" />
    <b v-if="!iconOnly">智考云</b>
  </span>
</template>
<style scoped>
.brand-lockup {
  display: inline-flex;
  align-items: center;
  gap: 10px;
}
</style>
