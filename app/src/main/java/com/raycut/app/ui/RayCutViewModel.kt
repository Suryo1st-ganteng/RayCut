package com.raycut.app.ui

import android.app.Application
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.raycut.app.ai.AiModelSpec
import com.raycut.app.ai.ModelInstallState
import com.raycut.app.ai.ModelManager
import com.raycut.app.ai.NetworkType
import com.raycut.app.editor.AudioTrack
import com.raycut.app.editor.ColorPreset
import com.raycut.app.editor.EditorProject
import com.raycut.app.editor.ExportManager
import com.raycut.app.editor.ExportSettings
import com.raycut.app.editor.ExportState
import com.raycut.app.editor.RealisticMode
import com.raycut.app.editor.RealisticPresetSettings
import com.raycut.app.editor.RetextureStyle
import com.raycut.app.editor.TextOverlay
import com.raycut.app.editor.TimelineOperations
import com.raycut.app.editor.UpscaleMode
import com.raycut.app.editor.VideoClip
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RayCutViewModel(application: Application) : AndroidViewModel(application) {

    val modelManager = ModelManager(application)
    val exportManager = ExportManager(application)

    private val _project = MutableStateFlow(EditorProject())
    val project: StateFlow<EditorProject> = _project.asStateFlow()

    private val _noticeMessage = MutableStateFlow<String?>(null)
    val noticeMessage: StateFlow<String?> = _noticeMessage.asStateFlow()

    private val _pendingCellularModel = MutableStateFlow<AiModelSpec?>(null)
    val pendingCellularModel: StateFlow<AiModelSpec?> = _pendingCellularModel.asStateFlow()

    val modelStates: StateFlow<Map<String, ModelInstallState>> = modelManager.states
    val exportState: StateFlow<ExportState> = exportManager.state
    val modelSpecs: List<AiModelSpec> = modelManager.specs

    fun importVideo(uri: Uri) {
        val ctx = getApplication<Application>()
        val name = queryDisplayName(uri) ?: "klip_game.mp4"
        val durationMs = queryDurationMs(uri).coerceAtLeast(1000L)
        val clip = VideoClip(
            uriString = uri.toString(),
            displayName = name,
            sourceDurationMs = durationMs
        )
        _project.update { current ->
            val updated = TimelineOperations.addClip(current.clips, clip)
            current.copy(clips = updated, selectedClipId = clip.id)
        }
        showNotice("Klip ditambahkan: $name")
    }

    fun selectClip(clipId: String) {
        _project.update { it.copy(selectedClipId = clipId) }
    }

    fun removeClip(clipId: String) {
        _project.update { current ->
            val updated = TimelineOperations.removeClip(current.clips, clipId)
            val nextSelected = if (current.selectedClipId == clipId) updated.firstOrNull()?.id else current.selectedClipId
            current.copy(clips = updated, selectedClipId = nextSelected)
        }
    }

    fun splitSelectedClipAtMidpoint() {
        _project.update { current ->
            val selected = current.clips.find { it.id == current.selectedClipId } ?: return@update current
            val mid = (selected.trimStartMs + selected.trimEndMs) / 2L
            current.copy(clips = TimelineOperations.splitClipAt(current.clips, selected.id, mid))
        }
        showNotice("Klip dipotong di tengah.")
    }

    fun setSelectedClipSpeed(speed: Float) {
        _project.update { current ->
            val selectedId = current.selectedClipId ?: return@update current
            current.copy(clips = TimelineOperations.setClipSpeed(current.clips, selectedId, speed))
        }
    }

    fun trimSelectedClip(startFraction: Float, endFraction: Float) {
        _project.update { current ->
            val selected = current.clips.find { it.id == current.selectedClipId } ?: return@update current
            val newStart = (selected.sourceDurationMs * startFraction).toLong()
            val newEnd = (selected.sourceDurationMs * endFraction).toLong()
            current.copy(clips = TimelineOperations.trimClip(current.clips, selected.id, newStart, newEnd))
        }
    }

    fun addTextOverlay(text: String) {
        if (text.isBlank()) return
        _project.update { current ->
            val overlay = TextOverlay(
                text = text.trim(),
                startMs = 0L,
                endMs = current.totalDurationMs.coerceAtLeast(3000L)
            )
            current.copy(textOverlays = current.textOverlays + overlay)
        }
        showNotice("Teks ditambahkan.")
    }

    fun removeTextOverlay(id: String) {
        _project.update { current ->
            current.copy(textOverlays = current.textOverlays.filterNot { it.id == id })
        }
    }

    fun setAudioTrack(uri: Uri) {
        val name = queryDisplayName(uri) ?: "musik_latar.mp3"
        _project.update { it.copy(audioTrack = AudioTrack(uri.toString(), name)) }
        showNotice("Musik latar dipasang: $name")
    }

    fun clearAudioTrack() {
        _project.update { it.copy(audioTrack = null) }
    }

    fun setUpscaleMode(mode: UpscaleMode) {
        if (mode == UpscaleMode.REAL_ESRGAN) {
            val ready = modelManager.getModelFileIfReady("real_esrgan_x4v3") != null
            if (!ready) {
                showNotice("Model Real-ESRGAN belum dipasang. Unduh di Pengaturan > Model AI. Editor tetap memakai shader FSR 1.")
            }
        }
        _project.update { it.copy(effects = it.effects.copy(upscaleMode = mode)) }
    }

    fun setUpscaleIntensity(value: Float) {
        _project.update { it.copy(effects = it.effects.copy(upscaleIntensity = value)) }
    }

    fun setBloomIntensity(value: Float) {
        _project.update { it.copy(effects = it.effects.copy(bloomIntensity = value)) }
    }

    fun setAoIntensity(value: Float) {
        if (value > 0.01f && modelManager.getModelFileIfReady("depth_anything_v2_small") == null) {
            showNotice("Depth Anything V2 belum dipasang. Menggunakan pendekatan AO berbasis shader; unduh model di Pengaturan > Model AI.")
        }
        _project.update { it.copy(effects = it.effects.copy(rtLookAoIntensity = value)) }
    }

    fun setReflectionIntensity(value: Float) {
        _project.update { it.copy(effects = it.effects.copy(rtLookReflectionIntensity = value)) }
    }

    fun setColorPreset(preset: ColorPreset) {
        _project.update { it.copy(effects = it.effects.copy(colorPreset = preset)) }
    }

    fun setColorPresetIntensity(value: Float) {
        _project.update { it.copy(effects = it.effects.copy(colorPresetIntensity = value)) }
    }

    fun setMsaa4x4Enabled(enabled: Boolean) {
        _project.update { it.copy(effects = it.effects.copy(msaa4x4Enabled = enabled)) }
    }

    fun setMsaa4x4Intensity(value: Float) {
        _project.update { it.copy(effects = it.effects.copy(msaa4x4Intensity = value)) }
    }

    fun setRetextureStyle(style: RetextureStyle) {
        val modelId = style.modelId
        if (modelId != null && modelManager.getModelFileIfReady(modelId) == null) {
            showNotice("Model Retexture ${style.label} belum dipasang. Unduh di Pengaturan > Model AI.")
        }
        _project.update { it.copy(effects = it.effects.copy(retextureStyle = style)) }
    }

    fun setRetextureIntensity(value: Float) {
        _project.update { it.copy(effects = it.effects.copy(retextureIntensity = value.coerceIn(0f, 1f))) }
    }

    fun updateRealisticPreset(transform: (RealisticPresetSettings) -> RealisticPresetSettings) {
        _project.update { current ->
            val next = transform(current.effects.realisticPreset)
            if (next.enabled && next.mode == RealisticMode.QUALITY &&
                modelManager.getModelFileIfReady("depth_anything_v2_small") == null
            ) {
                showNotice("Depth Anything V2 belum dipasang. Mode Kualitas memakai cadangan shader sampai model diunduh.")
            }
            current.copy(effects = current.effects.copy(realisticPreset = next))
        }
    }

    fun setSplitPreview(enabled: Boolean) {
        _project.update { it.copy(effects = it.effects.copy(splitPreviewEnabled = enabled)) }
    }

    fun setSplitPosition(position: Float) {
        _project.update { it.copy(effects = it.effects.copy(splitPosition = position.coerceIn(0.05f, 0.95f))) }
    }

    fun startExport(settings: ExportSettings) {
        exportManager.startExport(_project.value, settings, viewModelScope)
    }

    fun cancelExport() {
        exportManager.cancelExport()
    }

    fun resetExportState() {
        exportManager.reset()
    }

    fun requestDownloadModel(spec: AiModelSpec) {
        val network = modelManager.getNetworkType()
        if (network == NetworkType.CELLULAR) {
            _pendingCellularModel.value = spec
        } else {
            modelManager.startOrResumeDownload(spec, viewModelScope)
        }
    }

    fun confirmCellularDownload() {
        _pendingCellularModel.value?.let { spec ->
            modelManager.startOrResumeDownload(spec, viewModelScope)
        }
        _pendingCellularModel.value = null
    }

    fun dismissCellularWarning() {
        _pendingCellularModel.value = null
    }

    fun pauseDownload(modelId: String) {
        modelManager.pauseDownload(modelId)
    }

    fun deleteModel(spec: AiModelSpec) {
        modelManager.deleteModel(spec)
        showNotice("${spec.name} dihapus.")
    }

    fun importManualModel(spec: AiModelSpec, uri: Uri) {
        viewModelScope.launch {
            modelManager.importManualTflite(spec, uri)
        }
    }

    fun showNotice(message: String) {
        _noticeMessage.value = message
    }

    fun clearNotice() {
        _noticeMessage.value = null
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            getApplication<Application>().contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun queryDurationMs(uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(getApplication<Application>(), uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 5000L
        } catch (_: Exception) {
            5000L
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }
}
