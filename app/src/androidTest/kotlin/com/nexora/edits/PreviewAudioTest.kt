@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nexora.edits

import android.content.ContentValues
import android.provider.MediaStore
import org.json.JSONObject
import android.net.Uri
import android.util.Log
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Measures decoded PCM delivered to the production playback sink, without microphone access. */
internal fun measurePreview(project: Project): Float {
    val meter = PreviewMeter()
    val done = CountDownLatch(1)
    var error: PlaybackException? = null
    lateinit var player: Player
    ActivityScenario.launch(MainActivity::class.java).use { activity ->
        activity.onActivity { host ->
            player = previewPlayer(host, project, meter)
            val view = PlayerView(host)
            host.setContentView(view)
            view.player = player
            player.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) done.countDown()
                }
                override fun onPlayerError(reason: PlaybackException) { error = reason; done.countDown() }
            })
            player.prepare()
            player.play()
        }
        try {
            assertTrue("Preview did not reach the end", done.await(30, TimeUnit.SECONDS))
            error?.let { throw AssertionError("Preview failed", it) }
        } finally { activity.onActivity { player.release() } }
    }
    Log.i("NexoraAudioQA", "Peak buffer RMS for " + project.title + " = " + meter.peakRms)
    if (InstrumentationRegistry.getArguments().getString("captureStudio") == "true") {
        val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
        val record = JSONObject().put("fixture", project.title).put("peakBufferRms", meter.peakRms.toDouble())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "audio-" + project.title.replace(' ', '-') + ".json")
            put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/Nexora-QA")
        }
        val uri = requireNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values))
        requireNotNull(resolver.openOutputStream(uri)).use { it.write(record.toString().encodeToByteArray()) }
    }
    return meter.peakRms
}

@RunWith(AndroidJUnit4::class)
class PreviewAudioTest {
    @Test fun sourceToneReachesOutputAndSourceMuteSilencesIt() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = File.createTempFile("tone", ".mp4", context.cacheDir)
        try {
            instrumentation.context.assets.open("timeline.mp4").use { input -> file.outputStream().use { input.copyTo(it) } }
            val clip = readClip(context, Uri.fromFile(file))
            assertTrue(clip.hasAudio)
            val project = Project(title = "Input tone", clips = listOf(clip))
            assertTrue("Preview PCM was silent", measurePreview(project) > .015f)
            assertEquals(0f, measurePreview(project.copy(title = "Muted tone", clips = listOf(clip.copy(mute = true)))), .001f)
        } finally { file.delete() }
    }
}
