<script setup lang="ts">
import { providerSupported } from '@/utils/providerCapabilities';
import { computed, nextTick, reactive, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';

import { ApiError } from '@/api/client';
import { AppButton, InlineAlert, StatusBadge } from '@/components/ui';

const props = defineProps<{
  open: boolean;
  platform: string;
  metadata?: unknown;
  request: (
    method: 'GET' | 'POST' | 'PATCH',
    path: string,
    body?: Record<string, unknown>,
  ) => Promise<any>;
}>();
const emit = defineEmits<{
  (event: 'update:open', value: boolean): void;
  (event: 'saved'): void;
  (event: 'configured', value: boolean): void;
}>();
const { t } = useI18n();
const dialog = ref<HTMLDialogElement>();
const busy = ref(false);
const step = ref(1);
const configured = ref(false);
interface LibraryOptions {
  autosync_remove_uninstalled: boolean;
  sync_all_installed?: boolean;
  recent_games?: number;
  recent_max_age_days?: number;
  include_tools?: boolean;
  include_steam?: boolean;
}
const options = reactive<Record<string, LibraryOptions>>({});
function libraryOptions(id: string): LibraryOptions {
  return options[id]!;
}
const selectedLibraries = computed(() => libraries.value.filter((library) => selected[library.id]));
const loading = ref(false);
const settingsLoaded = ref(false);
const error = ref('');
const notice = ref('');
const config = ref<Record<string, unknown>>({});
const playniteInstalled = ref(false);
const selected = reactive<Record<string, boolean>>({
  playnite: false,
  steam: false,
  lutris: false,
});
const windows = computed(() => props.platform.toLowerCase().includes('windows'));
const linux = computed(() => props.platform.toLowerCase().includes('linux'));
const libraries = computed(() => [
  ...(windows.value
    ? [
        {
          id: 'playnite',
          name: 'Playnite',
          benefit: t('ui.library.setup.playnite'),
          detail: t('ui.library.setup.playnite_detail'),
          recommended: true,
        },
      ]
    : []),
  {
    id: 'steam',
    name: 'Steam',
    benefit: t('ui.library.setup.steam'),
    detail: t(
      windows.value ? 'ui.library.setup.steam_detail_windows' : 'ui.library.setup.steam_detail',
    ),
    recommended: false,
  },
  ...(linux.value
    ? [
        {
          id: 'lutris',
          name: 'Lutris',
          benefit: t('ui.library.setup.lutris'),
          detail: t('ui.library.setup.lutris_detail'),
          recommended: false,
        },
      ]
    : []),
].filter((library) =>
  library.id === 'playnite' ? windows.value : providerSupported(props.metadata, library.id),
));
function flag(value: unknown, fallback: boolean): boolean {
  if (value === undefined) return fallback;
  return (
    value === true ||
    value === 1 ||
    ['true', 'on', '1', 'yes'].includes(String(value).toLowerCase())
  );
}
async function load() {
  loading.value = true;
  settingsLoaded.value = false;
  error.value = '';
  notice.value = '';
  try {
    const [settings, playnite] = await Promise.all([
      props.request('GET', '/api/config'),
      windows.value ? props.request('GET', '/api/playnite/status') : Promise.resolve({}),
    ]);
    if (settings.status === false) throw new Error('config-load-rejected');
    config.value = settings;
    playniteInstalled.value = playnite.installed === true || playnite.active === true;
    for (const library of libraries.value) {
      selected[library.id] =
        flag(settings[library.id + '_enabled'], true) &&
        flag(settings[library.id + '_auto_sync'], library.id !== 'steam') &&
        (library.id !== 'playnite' || playniteInstalled.value);
    }
    for (const { id } of libraries.value) {
      options[id] = {
        autosync_remove_uninstalled: flag(settings[id + '_autosync_remove_uninstalled'], true),
        ...(id !== 'lutris'
          ? {
              sync_all_installed: flag(settings[id + '_sync_all_installed'], false),
              recent_games: Number(settings[id + '_recent_games'] ?? 10),
              recent_max_age_days: Number(settings[id + '_recent_max_age_days'] ?? 30),
            }
          : { include_steam: flag(settings.lutris_include_steam, false) }),
        ...(id === 'steam' ? { include_tools: flag(settings.steam_include_tools, false) } : {}),
      };
    }
    configured.value = selectedLibraries.value.length > 0;
    emit('configured', configured.value);
    settingsLoaded.value = true;
  } catch {
    error.value = t('ui.library.setup.load_failed');
  } finally {
    loading.value = false;
  }
}
async function save() {
  busy.value = true;
  error.value = '';
  notice.value = '';
  try {
    let installed = false;
    if (windows.value && selected['playnite'] && !playniteInstalled.value) {
      const result = await props.request('POST', '/api/playnite/install', { restart: false });
      if (result.status === false || result.success === false)
        throw new Error(
          result.error || t('ui.library.setup.install_failed'),
        );
      installed = true;
      playniteInstalled.value = true;
    }
    const patch: Record<string, unknown> = {};
    for (const library of libraries.value) {
      // Linux always exposes Steam discovery; its synchronization is opt-in.
      if (!(linux.value && library.id === 'steam') &&
          (library.id !== 'playnite' || providerSupported(props.metadata, 'playnite_toggle')))
        patch[library.id + '_enabled'] = selected[library.id];
      patch[library.id + '_auto_sync'] = selected[library.id];
      if (selected[library.id]) {
        for (const [key, value] of Object.entries(libraryOptions(library.id))) {
          patch[library.id + '_' + key] = value;
        }
      }
    }
    const result = await props.request('PATCH', '/api/config', patch);
    if (result.status === false)
      throw new Error(result.error || t('ui.library.setup.save_failed'));
    Object.assign(config.value, patch);
    notice.value = t(
      installed ? 'ui.library.setup.saved_playnite' : 'ui.library.setup.saved',
    );
    configured.value = selectedLibraries.value.length > 0;
    emit('configured', configured.value);
    emit('saved');
    const results = await Promise.allSettled(
      selectedLibraries.value.map(async (library) => {
        const response = await props.request('POST', '/api/' + library.id + '/force_sync', {});
        if (response.status === false || response.success === false) throw new Error(library.name);
      }),
    );
    if (results.some((result) => result.status === 'rejected')) {
      notice.value += ` ${t('ui.library.setup.sync_later')}`;
    }
    emit('saved');
  } catch (cause) {
    error.value =
      cause instanceof Error && !(cause instanceof ApiError)
        ? cause.message
        : t('ui.library.setup.save_failed');
  } finally {
    busy.value = false;
  }
}
function close() {
  if (!busy.value) emit('update:open', false);
}
watch(
  () => props.open,
  async (open) => {
    await nextTick();
    if (open) {
      step.value = 1;
      if (!dialog.value?.open) dialog.value?.showModal();
      void load();
    } else dialog.value?.close();
  },
  { immediate: true },
);
watch(
  () => props.platform,
  (platform) => {
    if (platform && !props.open) void load();
  },
  { immediate: true },
);
</script>

<template>
  <dialog
    ref="dialog"
    class="game-library-setup vs-surface"
    aria-labelledby="game-library-setup-title"
    @cancel.prevent="close"
  >
    <form @submit.prevent="step === 1 ? (step = 2) : save()">
      <header>
        <h2 id="game-library-setup-title">
          {{ t(configured ? 'ui.library.setup.title_again' : 'playnite.setup_integration') }}
        </h2>
        <p>
          {{
            t(step === 1 ? 'ui.library.setup.step_choose' : 'ui.library.setup.step_configure', {
              step,
            })
          }}
        </p>
      </header>
      <p v-if="loading" role="status">{{ t('_common.loading') }}</p>
      <fieldset v-if="step === 1" :disabled="loading || busy || !settingsLoaded">
        <legend class="visually-hidden">{{ t('ui.library.setup.libraries') }}</legend>
        <label
          v-for="library in libraries"
          :key="library.id"
          class="game-library-setup__card"
          :class="{ 'game-library-setup__card--selected': selected[library.id] }"
        >
          <input v-model="selected[library.id]" type="checkbox" :aria-label="library.name" />
          <span>
            <strong>
              {{ library.name }}
              <StatusBadge
                v-if="library.recommended"
                :label="t('ui.library.setup.recommended')"
                tone="info"
                compact
              />
            </strong>
            <span>{{ library.benefit }}</span>
            <span class="game-library-setup__detail">{{ library.detail }}</span>
          </span>
        </label>
      </fieldset>
      <fieldset v-else :disabled="loading || busy || !settingsLoaded">
        <legend class="visually-hidden">{{ t('ui.library.setup.options') }}</legend>
        <p v-if="!selectedLibraries.length">{{ t('ui.library.setup.none') }}</p>
        <section
          v-for="library in selectedLibraries"
          :key="library.id"
          class="game-library-setup__settings"
        >
          <h3>{{ library.name }}</h3>
          <template v-if="library.id !== 'lutris'">
            <label class="vs-checkbox">
              <input v-model="libraryOptions(library.id).sync_all_installed" type="checkbox" />
              <span>{{ t('ui.library.setup.all_installed') }}</span>
            </label>
            <template v-if="!libraryOptions(library.id).sync_all_installed">
              <label class="game-library-setup__number">
                <span>{{ t('ui.library.setup.recent_games') }}</span>
                <input
                  v-model.number="libraryOptions(library.id).recent_games"
                  class="vs-input"
                  type="number"
                  min="0"
                  step="1"
                  required
                />
              </label>
              <label class="game-library-setup__number">
                <span>{{ t('ui.library.setup.max_age') }}</span>
                <input
                  v-model.number="libraryOptions(library.id).recent_max_age_days"
                  class="vs-input"
                  type="number"
                  min="0"
                  step="1"
                  required
                />
              </label>
            </template>
          </template>
          <label class="vs-checkbox">
            <input
              v-model="libraryOptions(library.id).autosync_remove_uninstalled"
              type="checkbox"
            />
            <span>{{ t('ui.library.setup.remove_uninstalled') }}</span>
          </label>
          <label v-if="library.id === 'steam'" class="vs-checkbox">
            <input v-model="libraryOptions('steam').include_tools" type="checkbox" />
            <span>{{ t('ui.library.setup.steam_tools') }}</span>
          </label>
          <label v-if="library.id === 'lutris'" class="vs-checkbox">
            <input v-model="libraryOptions('lutris').include_steam" type="checkbox" />
            <span>{{ t('ui.library.setup.lutris_steam') }}</span>
          </label>
        </section>
      </fieldset>
      <InlineAlert v-if="error" tone="danger" :title="error" announce="assertive" />
      <InlineAlert v-if="notice" tone="success" :title="notice" announce="polite" />
      <footer>
        <AppButton
          v-if="step === 2"
          :label="t('ui.library.setup.back')"
          variant="tertiary"
          :disabled="busy"
          @click="step = 1"
        />
        <AppButton
          :label="t(notice ? 'ui.library.setup.done' : '_common.cancel')"
          :disabled="busy"
          @click="close"
        />
        <AppButton
          type="submit"
          variant="primary"
          :label="t(step === 1 ? 'ui.library.setup.next' : 'ui.library.setup.save')"
          :disabled="loading || !settingsLoaded"
          :busy="busy"
          :busy-label="t('ui.library.setup.saving')"
        />
      </footer>
    </form>
  </dialog>
</template>

<style scoped>
.game-library-setup {
  box-sizing: border-box;
  width: min(42rem, calc(100vw - var(--vs-space-32)));
  max-height: calc(100dvh - var(--vs-space-32));
  padding: var(--vs-space-24);
  margin: auto;
  overflow: auto;
  border-radius: var(--vs-radius-dialog);
  color: var(--vs-color-text-primary);
}
.game-library-setup::backdrop {
  background: rgb(0 0 0 / 60%);
}
.game-library-setup form,
.game-library-setup fieldset,
.game-library-setup__settings {
  display: grid;
  gap: var(--vs-space-16);
}
.game-library-setup fieldset {
  min-inline-size: 0;
  padding: 0;
  margin: 0;
  border: 0;
}
.game-library-setup h2,
.game-library-setup h3,
.game-library-setup p {
  margin: 0;
}
.game-library-setup h2 {
  font-size: var(--vs-type-size-panel);
  line-height: var(--vs-type-line-height-panel);
}
.game-library-setup header p {
  margin-top: var(--vs-space-4);
  color: var(--vs-color-text-secondary);
}
.game-library-setup__card,
.game-library-setup__settings {
  padding: var(--vs-space-16);
  border: var(--vs-border-width) solid var(--vs-color-border-strong);
  border-radius: var(--vs-radius-card);
}
.game-library-setup__card {
  display: flex;
  gap: var(--vs-space-12);
  cursor: pointer;
}
.game-library-setup__card--selected {
  border-color: var(--vs-color-accent-default);
  background: color-mix(in srgb, var(--vs-color-accent-default) 10%, transparent);
}
.game-library-setup__card input {
  flex: none;
  width: 18px;
  height: 18px;
  margin-top: 3px;
  accent-color: var(--vs-color-accent-default);
}
.game-library-setup__card strong {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--vs-space-8);
}
.game-library-setup__card span > span {
  display: block;
  margin-top: var(--vs-space-4);
}
.game-library-setup__detail {
  color: var(--vs-color-text-muted);
  font-size: var(--vs-type-size-helper);
}
.game-library-setup__number {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--vs-space-12);
}
.game-library-setup__number .vs-input {
  flex: none;
  width: 7rem;
}
.game-library-setup footer {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: var(--vs-space-8);
}
</style>
