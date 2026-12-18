import {defineConfig} from '@playwright/test'

export default defineConfig({
 testDir:'./e2e',
 timeout:60000,
 workers:1,
 retries:0,
 use:{baseURL:process.env.IE_UI_URL || 'http://127.0.0.1:5173',locale:'zh-CN',timezoneId:'Asia/Shanghai',reducedMotion:'reduce',viewport:{width:1440,height:900}},
 projects: process.env.PLAYWRIGHT_CHROMIUM_EXECUTABLE
  ? [{name:'system-chromium',use:{browserName:'chromium',launchOptions:{executablePath:process.env.PLAYWRIGHT_CHROMIUM_EXECUTABLE}}}]
  : process.env.CI ? [{name:'chromium',use:{browserName:'chromium'}}] :
  ['chrome','msedge'].map(channel=>({name:channel,use:{channel}})),
})
