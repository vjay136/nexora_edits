@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.nexora.edits

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect

/** Counteracts the incoming layer's screen motion so a wipe reveals a stationary image. */
internal class WipeTextureShift(private val durationMs: Long, private val direction: Float, private val smooth: Boolean) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean) = object : BaseGlShaderProgram(useHdr, 1) {
        private var startUs: Long? = null
        private val program = GlProgram(
            "attribute vec4 pos; varying vec2 uv; void main(){ gl_Position=pos; uv=pos.xy*.5+.5; }",
            "precision highp float; varying vec2 uv; uniform sampler2D tex; uniform float shift; " +
                "void main(){gl_FragColor=texture2D(tex,vec2(clamp(uv.x+shift,0.,1.),uv.y));}"
        ).apply { setBufferAttribute("pos", floatArrayOf(-1f,-1f,0f,1f,1f,-1f,0f,1f,-1f,1f,0f,1f,1f,1f,0f,1f), 4) }
        override fun configure(inputWidth: Int, inputHeight: Int) = Size(inputWidth, inputHeight)
        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                val origin = startUs ?: presentationTimeUs.also { startUs = it }
                program.use()
                program.setSamplerTexIdUniform("tex", inputTexId, 0)
                program.setFloatUniform("shift", direction * (1f - transitionProgress(presentationTimeUs-origin, durationMs, smooth)))
                program.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GlUtil.checkGlError()
            } catch (e: Exception) { throw VideoFrameProcessingException(e, presentationTimeUs) }
        }
        override fun release() { try { super.release() } finally { program.delete() } }
    }
}
