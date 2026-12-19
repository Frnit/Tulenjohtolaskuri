import {test, expect} from '@playwright/test';

async function installFakeCameraPlugin(page, diagnostics) {
  await page.addInitScript((data) => {
    window.Capacitor = {
      Plugins: {
        CameraDiagnostics: {
          getDiagnostics: async () => data,
          refresh: async () => data,
          requestPermission: async () => data
        }
      }
    };
  }, diagnostics);
}

test('@characterization NG camera diagnostics renders unavailable state without device data', async ({page}) => {
  await installFakeCameraPlugin(page, {
    status: 'unavailable',
    permissionState: 'unknown',
    device: {},
    cameras: [],
    cameraCount: 0,
    message: 'Camera2 ei ole saatavilla tässä testissä.'
  });

  await page.goto('/ng/www/index.html');

  await expect(page.locator('#status')).toContainText('Camera2 ei ole saatavilla');
  await expect(page.locator('#device')).toContainText('Ei saatavilla');
  await expect(page.locator('#cameras')).toContainText('Camera2 ei ole saatavilla tässä testissä.');
  await expect(page.locator('#permission')).toBeHidden();
});

test('@characterization NG camera diagnostics renders partial reported metadata and explicit permission action', async ({page}) => {
  await installFakeCameraPlugin(page, {
    status: 'partial',
    permissionState: 'prompt',
    device: {manufacturer: 'TESTI', model: 'simuloitu', androidVersion: 'testi', sdk: 37},
    cameraCount: 1,
    cameras: [{
      id: '0', status: 'reported', facing: 'back', hardwareLevel: 'limited',
      physicalSensorSizeMm: {width: 5.6, height: 4.2},
      pixelArray: {width: 4000, height: 3000}, focalLengthsMm: [4.1], apertures: [1.8],
      zoomRange: {min: 1, max: 4}, videoResolutions: [{width: 1920, height: 1080}],
      frameRateRanges: [{min: 15, max: 30}], physicalIds: []
    }]
  });

  await page.goto('/ng/www/index.html');

  await expect(page.locator('#status')).toContainText('Osittaiset tiedot');
  await expect(page.locator('#permission')).toBeVisible();
  await expect(page.locator('#cameras')).toContainText('Taka');
  await expect(page.locator('#cameras')).toContainText('Kameran tukitaso');
  await expect(page.locator('#cameras')).toContainText('Kennon pikselit');
  await expect(page.locator('#cameras')).toContainText('Fyysisten kameroiden tunnukset');
  await expect(page.locator('#cameras')).toContainText('Ei saatavilla');
});
