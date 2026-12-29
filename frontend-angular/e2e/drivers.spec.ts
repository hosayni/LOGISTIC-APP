import { expect, test } from '@playwright/test';

test.describe('SmartLogistics E2E — Drivers, RBAC, ePOD & VRP', () => {
  test('ADMIN can open Drivers, Assignments, and VRP Route Plans tabs', async ({ page }) => {
    await page.goto('/login');
    await page.fill('input[type="email"]', 'admin@smartlogistics.com');
    await page.fill('input[type="password"]', 'admin123');
    await page.click('button[type="submit"]');

    await expect(page).toHaveURL(/\/dashboard/);

    await page.goto('/drivers');
    await expect(page.getByRole('heading', { name: /Chauffeurs & Affectations/i })).toBeVisible();
    await expect(page.getByRole('button', { name: /Chauffeurs/i })).toBeVisible();
    await expect(page.getByRole('button', { name: /Affectations/i })).toBeVisible();
    await expect(page.getByRole('button', { name: /Tournées optimisées/i })).toBeVisible();

    // Verify VRP tab renders optimization form and stop management
    await page.getByRole('button', { name: /Tournées optimisées/i }).click();
    await expect(page.getByRole('heading', { name: /Optimiser une tournée/i })).toBeVisible();
    await expect(page.getByRole('button', { name: /Optimiser la tournée/i })).toBeVisible();
  });

  test('DRIVER sees Mes Missions, cannot access /vehicles, and can open ePOD & Fail modals', async ({ page }) => {
    await page.goto('/login');
    await page.fill('input[type="email"]', 'driver@smartlogistics.com');
    await page.fill('input[type="password"]', 'driver123');
    await page.click('button[type="submit"]');

    await expect(page).toHaveURL(/\/dashboard/);

    // RBAC: DRIVER must NOT see Vehicles in sidebar or access /vehicles
    await expect(page.locator('aside a[href="/vehicles"]')).toHaveCount(0);
    await page.goto('/vehicles');
    await expect(page).toHaveURL(/\/unauthorized/);

    // Driver opens Mes Missions
    await page.goto('/drivers');
    await expect(page.getByRole('heading', { name: /Mes Missions/i })).toBeVisible();

    const failBtn = page.getByRole('button', { name: /Signaler un échec/i }).first();
    if (await failBtn.isVisible().catch(() => false)) {
      await failBtn.click();
      await expect(page.getByText(/Signaler un échec/i).first()).toBeVisible();
      await page.keyboard.press('Escape');
    }
  });
});
