# Supabase deployment

The target project is `gnwnthgehiwaejzhmwyd`. Link the Supabase CLI to that project using a dashboard login with management access. A publishable key and a project secret key grant Data API access. Applying SQL migrations requires database or management access.

```sh
supabase login
supabase link --project-ref gnwnthgehiwaejzhmwyd
supabase db push --dry-run
supabase db push
supabase migration list
```

## Brevo email delivery

In Brevo, authenticate the sending domain and verify the From address. In Supabase Authentication → Email → SMTP settings, enable custom SMTP and enter:

| Setting | Value |
| --- | --- |
| Sender name | Nexora Edits |
| Sender email | Your verified Brevo sender |
| SMTP host | smtp-relay.brevo.com |
| SMTP port | 587 with STARTTLS |
| SMTP username | The login shown in Brevo's SMTP settings |
| SMTP password | A Brevo SMTP key |

Enable the Email provider, signups and Confirm email. Under Email templates, put `{{ .Token }}` in the **Confirm signup** and **Reset password** email bodies. Android's forms call `verify` with the emailed token and types `email` and `recovery`, respectively. A link-only template will leave the Android code field without a usable code. Use the files in `supabase/templates`. Store the relay password in the hosted SMTP settings or your deployment secret manager.

For acceptance, use a test mailbox under your control. Sign up, verify the code, sign out, sign in, request a reset, enter the recovery code and set a new password. Record delivery latency, both successful sign-ins and rejection of the old password. Check the actual Brevo and Supabase email quotas before inviting a cohort.

[Brevo Supabase guide](https://developers.brevo.com/docs/supabase-smtp-integration) · [Supabase custom SMTP](https://supabase.com/docs/guides/auth/auth-smtp)

## Data access

The core migration creates 24 tables under `public`. Android sends the publishable key plus a verified user's access token. RLS scopes private reads and writes to `user_id`. Composite foreign keys prevent a project asset or version from linking across owners. The service role manages entitlements, usage, job status and catalog data. The provisioning trigger and backfill assign the Free entitlement to new and existing accounts. Paid plans have `available = false` and payment collection is disabled.

The six storage buckets are private. The first object-path component must equal the authenticated user UUID. Bucket limits and MIME allowlists govern uploads. Clients can obtain short-lived signed URLs through Storage with their own session. The storage quota migration enforces 256 MiB and 1,000 objects per account. A private counter uses atomic updates for inserts, overwrites, moves and deletes. Uploads pending size metadata reserve the per-file maximum. MIME and size metadata are checked against each bucket. Binary content inspection and scheduled orphan cleanup still require server workers. Metadata deletion does not remove Storage objects.

## Local schema tests

Run `npm ci --prefix supabase/tests` followed by `npm test --prefix supabase/tests`. Tests execute the real migration inside a disposable PGlite PostgreSQL engine. The harness supplies the Supabase role names, auth UID helper and Storage catalog surface. Live Auth and Storage HTTP behavior requires a linked Supabase project.


## Account management

Deploy both Edge Functions after the migrations:

```sh
supabase functions deploy ai-plan --project-ref gnwnthgehiwaejzhmwyd
supabase functions deploy delete-account --project-ref gnwnthgehiwaejzhmwyd
```

The functions check the bearer session at the Auth user endpoint. Configure provider encryption secrets before enabling key attachment. Account deletion verifies the current password, closes the temporary reauthentication session, removes private files within that user's UUID prefix in the six studio buckets, then deletes the verified account. Large collections can require retries. Local device drafts remain on the device. Email changes use the Supabase Email Change template and its verification link. Configure the Auth Site URL to a reachable confirmation page, leave secure email changes enabled, and verify both mailboxes.

## Web dashboards

The studio page shows the signed-in account's cloud projects, profile, Free entitlement, stored objects and bytes, and current UTC-day plan and image request counts. Open `/admin` separately for operator totals and provider configuration. The account summary function reads the confirmed email and current trusted Auth app metadata on every call. Operators are verified accounts whose server-managed `app_metadata.nexora_role` is `admin`. Assign this role through a trusted Auth administrator after reviewing the intended account. Editing a public profile or user metadata cannot assign this role. The provider listing returns configuration metadata only.
