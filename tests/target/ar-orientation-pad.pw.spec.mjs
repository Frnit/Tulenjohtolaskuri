import { test, expect } from '@playwright/test';
import {
  collectPageErrors,
  pageErrorDetails,
  stubArSensors
} from '../support/browser-fixtures.mjs';

test.beforeEach(async ({ page }) => {
  await page.setViewportSize({width: 390, height: 844});
  await stubArSensors(page);
});

test('@target ACC-AR-ORIENTATION-001 rotates the centered measurement frame in bounded five-degree steps', async ({ page }) => {
  const errors = collectPageErrors(page);
  await page.goto('/ar.html');
  const initialDistance = await page.locator('#distOutput').textContent();

  await page.getByRole('button', {name: 'Kierrä kehystä viisi astetta myötäpäivään'}).click({clickCount: 3});

  await expect(page.locator('#orientationStatus')).toContainText('KIERTO +15°');
  await expect(page.locator('#bracketBox')).toHaveCSS('transform', /matrix\(0\.9659/);
  await expect(page.locator('#distOutput')).toHaveText(initialDistance);

  await page.evaluate(() => { for (let i = 0; i < 30; i += 1) adjustFrameRotation(-5); });
  await expect(page.locator('#orientationStatus')).toContainText('KIERTO -90°');
  await page.getByRole('button', {name: 'NOLLAA'}).click();
  await expect(page.locator('#orientationStatus')).toContainText('KIERTO 0°');
  await expect(page.locator('#bracketBox')).toHaveCSS('transform', 'matrix(1, 0, 0, 1, 0, 0)');
  await expect.poll(() => pageErrorDetails(errors)).toEqual([]);
});

test('@target ACC-AR-ELEVATION-001 adjusts elevation manually and transfers the AR result to the main workflow', async ({ page }) => {
  const errors = collectPageErrors(page);
  await page.goto('/ar.html');

  await page.getByRole('button', {name: 'Nosta korkokulmaa yksi aste'}).click({clickCount: 4});
  await page.getByRole('button', {name: 'Laske korkokulmaa yksi aste'}).click();
  await expect(page.locator('#orientationStatus')).toContainText('KORO +3°');
  await expect(page.locator('#hudElev')).toHaveText('3');

  const distance = await page.locator('#distOutput').textContent();
  await page.getByRole('button', {name: /KÄYTÄ/}).click();

  await expect(page).toHaveURL(/\/index\.html$/);
  await expect(page.locator('#knownDist')).toHaveValue(distance);
  await expect(page.locator('#elev')).toHaveValue('3');
  await expect(page.locator('#tabSize')).toHaveClass(/active/);
  await expect.poll(() => page.evaluate(() => ({
    handoff: sessionStorage.getItem('tjl.handoff'),
    legacy: localStorage.getItem('tj_incoming_dist')
  }))).toEqual({handoff: null, legacy: null});
  await expect.poll(() => pageErrorDetails(errors)).toEqual([]);
});

test('@target ACC-AR-RESPONSIVE-001 keeps controls reachable without horizontal overflow in phone orientations', async ({ page }) => {
  const viewports = [
    {width: 360, height: 800},
    {width: 390, height: 844},
    {width: 844, height: 390},
    {width: 800, height: 360}
  ];

  for (const viewport of viewports) {
    await page.setViewportSize(viewport);
    await page.goto('/ar.html');
    await expect.poll(() => page.locator('#bracketBox').evaluate(element => {
      const box = element.getBoundingClientRect();
      return box.width >= 300 && box.height >= 210;
    })).toBe(true);
    const initialMetrics = await page.evaluate(() => {
      const rect = element => {
        const box = document.querySelector(element).getBoundingClientRect();
        return {left: box.left, right: box.right, top: box.top, bottom: box.bottom, width: box.width, height: box.height};
      };
      return {
        notice: rect('#arNoticePanel'),
        bracket: rect('#bracketBox'),
        sensorStart: rect('#btnSensors'),
        fov: rect('#fovDisplay'),
        fovText: document.querySelector('#fovDisplay').textContent
      };
    });
    const separated = initialMetrics.notice.bottom <= initialMetrics.bracket.top
      || initialMetrics.notice.top >= initialMetrics.bracket.bottom
      || initialMetrics.notice.right <= initialMetrics.bracket.left
      || initialMetrics.notice.left >= initialMetrics.bracket.right;
    expect(separated, JSON.stringify(initialMetrics)).toBeTruthy();
    expect(initialMetrics.bracket.width, JSON.stringify(initialMetrics)).toBeGreaterThanOrEqual(290);
    expect(initialMetrics.bracket.height, JSON.stringify(initialMetrics)).toBeGreaterThanOrEqual(200);
    expect(initialMetrics.bracket.top, JSON.stringify(initialMetrics)).toBeGreaterThanOrEqual(0);
    expect(initialMetrics.bracket.bottom, JSON.stringify(initialMetrics)).toBeLessThanOrEqual(viewport.height);
    expect(initialMetrics.sensorStart.left, JSON.stringify(initialMetrics)).toBeGreaterThanOrEqual(0);
    expect(initialMetrics.sensorStart.right, JSON.stringify(initialMetrics)).toBeLessThanOrEqual(viewport.width);
    expect(initialMetrics.sensorStart.top, JSON.stringify(initialMetrics)).toBeGreaterThanOrEqual(0);
    expect(initialMetrics.sensorStart.bottom, JSON.stringify(initialMetrics)).toBeLessThanOrEqual(viewport.height);
    expect(initialMetrics.fov.left, JSON.stringify(initialMetrics)).toBeGreaterThanOrEqual(0);
    expect(initialMetrics.fov.right, JSON.stringify(initialMetrics)).toBeLessThanOrEqual(viewport.width);
    expect(initialMetrics.fovText).toMatch(/FOV: OLETUS 70\.0°/);
    await expect(page.locator('#btnSensors')).toHaveText(/KÄYNNISTÄ SENSORIT|SENSORIT KÄYTÖSSÄ/);
    await page.screenshot({path: `test-results/ar-initial-${viewport.width}x${viewport.height}.png`});
    const cameraButton = page.locator('#btnCameraDiagnostics');
    await cameraButton.scrollIntoViewIfNeeded();
    await page.screenshot({path: `test-results/ar-${viewport.width}x${viewport.height}.png`});
    const metrics = await page.evaluate(() => {
      const rect = element => {
        const box = document.querySelector(element).getBoundingClientRect();
        return {left: box.left, right: box.right, top: box.top, bottom: box.bottom, width: box.width};
      };
      return {
        viewport: {width: innerWidth, height: innerHeight},
        documentWidth: document.documentElement.scrollWidth,
        bodyWidth: document.body.scrollWidth,
        controls: rect('.controls'),
        pwa: rect('.pwa-status'),
        notice: rect('#arNoticePanel'),
        bracket: rect('#bracketBox'),
        cameraButton: rect('#btnCameraDiagnostics')
      };
    });
    expect(metrics.documentWidth, JSON.stringify(metrics)).toBeLessThanOrEqual(viewport.width);
    expect(metrics.bodyWidth, JSON.stringify(metrics)).toBeLessThanOrEqual(viewport.width);
    expect(metrics.pwa.left, JSON.stringify(metrics)).toBeGreaterThanOrEqual(0);
    expect(metrics.pwa.right, JSON.stringify(metrics)).toBeLessThanOrEqual(viewport.width);
    expect(metrics.cameraButton.left, JSON.stringify(metrics)).toBeGreaterThanOrEqual(0);
    expect(metrics.cameraButton.right, JSON.stringify(metrics)).toBeLessThanOrEqual(viewport.width);
    expect(metrics.cameraButton.top, JSON.stringify(metrics)).toBeGreaterThanOrEqual(0);
    expect(metrics.cameraButton.bottom, JSON.stringify(metrics)).toBeLessThanOrEqual(viewport.height);
  }
});

test('@target ACC-AR-FOV-SOURCE-001 labels default and saved FOV sources without changing the main field', async ({ page }) => {
  await page.goto('/ar.html');
  await expect(page.locator('#fovDisplay')).toHaveText('FOV: OLETUS 70.0°');

  await page.getByRole('button', {name: '⚙'}).click();
  await page.locator('#calibModal').getByRole('button', {name: 'TALLENNA'}).click();
  await expect(page.locator('#fovDisplay')).toHaveText(/FOV: TALLENNETTU \d+\.\d+°/);

  await page.goto('/index.html');
  await expect(page.locator('#fov')).toHaveAttribute('aria-describedby', 'fovSourceHint');
  await expect(page.locator('#fovSourceHint')).toHaveText('Syötä käsin tai lataa profiilista. AR-kalibrointi ei siirry tähän automaattisesti.');
});

test('@target ACC-LOCATION-FORMAT-001 explains that MGRS is manual while GPS remains WGS84-only', async ({ page }) => {
  await page.goto('/index.html');
  await expect(page.locator('#positionHint')).toContainText('Harmaa muoto-ohje');
  await page.locator('.position-format label').filter({hasText: 'MGRS'}).click();
  await expect(page.locator('#positionHint')).toHaveText('MGRS syötetään käsin. GPS päivittää vain WGS84-kenttiä.');
});
