/**
 * Playwright Responsive Layout & Role-Masking Verification Suite
 *
 * Run against local dev or production URL:
 *   ATLAS_TEST_URL=https://atlas.sarvbiolabs.com \
 *   ATLAS_TEST_USER=rudraksh ATLAS_TEST_PASS=... \
 *   npx playwright test tests/e2e/responsive.spec.ts
 */
import { test, expect } from '@playwright/test'

const BASE_URL = process.env.ATLAS_TEST_URL || 'http://127.0.0.1:5173'
const USERNAME = process.env.ATLAS_TEST_USER || ''
const PASSWORD = process.env.ATLAS_TEST_PASS || ''

const VIEWPORTS = [
  { name: 'mobile-375', width: 375, height: 812 },
  { name: 'tablet-768', width: 768, height: 1024 },
  { name: 'laptop-1280', width: 1280, height: 800 },
  { name: 'laptop-1366', width: 1366, height: 768 },
  { name: 'desktop-1440', width: 1440, height: 900 },
  { name: 'wide-1920', width: 1920, height: 1080 },
]

for (const vp of VIEWPORTS) {
  test(`no horizontal overflow and clean header bounds at ${vp.name}`, async ({ page }) => {
    await page.setViewportSize({ width: vp.width, height: vp.height })
    await page.goto(BASE_URL, { waitUntil: 'networkidle' })

    // Verify zero horizontal scroll overflow on LoginGate or signed-in workspace
    const overflow = await page.evaluate(() => {
      return document.documentElement.scrollWidth - document.documentElement.clientWidth
    })
    expect(overflow).toBeLessThanOrEqual(1)

    // Optional authenticated check when credentials are supplied via env vars
    if (USERNAME && PASSWORD) {
      const signInBtn = page.getByRole('button', { name: /sign in/i })
      if (await signInBtn.isVisible().catch(() => false)) {
        await page.locator('input[type="text"], input[name="identifier"]').first().fill(USERNAME)
        await page.locator('input[type="password"]').first().fill(PASSWORD)
        await signInBtn.click()
        await page.waitForSelector('header', { timeout: 15_000 })
      }

      // Header account menu button must sit completely within viewport right edge
      const accountBtn = page.getByRole('button', { name: 'Account menu' })
      await expect(accountBtn).toBeVisible()
      const box = await accountBtn.boundingBox()
      expect(box).not.toBeNull()
      if (box) {
        expect(box.x + box.width).toBeLessThanOrEqual(vp.width)
      }

      // SUPER_ADMIN must never appear visibly in the DOM
      const bodyText = await page.locator('body').innerText()
      expect(bodyText).not.toMatch(/SUPER_ADMIN|SUPER ADMIN|Rank 100/i)
    }
  })
}
