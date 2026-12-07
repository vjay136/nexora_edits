package com.nexora.editing

val imageStyles = linkedMapOf(
    "Photorealistic" to "Natural photographic lighting, realistic textures and plausible optics.",
    "Cinematic" to "Intentional cinematic framing, directional lighting and a cohesive film color grade.",
    "Fantasy" to "Create an imagined world with atmospheric depth and detailed fantasy illustration.",
    "Anime" to "Use expressive drawn forms, clear silhouettes and cel shading.",
    "Illustration" to "Use designed shapes, deliberate line work and a unified illustration palette.",
    "3D render" to "Use physically plausible materials, area lighting and a dimensional composition.",
    "Product photography" to "Frame the product clearly with studio lighting, controlled reflections and contact shadows.",
    "Portrait" to "Emphasize the subject with natural proportions, expressive light and a deliberate background.",
    "Architecture" to "Emphasize structural form, accurate perspective and architectural materials.",
    "Landscape" to "Build foreground, middle ground and distance with atmospheric perspective.",
    "Social-media design" to "Create a legible mobile-first composition with a strong focal point and space for a headline.",
    "Poster" to "Use an editorial poster composition with a strong hierarchy and space for type.",
    "Logo concept" to "Design a simple, original mark with clean contours and a recognizable silhouette.",
    "Background" to "Compose a background with a quiet central area and coherent edge detail.",
    "Abstract" to "Build an abstract composition from color, rhythm, texture and geometric form."
)

fun styledImagePrompt(text:String,style:String):String {
    val prompt=text.trim()
    require(prompt.isNotEmpty())
    val result=imageStyles[style]?.let { "$prompt\n\nVisual direction: $it" } ?: prompt
    require(result.length<=2000) { "Shorten the description to fit the selected visual direction." }
    return result
}
