package com.raycut.app.ai

import android.graphics.Bitmap
import android.graphics.Color
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Runner for Fast-Neural-Style-LiteRT (Candy, Mosaic, Rain Princess, Udnie).
 *
 * Spec:
 * - Input / Output: float32 [1, 3, 256, 256] NCHW
 * - RGB range: 0..255 (clamped on output)
 * - GPU delegate with automatic CPU fallback
 * - Preserves original luminance (bright/dark detail) & applies temporal smoothing to reduce flicker
 */
class StyleTransferRunner(private val modelFile: File) : AutoCloseable {

    companion object {
        const val SIZE = 256
        const val CHANNELS = 3

        fun preprocessArgbToNchw255(
            argbPixels: IntArray,
            width: Int = SIZE,
            height: Int = SIZE
        ): FloatArray {
            val planeSize = width * height
            val output = FloatArray(CHANNELS * planeSize)
            for (i in 0 until planeSize) {
                val p = argbPixels[i]
                output[i] = ((p shr 16) and 0xFF).toFloat()
                output[planeSize + i] = ((p shr 8) and 0xFF).toFloat()
                output[2 * planeSize + i] = (p and 0xFF).toFloat()
            }
            return output
        }

        fun postprocessNchw255ToArgb(
            nchw: FloatArray,
            width: Int = SIZE,
            height: Int = SIZE
        ): IntArray {
            val planeSize = width * height
            val pixels = IntArray(planeSize)
            for (i in 0 until planeSize) {
                val r = nchw[i].coerceIn(0f, 255f).toInt()
                val g = nchw[planeSize + i].coerceIn(0f, 255f).toInt()
                val b = nchw[2 * planeSize + i].coerceIn(0f, 255f).toInt()
                pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            return pixels
        }

        /**
         * Preserves original bright-dark luminance detail when blending stylized pixels.
         */
        fun blendWithLuminancePreservation(
            originalArgb: IntArray,
            stylizedArgb: IntArray,
            intensity: Float,
            luminanceWeight: Float = 0.35f
        ): IntArray {
            val t = intensity.coerceIn(0f, 1f)
            val count = minOf(originalArgb.size, stylizedArgb.size)
            val out = IntArray(count)
            for (i in 0 until count) {
                val orig = originalArgb[i]
                val sty = stylizedArgb[i]
                val oR = ((orig shr 16) and 0xFF).toFloat()
                val oG = ((orig shr 8) and 0xFF).toFloat()
                val oB = (orig and 0xFF).toFloat()
                val sR = ((sty shr 16) and 0xFF).toFloat()
                val sG = ((sty shr 8) and 0xFF).toFloat()
                val sB = (sty and 0xFF).toFloat()

                val oLuma = 0.299f * oR + 0.587f * oG + 0.114f * oB
                val sLuma = (0.299f * sR + 0.587f * sG + 0.114f * sB).coerceAtLeast(1f)
                val targetLuma = sLuma * (1f - luminanceWeight) + oLuma * luminanceWeight
                val ratio = (targetLuma / sLuma).coerceIn(0.4f, 1.8f)

                val r = (oR * (1f - t) + (sR * ratio) * t).coerceIn(0f, 255f).toInt()
                val g = (oG * (1f - t) + (sG * ratio) * t).coerceIn(0f, 255f).toInt()
                val b = (oB * (1f - t) + (sB * ratio) * t).coerceIn(0f, 255f).toInt()
                out[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            return out
        }

        /**
         * Exponential moving average smoothing between previous and current stylized frames to reduce flicker.
         */
        fun smoothTemporal(previous: FloatArray?, current: FloatArray, alpha: Float = 0.65f): FloatArray {
            if (previous == null || previous.size != current.size) {
                return current.copyOf()
            }
            val a = alpha.coerceIn(0.1f, 1.0f)
            return FloatArray(current.size) { i ->
                previous[i] * (1f - a) + current[i] * a
            }
        }
    }

    private var bundle: InterpreterBundle? = null
    private var previousNchwOutput: FloatArray? = null

    val backendLabel: String
        get() = bundle?.backendLabel ?: "Belum dimuat"

    fun ensureLoaded() {
        if (bundle == null) {
            bundle = LiteRtInterpreterFactory.create(modelFile, forceGpuFp32 = false)
        }
    }

    fun applyStyle(source: Bitmap, intensity: Float = 0.7f): Bitmap {
        ensureLoaded()
        val activeBundle = bundle ?: throw IllegalStateException("Model Retexture belum siap.")

        val origW = source.width
        val origH = source.height
        val scaledInput = Bitmap.createScaledBitmap(source, SIZE, SIZE, true)
        val inputPixels = IntArray(SIZE * SIZE)
        scaledInput.getPixels(inputPixels, 0, SIZE, 0, 0, SIZE, SIZE)
        if (scaledInput !== source) scaledInput.recycle()

        val nchwIn = preprocessArgbToNchw255(inputPixels, SIZE, SIZE)
        val inputBuf = ByteBuffer.allocateDirect(nchwIn.size * 4).order(ByteOrder.nativeOrder())
        inputBuf.asFloatBuffer().put(nchwIn)
        inputBuf.rewind()

        val outputCount = CHANNELS * SIZE * SIZE
        val outputBuf = ByteBuffer.allocateDirect(outputCount * 4).order(ByteOrder.nativeOrder())
        activeBundle.interpreter.run(inputBuf, outputBuf)

        outputBuf.rewind()
        val rawOut = FloatArray(outputCount)
        outputBuf.asFloatBuffer().get(rawOut)

        // Temporal smoothing to reduce flicker
        val smoothedOut = smoothTemporal(previousNchwOutput, rawOut, alpha = 0.65f)
        previousNchwOutput = smoothedOut

        val styledPixels256 = postprocessNchw255ToArgb(smoothedOut, SIZE, SIZE)
        val styled256 = Bitmap.createBitmap(styledPixels256, SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val styledFull = Bitmap.createScaledBitmap(styled256, origW, origH, true)
        styled256.recycle()

        val origPixels = IntArray(origW * origH)
        source.getPixels(origPixels, 0, origW, 0, 0, origW, origH)
        val styledFullPixels = IntArray(origW * origH)
        styledFull.getPixels(styledFullPixels, 0, origW, 0, 0, origW, origH)

        val finalPixels = blendWithLuminancePreservation(origPixels, styledFullPixels, intensity)
        styledFull.setPixels(finalPixels, 0, origW, 0, 0, origW, origH)
        return styledFull
    }

    fun resetTemporalState() {
        previousNchwOutput = null
    }

    override fun close() {
        previousNchwOutput = null
        bundle?.close()
        bundle = null
    }
}
