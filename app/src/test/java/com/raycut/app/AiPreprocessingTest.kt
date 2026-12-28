package com.raycut.app

import com.raycut.app.ai.DepthAnythingRunner
import com.raycut.app.ai.RealEsrganRunner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiPreprocessingTest {

    @Test
    fun depthAnything_preprocessArgbToNchw_normalizesCorrectly() {
        // Pure white pixel: R=255, G=255, B=255 -> 1.0 -> (1 - mean) / std
        val white = 0xFFFFFFFF.toInt()
        val nchw = DepthAnythingRunner.preprocessArgbToNchw(intArrayOf(white), width = 1, height = 1)
        assertEquals(3, nchw.size)
        assertEquals((1.0f - 0.485f) / 0.229f, nchw[0], 1e-4f)
        assertEquals((1.0f - 0.456f) / 0.224f, nchw[1], 1e-4f)
        assertEquals((1.0f - 0.406f) / 0.225f, nchw[2], 1e-4f)
    }

    @Test
    fun realEsrgan_computeTiles_coversImageWithOverlap() {
        val tiles = RealEsrganRunner.computeTiles(imageWidth = 300, imageHeight = 200, tileSize = 128, overlap = 16)
        assertTrue(tiles.isNotEmpty())
        assertEquals(0, tiles.first().x)
        assertEquals(0, tiles.first().y)
        val last = tiles.last()
        assertEquals(300, last.x + last.width)
        assertEquals(200, last.y + last.height)
    }
}
