package com.ziadev.rusivoice

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.speech.tts.UtteranceProgressListener
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.ziadev.rusivoice.core.AppSettings
import com.ziadev.rusivoice.core.ArabicSpeechRecognizer
import com.ziadev.rusivoice.core.AudioFileStore
import com.ziadev.rusivoice.core.EgyptianNormalizer
import com.ziadev.rusivoice.core.SpeechLanguageProbe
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

enum class Mode { OFFLINE, ONLINE }

enum class Gender { MALE, FEMALE, UNKNOWN }

data class VoiceOption(
    val name: String,
    val quality: Int,
    val needsNetwork: Boolean,
    val gender: Gender = Gender.UNKNOWN
) {
    val qualityLabel: String
        get() = when (quality) {
            Voice.QUALITY_VERY_HIGH -> "جودة عالية جداً"
            Voice.QUALITY_HIGH -> "جودة عالية"
            Voice.QUALITY_NORMAL -> "جودة متوسطة"
            Voice.QUALITY_LOW -> "جودة منخفضة"
            else -> "جودة منخفضة جداً"
        }

    val shortName: String get() = name.substringAfterLast('-').ifBlank { name }

    val genderLabel: String
        get() = when (gender) {
            Gender.MALE -> "غالباً رجولي"
            Gender.FEMALE -> "غالباً نسائي"
            Gender.UNKNOWN -> "النوع مش معروف"
        }
}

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
    val downloadingModel: Boolean = false,
    val recognizerPackage: String? = null,
    val arabicSupported: Boolean? = null,
    val mode: Mode = Mode.OFFLINE,
    val pivotThroughEnglish: Boolean = false,
    val hasApiKey: Boolean = false,
    val normalizedPreview: String = "",
    val voices: List<VoiceOption> = emptyList(),
    val selectedVoice: String? = null,
    val speechRate: Float = 1f,
    val pitch: Float = 1f,
    val voiceNote: String? = null
) {
    val canSpeak: Boolean get() = russian.isNotBlank() && phase != Phase.SAVING
}

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(
        UiState(speechAvailable = ArabicSpeechRecognizer.isAvailable(app))
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val settings = AppSettings(app)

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
        onLanguageUnsupported = { message ->
            _state.update {
                it.copy(
                    phase = Phase.ERROR,
                    arabicSupported = false,
                    speechAvailable = false,
                    error = message
                )
            }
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

    private var arEnTranslator: Translator? = null
    private var enRuTranslator: Translator? = null

    init {
        initTts()
        probeSpeech()
        _state.update {
            it.copy(
                mode = if (settings.mode == AppSettings.MODE_ONLINE) Mode.ONLINE else Mode.OFFLINE,
                pivotThroughEnglish = settings.pivotThroughEnglish,
                hasApiKey = settings.hasApiKey,
                speechRate = settings.speechRate,
                pitch = settings.pitch
            )
        }
    }

    fun setMode(mode: Mode) {
        settings.mode = if (mode == Mode.ONLINE) AppSettings.MODE_ONLINE else AppSettings.MODE_OFFLINE
        _state.update { it.copy(mode = mode) }
    }

    fun setPivot(enabled: Boolean) {
        settings.pivotThroughEnglish = enabled
        _state.update { it.copy(pivotThroughEnglish = enabled) }
    }

    fun saveApiKey(key: String) {
        settings.apiKey = key
        _state.update { it.copy(hasApiKey = settings.hasApiKey) }
    }

    /**
     * Asks the device's recognition service for its language list, so an
     * Arabic-less ROM is detected up front instead of failing on the mic press.
     */
    private fun probeSpeech() {
        val app = getApplication<Application>()
        SpeechLanguageProbe.probe(app) { result ->
            val supported = result.arabicSupported
            _state.update {
                it.copy(
                    recognizerPackage = result.recognizerPackage,
                    arabicSupported = supported,
                    speechAvailable = ArabicSpeechRecognizer.isAvailable(app) && supported != false
                )
            }
        }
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
        if (!ok) {
            _state.update { it.copy(ttsState = TtsState.MISSING_VOICE) }
            return
        }
        _state.update { it.copy(ttsState = TtsState.READY) }
        loadVoices(engine)
    }

    /**
     * Lists every Russian voice the engine offers, picks the best one (highest
     * quality, network voices first because they are the neural ones) and
     * applies the saved rate and pitch.
     */
    private fun loadVoices(engine: TextToSpeech) {
        val all = try {
            engine.voices.orEmpty()
        } catch (e: Exception) {
            emptySet<Voice>()
        }
        val options = all
            .filter { it.locale.language.equals("ru", ignoreCase = true) }
            .map {
                VoiceOption(
                    name = it.name,
                    quality = it.quality,
                    needsNetwork = it.isNetworkConnectionRequired,
                    gender = guessGender(it.name)
                )
            }
            .sortedWith(
                compareBy<VoiceOption> { if (it.gender == Gender.MALE) 0 else if (it.gender == Gender.UNKNOWN) 1 else 2 }
                    .thenByDescending { it.quality }
                    .thenByDescending { it.needsNetwork }
                    .thenBy { it.name }
            )

        val saved = settings.voiceName
        val chosen = options.firstOrNull { it.name == saved } ?: options.firstOrNull()

        if (chosen != null) {
            try {
                all.firstOrNull { it.name == chosen.name }?.let { engine.voice = it }
            } catch (_: Exception) {
            }
        }
        applyRateAndPitch(engine)

        val hasMale = options.any { it.gender == Gender.MALE }
        val note = when {
            options.isEmpty() -> "مفيش أي صوت روسي على الجهاز. ثبّت بيانات صوت روسي من إعدادات الصوت."
            options.size == 1 && options.first().quality <= Voice.QUALITY_NORMAL ->
                "الجهاز فيه صوت روسي واحد بس وجودته ${options.first().qualityLabel}. ده اللي بيخلي الصوت يبان روبوتي."
            options.all { it.quality <= Voice.QUALITY_LOW } ->
                "كل الأصوات الروسية على الجهاز جودتها منخفضة. الصوت الطبيعي محتاج TTS سحابي."
            !hasMale -> "مفيش صوت روسي مكتوب عليه إنه رجولي. جرّب الأصوات من الليستة واختار اللي تحبه، وهيفضل محفوظ."
            else -> null
        }

        _state.update {
            it.copy(
                voices = options,
                selectedVoice = chosen?.name,
                voiceNote = note
            )
        }
    }

    /**
     * Android has no gender API for TTS voices, so this reads the usual naming
     * hints (male/female in the name, or the Google Cloud "B"/"D" variant) and
     * says "unknown" when there is nothing to go on.
     */
    private fun guessGender(name: String): Gender {
        val n = name.lowercase(Locale.US)
        val femaleHints = listOf("female", "fem-", "-fem", "woman", "жен")
        val maleHints = listOf("male", "masc", "man-", "муж", "muzh")
        if (femaleHints.any { n.contains(it) }) return Gender.FEMALE
        if (maleHints.any { n.contains(it) }) return Gender.MALE
        val variant = Regex("-(standard|wavenet|neural2|studio|polyglot)-([a-d])$").find(n)
        if (variant != null) {
            return if (variant.groupValues[2] in listOf("b", "d")) Gender.MALE else Gender.FEMALE
        }
        return Gender.UNKNOWN
    }

    private fun applyRateAndPitch(engine: TextToSpeech) {
        try {
            engine.setSpeechRate(settings.speechRate.coerceIn(0.5f, 1.6f))
            engine.setPitch(settings.pitch.coerceIn(0.6f, 1.4f))
        } catch (_: Exception) {
        }
    }

    fun selectVoice(name: String) {
        settings.voiceName = name
        val engine = tts ?: return
        try {
            engine.voices?.firstOrNull { it.name == name }?.let { engine.voice = it }
        } catch (_: Exception) {
        }
        _state.update { it.copy(selectedVoice = name) }
    }

    fun setSpeechRate(value: Float) {
        settings.speechRate = value
        tts?.let { applyRateAndPitch(it) }
        _state.update { it.copy(speechRate = value) }
    }

    fun setPitch(value: Float) {
        settings.pitch = value
        tts?.let { applyRateAndPitch(it) }
        _state.update { it.copy(pitch = value) }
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
            fallBackToLocalVoice()
            _state.update {
                it.copy(phase = Phase.IDLE, error = "النطق فشل (كود $errorCode). جرّب تثبيت صوت روسي.")
            }
        }
    }

    private var fellBackToLocal = false

    /** A network voice fails without internet; switch to the best local one once. */
    private fun fallBackToLocalVoice() {
        if (fellBackToLocal) return
        val engine = tts ?: return
        val current = _state.value.voices.firstOrNull { it.name == _state.value.selectedVoice }
        if (current == null || !current.needsNetwork) return
        val local = _state.value.voices.firstOrNull { !it.needsNetwork } ?: return
        fellBackToLocal = true
        try {
            engine.voices?.firstOrNull { it.name == local.name }?.let { engine.voice = it }
        } catch (_: Exception) {
        }
        _state.update {
            it.copy(
                selectedVoice = local.name,
                error = "الصوت المختار محتاج نت، فاستخدمت ${local.shortName} المحلي."
            )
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
        val prepared = EgyptianNormalizer.normalize(text)
        _state.update {
            it.copy(
                phase = Phase.TRANSLATING,
                error = null,
                downloadingModel = !modelReady,
                normalizedPreview = prepared
            )
        }
        try {
            if (!modelReady) {
                translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
                modelReady = true
            }
            val result = if (_state.value.pivotThroughEnglish) {
                val arEn = arEnTranslator ?: Translation.getClient(
                    TranslatorOptions.Builder()
                        .setSourceLanguage(TranslateLanguage.ARABIC)
                        .setTargetLanguage(TranslateLanguage.ENGLISH)
                        .build()
                ).also { arEnTranslator = it }
                val enRu = enRuTranslator ?: Translation.getClient(
                    TranslatorOptions.Builder()
                        .setSourceLanguage(TranslateLanguage.ENGLISH)
                        .setTargetLanguage(TranslateLanguage.RUSSIAN)
                        .build()
                ).also { enRuTranslator = it }
                val conditions = DownloadConditions.Builder().build()
                arEn.downloadModelIfNeeded(conditions).await()
                enRu.downloadModelIfNeeded(conditions).await()
                val english = arEn.translate(prepared).await()
                enRu.translate(english).await()
            } else {
                translator.translate(prepared).await()
            }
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
