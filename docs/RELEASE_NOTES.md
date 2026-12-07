# Pro milestone release notes

Baseline refers to the tagged 0.3.0 studio. The Pro development work evolves the existing native app with new grading, motion, export, and project recovery paths. Refer to the candidate's CI reports before treating any change as release-tested. The Pro work does not activate payments.

### Database changes awaiting deployment

- Add motion project metadata, automatically snapshot changed project documents and make historical entries read-only to clients.
- Add revision-aware save and restore RPCs with conflict reporting.
- Seed a beta configuration permitting all implemented editing tools and exports without a required watermark.

Three local SQL tests passed, including backward-compatible saves, motion history, restore, two-user isolation and a 10,000-account entitlement fixture. This milestone made no production database changes.

### Research and release evidence

The source audit records seven reference repositories, exact revisions, license distinctions and compatibility considerations. No reference implementation or asset was copied. Check the candidate build, test report and APK checksum before publishing. [Open-source audit](OPEN_SOURCE_RESEARCH.md) · [Implementation matrix](FEATURE_IMPLEMENTATION_MATRIX.md) · [Versioned changelog](../CHANGELOG.md)
