# Engineering status

The table records the scope of the Android pilot and the coverage that still needs testing.

| Area | Implemented in source | Outstanding acceptance work |
| --- | --- | --- |
| Photo | Import, adjustable color, crop, rotate, flip, presets, captions, composited layers, preview and JPEG/PNG export | Full catalog including masking, retouching, LUTs, curves, batch and lens correction |
| Video | Sequenced clips, trim, split, rearrangement, audio, picture-in-picture, titles, preview and MP4 | Full keyframe/transition/effect catalog, advanced audio processing and physical device/codec coverage |
| Projects | Local atomic saves, undo/redo, recent drafts, metadata sync, media library | Cross-device media restoration, crash recovery during background rendering |
| AI | Validated edit commands, confirmation, image and video provider adapters | Live provider credentials, real inference quality, outage and concurrency acceptance |
| Accounts | Email/password, verification, recovery, profile management | Fresh Brevo delivery and recovery timing across mailbox providers |
| Web | Landing page, project dashboard, operator route | Broader browser, accessibility and concurrent-session testing |
| Pilot | Rate and storage controls, private buckets and Free plan | Representative 10,000-user workload, quota sizing, accessibility and device/codec coverage |

GitHub Actions publishes the test reports and build artifacts for each verified revision. Provider HTTP contract tests use controlled responses. Pixel and timeline tests run against Android media APIs. A passing workflow covers the cases in that revision only.

The 0.3.0 workspace keeps the image or video monitor visible while the tool panel scrolls. The portrait tool dock and landscape split view were informed by the [Final Cut Pro for iPad edit screen](https://support.apple.com/guide/final-cut-pro-ipad/customize-the-edit-screen-dev8b472bcb8/ipados). Photo zoom and original comparison follow familiar [Lightroom mobile gestures](https://helpx.adobe.com/lightroom/mobile/get-started/gesture-controls-in-lightroom-for-mobile.html). Hosted authorization, provider availability, model licenses and capacity estimates are recorded in [AI model options](docs/AI_MODEL_OPTIONS.md).
