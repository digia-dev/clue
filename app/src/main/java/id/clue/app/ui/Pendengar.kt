package id.clue.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

/** Mendengar bahasa Indonesia lewat layanan suara ponsel. */
@Stable
class Pendengar(private val k: Context) : RecognitionListener {
    var mendengar by mutableStateOf(false); private set
    var sementara by mutableStateOf(""); private set
    var keras by mutableFloatStateOf(0f); private set
    var galat by mutableStateOf<String?>(null); private set
    internal var hasil: (String) -> Unit = {}
    private var alat: SpeechRecognizer? = null

    fun diizinkan() = k.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun mulai() {
        galat = null; sementara = ""
        if (!SpeechRecognizer.isRecognitionAvailable(k)) { galat = "Ponsel ini tidak punya layanan suara. Pasang aplikasi Google, atau ketik saja."; return }
        val a = alat ?: SpeechRecognizer.createSpeechRecognizer(k).also { it.setRecognitionListener(this); alat = it }
        a.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID").putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "id-ID")
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true).putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L).putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L))
        mendengar = true
    }
    fun berhenti() { alat?.stopListening() }
    fun lepas() { alat?.destroy(); alat = null; mendengar = false }

    private fun teks(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
    override fun onPartialResults(b: Bundle?) { teks(b).let { if (it.isNotBlank()) sementara = it } }
    override fun onResults(b: Bundle?) { val t = teks(b).ifBlank { sementara }; mendengar = false; keras = 0f; sementara = ""; if (t.isNotBlank()) hasil(t) }
    override fun onError(e: Int) {
        val t = sementara; mendengar = false; keras = 0f; sementara = ""
        // Yang sudah terdengar tidak dibuang walau sambungan putus.
        if (t.isNotBlank()) { hasil(t); return }
        galat = when (e) {
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> "Suara butuh internet di ponsel ini. Coba lagi, atau ketik saja."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mikrofon belum diizinkan."
            12, 13 -> "Bahasa Indonesia belum terpasang di layanan suara ponsel. Pasang lewat pengaturan Google, atau ketik saja."
            else -> "Tidak terdengar. Ketuk mikrofon dan coba lagi."
        }
    }
    override fun onRmsChanged(v: Float) { keras = ((v + 2) / 12f).coerceIn(0f, 1f) }
    override fun onReadyForSpeech(b: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onBufferReceived(b: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onEvent(t: Int, b: Bundle?) {}
}

@Composable
fun rememberPendengar(hasil: (String) -> Unit): Pendengar {
    val k = LocalContext.current; val g by rememberUpdatedState(hasil)
    val p = remember { Pendengar(k).also { it.hasil = { t -> g(t) } } }
    DisposableEffect(p) { onDispose { p.lepas() } }
    return p
}
