# Nexora Edits Pro

Nexora is a native Android photo and video editing studio. Open the root project in Android Studio using JDK 17 and Android SDK 35. Android 10 or later is required. Local editing is available offline. Cloud sync and AI require a verified Supabase account and a configured backend.

The 0.6.0 debug pilot installs alongside 0.5.0. To transfer a draft, select **Back up with source media** in 0.5.0 and **Workspace → Restore bundle** in 0.6.0. Android isolates drafts and sessions between the two apps. CI debug signing can differ between builds. Keep the prior installation on a device containing your only copy of a draft. Import source media through the system picker. The release build retains the original application ID. [Pro specification coverage](docs/PRO_SPEC_COVERAGE.md)

## Build

Run `./gradlew :core:editing:test assembleDebug bundleRelease`. On Windows use `gradlew.bat`. The debug APK is generated in `app/build/outputs/apk/debug/`. The release bundle needs a private release signing configuration before distribution. The Android verification workflow builds both packages and runs instrumented tests on an API 35 emulator.

## Project layout

| Directory | Purpose |
| --- | --- |
| app | Compose UI, project persistence, media import, preview, export, cloud and AI client |
| core/editing | Edit commands, clip bounds and undo history |
| supabase/migrations | Tables, RLS, private storage, quotas, sync and provider configuration |
| supabase/functions | Authenticated AI and account endpoints |
| supabase/templates | Brevo-delivered Supabase Auth emails |
| supabase/tests | SQL integration and provider contract tests |
| web | Next.js project dashboard and separate operator interface |
| .github/workflows | Android, database, AI and web verification |

## Pilot configuration

Follow [the database and SMTP instructions](supabase/README.md) and [the AI provider guide](docs/AI.md). Image routing, model licenses and hardware estimates are documented in [the model comparison](docs/AI_MODEL_OPTIONS.md). Run backend tests with `npm ci --prefix supabase/tests` and `npm test --prefix supabase/tests`. Run the web project with `npm ci --prefix web` and `npm run dev --prefix web`.

Projects autosave edits locally. Cloud sync saves editing metadata. MediaStore exports appear in the Pictures or Movies Nexora Edits album. All accounts use the Free plan. Payment collection is disabled.
