package com.raycut.app.editor

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultAssetLoaderFactory
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.DefaultEncoderFactory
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

        val tempDir = File(context.cacheDir, "raycut_exports").apply { mkdirs() }
        val outputFile = File(tempDir, settings.outputFileName)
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

        val decoderFactory = DefaultDecoderFactory.Builder(context)
            .setEnableDecoderFallback(true)
            .build()
        val assetLoaderFactory = DefaultAssetLoaderFactory(
            context,
            decoderFactory,
            androidx.media3.common.util.Clock.DEFAULT
        )
        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setEnableFallback(true)
            .build()

        val transformer = Transformer.Builder(context)
            .setAssetLoaderFactory(assetLoaderFactory)
            .setEncoderFactory(encoderFactory)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    progressJob?.cancel()
                    activeTransformer = null
                    val fileSize = if (outputFile.exists()) outputFile.length() else 0L
                    _state.value = ExportState.Exporting(100, "Menyimpan ke Movies/RayCut...")
                    scope.launch(Dispatchers.IO) {
                        val savedPath = saveToPublicMovies(outputFile, settings.outputFileName)
                        _state.value = ExportState.Completed(
                            outputPath = savedPath,
                            sizeBytes = fileSize
                        )
                    }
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
        try {
            transformer.start(composition, outputFile.absolutePath)
        } catch (e: Throwable) {
            activeTransformer = null
            _state.value = ExportState.Failed("Gagal memulai ekspor: ${e.localizedMessage ?: "perangkat tidak mendukung efek/resolusi ini"}")
            return
        }

        val progressHolder = ProgressHolder()
        progressJob = scope.launch(Dispatchers.Main) {
            while (true) {
                val t = activeTransformer ?: break
                try {
                    val progressState = t.getProgress(progressHolder)
                    if (progressState == Transformer.PROGRESS_STATE_AVAILABLE) {
                        _state.value = ExportState.Exporting(
                            progressPercent = progressHolder.progress.coerceIn(0, 100),
                            message = "Mengekspor ${settings.resolution.label} ${settings.fps.label}..."
                        )
                    }
                } catch (_: Throwable) {
                    break
                }
                delay(250L)
            }
        }
    }

    fun cancelExport() {
        progressJob?.cancel()
        progressJob = null
        activeTransformer?.let { t ->
            activeTransformer = null
            try {
                t.cancel()
            } catch (_: Throwable) {
            }
            _state.value = ExportState.Cancelled()
        }
    }

    fun reset() {
        _state.value = ExportState.Idle
    }

    private fun saveToPublicMovies(tempFile: File, fileName: String): String {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Video.Media.MIME_TYPE, MimeTypes.VIDEO_MP4)
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/RayCut")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return tempFile.absolutePath

                resolver.openOutputStream(uri)?.use { out ->
                    tempFile.inputStream().use { input -> input.copyTo(out) }
                }

                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                tempFile.delete()
                "Movies/RayCut/$fileName"
            } else {
                @Suppress("DEPRECATION")
                val publicDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                    "RayCut"
                ).apply { mkdirs() }
                val destFile = File(publicDir, fileName)
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(destFile.absolutePath),
                    arrayOf(MimeTypes.VIDEO_MP4),
                    null
                )
                destFile.absolutePath
            }
        } catch (_: Exception) {
            tempFile.absolutePath
        }
    }
}
