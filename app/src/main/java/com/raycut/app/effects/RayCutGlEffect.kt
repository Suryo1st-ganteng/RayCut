package com.raycut.app.effects

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.raycut.app.editor.ColorPreset
import com.raycut.app.editor.EffectSettings
import com.raycut.app.editor.UpscaleMode

@OptIn(UnstableApi::class)
class RayCutGlEffect(
    private val settings: EffectSettings,
    private val forExport: Boolean = false
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return RayCutShaderProgram(settings, forExport, useHdr)
    }
}

@OptIn(UnstableApi::class)
private class RayCutShaderProgram(
    private val settings: EffectSettings,
    private val forExport: Boolean,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, /* inputTexturePoolCapacity= */ 1) {

    private var glProgram: GlProgram? = null
    private var outputWidth = 1280
    private var outputHeight = 720

    init {
        glProgram = GlProgram(RayCutShaders.VERTEX_SHADER, RayCutShaders.FRAGMENT_SHADER).apply {
            setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
        }
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        outputWidth = inputWidth
        outputHeight = inputHeight
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = glProgram ?: return
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setFloatsUniform(
                "uTexelSize",
                floatArrayOf(1f / outputWidth.coerceAtLeast(1), 1f / outputHeight.coerceAtLeast(1))
            )
            val upscaleStrength = when (settings.upscaleMode) {
                UpscaleMode.FSR1_SHADER -> settings.upscaleIntensity.coerceIn(0f, 1f)
                UpscaleMode.REAL_ESRGAN -> (settings.upscaleIntensity * 1.35f).coerceIn(0f, 1.35f)
                UpscaleMode.NONE -> 0f
            }
            program.setFloatUniform("uUpscaleIntensity", upscaleStrength)
            program.setFloatUniform("uBloomIntensity", settings.bloomIntensity.coerceIn(0f, 1f))
            program.setFloatUniform("uAoIntensity", settings.rtLookAoIntensity.coerceIn(0f, 1f))
            program.setFloatUniform("uReflectionIntensity", settings.rtLookReflectionIntensity.coerceIn(0f, 1f))
            program.setIntUniform("uColorPreset", settings.colorPreset.ordinal)
            program.setFloatUniform("uColorPresetIntensity", settings.colorPresetIntensity.coerceIn(0f, 1f))
            val msaaStrength = if (settings.msaa4x4Enabled) settings.msaa4x4Intensity.coerceIn(0f, 1f) else 0f
            program.setFloatUniform("uMsaaIntensity", msaaStrength)
            val rp = settings.realisticPreset
            val realIntensity = if (rp.enabled) rp.intensity.coerceIn(0f, 1f) else 0f
            program.setFloatUniform("uRealIntensity", realIntensity)
            program.setFloatUniform("uRealFog", if (rp.fogEnabled) 1f else 0f)
            program.setFloatUniform("uRealBgBlur", if (rp.bgBlurEnabled) 1f else 0f)
            program.setFloatUniform("uRealFilmic", if (rp.filmicToneEnabled) 1f else 0f)
            program.setFloatUniform("uRealGrain", if (rp.grainEnabled) 1f else 0f)
            program.setFloatUniform("uRealVignette", if (rp.vignetteEnabled) 1f else 0f)
            program.setFloatUniform("uRealMotionBlur", if (rp.motionBlurEnabled) 1f else 0f)
            program.setIntUniform("uHudExcludeEnabled", if (rp.hudExclusionEnabled) 1 else 0)
            program.setFloatUniform("uHudTop", rp.hudTopFraction.coerceIn(0f, 0.4f))
            program.setFloatUniform("uHudBottom", rp.hudBottomFraction.coerceIn(0f, 0.4f))
            val splitOn = if (!forExport && settings.splitPreviewEnabled) 1 else 0
            program.setIntUniform("uSplitEnabled", splitOn)
            program.setFloatUniform("uSplitPosition", settings.splitPosition.coerceIn(0.05f, 0.95f))

            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        glProgram?.delete()
        glProgram = null
    }
}

object EffectPipelineBuilder {
    fun buildVideoEffects(settings: EffectSettings, forExport: Boolean = false): List<Effect> {
        val hasAnyEffect = settings.upscaleMode != UpscaleMode.NONE ||
            settings.bloomIntensity > 0.001f ||
            settings.rtLookAoIntensity > 0.001f ||
            settings.rtLookReflectionIntensity > 0.001f ||
            settings.colorPreset != ColorPreset.NONE ||
            settings.msaa4x4Enabled ||
            settings.realisticPreset.enabled ||
            (!forExport && settings.splitPreviewEnabled)

        return if (hasAnyEffect) {
            listOf(RayCutGlEffect(settings, forExport))
        } else {
            emptyList()
        }
    }
}
