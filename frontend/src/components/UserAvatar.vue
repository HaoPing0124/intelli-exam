<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    kind?: 'ADMIN' | 'TEACHER' | 'STUDENT' | string
    size?: number
    name?: string
  }>(),
  {
    kind: 'ADMIN',
    size: 36,
    name: '',
  },
)

const palette = computed(() => {
  if (props.kind === 'TEACHER') {
    return {
      bgTop: '#dce6e0',
      bgBot: '#b6c7be',
      figure: '#33463d',
      collar: '#25352d',
      ring: 'rgba(51, 70, 61, 0.14)',
    }
  }
  if (props.kind === 'STUDENT') {
    return {
      bgTop: '#dce5ee',
      bgBot: '#b5c6d6',
      figure: '#2e4152',
      collar: '#203140',
      ring: 'rgba(46, 65, 82, 0.14)',
    }
  }
  return {
    bgTop: '#e3e7ea',
    bgBot: '#bfc7ce',
    figure: '#2c353b',
    collar: '#1e252a',
    ring: 'rgba(30, 37, 42, 0.15)',
  }
})

const uid = computed(() => `ie-av-${props.kind || 'ADMIN'}-${props.size}`)
</script>

<template>
  <span
    class="ie-avatar"
    :style="{ width: `${size}px`, height: `${size}px` }"
    :title="name || undefined"
    aria-hidden="true"
  >
    <svg viewBox="0 0 40 40" fill="none" xmlns="http://www.w3.org/2000/svg">
      <defs>
        <linearGradient :id="`${uid}-bg`" x1="6" y1="2" x2="34" y2="38" gradientUnits="userSpaceOnUse">
          <stop offset="0%" :stop-color="palette.bgTop" />
          <stop offset="100%" :stop-color="palette.bgBot" />
        </linearGradient>
        <linearGradient :id="`${uid}-shine`" x1="20" y1="0" x2="20" y2="20" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stop-color="#ffffff" stop-opacity="0.55" />
          <stop offset="100%" stop-color="#ffffff" stop-opacity="0" />
        </linearGradient>
        <clipPath :id="`${uid}-clip`">
          <circle cx="20" cy="20" r="19" />
        </clipPath>
      </defs>

      <g :clip-path="`url(#${uid}-clip)`">
        <!-- Studio-lit neutral metallic disc -->
        <circle cx="20" cy="20" r="19" :fill="`url(#${uid}-bg)`" />
        <!-- Soft top specular studio wash -->
        <ellipse cx="20" cy="6" rx="16" ry="11" :fill="`url(#${uid}-shine)`" />

        <!-- Sculpted Apple-style minimal human portrait silhouette -->
        <circle cx="20" cy="15.2" r="6.1" :fill="palette.figure" />
        <path
          d="M8.5 36.2C9.4 28.4 13.8 24.4 20 24.4C26.2 24.4 30.6 28.4 31.5 36.2V40H8.5V36.2Z"
          :fill="palette.figure"
        />
        <!-- Crisp minimal collar neckline detail for realistic depth -->
        <path
          d="M16.4 24.7L20 28.6L23.6 24.7"
          stroke="rgba(255,255,255,0.45)"
          stroke-width="1.35"
          stroke-linecap="round"
          stroke-linejoin="round"
        />
      </g>

      <!-- Subtle hairline inner rim -->
      <circle cx="20" cy="20" r="18.6" :stroke="palette.ring" stroke-width="0.9" />
    </svg>
  </span>
</template>

<style scoped>
.ie-avatar {
  display: inline-grid;
  place-items: center;
  border-radius: 999px;
  overflow: hidden;
  flex: none;
  background: #dfe4e7;
  box-shadow:
    0 2px 8px -2px rgba(15, 23, 42, 0.16),
    inset 0 1px 0 rgba(255, 255, 255, 0.72);
  transition:
    transform 0.26s cubic-bezier(0.22, 1, 0.36, 1),
    box-shadow 0.26s cubic-bezier(0.22, 1, 0.36, 1);
}

.ie-avatar svg {
  width: 100%;
  height: 100%;
  display: block;
}
</style>
