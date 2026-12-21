package app.mise.ui.cook

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Hands-free cooking: listens for short commands ("next", "back", "repeat", "start timer")
 * with Android's speech recognizer, preferring its offline mode, and restarts after each one.
 */
class VoiceControl(
    context: Context,
    /** Called once the recognizer has failed for lack of a language pack several times in a row. */
    private val onUnavailable: () -> Unit = {},
    private val onCommand: (VoiceCommand) -> Unit,
) {

    /** Consecutive "no language pack" errors, even after dropping the offline preference. */
    private var languageErrors = 0

    private val recognizer: SpeechRecognizer? =
        if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null
    private val handler = Handler(Looper.getMainLooper())
    private var listening = false

    val available: Boolean get() = recognizer != null

    /** Offline first; dropped if the phone has no offline language pack for its language. */
    private var preferOffline = true

    /** Consecutive errors, for backing off so a broken recognizer doesn't spin. */
    private var errors = 0

    private val intent: Intent
        get() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }

    init {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                errors = 0
                val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                heard.firstNotNullOfOrNull(VoiceCommand::parse)?.let(onCommand)
                restart()
            }

            override fun onError(error: Int) {
                android.util.Log.d("Simmer", "Voice recognizer error $error")
                // 12/13: language not supported / language pack missing offline. Use the normal recognizer.
                if (error == ERROR_LANGUAGE_NOT_SUPPORTED || error == ERROR_LANGUAGE_UNAVAILABLE) {
                    preferOffline = false
                    languageErrors++
                    // Some phones only have an on-device recognizer; without its language pack it can never work.
                    if (languageErrors >= 3) {
                        stop()
                        onUnavailable()
                        return
                    }
                } else {
                    languageErrors = 0
                }
                // "No match" and "timeout" just mean nobody spoke; anything else counts toward backing off.
                if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) errors++
                restart()
            }
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
    }

    fun start() {
        if (recognizer == null) return
        listening = true
        recognizer.startListening(intent)
    }

    fun stop() {
        listening = false
        handler.removeCallbacksAndMessages(null)
        recognizer?.cancel()
    }

    private fun restart() {
        if (!listening) return
        // 0.4 s normally; after repeated errors wait up to 10 s between tries.
        val delay = if (errors <= 1) 400L else minOf(10_000L, 400L shl minOf(errors, 5))
        handler.postDelayed({ if (listening) recognizer?.startListening(intent) }, delay)
    }

    fun destroy() {
        stop()
        recognizer?.destroy()
    }

    private companion object {
        // SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED / ERROR_LANGUAGE_UNAVAILABLE (API 31+).
        const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
        const val ERROR_LANGUAGE_UNAVAILABLE = 13
    }
}

enum class VoiceCommand {
    NEXT, BACK, REPEAT, START_TIMER, STOP_TIMER;

    companion object {
        fun parse(heard: String): VoiceCommand? {
            val t = heard.lowercase()
            return when {
                "next" in t || "continue" in t -> NEXT
                "back" in t || "previous" in t -> BACK
                "repeat" in t || "again" in t || "read" in t -> REPEAT
                ("stop" in t || "pause" in t || "cancel" in t) && "timer" in t -> STOP_TIMER
                "timer" in t || "start" in t -> START_TIMER
                else -> null
            }
        }
    }
}

/** Reads steps aloud with the phone's text-to-speech voice. */
class StepReader(context: Context) {
    private var ready = false
    private lateinit var tts: TextToSpeech

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(Locale.getDefault())
                ready = true
            }
        }
    }

    fun speak(text: String) {
        if (ready) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "step")
    }

    fun stop() {
        tts.stop()
    }

    fun shutdown() {
        tts.shutdown()
    }
}
