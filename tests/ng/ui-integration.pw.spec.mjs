import {test, expect} from '@playwright/test';

test('@ng14 UI alpha remains offline and labels camera as unavailable', async ({page}) => {
  await page.goto('/ng/www/index.html');
  await page.context().setOffline(true);
  await expect(page.locator('header')).toContainText('1.4 alpha1');
  await expect(page.locator('nav button').first()).toBeDisabled();
  await page.getByRole('button', {name: 'Valikko'}).click();
  await expect(page.locator('dialog')).toBeVisible();
  await page.getByRole('button', {name: 'Tietosuoja'}).click();
  await expect(page.locator('section')).toContainText('eivät ole käytössä');
  await page.getByRole('button', {name: 'Takaisin'}).click();
  await page.getByRole('button', {name: 'Sulje'}).click();
  await expect(page.locator('dialog')).toBeHidden();
});

test('@ng14 UI alpha preserves settings, supports landscape handedness and Android-back equivalent', async ({page}) => {
  await page.setViewportSize({width: 390, height: 844});
  await page.goto('/ng/www/index.html');
  await page.getByRole('button', {name: 'Näyttö'}).click();
  await page.locator('#font').selectOption('20');
  await page.getByRole('button', {name: 'Sulje'}).click();
  await page.setViewportSize({width: 844, height: 390});
  await page.getByRole('button', {name: 'Valikko'}).click();
  await page.getByRole('button', {name: /Sijoittelu/}).click();
  await page.locator('#left').click();
  await expect(page.locator('body')).toHaveClass(/left/);
  await page.evaluate(() => { window.ngBack(); window.ngBack(); });
  await expect(page.locator('dialog')).toBeHidden();
  await page.reload();
  await expect(page.locator('body')).toHaveClass(/left/);
  for (const size of [[320, 568], [568, 320], [735, 286]]) {
    await page.setViewportSize({width: size[0], height: size[1]});
    const nav = await page.locator('nav').boundingBox();
    expect(nav.x).toBeGreaterThanOrEqual(0);
    expect(nav.y).toBeGreaterThanOrEqual(0);
    expect(nav.x + nav.width).toBeLessThanOrEqual(size[0] + 1);
    expect(nav.y + nav.height).toBeLessThanOrEqual(size[1] + 1);
  }
  await page.getByRole('button', {name: 'Valikko'}).click();
  await page.getByRole('button', {name: 'Asetukset'}).click();
  await page.getByRole('button', {name: 'Palauta oletukset'}).click();
  await expect(page.locator('body')).not.toHaveClass(/left/);
});
