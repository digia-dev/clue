package id.clue.app.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import id.clue.app.data.*
import java.time.LocalDate

sealed interface Layar {
    /** Lembar modal naik dari bawah, layar biasa masuk dari kanan. */
    val modal: Boolean get() = false
    data object Utama : Layar
    data object Pengaturan : Layar
    data object AntiLupa : Layar
    data object WidgetAtur : Layar
    data object EmailAtur : Layar
    data object Laporan : Layar
    data object KalenderAtur : Layar
    data object SemuaTransaksi : Layar
    data class RincianDompet(val id: Long) : Layar
    data object Cari : Layar
    data object KategoriAtur : Layar
    data object UsulanUang : Layar
    data object OrangAtur : Layar
    data object TempatAtur : Layar
    data object CadanganAtur : Layar
    data object Mulai : Layar { override val modal get() = true }
    data object Pagi : Layar { override val modal get() = true }
    data object Malam : Layar { override val modal get() = true }
    data object Pindah : Layar { override val modal get() = true }
    data class UbahPengingat(val id: Long) : Layar { override val modal get() = true }
    data class UbahUang(val id: Long) : Layar { override val modal get() = true }
    data class UbahDompet(val id: Long) : Layar { override val modal get() = true }
    data class UbahTabungan(val id: Long, val jenis: JenisTabungan? = null) : Layar { override val modal get() = true }
    data class UbahRutin(val id: Long) : Layar { override val modal get() = true }
    data class UbahCatatan(val id: Long, val rutin: Boolean = false) : Layar { override val modal get() = true }
}

class Pesan(val teks: String, val aksi: String? = null, val kerjakan: () -> Unit = {})

class Nav {
    val tumpukan = mutableStateListOf<Layar>(Layar.Utama)
    var maju by mutableStateOf(true); private set
    var tab by mutableIntStateOf(0)
    var bagianUang by mutableIntStateOf(0)
    var lembar by mutableStateOf<(@Composable () -> Unit)?>(null)
    var pesan by mutableStateOf<Pesan?>(null)
    val atas: Layar get() = tumpukan.last()
    /** Isian yang sedang ditulis, supaya tidak hilang saat membuka layar lain di atasnya. */
    private val isian = HashMap<Layar, MutableState<*>>()
    @Suppress("UNCHECKED_CAST") fun <X> isian(l: Layar, awal: () -> X): MutableState<X> = isian.getOrPut(l) { mutableStateOf(awal()) } as MutableState<X>
    fun buka(l: Layar) { if (atas != l) { maju = true; tumpukan.add(l) } }
    fun kembali() { if (tumpukan.size > 1) { maju = false; isian.remove(tumpukan.removeAt(tumpukan.lastIndex)) } }
    fun keUtama(t: Int = tab) { maju = false; lembar = null; tab = t; isian.clear(); while (tumpukan.size > 1) tumpukan.removeAt(tumpukan.lastIndex) }
}
val LocalNav = staticCompositionLocalOf<Nav> { error("Nav") }

@Composable
fun Perpindahan(nav: Nav, isi: @Composable (Layar) -> Unit) {
    val lembut = CubicBezierEasing(.32f, .72f, 0f, 1f)
    AnimatedContent(nav.atas, Modifier.fillMaxSize(), {
        val l = if (nav.maju) targetState else initialState
        val m = tween<IntOffset>(420, easing = lembut)
        (if (l.modal) if (nav.maju) slideInVertically(m) { it } togetherWith fadeOut(tween(420), .6f) else fadeIn(tween(300), .6f) togetherWith slideOutVertically(m) { it }
        else if (nav.maju) slideInHorizontally(m) { it } togetherWith slideOutHorizontally(m) { -it / 3 } else slideInHorizontally(m) { -it / 3 } togetherWith slideOutHorizontally(m) { it })
            .apply { targetContentZIndex = if (nav.maju) 1f else -1f }
    }, label = "layar") { l -> Box(Modifier.fillMaxSize().background(c.latar)) { isi(l) } }
}

/** Lembar kecil dari bawah untuk pilihan, tanggal, dan jam. */
@Composable
fun WadahLembar(nav: Nav) {
    val kini = nav.lembar
    var isi by remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
    if (kini != null) isi = kini
    AnimatedVisibility(kini != null, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .35f)).clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Tutup") { nav.lembar = null })
    }
    AnimatedVisibility(kini != null, enter = slideInVertically(spring(.86f, 380f)) { it }, exit = slideOutVertically(tween(260)) { it }) {
        Box(Modifier.fillMaxSize().imePadding(), Alignment.BottomCenter) {
            var geser by remember { mutableFloatStateOf(0f) }
            Column(
                Modifier.offset { IntOffset(0, geser.toInt()) }.navigationBarsPadding().padding(10.dp).widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(c.latar)
                    .clickable(remember { MutableInteractionSource() }, null, enabled = false) {}
                    .draggable(rememberDraggableState { geser = (geser + it).coerceAtLeast(0f) }, Orientation.Vertical, onDragStopped = { v -> if (geser > 160 || v > 1200) nav.lembar = null else geser = 0f })
                    .padding(18.dp),
            ) { key(isi) { isi?.invoke() } }
        }
    }
}

@Composable
fun JudulLembar(teks: String, kanan: String = "Selesai", onKanan: () -> Unit) {
    val nav = LocalNav.current
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        T("Batal", warna = c.biru, modifier = Modifier.ketuk { nav.lembar = null }.padding(vertical = 8.dp))
        T(teks, tebal = B6)
        T(kanan, tebal = B6, warna = c.biru, modifier = Modifier.ketuk(onClick = onKanan).padding(vertical = 8.dp))
    }
}

fun Nav.pilih(judul: String, pilihan: List<String>, kini: Int, hasil: (Int) -> Unit) {
    lembar = {
        T(judul, 20, B6, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
        LazyColumn(Modifier.heightIn(max = 440.dp).clip(RoundedCornerShape(12.dp)).background(c.kartu)) {
            items(pilihan.size) { i ->
                Baris(pilihan[i], belakang = { if (i == kini) Gambar(Ikon.CENTANG, c.biru, 20.dp, 2.6f) }) { lembar = null; hasil(i) }
                if (i < pilihan.lastIndex) Pemisah()
            }
        }
    }
}

fun Nav.pilihJam(judul: String, menit: Int, hasil: (Int) -> Unit) {
    lembar = {
        var j by remember { mutableIntStateOf(menit / 60) }
        var m by remember { mutableIntStateOf(menit % 60) }
        JudulLembar(judul) { lembar = null; hasil(j * 60 + m) }
        Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) {
            Roda((0..23).map { "%02d".format(it) }, j, Modifier.width(100.dp)) { j = it }
            T(".", 24, B6, modifier = Modifier.padding(horizontal = 8.dp))
            Roda((0..59).map { "%02d".format(it) }, m, Modifier.width(100.dp)) { m = it }
        }
    }
}

/** Kalender sebulan. Mengetuk tanggal langsung memilihnya. */
fun Nav.pilihTanggal(judul: String, kini: LocalDate, hasil: (LocalDate) -> Unit) {
    lembar = {
        val n = LocalDate.now()
        var bulan by remember { mutableStateOf(kini.withDayOfMonth(1)) }
        var roda by remember { mutableStateOf(false) }
        fun jadi(x: LocalDate) { lembar = null; hasil(x) }
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            T(judul, 20, B6, modifier = Modifier.padding(start = 4.dp)); T("Batal", warna = c.biru, modifier = Modifier.ketuk { lembar = null }.padding(8.dp))
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
            listOf("Hari ini" to n, "Besok" to n.plusDays(1), "Lusa" to n.plusDays(2)).forEach { (a, x) -> TombolKecil(a, Modifier.weight(1f)) { jadi(x) } }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).ketuk("Pilih bulan dan tahun") { roda = !roda }.heightIn(min = 48.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                T("${namaBulan[bulan.monthValue - 1]} ${bulan.year}", 18, B6); Gambar(Ikon.PANAH, c.biru, 16.dp, 2.8f, Modifier.padding(start = 6.dp).graphicsLayer { rotationZ = if (roda) 90f else 0f })
            }
            Box(Modifier.size(48.dp).ketuk("Bulan sebelumnya") { bulan = bulan.minusMonths(1) }, Alignment.Center) { Gambar(Ikon.PANAH, c.biru, 22.dp, 2.6f, Modifier.graphicsLayer { rotationZ = 180f }) }
            Box(Modifier.size(48.dp).ketuk("Bulan berikutnya") { bulan = bulan.plusMonths(1) }, Alignment.Center) { Gambar(Ikon.PANAH, c.biru, 22.dp, 2.6f) }
        }
        if (roda) {
            val tahun = remember { (minOf(n.year - 5, bulan.year)..maxOf(n.year + 15, bulan.year)).toList() }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                Roda(namaBulan, bulan.monthValue - 1, Modifier.weight(1.6f)) { bulan = bulan.withMonth(it + 1) }
                Roda(tahun.map { "$it" }, tahun.indexOf(bulan.year), Modifier.weight(1f)) { bulan = bulan.withYear(tahun[it]) }
            }
            Spacer(Modifier.height(8.dp)); Tombol("Lihat tanggalnya", Modifier.fillMaxWidth(), kedua = true) { roda = false }
        } else {
            Row(Modifier.fillMaxWidth()) { namaHari.forEach { h -> Box(Modifier.weight(1f).height(28.dp), Alignment.Center) { T(h.take(3), 13, B5, c.teks2, maks = 1, asli = true) } } }
            val geser = bulan.dayOfWeek.value - 1; val banyak = bulan.lengthOfMonth()
            // Selalu enam baris, supaya lembarnya tidak naik turun saat ganti bulan.
            repeat(6) { b -> Row(Modifier.fillMaxWidth()) { repeat(7) { k ->
                val i = b * 7 + k - geser + 1
                Box(Modifier.weight(1f).height(44.dp), Alignment.Center) { if (i in 1..banyak) {
                    val x = bulan.withDayOfMonth(i); val pilih = x == kini
                    Box(Modifier.size(44.dp).semantics { contentDescription = x.panjang(); selected = pilih }.ketuk { jadi(x) }.padding(2.dp).background(if (pilih) c.biru else Color.Transparent, CircleShape), Alignment.Center) {
                        T("$i", 18, if (pilih || x == n) B6 else B4, if (pilih) Color.White else if (x == n) c.biru else c.teks, Modifier.clearAndSetSemantics { }, 1)
                    }
                } }
            } } }
        }
    }
}

/** Pilihan ulangan: yang umum satu ketukan, hari tertentu dan "tiap beberapa" lewat lembar kedua. */
fun Nav.pilihUlang(ulang: Ulang, tiap: Int, hari: Int, hasil: (Ulang, Int, Int) -> Unit) {
    val kerja = ulang == Ulang.MINGGUAN && hari == HARI_KERJA
    val kini = when { ulang == Ulang.TIDAK -> 0; kerja -> 2; ulang == Ulang.MINGGUAN && hari != 0 -> 6; tiap > 1 -> 7; ulang == Ulang.HARIAN -> 1; ulang == Ulang.MINGGUAN -> 3; ulang == Ulang.BULANAN -> 4; else -> 5 }
    pilih("Ulangi", listOf("Tidak", "Setiap hari", "Senin sampai Jumat", "Setiap minggu", "Setiap bulan", "Setiap tahun", "Pilih hari", "Tiap beberapa hari atau minggu"), kini) { i ->
        when (i) {
            0 -> hasil(Ulang.TIDAK, 1, 0); 1 -> hasil(Ulang.HARIAN, 1, 0); 2 -> hasil(Ulang.MINGGUAN, 1, HARI_KERJA); 3 -> hasil(Ulang.MINGGUAN, 1, 0); 4 -> hasil(Ulang.BULANAN, 1, 0); 5 -> hasil(Ulang.TAHUNAN, 1, 0)
            6 -> lembar = {
                var h by remember { mutableIntStateOf(if (ulang == Ulang.MINGGUAN) hari else 0) }
                JudulLembar("Hari apa saja?") { if (h != 0) { lembar = null; hasil(Ulang.MINGGUAN, 1, h) } }
                Kartu { namaHari.forEachIndexed { n, x -> if (n > 0) Pemisah(); Baris(x, belakang = { if (h shr n and 1 == 1) Gambar(Ikon.CENTANG, c.biru, 20.dp, 2.6f) }) { h = h xor (1 shl n) } } }
            }
            else -> lembar = {
                var n by remember { mutableIntStateOf(tiap.coerceAtLeast(2)) }; var u by remember { mutableIntStateOf(if (ulang == Ulang.TIDAK || hari != 0) 0 else ulang.ordinal - 1) }
                JudulLembar("Setiap berapa?") { lembar = null; hasil(Ulang.entries[u + 1], n, 0) }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { Roda((1..60).map { "$it" }, n - 1, Modifier.weight(1f)) { n = it + 1 }; Roda(listOf("hari", "minggu", "bulan", "tahun"), u, Modifier.weight(1.4f)) { u = it } }
                T(ulangTeks(Ulang.entries[u + 1], n), 16, warna = c.teks2, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
            }
        }
    }
}

fun Nav.yakin(tanya: String, ket: String, ya: String, lakukan: () -> Unit) {
    lembar = {
        T(tanya, 20, B6, modifier = Modifier.padding(horizontal = 4.dp))
        T(ket, 15, warna = c.teks2, modifier = Modifier.padding(4.dp, 6.dp, 4.dp, 18.dp))
        Tombol(ya, Modifier.fillMaxWidth(), warna = c.merah) { lembar = null; lakukan() }
        Spacer(Modifier.height(10.dp))
        Tombol("Batal", Modifier.fillMaxWidth(), kedua = true) { lembar = null }
    }
}

/** Halaman dengan judul besar yang mengecil ke bilah atas saat digulir. */
@Composable
fun Halaman(judul: String, atasJudul: String? = null, kembali: String? = null, kanan: String? = null, onKanan: () -> Unit = {}, bawah: Dp = 40.dp, tombol: (@Composable RowScope.() -> Unit)? = null, isi: LazyListScope.() -> Unit) {
    val nav = LocalNav.current
    val s = rememberLazyListState()
    val kecil by remember { derivedStateOf { s.firstVisibleItemIndex > 0 || s.firstVisibleItemScrollOffset > 90 } }
    val a by animateFloatAsState(if (kecil) 1f else 0f, label = "bilah")
    val latar = c.latar; val garis = c.garis
    Column(Modifier.fillMaxSize().imePadding()) {
        Box(Modifier.fillMaxWidth().drawBehind { drawLine(garis.copy(alpha = a), Offset(0f, size.height), Offset(size.width, size.height), 1f) }.statusBarsPadding().height(48.dp).padding(horizontal = 16.dp)) {
            if (kembali != null) Row(Modifier.align(Alignment.CenterStart).ketuk { nav.kembali() }.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                Gambar(Ikon.PANAH, c.biru, 22.dp, 2.6f, Modifier.offset(x = (-6).dp).graphicsLayer { rotationZ = 180f }); T(kembali, warna = c.biru)
            }
            T(judul, tebal = B6, modifier = Modifier.align(Alignment.Center).graphicsLayer { alpha = a }.clearAndSetSemantics { })
            if (kanan != null || tombol != null) Row(Modifier.align(Alignment.CenterEnd).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                tombol?.invoke(this)
                if (kanan != null) Box(Modifier.ketuk(onClick = onKanan).fillMaxHeight(), Alignment.Center) { T(kanan, warna = c.biru) }
            }
        }
        LazyColumn(Modifier.fillMaxSize().background(latar), s, PaddingValues(16.dp, 0.dp, 16.dp, bawah)) {
            item {
                if (atasJudul != null) T(atasJudul, 15, B5, c.teks2)
                T(judul, 34, B7, modifier = Modifier.padding(bottom = 10.dp).semantics { heading() })
            }
            isi()
            item { Spacer(Modifier.navigationBarsPadding()) }
        }
    }
}

/** Lembar penyunting: Batal, judul, Simpan. */
@Composable
fun Penyunting(judul: String, bisa: Boolean, simpan: () -> Unit, kiri: String = "Batal", kanan: String = "Simpan", batal: (() -> Unit)? = null, isi: @Composable ColumnScope.() -> Unit) {
    val nav = LocalNav.current
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp)) {
            Box(Modifier.align(Alignment.CenterStart).ketuk { if (batal != null) batal() else nav.kembali() }.fillMaxHeight(), Alignment.Center) { T(kiri, warna = c.biru) }
            T(judul, tebal = B6, modifier = Modifier.align(Alignment.Center).semantics { heading() })
            Box(Modifier.align(Alignment.CenterEnd).ketuk(aktif = bisa, onClick = simpan).fillMaxHeight(), Alignment.Center) { T(kanan, tebal = B6, warna = if (bisa) c.biru else c.teks2.copy(alpha = .5f)) }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().padding(top = 8.dp, bottom = 32.dp), content = isi)
    }
}

/* ---------- Liquid glass ---------- */

private const val KACA = """
uniform shader content;
uniform float2 ukuran;
uniform float jari;
uniform float tekuk;
float sdf(float2 p) { float2 q = abs(p - ukuran * .5) - ukuran * .5 + jari; return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - jari; }
half4 main(float2 p) {
    float d = -sdf(p);
    float2 n = normalize(float2(sdf(p + float2(1, 0)) - sdf(p - float2(1, 0)), sdf(p + float2(0, 1)) - sdf(p - float2(0, 1))) + 0.0001);
    float k = 1.0 - clamp(d / jari, 0.0, 1.0);
    half4 w = content.eval(p - n * k * k * tekuk);
    w.rgb += half3(.16) * half(pow(k, 6.0)) * half(max(0.0, dot(n, float2(-.6, -.8))));
    return w;
}
"""

@RequiresApi(33)
private fun efekKaca(l: Float, t: Float, buram: Float): RenderEffect {
    val s = RuntimeShader(KACA).apply { setFloatUniform("ukuran", l, t); setFloatUniform("jari", t / 2); setFloatUniform("tekuk", t * .42f) }
    return RenderEffect.createRuntimeShaderEffect(s, "content").let { RenderEffect.createChainEffect(it, RenderEffect.createBlurEffect(buram, buram, android.graphics.Shader.TileMode.CLAMP)) }
}

fun Modifier.rekam(l: GraphicsLayer) = drawWithContent { l.record { this@drawWithContent.drawContent() }; drawLayer(l) }

/** Kaca cair: isi layar di belakangnya dibuat buram dan membelok di tepi. */
@Composable
fun Modifier.kaca(sumber: GraphicsLayer): Modifier {
    var posisi by remember { mutableStateOf(Offset.Zero) }
    val lapis = rememberGraphicsLayer()
    val gelap = c.gelap
    val bisa = Build.VERSION.SDK_INT >= 31
    val rona = if (gelap) Color(0xFF1C1C1E).copy(alpha = if (bisa) .5f else .95f) else Color.White.copy(alpha = if (bisa) .52f else .95f)
    val tepi = Brush.linearGradient(listOf(Color.White.copy(alpha = if (gelap) .38f else .95f), Color.White.copy(alpha = if (gelap) .08f else .35f), Color.White.copy(alpha = if (gelap) .22f else .8f)))
    var efek by remember { mutableStateOf<Triple<Float, Float, androidx.compose.ui.graphics.RenderEffect?>?>(null) }
    return this.shadow(16.dp, CircleShape, ambientColor = Color.Black.copy(alpha = .35f), spotColor = Color.Black.copy(alpha = .35f))
        .onGloballyPositioned { posisi = it.positionInRoot() }.clip(CircleShape)
        .drawBehind {
            if (bisa) {
                val (l, t) = size
                val e = efek?.takeIf { it.first == l && it.second == t } ?: Triple(l, t,
                    if (Build.VERSION.SDK_INT >= 33) efekKaca(l, t, 5.dp.toPx()).asComposeRenderEffect() else BlurEffect(10.dp.toPx(), 10.dp.toPx(), TileMode.Clamp)).also { efek = it }
                lapis.renderEffect = e.third
                lapis.record { translate(-posisi.x, -posisi.y) { drawLayer(sumber) } }
                drawLayer(lapis)
            }
            drawRect(rona)
        }.border(1.dp, tepi, CircleShape).border(.6.dp, Color.Black.copy(alpha = if (gelap) 0f else .1f), CircleShape)
}

@Composable
fun MenuBawah(nav: Nav, sumber: GraphicsLayer, tambah: () -> Unit, modifier: Modifier = Modifier) {
    val isi = listOf("Beranda" to Ikon.RUMAH, "Pengingat" to Ikon.LONCENG, "Keuangan" to Ikon.KARTU, "Catatan" to Ikon.CATATAN)
    Row(modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        BoxWithConstraints(Modifier.weight(1f).height(64.dp).kaca(sumber).padding(5.dp)) {
            val l = maxWidth / 4
            val x by animateDpAsState(l * nav.tab, spring(.68f, 420f), label = "pil")
            Box(Modifier.offset(x).width(l).fillMaxHeight().background((if (c.gelap) Color.White else Color.Black).copy(alpha = .11f), CircleShape))
            Row {
                isi.forEachIndexed { i, (nama, ikon) ->
                    val pilih = nav.tab == i
                    val besar by animateFloatAsState(if (pilih) 1.08f else 1f, spring(.45f, 500f), label = "ikon")
                    Column(Modifier.weight(1f).fillMaxHeight().selectable(pilih, remember { MutableInteractionSource() }, null, role = Role.Tab) { nav.tab = i }, Arrangement.Center, Alignment.CenterHorizontally) {
                        Gambar(ikon, if (pilih) c.biru else c.teks, 24.dp, modifier = Modifier.scaleBy(besar))
                        val d = LocalDensityTetap(1.15f)
                        CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides d) { T(nama, 12, B6, if (pilih) c.biru else c.teks, maks = 1, asli = true) }
                    }
                }
            }
        }
        Box(Modifier.size(64.dp).semantics { contentDescription = "Catat sesuatu" }.ketuk(onClick = tambah).kaca(sumber), Alignment.Center) { Gambar(Ikon.TAMBAH, c.biru, 30.dp) }
    }
}

/** Label menu tidak boleh membesar sampai terpotong pada huruf besar. */
@Composable
private fun LocalDensityTetap(maks: Float) = androidx.compose.ui.platform.LocalDensity.current.let { Density(it.density, it.fontScale.coerceAtMost(maks)) }

@Composable
fun WadahPesan(nav: Nav, modifier: Modifier) {
    val p = nav.pesan
    var isi by remember { mutableStateOf<Pesan?>(null) }
    if (p != null) isi = p
    LaunchedEffect(p) { if (p != null) { kotlinx.coroutines.delay(if (p.aksi != null) 10_000 else 4_000); if (nav.pesan === p) nav.pesan = null } }
    AnimatedVisibility(p != null, modifier, enter = slideInVertically(spring(.75f, 400f)) { it } + fadeIn(), exit = fadeOut()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF2C2C2E)).padding(start = 16.dp, end = 6.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            T(isi?.teks.orEmpty(), 15, B5, Color.White, Modifier.weight(1f).padding(vertical = 10.dp), 2)
            isi?.aksi?.let { a -> T(a, 15, B6, Color(0xFF64B5FF), Modifier.ketuk { isi?.kerjakan?.invoke(); nav.pesan = null }.padding(12.dp, 14.dp)) }
        }
    }
}
