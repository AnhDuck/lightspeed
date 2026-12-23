// Until 2026-12-23 there were two settings pages: an old one at / and this one under /v2/. Bookmarks, installed shortcuts and
// links elsewhere still have those addresses. The answer is always a path on this same page, whatever the address says.

const MOVED: Record<string, string> = {
  '/applications': '/library',
  '/apps': '/library',
  '/changelog': '/maintenance#releases',
  '/clients': '/devices',
  '/config': '/settings',
  '/featured': '/',
  '/login': '/',
  '/logout': '/',
  '/password': '/maintenance#credentials-title',
  '/pin': '/pair',
  '/sessions': '/stats',
  '/stream': '/',
  '/troubleshooting': '/maintenance',
  '/webrtc': '/',
  '/welcome': '/',
};

/** Where an old address leads now, or null when it is not an old one. */
export function movedTo(path: string, query: Record<string, unknown> = {}, hash = ''): string | null {
  const inner = `/${path.replace(/^(?:[\\/]+v2(?=[\\/]|$))+/, '').replace(/^[\\/]+|[\\/]+$/g, '')}`;
  if (inner === '/clients' && query.sec === 'tokens') return '/api-tokens';
  if (inner === '/troubleshooting' && hash === '#logs') return '/logs';
  if (inner === '/settings' && (query.sec !== undefined || query.jump !== undefined)) {
    return typeof query.jump === 'string' && /^\w+$/.test(query.jump)
      ? `/settings#setting-${query.jump}`
      : '/settings';
  }
  if (Object.hasOwn(MOVED, inner)) return MOVED[inner]!;
  return /^\/+v2(\/|$)/.test(path) ? inner : null;
}
