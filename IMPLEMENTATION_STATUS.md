# Engineering status

The Android app, dashboard, and SQL migrations are under active development. The following acceptance gates govern pilot release.

| Area | Implemented in source | Outstanding acceptance work |
| --- | --- | --- |
| Photo | Import, adjustable color, crop, rotate, flip, presets, captions, composited layers, preview and JPEG/PNG export | Full catalog including masking, retouching, LUTs, curves, batch and lens correction |
| Video | Sequenced clips, trim, split, rearrangement, audio, picture-in-picture, titles, preview and MP4 | Full keyframe/transition/effect catalog, advanced audio processing, proxies and device matrix |
| Projects | Local atomic saves, undo/redo, recent drafts, metadata sync, media library | Cross-device media restoration, crash recovery during background rendering |
| AI | Validated edit commands, confirmation, image and video provider adapters | Live provider credentials, real inference quality, outage and concurrency acceptance |
| Accounts | Email/password, verification, recovery, profile management | Live Brevo delivery and hosted RLS acceptance |
| Web | Landing page, project dashboard, operator route | Hosted authentication and production permissions acceptance |
| Pilot | Rate and storage controls, private buckets and Free plan | Representative 10,000-user workload, quota sizing, accessibility and device/codec coverage |

GitHub Actions publishes the test reports and build artifacts for each verified revision. Provider HTTP contract tests use controlled responses. Pixel and timeline tests run against Android media APIs. A passing workflow covers the cases in that revision only.
