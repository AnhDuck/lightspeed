<script setup lang="ts">
// Tries a token the way a program outside the browser uses it: without the login of this page.
import { computed, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';

import { AppButton, InlineAlert, StatusBadge } from '@/components/ui';

const props = defineProps<{ paths: string[]; created?: string }>();
const { t } = useI18n();

const path = ref('');
const token = ref('');
const query = ref('');
const busy = ref(false);
const error = ref('');
const answer = ref<{ status: string; ok: boolean; body: string } | null>(null);
const ready = computed(() => Boolean(path.value && token.value.trim()));

watch(
  () => props.created,
  (value) => {
    if (value) token.value = value;
  },
);

function pretty(text: string): string {
  try {
    return JSON.stringify(JSON.parse(text), null, 2);
  } catch {
    return text;
  }
}

async function test(): Promise<void> {
  if (!ready.value || busy.value) return;
  busy.value = true;
  error.value = '';
  answer.value = null;
  const search = query.value.trim().replace(/^\?/, '');
  try {
    const response = await fetch(search ? `${path.value}?${search}` : path.value, {
      credentials: 'omit',
      headers: { Authorization: `Bearer ${token.value.trim()}` },
    });
    answer.value = {
      ok: response.ok,
      status: `${response.status} ${response.statusText}`.trim(),
      body: pretty(await response.text()),
    };
  } catch {
    error.value = t('auth.request_failed');
  } finally {
    busy.value = false;
  }
}
</script>

<template>
  <section class="token-tester vs-surface" aria-labelledby="token-tester-title">
    <h2 id="token-tester-title">{{ t('auth.test_api_token') }}</h2>
    <p>{{ t('auth.testing_help') }}</p>
    <form class="token-tester__form" @submit.prevent="test">
      <label class="vs-field" for="token-tester-path">
        <span class="vs-field__label">{{ t('auth.api_path_get_only') }}</span>
        <select id="token-tester-path" v-model="path" class="vs-select monospace">
          <option value="">{{ t('auth.select_api_path_to_test') }}</option>
          <option v-for="item in paths" :key="item" :value="item">{{ item }}</option>
        </select>
      </label>
      <label class="vs-field" for="token-tester-query">
        <span class="vs-field__label">{{ t('auth.test_query') }}</span>
        <input
          id="token-tester-query"
          v-model="query"
          class="vs-input monospace"
          autocomplete="off"
          spellcheck="false"
          :placeholder="t('auth.test_query_placeholder')"
        />
      </label>
      <label class="vs-field token-tester__token" for="token-tester-token">
        <span class="vs-field__label">{{ t('auth.token') }}</span>
        <input
          id="token-tester-token"
          v-model="token"
          class="vs-input monospace"
          type="password"
          autocomplete="off"
          :placeholder="t('auth.paste_token_here')"
        />
      </label>
      <AppButton
        type="submit"
        variant="primary"
        icon="play"
        :label="t('auth.test_token')"
        :disabled="!ready"
        :busy="busy"
      />
    </form>
    <InlineAlert v-if="error" tone="danger" :title="error" announce="assertive" />
    <div v-if="answer" class="token-tester__answer" role="status">
      <p>
        {{ t('auth.result') }}
        <StatusBadge :label="answer.status" :tone="answer.ok ? 'success' : 'danger'" compact />
      </p>
      <pre tabindex="0">{{ answer.body }}</pre>
    </div>
  </section>
</template>

<style scoped>
.token-tester {
  display: grid;
  gap: var(--vs-space-16);
  padding: var(--vs-space-24);
}
.token-tester h2,
.token-tester p {
  margin: 0;
}
.token-tester h2 {
  font-size: var(--vs-type-size-panel);
  line-height: var(--vs-type-line-height-panel);
}
.token-tester > p {
  color: var(--vs-color-text-secondary);
}
.token-tester__form {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  align-items: end;
  gap: var(--vs-space-16);
}
.token-tester__answer pre {
  max-block-size: 24rem;
  padding: var(--vs-space-16);
  margin: var(--vs-space-12) 0 0;
  overflow: auto;
  border-radius: var(--vs-radius-control);
  background: var(--vs-color-bg-subtle);
  font-size: var(--vs-type-size-helper);
}
@media (max-width: 767px) {
  .token-tester__form {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
