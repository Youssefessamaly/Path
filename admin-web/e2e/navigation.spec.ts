import { expect, test, type Page } from '@playwright/test'

const ADMIN_EMAIL = process.env.E2E_ADMIN_EMAIL ?? ''
const ADMIN_PASSWORD = process.env.E2E_ADMIN_PASSWORD ?? ''

async function login(page: Page) {
  await page.goto('/login')
  await page.getByLabel(/email/i).fill(ADMIN_EMAIL)
  await page.getByLabel(/password/i).fill(ADMIN_PASSWORD)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).toHaveURL(/\/overview$/)
}

test.describe('sidebar navigation', () => {
  test.skip(!ADMIN_EMAIL || !ADMIN_PASSWORD, 'E2E_ADMIN_EMAIL/E2E_ADMIN_PASSWORD not set')

  test.beforeEach(async ({ page }) => {
    await login(page)
  })

  const destinations: { link: string; heading: string }[] = [
    { link: 'Users', heading: 'Users' },
    { link: 'Companies', heading: 'Companies' },
    { link: 'Internships', heading: 'Internships' },
    { link: 'Applications', heading: 'Applications' },
    { link: 'Pending Requests', heading: 'Company Requests' },
    { link: 'Reports & Moderation', heading: 'Reports & Moderation' },
    { link: 'Analytics', heading: 'Analytics' },
    { link: 'Audit Log', heading: 'Audit Log' },
    { link: 'Settings', heading: 'Settings' },
  ]

  for (const { link, heading } of destinations) {
    test(`${link} renders without an error banner`, async ({ page }) => {
      await page.getByRole('link', { name: link, exact: true }).click()
      await expect(page.getByRole('heading', { name: heading, exact: true })).toBeVisible()
      await expect(page.getByText('Something went wrong')).not.toBeVisible()
    })
  }

  test('the sidebar can collapse and expand', async ({ page }) => {
    const shell = page.locator('.admin-shell')
    await expect(shell).not.toHaveClass(/sidebar-collapsed/)

    await page.getByRole('button', { name: /collapse sidebar/i }).click()
    await expect(shell).toHaveClass(/sidebar-collapsed/)

    await page.getByRole('button', { name: /expand sidebar/i }).click()
    await expect(shell).not.toHaveClass(/sidebar-collapsed/)
  })
})
