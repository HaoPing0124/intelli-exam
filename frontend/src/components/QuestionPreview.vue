<script setup lang="ts">
import { computed } from 'vue'
import { type Draft, kinds, levels } from '../api/questions'
import SafeRich from './SafeRich.vue'
import PrivateImage from './PrivateImage.vue'
const props = defineProps<{ item: Draft }>()
const answer = computed(() =>
  props.item.options.length
    ? props.item.options
        .map((o, i) => (props.item.correct.includes(o.id) ? String.fromCharCode(65 + i) : ''))
        .filter(Boolean)
        .join('、')
    : props.item.referenceText,
)
</script>
<template>
  <article class="stack">
    <div class="row">
      <span class="tag">{{ kinds[item.kind] }}</span><small
        >{{ levels[item.difficulty] }} · {{ item.points }} 分</small
      ><small class="muted">{{ item.source }}</small>
    </div>
    <SafeRich :html="item.stem" />
    <PrivateImage v-for="id in item.fileIds" :id="id" :key="id" />
    <div v-if="item.options.length">
      <p v-for="(option, i) in item.options" :key="option.id">
        {{ String.fromCharCode(65 + i) }}. {{ option.content }}
      </p>
    </div>
    <div class="alert">
      <strong>参考答案</strong>
      <p style="white-space: pre-wrap">{{ answer }}</p>
      <div v-for="r in item.rubric" :key="r.id">{{ r.label }} · {{ r.points }} 分</div>
    </div>
    <div v-if="item.explanation">
      <h3>解析</h3>
      <SafeRich :html="item.explanation" />
    </div>
  </article>
</template>
