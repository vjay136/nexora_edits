package com.nexora.editing

import kotlin.test.*

class EditingTest {
    @Test fun splitPreservesTrimmedSourceRangeAndSettings() {
        val clip = Clip("file", 10_000, 1_000, 8_000, true, 0f)
        val (first, second) = clip.split(2_000)
        assertEquals(3_000L, first.endMs)
        assertEquals(first.endMs, second.startMs)
        assertEquals(clip.lengthMs, first.lengthMs + second.lengthMs)
        assertEquals(clip.copy(startMs = 3_000), second)
    }

    @Test fun invalidRangesAreRejected() {
        assertFailsWith<IllegalArgumentException> { Clip("file", 100).split(100) }
        assertFailsWith<IllegalArgumentException> { Clip("file", 100, endMs = 101) }
        assertFailsWith<IllegalArgumentException> { PhotoCommand.Brightness(Float.NaN) }
        assertFailsWith<IllegalArgumentException> { PhotoCommand.Rotate(360) }
        assertFailsWith<IllegalArgumentException> { PhotoCommand.Caption("a\nb") }
    }

    @Test fun historyUndoRedoAndBranch() {
        val history = History(0)
        history.commit(1)
        history.commit(2)
        assertEquals(1, history.undo())
        assertEquals(2, history.redo())
        history.undo()
        history.commit(3)
        assertFalse(history.canRedo)
        assertEquals(1, history.undo())
    }

    @Test fun confirmedPlanComposesOperations() {
        val edit = listOf(PhotoCommand.Rotate(-90), PhotoCommand.Saturation(0f), PhotoCommand.Caption("Evening"))
            .fold(PhotoEdit()) { current, command -> command.apply(current) }
        assertEquals(270, edit.rotation)
        assertEquals(0f, edit.saturation)
        assertEquals("Evening", edit.caption)
    }
}
