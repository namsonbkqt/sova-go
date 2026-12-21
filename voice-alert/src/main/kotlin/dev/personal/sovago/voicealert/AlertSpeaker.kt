package dev.personal.sovago.voicealert

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Phát giọng cảnh báo tiếng Việt qua Android TTS + âm báo ngắn bằng ToneGenerator.
 * Tự động hạ nhỏ nhạc nền (audio ducking) và bỏ qua câu đã cũ quá 6 giây.
 */
class AlertSpeaker(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var focusRequest: AudioFocusRequest? = null
    private val toneGenerator: ToneGenerator? = runCatching {
        ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
    }.getOrNull()

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val viLocale = Locale("vi", "VN")
                val res = tts?.setLanguage(viLocale)
                ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) = abandonFocus()
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) = abandonFocus()
                })
            }
        }
    }

    fun speak(event: AlertEvent, prefs: AlertPreferences, nowMs: Long = System.currentTimeMillis()) {
        if (prefs.audioMode == AudioMode.SILENT) return
        if (nowMs - event.createdAtMs > MAX_EVENT_AGE_MS) return

        playBeep(urgent = event.isBeepUrgent)
        if (prefs.audioMode == AudioMode.BEEP_ONLY || !ttsReady) return

        requestDuckFocus()
        tts?.setSpeechRate(prefs.speechRate.coerceIn(0.8f, 1.4f))
        val queueMode = if (event.priority == AlertPriority.OVERSPEED) {
            TextToSpeech.QUEUE_FLUSH
        } else {
            TextToSpeech.QUEUE_ADD
        }
        tts?.speak(event.spokenTextVi, queueMode, null, event.id)
    }

    fun speakPlainText(text: String, prefs: AlertPreferences) {
        if (prefs.audioMode == AudioMode.SILENT || !ttsReady) return
        requestDuckFocus()
        tts?.setSpeechRate(prefs.speechRate.coerceIn(0.8f, 1.4f))
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "manual-${System.currentTimeMillis()}")
    }

    fun playBeep(urgent: Boolean = false) {
        runCatching {
            val tone = if (urgent) ToneGenerator.TONE_PROP_BEEP2 else ToneGenerator.TONE_PROP_ACK
            toneGenerator?.startTone(tone, if (urgent) 220 else 120)
        }
    }

    fun release() {
        abandonFocus()
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        ttsReady = false
        runCatching { toneGenerator?.release() }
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
