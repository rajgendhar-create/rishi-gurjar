package com.example.util

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Lunora Welcome Voice Assistant
 * Speaks: "नमस्कार, आपका लुनेरो ऐप में स्वागत है। मैं हूँ आपका मददगार। जी नहीं, आपकी सेवा में हर पल तत्पर।"
 * Automatically stops once the greeting finishes and releases via DefaultLifecycleObserver onStop/onDestroy.
 */
object LunoraWelcomeVoicePlayer {
    private const val TAG = "LunoraVoice"
    const val WELCOME_MESSAGE_HINDI = "नमस्कार, आपका लुनेरो ऐप में स्वागत है। मैं हूँ आपका मददगार। जी नहीं, आपकी सेवा में हर पल तत्पर।"

    private var tts: TextToSpeech? = null
    @Volatile
    private var hasSpokenOnce = false
    private var activeGeneration = 0
    private var boundLifecycle: Lifecycle? = null

    private val lifecycleObserver = object : DefaultLifecycleObserver {
        override fun onStop(owner: LifecycleOwner) {
            stop()
        }

        override fun onDestroy(owner: LifecycleOwner) {
            stop()
            if (boundLifecycle === owner.lifecycle) {
                owner.lifecycle.removeObserver(this)
                boundLifecycle = null
            }
        }
    }

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    @Synchronized
    fun bindToLifecycle(lifecycle: Lifecycle) {
        if (boundLifecycle === lifecycle) return
        boundLifecycle?.removeObserver(lifecycleObserver)
        boundLifecycle = lifecycle
        lifecycle.addObserver(lifecycleObserver)
    }

    @Synchronized
    fun speakWelcome(context: Context, force: Boolean = false) {
        if (hasSpokenOnce && !force) {
            Log.d(TAG, "Welcome voice already spoken once. Skipping repeat.")
            return
        }

        // Mark immediately before async TextToSpeech init so rapid calls cannot double-trigger
        hasSpokenOnce = true
        stopInternal()
        val myGeneration = ++activeGeneration

        try {
            var engineRef: TextToSpeech? = null
            val createdEngine = TextToSpeech(context.applicationContext) { status ->
                synchronized(this) {
                    val engine = engineRef ?: tts
                    if (myGeneration != activeGeneration || engine == null) {
                        runCatching { engine?.stop(); engine?.shutdown() }
                        return@synchronized
                    }
                    if (status == TextToSpeech.SUCCESS) {
                        val hindiLocale = Locale("hi", "IN")
                        val result = engine.setLanguage(hindiLocale)
                        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                            Log.w(TAG, "Hindi locale not supported, falling back to default locale")
                            engine.language = Locale.getDefault()
                        }
                        engine.setPitch(1.0f)
                        engine.setSpeechRate(0.95f)

                        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                _isSpeaking.value = true
                            }

                            override fun onDone(utteranceId: String?) {
                                Log.d(TAG, "Voice greeting completed. Stopping automatically.")
                                stopIfGenerationMatches(myGeneration)
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                Log.e(TAG, "Error in voice greeting utterance")
                                stopIfGenerationMatches(myGeneration)
                            }

                            override fun onError(utteranceId: String?, errorCode: Int) {
                                Log.e(TAG, "Error in voice greeting utterance: $errorCode")
                                stopIfGenerationMatches(myGeneration)
                            }
                        })

                        engine.speak(
                            WELCOME_MESSAGE_HINDI,
                            TextToSpeech.QUEUE_FLUSH,
                            null,
                            "lunora_welcome_greeting_$myGeneration"
                        )
                    } else {
                        Log.e(TAG, "TextToSpeech init failed with status: $status")
                        stopInternal()
                    }
                }
            }
            engineRef = createdEngine
            tts = createdEngine
        } catch (e: Exception) {
            Log.e(TAG, "Failed to speak welcome message: ${e.message}")
            stopInternal()
        }
    }

    @Synchronized
    private fun stopIfGenerationMatches(generation: Int) {
        if (generation == activeGeneration) {
            stopInternal()
        }
    }

    @Synchronized
    fun stop() {
        activeGeneration++
        stopInternal()
    }

    @Synchronized
    private fun stopInternal() {
        val current = tts
        tts = null
        _isSpeaking.value = false
        if (current != null) {
            runCatching { current.setOnUtteranceProgressListener(null) }
            runCatching { current.stop() }
            runCatching { current.shutdown() }
        }
    }
}
