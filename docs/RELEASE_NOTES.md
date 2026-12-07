# Pro milestone release notes

## 0.5.0 Android pilot

GitHub release v0.5.0 packages commit 2ab1add, version code 6. All 45 Android 15 instrumentation tests, 27 JVM tests, 32 backend tests and one web dashboard test passed. The debug APK is 33,754,803 bytes and its SHA-256 is `ade4b7a0bdab69190cfd18a75d69a422ee8476e8d4db8db85b6f42c421dcfa82`. Android requires a separate device or removal of the existing package, because the 0.4.0 and 0.5.0 debug certificates differ. Use a separate device or emulator to retain 0.4.0 drafts.

The emulator decoded rendered frames and AAC audio, measured source audio and mute levels, rendered the 49-effect GPU catalog, and exercised project restoration, typography, opacity masks, nested sequences and animation. Live production tests covered Auth, cloud revisions, role isolation and missing-provider outcomes. Live model output, sustained 10,000-user traffic and physical-device endurance remain unverified.

[Download APK](https://github.com/vjay136/nexora_edits/releases/download/v0.5.0/Nexora-Edits-Pro-0.5.0-debug.apk) · [Android CI](https://github.com/vjay136/nexora_edits/actions/runs/47766746391) · [Backend and web CI](https://github.com/vjay136/nexora_edits/actions/runs/47766746385)

Baseline refers to the tagged 0.3.0 studio. The Pro development work evolves the existing native app with new grading, motion, export, and project recovery paths. Refer to the candidate's CI reports before treating any change as release-tested. The Pro work does not activate payments.

### Production database deployment

- Add motion project metadata, automatically snapshot changed project documents and make historical entries read-only to clients.
- Add revision-aware save and restore RPCs with conflict reporting.
- Seed a beta configuration permitting all implemented editing tools and exports without a required watermark.

Three local SQL tests passed, including backward-compatible saves, motion history, restore, two-user isolation and a 10,000-account entitlement fixture. The production migration was applied to fjxoaibaoenbigncqtxr. Two temporary accounts verified revisioned motion saves, stale-write rejection, restore and isolation.

### Research and release evidence

The source audit records seven reference repositories, exact revisions, license distinctions and compatibility considerations. No reference implementation or asset was copied. Check the candidate build, test report and APK checksum before publishing. [Open-source audit](OPEN_SOURCE_RESEARCH.md) · [Implementation matrix](FEATURE_IMPLEMENTATION_MATRIX.md) · [Versioned changelog](../CHANGELOG.md)

## Verified Pro development APK

Commit `8531342` built Nexora Edits Pro 0.4.0 (version code 5). The debug package is `com.nexora.edits.pro`. It installs alongside the 0.3.0 pilot and has its own Android app data.

The API 35 emulator passed 33 instrumentation tests. The JVM suite passed 19 tests, the backend suite passed 29, and the web dashboard passed its browser flow. The media checks cover decoded output, timed overlays, freeze frames, keyframes, audio, rendered GIFs, photo brushes and typography. Five instrumented queue tests cover saved output and cancellation. The APK is 33,394,315 bytes. SHA-256 is `a2b68f9008341ee48ef1221c4c7c01c02dcac17c243e0ef7102e276e42695fe8`.

[Android verification and artifact](https://github.com/vjay136/nexora_edits/actions/runs/47746968259) · [Backend and browser verification](https://github.com/vjay136/nexora_edits/actions/runs/47746968241) · [Remaining product acceptance work](PRO_SPEC_COVERAGE.md)
