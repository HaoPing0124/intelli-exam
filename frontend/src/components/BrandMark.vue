<script setup lang="ts">
import { PhBookOpenText } from '@phosphor-icons/vue'
</script>
<template>
  <div class="brand">
    <PhBookOpenText :size="34" weight="duotone" /><strong>智考云</strong><span>IntelliExam</span>
  </div>
</template>
<style scoped>
.brand {
  display: flex;
  align-items: center;
  gap: 9px;
  white-space: nowrap;
  line-height: 1.25;
}
.brand strong {
  font-size: 23px;
  font-weight: 750;
  letter-spacing: 1px;
}
.brand span {
  font-size: 16px;
  font-weight: 650;
  opacity: 0.84;
}
</style>
