// Serves the built settings pages the way the PC program does: the new one under /v2/, the old one everywhere else.
// The tests answer every /api call themselves. Much faster than Vite's development server, which sends hundreds of
// files per page, and it serves both pages, so the tests of the old one run too.
import { createServer } from 'node:http';
import { existsSync, readFileSync, readdirSync, statSync } from 'node:fs';
import { homedir } from 'node:os';
import { extname, join, normalize } from 'node:path';
import { fileURLToPath } from 'node:url';

// tools/build.py has a folder for the day-to-day build and one for --release. The pages are the same, so the newest will do.
const folder = process.env.LS_BUILD || join(homedir(), 'scratch/ls-build/host');
const made = (pages) => statSync(join(pages, 'v2/index.html'), { throwIfNoEntry: false })?.mtimeMs ?? 0;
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

// Each page also uses files of the other.
const change = [here, join(here, '../web-legacy')].map(newest).sort((a, b) => b.time - a.time)[0];
for (const page of ['v2/index.html', 'index.html']) {
  if (!existsSync(join(built, page)) || statSync(join(built, page)).mtimeMs < change.time) {
    console.error(`The built page is older than ${change.file}. Build it first: python tools/build.py host web_ui`);
    process.exit(1);
  }
}

const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.json': 'application/json',
  '.svg': 'image/svg+xml', '.png': 'image/png', '.ico': 'image/x-icon', '.woff2': 'font/woff2',
  '.webmanifest': 'application/manifest+json' };

createServer((request, response) => {
  const path = decodeURIComponent(new URL(request.url, 'http://x').pathname);
  if (/^\/(api|covers)\//.test(path)) return response.writeHead(404).end();
  let file = normalize(join(built, path));
  if (!file.startsWith(normalize(built)) || !existsSync(file) || statSync(file).isDirectory())
    file = join(built, path.startsWith('/v2/') ? 'v2/index.html' : 'index.html');
  response.writeHead(200, { 'content-type': TYPES[extname(file)] || 'application/octet-stream' });
  response.end(readFileSync(file));
}).listen(5173, '127.0.0.1');
