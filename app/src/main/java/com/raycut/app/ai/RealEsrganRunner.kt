package com.raycut.app.ai

import java.io.File

/**
 * Tile coordinate descriptor for 128x128 overlapped processing with Real-ESRGAN General x4v3.
 */
data class TileRegion(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int
)

class RealEsrganRunner(private val modelFile: File) : AutoCloseable {

    companion object {
        const val TILE_SIZE = 128
        const val DEFAULT_OVERLAP = 16
        const val SCALE_FACTOR = 4

        /**
         * Generates overlapping 128x128 tile coordinates covering an image of [imageWidth] x [imageHeight].
         */
        fun computeTiles(
            imageWidth: Int,
            imageHeight: Int,
            tileSize: Int = TILE_SIZE,
            overlap: Int = DEFAULT_OVERLAP
        ): List<TileRegion> {
            val safeTile = tileSize.coerceAtLeast(16)
            val stride = (safeTile - overlap).coerceAtLeast(1)
            val tiles = mutableListOf<TileRegion>()

            var y = 0
            while (y < imageHeight) {
                val tileH = minOf(safeTile, imageHeight - y)
                var x = 0
                while (x < imageWidth) {
                    val tileW = minOf(safeTile, imageWidth - x)
                    tiles += TileRegion(x, y, tileW, tileH)
                    if (x + tileW >= imageWidth) break
                    x += stride
                }
                if (y + tileH >= imageHeight) break
                y += stride
            }
            return tiles
        }
    }

    private var bundle: InterpreterBundle? = null

    val backendLabel: String
        get() = bundle?.backendLabel ?: "Belum dimuat"

    fun ensureLoaded() {
        if (bundle == null) {
            bundle = LiteRtInterpreterFactory.create(modelFile, forceGpuFp32 = false)
        }
    }

    override fun close() {
        bundle?.close()
        bundle = null
    }
}
