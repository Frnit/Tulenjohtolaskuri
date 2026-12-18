(function attachCameraAdapter(global) {
    'use strict';

    const namespace = global.TJL = global.TJL || {};

    namespace.createCameraAdapter = function createCameraAdapter(options) {
        const settings = options || {};
        const environment = settings.environment || global;
        const video = settings.video || null;
        const listeners = new Set();
        const supported = Boolean(environment.navigator && environment.navigator.mediaDevices && environment.navigator.mediaDevices.getUserMedia);
        let stream = null;
        let activeTrack = null;
        let trackEndedHandler = null;
        let permissionStatus = null;
        let permissionChangeHandler = null;
        let permissionQueryToken = 0;
        let startToken = 0;
        let state = {
            availability: supported ? (environment.isSecureContext === false ? 'insecure-context' : 'available') : 'unavailable',
            permission: supported ? 'unknown' : 'unsupported',
            status: 'idle',
            connection: 'idle',
            value: null,
            diagnostics: {
                resolution: {width: null, height: null},
                frameRate: null
            },
            observedAt: null,
            error: null,
            fallback: 'manual-workflow'
        };

        function snapshot() {
            return Object.assign({}, state);
        }

        function publish(changes) {
            state = Object.assign({}, state, changes);
            const current = snapshot();
            listeners.forEach(listener => listener(current));
            return current;
        }

        function createError(kind, code, cause) {
            return namespace.createAppError({
                kind,
                code,
                source: 'camera',
                recoverable: true,
                messageKey: kind === 'permission-denied' ? 'camera-denied' : 'camera-unavailable',
                cause
            });
        }

        function release(mediaStream) {
            if (!mediaStream || !mediaStream.getTracks) return;
            mediaStream.getTracks().forEach(track => {
                try { track.stop(); } catch (_error) {}
            });
        }

        function emptyDiagnostics() {
            return {resolution: {width: null, height: null}, frameRate: null};
        }

        function detachTrack() {
            if (!activeTrack || !trackEndedHandler) {
                activeTrack = null;
                trackEndedHandler = null;
                return;
            }
            if (typeof activeTrack.removeEventListener === 'function') {
                try { activeTrack.removeEventListener('ended', trackEndedHandler); } catch (_error) {}
            }
            activeTrack = null;
            trackEndedHandler = null;
        }

        function detachPermissionStatus() {
            if (!permissionStatus || !permissionChangeHandler) {
                permissionStatus = null;
                permissionChangeHandler = null;
                return;
            }
            if (typeof permissionStatus.removeEventListener === 'function') {
                try { permissionStatus.removeEventListener('change', permissionChangeHandler); } catch (_error) {}
            } else if (permissionStatus.onchange === permissionChangeHandler) {
                permissionStatus.onchange = null;
            }
            permissionStatus = null;
            permissionChangeHandler = null;
        }

        function handleTrackEnded() {
            if (!stream) return snapshot();
            startToken += 1;
            const endedStream = stream;
            detachTrack();
            release(endedStream);
            stream = null;
            if (video) {
                try { video.srcObject = null; } catch (_error) {}
            }
            const error = createError('missing-sensor', 'ERR-CAMERA-ENDED-001');
            const result = publish({permission: 'unknown', status: 'error', connection: 'ended', diagnostics: emptyDiagnostics(), error});
            refreshPermissionState();
            return result;
        }

        function handlePermissionChange(nextPermission) {
            if (nextPermission === 'granted') return publish({permission: 'granted'});
            if (nextPermission !== 'denied') return snapshot();
            startToken += 1;
            const revokedStream = stream;
            detachTrack();
            release(revokedStream);
            stream = null;
            if (video) {
                try { video.srcObject = null; } catch (_error) {}
            }
            const error = createError('permission-denied', 'ERR-CAMERA-DENIED-001');
            return publish({permission: 'denied', status: 'error', connection: 'ended', diagnostics: emptyDiagnostics(), observedAt: null, error});
        }

        function refreshPermissionState() {
            const permissions = environment.navigator && environment.navigator.permissions;
            if (!permissions || typeof permissions.query !== 'function') return;
            const queryToken = ++permissionQueryToken;
            detachPermissionStatus();
            Promise.resolve().then(() => permissions.query({name: 'camera'})).then(permissionRecord => {
                if (!permissionRecord || queryToken !== permissionQueryToken) return;
                const nextPermission = permissionRecord.state;
                handlePermissionChange(nextPermission);
                permissionStatus = permissionRecord;
                permissionChangeHandler = () => {
                    handlePermissionChange(permissionRecord.state);
                };
                if (typeof permissionStatus.addEventListener === 'function') permissionStatus.addEventListener('change', permissionChangeHandler);
                else permissionStatus.onchange = permissionChangeHandler;
            }).catch(() => {});
        }

        function attachTrack(mediaStream) {
            const tracks = mediaStream && typeof mediaStream.getVideoTracks === 'function'
                ? mediaStream.getVideoTracks() || []
                : [];
            activeTrack = tracks[0] || null;
            if (!activeTrack || typeof activeTrack.addEventListener !== 'function') return;
            trackEndedHandler = () => handleTrackEnded();
            try { activeTrack.addEventListener('ended', trackEndedHandler); } catch (_error) {}
        }

        function finitePositive(value) {
            return Number.isFinite(Number(value)) && Number(value) > 0 ? Number(value) : null;
        }

        function readDiagnostics() {
            const track = activeTrack || (stream && typeof stream.getVideoTracks === 'function'
                ? stream.getVideoTracks()[0]
                : null);
            let settings = {};
            if (track && typeof track.getSettings === 'function') {
                try { settings = track.getSettings() || {}; } catch (_error) {}
            }
            const width = finitePositive(settings.width) || finitePositive(video && video.videoWidth);
            const height = finitePositive(settings.height) || finitePositive(video && video.videoHeight);
            return {
                resolution: {width, height},
                frameRate: finitePositive(settings.frameRate)
            };
        }

        function refreshDiagnostics() {
            if (activeTrack && activeTrack.readyState === 'ended') return handleTrackEnded();
            return publish({diagnostics: stream ? readDiagnostics() : emptyDiagnostics()});
        }

        async function start() {
            if (stream && state.connection === 'active') return {ok: true, state: snapshot()};
            if (stream) {
                detachTrack();
                detachPermissionStatus();
                release(stream);
                stream = null;
            }
            if (state.status === 'starting') return {ok: true, state: snapshot()};
            if (state.availability !== 'available') {
                const error = createError('missing-sensor', 'ERR-CAMERA-UNAVAILABLE-001');
                return {ok: false, error, state: publish({status: 'error', connection: 'unavailable', diagnostics: emptyDiagnostics(), error})};
            }

            const token = ++startToken;
            publish({status: 'starting', connection: 'starting', diagnostics: emptyDiagnostics(), error: null});
            try {
                const acquired = await environment.navigator.mediaDevices.getUserMedia(
                    settings.constraints || {video: {facingMode: 'environment'}}
                );
                if (token !== startToken) {
                    release(acquired);
                    return {ok: false, state: snapshot()};
                }
                stream = acquired;
                attachTrack(stream);
                if (video) video.srcObject = stream;
                const result = {
                    ok: true,
                    state: publish({permission: 'granted', status: 'active', connection: 'active', diagnostics: readDiagnostics(), observedAt: new Date().toISOString(), error: null})
                };
                refreshPermissionState();
                return result;
            } catch (cause) {
                detachTrack();
                release(stream);
                stream = null;
                if (video) {
                    try { video.srcObject = null; } catch (_error) {}
                }
                const denied = cause && (cause.name === 'NotAllowedError' || cause.name === 'SecurityError');
                const error = createError(denied ? 'permission-denied' : 'missing-sensor', denied ? 'ERR-CAMERA-DENIED-001' : 'ERR-CAMERA-START-001', cause);
                return {ok: false, error, state: publish({permission: denied ? 'denied' : state.permission, status: 'error', connection: 'unavailable', diagnostics: emptyDiagnostics(), error})};
            }
        }

        function stop() {
            startToken += 1;
            permissionQueryToken += 1;
            detachTrack();
            detachPermissionStatus();
            release(stream);
            stream = null;
            if (video) {
                try { video.srcObject = null; } catch (_error) {}
            }
            return {ok: true, state: publish({status: 'stopped', connection: 'released', diagnostics: emptyDiagnostics(), observedAt: null})};
        }

        async function freeze(frozen) {
            if (!video || !stream) return {ok: false, state: snapshot()};
            try {
                if (frozen) video.pause();
                else await video.play();
                return {ok: true, frozen: Boolean(frozen), state: snapshot()};
            } catch (cause) {
                const error = createError('missing-sensor', 'ERR-CAMERA-FREEZE-001', cause);
                return {ok: false, error, state: publish({status: 'error', error})};
            }
        }

        function subscribe(listener) {
            listeners.add(listener);
            listener(snapshot());
            return () => listeners.delete(listener);
        }

        const pagehide = () => stop();
        if (environment.addEventListener) environment.addEventListener('pagehide', pagehide);

        return Object.freeze({
            capability: snapshot,
            start,
            stop,
            freeze,
            refreshDiagnostics,
            subscribe,
            dispose() {
                stop();
                if (environment.removeEventListener) environment.removeEventListener('pagehide', pagehide);
                listeners.clear();
            }
        });
    };
})(window);
