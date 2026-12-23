import { existsSync, readdirSync, readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { fileURLToPath, URL } from 'node:url';

import vue from '@vitejs/plugin-vue';
import { defineConfig, type Plugin } from 'vite';

import { parseBundledReleaseNote, sortChangelogEntries } from './utils/changelog';

const configuredOutputDirectory = process.env.SUNSHINE_WEB_OUTPUT_DIR;

/** The release notes, for the maintenance page. */
function releaseNotes(): Plugin {
  const folder = fileURLToPath(new URL('../../../../release_notes', import.meta.url));
  return {
    name: 'release-notes',
    generateBundle() {
      const notes = (existsSync(folder) ? readdirSync(folder) : [])
        .filter((name) => name.toLowerCase().endsWith('.md'))
        .map((name) => parseBundledReleaseNote(name, readFileSync(resolve(folder, name), 'utf8')))
        .filter((entry) => entry !== null);
      this.emitFile({
        type: 'asset',
        fileName: 'assets/changelog.json',
        source: JSON.stringify({ releases: sortChangelogEntries(notes) }),
      });
    },
  };
}

export default defineConfig({
  plugins: [vue(), releaseNotes()],
  resolve: {
    dedupe: ['vue', 'vue-i18n'],
    alias: {
      '@': fileURLToPath(new URL('.', import.meta.url)),
    },
  },
  build: {
    outDir: configuredOutputDirectory
      ? resolve(configuredOutputDirectory)
      : fileURLToPath(new URL('../../../../build/assets/web', import.meta.url)),
    emptyOutDir: true,
    target: 'es2022',
  },
  server: {
    host: '127.0.0.1',
    port: 5173,
    proxy: {
      '/api': {
        target: 'https://127.0.0.1:47990',
        changeOrigin: true,
        secure: false,
      },
      '/covers': {
        target: 'https://127.0.0.1:47990',
        changeOrigin: true,
        secure: false,
      },
    },
  },
});
