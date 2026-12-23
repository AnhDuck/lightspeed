<script setup lang="ts">
export interface DetailRow {
  label: string;
  value: string | number;
  tip?: string;
}

defineProps<{ rows: DetailRow[] }>();
</script>

<template>
  <dl class="detail-list">
    <div v-for="row in rows" :key="row.label" :title="row.tip">
      <dt>{{ row.label }}</dt>
      <dd>{{ row.value }}</dd>
    </div>
  </dl>
</template>

<style scoped>
.detail-list {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(11rem, 1fr));
  gap: var(--vs-space-16);
}
.detail-list dt {
  color: var(--vs-color-text-muted);
  font-size: var(--vs-type-size-metadata);
}
.detail-list dd {
  margin-top: var(--vs-space-2);
  overflow-wrap: anywhere;
}
</style>
