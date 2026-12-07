# Product vision

Nexora Edits is an Android studio for editing user-selected photos, clips and audio. Local tools should remain available offline, preserve source media and produce exports that match the visible edit. The beta unlocks implemented editing tools and exports for every user. Server-managed plan records reserve future pricing. Payments remain disabled.

A project moves from import to edit, preview, autosave and export. Cloud synchronization and AI operations are deliberate user actions. Provider quotas apply to requests that use external compute.

## Implementation priorities

1. Preserve edit documents across upgrades and interruptions. Make revision conflicts visible and restore an older edit safely.
2. Keep preview and export on the same timing, grading and compositing paths. Verify generated media using decoded output.
3. Extend track and layer tools with renderer support before exposing their controls. Add fixtures with known timing, color and alpha.
4. Validate physical device limits, long projects, storage pressure, cancellation and thermal behavior before expanding the beta.

[Feature matrix](FEATURE_IMPLEMENTATION_MATRIX.md) · [Architecture](ARCHITECTURE.md)
