package com.nexora.edits

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.opengl.GLUtils
import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nexora.editing.Clip
import com.nexora.editing.StudioEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder

private val effectFamilies = linkedMapOf(
    "Light" to setOf("Lens flare","Light rays","Light leak","Light sweep","Glow","Bloom","Soft glow","Neon glow","Cinematic glow","Studio lighting","Light beams","God rays","Light streaks","Backlight","Spotlight","Sunset light","Rim lighting","Flash"),
    "Film" to setOf("Film grain","Old film","Dust and scratches","Vignette","Golden hour","Blue hour","Noise"),
    "Glitch" to setOf("VHS","Glitch","RGB split","Chromatic aberration","Displacement","Warp","Pixelation","Mosaic"),
    "Blur" to setOf("Gaussian blur","Directional blur","Zoom blur","Motion blur","Radial blur","Bokeh")
)

@Composable
internal fun VideoEffectBrowser(clip: Clip, dismiss: () -> Unit, apply: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { studioPrefs(context) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("All effects") }
    var favorites by remember { mutableStateOf(prefs.getStringSet("favorite-video-effects", emptySet()).orEmpty().toSet()) }
    val thumbnails by produceState<Map<String, Bitmap>>(emptyMap(), clip.source, clip.startMs) {
        value = withContext(Dispatchers.IO) {
            val job = currentCoroutineContext()
            try { renderEffectThumbnails(context, clip) { job.ensureActive() } }
            catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch (_: Exception) { emptyMap() }
        }
    }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Effects library") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Find an effect") }, singleLine = true)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOf("All effects", "Favorites") + effectFamilies.keys).forEach { name ->
                    FilterChip(category == name, { category = name }, { Text(name) })
                }
            }
            val matches = StudioEffect.names.filter { it.contains(query, true) && when (category) { "All effects" -> true; "Favorites" -> it in favorites; else -> it in effectFamilies[category].orEmpty() } }
            if (matches.isEmpty()) Text("No matching effects")
            else LazyVerticalGrid(GridCells.Adaptive(104.dp), Modifier.fillMaxWidth().heightIn(max = 350.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(matches, key = { it }) { name ->
                    Column(Modifier.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                        Box(Modifier.fillMaxWidth().aspectRatio(1.75f).clickable { apply(name) }.semantics { contentDescription = "Apply $name" }) {
                            thumbnails[name]?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().testTag("effect-preview-$name"), contentScale = ContentScale.Crop) }
                            IconButton({
                                favorites = if (name in favorites) favorites - name else favorites + name
                                prefs.edit().putStringSet("favorite-video-effects", favorites).apply()
                            }, Modifier.align(Alignment.TopEnd).size(48.dp).semantics { contentDescription = "Favorite $name" }) {
                                Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface.copy(alpha = .9f)) {
                                    Text(if (name in favorites) "★" else "☆", Modifier.padding(horizontal = 5.dp), color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                        TextButton({ apply(name) }, Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 4.dp)) { Text(name) }
                    }
                }
            }
        }
    }, confirmButton = { TextButton(dismiss) { Text("Done") } })
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal fun renderEffectThumbnails(context: Context, clip: Clip, checkActive: () -> Unit): Map<String, Bitmap> {
    val uri = Uri.parse(clip.source)
    val source = if (clip.imageMime != null) decodePhoto(context, uri, 256) else {
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(context, uri)
            requireNotNull(reader.getScaledFrameAtTime((clip.startMs + (clip.endMs - clip.startMs) / 3) * 1000,
                MediaMetadataRetriever.OPTION_CLOSEST, 144, 84))
        } finally { reader.release() }
    }
    val width = 144
    val height = 84
    val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    var eglContext = EGL14.EGL_NO_CONTEXT
    var surface = EGL14.EGL_NO_SURFACE
    try {
        check(EGL14.eglInitialize(display, IntArray(1), 0, IntArray(1), 0))
        val configs = arrayOfNulls<EGLConfig>(1)
        val attributes = intArrayOf(EGL14.EGL_RENDERABLE_TYPE,EGL14.EGL_OPENGL_ES2_BIT,EGL14.EGL_SURFACE_TYPE,EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE,8,EGL14.EGL_GREEN_SIZE,8,EGL14.EGL_BLUE_SIZE,8,EGL14.EGL_ALPHA_SIZE,8,EGL14.EGL_NONE)
        check(EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, IntArray(1), 0))
        eglContext = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION,2,EGL14.EGL_NONE), 0)
        surface = EGL14.eglCreatePbufferSurface(display, configs[0], intArrayOf(EGL14.EGL_WIDTH,width,EGL14.EGL_HEIGHT,height,EGL14.EGL_NONE), 0)
        check(EGL14.eglMakeCurrent(display, surface, surface, eglContext))
        GLES20.glViewport(0, 0, width, height)
        val texture = IntArray(1)
        GLES20.glGenTextures(1, texture, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_S,GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_T,GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, source, 0)
        val pixels = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
        return StudioEffect.names.associateWith { name ->
            checkActive()
            val program = StudioShader(StudioEffect(name)).toGlShaderProgram(context, false)
            try {
                program.configure(width, height)
                program.drawFrame(texture[0], 0)
                pixels.clear()
                GLES20.glReadPixels(0,0,width,height,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,pixels)
                Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(pixels) }
            } finally { program.release() }
        }
    } finally {
        EGL14.eglMakeCurrent(display,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_CONTEXT)
        if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display,surface)
        if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display,eglContext)
        EGL14.eglTerminate(display)
        source.recycle()
    }
}
