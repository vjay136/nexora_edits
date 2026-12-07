# Studio AI management

Deploy the migrations and the `ai-plan` Edge Function to the same Supabase project as the Android app. The gateway authenticates every bearer with Supabase Auth and requires email verification.

## Administrator setup

Generate a cryptographically random 32-byte master key, base64-encode it and set the Edge secret `AI_KEY_ENCRYPTION_KEY`. Keep a secure backup. Changing the master key requires re-entering the credentials. Assign `nexora_role=admin` in trusted Auth app metadata for the verified administrator.

Open `/admin` on the deployed backend web site. Sign in with the administrator account. Under **Studio AI providers**, select a service, enter its credential and select **Verify and save**. The gateway validates the account or model, encrypts the key with AES-256-GCM, and binds the ciphertext to its service. The management API lists configuration metadata only. Both the gateway and database check current operator privileges. Credentials stay in the backend. Administrators can rotate or remove a credential here.

| Service | Configure in the admin portal | Android capability |
| --- | --- | --- |
| Gemini | API key and model ID, initially `gemini-3.5-flash-lite` | Propose validated brightness, contrast, saturation, rotation and caption edits. The user previews and confirms before applying. |
| Cloudflare Workers AI | Dedicated Workers Free account ID and a token with Workers AI Read/Edit and Account Billing Read | Generate a FLUX.1 Schnell image in 1–8 steps and open it as an editable project. |
| Gemini paid image | Separate image credential, image-output model and estimated USD per request | Generate only after the operator selects the paid route and the user confirms that individual billable request. |
| Self-hosted ComfyUI | HTTPS reverse proxy bearer token and installed model filenames | Generate with a fixed Stable Diffusion or FLUX.1 Schnell workflow. |
| Replicate | API token and the explicit billable-video enable control | Generate from text or a first frame using Wan 2.2 Fast. View real job status, cancel an active prediction, download a successful result, and edit it locally. |

Android users sign in and choose the relevant action in AI Studio. The backend supplies the studio credential. No user ever needs to attach a credential in the app.

## Usage and recovery

Under **Image routing**, choose a configured provider and set the studio-wide daily cap. Cloudflare free-only is the initial route. Gemini reasoning and Gemini image generation have independent credentials. The admin panel reports attempts, completions, failures, estimated cost and reserved neurons for each route. Dollar values are planning estimates. The self-hosted worker’s infrastructure cost is unmeasured.

Cloudflare inference checks the account subscription list before each request. Use a dedicated account with an empty or explicitly free subscription list. Missing Billing Read permissions, incomplete billing data or a paid subscription disable this route. Estimates reserve 4.8 neurons per 512-pixel tile and 9.6 per step assuming four tiles, rounded up. The provider also enforces its shared daily allowance.

For ComfyUI, set the Edge environment variable `COMFYUI_ORIGIN` to your own fixed HTTPS hostname. Protect every route with a reverse proxy requiring the configured bearer token. Keep the unprotected ComfyUI process bound to a private interface. The credential check verifies anonymous access is rejected and inspects the required nodes and model filenames. Stable Diffusion needs a combined checkpoint with CLIP/VAE. FLUX.1 Schnell requires diffusion weights, CLIP-L, T5 and VAE. The gateway uses fixed built-in graphs and bounded output reads. The worker should complete jobs within 65 seconds. [ComfyUI HTTP API](https://docs.comfy.org/development/comfyui-server/comms_routes)

To permit automatic free-route fallback, configure both Cloudflare and ComfyUI, select Cloudflare and enable the self-hosted fallback checkbox. A confirmed refusal or exhausted free allocation can route that request to the configured self-hosted worker. Both attempts are recorded and share one user reservation. A transport timeout, server error after submission, malformed result, or storage failure ends that attempt. The user sees a quota message when the available free allowance runs out. Paid routes require separate selection and confirmation.

The gateway caps photo edit plans at 20 and image generation attempts at three per account per UTC day. It stores generated images in the account folder of the private generated-media bucket. The Android client downloads the image into the local project.

Video generation defaults to disabled. Enabling it in the portal permits provider charges against the studio’s Replicate account. Each user can submit two video jobs per UTC day. An optional first frame is downscaled locally and uploaded to private user-media storage. The backend checks model capabilities and generates a short-lived signed input URL. A database job ID prevents a repeat submission with the same ID. The app polls while the Video tab is open and shows the last ten jobs after restart. Download the result promptly because provider artifacts expire. An ambiguous submission is retained for operator reconciliation.

## Testing keys and capacity

Google lists free-tier input and output for Gemini 3.5 Flash-Lite. Start with this model for text-to-edit planning and check your project's actual limits and free-tier data-use terms. At 10,000 testers, even one request per day each requires 10,000 daily requests. Capacity validation requires realistic usage measurements. [Gemini pricing](https://aistudio.google.com/docs/pricing) · [Gemini rate limits](https://ai.google.dev/gemini-api/docs/rate-limits)

Cloudflare Workers AI includes a shared daily allocation of 10,000 neurons. Image requests consume multiple neurons. Replicate video generation requires a funded provider account. [Cloudflare pricing](https://developers.cloudflare.com/workers-ai/platform/pricing/) · [Image model](https://developers.cloudflare.com/workers-ai/models/flux-1-schnell/) · [Workers AI setup](https://developers.cloudflare.com/workers-ai/get-started/rest-api/) · [Wan text-to-video](https://replicate.com/wan-video/wan-2.2-t2v-fast) · [Wan image-to-video](https://replicate.com/wan-video/wan-2.2-i2v-fast)

Run `npm test --prefix supabase/tests` with Node 24 or later after installing its locked dependencies. The AI contract tests use HTTP fixtures. They cover ordinary-user denials, service configuration, quota handling, output validation, encryption, job polling, cancellation, and import paths. A verified deployment and real credentials are required for live provider smoke tests.
Photo prompts and storyboard scripts accept Android speech recognition when the device provides it. Dictation fills the editable text field. Users review the text and explicitly submit it. Storyboards share the photo plan quota, contain up to eight validated timed shots, support reordering, and export as JSON through the Android document picker.
