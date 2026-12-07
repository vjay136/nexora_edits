# Rendering engine

**Photo.** Decode selected media at a target edge length, preserve the original URI, and render into a separate Bitmap. The photo pipeline combines spatial transforms, color adjustments, a grading transform and ordered layers before preview or export. Grading uses a compiled lookup transform where applicable. The monitor's zoom and comparison state affect inspection only. Bound allocations at decode and process pixel work in strips where possible.

**Video.** Convert clip timing into Media3 media items, then build edited-item sequences and a Composition. Source clips, additional audio, transformed overlays and time-dependent title effects have separate responsibilities. Rendering must use output time consistently through trimmed and speed-adjusted sections. The selection/transport UI and final Transformer job have different lifecycles. Keep a single parameter representation and test both paths.

Video framing crops or fits the source to the chosen aspect ratio. The pan limits follow the zoomed source bounds. Split-screen layouts preserve the aspect ratio of each input and restore the base to full size outside the overlay interval.

**Motion.** Render project elements from keyframe values at a requested timestamp. Interpolated transform properties include position, scale, angle and opacity. Render the same composition at successive frame times for GIF export. GIF palette and timing precision can introduce differences from the full-color monitor. Use decoded frames and durations as acceptance evidence.

**Future work.** A full effects graph, color-managed HDR workflow, optical-flow interpolation, arbitrary adjustment layers, graph editing, and generalized masks require additional model and renderer support. [Android editing guide](https://developer.android.com/media/implement/editing-app) · [Media3 composition](https://developer.android.com/media/media3/transformer/multi-asset)
