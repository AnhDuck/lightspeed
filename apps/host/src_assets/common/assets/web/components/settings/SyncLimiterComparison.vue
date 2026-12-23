<script setup lang="ts">
import { useI18n } from 'vue-i18n';

const { t } = useI18n();
const modes = ['async', 'front', 'back', 'reflex'];
const columns = [
  ['latency', 'latency'],
  ['stutter', 'stutter'],
  ['advantages', 'advantages'],
  ['disadvantages', 'disadvantages'],
  ['usage', 'use'],
];
</script>

<template>
  <details class="sync-comparison">
    <summary>{{ t('rtss.sync_limiter_help_heading') }}</summary>
    <p>{{ t('rtss.sync_limiter_help_blurb') }}</p>
    <section v-for="mode in modes" :key="mode">
      <h4>{{ t(`rtss.sync_limiter_${mode}_short`) }}</h4>
      <dl>
        <div v-for="[title, text] in columns" :key="title">
          <dt>{{ t(`rtss.sync_limiter_help_${title}`) }}</dt>
          <dd>{{ t(`rtss.sync_limiter_${mode}_${text}`) }}</dd>
        </div>
      </dl>
    </section>
  </details>
</template>

<style scoped>
.sync-comparison {
  margin-top: var(--vs-space-16);
  font-size: var(--vs-type-size-control);
}
.sync-comparison summary {
  color: var(--vs-color-text-secondary);
  cursor: pointer;
}
.sync-comparison p,
.sync-comparison h4 {
  margin: var(--vs-space-16) 0 var(--vs-space-8);
}
.sync-comparison dl {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(14rem, 1fr));
  gap: var(--vs-space-12);
  margin: 0;
}
.sync-comparison dt {
  color: var(--vs-color-text-muted);
  font-size: var(--vs-type-size-metadata);
}
.sync-comparison dd {
  margin: 0;
}
</style>
