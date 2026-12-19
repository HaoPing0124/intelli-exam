<script setup lang="ts">
defineProps<{ iconOnly?: boolean }>()
</script>

<template>
  <span class="brand-lockup" :class="{ 'is-icon-only': iconOnly }">
    <svg
      class="brand-emblem"
      viewBox="0 0 40 40"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      aria-hidden="true"
    >
      <!-- Precision Swiss-grid obsidian architectural tile -->
      <rect x="2" y="2" width="36" height="36" rx="10" fill="#171d1a" />
      <rect
        x="2.5"
        y="2.5"
        width="35"
        height="35"
        rx="9.5"
        stroke="rgba(255,255,255,0.12)"
        stroke-width="1"
      />
      <!-- Crisp geometric "IE / Exam" architectural monogram (no glow, no clip-art) -->
      <!-- Left vertical pillar ('I') -->
      <rect x="11" y="11" width="3.6" height="18" rx="1.8" fill="#ffffff" />
      <!-- Right structured triple-bar ('E') with precision pistachio accent on top bar -->
      <rect x="18" y="11" width="11" height="3.4" rx="1.7" fill="#a8e063" />
      <rect x="18" y="18.3" width="8.5" height="3.4" rx="1.7" fill="#ffffff" fill-opacity="0.92" />
      <rect x="18" y="25.6" width="11" height="3.4" rx="1.7" fill="#ffffff" fill-opacity="0.92" />
    </svg>

    <span v-if="!iconOnly" class="brand-word">
      <strong>智考云</strong>
      <small>INTELLIEXAM</small>
    </span>
  </span>
</template>

<style scoped>
.brand-lockup {
  display: inline-flex;
  align-items: center;
  gap: 11px;
  white-space: nowrap;
  user-select: none;
}

.brand-emblem {
  width: 36px;
  height: 36px;
  flex: none;
  display: block;
  filter: drop-shadow(0 4px 10px rgba(15, 23, 42, 0.14));
  transition:
    transform 0.28s cubic-bezier(0.22, 1, 0.36, 1),
    filter 0.28s cubic-bezier(0.22, 1, 0.36, 1);
}

.is-icon-only {
  gap: 0;
}

.is-icon-only .brand-emblem {
  width: 38px;
  height: 38px;
}

@media (hover: hover) and (pointer: fine) {
  .brand-lockup:hover .brand-emblem {
    transform: translateY(-1px) scale(1.045);
    filter: drop-shadow(0 8px 16px rgba(15, 23, 42, 0.2));
  }
}

.brand-word {
  display: flex;
  flex-direction: column;
  line-height: 1.12;
}

.brand-word strong {
  font-size: 18px;
  font-weight: 660;
  letter-spacing: -0.025em;
  color: var(--ink);
}

.brand-word small {
  font-size: 9.5px;
  font-weight: 600;
  letter-spacing: 0.15em;
  color: var(--muted);
  margin-top: 2px;
}
</style>
