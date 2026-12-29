package com.raycut.app.editor

import android.net.Uri
import java.util.UUID

enum class UpscaleMode(val label: String) {
    NONE("Mati"),
    FSR1_SHADER("Shader FSR 1"),
    REAL_ESRGAN("Real-ESRGAN (AI)")
}

enum class ColorPreset(val label: String) {
    NONE("Asli"),
    CINEMATIC("Cinematic"),
    NEON("Neon"),
    REALISTIC("Realistic")
}

enum class ExportResolution(val label: String, val width: Int, val height: Int) {
    P720("720p", 1280, 720),
    P1080("1080p", 1920, 1080)
}

enum class ExportFps(val label: String, val fps: Int) {
    FPS_30("30 fps", 30),
    FPS_60("60 fps", 60)
}

data class VideoClip(
    val id: String = UUID.randomUUID().toString(),
    val uriString: String,
    val displayName: String,
    val sourceDurationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = sourceDurationMs,
    val speed: Float = 1.0f
) {
    val effectiveDurationMs: Long
        get() = ((trimEndMs - trimStartMs).coerceAtLeast(0L) / speed.coerceIn(0.25f, 4.0f)).toLong()
}

data class TextOverlay(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val startMs: Long = 0L,
    val endMs: Long = 5000L,
    val positionYFraction: Float = 0.8f,
    val colorHex: Long = 0xFFFFFFFF
)

data class AudioTrack(
    val uriString: String,
    val displayName: String,
    val volume: Float = 0.7f
)

enum class RetextureStyle(val label: String, val modelId: String?) {
    NONE("Mati", null),
    CANDY("Candy", "style_candy"),
    MOSAIC("Mosaic", "style_mosaic"),
    RAIN_PRINCESS("Rain Princess", "style_rain_princess"),
    UDNIE("Udnie", "style_udnie")
}

enum class RealisticMode(val label: String) {
    FAST("Mode Cepat"),
    QUALITY("Mode Kualitas")
}

data class RealisticPresetSettings(
    val enabled: Boolean = false,
    val intensity: Float = 0.5f,
    val mode: RealisticMode = RealisticMode.FAST,
    val aoEnabled: Boolean = true,
    val fogEnabled: Boolean = true,
    val bgBlurEnabled: Boolean = true,
    val filmicToneEnabled: Boolean = true,
    val bloomEnabled: Boolean = true,
    val grainEnabled: Boolean = true,
    val vignetteEnabled: Boolean = true,
    val motionBlurEnabled: Boolean = true,
    val hudExclusionEnabled: Boolean = false,
    val hudTopFraction: Float = 0.14f,
    val hudBottomFraction: Float = 0.16f
)

data class EffectSettings(
    val upscaleMode: UpscaleMode = UpscaleMode.NONE,
    val upscaleIntensity: Float = 0.5f,
    val bloomIntensity: Float = 0.0f,
    val rtLookAoIntensity: Float = 0.0f,
    val rtLookReflectionIntensity: Float = 0.0f,
    val colorPreset: ColorPreset = ColorPreset.NONE,
    val colorPresetIntensity: Float = 0.7f,
    val msaa4x4Enabled: Boolean = false,
    val msaa4x4Intensity: Float = 0.6f,
    val retextureStyle: RetextureStyle = RetextureStyle.NONE,
    val retextureIntensity: Float = 0.7f,
    val realisticPreset: RealisticPresetSettings = RealisticPresetSettings(),
    val smoothFpsEnabled: Boolean = false,
    val splitPreviewEnabled: Boolean = false,
    val splitPosition: Float = 0.5f
)

data class ExportSettings(
    val resolution: ExportResolution = ExportResolution.P1080,
    val fps: ExportFps = ExportFps.FPS_60,
    val outputFileName: String = "raycut_export_${System.currentTimeMillis()}.mp4"
)

sealed interface ExportState {
    data object Idle : ExportState
    data class Exporting(val progressPercent: Int, val message: String = "Mengekspor video...") : ExportState
    data class Completed(val outputPath: String, val sizeBytes: Long) : ExportState
    data class Cancelled(val message: String = "Ekspor dibatalkan.") : ExportState
    data class Failed(val errorMessage: String) : ExportState
}

data class EditorProject(
    val clips: List<VideoClip> = emptyList(),
    val textOverlays: List<TextOverlay> = emptyList(),
    val audioTrack: AudioTrack? = null,
    val effects: EffectSettings = EffectSettings(),
    val selectedClipId: String? = null
) {
    val totalDurationMs: Long
        get() = clips.sumOf { it.effectiveDurationMs }
}
