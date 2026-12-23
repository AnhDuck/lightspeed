<script setup lang="ts">
import { useI18n } from 'vue-i18n';

import { AppButton } from '@/components/ui';

const { t } = useI18n();

function reload(): void {
  window.location.reload();
}
</script>

<template>
  <section class="offline-screen" role="alert">
    <div class="offline-screen__panel">
      <img src="/images/logo-apollo-45.png" alt="" width="45" height="45" />
      <h1>{{ t('offline.title') }}</h1>
      <div>
        <p>{{ t('offline.description') }}</p>
        <p>{{ t('offline.retrying') }}</p>
        <p>{{ t('offline.close_hint') }}</p>
      </div>
      <AppButton :label="t('offline.refresh_now')" icon="refresh" @click="reload" />
    </div>
  </section>
</template>

<style scoped>
.offline-screen {
  position: fixed;
  z-index: 1000;
  inset: 0;
  display: grid;
  padding: var(--vs-space-24);
  overflow-y: auto;
  place-items: center;
  background: var(--vs-color-bg-canvas);
}
.offline-screen__panel {
  display: grid;
  max-width: 28rem;
  justify-items: center;
  gap: var(--vs-space-16);
  text-align: center;
}
.offline-screen h1 {
  font-size: 24px;
  line-height: 32px;
}
.offline-screen p {
  color: var(--vs-color-text-secondary);
}
.offline-screen p + p {
  margin-top: var(--vs-space-8);
}
</style>
