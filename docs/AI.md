# AI provider setup

Deploy the two database migrations, then deploy `ai-plan` to the same Supabase project. Set `verify_jwt = false` for this function when using asymmetric Supabase signing keys. The function independently validates every bearer token against the project's Auth user endpoint and requires a confirmed email.

Generate 32 random bytes with a cryptographic random generator and base64-encode them. Store the result in Supabase Edge Function secrets as `AI_KEY_ENCRYPTION_KEY`. Retain a secure backup. Changing it requires reattaching existing personal keys. Optionally set `GEMINI_API_KEY` and `GEMINI_MODEL` as server secrets for a shared studio provider. Keep a quota on the shared Google project.

Sign in and open **Account → AI provider**. Enter a Gemini key and the model ID. Attach verifies the model supports generateContent and stores the key encrypted with AES-256-GCM, bound to the authenticated user. The status request returns the model and connection state. Remove key deletes the encrypted credential. The provider sees the edit instruction. The Android app processes photo pixels locally. Use the AI Studio Generate tab to configure a separate image provider.

Open a photo and submit an instruction such as “make it black and white.” Review the proposed adjustments and confirm before saving. The server accepts brightness, contrast, saturation, quarter-turn rotation and captions. Each account gets up to 20 plan requests and five attachment attempts per UTC day. Provider failures consume an attempt.

## Choosing a testing key

Start with Gemini 3.5 Flash-Lite for text-to-edit planning and check the quota shown for your API project. Google lists free-tier input and output for this model. Plan availability, data handling and quotas differ by account. At 10,000 testers even one request per person per day is 10,000 daily requests, so measure utilization and leave local editing available during throttling. [Gemini pricing](https://aistudio.google.com/docs/pricing) · [Gemini rate limits](https://ai.google.dev/gemini-api/docs/rate-limits)

Image synthesis and video generation require separate model integrations. Google lists paid API pricing for Gemini Flash Image and Veo. Nexora integrates Cloudflare Workers AI FLUX.1 Schnell for small image-generation experiments under the daily free allocation. For video generation, a separate video adapter is still required. [Cloudflare FLUX.1 Schnell](https://developers.cloudflare.com/workers-ai/models/flux-1-schnell/) · [Workers AI pricing](https://developers.cloudflare.com/workers-ai/platform/pricing/) · [Google model pricing](https://aistudio.google.com/docs/pricing)

Run `node --test supabase/tests/ai*.test.mjs` with Node 24 or later. This validates command constraints, bounded JSON parsing and owner-bound encryption. A live provider request requires a deployed function, verified account and actual Gemini key.

Open AI Studio → Generate → Configure image provider. Enter the Cloudflare account ID and a scoped Workers AI token with Read and Edit access. A shared provider can also use CLOUDFLARE_ACCOUNT_ID and CLOUDFLARE_AI_TOKEN in Edge secrets. Select 1–8 diffusion steps and generate. The gateway permits three image attempts per account per UTC day, stores the output in the private generated-media bucket, and returns its owner-scoped path. Android downloads the image into a new editable local project. [Cloudflare account setup](https://developers.cloudflare.com/workers-ai/get-started/rest-api/)