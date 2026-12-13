package com.example.ime

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Adaptive 16-bit mono PCM soft-voice pre-amplifier and soft-knee limiter.
 *
 * Keeps quiet ambient background hiss low (~1.5x) while boosting soft/whispered speech
 * up to 5.5x (~+15 dB) and smoothly compressing loud peaks above 21,000 to prevent
 * digital clipping. Pure Kotlin so frame processing can be unit-tested on the JVM.
 */
class SoftVoicePcmProcessor(
    private val minGain: Float = 1.0f,
    private val idleNoiseGain: Float = 1.5f,
    private val maxSoftGain: Float = 5.5f,
    private val targetSpeechRms: Float = 4200f,
) {
    private var noiseFloorRms: Float = 45f
    private var smoothedGain: Float = idleNoiseGain

    fun currentGain(): Float = smoothedGain
    fun currentNoiseFloorRms(): Float = noiseFloorRms

    fun reset() {
        noiseFloorRms = 45f
        smoothedGain = idleNoiseGain
    }

    /**
     * Processes [sampleCount] 16-bit PCM samples in-place inside [pcmBuffer], optionally
     * writes little-endian PCM bytes to [outBytes], and returns calibrated visual RMS [0.06f..1f].
     */
    fun processFrame(
        pcmBuffer: ShortArray,
        sampleCount: Int = pcmBuffer.size,
        outBytes: ByteArray? = null,
    ): Float {
        if (sampleCount <= 0) return 0.06f

        var sumSq = 0.0
        for (i in 0 until sampleCount) {
            val s = pcmBuffer[i].toDouble()
            sumSq += s * s
        }
        val rawRms = sqrt(sumSq / sampleCount).toFloat()

        // Distinguish background noise floor from quiet speech onset
        val speechThreshold = (noiseFloorRms * 1.65f).coerceAtLeast(110f)
        val isQuietNoise = rawRms <= speechThreshold
        if (isQuietNoise) {
            // Gently track room noise floor without letting speech pull it up
            noiseFloorRms = (0.94f * noiseFloorRms + 0.06f * rawRms).coerceIn(20f, 320f)
        }

        val desiredGain = if (isQuietNoise) {
            idleNoiseGain
        } else {
            (targetSpeechRms / rawRms.coerceAtLeast(1f)).coerceIn(minGain, maxSoftGain)
        }

        // Fast downward protection if sudden loud speech arrives, responsive upward attack on soft speech,
        // and gentle release so quiet word endings are not clipped prematurely.
        val alpha = when {
            desiredGain < smoothedGain && rawRms > 5500f -> 0.55f
            desiredGain > smoothedGain && !isQuietNoise -> 0.42f
            isQuietNoise -> 0.10f
            else -> 0.22f
        }
        smoothedGain = (smoothedGain + alpha * (desiredGain - smoothedGain)).coerceIn(minGain, maxSoftGain)

        var boostedSumSq = 0.0
        val kneeThreshold = 21000f
        val headroom = 11000f

        for (i in 0 until sampleCount) {
            val amplified = pcmBuffer[i] * smoothedGain
            val limited = if (abs(amplified) <= kneeThreshold) {
                amplified
            } else {
                val excess = (abs(amplified) - kneeThreshold) / headroom
                sign(amplified) * (kneeThreshold + headroom * tanh(excess))
            }
            val clamped = limited.roundToInt().coerceIn(-32767, 32767)
            val sampleShort = clamped.toShort()
            pcmBuffer[i] = sampleShort
            boostedSumSq += clamped.toDouble() * clamped.toDouble()

            if (outBytes != null && (i * 2 + 1) < outBytes.size) {
                outBytes[i * 2] = (clamped and 0xFF).toByte()
                outBytes[i * 2 + 1] = ((clamped ushr 8) and 0xFF).toByte()
            }
        }

        val boostedRms = sqrt(boostedSumSq / sampleCount).toFloat()
        return computeVisualRms(boostedRms)
    }

    companion object {
        fun computeVisualRms(pcmRms: Float): Float {
            val dbfs = 20f * log10(pcmRms.coerceAtLeast(1f) / 32768f)
            // Sensitive curve: -52 dBFS (ambient) -> 0.06f, -26 dBFS (soft voice) -> ~0.65f, -12 dBFS -> 1.0f
            return ((dbfs + 52f) / 40f).coerceIn(0.06f, 1.0f)
        }
    }
}

/**
 * Android 13+ (API 33+) low-voice microphone capture pipe.
 *
 * Reads audio via [AudioRecord] using [MediaRecorder.AudioSource.MIC] (preserving full mic
 * pre-amp sensitivity on OEM phones), enables hardware [AutomaticGainControl] and
 * [NoiseSuppressor] when available, applies [SoftVoicePcmProcessor] adaptive gain, and streams
 * 16 kHz mono 16-bit PCM into [SpeechRecognizer] via [ParcelFileDescriptor] (`EXTRA_AUDIO_SOURCE`).
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
class SoftVoiceAudioPipe(private val context: Context) {
    private val running = AtomicBoolean(false)
    private var audioRecord: AudioRecord? = null
    private var agc: AutomaticGainControl? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var readFd: ParcelFileDescriptor? = null
    private var writeFd: ParcelFileDescriptor? = null
    private var outputStream: ParcelFileDescriptor.AutoCloseOutputStream? = null
    private var workerThread: Thread? = null
    private val processor = SoftVoicePcmProcessor()

    @SuppressLint("MissingPermission")
    fun start(
        sampleRateHz: Int = 16000,
        onVisualRms: (Float) -> Unit,
        onFailure: (String) -> Unit,
    ): ParcelFileDescriptor? {
        closeAll()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }

        val minBufBytes = AudioRecord.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBufBytes <= 0) {
            return null
        }
        val recordBufBytes = maxOf(minBufBytes * 2, 4096)

        val record = createBestAudioRecord(sampleRateHz, recordBufBytes) ?: return null
        val pipe = try {
            ParcelFileDescriptor.createPipe()
        } catch (_: IOException) {
            try {
                record.release()
            } catch (_: Throwable) {
            }
            return null
        }

        val localReadFd = pipe[0]
        val localWriteFd = pipe[1]
        val localOutStream = ParcelFileDescriptor.AutoCloseOutputStream(localWriteFd)

        attachAudioEffects(record.audioSessionId)
        processor.reset()

        try {
            record.startRecording()
        } catch (_: Throwable) {
            closeSafely(localOutStream)
            closeSafely(localWriteFd)
            closeSafely(localReadFd)
            releaseEffects()
            try {
                record.release()
            } catch (_: Throwable) {
            }
            return null
        }

        if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            closeSafely(localOutStream)
            closeSafely(localWriteFd)
            closeSafely(localReadFd)
            releaseEffects()
            try {
                record.release()
            } catch (_: Throwable) {
            }
            return null
        }

        audioRecord = record
        readFd = localReadFd
        writeFd = localWriteFd
        outputStream = localOutStream
        running.set(true)

        val frameSamples = 320 // 20ms at 16kHz
        val pcmFrame = ShortArray(frameSamples)
        val pcmBytes = ByteArray(frameSamples * 2)

        workerThread = Thread({
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            } catch (_: Throwable) {
            }

            var framesSinceRmsEmit = 0
            while (running.get()) {
                val readCount = try {
                    record.read(pcmFrame, 0, frameSamples)
                } catch (_: Throwable) {
                    -1
                }
                if (readCount <= 0) {
                    if (!running.get()) break
                    if (readCount < 0) {
                        onFailure("Microphone read interrupted ($readCount)")
                        break
                    }
                    continue
                }

                val visualRms = processor.processFrame(pcmFrame, readCount, pcmBytes)
                framesSinceRmsEmit++
                if (framesSinceRmsEmit >= 3) { // ~60ms UI update cadence
                    framesSinceRmsEmit = 0
                    onVisualRms(visualRms)
                }

                try {
                    localOutStream.write(pcmBytes, 0, readCount * 2)
                } catch (_: IOException) {
                    // Downstream SpeechRecognizer closed the pipe or stopReadingAndCloseWrite() ran
                    break
                }
            }
        }, "SoftVoiceAudioPipe").apply {
            isDaemon = true
            start()
        }

        return localReadFd
    }

    /**
     * Stops microphone capture and closes the write side of the pipe so [SpeechRecognizer]
     * observes clean EOF on `readFd` and finalizes the spoken utterance without `EBADF`.
     */
    fun stopRecordingAndCloseWrite() {
        running.set(false)
        try {
            audioRecord?.stop()
        } catch (_: Throwable) {
        }
        closeSafely(outputStream)
        outputStream = null
        closeSafely(writeFd)
        writeFd = null
        releaseEffects()
        try {
            audioRecord?.release()
        } catch (_: Throwable) {
        }
        audioRecord = null
    }

    /**
     * Full teardown after [SpeechRecognizer] session finishes or is cancelled/destroyed.
     */
    fun closeAll() {
        stopRecordingAndCloseWrite()
        val thread = workerThread
        workerThread = null
        if (thread != null && thread !== Thread.currentThread()) {
            try {
                thread.join(150)
            } catch (_: InterruptedException) {
            }
        }
        closeSafely(readFd)
        readFd = null
    }

    @SuppressLint("MissingPermission")
    private fun createBestAudioRecord(sampleRateHz: Int, bufBytes: Int): AudioRecord? {
        val sources = listOf(
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
        )
        for (src in sources) {
            try {
                val rec = AudioRecord(
                    src,
                    sampleRateHz,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufBytes,
                )
                if (rec.state == AudioRecord.STATE_INITIALIZED) {
                    return rec
                }
                rec.release()
            } catch (_: Throwable) {
            }
        }
        return null
    }

    private fun attachAudioEffects(sessionId: Int) {
        try {
            if (AutomaticGainControl.isAvailable()) {
                agc = AutomaticGainControl.create(sessionId)?.apply { enabled = true }
            }
        } catch (_: Throwable) {
            agc = null
        }
        try {
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(sessionId)?.apply { enabled = true }
            }
        } catch (_: Throwable) {
            noiseSuppressor = null
        }
    }

    private fun releaseEffects() {
        try {
            agc?.release()
        } catch (_: Throwable) {
        }
        agc = null
        try {
            noiseSuppressor?.release()
        } catch (_: Throwable) {
        }
        noiseSuppressor = null
    }

    private fun closeSafely(closeable: java.io.Closeable?) {
        try {
            closeable?.close()
        } catch (_: Throwable) {
        }
    }
}
