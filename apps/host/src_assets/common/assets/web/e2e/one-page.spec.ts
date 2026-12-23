// What came over from the settings page that LightSpeed had until 2026-12-23, and the way in: the first start,
// signing in, a session that ends, a PC program that stops answering, and the old addresses.
import { expect, localRoute, test, type Page } from './fixtures';

type Answer = unknown | ((request: { method: string; body: any; url: URL }) => unknown);
/** An answer that is not a plain 200. */
class Refusal {
  constructor(
    readonly status: number,
    readonly json: unknown = {},
  ) {}
}

const signedIn = { authenticated: true, login_required: false, credentials_configured: true };

async function host(page: Page, answers: Record<string, Answer> = {}) {
  const calls: { method: string; path: string; body: any }[] = [];
  const all: Record<string, Answer> = {
    '/api/auth/status': signedIn,
    '/api/configLocale': { locale: 'en' },
    '/api/csrf-token': { csrf_token: 'made-up' },
    '/api/metadata': { platform: 'windows', version: '1.0.0', windows_build_number: 26100 },
    '/api/session/status': { activeSessions: 0, appRunning: false },
    '/api/config': { status: true },
    '/api/apps': { apps: [] },
    '/api/logs': '',
    '/api/display-devices': [],
    ...answers,
  };
  await localRoute(page, '**/api/**', async (route) => {
    const request = route.request();
    const url = new URL(request.url());
    const call = { method: request.method(), path: url.pathname, body: request.postDataJSON() };
    calls.push(call);
    const answer = all[url.pathname] ?? { status: true };
    const body = typeof answer === 'function' ? answer({ ...call, url }) : answer;
    if (body instanceof Refusal) return route.fulfill({ status: body.status, json: body.json });
    if (typeof body === 'string') return route.fulfill({ contentType: 'text/plain', body });
    return route.fulfill({ json: body });
  });
  return {
    calls,
    all,
    sent: (path: string) =>
      calls.filter((call) => call.path === path && call.method !== 'GET').map((call) => call.body),
  };
}

const OLD_ADDRESSES: Record<string, Record<string, string>> = {
  'of the second page': {
    '/v2': '/',
    '/v2/': '/',
    '/v2/library': '/library',
    '/v2/settings?category=display': '/settings?category=display',
    '/v2/pin': '/pair',
  },
  'of the first page': {
    '/pin': '/pair',
    '/config': '/settings',
    '/apps': '/library',
    '/applications': '/library',
    '/clients': '/devices',
    '/clients?sec=tokens': '/api-tokens',
    '/password': '/maintenance#credentials-title',
    '/troubleshooting': '/maintenance',
    '/troubleshooting#logs': '/logs',
    '/settings?sec=av&jump=dd_snapshot_restore_hotkey':
      '/settings#setting-dd_snapshot_restore_hotkey',
    '/webrtc': '/',
    '/welcome': '/',
    '/login': '/',
  },
};
// One window for all of them: opening a new one each time took longer than the test.
for (const [name, addresses] of Object.entries(OLD_ADDRESSES)) {
  test(`old addresses ${name} lead to their new place`, async ({ page }) => {
    test.slow();
    await host(page);
    for (const [from, to] of Object.entries(addresses))
      await test.step(`${from} leads to ${to}`, async () => {
        await page.goto('about:blank');
        await page.goto(from);
        await expect(page.locator('main h1')).toBeVisible();
        await expect(page).toHaveURL(to);
      });
  });
}

test('no address leads to another website', async ({ page, baseURL }) => {
  await host(page);
  for (const from of ['/v2//evil.example/x', '/v2/%5Cevil.example/x', '/v2/https://evil.example/x'])
    await test.step(from, async () => {
      await page.goto('about:blank');
      await page.goto(from);
      await expect(page.getByText('Page not found')).toBeVisible();
      expect(new URL(page.url()).origin).toBe(new URL(baseURL!).origin);
    });
});

test('an old link to one setting opens its page and shows it', async ({ page }) => {
  await host(page);
  await page.goto('/settings?sec=av&jump=dd_snapshot_restore_hotkey');
  await expect(page.locator('#setting-dd_snapshot_restore_hotkey')).toBeInViewport();
});

test('the first start asks for a password, twice, and goes on without a second login', async ({
  page,
}) => {
  let status: unknown = { authenticated: false, login_required: true, credentials_configured: false };
  const { sent } = await host(page, {
    '/api/auth/status': () => status,
    '/api/password': () => {
      status = { authenticated: false, login_required: true, credentials_configured: true };
      return { status: true };
    },
    '/api/auth/login': () => {
      status = signedIn;
      return { status: true };
    },
  });
  // Whatever address someone opens, the password comes first.
  await page.goto('/pin');
  await expect(page.getByRole('heading', { name: 'Create First User' })).toBeVisible();
  await expect(page.locator('.app-shell')).toHaveCount(0);
  await page.getByLabel('Username').fill('someone');
  await page.getByLabel('Password', { exact: true }).fill('first password');
  await page.getByLabel('Confirm password').fill('another');
  await page.locator('.auth-submit').click();
  await expect(page.getByRole('alert')).toBeVisible();
  expect(sent('/api/password')).toEqual([]);
  await page.getByLabel('Confirm password').fill('first password');
  await page.locator('.auth-submit').click();
  await expect(page.locator('.app-shell')).toBeVisible();
  await expect(page).toHaveURL('/pair');
  expect(sent('/api/password')).toEqual([
    {
      currentUsername: '',
      currentPassword: '',
      newUsername: 'someone',
      newPassword: 'first password',
      confirmNewPassword: 'first password',
    },
  ]);
  expect(sent('/api/auth/login')).toEqual([
    { username: 'someone', password: 'first password', remember_me: false },
  ]);
});

test('signing in says what the PC program said, and stays signed in only when asked', async ({
  page,
}) => {
  let status: unknown = { authenticated: false, login_required: true, credentials_configured: true };
  let tries = 0;
  const { sent } = await host(page, {
    '/api/auth/status': () => status,
    '/api/auth/refresh': new Refusal(401),
    '/api/auth/login': () => {
      tries += 1;
      if (tries === 1) return new Refusal(429, { status: false, error: 'Too many login attempts' });
      status = signedIn;
      return { status: true };
    },
  });
  await page.goto('/');
  const stay = page.getByRole('checkbox');
  await expect(stay).not.toBeChecked();
  await page.getByLabel('Username').fill('someone');
  await page.getByLabel('Password', { exact: true }).fill('wrong');
  await page.locator('.auth-submit').click();
  await expect(page.getByRole('alert')).toHaveText('Too many login attempts');
  await stay.check();
  await page.locator('.auth-submit').click();
  await expect(page.locator('.app-shell')).toBeVisible();
  expect(sent('/api/auth/login').map((body) => body.remember_me)).toEqual([false, true]);
});

test('a session that can be renewed is renewed without a word', async ({ page }) => {
  let over = true;
  const { calls } = await host(page, {
    '/api/config': () => (over ? new Refusal(401) : { status: true, sunshine_name: 'Made-up PC' }),
    '/api/auth/refresh': () => {
      over = false;
      return { status: true };
    },
  });
  await page.goto('/settings?category=host');
  await expect(page.locator('#setting-sunshine_name')).toHaveValue('Made-up PC');
  await expect(page.locator('.auth-page')).toHaveCount(0);
  expect(calls.filter((call) => call.path === '/api/auth/refresh')).toHaveLength(1);
});

test('a session that is over asks for the password and keeps what was not saved', async ({ page }) => {
  let over = false;
  const { sent } = await host(page, {
    '/api/config': ({ method }: { method: string }) =>
      over && method === 'PATCH' ? new Refusal(401) : { status: true, sunshine_name: 'Made-up PC' },
    '/api/auth/refresh': new Refusal(401),
    '/api/auth/status': () => (over ? { ...signedIn, authenticated: false, login_required: true } : signedIn),
    '/api/auth/login': () => {
      over = false;
      return { status: true };
    },
  });
  await page.goto('/settings?category=host');
  await page.locator('#setting-sunshine_name').fill('Another name');
  over = true;
  await page.getByRole('button', { name: 'Save changes', exact: true }).click();
  await expect(page.locator('.auth-page')).toBeVisible();
  await expect(page.locator('.app-shell')).toBeHidden();
  await page.getByLabel('Username').fill('someone');
  await page.getByLabel('Password', { exact: true }).fill('password');
  await page.locator('.auth-submit').click();
  await expect(page.locator('#setting-sunshine_name')).toHaveValue('Another name');
  await page.getByRole('button', { name: 'Save changes', exact: true }).click();
  await expect.poll(() => sent('/api/config').length).toBe(2);
});

test('says so when the PC program stops answering, and comes back by itself', async ({ page }) => {
  await page.clock.install();
  await host(page);
  await page.goto('/pair');
  await expect(page.locator('main h1')).toBeVisible();
  let gone = true;
  await localRoute(page, '**/api/configLocale', (route) =>
    gone ? route.abort() : route.fulfill({ json: { locale: 'en' } }),
  );
  await page.clock.runFor(17_000);
  const offline = page.locator('.offline-screen');
  await expect(offline).toContainText('Lost Connection to LightSpeed');
  gone = false;
  await page.clock.runFor(3_000);
  await expect(offline).toHaveCount(0);
  await expect(page.locator('main h1')).toBeVisible();
});

test('the start page shows what is wrong with the PC and helps with it', async ({ page }) => {
  let installed = false;
  let dismissed = false;
  const { sent } = await host(page, {
    '/api/logs': [
      '[2026-01-02 03:04:05.678]: Info: fine',
      '[2026-01-02 03:04:05.679]: Fatal: Made-up error',
    ].join('\n'),
    '/api/health/crashdump': () => ({
      available: true,
      dismissed,
      filename: 'made-up.dmp',
      captured_at: new Date(Date.now() - 3 * 3_600_000).toISOString(),
      size_bytes: 20 * 1024 * 1024,
    }),
    '/api/health/crashdump/dismiss': () => {
      dismissed = true;
      return { status: true };
    },
    '/api/health/vulkan-hdr-layer': () => ({ enabled: true, installed }),
    '/api/health/vulkan-hdr-layer/register': () => {
      installed = true;
      return { status: true };
    },
    '/api/display/golden_status': { exists: true, out_of_date: true },
    '/api/playnite/status': {
      installed: false,
      active: false,
      update_available: true,
      installed_version: '1.0',
      packaged_version: '1.1',
    },
    '/api/apps': {
      apps: [{ name: 'Made-up game', uuid: 'a', 'playnite-id': 'g', 'playnite-managed': 'auto' }],
    },
  });
  await page.goto('/');
  const notices = page.locator('.overview-notices');
  await expect(notices).toContainText('LightSpeed detected these errors during startup.');
  await expect(notices).toContainText('Made-up error');
  await expect(notices).not.toContainText('<b>');
  await expect(notices).toContainText('Crash detected 3 hours ago.');
  await expect(notices).toContainText('Display snapshot may be out of date');
  await expect(notices).toContainText('Playnite Extension missing');
  await expect(notices).toContainText('1 auto-synced app(s)');
  await expect(notices).toContainText('1.0 → 1.1');
  await notices.getByRole('button', { name: 'Install', exact: true }).click();
  await expect(notices).not.toContainText('Vulkan HDR layer');
  await notices.getByRole('button', { name: 'Dismiss', exact: true }).click();
  await expect(notices).not.toContainText('Crash detected');
  expect(sent('/api/health/crashdump/dismiss')[0].filename).toBe('made-up.dmp');
  await expect(page.getByRole('link', { name: 'License' })).toBeVisible();
});

test('a healthy PC gets no warnings on the start page', async ({ page }) => {
  await host(page, {
    '/api/health/crashdump': { available: false },
    '/api/health/vulkan-hdr-layer': { enabled: true, installed: true },
    '/api/display/golden_status': { exists: true, out_of_date: false },
    '/api/playnite/status': { installed: true, active: true, update_available: false },
  });
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Host performance', exact: true })).toBeVisible();
  await page.waitForLoadState('networkidle');
  await expect(page.locator('.overview-notices .vs-inline-alert')).toHaveCount(0);
});

test('tries an API token without the login of this page', async ({ page, context, baseURL }) => {
  await context.addCookies([{ name: 'session', value: 'made-up', url: baseURL! }]);
  await host(page, {
    '/api/token/routes': {
      routes: [
        { path: '/api/apps', methods: ['GET', 'POST'] },
        { path: '/api/restart', methods: ['POST'] },
      ],
    },
    '/api/tokens': { tokens: [] },
  });
  await page.goto('/api-tokens');
  const tester = page.locator('.token-tester');
  await expect(tester.getByRole('option', { name: '/api/restart' })).toHaveCount(0);
  await tester.locator('#token-tester-path').selectOption('/api/apps');
  await tester.locator('#token-tester-query').fill('?limit=1');
  await tester.locator('#token-tester-token').fill('made-up-token');
  const asked = page.waitForRequest((request) => request.url().endsWith('/api/apps?limit=1'));
  await tester.getByRole('button', { name: 'Test Token' }).click();
  const headers = await (await asked).allHeaders();
  expect(headers.authorization).toBe('Bearer made-up-token');
  expect(headers.cookie).toBeUndefined();
  await expect(tester.getByRole('status')).toContainText('200');
  await expect(tester.locator('pre')).toContainText('"apps": []');
});

for (const from of ['library', 'editor'] as const) {
  test(`a game that Playnite put here stays away after deleting it in the ${from}`, async ({
    page,
  }) => {
    const uuid = '11111111-1111-4111-8111-111111111111';
    const { calls, sent } = await host(page, {
      '/api/config': { status: true, playnite_exclude_games: '[{"id":"old","name":"Old"}]' },
      '/api/apps': {
        apps: [{ name: 'Made-up game', uuid, 'playnite-id': 'g', 'playnite-managed': 'auto' }],
      },
    });
    if (from === 'library') {
      await page.goto('/library');
      await page.getByText('Made-up game', { exact: true }).first().click({ button: 'right' });
      await page.getByRole('menuitem', { name: /delete|remove/i }).click();
    } else {
      await page.goto(`/library/${uuid}`);
      await page.getByRole('button', { name: /delete/i }).first().click();
    }
    const dialog = page.getByRole('dialog');
    await expect(dialog).toContainText('Excluded Games list');
    await dialog.getByRole('button', { name: /delete|remove/i }).click();
    await expect.poll(() => calls.some((call) => call.method === 'DELETE')).toBe(true);
    expect(sent('/api/config')).toEqual([
      {
        playnite_exclude_games: [
          { id: 'old', name: 'Old' },
          { id: 'g', name: 'Made-up game' },
        ],
      },
    ]);
    await expect.poll(() => sent('/api/playnite/force_sync').length).toBe(1);
  });
}

for (const flag of [true, false]) {
  test(`saving an app keeps playnite-fullscreen=${flag}, and a new app never gets it`, async ({
    page,
  }) => {
    const uuid = 'f6169d78-43c2-454f-aa42-96ab580dcf97';
    const { sent } = await host(page, {
      '/api/apps': {
        apps: [{ name: 'Playnite (Fullscreen)', uuid, 'playnite-fullscreen': flag, 'wait-all': true }],
      },
    });
    const save = page.getByRole('button', { name: 'Save application', exact: true }).last();
    await page.goto(`/library/${uuid}`);
    await page.locator('#app-name').fill('Playnite');
    await save.click();
    await expect.poll(() => sent('/api/apps').length).toBe(1);
    expect(sent('/api/apps')[0]).toMatchObject({ uuid, 'playnite-fullscreen': flag });
    await page.getByRole('button', { name: 'Add application', exact: true }).first().click();
    await expect(page).toHaveURL('/library/new');
    await page.locator('#app-name').fill('Something else');
    await page.locator('#app-name').blur();
    await save.click();
    await expect.poll(() => sent('/api/apps').length).toBe(2);
    expect(sent('/api/apps')[1]).not.toHaveProperty('playnite-fullscreen');
  });
}

test('an app that runs without a stream can be closed by force', async ({ page }) => {
  let running = true;
  const { sent } = await host(page, {
    '/api/session/status': () => ({ activeSessions: 0, appRunning: running, appName: 'Made-up game' }),
    '/api/rtsp/sessions': { sessions: [] },
    '/api/history/sessions': { sessions: [] },
    '/api/apps/close': () => {
      running = false;
      return { status: true };
    },
  });
  await page.goto('/stats');
  await expect(page.getByText(/Made-up game/)).toBeVisible();
  await page.getByRole('button', { name: 'Force Close', exact: true }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Force Close', exact: true }).click();
  await expect.poll(() => sent('/api/apps/close').length).toBe(1);
  await expect(page.getByRole('button', { name: 'Force Close', exact: true })).toHaveCount(0);
});

test('Settings warns about choices that surprise people', async ({ page }) => {
  await host(page, {
    '/api/metadata': { platform: 'windows', version: '1.0.0', windows_build_number: 19045 },
    '/api/config': {
      status: true,
      dd_configuration_option: 'ensure_active',
      virtual_display_mode: 'shared',
    },
  });
  await page.goto('/settings?category=display');
  await expect(page.getByText('Windows 10 is not supported')).toBeVisible();
  await expect(page.locator('#setting-dd_configuration_option-warning')).toContainText('lock screen');
  await page.locator('#setting-dd_configuration_option').selectOption('verify_only');
  await expect(page.locator('#setting-dd_configuration_option-warning')).toHaveCount(0);
  await page.goto('/settings?category=pacing');
  await page.getByText('SyncLimiter modes overview').click();
  await expect(page.locator('.sync-comparison')).toContainText('Lowest latency when applied');
});

test('displays are left out of saved layouts by choosing them', async ({ page }) => {
  const { sent } = await host(page, {
    '/api/config': { status: true, dd_snapshot_exclude_devices: ['unplugged'] },
    '/api/display-devices': [
      { device_id: '{one}', friendly_name: 'First' },
      { device_id: '{two}', friendly_name: 'Second' },
    ],
  });
  await page.goto('/settings#setting-dd_snapshot_exclude_devices');
  const list = page.locator('#setting-dd_snapshot_exclude_devices');
  await expect(list.getByRole('checkbox', { name: 'unplugged' })).toBeChecked();
  await list.getByRole('checkbox', { name: /First/ }).check();
  await expect(list).not.toContainText('Keep at least one display unexcluded.');
  await list.getByRole('checkbox', { name: /Second/ }).check();
  await expect(list).toContainText('Keep at least one display unexcluded.');
  await list.getByRole('checkbox', { name: /Second/ }).uncheck();
  await page.getByRole('button', { name: 'Save changes', exact: true }).click();
  await expect.poll(() => sent('/api/config').length).toBe(1);
  expect(sent('/api/config')[0]).toEqual({ dd_snapshot_exclude_devices: ['unplugged', '{one}'] });
});

for (const platform of ['linux', 'windows']) {
  test(`resolution overrides are added, changed and removed on ${platform}`, async ({ page }) => {
    const { sent } = await host(page, {
      '/api/metadata': { platform, version: '1.0.0', windows_build_number: 26100 },
      '/api/config': { status: true, dd_configuration_option: 'disabled' },
    });
    await page.goto('/settings#setting-dd_mode_remapping');
    const editor = page.locator('.display-overrides').first();
    await expect(editor).toContainText('do nothing while display preparation is off');
    await editor.getByRole('button', { name: 'Turn on display preparation' }).click();
    await expect(editor).not.toContainText('do nothing while display preparation is off');
    await expect(page.locator('#setting-dd_configuration_option')).toHaveValue('verify_only');
    await editor.getByRole('button', { name: 'Add resolution override' }).first().click();
    await editor.getByLabel('When the client requests', { exact: true }).fill('1920x1080');
    await editor.getByLabel('Use this on the streaming display').fill('3840x2160');
    await editor.getByText('Also match or change the frame rate').click();
    await editor.getByLabel('Use this refresh rate on the host').fill('120');
    await page.getByRole('button', { name: 'Save changes', exact: true }).click();
    await expect.poll(() => sent('/api/config').length).toBe(1);
    expect(sent('/api/config')[0].dd_mode_remapping.mixed).toEqual([
      {
        requested_resolution: '1920x1080',
        requested_fps: '',
        final_resolution: '3840x2160',
        final_refresh_rate: '120',
      },
    ]);
    await editor.getByRole('button', { name: /Remove/ }).click();
    await page.getByRole('button', { name: 'Save changes', exact: true }).click();
    await expect.poll(() => sent('/api/config').length).toBe(2);
    expect(sent('/api/config')[1].dd_mode_remapping.mixed).toEqual([]);
  });
}

test('with a fixed refresh rate an override is about the resolution only', async ({ page }) => {
  const { sent } = await host(page, {
    '/api/config': {
      status: true,
      dd_configuration_option: 'verify_only',
      dd_resolution_option: 'auto',
      dd_refresh_rate_option: 'manual',
      dd_manual_refresh_rate: '60',
    },
  });
  await page.goto('/settings#setting-dd_mode_remapping');
  const editor = page.locator('.display-overrides').first();
  await editor.getByRole('button', { name: 'Add resolution override' }).first().click();
  await expect(editor.locator('input')).toHaveCount(2);
  await editor.getByLabel('When the client requests', { exact: true }).fill('2560x1440');
  await editor.getByLabel('Use this on the streaming display').fill('3840x2160');
  await page.getByRole('button', { name: 'Save changes', exact: true }).click();
  await expect.poll(() => sent('/api/config').length).toBe(1);
  const saved = sent('/api/config')[0].dd_mode_remapping;
  expect(saved.mixed).toEqual([]);
  expect(saved.resolution_only[0]).toMatchObject({
    requested_resolution: '2560x1440',
    final_resolution: '3840x2160',
  });
});
