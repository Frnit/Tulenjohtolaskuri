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

  await page.goto('/ng/www/diagnostics.html');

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

  await page.goto('/ng/www/diagnostics.html');

  await expect(page.locator('#status')).toContainText('Osittaiset tiedot');
  await expect(page.locator('#permission')).toBeVisible();
  await expect(page.locator('#cameras')).toContainText('Taka');
  await expect(page.locator('#cameras')).toContainText('Kameran tukitaso');
  await expect(page.locator('#cameras')).toContainText('Kennon pikselit');
  await expect(page.locator('#cameras')).toContainText('Fyysisten kameroiden tunnukset');
  await expect(page.locator('#cameras')).toContainText('Ei saatavilla');
});

test('@characterization NG camera diagnostics preview is the exact clipboard payload and refresh recovers after permission/read failure', async ({page}) => {
  await page.addInitScript(() => {
    let mode = 'denied';
    const denied = {status: 'permission_denied', permissionState: 'denied', device: {}, cameras: [], cameraCount: 0, message: 'Kameralupa puuttuu.'};
    const complete = {status: 'ok', permissionState: 'granted', appVersionName: '1.2', appVersionCode: 3,
      device: {manufacturer: 'TESTI', model: 'NG', androidVersion: '15', sdk: 35}, cameraCount: 1,
      stability: {capturedAt: 123, arAvailability: 'supported_installed', arStatus: 'tracking', arTracking: 'tracking', arHit: 'plane', arDepth: 'unsupported', cameraStatus: 'ERROR', cameraError: 'Kameranäkymää ei voitu avata.', cameraStartMs: 214, arVertical: 2, arOther: 1, memory: {appHeapUsedBytes: 1200, appHeapAllocatedBytes: 2400, appHeapMaxBytes: 4800, deviceAvailableBytes: 9600, deviceLowMemory: false}},
      cameras: [{id: '0', status: 'reported', facing: 'back', hardwareLevel: 'full', missingFields: [],
        physicalSensorSizeMm: {width: 5.6, height: 4.2}, pixelArray: {width: 4000, height: 3000},
        focalLengthsMm: [4.1], apertures: [1.8], zoomRange: {min: 1, max: 4},
        videoResolutions: [{width: 1920, height: 1080}], frameRateRanges: [{min: 15, max: 30}], physicalIds: []}]};
    window.__copied = '';
    window.localStorage.setItem('ng.ui.03', JSON.stringify({theme: 'dark', font: '18', brightness: 90, brand: true, left: false, token: 'SENSITIVE_TEST_VALUE'}));
    window.__setCameraMode = (next) => { mode = next; };
    Object.defineProperty(navigator, 'clipboard', {value: {writeText: async (value) => { window.__copied = value; }}});
    window.Capacitor = {Plugins: {CameraDiagnostics: {
      getDiagnostics: async () => mode === 'denied' ? denied : complete,
      refresh: async () => mode === 'denied' ? denied : complete,
      requestPermission: async () => { mode = 'complete'; return complete; }
    }}};
  });
  await page.goto('/ng/www/diagnostics.html');
  await expect(page.locator('#status')).toContainText('Kameralupaa ei myönnetty');
  await page.evaluate(() => window.__setCameraMode('complete'));
  await page.context().setOffline(true);
  await page.getByRole('button', {name: 'Päivitä kameratiedot'}).click();
  await expect(page.locator('#status')).toContainText('Valmis');
  const preview = await page.locator('#report-preview').inputValue();
  await expect(page.locator('#report-preview')).toHaveValue(/Paikallinen yhteensopivuus- ja virhetila/);
  await expect(page.locator('#report-preview')).toHaveValue(/Tilaotoksen aika:/);
  await expect(page.locator('#report-preview')).toHaveValue(/Yhteys: offline-tila/);
  await expect(page.locator('#report-preview')).toHaveValue(/Asetukset:.*teema tumma/);
  await expect(page.locator('#report-preview')).toHaveValue(/Asetukset:.*tekstikoko 18/);
  await expect(page.locator('#report-preview')).toHaveValue(/Asetukset:.*kirkkaus 90/);
  await expect(page.locator('#report-preview')).toHaveValue(/Asetukset:.*sovelluksen nimi näkyvissä/);
  await expect(page.locator('#report-preview')).toHaveValue(/Asetukset:.*valikko oikealla/);
  await expect(page.locator('#report-preview')).toHaveValue(/ARCore-saatavuus: tuettu ja asennettu/);
  await expect(page.locator('#report-preview')).toHaveValue(/Kamera-tila: virhe/);
  await expect(page.locator('#report-preview')).toHaveValue(/Kameran viimeisin virhe: Kameranäkymää ei voitu avata\./);
  await expect(page.locator('#report-preview')).toHaveValue(/AR-pystypinnat: 2/);
  await expect(page.locator('#report-preview')).toHaveValue(/Sovelluksen heap käytössä: 1200 tavua/);
  await expect(page.locator('#report-preview')).not.toContainText('SENSITIVE_TEST_VALUE');
  await page.getByRole('button', {name: 'Kopioi raportti'}).click();
  await expect.poll(() => page.evaluate(() => window.__copied)).toBe(preview);
  await page.evaluate(() => { document.dispatchEvent(new Event('visibilitychange')); });
  await expect(page.locator('#report-preview')).toHaveValue(preview);
});

test('@characterization NG camera diagnostics stays offline, labels read errors and retries to success', async ({page}) => {
  await page.addInitScript(() => {
    let failed = true;
    const response = () => failed ? {status: 'partial', permissionState: 'granted', cameraCount: 2, cameras: [
      {id: '0', status: 'unavailable', error: 'Tietoja ei voitu lukea.', errorType: 'read', missingFields: []},
      {id: '1', status: 'reported', facing: 'back', hardwareLevel: 'limited', missingFields: ['Aukot (ei saatavilla)'], physicalIds: []}
    ]} : {status: 'ok', permissionState: 'granted', cameraCount: 2, cameras: [
      {id: '0', status: 'reported', facing: 'back', hardwareLevel: 'full', missingFields: [], physicalIds: []},
      {id: '1', status: 'reported', facing: 'front', hardwareLevel: 'limited', missingFields: [], physicalIds: []}
    ]};
    window.__retry = () => { failed = false; };
    window.Capacitor = {Plugins: {CameraDiagnostics: {getDiagnostics: async () => response(), refresh: async () => response()}}};
  });
  await page.goto('/ng/www/diagnostics.html');
  await page.context().setOffline(true);
  await expect(page.locator('#network')).toContainText('offline-tilassa');
  await expect(page.locator('#cameras')).toContainText('Lukuvirhe');
  await expect(page.locator('#cameras')).toContainText('Aukot (ei saatavilla)');
  await expect(page.locator('#report-preview')).toHaveValue(/lukuvirhe/);
  await page.evaluate(() => window.__retry());
  await page.getByRole('button', {name: 'Päivitä kameratiedot'}).click();
  await expect(page.locator('#status')).toContainText('Valmis');
  await expect(page.locator('#cameras')).not.toContainText('Lukuvirhe');
});

test('@characterization NG camera diagnostics ignores delayed permission after a newer resume refresh and re-enables actions', async ({page}) => {
  await page.addInitScript(() => {
    let mode = 'old'; let resolvePermission;
    const old = {status: 'partial', permissionState: 'prompt', cameraCount: 1, cameras: [{id: 'old', status: 'reported', missingFields: []}]};
    const fresh = {status: 'ok', permissionState: 'granted', cameraCount: 1, cameras: [{id: 'fresh', status: 'reported', missingFields: []}]};
    window.__fresh = () => { mode = 'fresh'; };
    window.__resolvePermission = () => resolvePermission(old);
    window.Capacitor = {Plugins: {CameraDiagnostics: {
      getDiagnostics: async () => mode === 'fresh' ? fresh : old,
      refresh: async () => mode === 'fresh' ? fresh : old,
      requestPermission: () => new Promise((resolve) => { resolvePermission = resolve; })
    }}};
  });
  await page.goto('/ng/www/diagnostics.html');
  await page.getByRole('button', {name: 'Salli kameratietojen luku'}).click();
  await page.evaluate(() => window.__fresh());
  await page.evaluate(() => { Object.defineProperty(document, 'visibilityState', {value: 'visible', configurable: true}); document.dispatchEvent(new Event('visibilitychange', {bubbles: true})); });
  await expect(page.locator('#cameras')).toContainText('fresh');
  await page.evaluate(() => window.__resolvePermission());
  await expect(page.locator('#cameras')).toContainText('fresh');
  await expect(page.getByRole('button', {name: 'Päivitä kameratiedot'})).toBeEnabled();
  await expect(page.locator('#permission')).toBeEnabled();
});
