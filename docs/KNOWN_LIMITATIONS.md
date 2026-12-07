# Known limitations

The Pro directive covers substantially more than the current editing engine. The feature matrix tracks its outstanding items. Physical-device codec capability, long-session memory, heat and export survival after process death require testing.

The video editor permits 30 main-track clips and four overlay layers. Its tests use small generated fixtures on an API 35 x86_64 emulator. Two video overlays and two supplementary audio tracks completed an export and decoded-content check on commit 396ba69. Camera-originated 4K footage, long timelines, four simultaneous video decoders, hardware HEVC/AV1, HDR, battery drain and thermal throttling have no physical-device measurements. Encoder enumeration checks the MIME type. Supported size, rate, bitrate and simultaneous decoder combinations depend on the actual codec and available resources. Complex previews render a 480p proxy, which may take time and temporarily uses local disk.

A source-frame freeze captures a decoded frame and holds the selected clip’s color and spatial effects. Animated titles become static on the hold, and other overlay tracks continue on their own timeline. Slide, zoom and dip transitions occupy the adjacent clip edges. A fully overlapping two-source dissolve requires a different composition.

Cloud documents reference local sources. Cross-device media restoration needs a separately consented upload, download and relink flow. Pro motion sync and cloud revision history require the development migration to be applied to the target project. On earlier hosted schemas Android uses guarded inserts and timestamp-conditional updates for photo and video projects. The status screen lists up to 200 recent cloud projects. Cloud history currently grows per changed save until the parent project is deleted; production rollout needs a retention and storage forecast.

AI inference availability depends on configured credentials, a working endpoint and remaining quota. Prior hosted checks exercised unavailable-provider and permission paths. A successful fixture cannot establish live model quality or output rights. A 10,000-account SQL fixture cannot establish concurrent upload, export or generation throughput.

Before broad distribution, verify physical device coverage, advanced track operations, all advertised media formats, accessibility and redistribution notices. [Feature matrix](FEATURE_IMPLEMENTATION_MATRIX.md) · [Provider research](AI_MODEL_OPTIONS.md)
