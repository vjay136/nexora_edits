package com.nexora.editing

data class StudioEffect(val name:String,val amount:Float=.65f,val radius:Float=.5f,val enabled:Boolean=true){
    init {require(name in names && amount in 0f..1f && radius in 0f..1f)}
    companion object {
        val names=listOf("Sharpen","Edge detection","Sketch","Emboss","Pixelation","Posterisation","Halftone",
            "Film grain","Old film","RGB split","VHS","Glitch","Mirror","Kaleidoscope","Wave distortion","Ripple",
            "Lens distortion","Zoom blur","Motion blur","Radial blur","Glow","Bloom","Vignette","Light leak",
            "Spotlight","Golden hour","Blue hour","Light sweep","Flash","Dust and scratches","Snow","Rain","Bokeh",
            "Gaussian blur","Directional blur","Lens flare","Light rays","Chromatic aberration","Noise","Mosaic","Cartoon","Displacement","Warp","Sparkles","Fog","Soft glow","Neon glow","Sunset light","Rim lighting",
            "Smoke","Fire overlay","Particle drift","Confetti","Stars","Hearts","Cinematic glow","Studio lighting","Light beams","God rays","Light streaks","Backlight")
    }
}
