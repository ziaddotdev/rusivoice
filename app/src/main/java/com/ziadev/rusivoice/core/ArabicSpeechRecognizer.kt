package com.ziadev.rusivoice.core

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Wraps Android's built-in SpeechRecognizer for Arabic.
 *
 * Tries ar-EG first, then plain ar, then ar-SA, because many ROMs ship a
 * recognizer that supports only the base language. When the service rejects
 * every candidate the caller is told once, so the UI can fall back to typing
 * instead of looping on errors.
 */
class ArabicSpeechRecognizer(private val context: Context) {

    var onReady: () -> Unit = {}
    var onPartial: (String) -> Unit = {}
    var onFinal: (String) -> Unit = {}
    var onError: (String) -> Unit = {}
    var onLanguageUnsupported: (String) -> Unit = {}
    var onEnd: () -> Unit = {}

    private var recognizer: SpeechRecognizer? = null
    private var candidateIndex = 0

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = onReady()
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = onEnd()

        override fun onError(error: Int) {
            if (isLanguageError(error) && candidateIndex < CANDIDATES.lastIndex) {
                candidateIndex++
                startWith(CANDIDATES[candidateIndex])
                return
            }
            if (isLanguageError(error)) {
                onLanguageUnsupported(messageFor(error))
                return
            }
            onError(messageFor(error))
        }

        override fun onResults(results: Bundle?) {
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
                .trim()
            if (text.isEmpty()) {
                onError("مسعتش كلام واضح. جرّب تاني.")
            } else {
                onFinal(text)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
                .trim()
            if (text.isNotEmpty()) onPartial(text)
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    fun start() {
        if (!isAvailable(context)) {
            onLanguageUnsupported("الجهاز مفيهوش خدمة تعرّف على الكلام. اكتب العربي في الخانة اللي تحت.")
            return
        }
        candidateIndex = 0
        startWith(CANDIDATES[0])
    }

    private fun startWith(language: String) {
        val engine = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also {
            it.setRecognitionListener(listener)
            recognizer = it
        }
        try {
            engine.startListening(intent(language))
        } catch (e: Exception) {
            onError("مش قادر أبدأ التسجيل: ${e.message ?: "خطأ غير معروف"}")
        }
    }

    fun stop() {
        try {
            recognizer?.stopListening()
        } catch (_: Exception) {
        }
    }

    fun cancel() {
        try {
            recognizer?.cancel()
        } catch (_: Exception) {
        }
    }

    fun destroy() {
        try {
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
    }

    private fun intent(language: String): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language)
        putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1000L)
    }

    private fun messageFor(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "مشكلة في المايك. قفل أي تطبيق تاني بيستخدمه وجرّب."
        SpeechRecognizer.ERROR_CLIENT -> "التسجيل اتقطع. جرّب تاني."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "التطبيق محتاج إذن المايك."
        SpeechRecognizer.ERROR_NETWORK -> "خدمة التعرف على الكلام محتاجة نت، والنت مش متاح."
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "النت بطيء أو واقف. جرّب تاني."
        SpeechRecognizer.ERROR_NO_MATCH -> "مسعتش كلام واضح. جرّب تاني وأتكلم أقرب للمايك."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "خدمة التعرف مشغولة. استنى ثانية وجرّب."
        SpeechRecognizer.ERROR_SERVER -> "خدمة التعرف رجّعت خطأ. جرّب تاني."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "مفيش كلام اتسمع."
        ERROR_LANGUAGE_NOT_SUPPORTED -> "خدمة التعرف على الجهاز مش بتدعم عربي. اكتب العربي من الخانة اللي تحت."
        ERROR_LANGUAGE_UNAVAILABLE -> "اللغة العربية مش متاحة على الجهاز دلوقتي. جرّب تنزّلها من إعدادات الصوت، أو اكتب العربي."
        ERROR_CANNOT_CHECK_SUPPORT -> "خدمة التعرف مش بترد على استعلام اللغات."
        else -> "خطأ في التعرف على الكلام (كود $error)."
    }

    companion object {
        const val LANGUAGE = "ar-EG"
        val CANDIDATES = listOf("ar-EG", "ar", "ar-SA")

        // Defined in API 31; older services still return the raw numbers.
        const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
        const val ERROR_LANGUAGE_UNAVAILABLE = 13
        const val ERROR_CANNOT_CHECK_SUPPORT = 14

        fun isLanguageError(error: Int): Boolean =
            error == ERROR_LANGUAGE_NOT_SUPPORTED || error == ERROR_LANGUAGE_UNAVAILABLE

        fun isAvailable(context: Context): Boolean = SpeechRecognizer.isRecognitionAvailable(context)
    }
}
