package com.nexora.edits

import android.content.ContentValues
import android.graphics.Bitmap
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry

internal fun captureStudioScreen(name: String, ready: (Bitmap) -> Boolean = ::hasDrawnContent) {
    if (InstrumentationRegistry.getArguments().getString("captureStudio") != "true") return
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.waitForIdleSync()
    val deadline = android.os.SystemClock.elapsedRealtime() + 6_000
    var bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
    while (!ready(bitmap)) {
        bitmap.recycle()
        check(android.os.SystemClock.elapsedRealtime() < deadline) { "Timed out capturing $name" }
        android.os.SystemClock.sleep(100)
        bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
    }
    val resolver = instrumentation.targetContext.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.png")
        put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
        put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/Nexora-QA")
    }
    try {
        val uri = checkNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values))
        checkNotNull(resolver.openOutputStream(uri)).use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    } finally { bitmap.recycle() }
}


private fun hasDrawnContent(bitmap: Bitmap): Boolean {
    val colors = mutableSetOf<Int>()
    for (y in bitmap.height / 6 until bitmap.height * 5 / 6 step 9) {
        for (x in 4 until bitmap.width step 9) {
            colors += bitmap.getPixel(x, y)
            if (colors.size >= 16) return true
        }
    }
    return false
}
