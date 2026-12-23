// Serves the built settings page the way the PC program does (getWebUi and getWebAsset in confighttp.cpp).
// The tests answer every /api call themselves. Much faster than Vite's development server, which sends hundreds of
// files per page.
import { createServer } from 'node:http';
import { existsSync, readFileSync, readdirSync, statSync } from 'node:fs';
import { homedir } from 'node:os';
import { extname, join, normalize } from 'node:path';
import { fileURLToPath } from 'node:url';

// tools/build.py has a folder for the day-to-day build and one for --release. The page is the same, so the newest will do.
const folder = process.env.LS_BUILD || join(homedir(), 'scratch/ls-build/host');
const made = (pages) => statSync(join(pages, 'index.html'), { throwIfNoEntry: false })?.mtimeMs ?? 0;
const built = process.env.LIGHTSPEED_PAGES
  || [`${folder}-daily`, folder].map((at) => join(at, 'assets/web')).sort((a, b) => made(b) - made(a))[0];
const here = fileURLToPath(new URL('..', import.meta.url));
const NOT_IN_THE_PAGE = new Set(['node_modules', 'e2e', 'scripts', 'generated', 'tokens.css']);      // the last two are made by the build

function newest(directory) {
  let latest = { time: 0, file: '' };
  for (const entry of readdirSync(directory, { withFileTypes: true })) {
    if (NOT_IN_THE_PAGE.has(entry.name) || /^(playwright|package)/.test(entry.name)) continue;
    const path = join(directory, entry.name);
    const found = entry.isDirectory() ? newest(path) : { time: statSync(path).mtimeMs, file: path };
    if (found.time > latest.time) latest = found;
  }
  return latest;
}

const change = newest(here);
if (made(built) < change.time) {
  console.error(`The built page is older than ${change.file}. Build it first: python tools/build.py host web_ui`);
  process.exit(1);
}

const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.json': 'application/json',
  '.svg': 'image/svg+xml', '.png': 'image/png', '.ico': 'image/x-icon', '.woff2': 'font/woff2',
  '.webmanifest': 'application/manifest+json' };

createServer((request, response) => {
  const path = decodeURIComponent(new URL(request.url, 'http://x').pathname);
  const isFile = /^\/((assets|images)\/.+|[^/]+\.webmanifest)$/.test(path);
  if (!isFile && (/^\/(api|assets|covers|images)(\/|$)/.test(path) || extname(path))) return response.writeHead(404).end();
  const file = normalize(join(built, isFile ? path : 'index.html'));
  if (!file.startsWith(normalize(built)) || !existsSync(file) || statSync(file).isDirectory())
    return response.writeHead(404).end();
  response.writeHead(200, { 'content-type': TYPES[extname(file)] || 'application/octet-stream' });
  response.end(readFileSync(file));
}).listen(5173, '127.0.0.1');
