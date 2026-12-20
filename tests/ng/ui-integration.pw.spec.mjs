import {test, expect} from '@playwright/test';

test('@ng14 UI alpha remains offline and labels camera as unavailable', async ({page}) => {
  await page.goto('/ng/www/index.html');
  await page.context().setOffline(true);
  await expect(page.locator('header')).toContainText('1.4 alpha9');
  await expect(page.locator('nav button').first()).not.toBeDisabled();
  await page.getByRole('button', {name: 'Valikko'}).click();
  await expect(page.locator('dialog')).toBeVisible();
  await page.getByRole('button', {name: 'Tietosuoja'}).click();
  await expect(page.locator('section')).toContainText('CameraX-kameran esikatselun');
  await page.getByRole('button', {name: 'Takaisin'}).click();
  await page.getByRole('button', {name: 'Sulje'}).click();
  await expect(page.locator('dialog')).toBeHidden();
});

test('@ng14 UI alpha preserves settings, supports landscape handedness and Android-back equivalent', async ({page}) => {
  await page.setViewportSize({width: 390, height: 844});
  await page.goto('/ng/www/index.html');
  await page.getByRole('button', {name: 'Näyttö', exact: true}).click();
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

test('@ng14 alpha9 opens CameraX explicitly and reaches Camera2 diagnostics from Laite', async ({page}) => {
  await page.addInitScript(() => {
    let requests = 0;
    let opens = 0;
    const data = {status: 'partial', permissionState: 'prompt', appVersionName: '1.4.0-alpha.9', appVersionCode: 12,
      device: {manufacturer: 'TESTI', model: 'NG', androidVersion: '15', sdk: 35}, cameraCount: 1,
      cameras: [{id: '0', status: 'reported', facing: 'back', hardwareLevel: 'limited', missingFields: [], physicalIds: []}]};
    window.__permissionRequests = () => requests;
    window.__cameraOpens = () => opens;
    window.__handedness = '';
    window.Capacitor = {isNativePlatform: () => true, Plugins: {CameraDiagnostics: {
      getDiagnostics: async () => data,
      refresh: async () => data,
      requestPermission: async () => { requests += 1; return {...data, status: 'ok', permissionState: 'granted'}; }
    }, CameraPreview: {open: async (options = {}) => { window.__handedness = options.handedness || ''; opens += 1; return opens === 1 ? {opened: false, message: 'Kameralupa on estetty.'} : {opened: true}; }}}};
  });
  await page.goto('/ng/www/index.html');
  expect(await page.evaluate(() => window.__cameraOpens())).toBe(0);
  page.on('dialog', async dialog => { expect(dialog.message()).toContain('Kameralupa on estetty'); await dialog.accept(); });
  await page.getByRole('button', {name: 'Avaa kamera'}).click();
  expect(await page.evaluate(() => window.__cameraOpens())).toBe(1);
  expect(await page.evaluate(() => window.__handedness)).toBe('right');
  await page.getByRole('button', {name: 'Avaa kamera'}).click();
  expect(await page.evaluate(() => window.__cameraOpens())).toBe(2);
  await page.getByRole('button', {name: 'Laite'}).click();
  await expect(page.locator('section')).toContainText('ARCore ja syvyystuki tarkistetaan Huone-tilassa');
  await expect(page.locator('section')).toContainText('Nipistä tai levitä kahta sormea');
  await expect(page.locator('section')).toContainText('Valitse AR → Huone');
  await expect(page.locator('section')).toContainText('Kaikki on oletustila');
  await expect(page.locator('section')).toContainText('Valitse Seinä');
  await expect(page.locator('section')).toContainText('Pinnat näyttää tunnistettujen pintojen rajat');
  await expect(page.locator('section')).toContainText('kopioitavan yhteensopivuus- ja virheraportin');
  await page.getByRole('dialog').getByRole('button', {name: 'Näyttötila'}).click();
  expect(await page.evaluate(() => window.__cameraOpens())).toBe(3);
  await page.getByRole('button', {name: 'Sulje'}).click();
  await page.getByRole('button', {name: 'Valikko'}).click();
  await page.getByRole('dialog').getByRole('button', {name: 'Sijoittelu'}).click();
  await page.getByRole('button', {name: 'Vasen'}).click();
  await page.getByRole('button', {name: 'Takaisin'}).click();
  await page.getByRole('button', {name: 'Sulje'}).click();
  await page.getByRole('button', {name: 'Laite'}).click();
  await page.getByRole('button', {name: 'Näyttötila'}).click();
  expect(await page.evaluate(() => window.__handedness)).toBe('left');
  await page.getByRole('button', {name: 'Kameradiagnostiikka'}).click();
  await page.waitForURL(/diagnostics\.html$/);
  await expect(page.locator('h1')).toContainText('Camera2-diagnostiikka');
  await expect(page.locator('#report-preview')).toHaveValue(/1.4.0-alpha.9/);
  await expect(page.locator('#permission')).toBeVisible();
  expect(await page.evaluate(() => window.__permissionRequests())).toBe(0);
  await page.getByRole('button', {name: 'Salli kameratietojen luku'}).click();
  expect(await page.evaluate(() => window.__permissionRequests())).toBe(1);
  expect(await page.evaluate(() => window.ngBack())).toBe(true);
  await page.waitForURL(/index\.html#laite$/);
  await expect(page.locator('#heading')).toHaveText('Laite');
});
