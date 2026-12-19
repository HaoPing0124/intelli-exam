<script setup lang="ts">
import { onMounted, ref } from 'vue'

const mounted = ref(false)
const hasTarget = ref(false)

onMounted(() => {
  hasTarget.value = Boolean(document.getElementById('ie-scope-slot'))
  mounted.value = true
})
</script>

<template>
  <Teleport v-if="mounted && hasTarget" to="#ie-scope-slot">
    <slot />
  </Teleport>
  <slot v-else-if="mounted" />
</template>
