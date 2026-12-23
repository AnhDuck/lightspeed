<script setup lang="ts">
// What is wrong with the PC and how to put it right. Asked once, when the start page opens:
// none of it changes while someone looks at it.
import { computed, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';

import { ApiError, apiGet, apiPost } from '@/api/client';
import { AppButton, InlineAlert } from '@/components/ui';
import { fetchApps, isPlayniteFullscreen, isPlayniteSynced } from '@/services/apps';
import { sanitizeCrashDumpStatus, type CrashDumpStatus } from '@/utils/crashDump';
import { fatalErrors } from '@/utils/fatalErrors';
import { formatBytes } from '@/utils/format';

interface PlayniteStatus {
  installed?: boolean;
  active?: boolean;
  legacy_plugin?: boolean;
  update_available?: boolean;
  installed_version?: string;
  packaged_version?: string;
}

const HIDE_VULKAN = 'vulkanHdrLayerBannerDismissed';

const props = defineProps<{ platform: string }>();
const { locale, t } = useI18n();

const fatal = ref<string[]>([]);
const crash = ref<CrashDumpStatus | null>(null);
const vulkanMissing = ref(false);
const snapshotOld = ref(false);
const playnite = ref<PlayniteStatus | null>(null);
const syncedGames = ref(0);
const playniteLauncher = ref(false);
const busy = ref<'crash' | 'vulkan' | ''>('');
const error = ref('');

const startupErrors = computed(() => t('index.startup_errors').replace(/<[^>]*>/g, ''));
const crashNotice = computed(() =>
  crash.value?.available && !crash.value.dismissed ? crash.value : null,
);
const crashText = computed(() => {
  const captured = new Date(crashNotice.value?.captured_at ?? '');
  if (Number.isNaN(captured.getTime())) return t('config.crash_dump_desc');
  const hours = Math.round((captured.getTime() - Date.now()) / 3_600_000);
  const words = new Intl.RelativeTimeFormat(locale.value || undefined, { numeric: 'auto' });
  return t('config.crash_dump_detected_relative', {
    time:
      Math.abs(hours) < 48
        ? words.format(hours, 'hour')
        : words.format(Math.round(hours / 24), 'day'),
  });
});
const crashDetails = computed(() =>
  [
    crashNotice.value?.filename,
    crashNotice.value?.size_bytes && formatBytes(crashNotice.value.size_bytes, locale.value),
  ]
    .filter(Boolean)
    .join(' · '),
);
const playniteLeftovers = computed(() => {
  const status = playnite.value;
  if (!status || status.active === true || status.installed !== false || status.legacy_plugin)
    return '';
  return [
    syncedGames.value ? t('playnite.auto_synced_apps', { count: syncedGames.value }) : '',
    playniteLauncher.value ? t('playnite.fullscreen_launcher_entry') : '',
  ]
    .filter(Boolean)
    .join(', ');
});

/** A check that gives no answer is no reason to warn. */
async function ask<T>(path: string): Promise<T | null> {
  return apiGet<T>(path).catch(() => null);
}

function vulkanHidden(): boolean {
  try {
    return localStorage.getItem(HIDE_VULKAN) === '1';
  } catch {
    return false;
  }
}

async function loadCrash(): Promise<void> {
  crash.value = sanitizeCrashDumpStatus(await ask<CrashDumpStatus>('/api/health/crashdump'));
}

async function loadVulkan(): Promise<void> {
  if (vulkanHidden()) return;
  const layer = await ask<{ enabled?: boolean; installed?: boolean }>(
    '/api/health/vulkan-hdr-layer',
  );
  vulkanMissing.value = layer?.enabled !== false && layer?.installed === false;
}

async function loadSnapshot(): Promise<void> {
  const golden = await ask<{
    exists?: boolean;
    needs_layout_upgrade?: boolean;
    out_of_date?: boolean;
  }>('/api/display/golden_status');
  snapshotOld.value = Boolean(
    golden?.exists && (golden.needs_layout_upgrade || golden.out_of_date),
  );
}

async function loadPlaynite(): Promise<void> {
  const [status, apps] = await Promise.all([
    ask<PlayniteStatus>('/api/playnite/status'),
    fetchApps().catch(() => []),
  ]);
  syncedGames.value = apps.filter(
    (app) => app['playnite-managed'] === 'auto' && isPlayniteSynced(app),
  ).length;
  playniteLauncher.value = apps.some(isPlayniteFullscreen);
  playnite.value = status;
}

async function loadLog(): Promise<void> {
  const log = await ask<unknown>('/api/logs');
  fatal.value = typeof log === 'string' ? fatalErrors(log) : [];
}

async function act(what: 'crash' | 'vulkan', work: () => Promise<void>, failed: string) {
  busy.value = what;
  error.value = '';
  try {
    await work();
  } catch (cause) {
    const said = cause instanceof ApiError ? '' : cause instanceof Error ? cause.message : '';
    error.value = said || t(failed);
  } finally {
    busy.value = '';
  }
}

const dismissCrash = () =>
  act(
    'crash',
    async () => {
      const { captured_at, filename } = crash.value ?? {};
      const result = await apiPost<{ status?: boolean; error?: string }>(
        '/api/health/crashdump/dismiss',
        { captured_at: captured_at ?? '', filename: filename ?? '' },
      );
      if (result.status === false) throw new Error(result.error);
      await loadCrash();
    },
    'config.crash_dump_dismiss_error',
  );

const installVulkan = () =>
  act(
    'vulkan',
    async () => {
      await apiPost('/api/health/vulkan-hdr-layer/register');
      await loadVulkan();
      if (vulkanMissing.value) throw new Error(t('vulkan_hdr.install_error'));
    },
    'vulkan_hdr.install_error',
  );

function hideVulkan(): void {
  vulkanMissing.value = false;
  try {
    localStorage.setItem(HIDE_VULKAN, '1');
  } catch {
    // Without storage it comes back with the next visit.
  }
}

watch(
  () => props.platform.toLowerCase(),
  (platform) => {
    if (!platform.startsWith('win')) return;
    void loadCrash();
    void loadVulkan();
    void loadSnapshot();
    void loadPlaynite();
  },
  { immediate: true },
);
void loadLog();
</script>

<template>
  <InlineAlert v-if="error" tone="danger" :title="error" announce="assertive" />
  <InlineAlert v-if="fatal.length" tone="danger" :title="startupErrors">
    <ul class="host-notices__list">
      <li v-for="(line, index) in fatal" :key="index">{{ line }}</li>
    </ul>
    <template #actions>
      <RouterLink to="/logs">{{ t('ui.overview.actions.openLogs') }}</RouterLink>
    </template>
  </InlineAlert>
  <InlineAlert v-if="crashNotice" tone="danger" :title="t('config.crash_dump_title')">
    {{ crashText }}
    <span class="host-notices__detail">{{ crashDetails }}</span>
    <template #actions>
      <RouterLink to="/maintenance#support-title">{{ t('config.crash_dump_export') }}</RouterLink>
      <AppButton
        :label="t('config.crash_dump_dismiss')"
        size="compact"
        :busy="busy === 'crash'"
        @click="dismissCrash"
      />
    </template>
  </InlineAlert>
  <InlineAlert v-if="vulkanMissing" tone="warning" :title="t('vulkan_hdr.not_installed_title')">
    {{ t('vulkan_hdr.not_installed_desc') }}
    <template #actions>
      <AppButton
        :label="t('vulkan_hdr.install')"
        size="compact"
        :busy="busy === 'vulkan'"
        @click="installVulkan"
      />
      <AppButton
        :label="t('vulkan_hdr.dismiss')"
        variant="tertiary"
        size="compact"
        @click="hideVulkan"
      />
    </template>
  </InlineAlert>
  <InlineAlert
    v-if="snapshotOld"
    tone="warning"
    :title="t('config.golden_snapshot_outdated_title')"
  >
    {{ t('config.golden_snapshot_outdated_desc') }}
    <template #actions>
      <RouterLink to="/settings?category=display#setting-dd_always_restore_from_golden">{{
        t('config.golden_snapshot_outdated_action')
      }}</RouterLink>
    </template>
  </InlineAlert>
  <InlineAlert
    v-if="playnite?.update_available"
    tone="warning"
    :title="t('playnite.extension_update_available')"
  >
    {{ playnite.installed_version || t('_common.unknown') }} →
    {{ playnite.packaged_version || t('_common.unknown') }}
    <template #actions>
      <RouterLink to="/integrations#integration-playnite">{{
        t('playnite.update_extension')
      }}</RouterLink>
    </template>
  </InlineAlert>
  <InlineAlert v-if="playniteLeftovers" tone="warning" :title="t('playnite.extension_missing')">
    {{ t('playnite.missing_plugin_message', { details: playniteLeftovers }) }}
    <template #actions>
      <RouterLink to="/integrations#integration-playnite">{{
        t('playnite.resolve_issue')
      }}</RouterLink>
      <RouterLink to="/library">{{ t('playnite.purge_games') }}</RouterLink>
    </template>
  </InlineAlert>
</template>

<style scoped>
.host-notices__list {
  padding-inline-start: var(--vs-space-20);
  margin: 0;
  overflow-wrap: anywhere;
}
.host-notices__detail {
  display: block;
  color: var(--vs-color-text-muted);
  overflow-wrap: anywhere;
}
</style>
