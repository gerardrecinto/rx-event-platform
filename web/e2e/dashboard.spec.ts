import AxeBuilder from '@axe-core/playwright';
import { expect, test } from '@playwright/test';

test('submit, find it, read its audit trail', async ({ page }) => {
  await page.goto('/');
  await page.getByLabel('Member id').fill('SYN-555551');
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('Submitted.')).toBeVisible();
  await page.getByLabel('Search member or NDC').fill('5551');
  await expect(page.getByRole('row', { name: /\*\*\*\*5551/ })).toContainText('Approved');
  await page.getByRole('button', { name: /Audit trail for \*\*\*\*5551/ }).click();
  await expect(page.getByText(/Correlation id/)).toBeVisible();
});

test('WCAG 2.0 A and AA rules pass, contrast included, and the page never scrolls sideways', async ({ page }) => {
  await page.goto('/');
  await expect(page.getByRole('table')).toBeVisible();
  const scan = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa']).analyze();
  expect(scan.violations).toEqual([]);
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
});
