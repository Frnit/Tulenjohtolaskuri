(function attachReleaseMetadata(global) {
    'use strict';

    const assets = Object.freeze([
        './',
        './index.html',
        './ar.html',
        './manifest.json',
        './icon.png',
        './readme.txt',
        './docs/pwa-offline.md',
        './src/pwa/release.js',
        './src/pwa/client.js',
        './src/adapters/storage.js',
        './src/adapters/geolocation.js',
        './src/adapters/orientation.js',
        './src/adapters/camera.js',
        './src/persistence/repository.js',
        './src/app/errors.js',
        './src/app/state.js',
        './src/domain/targets.js',
        './src/domain/coordinates.js',
        './src/ui/safe-dom.js'
    ]);
    const swBuildId = '0.3.4-build.1';
    const release = Object.freeze({
        releaseVersion: '0.3.4',
        commitSha: '3bb2241549fcc3f3d9bd56f9d0bc4b55936f0628',
        appVersion: '0.3.4',
        swBuildId,
        cacheName: `tjl-core-${swBuildId}`,
        assetManifestVersion: '3',
        storageSchemaVersion: 1,
        rollbackTarget: '3628315b5a4d20201df765bc24e1f3c2f74f3820',
        assets
    });

    global.TJL_RELEASE = release;
    const namespace = global.TJL = global.TJL || {};
    namespace.release = release;
})(typeof self !== 'undefined' ? self : window);
