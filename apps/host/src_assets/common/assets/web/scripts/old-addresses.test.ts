import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import test from 'node:test';

import { fatalErrors } from '../utils/fatalErrors.ts';
import { movedTo } from '../utils/oldAddresses.ts';

const go = (address: string) => {
  const url = new URL(address, 'https://pc.example');
  return movedTo(url.pathname, Object.fromEntries(url.searchParams), url.hash);
};

test('every address of the former page leads to the matching one', () => {
  for (const [from, to] of Object.entries({
    '/applications': '/library',
    '/apps': '/library',
    '/changelog': '/maintenance#releases',
    '/clients': '/devices',
    '/clients?sec=tokens': '/api-tokens',
    '/config': '/settings',
    '/password': '/maintenance#credentials-title',
    '/pin': '/pair',
    '/troubleshooting': '/maintenance',
    '/troubleshooting#logs': '/logs',
    '/webrtc': '/',
    '/welcome': '/',
    '/login': '/',
    '/settings?sec=av&jump=dd_resolution_option': '/settings#setting-dd_resolution_option',
    '/v2': '/',
    '/v2/': '/',
    '/v2/pair': '/pair',
    '/v2/settings?category=display': '/settings',
    '/v2/pin': '/pair',
  }))
    assert.equal(go(from), to, from);
});

test('the addresses of this page stay as they are', () => {
  const router = readFileSync(new URL('../router.ts', import.meta.url), 'utf8');
  const paths = [...router.matchAll(/path: '(\/[\w/-]*)'/g)].map((match) => match[1]!);
  assert.ok(paths.length > 8);
  for (const path of paths) assert.equal(go(path), null, path);
});

test('an address never leads to another site', () => {
  for (const path of [
    '/v2//evil.example',
    '/v2///evil.example/x',
    '/v2/\\evil.example',
    '/v2/\\/evil.example',
    '/v2/https://evil.example',
    '/v2/v2//evil.example',
  ]) {
    const to = movedTo(path, {}, '') ?? path;
    assert.equal(new URL(to, 'https://pc.example').origin, 'https://pc.example', `${path} → ${to}`);
  }
});

test('finds what the PC program could not get past in its log', () => {
  const log = [
    '[2026-01-02 03:04:05.678]: Info: fine',
    '[2026-01-02 03:04:05.679]: Fatal: No encoder',
    'second line',
    '[2026-01-02 03:04:05.680]: Error: Fatal: only quoted',
  ].join('\n');
  assert.deepEqual(fatalErrors(log), ['No encoder\nsecond line']);
  assert.deepEqual(fatalErrors(''), []);
});
