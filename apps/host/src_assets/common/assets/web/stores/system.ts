import { computed, ref } from 'vue';
import { defineStore } from 'pinia';

import { apiGet, apiPost, ApiError, refreshSession, signedIn, whenSignedOut } from '@/api/client';
import { connectionFailed } from '@/composables/useConnection';
import { hostReadiness, type ReadinessMetadata } from '@/utils/hostReadiness';
import type { SessionStatus } from '@/types/sessions';

export interface AuthStatus {
  authenticated: boolean;
  credentials_configured: boolean;
  login_required: boolean;
}

export interface HostMetadata extends ReadinessMetadata {
  gpus?: Array<{
    description?: string;
    pnp_id?: string;
    vendor_id?: number | string;
    dedicated_video_memory?: number | string;
  }>;
  prerelease?: string;
  rtx_hdr_supported?: boolean;
  windows_build_number?: number;
  windows_major_version?: number;
  platform?: string;
  architecture?: string;
  status?: boolean;
  version?: string;
  commit?: string;
  branch?: string;
  release_date?: string;
  [key: string]: unknown;
}

export type ThemePreference = 'auto' | 'dark' | 'light';

const defaultAuth: AuthStatus = {
  authenticated: false,
  credentials_configured: true,
  login_required: true,
};

function storedBoolean(key: string, fallback: boolean): boolean {
  const value = localStorage.getItem(key);
  return value === null ? fallback : value === 'true';
}

function readThemePreference(): ThemePreference {
  // The second is where the settings page before 2026-12-23 kept it.
  const value = localStorage.getItem('vibepollo.theme') ?? localStorage.getItem('theme');
  return value === 'dark' || value === 'light' || value === 'auto' ? value : 'auto';
}

export const useSystemStore = defineStore('system', () => {
  const booting = ref(true);
  const auth = ref<AuthStatus>({ ...defaultAuth });
  const metadata = ref<HostMetadata | null>(null);
  const session = ref<SessionStatus | null>(null);
  const loadingHost = ref(false);
  const error = ref('');
  const navCollapsed = ref(storedBoolean('vibepollo.nav-collapsed', false));
  const mobileNavOpen = ref(false);
  const theme = ref<ThemePreference>(readThemePreference());
  const lastUpdatedAt = ref<number | null>(null);

  const needsSetup = computed(() => !auth.value.credentials_configured);
  const needsLogin = computed(() => auth.value.credentials_configured && auth.value.login_required);
  /** The session ended by itself: the page stays as it is behind the login, with what was not saved yet. */
  const sessionExpired = ref(false);
  const isStreaming = computed(() =>
    Boolean(session.value?.appRunning || (session.value?.activeSessions ?? 0) > 0),
  );
  const restartRequired = ref(false);
  const health = computed(() =>
    hostReadiness(metadata.value, isStreaming.value, Boolean(error.value)),
  );

  function applyTheme(): void {
    const resolved =
      theme.value === 'auto'
        ? window.matchMedia('(prefers-color-scheme: light)').matches
          ? 'light'
          : 'dark'
        : theme.value;
    document.documentElement.dataset.theme = resolved;
    const themeMeta = document.querySelector<HTMLMetaElement>('meta[name="theme-color"]');
    themeMeta?.setAttribute(
      'content',
      getComputedStyle(document.documentElement).getPropertyValue('--vs-color-bg-canvas').trim(),
    );
  }

  function setTheme(value: ThemePreference): void {
    theme.value = value;
    localStorage.setItem('vibepollo.theme', value);
    applyTheme();
  }

  function toggleNav(): void {
    navCollapsed.value = !navCollapsed.value;
    localStorage.setItem('vibepollo.nav-collapsed', String(navCollapsed.value));
  }

  async function fetchAuthStatus(): Promise<AuthStatus> {
    const result = await apiGet<AuthStatus>('/api/auth/status');
    auth.value = result;
    return result;
  }

  let runningRefresh: Promise<void> | null = null;

  /** Who asks while one is running waits for that one, so the host's details are there afterwards. */
  function refreshHost(): Promise<void> {
    if (needsLogin.value || needsSetup.value) return Promise.resolve();
    runningRefresh ??= loadHost().finally(() => {
      runningRefresh = null;
    });
    return runningRefresh;
  }

  async function loadHost(): Promise<void> {
    loadingHost.value = true;
    try {
      const [metadataResult, sessionResult] = await Promise.allSettled([
        apiGet<HostMetadata>('/api/metadata', { signal: AbortSignal.timeout(5000) }),
        apiGet<SessionStatus>('/api/session/status', { signal: AbortSignal.timeout(5000) }),
      ]);
      if (metadataResult.status === 'fulfilled') metadata.value = metadataResult.value;
      if (sessionResult.status === 'fulfilled') session.value = sessionResult.value;

      const failure = [metadataResult, sessionResult].find(
        (result): result is PromiseRejectedResult => result.status === 'rejected',
      );
      error.value = failure ? 'ui.system.host_status_unavailable' : '';
      lastUpdatedAt.value = Date.now();
    } finally {
      loadingHost.value = false;
    }
  }

  async function initialize(): Promise<void> {
    booting.value = true;
    error.value = '';
    applyTheme();
    try {
      await fetchAuthStatus();
      if (needsLogin.value && (await refreshSession())) await fetchAuthStatus();
      // Display capability discovery can wait on the driver during pause or
      // topology changes. Authentication is sufficient to open the UI.
      void refreshHost();
    } catch (cause) {
      error.value = 'ui.system.unreachable';
      if (!(cause instanceof ApiError)) connectionFailed();
    } finally {
      booting.value = false;
    }
  }

  async function login(username: string, password: string, rememberMe: boolean): Promise<void> {
    await apiPost('/api/auth/login', {
      password,
      remember_me: rememberMe,
      username,
    });
    signedIn(true);
    await fetchAuthStatus();
    sessionExpired.value = false;
    void refreshHost();
  }

  async function createCredentials(
    username: string,
    password: string,
    confirmPassword: string,
  ): Promise<void> {
    await apiPost('/api/password', {
      confirmNewPassword: confirmPassword,
      currentPassword: '',
      currentUsername: '',
      newPassword: password,
      newUsername: username,
    });
    signedIn(true);
    await fetchAuthStatus();
  }

  async function logout(): Promise<void> {
    try {
      await apiPost('/api/auth/logout');
    } finally {
      signedIn(false);
      sessionExpired.value = false;
      metadata.value = null;
      session.value = null;
      await fetchAuthStatus();
    }
  }

  whenSignedOut(() => {
    sessionExpired.value = true;
    auth.value = { ...auth.value, authenticated: false, login_required: true };
    // Perhaps they signed in again in another tab, or somebody removed the password
    void fetchAuthStatus()
      .then(() => {
        if (needsLogin.value || needsSetup.value) return;
        signedIn(true);
        sessionExpired.value = false;
      })
      .catch(() => {});
  });

  const media = window.matchMedia('(prefers-color-scheme: light)');
  media.addEventListener('change', () => {
    if (theme.value === 'auto') applyTheme();
  });

  return {
    applyTheme,
    auth,
    booting,
    createCredentials,
    error,
    fetchAuthStatus,
    health,
    initialize,
    isStreaming,
    lastUpdatedAt,
    loadingHost,
    login,
    logout,
    metadata,
    mobileNavOpen,
    navCollapsed,
    needsLogin,
    needsSetup,
    refreshHost,
    restartRequired,
    session,
    sessionExpired,
    setTheme,
    theme,
    toggleNav,
  };
});
