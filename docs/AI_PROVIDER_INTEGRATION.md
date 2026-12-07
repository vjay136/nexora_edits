# AI provider integration

The Android client submits authenticated operations to the Supabase gateway. The gateway validates sessions, input size, allowed operations, owner identity and provider configuration. Local photo changes use a typed plan which the user previews before confirming. The web operator UI stores encrypted shared credentials through restricted RPCs.

| Capability | Configuration and behavior |
| --- | --- |
| Edit planning and storyboards | Configure a Gemini text model and API key in the operator portal. The gateway narrows responses to supported commands. |
| Still image generation | Select the Cloudflare Free route, a configured ComfyUI worker or a separately confirmed paid image model. Worker origin is deployment-controlled. Enforce per-user and studio budgets. |
| Video generation | Configure the supported Replicate endpoint in the operator portal and explicitly enable billable video. Poll and cancel asynchronous jobs through authenticated gateway calls. |
| Quota and fallback | Store UTC usage and job ownership in Postgres. A free-only fallback requires explicit operator configuration. Provider absence is visible to the client. |

Set the 32-byte encryption master key in the server secret store before saving credentials. The account-scoped media path and short-lived signed URL keep private inputs and outputs under access control. Live testing requires available provider credentials and a permitted quota. [Deployment and operator procedure](AI.md) · [Model licenses and capacity](AI_MODEL_OPTIONS.md)

The Pro clip assistant sends the selected clip duration, audio-presence flag and editing instructions to the authenticated `/ai-plan/video-plan` route. The server and Android validate the proposed operations. A user reviews and applies the plan as an undoable edit. Hosted ai-plan version 5 includes the route. Live tests confirmed authentication and input validation. Model output requires a configured provider. Voice narration uses an installed Android offline voice.

### Timed speech captions

In Video Studio, open Titles and select **Transcribe from playhead**. After confirmation, Android decodes up to 15 seconds of selected source audio to 16 kHz mono WAV and sends that excerpt to the authenticated transcription route. No video frames are uploaded. The shared Gemini reasoning model must accept audio inputs. Each valid provider request consumes one unit of the existing daily reasoning quota. The server validates ordered, non-overlapping cue timings against the actual WAV duration. Review the transcript, then apply it to replace captions within the selected range. Cues outside that range remain editable. Repeat from a later playhead position for longer recordings. [Gemini audio understanding](https://ai.google.dev/gemini-api/docs/audio)

The hosted project had zero shared provider credentials in the 7 December acceptance check. Valid caption and clip-plan requests returned HTTP 409. A live transcript requires an operator-provided credential and an audio-capable model. Audio quality and production provider throughput require actual speech samples after configuration.
