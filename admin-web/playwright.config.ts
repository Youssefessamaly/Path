import { defineConfig } from '@playwright/test'

/**
 * Real-browser end-to-end coverage for the admin portal. Assumes the backend is already
 * running locally (see e2e/README.md) — this config only starts the Vite dev server itself,
 * which proxies /api to that backend (see vite.config.ts). Never run against production.
 */
export default defineConfig({
  testDir: './e2e',
  timeout: 30_000,
  fullyParallel: false,
  workers: 1,
  retries: 0,
  reporter: [['list']],
  use: {
    baseURL: 'http://localhost:5176',
    trace: 'retain-on-failure',
  },
  webServer: {
    command: 'npm run dev -- --port 5176 --strictPort',
    url: 'http://localhost:5176',
    reuseExistingServer: false,
    timeout: 30_000,
  },
})
