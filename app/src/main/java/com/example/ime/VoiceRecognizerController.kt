package com.example.ime

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Free, zero-API-key Bangla & English voice typing engine powered by Android's built-in
 * system SpeechRecognizer (supports both bn-BD and en-US with live partial results and RMS metering).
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
    private var isActiveSession = false

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun isSpeechAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(languageTag: String) {
        runOnMain {
            if (!hasMicPermission()) {
                _voiceState.update {
                    it.copy(
                        status = VoiceTypingStatus.NEEDS_PERMISSION,
                        languageTag = languageTag,
                        rmsLevel = 0f,
                        partialText = "",
                        errorMessage = null,
                    )
                }
                return@runOnMain
            }

            if (!isSpeechAvailable()) {
                _voiceState.update {
                    it.copy(
                        status = VoiceTypingStatus.UNAVAILABLE,
                        languageTag = languageTag,
                        rmsLevel = 0f,
                        partialText = "",
                        errorMessage = "Speech recognition service is not installed or enabled on this device.",
                    )
                }
                return@runOnMain
            }

            // Recreate cleanly if previously errored or switched language
            destroyRecognizerInternal()

            val recognizer = try {
                SpeechRecognizer.createSpeechRecognizer(context).also {
                    it.setRecognitionListener(createListener())
                }
            } catch (t: Throwable) {
                _voiceState.update {
                    it.copy(
                        status = VoiceTypingStatus.ERROR,
                        languageTag = languageTag,
                        rmsLevel = 0f,
                        errorMessage = "Could not start microphone: ${t.localizedMessage ?: "unknown error"}",
                    )
                }
                return@runOnMain
            }
            speechRecognizer = recognizer

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1300L)
            }

            isActiveSession = true
            _voiceState.update {
                it.copy(
                    status = VoiceTypingStatus.LISTENING,
                    languageTag = languageTag,
                    rmsLevel = 0.1f,
                    partialText = "",
                    errorMessage = null,
                )
            }

            try {
                recognizer.startListening(intent)
            } catch (t: Throwable) {
                isActiveSession = false
                _voiceState.update {
                    it.copy(
                        status = VoiceTypingStatus.ERROR,
                        rmsLevel = 0f,
                        errorMessage = "Failed to listen: ${t.localizedMessage ?: "mic unavailable"}",
                    )
                }
            }
        }
    }

    fun stopListening() {
        runOnMain {
            if (!isActiveSession) return@runOnMain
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
                _voiceState.update { it.copy(status = VoiceTypingStatus.IDLE) }
            }
        }
    }

    fun cancelListening() {
        runOnMain {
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
            val wasListening = isActiveSession
            if (wasListening) {
                try {
                    speechRecognizer?.cancel()
                } catch (_: Throwable) {
                }
                isActiveSession = false
            }
            _voiceState.update {
                it.copy(
                    languageTag = languageTag,
                    partialText = "",
                    errorMessage = null,
                )
            }
            if (wasListening) {
                startListening(languageTag)
            }
        }
    }

    fun destroy() {
        runOnMain {
            isActiveSession = false
            destroyRecognizerInternal()
        }
    }

    private fun destroyRecognizerInternal() {
        try {
            speechRecognizer?.destroy()
        } catch (_: Throwable) {
        }
        speechRecognizer = null
    }

    private fun createListener() = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (!isActiveSession) return
            _voiceState.update {
                it.copy(
                    status = VoiceTypingStatus.LISTENING,
                    errorMessage = null,
                )
            }
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            if (!isActiveSession) return
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
            _voiceState.update { it.copy(rmsLevel = normalized) }
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            if (!isActiveSession) return
            _voiceState.update {
                it.copy(
                    status = VoiceTypingStatus.PROCESSING,
                    rmsLevel = 0f,
                )
            }
        }

        override fun onError(error: Int) {
            if (!isActiveSession) return
            isActiveSession = false
            val partial = _voiceState.value.partialText.trim()
            if (partial.isNotEmpty() &&
                (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
            ) {
                _voiceState.update {
                    it.copy(
                        status = VoiceTypingStatus.IDLE,
                        rmsLevel = 0f,
                        partialText = "",
                        lastCommittedText = partial,
                        errorMessage = null,
                    )
                }
                onFinalResult(partial)
                return
            }

            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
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

            val message = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH -> "কিছু বোঝা যায়নি — আবার বলুন"
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "কোনো কথা শোনা যায়নি — মাইক ট্যাপ করে বলুন"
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

            _voiceState.update {
                it.copy(
                    status = VoiceTypingStatus.IDLE,
                    rmsLevel = 0f,
                    partialText = "",
                    lastCommittedText = if (finalOutput.isNotEmpty()) finalOutput else it.lastCommittedText,
                    errorMessage = if (finalOutput.isEmpty()) "কিছু বোঝা যায়নি — আবার বলুন" else null,
                )
            }
            if (finalOutput.isNotEmpty()) {
                onFinalResult(finalOutput)
            } else {
                onCancelled()
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (!isActiveSession) return
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val partial = matches.firstOrNull()?.trim().orEmpty()
            if (partial.isNotEmpty()) {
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
