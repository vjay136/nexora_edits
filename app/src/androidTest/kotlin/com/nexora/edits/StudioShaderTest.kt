@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.nexora.edits

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nexora.editing.StudioEffect
import java.nio.ByteBuffer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StudioShaderTest{
    @Test fun eachGpuFilterCompilesAndRendersOpaquePixels(){
        val display=EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val major=IntArray(1);val minor=IntArray(1)
        check(EGL14.eglInitialize(display,major,0,minor,0))
        val cfg=arrayOfNulls<EGLConfig>(1)
        val count=IntArray(1)
        val config=intArrayOf(EGL14.EGL_RENDERABLE_TYPE,EGL14.EGL_OPENGL_ES2_BIT,EGL14.EGL_SURFACE_TYPE,EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE,8,EGL14.EGL_GREEN_SIZE,8,EGL14.EGL_BLUE_SIZE,8,EGL14.EGL_ALPHA_SIZE,8,EGL14.EGL_NONE)
        check(EGL14.eglChooseConfig(display,config,0,cfg,0,1,count,0) && count[0]>0)
        val ctx=EGL14.eglCreateContext(display,cfg[0],EGL14.EGL_NO_CONTEXT,intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION,2,EGL14.EGL_NONE),0)
        val surface=EGL14.eglCreatePbufferSurface(display,cfg[0],intArrayOf(EGL14.EGL_WIDTH,16,EGL14.EGL_HEIGHT,16,EGL14.EGL_NONE),0)
        try{
            check(EGL14.eglMakeCurrent(display,surface,surface,ctx))
            GLES20.glViewport(0,0,16,16)
            val tex=IntArray(1);GLES20.glGenTextures(1,tex,0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,tex[0])
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_NEAREST)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_NEAREST)
            val pixels=ByteBuffer.allocateDirect(16*16*4)
            repeat(256){pixels.put((it%16*14+10).toByte()).put((it/16*14+12).toByte()).put(90).put(255.toByte())}
            pixels.flip()
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D,0,GLES20.GL_RGBA,16,16,0,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,pixels)
            val results=mutableMapOf<String,List<Int>>()
            for(name in StudioEffect.names){
                val program=StudioShader(StudioEffect(name,.9f,.8f)).toGlShaderProgram(InstrumentationRegistry.getInstrumentation().targetContext,false)
                try{
                    program.configure(16,16);program.drawFrame(tex[0],0);program.drawFrame(tex[0],950000)
                    val pixel=ByteBuffer.allocateDirect(4)
                    GLES20.glReadPixels(8,8,1,1,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,pixel)
                    results[name]=(0..3).map{pixel[it].toInt() and 255}
                    assertEquals(name,255,results.getValue(name)[3])
                }finally{program.release()}
            }
            assertNotEquals(results["Blue hour"],results["Golden hour"])
            GLES20.glDeleteTextures(1,tex,0)
        }finally{
            EGL14.eglMakeCurrent(display,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display,surface);EGL14.eglDestroyContext(display,ctx);EGL14.eglTerminate(display)
        }
    }
}
