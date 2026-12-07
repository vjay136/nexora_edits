# Pro specification coverage

This inventory preserves the individual product requests for acceptance tracking. **Implemented** identifies a reachable code path. **Partial** identifies a narrower implementation. **Open** means the full requested behavior has no recorded acceptance evidence. Measured results and platform restrictions are maintained in [Testing](TESTING.md) and [Known limitations](KNOWN_LIMITATIONS.md).


## 4. Professional Application Navigation

| Requested capability | Status | Implementation area |
| --- | --- | --- |
| Home | Implemented | MainActivity project creation, navigation and recent projects |
| Video Studio | Implemented | MainActivity project creation, navigation and recent projects |
| Photo Studio | Implemented | PhotoStudio is reachable from a photo project; PhotoControlsTest exercises its tool rail |
| Motion Studio | Implemented | MainActivity project creation, navigation and recent projects |
| AI Studio | Implemented | MainActivity project creation, navigation and recent projects |
| Templates | Implemented | Studio and Workspace open editable original motion templates |
| Projects | Implemented | MainActivity project creation, navigation and recent projects |
| Assets | Implemented | MainActivity project creation, navigation and recent projects |
| Cloud | Implemented | MainActivity project creation, navigation and recent projects |
| Settings | Implemented | MainActivity project creation, navigation and recent projects |
| New Video | Implemented | MainActivity project creation, navigation and recent projects |
| New Photo | Implemented | StudioModel imports an image into a new editable project |
| New Design | Implemented | MainActivity project creation, navigation and recent projects |
| New Animation | Implemented | MainActivity project creation, navigation and recent projects |
| AI Create | Partial | AI Studio exposes Generate, Video, Edit photo and Storyboard; live inference depends on provisioning |
| AI Edit | Partial | AI Studio exposes Generate, Video, Edit photo and Storyboard; live inference depends on provisioning |
| Continue Editing | Implemented | MainActivity project creation, navigation and recent projects |
| Recent Projects | Implemented | MainActivity project creation, navigation and recent projects |
| Draft Recovery | Implemented | Projects restores last readable revision |
| Templates | Implemented | Studio and Workspace open editable original motion templates |
| Effects Library | Implemented | Searchable, favoriteable video effect picker |
| Fonts Library | Open | Acceptance outstanding |
| Stickers and GIFs | Open | Acceptance outstanding |
| Music and Sound Effects | Open | Acceptance outstanding |
| Export History | Implemented | AssetCatalog / CaptureActions / LibraryScreen |

## 5. Professional Video Editor

| Requested capability | Status | Implementation area |
| --- | --- | --- |
| Multiple video imports | Implemented | VideoStudio / VideoMedia / VideoDock |
| Multiple image imports | Implemented | VideoStudio / VideoMedia / VideoDock |
| Audio imports | Implemented | Audio tab imports audio and video sources into the mixer |
| GIF imports | Partial | MotionStudio imports bounded animated GIFs |
| Video and audio recording where supported | Partial | VideoStudio / VideoMedia |
| Camera capture | Implemented | CaptureActions delegates to installed Android camera |
| Screen-recording import | Open | Acceptance outstanding |
| Media browser with thumbnails | Open | Acceptance outstanding |
| File details and metadata | Implemented | Media details uses platform metadata readers |
| Duration, dimensions, frame rate and codec information | Implemented | Project menu → Media details reads available track metadata |
| Media relinking | Partial | Replace project photos or individual video and still clip sources while preserving trim and edits. |
| Duplicate asset detection | Open | Acceptance outstanding |
| Proxy generation for large media | Open | Acceptance outstanding |
| Project templates | Partial | Three editable motion templates with rendered thumbnail previews. |
| Custom project dimensions and frame rates | Open | Acceptance outstanding |
| Video tracks | Partial | VideoStudio / VideoMedia |
| Audio tracks | Partial | VideoStudio / VideoMedia |
| Image tracks | Partial | VideoStudio / VideoMedia |
| Text tracks | Partial | VideoStudio / VideoMedia |
| Sticker and GIF tracks | Open | Acceptance outstanding |
| Overlay tracks | Partial | VideoStudio / VideoMedia |
| Adjustment/effect tracks | Open | Acceptance outstanding |
| Mask tracks | Open | Acceptance outstanding |
| Keyframe tracks | Open | Acceptance outstanding |
| Track visibility | Partial | VideoStudio / VideoMedia |
| Track locking | Partial | VideoStudio / VideoMedia |
| Track muting | Implemented | Voiceover / AudioWaveform / TrackEnvelope / VideoMedia |
| Track solo | Implemented | Voiceover / AudioWaveform / TrackEnvelope / VideoMedia |
| Track renaming | Partial | VideoStudio / VideoMedia |
| Track reordering | Partial | VideoStudio / VideoMedia |
| Track grouping | Open | Acceptance outstanding |
| Clip duplication | Implemented | VideoStudio / VideoMedia / VideoDock |
| Clip deletion | Implemented | VideoStudio / VideoMedia / VideoDock |
| Clip splitting | Implemented | VideoStudio / VideoMedia / VideoDock |
| Clip trimming | Implemented | VideoStudio / VideoMedia / VideoDock |
| Ripple delete | Implemented | VideoStudio / VideoMedia / VideoDock |
| Ripple insert | Open | Acceptance outstanding |
| Clip snapping | Partial | VideoStudio / VideoMedia |
| Timeline zoom | Implemented | VideoDock pinch zoom |
| Horizontal scrolling | Implemented | VideoDock thumbnail timeline |
| Magnetic snapping | Partial | VideoStudio / VideoMedia |
| Playhead movement | Implemented | Frame stepping, draggable seek lane, typed milliseconds and source trim handles; VideoCompactTest |
| Frame stepping | Implemented | VideoStudio / VideoMedia / VideoDock |
| Timeline markers | Implemented | VideoStudio clip marker positions |
| In/out points | Implemented | VideoTrimActions sets source boundaries at the playhead or by typed millisecond values. |
| Range selection | Open | Acceptance outstanding |
| Multi-select | Partial | Clip group selection for batch duplication/deletion |
| Undo and redo | Implemented | VideoStudio / VideoMedia / VideoDock |
| Copy and paste | Implemented | VideoStudio / VideoMedia / VideoDock |
| Drag and drop | Partial | VideoStudio / VideoMedia |
| Clip replacement | Implemented | VideoStudio source replacement |
| Clip grouping | Implemented | Contiguous clips create render-backed nested sequences with editable children |
| Nested sequences where feasible | Implemented | Editable render-backed nested clips |
| Waveform display | Implemented | AudioWaveform decoded PCM |
| Thumbnail strips | Open | Acceptance outstanding |
| Audio peak meters | Implemented | VideoStudio / VideoMedia / VideoDock |
| Trim start | Implemented | VideoStudio / VideoMedia / VideoDock |
| Trim end | Implemented | VideoStudio / VideoMedia / VideoDock |
| Split | Implemented | VideoStudio / VideoMedia / VideoDock |
| Cut | Implemented | VideoStudio / VideoMedia / VideoDock |
| Copy | Implemented | VideoStudio / VideoMedia / VideoDock |
| Paste | Implemented | VideoStudio / VideoMedia / VideoDock |
| Duplicate | Implemented | VideoStudio / VideoMedia / VideoDock |
| Delete | Implemented | VideoStudio / VideoMedia / VideoDock |
| Merge or combine where supported | Partial | VideoStudio / VideoMedia |
| Reverse | Partial | Reverse edited clips up to eight seconds at 24 fps with reversed mono or stereo audio. |
| Freeze frame | Implemented | VideoStudio / VideoMedia / VideoDock |
| Speed | Implemented | VideoStudio / VideoMedia / VideoDock |
| Speed ramp | Implemented | Source-time remapping |
| Duration | Implemented | StudioExportWorker / ExportQueue / MotionGif |
| Volume | Implemented | Source gain control and independent mix track faders |
| Fade in | Open | Acceptance outstanding |
| Fade out | Open | Acceptance outstanding |
| Mute | Implemented | VideoStudio / VideoMedia / VideoDock |
| Crop | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Rotate | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Flip horizontal | Implemented | VideoStudio / VideoMedia / VideoDock |
| Flip vertical | Implemented | VideoStudio / VideoMedia / VideoDock |
| Position | Implemented | Video motion keyframes, clip pan and zoom and free overlay placement |
| Scale | Implemented | Video motion keyframes, clip pan and zoom and free overlay placement |
| Anchor point | Open | Acceptance outstanding |
| Opacity | Implemented | VideoMotionPanel / VideoMotion / VideoEffects |
| Blend mode | Open | Acceptance outstanding |
| Stabilisation | Open | Acceptance outstanding |
| Perspective adjustment | Open | Acceptance outstanding |
| Background removal | Open | Acceptance outstanding |
| Mask | Open | Acceptance outstanding |
| Chroma key | Open | Acceptance outstanding |
| Replace media | Implemented | Replace clip source retains supported trim and style settings |
| Detach audio | Partial | Processed mono/stereo WAV extraction and timeline placement; see the audio section. |
| Extract frame | Partial | VideoStudio / VideoMedia |
| Replace background | Open | Acceptance outstanding |
| 0.1x to 10x speed where technically supported | Implemented | Variable speed timeline with source-time mapping in VideoTimeRemap |
| Smooth speed curves | Partial | Editable per-source rates and piecewise approximated ramps |
| Custom speed-ramp graph | Partial | Editable per-source rates and piecewise approximated ramps |
| Preset speed curves | Implemented | Four editable ramp presets anchored to the source trim and shared output clock |
| Reverse playback/export | Partial | VideoRenderTest decodes reversed frames and audio from preview and the exported MP4. |
| Freeze-frame duration | Implemented | VideoStudio still duration |
| Time remapping | Implemented | Variable speed timeline with source-time mapping in VideoTimeRemap |
| Optical-flow interpolation where available | Open | Acceptance outstanding |
| Frame blending | Open | Acceptance outstanding |
| Slow motion | Implemented | VideoStudio / VideoMedia / VideoDock |
| Fast motion | Implemented | VideoStudio / VideoMedia / VideoDock |
| Beat-synchronised clip timing | Partial | AudioLandmarkPanel splits the selected source at detected onsets |
| Basic | Implemented | Video transition panel and rendered clip-edge effects |
| Fade | Implemented | Video transition panel and rendered clip-edge effects |
| Dissolve | Implemented | Two-source overlapping transitions with configurable duration and directional wipes and pushes |
| Wipe | Implemented | Two-source overlapping transitions with configurable duration and directional wipes and pushes |
| Slide | Implemented | Two-source overlapping transitions with configurable duration and directional wipes and pushes |
| Zoom | Implemented | Video transition panel and rendered clip-edge effects |
| Spin | Open | Acceptance outstanding |
| Blur | Open | Acceptance outstanding |
| Glitch | Open | Acceptance outstanding |
| Distortion | Open | Acceptance outstanding |
| Light leak | Open | Acceptance outstanding |
| Flash | Open | Acceptance outstanding |
| Film | Open | Acceptance outstanding |
| Camera movement | Open | Acceptance outstanding |
| 3D-style transitions | Open | Acceptance outstanding |
| Shape transitions | Open | Acceptance outstanding |
| Mask transitions | Open | Acceptance outstanding |
| Custom transitions | Open | Acceptance outstanding |
| Drag transitions between clips | Open | Acceptance outstanding |
| Adjust transition duration | Implemented | Two-source overlapping transitions with configurable duration and directional wipes and pushes |
| Preview transitions | Open | Acceptance outstanding |
| Reverse supported transitions | Open | Acceptance outstanding |
| Set transition direction | Implemented | Two-source overlapping transitions with configurable duration and directional wipes and pushes |
| Configure easing | Open | Acceptance outstanding |
| Save favourites | Open | Acceptance outstanding |
| Create reusable transition presets | Open | Acceptance outstanding |

## 6. Professional Video Effects And Compositing

| Requested capability | Status | Implementation area |
| --- | --- | --- |
| Gaussian blur | Implemented | StudioShader / VideoEffects |
| Motion blur | Implemented | StudioShader / VideoEffects |
| Radial blur | Implemented | StudioShader / VideoEffects |
| Directional blur | Implemented | StudioShader / VideoEffects |
| Zoom blur | Implemented | StudioShader / VideoEffects |
| Glow | Implemented | StudioShader / VideoEffects |
| Bloom | Implemented | StudioShader / VideoEffects |
| Lens flare | Implemented | StudioShader / VideoEffects |
| Light rays | Implemented | StudioShader / VideoEffects |
| Light leaks | Implemented | StudioShader / VideoEffects |
| Lens distortion | Implemented | StudioShader / VideoEffects |
| Chromatic aberration | Implemented | StudioShader / VideoEffects |
| RGB split | Implemented | StudioShader / VideoEffects |
| Glitch | Implemented | StudioShader / VideoEffects |
| VHS | Implemented | StudioShader / VideoEffects |
| Film grain | Implemented | StudioShader / VideoEffects |
| Noise | Implemented | StudioShader / VideoEffects |
| Sharpen | Implemented | StudioShader / VideoEffects |
| Vignette | Implemented | StudioShader / VideoEffects |
| Pixelation | Implemented | StudioShader / VideoEffects |
| Mosaic | Implemented | StudioShader / VideoEffects |
| Halftone | Implemented | StudioShader / VideoEffects |
| Edge detection | Implemented | StudioShader / VideoEffects |
| Cartoon | Implemented | StudioShader / VideoEffects |
| Sketch | Implemented | StudioShader / VideoEffects |
| Emboss | Implemented | StudioShader / VideoEffects |
| Posterisation | Implemented | StudioShader / VideoEffects |
| Ripple | Implemented | StudioShader / VideoEffects |
| Wave distortion | Implemented | StudioShader / VideoEffects |
| Displacement | Implemented | StudioShader / VideoEffects |
| Warp | Implemented | StudioShader / VideoEffects |
| Mirror | Implemented | StudioShader / VideoEffects |
| Kaleidoscope | Implemented | StudioShader / VideoEffects |
| Old film | Implemented | StudioShader / VideoEffects |
| Dust and scratches | Implemented | StudioShader / VideoEffects |
| Rain | Implemented | StudioShader / VideoEffects |
| Snow | Implemented | StudioShader / VideoEffects |
| Fog | Implemented | StudioShader / VideoEffects |
| Smoke | Implemented | StudioShader GPU effect with adjustable strength and radius |
| Fire-style overlays | Implemented | StudioShader GPU effect with adjustable strength and radius |
| Sparkles | Implemented | StudioShader / VideoEffects |
| Particle effects | Implemented | StudioShader GPU effect with adjustable strength and radius |
| Confetti | Implemented | StudioShader GPU effect with adjustable strength and radius |
| Bokeh | Implemented | StudioShader / VideoEffects |
| Star effects | Implemented | StudioShader GPU effect with adjustable strength and radius |
| Heart effects | Implemented | StudioShader GPU effect with adjustable strength and radius |
| Soft glow | Implemented | StudioShader / VideoEffects |
| Cinematic glow | Implemented | StudioShader GPU effect with adjustable strength and radius |
| Neon glow | Implemented | StudioShader / VideoEffects |
| Spotlight | Implemented | StudioShader / VideoEffects |
| Studio lighting | Implemented | StudioShader GPU effect with adjustable strength and radius |
| Golden-hour lighting | Implemented | StudioShader / VideoEffects |
| Sunset light | Implemented | StudioShader / VideoEffects |
| Blue-hour lighting | Implemented | StudioShader / VideoEffects |
| Light beams | Implemented | StudioShader GPU effect with adjustable strength and radius |
| God rays | Implemented | StudioShader GPU effect with adjustable strength and radius |
| Lens flare | Implemented | StudioShader / VideoEffects |
| Light streaks | Implemented | StudioShader GPU effect with adjustable strength and radius |
| Light sweep | Implemented | StudioShader / VideoEffects |
| Light leak | Implemented | StudioShader / VideoEffects |
| Flash | Implemented | StudioShader / VideoEffects |
| Backlight | Implemented | StudioShader GPU effect with adjustable strength and radius |
| Rim lighting | Implemented | StudioShader / VideoEffects |
| Volumetric lighting where supported | Open | Acceptance outstanding |
| Animated light overlays | Implemented | StudioShader GPU effect with adjustable strength and radius |
| Normal | Partial | Photo layer compositor supports this mode; video implementation is separate |
| Multiply | Partial | Photo layer compositor supports this mode; video implementation is separate |
| Screen | Partial | Photo layer compositor supports this mode; video implementation is separate |
| Overlay | Partial | Photo layer compositor supports this mode; video implementation is separate |
| Soft light | Partial | Photo layer compositor supports this mode; video implementation is separate |
| Hard light | Partial | Photo layer compositor supports this mode; video implementation is separate |
| Add | Partial | Photo layer compositor supports this mode; video implementation is separate |
| Difference | Partial | Photo layer compositor supports this mode; video implementation is separate |
| Darken | Partial | Photo layer compositor supports this mode; video implementation is separate |
| Lighten | Partial | Photo layer compositor supports this mode; video implementation is separate |
| Colour | Partial | Photo layer compositor supports this mode; video implementation is separate |
| Saturation | Partial | Photo layer compositor supports this mode; video implementation is separate |
| Hue | Partial | Photo layer compositor supports this mode; video implementation is separate |
| Luminosity | Partial | Photo layer compositor supports this mode; video implementation is separate |

## 7. Professional Colour Grading

| Requested capability | Status | Implementation area |
| --- | --- | --- |
| Exposure | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Brightness | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Contrast | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Highlights | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Shadows | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Whites | Implemented | PhotoGrade tonal controls |
| Blacks | Implemented | PhotoGrade tonal controls |
| Saturation | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Vibrance | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Temperature | Partial | PhotoStudio warmth adjusts red and blue |
| Tint | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Gamma | Implemented | Display-referred power control in PhotoGradeTransform |
| Gain | Implemented | Photo RGB gain multiplier |
| Offset | Implemented | Additive normalized RGB photo offset |
| Sharpness | Implemented | Unsharp filter in PhotoRaster |
| Clarity | Open | Acceptance outstanding |
| Texture | Open | Acceptance outstanding |
| Dehaze | Open | Acceptance outstanding |
| Fade | Implemented | Adjustable photo black lift and highlight compression |
| Vignette | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Grain | Implemented | Deterministic adjustable photo grain in PhotoRaster |
| RGB curves | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Master curve | Implemented | PhotoGrade master tone curve |
| Red, green and blue curves | Implemented | Independent channel curves in PhotoGradingPanel |
| Hue versus hue | Open | Acceptance outstanding |
| Hue versus saturation | Open | Acceptance outstanding |
| Hue versus luminance | Open | Acceptance outstanding |
| Luminance versus saturation | Open | Acceptance outstanding |
| Colour wheels | Implemented | Direct-manipulation wheels with numeric hue and strength |
| Lift | Implemented | Photo primaries lift with fixed white point |
| Gamma | Implemented | Display-referred power control in PhotoGradeTransform |
| Gain | Implemented | Photo RGB gain multiplier |
| Offset | Implemented | Additive normalized RGB photo offset |
| Shadows, midtones and highlights grading | Implemented | Three luma-weighted color wheels |
| Split toning | Implemented | Independent shadow, midtone and highlight tints |
| Selective colour | Implemented | Per-band hue, saturation and lightness |
| HSL controls | Implemented | Six hue bands in HslMix and PhotoHslPanel |
| LUT import and application | Implemented | PhotoLut and video SDR 17³ sampled LUT with adjustable strength; VideoRenderTest |
| 3D LUT support where supported | Implemented | PhotoLut and video SDR 17³ sampled LUT with adjustable strength; VideoRenderTest |
| Before/after comparison | Implemented | PhotoMonitor original comparison |
| Reference stills | Open | Acceptance outstanding |
| Colour presets | Partial | PhotoLayers / PhotoMedia |
| Reset individual controls | Partial | PreciseSlider provides reset on numeric photo controls |

## 8. Animation And Motion Graphics

| Requested capability | Status | Implementation area |
| --- | --- | --- |
| Position X/Y | Implemented | MotionStudio, MotionRender and MotionProjectTest |
| Scale X/Y | Implemented | MotionStudio, MotionRender and MotionProjectTest |
| Rotation | Implemented | VideoMotionPanel / VideoMotion / VideoEffects |
| Opacity | Implemented | VideoMotionPanel / VideoMotion / VideoEffects |
| Anchor point | Implemented | MotionStudio, MotionRender and MotionProjectTest |
| Crop | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Volume | Open | Acceptance outstanding |
| Blur | Open | Acceptance outstanding |
| Colour | Partial | Android photo layer compositor |
| Effect intensity | Open | Acceptance outstanding |
| Mask position | Implemented | MotionStudio, MotionRender and MotionProjectTest |
| Text properties | Open | Acceptance outstanding |
| Transform properties | Partial | VideoMotionPanel / MotionStudio |
| Add keyframe | Implemented | VideoMotionPanel / VideoMotion / VideoEffects |
| Delete keyframe | Implemented | VideoMotionPanel / VideoMotion / VideoEffects |
| Duplicate keyframe | Implemented | Motion Studio copy and paste at playhead |
| Move keyframe | Partial | VideoMotionPanel / MotionStudio |
| Keyframe interpolation | Partial | VideoMotionPanel / MotionStudio |
| Linear | Implemented | VideoMotionPanel / VideoMotion / VideoEffects |
| Ease in | Implemented | VideoMotionPanel / VideoMotion / VideoEffects |
| Ease out | Implemented | VideoMotionPanel / VideoMotion / VideoEffects |
| Ease in/out | Implemented | VideoMotionPanel / VideoMotion / VideoEffects |
| Cubic Bézier | Implemented | VideoMotionPanel custom easing |
| Custom easing curve | Implemented | VideoMotionPanel / VideoMotion / VideoEffects |
| Graph editor | Partial | VideoMotionPanel / MotionStudio |
| Motion paths | Implemented | MotionStudio, MotionRender and MotionProjectTest |
| Follow path | Implemented | MotionStudio, MotionRender and MotionProjectTest |
| Loop | Partial | VideoMotionPanel / MotionStudio |
| Ping-pong | Implemented | Motion preview and GIF export |
| Stagger | Partial | Text-layer entrances use separate start delays |
| Parent/child transforms | Implemented | MotionStudio / MotionRender |
| Animated masks | Implemented | MotionStudio, MotionRender and MotionProjectTest |

## 9. Text, Typography And Word Art Studio

| Requested capability | Status | Implementation area |
| --- | --- | --- |
| Add text | Implemented | PhotoLayers / PhotoMedia / MotionStudio |
| Multiple text layers | Implemented | PhotoLayers / PhotoMedia / MotionStudio |
| Font selection | Partial | PhotoLayers / PhotoMedia |
| Font import | Implemented | PhotoLayers / PhotoMedia / MotionStudio |
| Font favourites | Open | Acceptance outstanding |
| Font categories | Open | Acceptance outstanding |
| Font preview | Open | Acceptance outstanding |
| Font size | Partial | PhotoLayers / PhotoMedia |
| Font weight | Partial | PhotoLayers / PhotoMedia |
| Italic | Implemented | PhotoLayers / PhotoMedia / MotionStudio |
| Underline | Implemented | Straight and arc text layer renderer; PhotoTypographyTest |
| Strikethrough | Implemented | Straight and arc text layer renderer; PhotoTypographyTest |
| Letter spacing | Partial | PhotoLayers / PhotoMedia |
| Line spacing | Implemented | Photo layers support 60–200% multiline spacing on straight, curved and circular text |
| Alignment | Open | Acceptance outstanding |
| Paragraph spacing | Open | Acceptance outstanding |
| Text direction | Open | Acceptance outstanding |
| Text colour | Partial | PhotoLayers / PhotoMedia |
| Gradient text | Implemented | PhotoLayers / PhotoMedia / MotionStudio |
| Text stroke | Implemented | PhotoLayers / PhotoMedia / MotionStudio |
| Text shadow | Implemented | PhotoLayers / PhotoMedia / MotionStudio |
| Background | Partial | Photo text supports contrasting background highlights that follow its line or arc |
| Highlight | Implemented | Contrast-aware background behind each photo text line or arc |
| Outline | Partial | PhotoLayers / PhotoMedia |
| Glow | Open | Acceptance outstanding |
| Blur | Open | Acceptance outstanding |
| 3D-style text | Open | Acceptance outstanding |
| Curved text | Implemented | PhotoArcText draws glyphs on 110-degree arcs |
| Circular text | Implemented | PhotoArcText draws glyphs on 330-degree rings |
| Vertical text | Open | Acceptance outstanding |
| Text on path | Open | Acceptance outstanding |
| Text wrapping | Open | Acceptance outstanding |
| Text boxes | Open | Acceptance outstanding |
| Word art | Open | Acceptance outstanding |
| Decorative typography | Open | Acceptance outstanding |
| Text presets | Open | Acceptance outstanding |
| Text templates | Open | Acceptance outstanding |
| Multi-line editing | Implemented | PhotoLayers / PhotoMedia / MotionStudio |
| Fade | Implemented | MotionTitles with layer timing, native preview and GIF rendering |
| Slide | Implemented | MotionTitles with layer timing, native preview and GIF rendering |
| Zoom | Implemented | MotionTitles with layer timing, native preview and GIF rendering |
| Bounce | Implemented | MotionTitles with layer timing, native preview and GIF rendering |
| Typewriter | Implemented | MotionTitles with layer timing, native preview and GIF rendering |
| Pop | Implemented | MotionTitles with layer timing, native preview and GIF rendering |
| Blur reveal | Open | Acceptance outstanding |
| Word-by-word | Implemented | MotionTitles with layer timing, native preview and GIF rendering |
| Character-by-character | Implemented | MotionTitles with layer timing, native preview and GIF rendering |
| Karaoke | Implemented | MotionTitles with layer timing, native preview and GIF rendering |
| Wipe | Implemented | MotionTitles with layer timing, native preview and GIF rendering |
| Tracking animation | Open | Acceptance outstanding |
| Scale animation | Open | Acceptance outstanding |
| Rotation | Implemented | VideoMotionPanel / VideoMotion / VideoEffects |
| Neon flicker | Implemented | MotionTitles with layer timing, native preview and GIF rendering |
| Glitch | Implemented | MotionTitles with layer timing, native preview and GIF rendering |
| Wave | Implemented | MotionTitles with layer timing, native preview and GIF rendering |
| Elastic | Implemented | MotionTitles with layer timing, native preview and GIF rendering |
| Custom keyframe animation | Open | Acceptance outstanding |

## 10. Stickers, Emojis, Gifs And Asset Library

| Requested capability | Status | Implementation area |
| --- | --- | --- |
| Emojis | Implemented | AssetCatalog / CaptureActions / LibraryScreen |
| Animated stickers | Open | Acceptance outstanding |
| GIFs | Implemented | MotionStudio imported GIF layers and editable vector asset library |
| Shapes | Implemented | PhotoLayers / PhotoMedia / MotionStudio |
| Arrows | Implemented | MotionStudio imported GIF layers and editable vector asset library |
| Frames | Implemented | MotionStudio imported GIF layers and editable vector asset library |
| Borders | Open | Acceptance outstanding |
| Speech bubbles | Open | Acceptance outstanding |
| Decorative objects | Open | Acceptance outstanding |
| Social-media elements | Open | Acceptance outstanding |
| Light overlays | Open | Acceptance outstanding |
| Particles | Open | Acceptance outstanding |
| Backgrounds | Open | Acceptance outstanding |
| Animated backgrounds | Partial | VideoMotionPanel / MotionStudio |
| Icons | Open | Acceptance outstanding |
| Doodles | Implemented | MotionStudio drawn vector strokes and timed handwriting |
| Handwriting elements | Implemented | MotionStudio drawn vector strokes and timed handwriting |
| Seasonal assets | Open | Acceptance outstanding |
| Celebration effects | Open | Acceptance outstanding |
| Search | Implemented | AssetCatalog / CaptureActions / LibraryScreen |
| Categories | Implemented | AssetCatalog / CaptureActions / LibraryScreen |
| Recent | Open | Acceptance outstanding |
| Favourites | Implemented | AssetCatalog / CaptureActions / LibraryScreen |
| Download | Open | Acceptance outstanding |
| Import local assets | Implemented | AssetCatalog / CaptureActions / LibraryScreen |
| Resize | Partial | PhotoLayers / PhotoMedia |
| Rotate | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Flip | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Crop | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Opacity | Implemented | VideoMotionPanel / VideoMotion / VideoEffects |
| Animation | Open | Acceptance outstanding |
| Position | Open | Acceptance outstanding |
| Layer ordering | Implemented | PhotoLayers, MotionStudio and VideoStudio overlays |
| Blend mode | Open | Acceptance outstanding |

## 11. Picture-In-Picture And Multilayer Design

| Requested capability | Status | Implementation area |
| --- | --- | --- |
| Video over video | Implemented | VideoStudio / VideoMedia / VideoDock |
| Image over video | Implemented | VideoStudio / VideoMedia / VideoDock |
| Image over image | Implemented | PhotoLayers drawn image overlays |
| Multiple simultaneous overlays | Implemented | VideoStudio / VideoMedia / VideoDock |
| Picture-in-picture presets | Implemented | VideoLayersPanel and decoded split-screen output checks |
| Split-screen layouts | Implemented | VideoLayersPanel and decoded split-screen output checks |
| Custom masks | Open | Acceptance outstanding |
| Rounded corners | Open | Acceptance outstanding |
| Borders | Open | Acceptance outstanding |
| Drop shadows | Open | Acceptance outstanding |
| Background blur | Open | Acceptance outstanding |
| Chroma key | Open | Acceptance outstanding |
| Green screen | Open | Acceptance outstanding |
| Blue screen | Open | Acceptance outstanding |
| Alpha transparency | Open | Acceptance outstanding |
| Custom crop | Open | Acceptance outstanding |
| Layer alignment | Open | Acceptance outstanding |
| Snap guides | Open | Acceptance outstanding |
| Position presets | Implemented | VideoLayersPanel and decoded split-screen output checks |
| Overlay animations | Open | Acceptance outstanding |

## 12. Professional Photo Editor

| Requested capability | Status | Implementation area |
| --- | --- | --- |
| Crop | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Rotate | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Flip | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Perspective correction | Implemented | Two-axis projective transform in photo preview and output |
| Straighten | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Resize | Partial | PhotoLayers / PhotoMedia |
| Canvas resize | Partial | Preset canvas ratios retain source content with letterboxing |
| Aspect ratio | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Background colour | Partial | Black and white replacement for chroma-keyed areas |
| Border | Implemented | Width and canvas color in PhotoCanvasPanel |
| Frames | Open | Acceptance outstanding |
| Image composition | Implemented | Editable text, image and shape layer stack |
| Layer management | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Undo/redo | Implemented | PhotoControlsTest exercises grade and brush history |
| Non-destructive adjustments | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Exposure | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Brightness | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Contrast | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Highlights | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Shadows | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Whites | Implemented | PhotoGrade tonal controls |
| Blacks | Implemented | PhotoGrade tonal controls |
| Temperature | Partial | PhotoStudio warmth adjusts red and blue |
| Tint | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Saturation | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Vibrance | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Clarity | Open | Acceptance outstanding |
| Texture | Open | Acceptance outstanding |
| Dehaze | Open | Acceptance outstanding |
| Sharpness | Implemented | Unsharp filter in PhotoRaster |
| Noise reduction | Implemented | Edge-preserving spatial filter in PhotoRaster |
| Grain | Implemented | Deterministic adjustable photo grain in PhotoRaster |
| Vignette | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| RGB curves | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| HSL | Implemented | Six hue bands in HslMix and PhotoHslPanel |
| Colour wheels | Implemented | Shadow, midtone and highlight wheels in the photo inspector |
| LUTs | Implemented | PhotoLut supports .cube import, interpolation and strength |
| Selective colour | Implemented | Per-band hue, saturation and lightness |
| Healing brush | Implemented | Source texture with color matching to destination |
| Clone stamp | Implemented | Source-coordinate donor sampling in PhotoRetouch |
| Spot removal | Partial | Manual sampled healing and clone brushes |
| Blemish correction | Partial | Manual sampled texture and color-matched healing |
| Red-eye removal | Implemented | Manual brush reduces red-dominant pupils while retaining other channel values |
| Skin smoothing | Implemented | Selective edge-preserving softening of warm-toned pixels within a painted stroke |
| Teeth whitening | Implemented | Brush brightens and neutralizes light enamel-range colors |
| Eye enhancement | Implemented | Local iris detail and chroma enhancement with catchlight and pupil guards |
| Portrait enhancement | Partial | Four manual portrait brushes; automatic facial landmark targeting is outstanding |
| Selective blur | Implemented | Paintable two-pass spatial blur in PhotoRetouch |
| Background blur | Open | Acceptance outstanding |
| Object removal | Open | Acceptance outstanding |
| Object selection | Open | Acceptance outstanding |
| Background removal | Partial | Green/blue keying and freehand opacity mask |
| Background replacement | Partial | White or black chroma-key background |
| Layers | Implemented | Stacked text, image and shape layers |
| Masks | Implemented | Paint and restore source or individual layer opacity; strokes follow layer transforms |
| Brush tools | Implemented | Clone, Heal, Dodge, Burn, Desaturate, Blur, Erase and Restore |
| Eraser | Implemented | Source mask with radius and strength controls |
| Gradient | Partial | Gradient fill on text layers |
| Shapes | Implemented | PhotoLayers / PhotoMedia / MotionStudio |
| Text | Implemented | PhotoLayers / PhotoMedia / MotionStudio |
| Stickers | Open | Acceptance outstanding |
| Collage | Open | Acceptance outstanding |
| Blend modes | Implemented | Fourteen photo layer compositing modes |
| Clipping masks | Implemented | Photo overlays clip to the underlying layer's alpha including painted masks |
| Selective adjustments | Partial | Dodge, Burn and Desaturate brushes |
| RAW development where supported | Open | Acceptance outstanding |
| High-bit-depth editing where supported | Open | Acceptance outstanding |
| PSD import/export only when technically and legally supported | Open | Acceptance outstanding |

## 13. Ai Creative Studio

| Requested capability | Status | Implementation area |
| --- | --- | --- |
| Describe an image | Partial | Cloud / AI gateway |
| Select style | Partial | Cloud / AI gateway |
| Select aspect ratio | Partial | Cloud / AI gateway |
| Select resolution | Open | Acceptance outstanding |
| Select number of variations | Open | Acceptance outstanding |
| Configure negative prompts where supported | Open | Acceptance outstanding |
| Generate images | Partial | Cloud / AI gateway |
| Review results | Open | Acceptance outstanding |
| Regenerate | Partial | Cloud / AI gateway |
| Edit generated images | Partial | Cloud / AI gateway |
| Send images directly into the photo/video editor | Partial | Generated images open as editable photo projects; hosted generation requires a configured provider. |
| Photorealistic | Partial | ImageStyles appends explicit style instructions to the model request; live generation is credential-dependent |
| Cinematic | Partial | ImageStyles appends explicit style instructions to the model request; live generation is credential-dependent |
| Fantasy | Partial | ImageStyles appends explicit style instructions to the model request; live generation is credential-dependent |
| Anime | Partial | ImageStyles appends explicit style instructions to the model request; live generation is credential-dependent |
| Illustration | Partial | ImageStyles appends explicit style instructions to the model request; live generation is credential-dependent |
| 3D render | Partial | ImageStyles appends explicit style instructions to the model request; live generation is credential-dependent |
| Product photography | Partial | ImageStyles appends explicit style instructions to the model request; live generation is credential-dependent |
| Portrait | Partial | ImageStyles appends explicit style instructions to the model request; live generation is credential-dependent |
| Architecture | Partial | ImageStyles appends explicit style instructions to the model request; live generation is credential-dependent |
| Landscape | Partial | ImageStyles appends explicit style instructions to the model request; live generation is credential-dependent |
| Social-media design | Partial | ImageStyles appends explicit style instructions to the model request; live generation is credential-dependent |
| Poster | Partial | ImageStyles appends explicit style instructions to the model request; live generation is credential-dependent |
| Logo concepts | Partial | ImageStyles appends explicit style instructions to the model request; live generation is credential-dependent |
| Backgrounds | Partial | ImageStyles appends explicit style instructions to the model request; live generation is credential-dependent |
| Abstract artwork | Partial | ImageStyles appends explicit style instructions to the model request; live generation is credential-dependent |
| Text-guided editing | Partial | Cloud / AI gateway |
| Background replacement | Open | Acceptance outstanding |
| Object removal | Open | Acceptance outstanding |
| Object replacement | Open | Acceptance outstanding |
| Generative expansion | Open | Acceptance outstanding |
| Image restoration | Open | Acceptance outstanding |
| Old-photo restoration | Open | Acceptance outstanding |
| Colourisation | Open | Acceptance outstanding |
| Upscaling | Open | Acceptance outstanding |
| Denoising | Open | Acceptance outstanding |
| Portrait enhancement | Partial | Four manual portrait brushes; automatic facial landmark targeting is outstanding |
| Product-background generation | Open | Acceptance outstanding |
| Style transformation | Open | Acceptance outstanding |
| Smart cropping | Open | Acceptance outstanding |
| Text-to-video | Partial | Cloud / AI gateway |
| Image-to-video | Partial | Cloud / AI gateway |
| Video extension | Open | Acceptance outstanding |
| Video restyling | Open | Acceptance outstanding |
| Cinematic camera movement | Open | Acceptance outstanding |
| Scene generation | Open | Acceptance outstanding |
| Animated backgrounds | Partial | VideoMotionPanel / MotionStudio |
| Short creative clips | Open | Acceptance outstanding |
| AI transitions where supported | Open | Acceptance outstanding |
| Make this video cinematic | Open | Acceptance outstanding |
| Create a professional birthday video | Open | Acceptance outstanding |
| Remove the background | Open | Acceptance outstanding |
| Add warm golden-hour lighting | Open | Acceptance outstanding |
| Create a slow-motion sequence | Open | Acceptance outstanding |
| Make the video brighter | Open | Acceptance outstanding |
| Add animated title text | Open | Acceptance outstanding |
| Generate subtitles | Partial | Manual timeline captions and SRT interchange |
| Sync cuts to music | Partial | On-device 20 ms audio energy windows; candidate markers and beat splits on selected source clip |
| Create a 30-second social-media version | Open | Acceptance outstanding |
| Improve the photo | Open | Acceptance outstanding |
| Make this product photo look professional | Open | Acceptance outstanding |
| Speech-to-text | Open | Acceptance outstanding |
| Automatic subtitles | Partial | Reviewable Gemini captions for selected source excerpts up to 15 seconds. Full-project transcription and live model accuracy require separate acceptance. |
| Translation | Open | Acceptance outstanding |
| Voiceover generation | Partial | Cloud / AI gateway |
| Text-to-speech | Implemented | Narration uses an installed offline Android voice |
| Audio cleanup | Open | Acceptance outstanding |
| Noise reduction | Open | Acceptance outstanding |
| Voice enhancement | Open | Acceptance outstanding |
| Silence detection | Partial | On-device 20 ms audio energy windows; candidate markers and beat splits on selected source clip |
| Speaker detection where supported | Open | Acceptance outstanding |
| Audio transcription | Partial | CaptionAssistant decodes selected audio to WAV. The hosted transcription route validates model timings and the Android client applies approved subtitles. Operator credential needed for inference. |
| Subtitle translation | Open | Acceptance outstanding |
| Beat detection | Partial | On-device 20 ms audio energy windows; candidate markers and beat splits on selected source clip |
| Music matching | Open | Acceptance outstanding |
| Sound-effect suggestions | Open | Acceptance outstanding |

## 14. Audio Studio

| Requested capability | Status | Implementation area |
| --- | --- | --- |
| Import music | Implemented | Voiceover / AudioWaveform / TrackEnvelope / VideoMedia |
| Import sound effects | Implemented | Voiceover / AudioWaveform / TrackEnvelope / VideoMedia |
| Record voiceover | Implemented | Voiceover with runtime microphone permission |
| Multiple audio tracks | Implemented | Voiceover / AudioWaveform / TrackEnvelope / VideoMedia |
| Trim | Implemented | Independent source start and end controls in VideoStudio |
| Split | Implemented | VideoStudio / VideoMedia / VideoDock |
| Merge | Partial | Adjacent slices of one source with matching settings and contiguous timeline positions |
| Volume automation | Implemented | TrackAutomation and TrackEnvelope interpolate up to 64 source-time gain points |
| Fade in/out | Implemented | Voiceover / AudioWaveform / TrackEnvelope / VideoMedia |
| Audio waveform | Implemented | Voiceover / AudioWaveform / TrackEnvelope / VideoMedia |
| Mute | Implemented | VideoStudio / VideoMedia / VideoDock |
| Solo | Implemented | Solo track control and mixed preview/export routing |
| Pan | Implemented | Voiceover / AudioWaveform / TrackEnvelope / VideoMedia |
| Gain | Implemented | Voiceover / AudioWaveform / TrackEnvelope / VideoMedia |
| Equaliser | Partial | AudioChannelStrip bass and treble |
| Compressor | Implemented | AudioChannelStrip linked peak compressor |
| Limiter | Implemented | AudioChannelStrip peak ceiling |
| Reverb | Implemented | AudioChannelStrip three-delay room reflections with adjustable wet mix |
| Echo | Implemented | AudioChannelStrip feedback delay |
| Delay | Implemented | AudioChannelStrip sample delay |
| Noise reduction | Partial | Linked level gate attenuates quiet passages |
| Voice enhancement | Partial | Speech clarity preset combines EQ, compression and gating |
| Pitch adjustment | Implemented | Track semitone control drives the SonicAudioProcessor |
| Speed adjustment | Partial | Clip time remap applies to extracted audio. Independent audio track speed remains open |
| Ducking | Open | Acceptance outstanding |
| Beat markers | Partial | Review detected onsets, then mark or split on the selected source; AudioLandmarksTest |
| Beat synchronisation | Partial | Review detected onsets, then mark or split on the selected source; AudioLandmarksTest |
| Audio extraction | Implemented | ClipAudioActions exports trimmed, time-remapped PCM audio to WAV or detaches it as a track |
| Audio replacement | Implemented | Document picker aligns an imported track to the clip and mutes its original audio |
| Audio mixing | Implemented | Voiceover / AudioWaveform / TrackEnvelope / VideoMedia |

## 15. Professional Ui, Buttons, Sliders And Controls

| Requested capability | Status | Implementation area |
| --- | --- | --- |
| Primary action buttons | Implemented | Compose studio navigation, inspector, project actions and export controls |
| Secondary buttons | Implemented | Compose studio navigation, inspector, project actions and export controls |
| Icon buttons | Implemented | Compose studio navigation, inspector, project actions and export controls |
| Tool buttons | Implemented | Compose studio navigation, inspector, project actions and export controls |
| Segmented controls | Open | Acceptance outstanding |
| Toggle buttons | Implemented | Compose studio navigation, inspector, project actions and export controls |
| Expandable tool groups | Implemented | Compose studio navigation, inspector, project actions and export controls |
| Contextual clip actions | Implemented | Compose studio navigation, inspector, project actions and export controls |
| Floating action buttons | Open | Acceptance outstanding |
| Long-press actions | Open | Acceptance outstanding |
| Destructive action buttons | Implemented | Compose studio navigation, inspector, project actions and export controls |
| Disabled and loading states | Implemented | Compose studio navigation, inspector, project actions and export controls |
| Clear icon | Open | Acceptance outstanding |
| Understandable label | Partial | Compact transport targets, numeric dialogs and labeled controls tested at narrow widths. Full assistive-technology traversal remains open |
| Consistent size | Partial | Compact transport targets, numeric dialogs and labeled controls tested at narrow widths. Full assistive-technology traversal remains open |
| Press feedback | Implemented | Material buttons, filter chips, selectable tool tabs and bottom navigation |
| Correct selected state | Implemented | Material buttons, filter chips, selectable tool tabs and bottom navigation |
| Accessible touch target | Partial | Compact transport targets, numeric dialogs and labeled controls tested at narrow widths. Full assistive-technology traversal remains open |
| Useful tooltip or contextual help | Open | Acceptance outstanding |
| Keyboard/accessibility support where appropriate | Open | Acceptance outstanding |
| Exposure | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Contrast | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Saturation | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Temperature | Open | Acceptance outstanding |
| Tint | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| Opacity | Implemented | VideoMotionPanel / VideoMotion / VideoEffects |
| Volume | Implemented | VideoValueSlider, exact trim, range validation and editable photo inspector |
| Speed | Implemented | VideoStudio / VideoMedia / VideoDock |
| Blur | Implemented | Composed effect strength and radius plus retouch detail controls |
| Glow | Implemented | Composed effect strength and radius plus retouch detail controls |
| Sharpness | Implemented | Composed effect strength and radius plus retouch detail controls |
| Effect intensity | Implemented | Composed effect strength and radius plus retouch detail controls |
| Transform values | Implemented | VideoValueSlider, exact trim, range validation and editable photo inspector |
| Accurate numeric readout | Implemented | VideoValueSlider, exact trim, range validation and editable photo inspector |
| Minimum and maximum | Implemented | VideoValueSlider, exact trim, range validation and editable photo inspector |
| Fine adjustment | Implemented | VideoValueSlider, exact trim, range validation and editable photo inspector |
| Reset action | Partial | Precise photo numeric controls reset to their neutral settings; photo effects and all edits also have resets |
| Double-tap reset where appropriate | Open | Acceptance outstanding |
| Haptic feedback where appropriate | Open | Acceptance outstanding |
| Touch precision | Open | Acceptance outstanding |
| Drag responsiveness | Open | Acceptance outstanding |
| Snap points for relevant values | Partial | Precise photo sliders quantize drags to each control's step; freehand layer geometry has no snap guides |
| Keyboard entry for precise values | Implemented | VideoValueSlider, exact trim, range validation and editable photo inspector |
| Consistent visual states | Open | Acceptance outstanding |
| Colour wheel | Implemented | ColorPicker wheel and validated HSL input with preserved alpha |
| Colour picker | Implemented | Motion and photo color picker |
| Eyedropper where supported | Implemented | Photo inspector samples composited preview pixels, copies ARGB, and applies sampled color and alpha to text or shape layers |
| HEX input | Implemented | Motion and photo color picker |
| RGB input | Implemented | Motion and photo color picker |
| HSL input | Implemented | ColorPicker wheel and validated HSL input with preserved alpha |
| Alpha control | Implemented | Motion and photo color picker |
| Gradient editor | Open | Acceptance outstanding |
| Colour presets | Partial | PhotoLayers / PhotoMedia |
| Before/after preview | Implemented | PhotoMonitor toggles between decoded original and current rendered preview; also supports hold-to-compare |
| Drag-to-move | Implemented | Motion and overlay gestures in the preview |
| Edge-to-trim | Implemented | VideoDock trim handles |
| Pinch-to-zoom | Implemented | VideoDock two-pointer timeline zoom |
| Two-finger timeline navigation | Open | Acceptance outstanding |
| Accurate snapping | Open | Acceptance outstanding |
| Frame-level precision | Implemented | FrameNavigator seeks to decoded presentation timestamps |
| Clear selection indicators | Open | Acceptance outstanding |
| Contextual action menus | Implemented | Project menu and selected clip inspector |
| Long-press menus | Open | Acceptance outstanding |
| Multi-select operations | Implemented | Batch duplicate, delete and nest timeline selections |
| Undo/redo feedback | Partial | Undo/redo actions in each workspace |

## 16. Professional Export Engine

| Requested capability | Status | Implementation area |
| --- | --- | --- |
| MP4 | Implemented | StudioExportWorker / ExportQueue / MotionGif |
| MOV where supported | Open | Acceptance outstanding |
| GIF | Implemented | StudioExportWorker / ExportQueue / MotionGif |
| Other formats only when the device pipeline and codec support them | Open | Acceptance outstanding |
| H.264 | Implemented | MediaCodec encoder discovery and Media3 MP4 export |
| H.265/HEVC where supported | Partial | Offered when a HEVC encoder is advertised. Device-specific render validation remains open |
| AV1 where supported | Partial | Offered when an AV1 encoder is advertised. Device-specific render validation remains open |
| AAC audio | Implemented | MP4 uses an AAC audio track when the composition includes sound |
| Other supported audio codecs | Open | Acceptance outstanding |
| 480p | Partial | VideoOutputPanel / StudioExportWorker |
| 720p | Partial | VideoOutputPanel / StudioExportWorker |
| 1080p | Partial | VideoOutputPanel / StudioExportWorker |
| 1440p | Partial | VideoOutputPanel / StudioExportWorker |
| 4K | Partial | VideoOutputPanel / StudioExportWorker |
| Original resolution | Partial | Video source dimension profile; photo long-edge limit applies |
| 24 fps | Partial | Caps output at 24 fps using FrameDropEffect. Lower-cadence sources retain their cadence |
| 25 fps | Partial | Caps output at 25 fps using FrameDropEffect. Lower-cadence sources retain their cadence |
| 30 fps | Partial | Caps output at 30 fps using FrameDropEffect. Lower-cadence sources retain their cadence |
| 50 fps | Partial | Caps output at 50 fps using FrameDropEffect. Lower-cadence sources retain their cadence |
| 60 fps | Partial | Caps output at 60 fps using FrameDropEffect. Lower-cadence sources retain their cadence |
| Source frame rate | Implemented | Source option disables the frame-drop effect |
| Low | Implemented | Small, 480p at 1.2 Mbps with a 30 fps ceiling |
| Medium | Implemented | Balanced, 720p at 3.5 Mbps with a 30 fps ceiling |
| High | Implemented | High detail, 1080p at 8 Mbps with a 30 fps ceiling |
| Custom bitrate | Implemented | MediaCodec bitrate-range validation and target video encoder setting |
| Quality presets | Implemented | Encoder-aware Small, Balanced and High detail MP4 presets |
| Audio bitrate | Implemented | Automatic or encoder-supported AAC targets from 64 to 320 kbps. Actual bitrate depends on the encoder |
| Audio sample rate | Implemented | Automatic or encoder-supported 32, 44.1 and 48 kHz. Sonic resamples the final audio mix |
| Aspect ratio | Implemented | PhotoStudio / PhotoMedia / PhotoGradingPanel |
| File size estimate | Partial | Custom bitrate estimates video payload before audio and container overhead |
| Export destination | Partial | Post-export system document picker for named copies |
| Filename | Partial | Post-export system document picker for named copies |
| Watermark setting | Open | Acceptance outstanding |
| Metadata handling | Open | Acceptance outstanding |
| Hardware/software encoder selection | Partial | VideoOutputPanel / StudioExportWorker |
| Export progress | Implemented | Export queue reports transformer progress, GIF frames and photo processing stages |
| Cancel | Implemented | ExportQueue and foreground notification cancel the selected WorkManager job. |
| Pause/resume where supported | Open | Acceptance outstanding |
| Background export | Implemented | StudioExportWorker foreground WorkManager job |
| Export queue | Implemented | ExportQueue and StudioExportWorker |
| Retry after failure | Implemented | StudioExportWorker / ExportQueue / MotionGif |
| Share after export | Implemented | Android Sharesheet with a read-only grant for the finished media |
| JPEG | Implemented | StudioExportWorker / ExportQueue / MotionGif |
| PNG | Implemented | StudioExportWorker / ExportQueue / MotionGif |
| WebP | Implemented | StudioExportWorker / ExportQueue / MotionGif |
| AVIF where supported | Open | Acceptance outstanding |
| Other formats only when supported | Open | Acceptance outstanding |
| Original quality | Open | Acceptance outstanding |
| Custom dimensions | Partial | Motion scene accepts custom canvas dimensions within the 16–1024 px renderer limit |
| Compression control | Implemented | PhotoStudio sets JPEG and WebP quality. API 30+ can select lossless WebP. |
| Metadata handling | Open | Acceptance outstanding |
| Transparency where supported | Implemented | PNG and WebP retain alpha in decoded-output tests. |
| Batch export | Partial | VideoOutputPanel / StudioExportWorker |
| Frame rate | Partial | VideoOutputPanel / StudioExportWorker |
| Duration | Implemented | StudioExportWorker / ExportQueue / MotionGif |
| Dimensions | Partial | Motion scene accepts custom canvas dimensions within the 16–1024 px renderer limit |
| Looping | Implemented | StudioExportWorker / ExportQueue / MotionGif |
| Compression | Implemented | Changed-region GIF compression and exact scene-color palette slots; MotionProjectTest |
| Colour optimisation | Implemented | Changed-region GIF compression and exact scene-color palette slots; MotionProjectTest |

## 17. Project Recovery And Cloud Sync

| Requested capability | Status | Implementation area |
| --- | --- | --- |
| Automatic project saving | Implemented | StudioModel / Projects / CloudProjects |
| Periodic autosave | Open | Acceptance outstanding |
| Crash recovery | Implemented | StudioModel / Projects / CloudProjects |
| Project version history | Implemented | StudioModel / Projects / CloudProjects |
| Undo history persistence where practical | Implemented | Recent local snapshots and saved undo/redo stacks, with head validation |
| Recovery after app restart | Implemented | StudioModel / Projects / CloudProjects |
| Recovery after unexpected shutdown | Open | Acceptance outstanding |
| Media relinking | Partial | Replace project photos or individual video and still clip sources while preserving trim and edits. |
| Local backup | Partial | Twelve recoverable revisions on this device |
| Cloud backup | Implemented | Sync can upload, list, restore and delete private 50 MiB project bundles with source media. |
| Sync status | Implemented | StudioModel / Projects / CloudProjects |
| Conflict detection | Implemented | StudioModel / Projects / CloudProjects |
| Version comparison | Implemented | Compare local settings with the cloud copy or an older revision with the latest revision. |
| Duplicate project | Implemented | StudioModel / Projects / CloudProjects |
| Restore earlier version | Implemented | StudioModel / Projects / CloudProjects |

## 18. Supabase Backend And Security

| Requested capability | Status | Implementation area |
| --- | --- | --- |
| Authentication | Implemented | Supabase Auth with confirmed email, password login, recovery and account deletion. Hosted login and mailbox evidence in TESTING.md. |
| Profiles | Implemented | Auth signup provisions profiles. The signed-in dashboard reads display name and verified account details. |
| Project metadata | Implemented | Owner-scoped projects persist document, title and kind. Hosted motion save and status were verified. |
| Project versions | Implemented | Immutable project_versions, guarded save, history pagination and restore. Hosted stale writes returned 409. |
| Asset metadata | Partial | media_files and project_assets enforce owner relationships. Source-media bundle transfers use Storage metadata. |
| Cloud storage | Implemented | Six private buckets. The hosted private project ZIP test verified upload, owner download and deletion, plus cross-user denial. |
| AI job tracking | Implemented | Idempotent nexora_video_jobs claims and image_runs attempt ledger. Fixture tests cover provider polling and fallback. |
| Usage accounting | Implemented | Private quota reservations, image attempts and storage counters feed dashboard usage and operator totals. |
| Feature flags | Implemented | Readable feature_flags and app_configuration contain the disabled payments flag and beta access policy. |
| Entitlements | Implemented | Signup trigger provisions the free plan for each account. The 10,000-account fixture checks provisioning. |
| Notifications | Partial | Owner-private notifications are created on support resolution and can be marked read in the web inbox. Device push delivery remains open. |
| Support | Implemented | Android and web users submit and track private requests. Operators reply through the server-authorized web support inbox. |
| Audit records | Partial | Service-only audit_logs records support creation and resolution. Comprehensive operator and asset change history remains open. |
| profiles | Implemented | public.profiles is provisioned on signup and scoped by RLS. |
| projects | Implemented | public.projects with owner RLS and project document persistence. |
| project_versions | Implemented | public.project_versions with append-only snapshots and version-aware RPCs. |
| assets | Partial | public.project_assets links owner media records to owner projects. Local asset browsing also reads Android library data. |
| media_files | Implemented | public.media_files has account-scoped metadata, private bucket references and unique storage paths. |
| exports | Partial | public.export_jobs defines a backend job model. Android background exports use local WorkManager jobs and MediaStore. |
| ai_jobs | Implemented | public.ai_jobs exists; production generation routes use nexora_video_jobs and private image_runs ledgers. |
| ai_usage | Implemented | public.ai_usage defines the daily account model. Live gateway enforces nexora_ai_quota and image_runs counters. |
| ai_provider_config | Implemented | ai_provider_configs defines catalog metadata. The active gateway stores encrypted credentials in private global_providers and gates configuration by operator role. |
| entitlements | Implemented | public.user_entitlements maps each registered user to the seeded free plan. |
| plans | Implemented | subscription_plans stores a free plan and three unavailable INR plans. |
| subscriptions | Partial | user_subscriptions defines account plan records. Checkout, recurring billing and paid activation are intentionally disabled. |
| feature_flags | Implemented | public.feature_flags allows authenticated reads and server-only writes. Payments are seeded false. |
| templates | Partial | public.templates and template_assets provide a licensed catalog schema. The shipped template picker uses a local catalog. |
| user_favorites | Partial | Android asset favorites persist in the device preferences. Cross-device favorites storage remains open. |
| notifications | Implemented | public.notifications supports per-owner reads and read_at updates. Support replies populate it. |
| audit_events | Partial | Support lifecycle events populate the service-only audit_logs table. |

## 19. All Features Unlocked For Testing

| Requested capability | Status | Implementation area |
| --- | --- | --- |
| Every user gets full professional access | Partial | Seeded beta_access enables implemented professional editing for all accounts. Provider-backed features still require a configured provider. |
| All editor tools are enabled | Partial | Available Android editors and exports have no subscription gate. Outstanding requested tools are tracked by feature area. |
| No subscription paywalls | Implemented | The product has no checkout and grants the free entitlement on signup. |
| No payment gateway | Implemented | Payments flag is disabled and no payment SDK is installed. |
| No locked Pro buttons | Implemented | Shipped editor actions use media, permission and hardware prerequisites without a paid-plan check. |
| No watermark restrictions | Implemented | Seeded beta_access sets export_watermark_required false. Photo, video and GIF exports use no mandatory watermark stage. |
| No artificial feature limitations | Partial | No paid-tier gate applies. Cloud storage, media transfer, codec availability and AI request quotas are enforced. |
| No subscription-required exports | Implemented | WorkManager gallery exports and direct editor exports run without subscription credentials. |
| ₹99/month | Implemented | Inactive pro_monthly plan stores INR 99 for 30 days. |
| ₹199/6 months | Implemented | Inactive pro_six_months plan stores INR 199 for 180 days. |
| ₹299/year | Implemented | Inactive pro_yearly plan stores INR 299 for 365 days. |

## 20. Performance And Device Compatibility

| Requested capability | Status | Implementation area |
| --- | --- | --- |
| Lazy media loading | Partial | Home and project rows use LazyColumn and asynchronous previews |
| Thumbnail caching | Implemented | DraftThumbnail LruCache and bounded video thumbnail cache |
| Proxy workflows | Partial | VideoStudio / VideoMedia |
| Memory-aware rendering | Partial | Photo preview and video proxy size selection considers Android thermal and memory state; thumbnail cache trims on memory callbacks |
| GPU resource management | Partial | StudioShader and WipeTextureShift release programs on lifecycle teardown |
| Background processing | Implemented | WorkManager snapshot export |
| Export queue | Implemented | ExportQueue and StudioExportWorker |
| Cancellation | Implemented | StudioExportWorker and ExportQueue |
| Thermal awareness | Partial | Photo preview and video proxy size selection considers Android thermal and memory state; thumbnail cache trims on memory callbacks |
| Low-memory handling | Partial | Photo preview and video proxy size selection considers Android thermal and memory state; thumbnail cache trims on memory callbacks |
| Resolution adaptation | Partial | VideoStudio / VideoMedia |
| Crash-safe temporary files | Open | Acceptance outstanding |
| Efficient bitmap management | Open | Acceptance outstanding |
| Lifecycle-aware preview playback | Implemented | VideoStudio pauses on stop and releases player on disposal |
| Frame-drop monitoring | Partial | ExoPlayer decoder reports drops in single-clip and rendered proxy previews |
