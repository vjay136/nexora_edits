# Test coverage

| Suite | Command from repository root | Evidence |
| --- | --- | --- |
| JVM editing logic | `./gradlew :core:editing:test` | Clip arithmetic, command validation, interpolation and undo/redo. |
| Android media and UI | `./gradlew connectedDebugAndroidTest` on API 29+ | Picker/navigation, photo pixels and layers, saved edits, mixed audio, MP4 export, seek and preview behavior. Compare each candidate's generated instrumentation report. |
| PostgreSQL and AI gateway | `npm ci --prefix supabase/tests` then `npm test --prefix supabase/tests` | Executes all migrations on disposable PGlite; checks RLS, entitlements, quotas, guarded operations and provider HTTP contracts. Hosted service behavior needs separate tests. |
| Web | `npm ci --prefix web`, `npm run build --prefix web`; run `node --test tests/dashboard.mjs` from web with ChromeDriver available | Real browser interaction with fixture API responses, including operator access denials. |
| Packaging | `./gradlew assembleDebug bundleRelease` | Produces an installable debug APK and release bundle candidate. Verify signing identity and checksums before distribution. |

The Pro backend run passed 29 tests, including all three database tests, including 10,000 synthetic accounts, owner isolation, motion documents, conflict detection, immutable revision history and restore. The 10,000-account test exercises provisioning and isolation on a single database fixture. Simultaneous mobile traffic requires a separate load test.

The Android 15 emulator at commit `2db79cf` passed the real WorkManager cancellation, failure cleanup, idempotent animated GIF and MP4 audio offset/fade tests. All three cloud tests passed. The full run reported 30 passes and one failed video UI assertion. [CI run and individual test report](https://github.com/vjay136/nexora_edits/actions/runs/47745943175)

| Device coverage | Status |
| --- | --- |
| API 35 x86_64 emulator | CI baseline for Android media and UI regression. |
| Low-memory API 29 physical handset | Open. Verify bitmap bounds, disk pressure and encoder fallback. |
| Mid-range handset and tablet | Open. Verify orientation, export duration, touch targets and sustained playback. |
| High-end hardware | Open. Verify supported HEVC/AV1 combinations, 4K, heat and HDR behavior independently. |

[Android CI](../.github/workflows/android.yml) · [Backend and web CI](../.github/workflows/backend-web.yml) · [Historical milestones](../CHANGELOG.md)
