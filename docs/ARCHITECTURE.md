# Architecture

The app runs on Android API 29 and later. Kotlin and Compose provide the studio UI. Gradle builds two modules. The web dashboard and cloud functions deploy independently.

| Component | Responsibility and boundary |
| --- | --- |
| `:core:editing` | JVM data classes and deterministic operations for edits, clip timing, keyframes, grading, undo and redo. No Android context or network access. |
| `:app` | Compose screens own ephemeral tool state. StudioModel coordinates project state. Projects persists JSON in app-private storage. The Android media layer resolves source URIs and uses Bitmap, Canvas, ExoPlayer, Transformer and MediaStore. |
| `supabase/` | Auth, RLS-protected Postgres tables, private buckets, quotas and Edge Functions. The server handles provider credentials and account administration. |
| `web/` | Next.js public site, authenticated project/account dashboard and separate operator portal. The database and gateway verify access to aggregate metrics and credentials. |

### Project and media lifecycle

Picker grants allow the app to reopen selected documents. A committed edit changes a project document and writes an atomic local save. A rendered export goes into a new MediaStore object. Cloud sync explicitly sends project metadata. Restoring the document on another device also requires accessible source media. Provider inputs are submitted only through the corresponding user action.

### Cloud revisions for the Pro milestone

The deployed project-history migration accepts `motion` alongside `photo` and `video`, records a baseline for existing projects, and captures changed title, kind and document rows on save. Previously stored snapshots retain their original content. Client roles may read their own revisions. The database inserts revisions and prevents client edits to history. Restoring a prior snapshot appends a revision when it changes the current document.

`save_studio_project_revision` accepts an expected revision. Use zero to create, or the latest known revision to update. A stale write returns HTTP 409. `restore_studio_project_revision` requires both a target and an expected revision. The older `save_studio_project` entry point remains compatible and acquires automatic history after migration, but cannot guard a caller against stale overwrites. The hosted Nexora Edits project runs the Pro migration. Earlier hosted schema versions reject motion projects.

### Architectural tradeoffs

Local atomic JSON avoids migrating functioning draft formats and keeps editing available without sign-in. Hilt, Room, DataStore and WorkManager are future candidates for dependency injection, indexed media catalogs, preferences and durable background exports. Introduce a module when it owns a measurable responsibility and test boundary. [Rendering engine](RENDERING_ENGINE.md) · [Export pipeline](EXPORT_PIPELINE.md)

Android negotiates support through studio_sync_status. On the previous schema, new projects use inserts and updates match the saved timestamp. On the Pro schema, saves and restores check revisions. Bookmarks use the authenticated account ID and project ID. Loading metadata requires source references that this device already knows.
