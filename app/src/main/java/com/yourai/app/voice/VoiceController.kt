package com.yourai.app.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Konuşma tanıma (SpeechRecognizer) + sesli yanıt (TextToSpeech). Ana thread'den çağrılmalı. */
class VoiceController(private val ctx: Context) {
    private var rec: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    fun available() = SpeechRecognizer.isRecognitionAvailable(ctx)

    fun listen(
        lang: String, onPartial: (String) -> Unit, onResult: (String) -> Unit,
        onError: (String) -> Unit, onRms: (Float) -> Unit,
    ) {
        if (!available()) { onError("Bu cihazda konuşma tanıma servisi bulunamadı."); return }
        rec?.destroy()
        val r = SpeechRecognizer.createSpeechRecognizer(ctx)
        rec = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { onRms(((rmsdB + 2f) / 12f).coerceIn(0f, 1f)) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onPartial)
            }
            override fun onResults(results: Bundle?) {
                val t = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (t.isBlank()) onError("Sizi anlayamadım, tekrar söyler misiniz?") else onResult(t)
            }
            override fun onError(error: Int) {
                onError(
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Ses algılanmadı. Tekrar deneyin."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Konuşma tanıma için ağ hatası."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mikrofon izni gerekli."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Konuşma tanıma meşgul."
                        else -> "Konuşma tanıma hatası ($error)."
                    }
                )
            }
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        if (lang.isNotBlank()) i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
        r.startListening(i)
    }

    fun stopListening() { rec?.stopListening() }
    fun cancelListening() { rec?.cancel() }

    fun speak(text: String, rate: Float, lang: String) {
        val clean = text.replace(Regex("[*#`_>]"), "").replace(Regex("\\s+"), " ").trim().take(3500)
        if (clean.isEmpty()) return
        fun go() {
            val t = tts ?: return
            t.language = if (lang.isBlank()) Locale.getDefault() else Locale.forLanguageTag(lang)
            t.setSpeechRate(rate)
            t.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "yourai")
        }
        if (tts == null) {
            tts = TextToSpeech(ctx) { st -> ttsReady = st == TextToSpeech.SUCCESS; if (ttsReady) go() }
        } else if (ttsReady) go()
    }

    fun stopSpeaking() { tts?.stop() }

    fun release() { rec?.destroy(); rec = null; tts?.shutdown(); tts = null; ttsReady = false }
}
