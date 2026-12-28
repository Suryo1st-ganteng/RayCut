package com.raycut.app.ai

import android.content.Context
import org.json.JSONObject

data class AiModelSpec(
    val id: String,
    val name: String,
    val description: String,
    val downloadUrl: String,
    val pageUrl: String,
    val format: String,
    val precision: String,
    val license: String,
    val approxSizeMb: Double,
    val minFreeSpaceMb: Double,
    val inputWidth: Int,
    val inputHeight: Int,
    val isNchw: Boolean,
    val forceGpuFp32: Boolean
)

sealed interface ModelInstallState {
    data object NotInstalled : ModelInstallState
    data class Downloading(
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val isPaused: Boolean = false
    ) : ModelInstallState
    data class Processing(val message: String) : ModelInstallState
    data class Ready(val filePath: String, val backendLabel: String) : ModelInstallState
    data class Failed(val reason: String) : ModelInstallState
}

object ModelConfigLoader {
    fun loadFromAssets(context: Context): List<AiModelSpec> {
        val raw = context.assets.open("models.json").bufferedReader().use { it.readText() }
        return parseJson(raw)
    }

    fun parseJson(jsonText: String): List<AiModelSpec> {
        val root = JSONObject(jsonText)
        val arr = root.getJSONArray("models")
        val list = mutableListOf<AiModelSpec>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            list += AiModelSpec(
                id = obj.getString("id"),
                name = obj.getString("name"),
                description = obj.getString("description"),
                downloadUrl = obj.getString("downloadUrl"),
                pageUrl = obj.getString("pageUrl"),
                format = obj.getString("format"),
                precision = obj.getString("precision"),
                license = obj.getString("license"),
                approxSizeMb = obj.getDouble("approxSizeMb"),
                minFreeSpaceMb = obj.getDouble("minFreeSpaceMb"),
                inputWidth = obj.getInt("inputWidth"),
                inputHeight = obj.getInt("inputHeight"),
                isNchw = obj.optBoolean("isNchw", false),
                forceGpuFp32 = obj.optBoolean("forceGpuFp32", false)
            )
        }
        return list
    }
}
