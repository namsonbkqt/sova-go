package dev.personal.sovago.voicealert

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Phát giọng cảnh báo & chỉ dẫn rẽ tiếng Việt qua Android TTS + âm báo ngắn bằng ToneGenerator.
 * - Theo dõi trạng thái gói giọng `vi-VN` & liệt kê danh sách giọng có sẵn trên máy.
 * - Tự động hạ nhỏ nhạc nền (audio ducking) và bỏ qua câu cảnh báo đã cũ > 6 giây.
 */
class AlertSpeaker(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var tts: TextToSpeech? = null
    private var focusRequest: AudioFocusRequest? = null
    private var appliedVoiceName: String? = null
    private val toneGenerator: ToneGenerator? = runCatching {
        ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
    }.getOrNull()

    private val _ttsStatus = MutableStateFlow(TtsStatus.INITIALIZING)
    val ttsStatus: StateFlow<TtsStatus> = _ttsStatus.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech
                val viLocale = Locale("vi", "VN")
                val res = engine.setLanguage(viLocale)
                val ready = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
                engine.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) = abandonFocus()
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) = abandonFocus()
                })
                refreshVoices(engine)
                _ttsStatus.value = if (ready || _availableVoices.value.isNotEmpty()) {
                    TtsStatus.READY_VI
                } else {
                    TtsStatus.MISSING_VI_DATA
                }
            } else {
                _ttsStatus.value = TtsStatus.ERROR
            }
        }
    }

    fun refreshVoices() {
        val engine = tts ?: return
        refreshVoices(engine)
    }

    private fun refreshVoices(engine: TextToSpeech) {
        val voices = runCatching {
            engine.voices.orEmpty()
                .filter { it.locale.language.equals("vi", ignoreCase = true) }
                .sortedBy { it.name }
                .mapIndexed { idx, voice ->
                    val modeTag = if (voice.isNetworkConnectionRequired) "Online" else "Offline"
                    val shortId = voice.name.substringAfterLast('-').ifBlank { "Giọng ${idx + 1}" }
                    VoiceOption(
                        name = voice.name,
                        labelVi = "Tiếng Việt ${idx + 1} ($shortId • $modeTag)",
                        localeTag = voice.locale.toLanguageTag(),
                        requiresNetwork = voice.isNetworkConnectionRequired,
                    )
                }
        }.getOrDefault(emptyList())
        _availableVoices.value = voices
    }

    fun speak(event: AlertEvent, prefs: AlertPreferences, nowMs: Long = System.currentTimeMillis()) {
        if (prefs.audioMode == AudioMode.SILENT) return
        if (nowMs - event.createdAtMs > MAX_EVENT_AGE_MS) return

        playBeep(urgent = event.isBeepUrgent)
        if (prefs.audioMode == AudioMode.BEEP_ONLY || _ttsStatus.value != TtsStatus.READY_VI) return

        speakInternal(
            text = event.spokenTextVi,
            prefs = prefs,
            flush = event.priority == AlertPriority.OVERSPEED,
            utteranceId = event.id,
        )
    }

    fun speakPlainText(text: String, prefs: AlertPreferences, playChime: Boolean = false) {
        if (prefs.audioMode == AudioMode.SILENT) return
        if (playChime) playBeep(urgent = false)
        if (prefs.audioMode == AudioMode.BEEP_ONLY || _ttsStatus.value != TtsStatus.READY_VI) return
        speakInternal(text = text, prefs = prefs, flush = true, utteranceId = "nav-${System.currentTimeMillis()}")
    }

    /** Nút "Nghe thử giọng" trong Cài đặt — luôn thử phát bíp + câu mẫu theo đúng tốc độ & giọng đang chọn. */
    fun testVoice(prefs: AlertPreferences): String {
        playBeep(urgent = false)
        return when (_ttsStatus.value) {
            TtsStatus.READY_VI -> {
                if (prefs.audioMode == AudioMode.BEEP_ONLY) {
                    "Đã phát âm bíp thử (đang ở chế độ Chỉ bíp)."
                } else {
                    speakInternal(
                        text = "Thử giọng SOVA Go. Phía trước hai trăm mét có camera tốc độ sáu mươi, sau đó rẽ phải vào đường Trần Hưng Đạo.",
                        prefs = prefs,
                        flush = true,
                        utteranceId = "test-${System.currentTimeMillis()}",
                    )
                    "Đang đọc thử câu mẫu tiếng Việt..."
                }
            }
            TtsStatus.MISSING_VI_DATA -> "Máy chưa có gói giọng tiếng Việt. Bấm 'Cài đặt TTS máy' để tải."
            TtsStatus.INITIALIZING -> "Giọng đọc đang khởi tạo, thử lại sau 2 giây."
            TtsStatus.ERROR -> "Không khởi tạo được bộ đọc Android TTS."
        }
    }

    fun playBeep(urgent: Boolean = false) {
        runCatching {
            val tone = if (urgent) ToneGenerator.TONE_PROP_BEEP2 else ToneGenerator.TONE_PROP_ACK
            toneGenerator?.startTone(tone, if (urgent) 220 else 120)
        }
    }

    fun openAndroidTtsSettings() {
        val intent = Intent("com.android.settings.TTS_SETTINGS")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { appContext.startActivity(intent) }.onFailure {
            val fallback = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { appContext.startActivity(fallback) }
        }
    }

    fun release() {
        abandonFocus()
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        runCatching { toneGenerator?.release() }
    }

    private fun speakInternal(text: String, prefs: AlertPreferences, flush: Boolean, utteranceId: String) {
        val engine = tts ?: return
        applySelectedVoice(engine, prefs.selectedVoiceName)
        requestDuckFocus()
        engine.setSpeechRate(prefs.speechRate.coerceIn(0.8f, 1.4f))
        val queueMode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        engine.speak(text, queueMode, null, utteranceId)
    }

    private fun applySelectedVoice(engine: TextToSpeech, voiceName: String?) {
        if (voiceName == appliedVoiceName) return
        appliedVoiceName = voiceName
        if (voiceName.isNullOrBlank()) {
            runCatching { engine.setLanguage(Locale("vi", "VN")) }
            return
        }
        val target = runCatching { engine.voices?.firstOrNull { it.name == voiceName } }.getOrNull()
        if (target != null) {
            runCatching { engine.voice = target }
        }
    }

    private fun requestDuckFocus() {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs)
            .build()
        focusRequest = req
        runCatching { audioManager.requestAudioFocus(req) }
    }

    private fun abandonFocus() {
        focusRequest?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
        focusRequest = null
    }

    companion object {
        private const val MAX_EVENT_AGE_MS = 6_000L
    }
}
