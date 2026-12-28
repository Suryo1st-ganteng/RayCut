package com.raycut.app.editor

object TimelineOperations {

    const val MIN_CLIP_DURATION_MS = 200L
    const val MIN_SPEED = 0.25f
    const val MAX_SPEED = 4.0f

    fun addClip(clips: List<VideoClip>, newClip: VideoClip): List<VideoClip> {
        return clips + newClip
    }

    fun removeClip(clips: List<VideoClip>, clipId: String): List<VideoClip> {
        return clips.filterNot { it.id == clipId }
    }

    fun trimClip(
        clips: List<VideoClip>,
        clipId: String,
        newStartMs: Long,
        newEndMs: Long
    ): List<VideoClip> {
        return clips.map { clip ->
            if (clip.id != clipId) return@map clip
            val safeStart = newStartMs.coerceIn(0L, (clip.sourceDurationMs - MIN_CLIP_DURATION_MS).coerceAtLeast(0L))
            val safeEnd = newEndMs.coerceIn(safeStart + MIN_CLIP_DURATION_MS.coerceAtMost(clip.sourceDurationMs), clip.sourceDurationMs)
            clip.copy(trimStartMs = safeStart, trimEndMs = safeEnd)
        }
    }

    fun setClipSpeed(
        clips: List<VideoClip>,
        clipId: String,
        speed: Float
    ): List<VideoClip> {
        val clamped = speed.coerceIn(MIN_SPEED, MAX_SPEED)
        return clips.map { clip ->
            if (clip.id == clipId) clip.copy(speed = clamped) else clip
        }
    }

    fun splitClipAt(
        clips: List<VideoClip>,
        clipId: String,
        splitSourcePositionMs: Long
    ): List<VideoClip> {
        val result = mutableListOf<VideoClip>()
        for (clip in clips) {
            if (clip.id != clipId) {
                result += clip
                continue
            }
            val minSplit = clip.trimStartMs + MIN_CLIP_DURATION_MS
            val maxSplit = clip.trimEndMs - MIN_CLIP_DURATION_MS
            if (splitSourcePositionMs in minSplit..maxSplit) {
                result += clip.copy(trimEndMs = splitSourcePositionMs)
                result += clip.copy(
                    id = "${clip.id}_b_${splitSourcePositionMs}",
                    trimStartMs = splitSourcePositionMs
                )
            } else {
                result += clip
            }
        }
        return result
    }

    fun moveClip(clips: List<VideoClip>, fromIndex: Int, toIndex: Int): List<VideoClip> {
        if (fromIndex !in clips.indices || toIndex !in clips.indices || fromIndex == toIndex) {
            return clips
        }
        val mutable = clips.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        return mutable
    }

    fun totalDurationMs(clips: List<VideoClip>): Long {
        return clips.sumOf { it.effectiveDurationMs }
    }

    fun formatTimeMs(ms: Long): String {
        val safeMs = ms.coerceAtLeast(0L)
        val totalSeconds = safeMs / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        val tenths = (safeMs % 1000L) / 100L
        return "%02d:%02d.%d".format(minutes, seconds, tenths)
    }
}
