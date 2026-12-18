import { test, expect } from '@playwright/test';
import { collectPageErrors, pageErrorDetails } from '../support/browser-fixtures.mjs';

async function enterCalculationInputs(page) {
  await page.locator('#knownDist').fill('1000');
  await page.locator('#azimuth').fill('1600');
}

test('@target ACC-POSITION-INPUT-001 accepts MGRS own position and calculates a target coordinate', async ({ page }) => {
  const errors = collectPageErrors(page);
  await page.goto('/index.html');
  await page.locator('#tabSize').click();
  await enterCalculationInputs(page);
  await page.getByText('MGRS', { exact: true }).click();
  await page.locator('#observerMgrs').fill('35V LH 91955 72118');

  await expect(page.locator('#positionFeedback')).toContainText('Hyväksytty 35V LH 91955 72118');
  await expect(page.locator('#rMgrs')).toHaveText(/^35V /);
  await expect.poll(() => pageErrorDetails(errors)).toEqual([]);
});

test('@target ACC-POSITION-INPUT-001 rejects invalid MGRS without retaining a result', async ({ page }) => {
  const errors = collectPageErrors(page);
  await page.goto('/index.html');
  await page.locator('#tabSize').click();
  await enterCalculationInputs(page);
  await page.getByText('MGRS', { exact: true }).click();
  await page.locator('#observerMgrs').fill('35V IO 123 456');

  await expect(page.locator('#positionFeedback')).toHaveClass(/invalid/);
  await expect(page.locator('#positionFeedback')).toContainText('ei ole kelvollinen');
  await expect(page.locator('#rMgrs')).toHaveText('---');
  await expect.poll(() => pageErrorDetails(errors)).toEqual([]);
});

test('@target ACC-POSITION-INPUT-001 GPS fills an empty WGS84 position without changing the selected format', async ({ page }) => {
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: {
        watchPosition(success) {
          success({coords: {latitude: 60.1699, longitude: 24.9384, accuracy: 5}});
          return 42;
        },
        clearWatch() {}
      }
    });
  });
  await page.goto('/index.html');
  await page.locator('#btnGps').click();

  await expect(page.locator('input[name="positionFormat"][value="wgs84"]')).toBeChecked();
  await expect(page.locator('#wgs84PositionFields')).toBeVisible();
  await expect(page.locator('#latD')).toHaveValue('60');
  await expect(page.locator('#lonD')).toHaveValue('24');
  await expect(page.locator('#positionFeedback')).toContainText('GPS:n ilmoittama');
});

test('@target ACC-POSITION-INPUT-001 GPS does not force WGS84 or replace manual MGRS input', async ({ page }) => {
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: {
        watchPosition(success) {
          success({coords: {latitude: 60.1699, longitude: 24.9384, accuracy: 5}});
          return 42;
        },
        clearWatch() {}
      }
    });
  });
  await page.goto('/index.html');
  await page.getByText('MGRS', { exact: true }).click();
  await page.locator('#observerMgrs').fill('35V LH 91955 72118');
  await page.locator('#btnGps').click();

  await expect(page.locator('input[name="positionFormat"][value="mgrs"]')).toBeChecked();
  await expect(page.locator('#observerMgrs')).toHaveValue('35V LH 91955 72118');
  await expect(page.locator('#positionFeedback')).toContainText('Hyväksytty 35V LH 91955 72118');
});

test('@target ACC-POSITION-INPUT-001 manual WGS84 edits are not replaced by GPS and partial input is explicit', async ({ page }) => {
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: {
        watchPosition(success) {
          success({coords: {latitude: 61.1699, longitude: 25.9384, accuracy: 5}});
          return 42;
        },
        clearWatch() {}
      }
    });
  });
  await page.goto('/index.html');
  await page.locator('#latD').fill('60');
  await page.locator('#lonD').fill('24');
  await expect(page.locator('#positionFeedback')).toContainText('Käyttäjän WGS84');
  await page.locator('#lonM').fill('');
  await page.locator('#lonD').fill('');
  await expect(page.locator('#positionFeedback')).toContainText('kesken');
  await page.locator('#btnGps').click();
  await expect(page.locator('#latD')).toHaveValue('60');
  await expect(page.locator('#lonD')).toHaveValue('');
});

test('@target ACC-POSITION-INPUT-001 a fresh GPS fix replaces only a GPS-owned stale position after restart', async ({ page }) => {
  await page.addInitScript(() => {
    window.__gpsSuccess = [];
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: {
        watchPosition(success) {
          window.__gpsSuccess.push(success);
          return window.__gpsSuccess.length;
        },
        clearWatch() {}
      }
    });
  });
  await page.goto('/index.html');
  await page.locator('#btnGps').click();
  await page.evaluate(() => window.__gpsSuccess[0]({coords: {latitude: 60.1699, longitude: 24.9384, accuracy: 5}}));
  await expect(page.locator('#latD')).toHaveValue('60');
  await page.locator('#btnGps').click();
  await page.locator('#btnGps').click();
  await page.evaluate(() => window.__gpsSuccess[1]({coords: {latitude: 61.1699, longitude: 25.9384, accuracy: 5}}));
  await expect(page.locator('#latD')).toHaveValue('61');
  await expect(page.locator('#lonD')).toHaveValue('25');
});

test('@target ACC-POSITION-INPUT-001 GPS can resume after manual WGS84 fields are cleared', async ({ page }) => {
  await page.addInitScript(() => {
    window.__gpsSuccess = [];
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: {
        watchPosition(success) {
          window.__gpsSuccess.push(success);
          return window.__gpsSuccess.length;
        },
        clearWatch() {}
      }
    });
  });
  await page.goto('/index.html');
  await page.locator('#latD').fill('60');
  await page.locator('#lonD').fill('24');
  await page.locator('#latD').fill('');
  await page.locator('#lonD').fill('');
  await expect(page.locator('#positionFeedback')).toContainText('Ei syötettyä');
  await page.locator('#btnGps').click();
  await page.evaluate(() => window.__gpsSuccess[0]({coords: {latitude: 61.1699, longitude: 25.9384, accuracy: 5}}));
  await expect(page.locator('#latD')).toHaveValue('61');
  await expect(page.locator('#lonD')).toHaveValue('25');
});

test('@target ACC-POSITION-INPUT-001 refreshes a GPS-owned position across an MGRS format switch', async ({ page }) => {
  await page.addInitScript(() => {
    window.__gpsSuccess = [];
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: {
        watchPosition(success) {
          window.__gpsSuccess.push(success);
          return window.__gpsSuccess.length;
        },
        clearWatch() {}
      }
    });
  });
  await page.goto('/index.html');
  await page.locator('#btnGps').click();
  await page.evaluate(() => window.__gpsSuccess[0]({coords: {latitude: 60.1699, longitude: 24.9384, accuracy: 5}}));
  await page.evaluate(() => setPositionFormat('mgrs'));
  await expect(page.locator('input[name="positionFormat"][value="mgrs"]')).toBeChecked();
  await page.locator('#btnGps').click();
  await page.locator('#btnGps').click();
  await page.evaluate(() => window.__gpsSuccess[1]({coords: {latitude: 61.1699, longitude: 25.9384, accuracy: 5}}));
  await expect(page.locator('input[name="positionFormat"][value="mgrs"]')).toBeChecked();
  await page.evaluate(() => setPositionFormat('wgs84'));
  await expect(page.locator('#latD')).toHaveValue('61');
  await expect(page.locator('#lonD')).toHaveValue('25');
});
