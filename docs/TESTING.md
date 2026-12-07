# Test coverage

## 0.7.0 Android studio redesign

Release commit `3d1effc` passed 80 Android 15 instrumentation tests and 35 JVM tests with zero failures or skips. The backend and web checks passed on the same commit. New checks exercise the 320 dp account form, the Create menu, video project settings, the studio tour, and a 61-effect GPU thumbnail library. The photo editor test applies the Neon typography preset and checks that multiline text and rendering properties survive. Screenshots from the emulator accompany the tagged release. Physical-device coverage and live AI provider availability remain separate from this UI verification.

[Android run](https://github.com/vjay136/nexora_edits/actions/runs/47785437901) · [Backend and web run](https://github.com/vjay136/nexora_edits/actions/runs/47785437894)

## 0.6.0 Android pilot

Release commit `ea4591b` passed 77 Android 15 instrumentation tests, 35 editing-engine JVM tests, 33 database and gateway tests, and one web dashboard test. There were zero failed or skipped Android tests. Phone layout cases exercised a 240 dp photo inspector, a 300 dp workspace at 165% text, and a 320 dp video editor at 125% text. Device tests decoded exported H.264 frames, AAC audio, gallery images, GIFs and extracted WAV samples.

The debug APK is 34,689,356 bytes. Its SHA-256 is `bb885a3ca8c05346857133327558bab32a34d1f19234b86174a32fe7a922e707`. Version code 7 uses the separate debug application ID `com.nexora.edits.pro.pilot06`. Source bundles can transfer drafts from 0.5.0. Live model output, physical-device performance and 10,000-user concurrency remain unverified. The coverage tracker records 433 implemented, 162 partial and 194 open capabilities. Each implemented row identifies a reachable path. The automated suites exercise groups of related capabilities.

[Android test run](https://github.com/vjay136/nexora_edits/actions/runs/47780785590) · [Backend and web test run](https://github.com/vjay136/nexora_edits/actions/runs/47780785755)

## 0.6.0 cloud and operator acceptance

The PostgreSQL and gateway suite passed 33 tests. A synthetic private project ZIP on the production project passed owner upload, ordered listing, byte-identical SHA-256 download and deletion. A separate ordinary account could neither list nor download it. The support-request check passed submission, replay idempotence, owner listing, cross-account isolation and operator denial. Each test removed and verified the absence of its temporary accounts. Local PostgreSQL tests also checked operator replies, immutable ticket resolution, private notifications, permitted read-state updates and service-only audit records.

The Chrome dashboard suite exercised support submission, read-state changes and operator replies with fixture responses. It checked provider fields at 320, 390 and 1024 CSS pixels and tested origin and session rejection on the real Next.js provider proxy. The administrative portal runs locally on the operator machine. This does not establish availability of a public portal.
## 0.5.0 Android pilot

GitHub release v0.5.0 packages commit 2ab1add, version code 6. All 45 Android 15 instrumentation tests, 27 JVM tests, 32 backend tests and one web dashboard test passed. The debug APK is 33,754,803 bytes and its SHA-256 is `ade4b7a0bdab69190cfd18a75d69a422ee8476e8d4db8db85b6f42c421dcfa82`. Android requires a separate device or removal of the existing package, because the 0.4.0 and 0.5.0 debug certificates differ. Use a separate device or emulator to retain 0.4.0 drafts.

The emulator decoded rendered frames and AAC audio, measured source audio and mute levels, rendered the 49-effect GPU catalog, and exercised project restoration, typography, opacity masks, nested sequences and animation. Live production tests covered Auth, cloud revisions, role isolation and missing-provider outcomes. Live model output, sustained 10,000-user traffic and physical-device endurance remain unverified.

[Download APK](https://github.com/vjay136/nexora_edits/releases/download/v0.5.0/Nexora-Edits-Pro-0.5.0-debug.apk) · [Android CI](https://github.com/vjay136/nexora_edits/actions/runs/47766746391) · [Backend and web CI](https://github.com/vjay136/nexora_edits/actions/runs/47766746385)

| Suite | Command from repository root | Evidence |
| --- | --- | --- |
| JVM editing logic | `./gradlew :core:editing:test` | Clip arithmetic, command validation, interpolation and undo/redo. |
| Android media and UI | `./gradlew connectedDebugAndroidTest` on API 29+ | Picker/navigation, photo pixels and layers, saved edits, mixed audio, MP4 export, seek and preview behavior. Compare each candidate's generated instrumentation report. |
| PostgreSQL and AI gateway | `npm ci --prefix supabase/tests` then `npm test --prefix supabase/tests` | Executes all migrations on disposable PGlite; checks RLS, entitlements, quotas, guarded operations and provider HTTP contracts. Hosted service behavior needs separate tests. |
| Web | `npm ci --prefix web`, `npm run build --prefix web`; run `node --test tests/dashboard.mjs` from web with ChromeDriver available | Real browser interaction with fixture API responses, including operator access denials. |
| Packaging | `./gradlew assembleDebug bundleRelease` | Produces an installable debug APK and release bundle candidate. Verify signing identity and checksums before distribution. |

The Pro backend run passed 32 tests, including three transcription contract tests. All three database tests passed, covering 10,000 synthetic accounts, owner isolation, motion documents, conflict detection, immutable revision history and restore. The 10,000-account test exercises provisioning and isolation on a single database fixture. Simultaneous mobile traffic requires a separate load test.

The Android 15 emulator at commit `8531342` passed all 33 tests, including five real WorkManager exports, three cloud client tests and two motion/recovery tests. All 19 JVM tests passed. [CI run and individual test report](https://github.com/vjay136/nexora_edits/actions/runs/47746968259)

The production project `fjxoaibaoenbigncqtxr` matched all ten migrations on 7 December 2026. Two temporary verified accounts exercised motion project creation, edits, conflict detection (409), owner-only history, cross-account restore denial (404), and restoration of the original document as revision 3. Android-compatible status reported revision 3. Hosted ai-plan version 4 rejected unsigned requests (401), invalid clip and reference-image inputs (400), and a non-admin operator request (403). Image status returned 200. Both accounts were signed out, deleted and confirmed absent. A subsequent aggregate check found zero configured providers. Valid clip plans returned 409. Hosted ai-plan version 5 rejected unsigned transcription requests (401) and malformed audio (400). A valid synthetic WAV from another temporary verified account returned the expected missing-provider response (409). The account was removed. No inference or paid generation was invoked. The named operator had a confirmed email, had signed in and held the server-managed admin role. The operator mailbox contained two “Verify your Nexora Edits email” messages on 7 December at 02:15 and 02:16 UTC and a password recovery message at 03:21 UTC. The verification email included Brevo delivery identifiers. This confirms historical delivery to that mailbox. The deployment smoke test sent no additional emails.

| Device coverage | Status |
| --- | --- |
| API 35 x86_64 emulator | CI baseline for Android media and UI regression. |
| Low-memory API 29 physical handset | Open. Verify bitmap bounds, disk pressure and encoder fallback. |
| Mid-range handset and tablet | Open. Verify orientation, export duration, touch targets and sustained playback. |
| High-end hardware | Open. Verify supported HEVC/AV1 combinations, 4K, heat and HDR behavior independently. |

The API 35 emulator passed all 11 photo instrumentation cases in the December 7 responsive-editor run. Three layer-mask cases checked transform tracking, clipping to a masked layer and restored PNG pixels. The 240 dp inspector test checked wrapped controls and numeric entry. The run also verified brush gestures, project restoration, typography and gallery output. A separate motion assertion failed in that run. [Test run and reports](https://github.com/vjay136/nexora_edits/actions/runs/47776006300)

[Android CI](../.github/workflows/android.yml) · [Backend and web CI](../.github/workflows/backend-web.yml) · [Historical milestones](../CHANGELOG.md)

The later API 35 run passed all 12 photo instrumentation cases, including a selective-blur sample across a black/white edge and export with grain and fade. [Test reports](https://github.com/vjay136/nexora_edits/actions/runs/47776911356)

Two primary-grading JVM tests verify all 256 neutral gray inputs, alpha preservation and known output values. At code value 64, gamma 2 produces 128. Gain 1.5 maps 128 to 192, and lift 0.25 maps black to 64 while leaving white at 255. The shadow and highlight wheels independently tint opposite ends of a gray ramp. Away from channel clipping, their measured weighted luma differs by less than one code value.

All 14 photo instrumentation cases passed on Android 15 in the eyedropper build, with zero skipped. The tests sampled rendered RGB and alpha, rejected letterbox touches, applied a sample to a layer, toggled the original preview, reset exposure, and checked a quantized slider. They also covered editable three-way grading and output from all four portrait brushes. Portrait protection was tested on synthetic pixel fixtures. Physical-device testing across a representative set of portraits is outstanding. [Individual test reports](https://github.com/vjay136/nexora_edits/actions/runs/47779816831)
