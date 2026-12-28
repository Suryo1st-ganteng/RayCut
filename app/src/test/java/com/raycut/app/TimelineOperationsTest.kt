package com.raycut.app

import com.raycut.app.editor.TimelineOperations
import com.raycut.app.editor.VideoClip
import org.junit.Assert.assertEquals
import org.junit.Test

class TimelineOperationsTest {

    @Test
    fun trimClip_clampsToBounds() {
        val clip = VideoClip(id = "c1", uriString = "file:///a.mp4", displayName = "a.mp4", sourceDurationMs = 10_000L)
        val trimmed = TimelineOperations.trimClip(listOf(clip), "c1", 2_000L, 12_000L)
        assertEquals(2_000L, trimmed[0].trimStartMs)
        assertEquals(10_000L, trimmed[0].trimEndMs)
    }

    @Test
    fun setClipSpeed_updatesEffectiveDuration() {
        val clip = VideoClip(id = "c1", uriString = "file:///a.mp4", displayName = "a.mp4", sourceDurationMs = 4_000L)
        val spedUp = TimelineOperations.setClipSpeed(listOf(clip), "c1", 2.0f)
        assertEquals(2_000L, spedUp[0].effectiveDurationMs)
    }

    @Test
    fun splitClipAt_createsTwoContiguousClips() {
        val clip = VideoClip(id = "c1", uriString = "file:///a.mp4", displayName = "a.mp4", sourceDurationMs = 6_000L)
        val split = TimelineOperations.splitClipAt(listOf(clip), "c1", 3_000L)
        assertEquals(2, split.size)
        assertEquals(0L, split[0].trimStartMs)
        assertEquals(3_000L, split[0].trimEndMs)
        assertEquals(3_000L, split[1].trimStartMs)
        assertEquals(6_000L, split[1].trimEndMs)
    }

    @Test
    fun formatTimeMs_formatsCorrectly() {
        assertEquals("01:05.3", TimelineOperations.formatTimeMs(65_300L))
    }
}
