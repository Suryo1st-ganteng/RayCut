package com.raycut.app.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.StatFs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

enum class NetworkType {
    WIFI_OR_ETHERNET,
    CELLULAR,
    OFFLINE
}

class ModelManager(private val context: Context) {

    val specs: List<AiModelSpec> = ModelConfigLoader.loadFromAssets(context)

    private val modelsRootDir: File = File(context.filesDir, "ai_models").apply { mkdirs() }
    private val downloadJobs = ConcurrentHashMap<String, Job>()
    private val pauseFlags = ConcurrentHashMap<String, Boolean>()

    private val _states = MutableStateFlow<Map<String, ModelInstallState>>(
        specs.associate { spec -> spec.id to initialStateFor(spec) }
    )
    val states: StateFlow<Map<String, ModelInstallState>> = _states.asStateFlow()

    private fun modelDir(modelId: String): File = File(modelsRootDir, modelId).apply { mkdirs() }
    private fun modelFile(modelId: String): File = File(modelDir(modelId), "$modelId.tflite")
    private fun partialFile(modelId: String, format: String): File {
        val ext = if (format.equals("ZIP", ignoreCase = true)) "zip.part" else "tflite.part"
        return File(modelDir(modelId), "$modelId.$ext")
    }

    private fun initialStateFor(spec: AiModelSpec): ModelInstallState {
        val file = modelFile(spec.id)
        return if (file.exists() && file.length() > 1024L) {
            ModelInstallState.Ready(file.absolutePath, "Siap (validasi saat digunakan)")
        } else {
            ModelInstallState.NotInstalled
        }
    }

    fun getModelFileIfReady(modelId: String): File? {
        val state = _states.value[modelId]
        return if (state is ModelInstallState.Ready) {
            File(state.filePath).takeIf { it.exists() }
        } else {
            null
        }
    }

    fun getNetworkType(): NetworkType {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkType.OFFLINE
        val network = cm.activeNetwork ?: return NetworkType.OFFLINE
        val caps = cm.getNetworkCapabilities(network) ?: return NetworkType.OFFLINE
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkType.WIFI_OR_ETHERNET
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkType.CELLULAR
            else -> NetworkType.OFFLINE
        }
    }

    fun getAvailableSpaceMb(): Double {
        return try {
            val stat = StatFs(modelsRootDir.absolutePath)
            (stat.availableBytes.toDouble()) / (1024.0 * 1024.0)
        } catch (_: Exception) {
            0.0
        }
    }

    fun startOrResumeDownload(spec: AiModelSpec, scope: CoroutineScope) {
        if (getNetworkType() == NetworkType.OFFLINE) {
            updateState(spec.id, ModelInstallState.Failed("Tidak ada koneksi internet."))
            return
        }
        val freeMb = getAvailableSpaceMb()
        if (freeMb < spec.minFreeSpaceMb) {
            updateState(
                spec.id,
                ModelInstallState.Failed(
                    "Ruang penyimpanan tidak cukup. Dibutuhkan ~${spec.minFreeSpaceMb.toInt()} MB, tersedia ${freeMb.toInt()} MB."
                )
            )
            return
        }

        pauseFlags[spec.id] = false
        downloadJobs[spec.id]?.cancel()

        val job = scope.launch(Dispatchers.IO) {
            val part = partialFile(spec.id, spec.format)
            try {
                val existingBytes = if (part.exists()) part.length() else 0L
                val conn = (URL(spec.downloadUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                    if (existingBytes > 0L) {
                        setRequestProperty("Range", "bytes=$existingBytes-")
                    }
                }
                conn.connect()

                val code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                    updateState(spec.id, ModelInstallState.Failed("Gagal mengunduh (HTTP $code)."))
                    return@launch
                }

                val isResume = (code == HttpURLConnection.HTTP_PARTIAL) && existingBytes > 0L
                val contentLength = conn.contentLengthLong.takeIf { it > 0L } ?: (spec.approxSizeMb * 1024 * 1024).toLong()
                val totalBytes = if (isResume) existingBytes + contentLength else contentLength

                if (!isResume && part.exists()) {
                    part.delete()
                }

                var downloaded = if (isResume) existingBytes else 0L
                updateState(
                    spec.id,
                    ModelInstallState.Downloading(
                        progressPercent = ((downloaded * 100L) / totalBytes.coerceAtLeast(1L)).toInt().coerceIn(0, 100),
                        downloadedBytes = downloaded,
                        totalBytes = totalBytes,
                        isPaused = false
                    )
                )

                conn.inputStream.use { input ->
                    RandomAccessFile(part, "rw").use { raf ->
                        if (isResume) raf.seek(existingBytes)
                        val buffer = ByteArray(32 * 1024)
                        var lastUiUpdate = 0L
                        while (true) {
                            if (pauseFlags[spec.id] == true) {
                                updateState(
                                    spec.id,
                                    ModelInstallState.Downloading(
                                        progressPercent = ((downloaded * 100L) / totalBytes.coerceAtLeast(1L)).toInt().coerceIn(0, 100),
                                        downloadedBytes = downloaded,
                                        totalBytes = totalBytes,
                                        isPaused = true
                                    )
                                )
                                return@launch
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            raf.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastUiUpdate > 150L) {
                                lastUiUpdate = now
                                updateState(
                                    spec.id,
                                    ModelInstallState.Downloading(
                                        progressPercent = ((downloaded * 100L) / totalBytes.coerceAtLeast(1L)).toInt().coerceIn(0, 100),
                                        downloadedBytes = downloaded,
                                        totalBytes = totalBytes,
                                        isPaused = false
                                    )
                                )
                            }
                        }
                    }
                }
                conn.disconnect()

                // Extract if ZIP, else move directly
                val targetFile = modelFile(spec.id)
                if (spec.format.equals("ZIP", ignoreCase = true)) {
                    updateState(spec.id, ModelInstallState.Processing("Mengekstrak arsip model..."))
                    val extracted = extractFirstTfliteFromZip(part, targetFile)
                    part.delete()
                    if (!extracted) {
                        updateState(spec.id, ModelInstallState.Failed("File .tflite tidak ditemukan di dalam arsip ZIP."))
                        return@launch
                    }
                } else {
                    if (targetFile.exists()) targetFile.delete()
                    if (!part.renameTo(targetFile)) {
                        part.copyTo(targetFile, overwrite = true)
                        part.delete()
                    }
                }

                // Validate with test inference
                updateState(spec.id, ModelInstallState.Processing("Memvalidasi model dengan uji inferensi..."))
                val validation = LiteRtModelValidator.validateModel(targetFile, spec)
                if (validation.isValid) {
                    updateState(spec.id, ModelInstallState.Ready(targetFile.absolutePath, validation.backendLabel))
                } else {
                    targetFile.delete()
                    updateState(spec.id, ModelInstallState.Failed(validation.message))
                }
            } catch (_: CancellationException) {
                // Keep partial file so user can resume
            } catch (e: Exception) {
                updateState(
                    spec.id,
                    ModelInstallState.Failed(e.localizedMessage ?: "Gagal mengunduh model.")
                )
            }
        }
        downloadJobs[spec.id] = job
    }

    fun pauseDownload(modelId: String) {
        pauseFlags[modelId] = true
    }

    suspend fun importManualTflite(spec: AiModelSpec, uri: Uri): Unit = withContext(Dispatchers.IO) {
        try {
            updateState(spec.id, ModelInstallState.Processing("Mengimpor file .tflite..."))
            val targetFile = modelFile(spec.id)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output)
                }
            } ?: run {
                updateState(spec.id, ModelInstallState.Failed("Tidak dapat membaca file yang dipilih."))
                return@withContext
            }

            updateState(spec.id, ModelInstallState.Processing("Memvalidasi model dengan uji inferensi..."))
            val validation = LiteRtModelValidator.validateModel(targetFile, spec)
            if (validation.isValid) {
                updateState(spec.id, ModelInstallState.Ready(targetFile.absolutePath, validation.backendLabel))
            } else {
                targetFile.delete()
                updateState(spec.id, ModelInstallState.Failed(validation.message))
            }
        } catch (e: Exception) {
            updateState(spec.id, ModelInstallState.Failed(e.localizedMessage ?: "Gagal mengimpor model."))
        }
    }

    fun deleteModel(spec: AiModelSpec) {
        downloadJobs[spec.id]?.cancel()
        pauseFlags[spec.id] = false
        modelFile(spec.id).delete()
        partialFile(spec.id, spec.format).delete()
        updateState(spec.id, ModelInstallState.NotInstalled)
    }

    private fun extractFirstTfliteFromZip(zipFile: File, targetFile: File): Boolean {
        ZipInputStream(BufferedInputStream(zipFile.inputStream())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name.endsWith(".tflite", ignoreCase = true)) {
                    FileOutputStream(targetFile).use { out ->
                        zis.copyTo(out)
                    }
                    zis.closeEntry()
                    return true
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return false
    }

    private fun updateState(modelId: String, state: ModelInstallState) {
        _states.update { current ->
            current + (modelId to state)
        }
    }
}
