package com.raycut.app.ai

import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.gpu.GpuDelegate
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class InterpreterBundle(
    val interpreter: Interpreter,
    val gpuDelegate: GpuDelegate?,
    val backendLabel: String
) : AutoCloseable {
    override fun close() {
        try {
            interpreter.close()
        } finally {
            gpuDelegate?.close()
        }
    }
}

data class ModelValidationResult(
    val isValid: Boolean,
    val backendLabel: String,
    val message: String
)

object LiteRtInterpreterFactory {

    fun create(modelFile: File, forceGpuFp32: Boolean): InterpreterBundle {
        // 1. Try GPU delegate first
        var delegate: GpuDelegate? = null
        try {
            val gpuOptions = GpuDelegate.Options().apply {
                if (forceGpuFp32) {
                    isPrecisionLossAllowed = false
                }
            }
            delegate = GpuDelegate(gpuOptions)
            val options = Interpreter.Options().apply {
                addDelegate(delegate)
                numThreads = 4
            }
            val interpreter = Interpreter(modelFile, options)
            val label = if (forceGpuFp32) "GPU (FP32)" else "GPU"
            return InterpreterBundle(interpreter, delegate, label)
        } catch (_: Throwable) {
            delegate?.close()
        }

        // 2. Fallback to CPU
        val cpuOptions = Interpreter.Options().apply {
            numThreads = 4
        }
        val interpreter = Interpreter(modelFile, cpuOptions)
        return InterpreterBundle(interpreter, null, "CPU (cadangan)")
    }
}

object LiteRtModelValidator {

    fun validateModel(modelFile: File, spec: AiModelSpec): ModelValidationResult {
        if (!modelFile.exists() || modelFile.length() < 1024L) {
            return ModelValidationResult(
                isValid = false,
                backendLabel = "Tidak tersedia",
                message = "File model tidak valid atau kosong."
            )
        }

        return try {
            LiteRtInterpreterFactory.create(modelFile, spec.forceGpuFp32).use { bundle ->
                val interpreter = bundle.interpreter
                val inputTensor = interpreter.getInputTensor(0)
                val outputTensor = interpreter.getOutputTensor(0)

                val inputBytes = inputTensor.numBytes().coerceAtLeast(4)
                val outputBytes = outputTensor.numBytes().coerceAtLeast(4)

                val inputBuffer = ByteBuffer.allocateDirect(inputBytes).order(ByteOrder.nativeOrder())
                val outputBuffer = ByteBuffer.allocateDirect(outputBytes).order(ByteOrder.nativeOrder())

                // Run a single zero-filled smoke test inference
                interpreter.run(inputBuffer, outputBuffer)

                ModelValidationResult(
                    isValid = true,
                    backendLabel = bundle.backendLabel,
                    message = "Model valid dan siap digunakan (${bundle.backendLabel})."
                )
            }
        } catch (e: Throwable) {
            ModelValidationResult(
                isValid = false,
                backendLabel = "Gagal",
                message = "Validasi model gagal: ${e.localizedMessage ?: "format tidak kompatibel"}"
            )
        }
    }
}
