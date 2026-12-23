<script setup lang="ts">
// Which displays the saved layouts leave out. One that is unplugged now stays in the list.
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';

import { EmptyState } from '@/components/ui';

const props = defineProps<{
  modelValue: unknown;
  displays: Array<{ label: string; value: string }>;
  labelledBy?: string;
}>();
const emit = defineEmits<{ 'update:modelValue': [value: string[]] }>();
const { t } = useI18n();

const excluded = computed<string[]>(() => {
  let value = props.modelValue;
  try {
    if (typeof value === 'string') value = value ? JSON.parse(value) : [];
  } catch {
    value = [];
  }
  return (Array.isArray(value) ? value : [])
    .map((entry) =>
      String(entry && typeof entry === 'object' ? (entry.id ?? entry.device_id ?? '') : entry),
    )
    .filter(Boolean);
});
const choices = computed(() => [
  ...props.displays,
  ...excluded.value
    .filter((id) => !props.displays.some((display) => display.value === id))
    .map((id) => ({ label: id, value: id })),
]);
const allExcluded = computed(
  () =>
    props.displays.length > 0 &&
    props.displays.every((display) => excluded.value.includes(display.value)),
);

function toggle(id: string, event: Event): void {
  const others = excluded.value.filter((entry) => entry !== id);
  emit(
    'update:modelValue',
    (event.target as HTMLInputElement).checked ? [...others, id] : others,
  );
}
</script>

<template>
  <div class="display-exclusions" role="group" :aria-labelledby="labelledBy">
    <EmptyState
      v-if="!choices.length"
      compact
      icon="info"
      :title="t('ui.devices.editor.no_displays')"
    />
    <label v-for="display in choices" :key="display.value" class="vs-checkbox">
      <input
        type="checkbox"
        :checked="excluded.includes(display.value)"
        @change="toggle(display.value, $event)"
      />
      <span>{{ display.label }}</span>
    </label>
    <p v-if="allExcluded" class="display-exclusions__warning" role="status">
      {{ t('config.dd_snapshot_exclude_warning') }}
    </p>
  </div>
</template>

<style scoped>
.display-exclusions {
  display: grid;
  gap: var(--vs-space-12);
  overflow-wrap: anywhere;
}
.display-exclusions__warning {
  margin: 0;
  color: var(--vs-color-status-warning);
}
</style>
