import { defineConfig } from '@playwright/test'

export default defineConfig({
  testDir: './tests',
  timeout: 20000,
  workers: 1,
  use: {
    baseURL: 'http://127.0.0.1:13000',
    channel: process.env.PLAYWRIGHT_CHANNEL || 'msedge',
    headless: true,
    screenshot: 'only-on-failure'
  },
  webServer: {
    command: 'npm run dev -- --host 127.0.0.1 --port 13000 --strictPort',
    url: 'http://127.0.0.1:13000',
    reuseExistingServer: false
  }
})
