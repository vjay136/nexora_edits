# Test coverage

| Suite | Command from repository root | Evidence |
| --- | --- | --- |
| JVM editing logic | `./gradlew :core:editing:test` | Clip arithmetic, command validation, interpolation and undo/redo. |
| Android media and UI | `./gradlew connectedDebugAndroidTest` on API 29+ | Picker/navigation, photo pixels and layers, saved edits, mixed audio, MP4 export, seek and preview behavior. Compare each candidate's generated instrumentation report. |
| PostgreSQL and AI gateway | `npm ci --prefix supabase/tests` then `npm test --prefix supabase/tests` | Executes all migrations on disposable PGlite; checks RLS, entitlements, quotas, guarded operations and provider HTTP contracts. Hosted service behavior needs separate tests. |
| Web | `npm ci --prefix web`, `npm run build --prefix web`; run `node --test tests/dashboard.mjs` from web with ChromeDriver available | Real browser interaction with fixture API responses, including operator access denials. |
| Packaging | `./gradlew assembleDebug bundleRelease` | Produces an installable debug APK and release bundle candidate. Verify signing identity and checksums before distribution. |

The Pro backend run passed 32 tests, including three transcription contract tests. All three database tests passed, covering 10,000 synthetic accounts, owner isolation, motion documents, conflict detection, immutable revision history and restore. The 10,000-account test exercises provisioning and isolation on a single database fixture. Simultaneous mobile traffic requires a separate load test.

The Android 15 emulator at commit `8531342` passed all 33 tests, including five real WorkManager exports, three cloud client tests and two motion/recovery tests. All 19 JVM tests passed. [CI run and individual test report](https://github.com/vjay136/nexora_edits/actions/runs/47746968259)

The production project `fjxoaibaoenbigncqtxr` matched all ten migrations on 7 December 2026. Two temporary verified accounts exercised motion project creation, edits, conflict detection (409), owner-only history, cross-account restore denial (404), and restoration of the original document as revision 3. Android-compatible status reported revision 3. Hosted ai-plan version 4 rejected unsigned requests (401), invalid clip and reference-image inputs (400), and a non-admin operator request (403). Image status returned 200. Both accounts were signed out, deleted and confirmed absent. A subsequent aggregate check found zero configured providers. Valid clip plans returned 409. Hosted ai-plan version 5 rejected unsigned transcription requests (401) and malformed audio (400). A valid synthetic WAV from another temporary verified account returned the expected missing-provider response (409). The account was removed. No inference or paid generation was invoked. The named operator had a confirmed email, had signed in and held the server-managed admin role. Fresh signup and recovery message delivery to an inbox remain unverified.

| Device coverage | Status |
| --- | --- |
| API 35 x86_64 emulator | CI baseline for Android media and UI regression. |
| Low-memory API 29 physical handset | Open. Verify bitmap bounds, disk pressure and encoder fallback. |
| Mid-range handset and tablet | Open. Verify orientation, export duration, touch targets and sustained playback. |
| High-end hardware | Open. Verify supported HEVC/AV1 combinations, 4K, heat and HDR behavior independently. |

[Android CI](../.github/workflows/android.yml) · [Backend and web CI](../.github/workflows/backend-web.yml) · [Historical milestones](../CHANGELOG.md)
