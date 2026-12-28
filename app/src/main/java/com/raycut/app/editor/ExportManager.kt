package com.raycut.app.editor

import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.raycut.app.effects.EffectPipelineBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

@OptIn(UnstableApi::class)
class ExportManager(private val context: Context) {

    private val _state = MutableStateFlow<ExportState>(ExportState.Idle)
    val state: StateFlow<ExportState> = _state.asStateFlow()

    private var activeTransformer: Transformer? = null
    private var progressJob: Job? = null

    fun startExport(
        project: EditorProject,
        settings: ExportSettings,
        scope: CoroutineScope
    ) {
        if (project.clips.isEmpty()) {
            _state.value = ExportState.Failed("Tambahkan minimal satu klip video sebelum ekspor.")
            return
        }

        cancelExport()

        val moviesDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
            ?: context.filesDir
        if (!moviesDir.exists()) moviesDir.mkdirs()
        val outputFile = File(moviesDir, settings.outputFileName)
        if (outputFile.exists()) outputFile.delete()

        val videoEffects = mutableListOf<Effect>().apply {
            add(
                Presentation.createForWidthAndHeight(
                    settings.resolution.width,
                    settings.resolution.height,
                    Presentation.LAYOUT_SCALE_TO_FIT
                )
            )
            addAll(EffectPipelineBuilder.buildVideoEffects(project.effects, forExport = true))
        }

        val editedVideoItems = project.clips.map { clip ->
            val mediaItem = MediaItem.Builder()
                .setUri(Uri.parse(clip.uriString))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs)
                        .setEndPositionMs(clip.trimEndMs)
                        .build()
                )
                .build()

            val audioProcessors = if (clip.speed != 1.0f) {
                listOf(SonicAudioProcessor().apply { setSpeed(clip.speed) })
            } else {
                emptyList()
            }

            EditedMediaItem.Builder(mediaItem)
                .setEffects(Effects(audioProcessors, videoEffects))
                .build()
        }

        val sequences = mutableListOf<EditedMediaItemSequence>()
        sequences.add(EditedMediaItemSequence(editedVideoItems))

        project.audioTrack?.let { audio ->
            val audioItem = MediaItem.fromUri(Uri.parse(audio.uriString))
            val editedAudio = EditedMediaItem.Builder(audioItem)
                .setRemoveVideo(true)
                .build()
            sequences.add(EditedMediaItemSequence(listOf(editedAudio)))
        }

        val composition = Composition.Builder(sequences).build()

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    progressJob?.cancel()
                    activeTransformer = null
                    _state.value = ExportState.Completed(
                        outputPath = outputFile.absolutePath,
                        sizeBytes = if (outputFile.exists()) outputFile.length() else 0L
                    )
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    progressJob?.cancel()
                    activeTransformer = null
                    _state.value = ExportState.Failed(
                        exportException.localizedMessage ?: "Ekspor gagal karena kesalahan tidak dikenal."
                    )
                }
            })
            .build()

        activeTransformer = transformer
        _state.value = ExportState.Exporting(0, "Menyiapkan ekspor ${settings.resolution.label} ${settings.fps.label}...")
        transformer.start(composition, outputFile.absolutePath)

        val progressHolder = ProgressHolder()
        progressJob = scope.launch(Dispatchers.Main) {
            while (activeTransformer != null) {
                val progressState = transformer.getProgress(progressHolder)
                if (progressState == Transformer.PROGRESS_STATE_AVAILABLE) {
                    _state.value = ExportState.Exporting(
                        progressPercent = progressHolder.progress.coerceIn(0, 100),
                        message = "Mengekspor ${settings.resolution.label} ${settings.fps.label}..."
                    )
                }
                delay(200L)
            }
        }
    }

    fun cancelExport() {
        progressJob?.cancel()
        progressJob = null
        activeTransformer?.let {
            it.cancel()
            activeTransformer = null
            _state.value = ExportState.Cancelled()
        }
    }

    fun reset() {
        _state.value = ExportState.Idle
    }
}
