package com.example.util

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

class TtsSpeaker(context: Context) {
    private var tts: TextToSpeech? = null
    private var isReady = false
    private var pendingText: String? = null
    private var pendingRate: Float = 1.0f

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isReady = true
                tts?.language = Locale.getDefault()
                pendingText?.let { text ->
                    speakNow(text, pendingRate)
                    pendingText = null
                }
            }
        }
    }

    fun speak(text: String, slowAndClear: Boolean) {
        val rate = if (slowAndClear) 0.80f else 1.0f
        if (isReady) {
            speakNow(text, rate)
        } else {
            pendingText = text
            pendingRate = rate
        }
    }

    private fun speakNow(text: String, rate: Float) {
        try {
            tts?.setSpeechRate(rate)
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "MemoCareSpeak")
        } catch (_: Exception) {
            // Safe ignore if engine busy
        }
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
    }
}
