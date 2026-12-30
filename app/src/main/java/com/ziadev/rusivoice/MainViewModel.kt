package com.ziadev.rusivoice

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.ziadev.rusivoice.core.ArabicSpeechRecognizer
import com.ziadev.rusivoice.core.AudioFileStore
import com.ziadev.rusivoice.core.TtsChunker
import com.ziadev.rusivoice.core.WavMerger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Phase { IDLE, LISTENING, TRANSLATING, SPEAKING, SAVING, ERROR }

enum class TtsState { INIT, READY, MISSING_VOICE, UNAVAILABLE }

data class UiState(
    val phase: Phase = Phase.IDLE,
    val arabic: String = "",
    val partial: String = "",
    val russian: String = "",
    val error: String? = null,
    val speechAvailable: Boolean = true,
    val ttsState: TtsState = TtsState.INIT,
    val savedPath: String? = null,
    val savedUri: Uri? = null,
    val downloadingModel: Boolean = false
) {
    val canSpeak: Boolean get() = russian.isNotBlank() && phase != Phase.SAVING
}

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(
        UiState(speechAvailable = ArabicSpeechRecognizer.isAvailable(app))
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val translator: Translator = Translation.getClient(
        TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.ARABIC)
            .setTargetLanguage(TranslateLanguage.RUSSIAN)
            .build()
    )

    private val recognizer = ArabicSpeechRecognizer(app).apply {
        onReady = {
            _state.update { it.copy(phase = Phase.LISTENING, partial = "", error = null) }
        }
        onPartial = { text -> _state.update { it.copy(partial = text) } }
        onFinal = { text ->
            _state.update {
                it.copy(phase = Phase.TRANSLATING, arabic = text, partial = "", error = null)
            }
            translateAsync(text)
        }
        onError = { message ->
            _state.update { it.copy(phase = Phase.ERROR, error = message) }
        }
        onEnd = {
            _state.update { s -> if (s.phase == Phase.LISTENING) s.copy(phase = Phase.IDLE) else s }
        }
    }

    private var tts: TextToSpeech? = null
    private val synthJobs = mutableMapOf<String, CompletableDeferred<Unit>>()
    private var pendingSpeak = 0
    private var modelReady = false
    private var translateJob: Job? = null
    private var lastSavedUri: Uri? = null

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(getApplication()) { status ->
            val engine = tts
            if (status == TextToSpeech.SUCCESS && engine != null) {
                engine.setOnUtteranceProgressListener(progressListener)
                applyRussianVoice(engine)
            } else {
                _state.update { it.copy(ttsState = TtsState.UNAVAILABLE) }
            }
        }
    }

    private fun applyRussianVoice(engine: TextToSpeech) {
        val result = try {
            engine.setLanguage(Locale("ru", "RU"))
        } catch (e: Exception) {
            TextToSpeech.LANG_NOT_SUPPORTED
        }
        val ok = result == TextToSpeech.LANG_AVAILABLE ||
            result == TextToSpeech.LANG_COUNTRY_AVAILABLE ||
            result == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE
        _state.update { it.copy(ttsState = if (ok) TtsState.READY else TtsState.MISSING_VOICE) }
    }

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) {
            if (utteranceId == null) return
            synthJobs.remove(utteranceId)?.complete(Unit)
            if (utteranceId.startsWith(SPEAK_PREFIX)) {
                pendingSpeak = (pendingSpeak - 1).coerceAtLeast(0)
                if (pendingSpeak == 0) {
                    _state.update { it.copy(phase = Phase.IDLE) }
                }
            }
        }

        override fun onError(utteranceId: String?) = onError(utteranceId, -1)

        override fun onError(utteranceId: String?, errorCode: Int) {
            if (utteranceId != null) {
                synthJobs.remove(utteranceId)?.completeExceptionally(IOException("tts error $errorCode"))
            }
            _state.update {
                it.copy(phase = Phase.IDLE, error = "النطق فشل (كود $errorCode). جرّب تثبيت صوت روسي.")
            }
        }
    }

    fun speak() {
        val text = _state.value.russian.trim()
        if (text.isEmpty()) return
        val engine = tts
        if (engine == null || _state.value.ttsState != TtsState.READY) {
            _state.update {
                it.copy(error = "صوت روسي مش متاح على الجهاز. دوس «ثبّت» في التحذير اللي تحت.")
            }
            return
        }
        val chunks = TtsChunker.split(text, TextToSpeech.getMaxSpeechInputLength() - 100)
        pendingSpeak = chunks.size
        chunks.forEachIndexed { index, chunk ->
            val mode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            engine.speak(chunk, mode, Bundle(), "$SPEAK_PREFIX${System.currentTimeMillis()}-$index")
        }
        _state.update { it.copy(phase = Phase.SPEAKING, error = null) }
    }

    fun stopSpeaking() {
        tts?.stop()
        pendingSpeak = 0
        _state.update { it.copy(phase = Phase.IDLE) }
    }

    fun openTtsInstall() {
        val attempts = listOf(
            Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA),
            Intent(TextToSpeech.Engine.ACTION_CHECK_TTS_DATA),
            Intent("com.android.settings.TTS_SETTINGS")
        )
        for (intent in attempts) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                getApplication<Application>().startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        _state.update {
            it.copy(error = "مفيش شاشة لتثبيت الصوت على الجهاز. جرّب تثبيت Google TTS.")
        }
    }

    fun openTtsSettings() {
        val intent = Intent("com.android.settings.TTS_SETTINGS")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            getApplication<Application>().startActivity(intent)
        } catch (e: Exception) {
            _state.update { it.copy(error = "مش قادر أفتح إعدادات الصوت.") }
        }
    }

    fun toggleListening() {
        if (_state.value.phase == Phase.LISTENING) {
            recognizer.stop()
            _state.update { it.copy(phase = Phase.IDLE) }
            return
        }
        if (!_state.value.speechAvailable) {
            _state.update {
                it.copy(error = "الجهاز مفيهوش خدمة تعرّف على الكلام. اكتب العربي من الخانة اللي تحت.")
            }
            return
        }
        if (_state.value.phase == Phase.SPEAKING) stopSpeaking()
        _state.update { it.copy(error = null, partial = "") }
        recognizer.start()
    }

    fun onMicDenied() {
        _state.update {
            it.copy(
                phase = Phase.IDLE,
                error = "من غير إذن المايك مش هقدر أسمعك. تقدر تكتب العربي من الخانة اللي تحت."
            )
        }
    }

    fun onArabicEdited(text: String) {
        _state.update { it.copy(arabic = text, error = null) }
        translateJob?.cancel()
        translateJob = viewModelScope.launch {
            delay(600)
            translate(text)
        }
    }

    fun translateNow() {
        translateAsync(_state.value.arabic)
    }

    private fun translateAsync(text: String) {
        translateJob?.cancel()
        translateJob = viewModelScope.launch { translate(text) }
    }

    private suspend fun translate(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) {
            _state.update { it.copy(russian = "", phase = Phase.IDLE) }
            return
        }
        _state.update {
            it.copy(phase = Phase.TRANSLATING, error = null, downloadingModel = !modelReady)
        }
        try {
            if (!modelReady) {
                translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
                modelReady = true
            }
            val result = translator.translate(text).await()
            _state.update {
                it.copy(phase = Phase.IDLE, russian = result, downloadingModel = false, error = null)
            }
        } catch (e: Exception) {
            _state.update {
                it.copy(phase = Phase.ERROR, downloadingModel = false, error = translateError(e))
            }
        }
    }

    private fun translateError(e: Exception): String {
        val message = e.message.orEmpty()
        val looksLikeModelProblem = message.contains("model", true) ||
            message.contains("download", true) ||
            message.contains("UNAVAILABLE", true)
        return if (looksLikeModelProblem) {
            "موديل الترجمة مش متحمّل. أول مرة محتاج نت (~60 ميجا) وبعدها شغال أوفلاين."
        } else {
            "الترجمة فشلت: ${message.ifBlank { e.javaClass.simpleName }}"
        }
    }

    fun clearArabic() {
        translateJob?.cancel()
        _state.update { it.copy(arabic = "", partial = "", russian = "", phase = Phase.IDLE) }
    }

    fun saveAudio() {
        val text = _state.value.russian.trim()
        if (text.isEmpty()) return
        if (_state.value.ttsState != TtsState.READY) {
            _state.update {
                it.copy(error = "صوت روسي مش متاح على الجهاز، مش هقدر أحفظ ملف. ثبّت الصوت الأول.")
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(phase = Phase.SAVING, error = null) }
            try {
                val saved = saveInternal(text)
                _state.update {
                    it.copy(phase = Phase.IDLE, savedPath = saved.displayPath, savedUri = saved.uri)
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(phase = Phase.ERROR, error = "حفظ الصوت فشل: ${e.message ?: "خطأ"}")
                }
            }
        }
    }

    fun shareAudio() {
        val text = _state.value.russian.trim()
        if (text.isEmpty()) return
        if (_state.value.ttsState != TtsState.READY) {
            _state.update { it.copy(error = "صوت روسي مش متاح على الجهاز، مش هقدر أعمل ملف.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(phase = Phase.SAVING, error = null) }
            try {
                val uri = lastSavedUri ?: saveInternal(text).uri
                _state.update { it.copy(phase = Phase.IDLE) }
                launchShare(uri)
            } catch (e: Exception) {
                _state.update {
                    it.copy(phase = Phase.ERROR, error = "مشاركة الصوت فشلت: ${e.message ?: "خطأ"}")
                }
            }
        }
    }

    private suspend fun saveInternal(text: String): AudioFileStore.Saved {
        val wav = synthesizeToFile(text)
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val saved = AudioFileStore.saveToMusic(
            getApplication(),
            wav,
            "rusi-voice-$stamp.wav"
        )
        lastSavedUri = saved.uri
        return saved
    }

    private suspend fun synthesizeToFile(text: String): File {
        val engine = tts ?: throw IOException("TTS not ready")
        val dir = File(getApplication<Application>().cacheDir, "tts").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }

        val chunks = TtsChunker.split(text, TextToSpeech.getMaxSpeechInputLength() - 100)
        val parts = mutableListOf<File>()
        chunks.forEachIndexed { index, chunk ->
            val target = File(dir, "part-$index.wav")
            val utteranceId = "$SYNTH_PREFIX${System.currentTimeMillis()}-$index"
            val done = CompletableDeferred<Unit>()
            synthJobs[utteranceId] = done
            val started = engine.synthesizeToFile(chunk, Bundle(), target, utteranceId)
            if (started != TextToSpeech.SUCCESS) {
                synthJobs.remove(utteranceId)
                throw IOException("TTS synthesize failed to start")
            }
            try {
                withTimeout(SYNTH_TIMEOUT_MS) { done.await() }
            } finally {
                synthJobs.remove(utteranceId)
            }
            if (!target.exists() || target.length() == 0L) {
                throw IOException("TTS produced an empty file")
            }
            parts += target
        }
        return WavMerger.merge(parts, File(dir, "merged.wav"))
    }

    private fun launchShare(uri: Uri) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "audio/wav"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "مشاركة الصوت").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            getApplication<Application>().startActivity(chooser)
        } catch (e: Exception) {
            _state.update { it.copy(error = "مفيش تطبيق يشارك الملف ده.") }
        }
    }

    fun dismissError() {
        _state.update { it.copy(error = null, phase = Phase.IDLE) }
    }

    override fun onCleared() {
        translateJob?.cancel()
        recognizer.destroy()
        try {
            translator.close()
        } catch (_: Exception) {
        }
        tts?.stop()
        tts?.shutdown()
        super.onCleared()
    }

    companion object {
        private const val SPEAK_PREFIX = "speak-"
        private const val SYNTH_PREFIX = "synth-"
        private const val SYNTH_TIMEOUT_MS = 90_000L
    }
}
