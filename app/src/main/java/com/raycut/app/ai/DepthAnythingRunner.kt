package com.raycut.app.ai

import android.graphics.Bitmap
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Runner for Depth Anything V2 Small (INT8/FP32 TFLite).
 *
 * Input spec:
 * - Float32 [1, 3, 518, 686] NCHW
 * - RGB divided by 255.0
 * - Normalized with mean = [0.485, 0.456, 0.406], std = [0.229, 0.224, 0.225]
 * - GPU delegate forced to FP32 (isPrecisionLossAllowed = false) with CPU fallback
 */
class DepthAnythingRunner(private val modelFile: File) : AutoCloseable {

    companion object {
        const val INPUT_HEIGHT = 518
        const val INPUT_WIDTH = 686
        const val CHANNELS = 3
        val MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
        val STD = floatArrayOf(0.229f, 0.224f, 0.225f)

        /**
         * Pure preprocessing helper (unit-testable without Android Context/GPU).
         * Converts ARGB packed pixels (length = width * height) to float32 NCHW array.
         */
        fun preprocessArgbToNchw(
            argbPixels: IntArray,
            width: Int = INPUT_WIDTH,
            height: Int = INPUT_HEIGHT
        ): FloatArray {
            val planeSize = width * height
            val output = FloatArray(CHANNELS * planeSize)
            for (i in 0 until planeSize) {
                val pixel = argbPixels[i]
                val r = ((pixel shr 16) and 0xFF) / 255.0f
                val g = ((pixel shr 8) and 0xFF) / 255.0f
                val b = (pixel and 0xFF) / 255.0f
                output[i] = (r - MEAN[0]) / STD[0]
                output[planeSize + i] = (g - MEAN[1]) / STD[1]
                output[2 * planeSize + i] = (b - MEAN[2]) / STD[2]
            }
            return output
        }

        fun normalizeDepthMap(rawDepth: FloatArray): FloatArray {
            if (rawDepth.isEmpty()) return rawDepth
            var minVal = Float.POSITIVE_INFINITY
            var maxVal = Float.NEGATIVE_INFINITY
            for (v in rawDepth) {
                if (v < minVal) minVal = v
                if (v > maxVal) maxVal = v
            }
            val range = (maxVal - minVal).coerceAtLeast(1e-6f)
            return FloatArray(rawDepth.size) { i ->
                ((rawDepth[i] - minVal) / range).coerceIn(0f, 1f)
            }
        }
    }

    private var bundle: InterpreterBundle? = null

    val backendLabel: String
        get() = bundle?.backendLabel ?: "Belum dimuat"

    fun ensureLoaded() {
        if (bundle == null) {
            bundle = LiteRtInterpreterFactory.create(modelFile, forceGpuFp32 = true)
        }
    }

    fun estimateDepth(bitmap: Bitmap): FloatArray {
        ensureLoaded()
        val activeBundle = bundle ?: throw IllegalStateException("Model Depth Anything belum siap.")
        val scaled = Bitmap.createScaledBitmap(bitmap, INPUT_WIDTH, INPUT_HEIGHT, true)
        val pixels = IntArray(INPUT_WIDTH * INPUT_HEIGHT)
        scaled.getPixels(pixels, 0, INPUT_WIDTH, 0, 0, INPUT_WIDTH, INPUT_HEIGHT)
        if (scaled !== bitmap) scaled.recycle()

        val nchw = preprocessArgbToNchw(pixels, INPUT_WIDTH, INPUT_HEIGHT)
        val inputBuffer = ByteBuffer.allocateDirect(nchw.size * 4).order(ByteOrder.nativeOrder())
        inputBuffer.asFloatBuffer().put(nchw)
        inputBuffer.rewind()

        val outputCount = INPUT_WIDTH * INPUT_HEIGHT
        val outputBuffer = ByteBuffer.allocateDirect(outputCount * 4).order(ByteOrder.nativeOrder())
        activeBundle.interpreter.run(inputBuffer, outputBuffer)

        outputBuffer.rewind()
        val rawDepth = FloatArray(outputCount)
        outputBuffer.asFloatBuffer().get(rawDepth)
        return normalizeDepthMap(rawDepth)
    }

    override fun close() {
        bundle?.close()
        bundle = null
    }
}
