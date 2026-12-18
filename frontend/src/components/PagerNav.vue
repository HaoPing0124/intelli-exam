<script setup lang="ts">
import type { Page } from '../api/client'
import { PhCaretLeft, PhCaretRight } from '@phosphor-icons/vue'
defineProps<{ page?: Page<unknown> }>()
defineEmits<{ change: [page: number] }>()
</script>
<template>
  <div class="pager" v-if="page && page.total > page.size">
    <small>共 {{ page.total }} 条</small
    ><button
      class="icon"
      aria-label="上一页"
      :disabled="page.page === 1"
      @click="$emit('change', page.page - 1)"
    >
      <PhCaretLeft /></button
    >{{ page.page }} / {{ Math.ceil(page.total / page.size)
    }}<button
      class="icon"
      aria-label="下一页"
      :disabled="page.page * page.size >= page.total"
      @click="$emit('change', page.page + 1)"
    >
      <PhCaretRight />
    </button>
  </div>
</template>
