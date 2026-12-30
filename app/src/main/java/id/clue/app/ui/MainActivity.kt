package id.clue.app.ui

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import id.clue.app.data.*
import id.clue.app.sistem.*

@Composable
fun Tema(d: Data, isi: @Composable () -> Unit) {
    val gelap = when (d.setelan.tema) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    CompositionLocalProvider(LocalWarna provides remember(gelap) { Warna(gelap) }, LocalSamar provides d.setelan.sembunyiUang, content = isi)
}
fun ComponentActivity.tepi(gelap: Boolean) { val t = android.graphics.Color.TRANSPARENT; val g = if (gelap) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t); enableEdgeToEdge(g, g) }

class MainActivity : ComponentActivity() {
    private val nav = Nav()
    private var terkunci by mutableStateOf(false)
    private var ditutup = 0L
    private var meminta = false

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        Gudang.siap(this)
        terkunci = Gudang.kini.setelan.kunciSidikJari
        if (!Gudang.kini.setelan.sudahMulai) nav.buka(Layar.Mulai) else if (s == null) arahkan(intent)
        setContent {
            val d by Gudang.data.collectAsState()
            Tema(d) {
                val gelap = c.gelap
                LaunchedEffect(gelap) { tepi(gelap) }
                LaunchedEffect(d.setelan.kunciSidikJari) { if (d.setelan.kunciSidikJari) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
                if (terkunci) Terkunci { minta() } else Aplikasi(nav, d)
            }
        }
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); setIntent(i); if (Gudang.kini.setelan.sudahMulai) arahkan(i) }

    override fun onStart() {
        super.onStart()
        if (Gudang.kini.setelan.kunciSidikJari && ditutup > 0 && SystemClock.elapsedRealtime() - ditutup > 30_000) terkunci = true
        Gudang.ubah(this) { it.copy(terakhirDibuka = System.currentTimeMillis()) }
        Cadangan.kalauWaktunya(this)
    }
    override fun onResume() { super.onResume(); if (terkunci) minta() }
    override fun onStop() { ditutup = SystemClock.elapsedRealtime(); super.onStop() }

    private fun arahkan(i: Intent?) {
        val id = i?.getLongExtra(Penerima.ID, 0) ?: 0
        val l = i?.getStringExtra(LAYAR) ?: return
        nav.keUtama(0)
        when (l) {
            "pagi" -> nav.buka(Layar.Pagi); "malam" -> nav.buka(Layar.Malam)
            "pengingat" -> { nav.tab = 1; if (Gudang.kini.pengingat.any { it.id == id }) nav.buka(Layar.UbahPengingat(id)) }
            "catatan" -> { nav.tab = 3; if (Gudang.kini.catatan.any { it.id == id }) nav.buka(Layar.UbahCatatan(id)) }
            "usulan" -> nav.buka(Layar.UsulanUang); "cadangan" -> nav.buka(Layar.CadanganAtur)
            "keuangan", "dompet", "tabungan", "rutin" -> { nav.tab = 2; nav.bagianUang = listOf("keuangan", "dompet", "tabungan", "rutin").indexOf(l) }
        }
    }

    private fun minta() {
        if (meminta) return
        if (!getSystemService(KeyguardManager::class.java).isDeviceSecure) { terkunci = false; return }
        meminta = true
        val b = BiometricPrompt.Builder(this).setTitle("Buka Clue")
        when {
            Build.VERSION.SDK_INT >= 30 -> b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            Build.VERSION.SDK_INT >= 29 -> @Suppress("DEPRECATION") b.setDeviceCredentialAllowed(true)
            else -> b.setNegativeButton("Batal", mainExecutor) { _, _ -> meminta = false }
        }
        b.build().authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult?) { meminta = false; terkunci = false; ditutup = 0 }
            override fun onAuthenticationError(e: Int, t: CharSequence?) {
                meminta = false
                // Android 9 tanpa sidik jari terdaftar: memakai layar kunci ponsel.
                if (Build.VERSION.SDK_INT < 29) @Suppress("DEPRECATION") getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent("Buka Clue", null)?.let { startActivityForResult(it, 5) }
            }
        })
    }
    @Deprecated("Android 9 saja")
    override fun onActivityResult(q: Int, r: Int, i: Intent?) { @Suppress("DEPRECATION") super.onActivityResult(q, r, i); if (q == 5 && r == RESULT_OK) { terkunci = false; ditutup = 0 } }

    companion object { const val LAYAR = "layar" }
}

@Composable
private fun Terkunci(buka: () -> Unit) = Column(Modifier.fillMaxSize().background(c.latar).padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
    Lencana(Ikon.GEMBOK, c.biru, true, 80.dp); Spacer(Modifier.height(18.dp)); T("Clue terkunci", 24, B7); Spacer(Modifier.height(22.dp)); Tombol("Buka", Modifier.width(200.dp), onClick = buka)
}

@Composable
fun Aplikasi(nav: Nav, d: Data) = CompositionLocalProvider(LocalNav provides nav) {
    val k = LocalContext.current
    BackHandler(nav.lembar != null || nav.tumpukan.size > 1 && nav.atas != Layar.Mulai || nav.atas == Layar.Utama && nav.tab != 0) {
        if (nav.lembar != null) nav.lembar = null else if (nav.tumpukan.size > 1) nav.kembali() else nav.tab = 0
    }
    Box(Modifier.fillMaxSize().background(c.latar)) {
        Perpindahan(nav) { l ->
            when (l) {
                Layar.Utama -> Utama(nav, d)
                Layar.Pengaturan -> Pengaturan(d); Layar.AntiLupa -> AntiLupa(d); Layar.WidgetAtur -> WidgetAtur(d); Layar.EmailAtur -> EmailAtur(d); Layar.KalenderAtur -> KalenderAtur(d); Layar.Laporan -> HalamanLaporan(d)
                Layar.Cari -> CariTanya(d); Layar.KategoriAtur -> KategoriAtur(d); Layar.BankAtur -> BankAtur(d); Layar.UsulanUang -> UsulanUang(d); Layar.OrangAtur -> OrangAtur(d); Layar.TempatAtur -> TempatAtur(d); Layar.CadanganAtur -> CadanganAtur(d)
                Layar.SemuaTransaksi -> SemuaTransaksi(d); is Layar.RincianDompet -> SemuaTransaksi(d, l.id)
                Layar.Mulai -> MulaiPertama(d); Layar.Pagi -> SapaanPagi(d); Layar.Pindah -> PindahUang(d)
                Layar.Malam -> CompositionLocalProvider(LocalWarna provides remember { Warna(true) }) { Box(Modifier.fillMaxSize().background(Color.Black)) { TinjauanMalam(d) } }
                is Layar.UbahPengingat -> UbahPengingat(d, l.id); is Layar.UbahUang -> UbahUang(d, l.id); is Layar.UbahDompet -> UbahDompet(d, l.id)
                is Layar.UbahTabungan -> UbahTabungan(d, l.id); is Layar.UbahRutin -> UbahRutin(d, l.id); is Layar.UbahCatatan -> UbahCatatan(d, l.id, l.rutin)
            }
        }
        WadahPesan(nav, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(bottom = if (nav.atas == Layar.Utama) 78.dp else 8.dp))
        WadahLembar(nav)
    }
}

@Composable
private fun Utama(nav: Nav, d: Data) {
    val k = LocalContext.current; val lapis = rememberGraphicsLayer()
    Box(Modifier.fillMaxSize()) {
        val latar = c.latar
        Box(Modifier.fillMaxSize().rekam(lapis).background(latar)) {
            Crossfade(nav.tab, label = "tab") { t -> when (t) { 0 -> Beranda(d); 1 -> HalamanPengingat(d); 2 -> HalamanUang(d); else -> HalamanCatatan(d) } }
        }
        MenuBawah(nav, lapis, { nav.pilihCara(k) }, Modifier.align(Alignment.BottomCenter))
    }
}

/** Lembar "Apa yang mau dicatat?" dengan suara sebagai cara utama. */
fun Nav.pilihCara(k: android.content.Context) {
    lembar = {
        fun ke(x: String) { lembar = null; k.startActivity(CatatActivity.niat(k, x)) }
        T("Apa yang mau dicatat?", 22, B7, modifier = Modifier.padding(4.dp, 2.dp)); T("Pilih cara yang paling mudah", 16, warna = c.teks2, modifier = Modifier.padding(start = 4.dp, bottom = 16.dp))
        Row(Modifier.fillMaxWidth().ketuk { ke(CatatActivity.SUARA) }.background(c.biru, androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Lencana(Ikon.MIKROFON, Color.White.copy(alpha = .22f), true, 60.dp); Spacer(Modifier.width(16.dp)); Column { T("Ucapkan", 21, B7, Color.White); T("Bicara biasa saja", 16, warna = Color.White) }
        }
        Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(12.dp)) {
            listOf(listOf("Foto", "Struk, barang", Ikon.KAMERA, CatatActivity.FOTO), listOf("Ketik", "Satu kalimat", Ikon.PAPAN, CatatActivity.KETIK), listOf("Uang", "Isi jumlah", Ikon.TUNAI, CatatActivity.UANG)).forEachIndexed { i, (a, b, g, x) ->
                Column(Modifier.weight(1f).ketuk { ke(x) }.background(c.kartu, androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).padding(14.dp)) { Gambar(g, listOf(Color(0xFF248A3D), c.teks2, Color(0xFFC46A00))[i], 28.dp); Spacer(Modifier.height(8.dp)); T(a, 18, B6); T(b, 14, warna = c.teks2, maks = 1, asli = true) }
            }
        }
        Spacer(Modifier.height(12.dp)); Tombol("Batal", Modifier.fillMaxWidth(), kedua = true) { lembar = null }
    }
}

/** Layar penuh merah untuk pengingat Alarm. */
class AlarmActivity : ComponentActivity() {
    private var id by mutableLongStateOf(0)
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); id = i.getLongExtra(Penerima.ID, 0) }
    override fun onCreate(s: Bundle?) {
        super.onCreate(s); tepi(true); Gudang.siap(this); id = intent.getLongExtra(Penerima.ID, 0)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { val d by Gudang.data.collectAsState(); val p = d.pengingat.firstOrNull { it.id == id && it.selesaiPada == null }
            LaunchedEffect(p == null) { if (p == null) finish() }
            if (p != null) CompositionLocalProvider(LocalWarna provides Warna(false)) { LayarAlarm(p, { sendBroadcast(aksi(Penerima.SELESAI)); finish() }, { Gudang.ubah(this) { it.tunda(id, System.currentTimeMillis() + 30 * 60_000) }; Kabar.tutup(this, id); finish() }, { sendBroadcast(aksi(Penerima.TUNDA_LIMA)); finish() }) } }
    }
    private fun aksi(a: String) = Intent(this, Penerima::class.java).setAction(a).putExtra(Penerima.ID, id)
}

@Composable
fun LayarAlarm(p: Pengingat, selesai: () -> Unit, kerjakan: () -> Unit, nanti: () -> Unit) = Column(
    Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFB0120C), Color(0xFFD42E24)))).systemBarsPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.Center, Alignment.CenterHorizontally) {
        Lencana(Ikon.LONCENG, Color.White.copy(alpha = .22f), true, 96.dp); Spacer(Modifier.height(24.dp)); T("Alarm", 18, B6, Color.White); T(p.waktu?.jam() ?: "", 84, B7, Color.White)
        T(p.judul, 32, B7, Color.White, rata = androidx.compose.ui.text.style.TextAlign.Center); if (p.alasan.isNotBlank()) T(p.alasan, 19, warna = Color.White, modifier = Modifier.padding(top = 8.dp), rata = androidx.compose.ui.text.style.TextAlign.Center)
    }
    Tombol3(if (p.tagihan != null) "Sudah bayar" else "Sudah selesai", Color.White, Color(0xFFB0120C), selesai); Tombol3("Saya kerjakan sekarang", Color(0xFF8E0F0A), Color.White, kerjakan); Tombol3("Ingatkan 5 menit lagi", Color(0xFF8E0F0A), Color.White, nanti)
    T("Kalau dikerjakan sekarang, Clue bertanya lagi 30 menit lagi.", 14, warna = Color.White, modifier = Modifier.padding(top = 6.dp), rata = androidx.compose.ui.text.style.TextAlign.Center)
}
@Composable private fun Tombol3(t: String, latar: Color, isi: Color, f: () -> Unit) = Box(Modifier.padding(bottom = 10.dp).fillMaxWidth().ketuk(onClick = f).background(latar, androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).heightIn(min = 60.dp).padding(12.dp), Alignment.Center) { T(t, 19, B6, isi) }
