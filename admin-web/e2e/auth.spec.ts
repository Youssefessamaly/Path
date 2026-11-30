import { expect, test } from '@playwright/test'

const ADMIN_EMAIL = process.env.E2E_ADMIN_EMAIL ?? ''
const ADMIN_PASSWORD = process.env.E2E_ADMIN_PASSWORD ?? ''

test.describe('authentication', () => {
  test('an unauthenticated visit to a protected page redirects to /login', async ({ page }) => {
    await page.goto('/overview')
    await expect(page).toHaveURL(/\/login$/)
  })

  test('a wrong password shows an error and does not navigate away from /login', async ({ page }) => {
    await page.goto('/login')
    await page.getByLabel(/email/i).fill(ADMIN_EMAIL || 'nonexistent-admin@example.test')
    await page.getByLabel(/password/i).fill('definitely-wrong-password')
    await page.getByRole('button', { name: /log in|sign in/i }).click()

    await expect(page.getByText(/invalid|incorrect|not valid|does not have admin access/i)).toBeVisible()
    await expect(page).toHaveURL(/\/login$/)
  })

  test.skip(!ADMIN_EMAIL || !ADMIN_PASSWORD, 'E2E_ADMIN_EMAIL/E2E_ADMIN_PASSWORD not set')

  test('a real admin can log in, see the dashboard, and log out', async ({ page }) => {
    await page.goto('/login')
    await page.getByLabel(/email/i).fill(ADMIN_EMAIL)
    await page.getByLabel(/password/i).fill(ADMIN_PASSWORD)
    await page.getByRole('button', { name: /log in|sign in/i }).click()

    await expect(page).toHaveURL(/\/overview$/)
    await expect(page.getByRole('heading', { name: 'Overview' })).toBeVisible()
    // A real, backend-computed stat card — not a placeholder.
    await expect(page.getByText('Total users')).toBeVisible()

    await page.getByRole('button', { name: /log out/i }).click()
    await expect(page).toHaveURL(/\/login$/)

    // The session really is gone, not just the UI pretending.
    await page.goto('/overview')
    await expect(page).toHaveURL(/\/login$/)
  })
})
