package com.example.ime

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Free, zero-API-key continuous Bangla & English voice typing engine powered by Android's built-in
 * system SpeechRecognizer, enhanced with adaptive Soft-Voice Mic Boost (API 33+ AudioRecord PCM
 * pre-amp + AGC pipe with automatic OEM fallback) and continuous auto-restart until stopped.
 */
class VoiceRecognizerController(
    private val context: Context,
    private val onPartialResult: (String) -> Unit,
    private val onFinalResult: (String) -> Unit,
    private val onCancelled: () -> Unit = {},
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val _voiceState = MutableStateFlow(VoiceTypingState())
    val voiceState: StateFlow<VoiceTypingState> = _voiceState.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var softVoicePipe: Any? = null // SoftVoiceAudioPipe on API 33+
    private var isActiveSession = false
    private var keepListening = false
    private var stopRequestedForCurrentUtterance = false
    private var usingAudioPipeForSession = false
    private var pipeSupportedOnDevice = true
    private var hadSpeechActivityInSession = false
    private var maxRmsObserved = 0f
    private var sessionStartMs = 0L
    private var busyRetryCount = 0
    private var pendingRestartRunnable: Runnable? = null

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun isSpeechAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(context)

    fun setSoftVoiceBoost(enabled: Boolean, restartIfListening: Boolean = true) {
        runOnMain {
            val changed = _voiceState.value.softVoiceBoost != enabled
            _voiceState.update { it.copy(softVoiceBoost = enabled) }
            if (changed && restartIfListening && (isActiveSession || keepListening)) {
                val tag = _voiceState.value.languageTag
                cancelPendingRestart()
                try {
                    speechRecognizer?.cancel()
                } catch (_: Throwable) {
                }
                isActiveSession = false
                destroyRecognizerInternal()
                startListeningInternal(tag, isInternalRetry = false)
            }
        }
    }

    fun startListening(languageTag: String) {
        runOnMain {
            cancelPendingRestart()
            keepListening = true
            stopRequestedForCurrentUtterance = false
            busyRetryCount = 0
            startListeningInternal(languageTag, isInternalRetry = false)
        }
    }

    private fun startListeningInternal(languageTag: String, isInternalRetry: Boolean) {
        cancelPendingRestart()
        if (!hasMicPermission()) {
            keepListening = false
            stopRequestedForCurrentUtterance = false
            _voiceState.update {
                it.copy(
                    status = VoiceTypingStatus.NEEDS_PERMISSION,
                    languageTag = languageTag,
                    rmsLevel = 0f,
                    partialText = "",
                    errorMessage = null,
                )
            }
            return
        }

        if (!isSpeechAvailable()) {
            keepListening = false
            stopRequestedForCurrentUtterance = false
            _voiceState.update {
                it.copy(
                    status = VoiceTypingStatus.UNAVAILABLE,
                    languageTag = languageTag,
                    rmsLevel = 0f,
                    partialText = "",
                    errorMessage = "Speech recognition service is not installed or enabled on this device.",
                )
            }
            return
        }

        // Recreate cleanly if previously errored or switched language
        destroyRecognizerInternal()

        val recognizer = try {
            SpeechRecognizer.createSpeechRecognizer(context).also {
                it.setRecognitionListener(createListener())
            }
        } catch (t: Throwable) {
            keepListening = false
            stopRequestedForCurrentUtterance = false
            _voiceState.update {
                it.copy(
                    status = VoiceTypingStatus.ERROR,
                    languageTag = languageTag,
                    rmsLevel = 0f,
                    errorMessage = "Could not start microphone: ${t.localizedMessage ?: "unknown error"}",
                )
            }
            return
        }
        speechRecognizer = recognizer

        val boostEnabled = _voiceState.value.softVoiceBoost
        val minSpeechMillis = if (boostEnabled) 5000L else 2500L
        val completeSilenceMillis = if (boostEnabled) 3000L else 1800L
        val possibleSilenceMillis = if (boostEnabled) 2500L else 1500L

        usingAudioPipeForSession = false
        hadSpeechActivityInSession = false
        maxRmsObserved = 0f
        sessionStartMs = SystemClock.elapsedRealtime()

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra("android.speech.extra.DICTATION_MODE", true)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, minSpeechMillis)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, completeSilenceMillis)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, possibleSilenceMillis)
        }

        // On Android 13+, attach our adaptive low-voice AudioRecord pre-amp pipe when soft boost is ON
        if (boostEnabled && pipeSupportedOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val pipe = SoftVoiceAudioPipe(context)
            val readFd = pipe.start(
                sampleRateHz = 16000,
                onVisualRms = { visualRms ->
                    runOnMain {
                        if (isActiveSession && usingAudioPipeForSession) {
                            if (visualRms >= 0.16f) hadSpeechActivityInSession = true
                            maxRmsObserved = maxOf(maxRmsObserved, visualRms)
                            _voiceState.update { it.copy(rmsLevel = visualRms) }
                        }
                    }
                },
                onFailure = {
                    runOnMain {
                        pipeSupportedOnDevice = false
                    }
                },
            )
            if (readFd != null) {
                softVoicePipe = pipe
                usingAudioPipeForSession = true
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readFd)
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, 16000)
            } else {
                pipe.closeAll()
            }
        }

        isActiveSession = true
        _voiceState.update {
            it.copy(
                status = VoiceTypingStatus.LISTENING,
                languageTag = languageTag,
                rmsLevel = 0.1f,
                partialText = if (isInternalRetry) it.partialText else "",
                errorMessage = null,
            )
        }

        try {
            recognizer.startListening(intent)
        } catch (t: Throwable) {
            isActiveSession = false
            destroyRecognizerInternal()
            if (usingAudioPipeForSession) {
                pipeSupportedOnDevice = false
                startListeningInternal(languageTag, isInternalRetry = true)
                return
            }
            keepListening = false
            stopRequestedForCurrentUtterance = false
            _voiceState.update {
                it.copy(
                    status = VoiceTypingStatus.ERROR,
                    rmsLevel = 0f,
                    errorMessage = "Failed to listen: ${t.localizedMessage ?: "mic unavailable"}",
                )
            }
        }
    }

    fun stopListening() {
        runOnMain {
            cancelPendingRestart()
            keepListening = false
            if (!isActiveSession) {
                stopRequestedForCurrentUtterance = false
                destroyRecognizerInternal()
                _voiceState.update {
                    it.copy(
                        status = VoiceTypingStatus.IDLE,
                        rmsLevel = 0f,
                        partialText = "",
                        errorMessage = null,
                    )
                }
                return@runOnMain
            }
            stopRequestedForCurrentUtterance = true
            stopPipeWriteInternal()
            _voiceState.update {
                it.copy(
                    status = VoiceTypingStatus.PROCESSING,
                    rmsLevel = 0f,
                )
            }
            try {
                speechRecognizer?.stopListening()
            } catch (_: Throwable) {
                isActiveSession = false
                stopRequestedForCurrentUtterance = false
                destroyRecognizerInternal()
                _voiceState.update { it.copy(status = VoiceTypingStatus.IDLE) }
            }
        }
    }

    fun cancelListening() {
        runOnMain {
            cancelPendingRestart()
            keepListening = false
            stopRequestedForCurrentUtterance = false
            isActiveSession = false
            try {
                speechRecognizer?.cancel()
            } catch (_: Throwable) {
            }
            destroyRecognizerInternal()
            _voiceState.update {
                it.copy(
                    status = VoiceTypingStatus.IDLE,
                    rmsLevel = 0f,
                    partialText = "",
                    errorMessage = null,
                )
            }
            onCancelled()
        }
    }

    fun refreshPermissionState(languageTag: String? = null) {
        runOnMain {
            val tag = languageTag ?: _voiceState.value.languageTag
            if (!hasMicPermission()) {
                keepListening = false
                stopRequestedForCurrentUtterance = false
                cancelPendingRestart()
                _voiceState.update {
                    it.copy(
                        status = VoiceTypingStatus.NEEDS_PERMISSION,
                        languageTag = tag,
                    )
                }
            } else if (_voiceState.value.status == VoiceTypingStatus.NEEDS_PERMISSION) {
                _voiceState.update {
                    it.copy(
                        status = VoiceTypingStatus.IDLE,
                        languageTag = tag,
                        errorMessage = null,
                    )
                }
            }
        }
    }

    fun setLanguageTag(languageTag: String) {
        runOnMain {
            val shouldStayActive = isActiveSession || keepListening
            cancelPendingRestart()
            if (isActiveSession) {
                try {
                    speechRecognizer?.cancel()
                } catch (_: Throwable) {
                }
                isActiveSession = false
                destroyRecognizerInternal()
            }
            _voiceState.update {
                it.copy(
                    languageTag = languageTag,
                    partialText = "",
                    errorMessage = null,
                )
            }
            if (shouldStayActive) {
                startListening(languageTag)
            }
        }
    }

    fun destroy() {
        runOnMain {
            cancelPendingRestart()
            keepListening = false
            stopRequestedForCurrentUtterance = false
            isActiveSession = false
            destroyRecognizerInternal()
        }
    }

    private fun scheduleContinuousRestart(delayMs: Long) {
        cancelPendingRestart()
        val runnable = Runnable {
            pendingRestartRunnable = null
            if (keepListening && !stopRequestedForCurrentUtterance) {
                startListeningInternal(_voiceState.value.languageTag, isInternalRetry = false)
            }
        }
        pendingRestartRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun cancelPendingRestart() {
        pendingRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRestartRunnable = null
    }

    private fun stopPipeWriteInternal() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            (softVoicePipe as? SoftVoiceAudioPipe)?.stopRecordingAndCloseWrite()
        }
    }

    private fun destroyRecognizerInternal() {
        usingAudioPipeForSession = false
        try {
            speechRecognizer?.destroy()
        } catch (_: Throwable) {
        }
        speechRecognizer = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            (softVoicePipe as? SoftVoiceAudioPipe)?.closeAll()
        }
        softVoicePipe = null
    }

    private fun createListener() = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (!isActiveSession) return
            busyRetryCount = 0
            _voiceState.update {
                it.copy(
                    status = VoiceTypingStatus.LISTENING,
                    errorMessage = null,
                )
            }
        }

        override fun onBeginningOfSpeech() {
            hadSpeechActivityInSession = true
        }

        override fun onRmsChanged(rmsdB: Float) {
            if (!isActiveSession) return
            if (usingAudioPipeForSession) return
            val normalized = if (_voiceState.value.softVoiceBoost) {
                ((rmsdB + 5f) / 11f).coerceIn(0.08f, 1f)
            } else {
                ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
            }
            if (normalized >= 0.16f) hadSpeechActivityInSession = true
            maxRmsObserved = maxOf(maxRmsObserved, normalized)
            _voiceState.update { it.copy(rmsLevel = normalized) }
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            if (!isActiveSession) return
            stopPipeWriteInternal()
            _voiceState.update {
                it.copy(
                    status = if (keepListening && !stopRequestedForCurrentUtterance) {
                        VoiceTypingStatus.LISTENING
                    } else {
                        VoiceTypingStatus.PROCESSING
                    },
                    rmsLevel = if (keepListening && !stopRequestedForCurrentUtterance) 0.08f else 0f,
                )
            }
        }

        override fun onError(error: Int) {
            if (!isActiveSession) return
            val wasUsingPipe = usingAudioPipeForSession
            val hadSpeech = hadSpeechActivityInSession
            isActiveSession = false

            val partial = _voiceState.value.partialText.trim()
            if (partial.isNotEmpty() &&
                (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
            ) {
                destroyRecognizerInternal()
                onFinalResult(partial)
                busyRetryCount = 0
                if (keepListening && !stopRequestedForCurrentUtterance) {
                    _voiceState.update {
                        it.copy(
                            status = VoiceTypingStatus.LISTENING,
                            rmsLevel = 0.08f,
                            partialText = "",
                            lastCommittedText = partial,
                            errorMessage = null,
                        )
                    }
                    scheduleContinuousRestart(140L)
                } else {
                    stopRequestedForCurrentUtterance = false
                    _voiceState.update {
                        it.copy(
                            status = VoiceTypingStatus.IDLE,
                            rmsLevel = 0f,
                            partialText = "",
                            lastCommittedText = partial,
                            errorMessage = null,
                        )
                    }
                }
                return
            }

            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                keepListening = false
                stopRequestedForCurrentUtterance = false
                destroyRecognizerInternal()
                _voiceState.update {
                    it.copy(
                        status = VoiceTypingStatus.NEEDS_PERMISSION,
                        rmsLevel = 0f,
                        partialText = "",
                        errorMessage = null,
                    )
                }
                return
            }

            // Seamless OEM fallback: if SpeechRecognizer on this ROM rejects EXTRA_AUDIO_SOURCE pipe
            val isPipeUnsupportedError = error == SpeechRecognizer.ERROR_AUDIO ||
                error == SpeechRecognizer.ERROR_CLIENT ||
                error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                error == SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT
            if (wasUsingPipe && !hadSpeech && isPipeUnsupportedError) {
                pipeSupportedOnDevice = false
                destroyRecognizerInternal()
                startListeningInternal(_voiceState.value.languageTag, isInternalRetry = true)
                return
            }

            // Continuous mode: keep listening across quiet pauses / timeouts until user explicitly stops!
            val isPauseOrNoMatch = error == SpeechRecognizer.ERROR_NO_MATCH ||
                error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
            if (isPauseOrNoMatch && keepListening && !stopRequestedForCurrentUtterance) {
                destroyRecognizerInternal()
                _voiceState.update {
                    it.copy(
                        status = VoiceTypingStatus.LISTENING,
                        rmsLevel = 0.08f,
                        partialText = "",
                        errorMessage = null,
                    )
                }
                scheduleContinuousRestart(220L)
                return
            }

            if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY &&
                keepListening &&
                !stopRequestedForCurrentUtterance &&
                busyRetryCount < 6
            ) {
                busyRetryCount++
                destroyRecognizerInternal()
                _voiceState.update {
                    it.copy(
                        status = VoiceTypingStatus.LISTENING,
                        rmsLevel = 0.08f,
                        partialText = "",
                        errorMessage = null,
                    )
                }
                scheduleContinuousRestart(380L)
                return
            }

            // User explicitly tapped Stop right before timeout/no-match -> exit cleanly to IDLE
            if (stopRequestedForCurrentUtterance && isPauseOrNoMatch) {
                keepListening = false
                stopRequestedForCurrentUtterance = false
                destroyRecognizerInternal()
                _voiceState.update {
                    it.copy(
                        status = VoiceTypingStatus.IDLE,
                        rmsLevel = 0f,
                        partialText = "",
                        errorMessage = null,
                    )
                }
                onCancelled()
                return
            }

            keepListening = false
            stopRequestedForCurrentUtterance = false
            destroyRecognizerInternal()

            val isBangla = _voiceState.value.languageTag.startsWith("bn")
            val message = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH ->
                    if (isBangla) "আওয়াজ খুব কম বা অস্পষ্ট — মাইকের কাছে একটু পরিষ্কার বলুন"
                    else "Low or unclear voice — hold mic closer and speak clearly"
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                    if (isBangla) "কোনো কথা ধরা পড়েনি — মাইক ট্যাপ করে বলুন"
                    else "No speech detected — tap mic and speak"
                SpeechRecognizer.ERROR_AUDIO -> "মাইক্রোফোন অডিও সমস্যা হয়েছে"
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    "ভয়েস সার্ভিস সংযোগ পাচ্ছে না — অফলাইন স্পিচ প্যাক বা নেট চেক করুন"
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "মাইক্রোফোন ব্যস্ত আছে — একটু পর আবার চেষ্টা করুন"
                SpeechRecognizer.ERROR_SERVER -> "স্পিচ সার্ভারে সমস্যা হয়েছে, আবার চেষ্টা করুন"
                else -> "ভয়েস ইনপুট ব্যর্থ হয়েছে — আবার ট্যাপ করুন"
            }

            _voiceState.update {
                it.copy(
                    status = VoiceTypingStatus.ERROR,
                    rmsLevel = 0f,
                    partialText = "",
                    errorMessage = message,
                )
            }
            onCancelled()
        }

        override fun onResults(results: Bundle?) {
            isActiveSession = false
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val best = matches.firstOrNull()?.trim().orEmpty()
            val fallbackPartial = _voiceState.value.partialText.trim()
            val rawOutput = best.ifEmpty { fallbackPartial }
            val finalOutput = BanglaVoicePostProcessor.clean(rawOutput, _voiceState.value.languageTag)
            destroyRecognizerInternal()

            if (finalOutput.isNotEmpty()) {
                busyRetryCount = 0
                onFinalResult(finalOutput)
            }

            if (keepListening && !stopRequestedForCurrentUtterance) {
                _voiceState.update {
                    it.copy(
                        status = VoiceTypingStatus.LISTENING,
                        rmsLevel = 0.08f,
                        partialText = "",
                        lastCommittedText = if (finalOutput.isNotEmpty()) finalOutput else it.lastCommittedText,
                        errorMessage = null,
                    )
                }
                scheduleContinuousRestart(120L)
            } else {
                stopRequestedForCurrentUtterance = false
                _voiceState.update {
                    it.copy(
                        status = VoiceTypingStatus.IDLE,
                        rmsLevel = 0f,
                        partialText = "",
                        lastCommittedText = if (finalOutput.isNotEmpty()) finalOutput else it.lastCommittedText,
                        errorMessage = null,
                    )
                }
                if (finalOutput.isEmpty()) {
                    onCancelled()
                }
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (!isActiveSession) return
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val partial = matches.firstOrNull()?.trim().orEmpty()
            if (partial.isNotEmpty()) {
                hadSpeechActivityInSession = true
                val cleaned = BanglaVoicePostProcessor.clean(partial, _voiceState.value.languageTag)
                _voiceState.update { it.copy(partialText = cleaned) }
                onPartialResult(cleaned)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}

/**
 * Post-processes spoken Bangla (bn-BD) and English transcripts for natural punctuation
 * and clean spacing (e.g. spoken "দাঁড়ি" -> "।", "কমা" -> ",", removes space before "।/?,!").
 */
object BanglaVoicePostProcessor {
    private val multiSpace = Regex("\\s{2,}")
    private val spaceBeforePunct = Regex("\\s+([।,?!.])")

    fun clean(raw: String, languageTag: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        var text = trimmed
        if (languageTag.startsWith("bn")) {
            text = text
                .replace(" দাঁড়ি", "।")
                .replace(" দাড়ি", "।")
                .replace(" প্রশ্নবোধক চিহ্ন", "?")
                .replace(" প্রশ্নবোধক", "?")
                .replace(" কমা", ",")
        }
        text = text.replace(spaceBeforePunct, "$1").replace(multiSpace, " ").trim()
        return text
    }
}
