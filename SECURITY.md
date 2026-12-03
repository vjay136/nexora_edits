# Security

Use the Supabase publishable key on Android and web clients. Provision the encryption and privileged service credentials only in the backend environment. Rotate previously shared project secret keys before the pilot. Revoke old keys after deployments use the replacements.

Cloud data is protected by PostgreSQL row-level security. Administrative provider secrets require a server-verified administrator and are write-only from the portal. Keep Android release signing materials outside this repository. The CI bundle is unsigned.

Local drafts belong to the Android device profile. They can be reopened by a person with access to that unlocked device. Cloud project records may include device-local media references. A cloud record alone cannot restore the corresponding media bytes.

Review Edge Function logs, SMTP delivery and quota usage before opening enrollment. The current tests include database isolation and mocked provider behavior. Full external security and load audits are outstanding.
