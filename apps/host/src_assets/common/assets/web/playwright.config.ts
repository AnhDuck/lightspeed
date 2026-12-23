import { join } from 'node:path';
import { tmpdir } from 'node:os';
import { defineConfig } from '@playwright/test';
export default defineConfig({
  testDir: './e2e',
  outputDir: process.env.VIBEPOLLO_TEST_OUTPUT || process.env.VIBESHINE_TEST_OUTPUT || join(tmpdir(), 'vibepollo-ui-results'),
  fullyParallel: true,
  workers: 2, // Each fills a core. 4 on a laptop with four cores took longer, and tests ran out of time (302 s against 285, n = 1 each)
  use: {
    baseURL: 'http://127.0.0.1:5173',
    viewport: { width: 1440, height: 1000 },
    screenshot: 'only-on-failure',
  },
  webServer: {
    command: 'node e2e/serve.mjs',
    url: 'http://127.0.0.1:5173/',
    reuseExistingServer: false,
  },
});
