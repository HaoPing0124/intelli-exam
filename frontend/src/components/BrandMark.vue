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
      <defs>
        <linearGradient id="ieLogoBg" x1="4" y1="3" x2="36" y2="38" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stop-color="#1e2a25" />
          <stop offset="60%" stop-color="#223b42" />
          <stop offset="100%" stop-color="#2b5d70" />
        </linearGradient>
        <linearGradient id="ieLogoPrism" x1="11" y1="11" x2="29" y2="29" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stop-color="#ffffff" />
          <stop offset="100%" stop-color="#dceee6" />
        </linearGradient>
      </defs>
      <!-- Rounded architectural squircle base -->
      <rect x="1.5" y="1.5" width="37" height="37" rx="12" fill="url(#ieLogoBg)" />
      <rect
        x="1.5"
        y="1.5"
        width="37"
        height="37"
        rx="12"
        stroke="rgba(255,255,255,0.16)"
        stroke-width="1"
      />
      <!-- Minimalist folded open-book / prism geometry -->
      <path
        d="M11.5 14.5C11.5 13.4 12.4 12.5 13.5 12.5H18.2C19.3 12.5 20.2 13.4 20.2 14.5V27.5C20.2 26.4 19.3 25.5 18.2 25.5H13.5C12.4 25.5 11.5 24.6 11.5 23.5V14.5Z"
        fill="url(#ieLogoPrism)"
        fill-opacity="0.94"
      />
      <path
        d="M28.5 16.5C28.5 15.4 27.6 14.5 26.5 14.5H21.8C20.7 14.5 19.8 15.4 19.8 16.5V27.5C19.8 26.4 20.7 25.5 21.8 25.5H26.5C27.6 25.5 28.5 24.6 28.5 23.5V16.5Z"
        fill="url(#ieLogoPrism)"
        fill-opacity="0.62"
      />
      <!-- Signature Pistachio-Lime Intelligence Spark Node -->
      <circle cx="26.5" cy="11.5" r="3.4" fill="#b8eb78" />
      <circle cx="26.5" cy="11.5" r="5.6" fill="#b8eb78" fill-opacity="0.22" />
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
  width: 38px;
  height: 38px;
  flex: none;
  display: block;
  filter: drop-shadow(0 6px 14px rgba(27, 46, 52, 0.22));
  transition:
    transform 0.34s cubic-bezier(0.22, 1, 0.36, 1),
    filter 0.34s cubic-bezier(0.22, 1, 0.36, 1);
}

.is-icon-only {
  gap: 0;
}

.is-icon-only .brand-emblem {
  width: 40px;
  height: 40px;
}

.brand-lockup:hover .brand-emblem {
  transform: translateY(-1px) scale(1.04);
  filter: drop-shadow(0 10px 18px rgba(27, 46, 52, 0.28));
}

.brand-word {
  display: flex;
  flex-direction: column;
  line-height: 1.15;
}

.brand-word strong {
  font-size: 19px;
  font-weight: 680;
  letter-spacing: -0.02em;
  color: var(--ink);
}

.brand-word small {
  font-size: 9.5px;
  font-weight: 600;
  letter-spacing: 0.16em;
  color: var(--muted);
  margin-top: 2px;
}
</style>
