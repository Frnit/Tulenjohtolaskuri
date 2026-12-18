# Release 0.3.4

Release candidate source: `3bb2241549fcc3f3d9bd56f9d0bc4b55936f0628`
(`release/0.3.4`).

Rollback source: `3628315b5a4d20201df765bc24e1f3c2f74f3820` (the accepted 0.3.3
application source). The published build identifier is `0.3.4-build.1`; it
advances the service-worker cache identity so installed clients receive an
explicit update prompt.

This release includes the accepted 0.3.3 startup/FOV and position-help UI,
plus a narrow AR layout correction. The default 300×210 measurement frame is
fully visible at 360×800, 390×844, 844×390 and 800×360. Portrait
result/readout sizing leaves the frame and notices separate from the
scrollable controls; landscape docks controls to the left of the frame.
Sensor startup flow, camera behavior, dimensions, calculations, coordinates
and targeting logic are unchanged.

Automated review screenshots are stored locally under
`.playwright-browsers/review-034/final-360x800.png`,
`.playwright-browsers/review-034/final-390x844.png`,
`.playwright-browsers/review-034/final-844x390.png` and
`.playwright-browsers/review-034/final-800x360.png`; they are not
physical-device evidence. Browser checks measured full frame bounds and
viewport intersection ratio 1.0 in all four viewports.

Physical Android camera permissions, installed-PWA update/orientation
behavior, background/return behavior and actual camera metadata remain to be
checked on the user's phone.
