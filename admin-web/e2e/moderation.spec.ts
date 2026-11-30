import { expect, test } from '@playwright/test'

const ADMIN_EMAIL = process.env.E2E_ADMIN_EMAIL ?? ''
const ADMIN_PASSWORD = process.env.E2E_ADMIN_PASSWORD ?? ''

test.describe('moderation flag raise -> resolve round trip', () => {
  test.skip(!ADMIN_EMAIL || !ADMIN_PASSWORD, 'E2E_ADMIN_EMAIL/E2E_ADMIN_PASSWORD not set')

  test('an admin can raise a flag on a real user id and resolve it', async ({ page }) => {
    await page.goto('/login')
    await page.getByLabel(/email/i).fill(ADMIN_EMAIL)
    await page.getByLabel(/password/i).fill(ADMIN_PASSWORD)
    await page.getByRole('button', { name: /sign in/i }).click()
    await expect(page).toHaveURL(/\/overview$/)

    // Self-contained: flag the logged-in admin's own user id, found by searching Users for
    // their own email — no other fixture data is needed.
    await page.getByRole('link', { name: 'Users', exact: true }).click()
    await page.getByPlaceholder(/search by email/i).fill(ADMIN_EMAIL)
    await page.getByRole('button', { name: 'Search' }).click()
    await page.getByRole('row', { name: new RegExp(ADMIN_EMAIL) }).click()

    await expect(page).toHaveURL(/\/users\/[0-9a-f-]+$/)
    const targetId = page.url().split('/').pop() as string

    const note = `e2e check ${Date.now()}`

    await page.getByRole('link', { name: 'Reports & Moderation', exact: true }).click()
    await page.getByLabel('Target type').selectOption('USER')
    await page.getByLabel('Target ID').fill(targetId)
    await page.getByLabel('Note').fill(note)
    await page.getByRole('button', { name: 'Raise flag' }).click()

    const row = page.getByRole('row', { name: new RegExp(note) })
    await expect(row).toBeVisible()
    await expect(row.getByText('OPEN')).toBeVisible()

    page.once('dialog', (dialog) => dialog.accept('Resolved via e2e check'))
    await row.getByRole('button', { name: 'Resolve' }).click()

    await expect(page.getByRole('row', { name: new RegExp(note) })).not.toBeVisible()

    await page.getByRole('button', { name: 'Resolved' }).click()
    const resolvedRow = page.getByRole('row', { name: new RegExp(note) })
    await expect(resolvedRow).toBeVisible()
    await expect(resolvedRow.getByText('RESOLVED')).toBeVisible()
  })
})
