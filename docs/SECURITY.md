# Security boundaries

- **Android** stores the publishable Supabase identifier and client key, plus session material encrypted through Android Keystore. Source URI access requires a user selection. Keep provider and service-role credentials on the server.
- **Postgres** limits user-owned rows to their owners. Composite foreign keys protect cross-owner project associations. The Pro revision migration records snapshots from database triggers and revokes client edits to historical entries.
- **Storage** uses private buckets with owner-prefixed paths, size/MIME allowlists and an aggregate quota counter. Provider downloads and decoder inputs remain untrusted. MIME metadata provides limited assurance about binary content.
- **AI and admin** verify a user's bearer session and confirmed email. Operator mutations check trusted app metadata. Credentials use authenticated encryption and metadata-only listing. Paid providers require explicit choices. A web page's visibility never grants the underlying permission.
- **Deletion and sync** require explicit user actions. Password confirmation precedes account cleanup. An expected revision protects guarded writes against stale changes. Old clients using unconditional writes require a compatibility plan.
- **Remaining verification** includes binary-content validation, abandoned-object cleanup, abuse controls under load, a release artifact secret scan and physical-device crash tests. [Reporting guidance](../SECURITY.md) · [Database and SMTP deployment](../supabase/README.md)
