package id.clue.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import id.clue.app.data.*
import id.clue.app.sistem.Gudang
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Panel kecil untuk mencatat dari mana saja: widget, notifikasi, panel cepat, atau tombol tambah. */
class CatatActivity : ComponentActivity() {
    private var cara by mutableStateOf(SUARA)
    private var ke by mutableIntStateOf(0)
    private var isian = Isian()
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); amankan(); muat(i); ke++ }
    override fun onStart() { super.onStart(); Gudang.ubah(this, false) { it.copy(terakhirDibuka = System.currentTimeMillis()) } }
    /** Pindah ke aplikasi lain tidak membuang yang sudah ditulis. */
    override fun onStop() { if (!isFinishing) amankan(); super.onStop() }

    private fun muat(i: Intent) { cara = i.getStringExtra(CARA) ?: SUARA; val id = i.getLongExtra(DRAF, 0); isian = Isian(Gudang.kini.draf.firstOrNull { it.id == id }) }
    private fun amankan(): Boolean {
        val x = isian.kini?.copy(id = isian.id, pada = System.currentTimeMillis()) ?: return false
        val foto = isian.berkasFoto?.takeIf { it.exists() }?.let { f -> f.copyTo(File(Gudang.folderFoto(this), f.name), true).name }
        val d = Gudang.ubah(this, false) { it.simpanDraf(x.copy(foto = foto ?: x.foto)) }
        isian.id = d.draf.first().id
        return true
    }
    private fun tutup(t: String?) {
        if (t == null) { if (amankan()) Toast.makeText(this, "Belum disimpan. Ada di Beranda, bisa dilanjutkan nanti.", Toast.LENGTH_LONG).show() }
        else {
            if (isian.id != 0L) { Gudang.kini.draf.firstOrNull { it.id == isian.id }?.foto?.let { File(Gudang.folderFoto(this), it).delete() }; Gudang.ubah(this, false) { it.copy(draf = it.draf.filter { x -> x.id != isian.id }) } }
            Toast.makeText(this, t, Toast.LENGTH_LONG).show()
        }
        isian = Isian(); finish()
    }
    override fun onCreate(s: Bundle?) {
        super.onCreate(s); tepi(true); Gudang.siap(this); muat(intent)
        val nav = Nav()
        setContent { val d by Gudang.data.collectAsState(); Tema(d) { CompositionLocalProvider(LocalNav provides nav) {
            BackHandler { if (nav.lembar != null) nav.lembar = null else tutup(null) }
            Box(Modifier.fillMaxSize()) { key(ke) { PanelCatat(d, cara, { cara = it }, isian) { t -> tutup(t) } }; WadahLembar(nav) }
        } } }
    }
    companion object {
        const val SUARA = "suara"; const val FOTO = "foto"; const val KETIK = "ketik"; const val UANG = "uang"; private const val CARA = "cara"; private const val DRAF = "draf"
        fun niat(c: Context, cara: String, draf: Long = 0): Intent = Intent(c, CatatActivity::class.java).putExtra(CARA, cara).putExtra(DRAF, draf).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

/** Isi panel yang belum disimpan. Panel memperbaruinya terus, jendela menyimpannya sebagai draf kalau ditutup. */
class Isian(val awal: Draf? = null) { var kini: Draf? = null; var berkasFoto: File? = null; var id = awal?.id ?: 0L }

@Composable
fun PanelCatat(d: Data, cara: String, ganti: (String) -> Unit, isian: Isian = remember { Isian() }, tutup: (String?) -> Unit) {
    var teks by remember { mutableStateOf(isian.awal?.teks.orEmpty()) }
    fun catat(x: Draf?, foto: File? = null) { isian.kini = x ?: if (teks.isNotBlank() && !Penjawab.pertanyaan(teks)) Draf(0, CatatActivity.KETIK, 0, teks) else null; isian.berkasFoto = foto }
    val masuk = remember { MutableTransitionState(false).apply { targetState = true } }
    val geser by rememberTransition(masuk, "panel").animateFloat({ spring(.85f, 420f) }, label = "y") { if (it) 0f else 1f }
    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Tutup") { if (isian.kini == null) tutup(null) }.systemBarsPadding().imePadding(), Alignment.BottomCenter) {
        Column(Modifier.graphicsLayerY(geser).padding(10.dp).widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(c.latar).clickable(remember { MutableInteractionSource() }, null, enabled = false) {}.verticalScroll(rememberScrollState()).padding(18.dp)) {
            when (cara) {
                CatatActivity.FOTO -> PanelFoto(d, isian.awal?.foto, { f -> catat(f?.let { Draf(0, CatatActivity.FOTO, 0, foto = it.name) }, f) }, { ganti(CatatActivity.SUARA) }, tutup)
                CatatActivity.UANG -> PanelUang(d, isian.awal?.takeIf { it.cara == CatatActivity.UANG }, { catat(it) }, tutup)
                else -> PanelKalimat(d, cara == CatatActivity.SUARA, teks, { teks = it }, { catat(null) }, ganti, tutup)
            }
        }
    }
}
private fun Modifier.graphicsLayerY(b: Float) = this.then(Modifier.offset { androidx.compose.ui.unit.IntOffset(0, (b * 1400).toInt()) })

@Composable
private fun Kepala(judul: String, tutup: () -> Unit) = Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    T(judul, 20, B7, modifier = Modifier.weight(1f))
    Box(Modifier.size(44.dp).ketuk("Tutup", onClick = tutup), Alignment.Center) { Box(Modifier.size(32.dp).background(c.isi, CircleShape), Alignment.Center) { Gambar(Ikon.TUTUP, c.teks2, 14.dp, 3f) } }
}

@Composable
private fun PanelKalimat(d: Data, suara: Boolean, teks: String, ubah: (String) -> Unit, catat: () -> Unit, ganti: (String) -> Unit, tutup: (String?) -> Unit) {
    val k = LocalContext.current
    val terkini by rememberUpdatedState(teks)
    val p = rememberPendengar { ubah((terkini.trim() + if (terkini.isBlank()) it else ", $it").trim()) }
    val izin = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) p.mulai() else ganti(CatatActivity.KETIK) }
    fun dengar() { if (p.diizinkan()) p.mulai() else izin.launch(Manifest.permission.RECORD_AUDIO) }
    LaunchedEffect(suara) { if (suara) { if (teks.isBlank()) dengar() } else p.lepas() }
    SideEffect(catat)
    val penuh = if (p.mendengar && p.sementara.isNotEmpty()) (if (teks.isBlank()) "" else "$teks, ") + p.sementara else teks
    var isi by remember { mutableStateOf<List<Tebakan>>(emptyList()) }
    val tanya = !p.mendengar && Penjawab.pertanyaan(penuh)
    LaunchedEffect(penuh) { isi = if (Penjawab.pertanyaan(penuh)) emptyList() else Pembaca.baca(penuh, d) }
    Kepala(if (p.mendengar) "Mendengarkan" else if (suara) "Ucapkan" else "Ketik") { tutup(null) }
    if (p.mendengar) T(penuh.ifBlank { "Contoh: beli obat 45 ribu pakai tunai, besok jam 8 perpanjang SIM" }, 21, if (penuh.isBlank()) B4 else B6, if (penuh.isBlank()) c.teks2 else c.teks)
    else Kolom(teks, "Contoh: kopi 20 ribu pakai gopay", Modifier.fillMaxWidth().padding(vertical = 4.dp), 21, B6, satuBaris = false, fokus = !suara, ubah = ubah)
    p.galat?.let { T(it, 15, warna = c.merahTeks, modifier = Modifier.padding(top = 8.dp)) }
    Spacer(Modifier.height(12.dp))
    if (tanya) { KartuJawaban(d, penuh, suara); Spacer(Modifier.height(10.dp)) }
    isi.forEachIndexed { i, t -> KartuTebakan(d, t, { isi = isi.toMutableList().apply { removeAt(i) } }) { b -> isi = isi.toMutableList().apply { set(i, b) } } }
    if (isi.isNotEmpty() && !p.mendengar) T("Ditebak Clue. Ketuk kalau ada yang salah.", 13, warna = c.teks2, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
    if (p.mendengar) Gelombang(p.keras)
    Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(10.dp)) {
        if (p.mendengar) Tombol("Selesai bicara", Modifier.weight(1f)) { p.berhenti() }
        else {
            if (tanya) Tombol("Selesai", Modifier.weight(1f)) { ubah(""); tutup("Dijawab dari catatan Anda") }
            else Tombol(if (isi.size > 1) "Simpan ${isi.size} hal" else "Simpan", Modifier.weight(1f), aktif = isi.isNotEmpty()) { val x = Gudang.ubah(k) { it.simpanTebakan(isi, System.currentTimeMillis()) }; tutup("Tersimpan: " + isi.joinToString("; ") { it.ringkas(x) }) }
            Kotak(Ikon.MIKROFON, "Ucapkan") { if (suara) dengar() else ganti(CatatActivity.SUARA) }
            if (suara) Kotak(Ikon.PAPAN, "Ketik") { ganti(CatatActivity.KETIK) } else Kotak(Ikon.KAMERA, "Foto") { ganti(CatatActivity.FOTO) }
        }
    }
}

@Composable private fun Kotak(ikon: String, nama: String, f: () -> Unit) = Box(Modifier.size(52.dp, 50.dp).semantics { contentDescription = nama }.ketuk(onClick = f).background(c.isi, RoundedCornerShape(12.dp)), Alignment.Center) { Gambar(ikon, c.biru, 24.dp) }

@Composable
private fun Gelombang(keras: Float) {
    val w = rememberInfiniteTransition(label = "g"); val f by w.animateFloat(0f, 6.2832f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "f"); val v by animateFloatAsState(keras, label = "v"); val b = c.biru
    Canvas(Modifier.fillMaxWidth().height(72.dp).padding(vertical = 8.dp)) {
        val n = 19; val j = 11.dp.toPx(); val x0 = size.width / 2 - j * (n - 1) / 2
        repeat(n) { i -> val tengah = 1f - kotlin.math.abs(i - 9) / 11f; val t = size.height * (.12f + (.12f + .76f * v) * tengah * (.6f + .4f * kotlin.math.sin(f + i * .9f)))
            drawLine(b, androidx.compose.ui.geometry.Offset(x0 + i * j, (size.height - t) / 2), androidx.compose.ui.geometry.Offset(x0 + i * j, (size.height + t) / 2), 5.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round) }
    }
}

@Composable private fun Keping(teks: String, f: () -> Unit) = Box(Modifier.ketuk(onClick = f).heightIn(min = 44.dp), Alignment.Center) { T(teks, 15, B6, c.biru, Modifier.background(c.isi, RoundedCornerShape(9.dp)).padding(11.dp, 7.dp), 1) }

private fun Nav.isiTeks(judul: String, awal: String, hasil: (String) -> Unit) { lembar = { var t by remember { mutableStateOf(awal) }; JudulLembar(judul) { lembar = null; if (t.isNotBlank()) hasil(t.trim()) }; Kartu { BarisIsi(t, judul, fokus = true) { t = it } } } }
private fun Nav.isiUang(awal: Long, hasil: (Long) -> Unit) { lembar = { var n by remember { mutableLongStateOf(awal) }; JudulLembar("Jumlah") { lembar = null; if (n > 0) hasil(n) }; KolomUang(n, "Jumlah", Modifier.fillMaxWidth().padding(vertical = 20.dp), 34, B7, TextAlign.Center, true) { n = it } } }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KartuTebakan(d: Data, t: Tebakan, buang: () -> Unit, ubah: (Tebakan) -> Unit) {
    val nav = LocalNav.current
    val (jenis, ikon, warna) = when (t) { is Tebakan.Uang -> Triple(if (t.masuk) "Uang masuk" else "Uang keluar", Ikon.TUNAI, c.hijau); is Tebakan.Ingat -> Triple("Pengingat", Ikon.LONCENG, c.merah); is Tebakan.Tulis -> Triple("Catatan", Ikon.CATATAN, c.kuning) }
    val judul = when (t) { is Tebakan.Uang -> t.nama; is Tebakan.Ingat -> t.judul; is Tebakan.Tulis -> t.judul }
    Kartu(Modifier.padding(bottom = 10.dp)) {
        Row(Modifier.padding(start = 14.dp, top = 10.dp, end = 4.dp)) {
            Lencana(ikon, warna, ukuran = 34.dp); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).ketuk { nav.isiTeks("Judul", judul) { s -> ubah(when (t) { is Tebakan.Uang -> t.copy(nama = s); is Tebakan.Ingat -> t.copy(judul = s); is Tebakan.Tulis -> t.copy(judul = s) }) } }) { T(jenis, 13, B6, c.teks2); T(judul, 18, B6)
                if (t is Tebakan.Tulis && t.isi.isNotBlank() && t.isi != judul) T(t.isi, 15, warna = c.teks2, maks = 3); if (t is Tebakan.Ingat && t.alasan.isNotBlank()) T(t.alasan, 15, warna = c.teks2) }
            Box(Modifier.size(44.dp).ketuk("Buang $judul", onClick = buang), Alignment.Center) { Gambar(Ikon.TUTUP, c.teks2, 14.dp) }
        }
        FlowRow(Modifier.padding(start = 60.dp, end = 10.dp, bottom = 8.dp), Arrangement.spacedBy(7.dp)) {
            when (t) {
                is Tebakan.Uang -> {
                    Keping(rupiah(t.jumlah)) { nav.isiUang(t.jumlah) { ubah(t.copy(jumlah = it)) } }
                    Keping(d.dompet.firstOrNull { it.id == t.dompet }?.nama ?: "Dompet") { nav.pilih("Dompet", d.dompet.map { it.nama }, d.dompet.indexOfFirst { it.id == t.dompet }) { ubah(t.copy(dompet = d.dompet[it].id)) } }
                    Keping(t.kategori) { val x = if (t.masuk) kategoriMasuk else d.katKeluar; nav.pilih("Kategori", x, x.indexOf(t.kategori)) { ubah(t.copy(kategori = x[it])) } }
                    Keping(t.waktu.hari().akrab()) { nav.pilihTanggal("Tanggal", t.waktu.hari()) { h -> ubah(t.copy(waktu = t.waktu.waktuLokal().let { h.pada(it.hour * 60 + it.minute) })) } }
                    Keping("Jadikan pengingat") { ubah(Tebakan.Ingat(t.nama, rupiah(t.jumlah), LocalDate.now().plusDays(1).pada(540), Tingkat.BIASA, Ulang.TIDAK)) }
                }
                is Tebakan.Ingat -> {
                    if (t.tempat != null) Keping((if (t.saatPergi) "Pergi dari " else "Tiba di ") + (d.tempat.firstOrNull { it.id == t.tempat }?.nama ?: "tempat")) { ubah(t.copy(tempat = null)) }
                    else Keping(t.waktu?.akrab() ?: "Pilih waktu") { nav.pilihWaktu(t.waktu) { ubah(t.copy(waktu = it)) } }
                    Keping(t.tingkat.label) { nav.pilih("Seberapa penting", Tingkat.entries.map { it.label }, t.tingkat.ordinal) { ubah(t.copy(tingkat = Tingkat.entries[it])) } }
                    if (t.waktu != null) Keping(if (t.ulang == Ulang.TIDAK) "Sekali" else ulangTeks(t.ulang, t.tiap, t.hari)) { nav.pilihUlang(t.ulang, t.tiap, t.hari) { u, n, h -> var w = t.waktu.waktuLokal(); if (u == Ulang.MINGGUAN && h != 0) while (h shr (w.dayOfWeek.value - 1) and 1 == 0) w = w.plusDays(1); ubah(t.copy(ulang = u, tiap = n, hari = h, waktu = w.milis())) } }
                    Keping("Jadikan catatan") { ubah(Tebakan.Tulis(t.judul, t.alasan)) }
                }
                is Tebakan.Tulis -> Keping("Jadikan pengingat") { ubah(Tebakan.Ingat(t.judul, if (t.isi == t.judul) "" else t.isi, null, Tingkat.BIASA, Ulang.TIDAK)) }
            }
        }
        if (t is Tebakan.Uang && !t.masuk) d.peringatanTabungan(t.dompet, t.jumlah)?.let { T(it, 13, warna = c.merahTeks, modifier = Modifier.padding(start = 60.dp, end = 14.dp, bottom = 10.dp)) }
    }
}

@Composable
private fun PanelUang(d: Data, awal: Draf?, catat: (Draf?) -> Unit, tutup: (String?) -> Unit) {
    val k = LocalContext.current; val nav = LocalNav.current
    var masuk by remember { mutableStateOf(awal?.masuk ?: false) }; var n by remember { mutableLongStateOf(awal?.jumlah ?: 0) }; var nama by remember { mutableStateOf(awal?.nama.orEmpty()) }; var kat by remember { mutableStateOf(awal?.kategori ?: "Lainnya") }
    var w by remember { mutableLongStateOf(awal?.dompet?.takeIf { x -> d.dompet.any { it.id == x } } ?: d.setelan.dompetUtama.takeIf { x -> d.dompet.any { it.id == x } } ?: d.dompet.first().id) }
    fun simpan(a: String, j: Long, g: String, m: Boolean, dompet: Long) { Gudang.ubah(k) { it.catatUang(Transaksi(0, if (m) JenisUang.MASUK else JenisUang.KELUAR, j, a.ifBlank { g }, g, dompet, null, System.currentTimeMillis())) }; tutup("Tersimpan: ${a.ifBlank { g }}, ${rupiah(j)}") }
    SideEffect { catat(if (n > 0) Draf(0, CatatActivity.UANG, 0, jumlah = n, nama = nama, kategori = kat, masuk = masuk, dompet = w) else null) }
    Kepala("Uang") { tutup(null) }
    Segmen(listOf("Keluar", "Masuk"), if (masuk) 1 else 0) { masuk = it == 1; kat = "Lainnya" }
    KolomUang(n, "Jumlah uang", Modifier.fillMaxWidth().padding(vertical = 14.dp), 36, B7, TextAlign.Center, true) { n = it }
    if (n == 0L && !masuk && d.uangCepat.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) { d.uangCepat.forEach { u -> TombolKecil("${u.nama} ${rupiahPendek(u.jumlah)}") { simpan(u.nama, u.jumlah, u.kategori, false, if (d.dompet.any { it.id == u.dompet }) u.dompet else w) } } }
    Kartu { BarisIsi(nama, "Untuk apa? (boleh kosong)") { nama = it }; Pemisah(); val x = if (masuk) kategoriMasuk else d.katKeluar; Baris("Kategori", nilai = kat, panah = true) { nav.pilih("Kategori", x, x.indexOf(kat)) { kat = x[it] } } }
    Spacer(Modifier.height(12.dp)); PilihDompet(d, w) { w = it }
    if (!masuk) d.peringatanTabungan(w, n)?.let { Kaki(it, c.merahTeks) }
    Spacer(Modifier.height(14.dp)); Tombol("Simpan", Modifier.fillMaxWidth(), aktif = n > 0) { simpan(nama.trim(), n, kat, masuk, w) }
}

/* ---------- Foto ---------- */

/** Mengecilkan foto dan menegakkannya, supaya hemat tempat dan mudah dibaca. */
internal fun siapkan(k: Context, asal: Uri): File {
    val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    k.contentResolver.openInputStream(asal)!!.use { BitmapFactory.decodeStream(it, null, b) }
    val o = BitmapFactory.Options().apply { inSampleSize = 1; while (maxOf(b.outWidth, b.outHeight) / (inSampleSize * 2) >= 1800) inSampleSize *= 2 }
    var g = k.contentResolver.openInputStream(asal)!!.use { BitmapFactory.decodeStream(it, null, o) } ?: error("Foto tidak terbaca")
    val putar = k.contentResolver.openInputStream(asal)!!.use { when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f } }
    val s = minOf(1f, 1800f / maxOf(g.width, g.height))
    if (putar != 0f || s < 1f) g = Bitmap.createBitmap(g, 0, 0, g.width, g.height, Matrix().apply { postScale(s, s); postRotate(putar) }, true)
    return File(k.cacheDir, "foto-${System.currentTimeMillis()}.jpg").also { f -> f.outputStream().use { g.compress(Bitmap.CompressFormat.JPEG, 85, it) } }
}

/** Menyatukan potongan teks yang sejajar menjadi satu baris struk. */
internal fun susunBaris(potong: List<Triple<String, Int, IntRange>>): List<String> {
    val baris = mutableListOf<MutableList<Triple<String, Int, IntRange>>>()
    for (p in potong.sortedBy { (it.third.first + it.third.last) / 2 }) {
        val t = (p.third.first + p.third.last) / 2
        val sama = baris.lastOrNull()?.takeIf { b -> b.last().third.let { t - (it.first + it.last) / 2 < (it.last - it.first) * .55f } }
        if (sama != null) sama += p else baris += mutableListOf(p)
    }
    return baris.map { b -> b.sortedBy { it.second }.joinToString(" ") { it.first } }
}

internal suspend fun bacaTeks(k: Context, f: File): List<String> = suspendCancellableCoroutine { l ->
    val a = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    a.process(InputImage.fromFilePath(k, Uri.fromFile(f))).addOnSuccessListener { t: Text -> l.resume(susunBaris(t.textBlocks.flatMap { it.lines }.mapNotNull { x -> x.boundingBox?.let { Triple(x.text, it.left, it.top..it.bottom) } })) }
        .addOnFailureListener { l.resumeWithException(it) }.addOnCompleteListener { a.close() }
}

@Composable
private fun PanelFoto(d: Data, awal: String?, catat: (File?) -> Unit, suara: () -> Unit, tutup: (String?) -> Unit) {
    val k = LocalContext.current; val lingkup = rememberCoroutineScope()
    var foto by remember { mutableStateOf<File?>(null) }; var hasil by remember { mutableStateOf<HasilFoto?>(null) }; var sibuk by remember { mutableStateOf(false) }; var galat by remember { mutableStateOf<String?>(null) }
    fun olah(u: Uri) { sibuk = true; galat = null; lingkup.launch {
        try { val f = withContext(Dispatchers.IO) { siapkan(k, u) }; val h = runCatching { PembacaFoto.baca(bacaTeks(k, f)) }.getOrElse { PembacaFoto.baca(emptyList()) }; hasil = h; foto = f } catch (e: Exception) { galat = "Foto tidak bisa dibuka. Coba foto ulang." }
        sibuk = false
    } }
    LaunchedEffect(Unit) { awal?.let { n -> File(Gudang.folderFoto(k), n).takeIf { it.exists() }?.let { olah(Uri.fromFile(it)) } } }
    SideEffect { catat(foto) }
    val galeri = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) olah(u) }
    val f = foto; val h = hasil
    if (f != null && h != null) { PeriksaFoto(d, f, h, { foto = null; hasil = null }, tutup); return }
    var boleh by remember { mutableStateOf(k.checkSelfPermission(Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
    val izin = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { boleh = it; if (!it) galat = "Kamera belum diizinkan. Anda tetap bisa memilih foto dari galeri." }
    LaunchedEffect(Unit) { if (!boleh && awal == null) izin.launch(Manifest.permission.CAMERA) }
    val pemilik = LocalLifecycleOwner.current; val kamera = remember { LifecycleCameraController(k) }
    DisposableEffect(boleh) { if (boleh) runCatching { kamera.bindToLifecycle(pemilik) }.onFailure { galat = "Kamera tidak bisa dibuka. Pilih foto dari galeri." }; onDispose { kamera.unbind() } }
    Kepala("Foto") { tutup(null) }
    Box(Modifier.fillMaxWidth().aspectRatio(.95f).clip(RoundedCornerShape(18.dp)).background(Color(0xFF1C1C1E)), Alignment.Center) {
        if (boleh) AndroidView({ PreviewView(it).apply { controller = kamera; implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }, Modifier.fillMaxSize())
        else Tombol("Izinkan kamera", Modifier.width(200.dp)) { izin.launch(Manifest.permission.CAMERA) }
        if (sibuk) T("Membaca foto", 17, B6, Color.White, Modifier.background(Color.Black.copy(alpha = .65f), CircleShape).padding(18.dp, 10.dp))
    }
    T(galat ?: "Struk, tagihan, atau letak barang", 16, B6, if (galat != null) c.merahTeks else c.teks, Modifier.fillMaxWidth().padding(vertical = 14.dp), rata = TextAlign.Center)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        Kotak(Ikon.FOTO, "Pilih dari galeri") { galeri.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        Box(Modifier.size(78.dp).semantics { contentDescription = "Ambil foto" }.ketuk(aktif = boleh && !sibuk) {
            sibuk = true; val t = File(k.cacheDir, "kamera.jpg")
            runCatching { kamera.takePicture(ImageCapture.OutputFileOptions.Builder(t).build(), k.mainExecutor, object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(r: ImageCapture.OutputFileResults) = olah(Uri.fromFile(t))
                override fun onError(e: ImageCaptureException) { sibuk = false; galat = "Foto gagal diambil. Coba lagi." }
            }) }.onFailure { sibuk = false; galat = "Kamera belum siap. Coba lagi." }
        }.border(4.dp, c.biru, CircleShape), Alignment.Center) { Box(Modifier.size(62.dp).background(c.biru, CircleShape)) }
        Kotak(Ikon.MIKROFON, "Ucapkan", suara)
    }
}

@Composable
fun PeriksaFoto(d: Data, f: File, h: HasilFoto, ulang: () -> Unit, tutup: (String?) -> Unit) {
    val k = LocalContext.current; val nav = LocalNav.current; val hari = LocalDate.now()
    var jenis by remember { mutableIntStateOf(if (h.tagihan) 1 else if (h.total != null) 0 else 2) }
    var jumlah by remember { mutableLongStateOf(h.total ?: 0) }; var nama by remember { mutableStateOf(h.toko) }; var barang by remember { mutableStateOf("") }
    var dompet by remember { mutableLongStateOf(d.setelan.dompetUtama.takeIf { x -> d.dompet.any { it.id == x } } ?: d.dompet.first().id) }
    var kat by remember { mutableStateOf("Makan dan belanja") }; var tgl by remember { mutableStateOf(h.tanggal?.takeIf { it <= hari } ?: hari) }; var tempo by remember { mutableStateOf(h.jatuhTempo ?: hari.plusDays(7)) }
    var simpanFoto by remember { mutableStateOf(true) }; var bulanan by remember { mutableStateOf(true) }
    val g by produceState<Bitmap?>(null, f) { value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(f.path) } }
    fun simpan() {
        val kini = System.currentTimeMillis(); val file = if (simpanFoto || jenis == 2) f.name.also { f.copyTo(File(Gudang.folderFoto(k), it), true) } else null
        val pesan = when (jenis) {
            0 -> { val n = nama.ifBlank { "Belanja" }; Gudang.ubah(k) { it.catatUang(Transaksi(0, JenisUang.KELUAR, jumlah, n, kat, dompet, null, if (tgl == hari) kini else tgl.pada(720), file)) }; "$n, ${rupiah(jumlah)}" }
            1 -> { val n = nama.ifBlank { "Tagihan" }; val ingat = maxOf(tempo.minusDays(1), hari).pada(540).let { if (it > kini) it else kini + 3_600_000 }
                // Tagihan dan pengingatnya terhubung: "Sudah bayar" sekaligus mencatat uangnya.
                Gudang.ubah(k) { x -> val y = x.simpanRutin(UangRutin(0, n, jumlah, dompet = dompet, ulang = if (bulanan) Ulang.BULANAN else Ulang.TIDAK, berikut = tempo.pada(540), ingatkanSehariSebelum = false))
                    val z = y.simpanPengingat(Pengingat(0, "Bayar $n", "${rupiah(jumlah)}, jatuh tempo ${tempo.pendek()}", ingat, Tingkat.PENTING, tagihan = y.nomor), kini)
                    if (file != null) z.simpanCatatan(Catatan(0, "Tagihan $n", h.teks, foto = file), kini) else z }; "Bayar $n, ${ingat.akrab()}" }
            else -> { val n = barang.trim().ifBlank { "Foto ${hari.pendek()}" }; Gudang.ubah(k) { it.simpanCatatan(Catatan(0, n, h.teks, foto = file), kini) }; n }
        }
        tutup("Tersimpan: $pesan")
    }
    Kepala("Periksa") { tutup(null) }
    g?.let { Image(it.asImageBitmap(), "Foto yang diambil", Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop) }
    Spacer(Modifier.height(12.dp)); Segmen(listOf("Struk", "Tagihan", "Barang"), jenis) { jenis = it }; Spacer(Modifier.height(12.dp))
    if (jenis == 2) { Kartu { BarisIsi(barang, "Ini apa, dan ditaruh di mana?", satuBaris = false) { barang = it } }; Kaki("Contoh: kunci cadangan di laci kerja. Nanti mudah dicari di Catatan.") }
    else {
        KolomUang(jumlah, "Jumlah", Modifier.fillMaxWidth().padding(vertical = 6.dp), 32, B7, TextAlign.Center) { jumlah = it }
        if (h.total == null) T("Jumlahnya tidak terbaca. Tulis sendiri.", 14, warna = c.merahTeks, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), rata = TextAlign.Center)
        Kartu {
            BarisIsi(nama, if (jenis == 0) "Nama toko" else "Nama tagihan") { nama = it }; Pemisah()
            Baris(if (jenis == 0) "Bayar pakai" else "Dibayar dari", nilai = d.dompet.firstOrNull { it.id == dompet }?.nama, panah = true) { nav.pilih("Dompet", d.dompet.map { it.nama }, d.dompet.indexOfFirst { it.id == dompet }) { dompet = d.dompet[it].id } }; Pemisah()
            if (jenis == 0) { Baris("Kategori", nilai = kat, panah = true) { nav.pilih("Kategori", d.katKeluar, d.katKeluar.indexOf(kat)) { kat = d.katKeluar[it] } }; Pemisah(); Baris("Tanggal", nilai = tgl.akrab(), panah = true) { nav.pilihTanggal("Tanggal", tgl) { tgl = it } } }
            else { Baris("Jatuh tempo", nilai = tempo.akrab(), panah = true) { nav.pilihTanggal("Jatuh tempo", tempo) { tempo = it } }; Pemisah(); BarisSaklar("Ulangi setiap bulan", bulanan, ket = "Clue bertanya \"Sudah bayar?\" tiap bulan") { bulanan = it } }
            Pemisah(); BarisSaklar("Simpan fotonya", simpanFoto) { simpanFoto = it }
        }
        if (jenis == 0 && h.rincian.isNotEmpty()) { Label("Terbaca dari struk"); Kartu { h.rincian.take(30).forEachIndexed { i, (a, b) -> if (i > 0) Pemisah(); Baris(a, nilai = rupiah(b)) } } }
        if (jenis == 1) Kaki("Diingatkan sehari sebelum jatuh tempo, lalu diulang sampai dijawab. Setelah ditandai sudah bayar, uangnya langsung tercatat.")
        d.peringatanTabungan(dompet, jumlah)?.let { if (jenis == 0) Kaki(it, c.merahTeks) }
    }
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Tombol("Foto ulang", Modifier.weight(1f), kedua = true, onClick = ulang); Tombol("Simpan", Modifier.weight(1f), aktif = jenis == 2 || jumlah > 0, onClick = ::simpan) }
}
