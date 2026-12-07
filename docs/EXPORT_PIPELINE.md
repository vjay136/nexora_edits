# Export pipeline

| Output | Source path | What to verify |
| --- | --- | --- |
| Photo JPEG, PNG, WebP | PhotoMedia decodes at the requested bound, invokes the current photo renderer, compresses to the selected format, then publishes to MediaStore. | Verify file header, aspect ratio, final dimensions, intended alpha and quality. JPEG is opaque. WebP behavior varies with API level and quality. |
| MP4 | VideoMedia builds the Composition and Transformer request. Video settings control supported codec, resolution and bitrate. Copy the completed file into MediaStore and handle cancellation/cleanup. | Reopen with a platform decoder. Check first/last timestamps, track presence, edited frames, dimensions, audio sync and source preservation. Selecting HEVC or AV1 requires a compatible platform encoder. |
| Animated GIF | MotionGif encodes a sequence of rendered motion frames. | Decode frame count, order, dimensions, palette, delays and loop behavior. Include an animated position/color fixture and a single-frame export. |

MediaStore writes use a pending object until content is ready. Source documents and exported artifacts have separate paths. For reproducible media validation, record input dimensions, device/API, codec, requested output and decoded metadata. Export settings alone do not demonstrate device support for 4K or hardware encode. Pause/resume, durable background export and low-disk validation remain open. [Supported formats](https://developer.android.com/media/media3/transformer/supported-formats)
