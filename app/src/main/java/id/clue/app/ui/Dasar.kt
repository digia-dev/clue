package id.clue.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import id.clue.app.R
import kotlinx.coroutines.launch
import id.clue.app.data.rupiah
import id.clue.app.data.ribuan
import id.clue.app.data.samarkan

/** Warna sistem iOS 17, terang dan gelap. */
class Warna(val gelap: Boolean) {
    private fun w(t: Long, g: Long) = Color(if (gelap) g else t)
    val latar = w(0xFFF2F2F7, 0xFF000000); val kartu = w(0xFFFFFFFF, 0xFF1C1C1E)
    val teks = w(0xFF000000, 0xFFFFFFFF); val teks2 = w(0xFF6C6C72, 0xFF98989F); val garis = w(0xFFD8D8DC, 0xFF38383A)
    val isi = w(0xFFE3E3E8, 0xFF2C2C2E); val pilih = w(0xFFFFFFFF, 0xFF636366)
    val biru = w(0xFF007AFF, 0xFF0A84FF); val merah = w(0xFFFF3B30, 0xFFFF453A); val jingga = w(0xFFFF9500, 0xFFFF9F0A)
    val hijau = w(0xFF34C759, 0xFF30D158); val kuning = w(0xFFFFCC00, 0xFFFFD60A); val nila = w(0xFF5856D6, 0xFF5E5CE6)
    val abu = Color(0xFF8E8E93); val toska = w(0xFF30B0C7, 0xFF40C8E0)
    val masuk = w(0xFF1D7F37, 0xFF30D158); val merahTeks = w(0xFFC9201A, 0xFFFF6961)
}
val LocalWarna = staticCompositionLocalOf { Warna(false) }
val c: Warna @Composable get() = LocalWarna.current

val Inter = FontFamily(Font(R.font.inter_regular, FontWeight.W400), Font(R.font.inter_medium, FontWeight.W500), Font(R.font.inter_semibold, FontWeight.W600), Font(R.font.inter_bold, FontWeight.W700))
val B4 = FontWeight.W400; val B5 = FontWeight.W500; val B6 = FontWeight.W600; val B7 = FontWeight.W700

fun gaya(ukuran: Int, tebal: FontWeight, warna: Color, rata: TextAlign = TextAlign.Start) = TextStyle(
    color = warna, fontSize = ukuran.sp, fontWeight = tebal, fontFamily = Inter, textAlign = rata,
    letterSpacing = if (ukuran >= 22) (-0.025).em else (-0.012).em, lineHeight = (ukuran * if (ukuran >= 28) 1.15 else 1.3).sp,
)

@Composable
fun T(teks: String, ukuran: Int = 17, tebal: FontWeight = B4, warna: Color = c.teks, modifier: Modifier = Modifier, maks: Int = Int.MAX_VALUE, rata: TextAlign = TextAlign.Start, asli: Boolean = false) =
    // Keterangan paling kecil 15, supaya mudah dibaca. Ukuran asli hanya untuk tempat yang sempit.
    BasicText(teks, modifier, gaya(if (asli) ukuran else maxOf(ukuran, 15), tebal, warna, rata), maxLines = maks, overflow = TextOverflow.Ellipsis)

@Composable
fun Gambar(ikon: String, warna: Color, ukuran: Dp = 22.dp, tebal: Float = 2.2f, modifier: Modifier = Modifier) {
    val p = remember(ikon) { PathParser().parsePathString(ikon).toPath().apply { fillType = PathFillType.EvenOdd } }
    Canvas(modifier.size(ukuran)) {
        scale(size.width / 24f, size.height / 24f, Offset.Zero) {
            if (ikon in Ikon.garis) drawPath(p, warna, style = Stroke(tebal, cap = StrokeCap.Round, join = StrokeJoin.Round)) else drawPath(p, warna)
        }
    }
}

val LocalSamar = staticCompositionLocalOf { false }
/** Nominal untuk ditampilkan, tertutup kalau pengguna menyembunyikannya. */
@Composable fun uang(n: Long): String = if (LocalSamar.current) "Rp••••" else rupiah(n)
@Composable fun samar(s: String): String = if (LocalSamar.current) s.samarkan() else s

/** Sentuhan ala iOS: memudar saat ditekan, tanpa riak. */
@Composable
fun Modifier.ketuk(label: String? = null, aktif: Boolean = true, onClick: () -> Unit): Modifier {
    val s = remember { MutableInteractionSource() }
    val tekan by s.collectIsPressedAsState()
    val a by animateFloatAsState(if (tekan) .45f else 1f, if (tekan) snap() else tween(220), label = "tekan")
    return this.graphicsLayer { alpha = a }.clickable(s, null, aktif, onClickLabel = label, role = Role.Button, onClick = onClick)
}

@Composable
fun Lencana(ikon: String, warna: Color, bulat: Boolean = false, ukuran: Dp = 30.dp) =
    Box(Modifier.size(ukuran).clip(if (bulat) CircleShape else RoundedCornerShape(ukuran * .24f)).background(warna), Alignment.Center) { Gambar(ikon, Color.White, ukuran * .6f) }

@Composable
fun Kartu(modifier: Modifier = Modifier, isi: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.kartu), content = isi)

@Composable
fun Pemisah(kiri: Dp = 16.dp) = Box(Modifier.fillMaxWidth().padding(start = kiri).height(.6.dp).background(c.garis))

@Composable
fun Baris(
    judul: String, ket: String? = null, nilai: String? = null, ikon: String? = null, warnaIkon: Color = c.biru, bulat: Boolean = false,
    panah: Boolean = false, warnaJudul: Color = c.teks, warnaNilai: Color = c.teks2, warnaKet: Color = c.teks2, tebal: Boolean = false, coret: Boolean = false,
    depan: (@Composable () -> Unit)? = null, belakang: (@Composable RowScope.() -> Unit)? = null, onClick: (() -> Unit)? = null,
) = Row(
    Modifier.fillMaxWidth().then(if (onClick != null) Modifier.ketuk(onClick = onClick) else Modifier).heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 9.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (depan != null) depan()
    if (ikon != null) { Lencana(ikon, warnaIkon, bulat, if (bulat) 36.dp else 30.dp); Spacer(Modifier.width(12.dp)) }
    Column(Modifier.weight(1f)) {
        T(judul, 17, if (tebal) B6 else B4, if (coret) c.teks2 else warnaJudul, maks = 3)
        if (!ket.isNullOrBlank()) T(ket, 14, warna = warnaKet, maks = 3)
    }
    if (nilai != null) T(nilai, 17, warna = warnaNilai, modifier = Modifier.padding(start = 12.dp).widthIn(max = 190.dp), maks = 1)
    if (belakang != null) belakang()
    if (panah) Gambar(Ikon.PANAH, c.teks2.copy(alpha = .6f), 17.dp, 2.6f, Modifier.padding(start = 6.dp))
}

@Composable
fun Saklar(nyala: Boolean, nama: String, ubah: (Boolean) -> Unit) {
    val x by animateDpAsState(if (nyala) 22.dp else 2.dp, spring(.72f, 700f), label = "x")
    val w by animateColorAsState(if (nyala) c.hijau else c.isi, label = "w")
    Box(Modifier.semantics { contentDescription = nama }.toggleable(nyala, remember { MutableInteractionSource() }, null, role = Role.Switch, onValueChange = ubah).padding(vertical = 8.dp)
        .size(51.dp, 31.dp).clip(CircleShape).background(w)) {
        Box(Modifier.offset(x, 2.dp).shadow(3.dp, CircleShape).size(27.dp).background(Color.White, CircleShape))
    }
}

@Composable
fun BarisSaklar(judul: String, nyala: Boolean, ikon: String? = null, warnaIkon: Color = c.biru, ket: String? = null, ubah: (Boolean) -> Unit) =
    Baris(judul, ket, ikon = ikon, warnaIkon = warnaIkon, belakang = { Spacer(Modifier.width(10.dp)); Saklar(nyala, judul, ubah) })

@Composable
fun Segmen(pilihan: List<String>, kini: Int, modifier: Modifier = Modifier, ubah: (Int) -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(9.dp)).background(c.isi).padding(2.dp)) {
        val l = maxWidth / pilihan.size
        val x by animateDpAsState(l * kini, spring(.82f, 500f), label = "segmen")
        Box(Modifier.offset(x).width(l).fillMaxHeight().shadow(2.dp, RoundedCornerShape(7.dp)).background(c.pilih, RoundedCornerShape(7.dp)))
        Row(Modifier.fillMaxSize()) {
            pilihan.forEachIndexed { i, t ->
                Box(Modifier.weight(1f).fillMaxHeight().selectable(i == kini, remember { MutableInteractionSource() }, null, role = Role.Tab) { ubah(i) }, Alignment.Center) {
                    T(t, 14, if (i == kini) B6 else B5, maks = 1, asli = true)
                }
            }
        }
    }
}

@Composable
fun Tombol(teks: String, modifier: Modifier = Modifier, ikon: String? = null, kedua: Boolean = false, aktif: Boolean = true, warna: Color = c.biru, tinggi: Dp = 50.dp, onClick: () -> Unit) {
    val isi = if (kedua) warna else Color.White
    Row(modifier.alpha(if (aktif) 1f else .4f).ketuk(aktif = aktif, onClick = onClick).heightIn(min = tinggi).clip(RoundedCornerShape(12.dp)).background(if (kedua) c.isi else warna).padding(horizontal = 10.dp),
        Arrangement.Center, Alignment.CenterVertically) {
        if (ikon != null) { Gambar(ikon, isi, 20.dp); Spacer(Modifier.width(8.dp)) }
        T(teks, 17, B6, isi, maks = 1)
    }
}
private fun Modifier.alpha(a: Float) = graphicsLayer { alpha = a }

@Composable
fun Judul(teks: String, aksi: String? = null, onClick: () -> Unit = {}) = Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 24.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    T(teks, 20, B6, modifier = Modifier.weight(1f).semantics { heading() })
    if (aksi != null) T(aksi, 16, warna = c.biru, modifier = Modifier.ketuk(onClick = onClick).padding(vertical = 4.dp))
}
@Composable fun Label(teks: String) = T(teks, 13, warna = c.teks2, modifier = Modifier.padding(start = 16.dp, top = 22.dp, bottom = 7.dp, end = 16.dp))
@Composable fun Kaki(teks: String, warna: Color = c.teks2) = T(teks, 13, warna = warna, modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp))

@Composable
fun Cap(teks: String, warna: Color = c.merahTeks) = T(teks, 13, B6, warna, Modifier.clip(RoundedCornerShape(6.dp)).background(warna.copy(alpha = .13f)).padding(horizontal = 8.dp, vertical = 4.dp), 1)

@Composable
fun Kolom(
    nilai: String, petunjuk: String, modifier: Modifier = Modifier, ukuran: Int = 17, tebal: FontWeight = B4, satuBaris: Boolean = true, fokus: Boolean = false,
    rata: TextAlign = TextAlign.Start, papan: KeyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences), sandi: Boolean = false, selesai: (() -> Unit)? = null, ubah: (String) -> Unit,
) {
    val f = remember { FocusRequester() }
    if (fokus) LaunchedEffect(Unit) { kotlinx.coroutines.delay(250); runCatching { f.requestFocus() } }
    BasicTextField(
        nilai, ubah, modifier.focusRequester(f).semantics { contentDescription = petunjuk }, textStyle = gaya(ukuran, tebal, c.teks, rata), singleLine = satuBaris, cursorBrush = SolidColor(c.biru),
        keyboardOptions = papan, keyboardActions = KeyboardActions(onAny = { if (selesai != null) selesai() else defaultKeyboardAction(ImeAction.Done) }),
        visualTransformation = if (sandi) PasswordVisualTransformation() else VisualTransformation.None,
    ) { dalam ->
        Box(contentAlignment = if (rata == TextAlign.Center) Alignment.TopCenter else if (rata == TextAlign.End) Alignment.TopEnd else Alignment.TopStart) {
            if (nilai.isEmpty()) T(petunjuk, ukuran, tebal, c.teks2.copy(alpha = .8f), rata = rata)
            dalam()
        }
    }
}

@Composable
fun BarisIsi(nilai: String, petunjuk: String, satuBaris: Boolean = true, fokus: Boolean = false, papan: KeyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences), sandi: Boolean = false, ubah: (String) -> Unit) =
    Kolom(nilai, petunjuk, Modifier.fillMaxWidth().padding(16.dp, 13.dp), satuBaris = satuBaris, fokus = fokus, papan = papan, sandi = sandi, ubah = ubah)

/** Kolom jumlah uang, titik ribuan muncul sendiri. */
@Composable
fun KolomUang(nilai: Long, nama: String, modifier: Modifier = Modifier, ukuran: Int = 17, tebal: FontWeight = B4, rata: TextAlign = TextAlign.End, fokus: Boolean = false, ubah: (Long) -> Unit) {
    val f = remember { FocusRequester() }
    if (fokus) LaunchedEffect(Unit) { kotlinx.coroutines.delay(250); runCatching { f.requestFocus() } }
    val teks = "Rp" + ribuan(nilai)
    BasicTextField(
        TextFieldValue(teks, TextRange(teks.length)), { v -> ubah(v.text.filter(Char::isDigit).take(12).toLongOrNull() ?: 0) },
        modifier.focusRequester(f).semantics { contentDescription = nama }, textStyle = gaya(ukuran, tebal, if (nilai == 0L) c.teks2 else c.teks, rata), singleLine = true,
        cursorBrush = SolidColor(c.biru), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
    )
}

@Composable
fun BarisUang(judul: String, nilai: Long, ket: String? = null, ubah: (Long) -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
    Column { T(judul); if (ket != null) T(ket, 14, warna = c.teks2) }
    KolomUang(nilai, judul, Modifier.weight(1f).padding(start = 12.dp), ubah = ubah)
}

@Composable
fun Bulatan(selesai: Boolean, penting: Boolean, nama: String, onClick: () -> Unit) {
    val s by animateFloatAsState(if (selesai) 1f else 0f, spring(.5f, 600f), label = "centang")
    Box(Modifier.offset(x = (-12).dp).size(48.dp).semantics { contentDescription = if (selesai) "$nama, selesai. Ketuk untuk membatalkan" else "Tandai selesai: $nama" }.ketuk(onClick = onClick), Alignment.Center) {
        Box(Modifier.size(24.dp).border(1.6.dp, if (selesai) c.biru else if (penting) c.merah else c.abu, CircleShape))
        Box(Modifier.size(24.dp).scaleBy(s).background(c.biru, CircleShape), Alignment.Center) { Gambar(Ikon.CENTANG, Color.White, 16.dp, 3f) }
    }
}
fun Modifier.scaleBy(s: Float) = graphicsLayer { scaleX = s; scaleY = s }

@Composable
fun Batang(bagian: Float, warna: Color, tinggi: Dp = 7.dp) {
    val b by animateFloatAsState(bagian.coerceIn(0f, 1f), tween(700, easing = FastOutSlowInEasing), label = "batang")
    val dasar = c.isi
    Canvas(Modifier.fillMaxWidth().height(tinggi)) {
        val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
        drawRoundRect(dasar, cornerRadius = r)
        if (b > 0) drawRoundRect(warna, size = size.copy(width = maxOf(size.height, size.width * b)), cornerRadius = r)
    }
}

/** Roda pilihan seperti di iPhone. */
@Composable
fun Roda(pilihan: List<String>, kini: Int, modifier: Modifier = Modifier, ubah: (Int) -> Unit) {
    val tinggi = with(LocalDensity.current) { maxOf(40.dp, 34.sp.toDp()) }
    val s = rememberLazyListState(kini.coerceIn(0, pilihan.lastIndex))
    val tengah by remember { derivedStateOf { s.firstVisibleItemIndex + if (s.firstVisibleItemScrollOffset > (s.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 1) / 2) 1 else 0 } }
    val terbaru by rememberUpdatedState(ubah)
    LaunchedEffect(tengah) { if (tengah in pilihan.indices) terbaru(tengah) }
    val lingkup = rememberCoroutineScope()
    Box(modifier.height(tinggi * 5), Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(tinggi).background(c.isi, RoundedCornerShape(8.dp)))
        LazyColumn(Modifier.fillMaxSize(), s, contentPadding = PaddingValues(vertical = tinggi * 2), flingBehavior = rememberSnapFlingBehavior(s)) {
            items(pilihan.size) { i ->
                Box(Modifier.fillMaxWidth().height(tinggi).clickable(remember { MutableInteractionSource() }, null) { lingkup.launch { s.animateScrollToItem(i) } }.semantics { selected = i == tengah }, Alignment.Center) {
                    T(pilihan[i], 21, if (i == tengah) B5 else B4, if (i == tengah) c.teks else c.teks2.copy(alpha = (1f - .28f * kotlin.math.abs(i - tengah)).coerceIn(.2f, 1f)), maks = 1)
                }
            }
        }
    }
}
fun ikonDompet(k: String) = when (k) {
    "tunai" -> Ikon.TUNAI; "bank" -> Ikon.BANK; "kartu" -> Ikon.KARTU; "ponsel" -> Ikon.PONSEL; "mobil" -> Ikon.MOBIL; "hati" -> Ikon.HATI; "rumah" -> Ikon.RUMAH
    "perisai" -> Ikon.PERISAI; "pesawat" -> Ikon.PESAWAT; "petir" -> Ikon.PETIR; else -> Ikon.KARTU
}
val pilihanIkon = listOf("ponsel", "tunai", "bank", "kartu", "mobil", "hati", "rumah", "perisai", "pesawat")
val pilihanWarna = listOf(0xFF0F7B5F, 0xFF0A5FD0, 0xFF5856D6, 0xFFD6246E, 0xFFC4281C, 0xFFC46A00, 0xFF636366, 0xFF0091B3, 0xFF248A3D)

@Composable
fun kategoriTampil(k: String, masuk: Boolean): Pair<String, Color> = when {
    masuk -> Ikon.TURUN to c.hijau
    k == "Makan dan belanja" -> Ikon.MAKAN to c.jingga
    k == "Tagihan" -> Ikon.PETIR to c.nila
    k == "Transportasi" -> Ikon.MOBIL to c.abu
    k == "Kesehatan" -> Ikon.HATI to c.merah
    k == "Keluarga" -> Ikon.RUMAH to c.toska
    k == "Hiburan" -> Ikon.PESAWAT to c.biru
    k == "Pindah" -> Ikon.TUKAR to c.biru
    else -> Ikon.KARTU to c.abu
}
