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
    data object Mulai : Layar { override val modal get() = true }
    data object Pagi : Layar { override val modal get() = true }
    data object Malam : Layar { override val modal get() = true }
    data object Pindah : Layar { override val modal get() = true }
    data class UbahPengingat(val id: Long) : Layar { override val modal get() = true }
    data class UbahUang(val id: Long) : Layar { override val modal get() = true }
    data class UbahDompet(val id: Long) : Layar { override val modal get() = true }
    data class UbahTabungan(val id: Long) : Layar { override val modal get() = true }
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
    fun buka(l: Layar) { if (atas != l) { maju = true; tumpukan.add(l) } }
    fun kembali() { if (tumpukan.size > 1) { maju = false; tumpukan.removeAt(tumpukan.lastIndex) } }
    fun keUtama(t: Int = tab) { maju = false; lembar = null; tab = t; while (tumpukan.size > 1) tumpukan.removeAt(tumpukan.lastIndex) }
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

fun Nav.pilihTanggal(judul: String, kini: LocalDate, hasil: (LocalDate) -> Unit) {
    lembar = {
        val tahun = remember { val y = LocalDate.now().year; (minOf(y - 5, kini.year)..maxOf(y + 15, kini.year)).toList() }
        var h by remember { mutableIntStateOf(kini.dayOfMonth) }
        var b by remember { mutableIntStateOf(kini.monthValue) }
        var t by remember { mutableIntStateOf(kini.year) }
        fun jadi() = LocalDate.of(t, b, 1).let { it.withDayOfMonth(minOf(h, it.lengthOfMonth())) }
        JudulLembar(judul) { val x = jadi(); lembar = null; hasil(x) }
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) {
            val n = LocalDate.now()
            listOf("Hari ini" to n, "Besok" to n.plusDays(1), "Minggu depan" to n.plusWeeks(1)).forEach { (a, x) ->
                TombolKecil(a, Modifier.weight(1f)) { lembar = null; hasil(x) }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
            Roda((1..31).map { "$it" }, h - 1, Modifier.weight(.8f)) { h = it + 1 }
            Roda(namaBulan, b - 1, Modifier.weight(1.6f)) { b = it + 1 }
            Roda(tahun.map { "$it" }, tahun.indexOf(t), Modifier.weight(1f)) { t = tahun[it] }
        }
        T(jadi().panjang(), 15, warna = c.teks2, modifier = Modifier.align0())
    }
}
private fun Modifier.align0() = this.fillMaxWidth().padding(top = 6.dp, start = 4.dp)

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
fun Halaman(judul: String, atasJudul: String? = null, kembali: String? = null, kanan: String? = null, onKanan: () -> Unit = {}, bawah: Dp = 40.dp, isi: LazyListScope.() -> Unit) {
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
            if (kanan != null) Box(Modifier.align(Alignment.CenterEnd).ketuk(onClick = onKanan).fillMaxHeight(), Alignment.Center) { T(kanan, warna = c.biru) }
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
                        CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides d) { T(nama, 11, B6, if (pilih) c.biru else c.teks, maks = 1) }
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
