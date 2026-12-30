package id.clue.app.sistem

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.TileService
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import id.clue.app.R
import id.clue.app.data.*
import id.clue.app.ui.CatatActivity
import id.clue.app.ui.MainActivity
import java.time.LocalDate

class WidgetClue : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { Gudang.siap(c); segarkan(c) }
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) { Gudang.siap(c); segarkan(c) }

    companion object {
        private const val TANDA = 60_000L

        fun terpasang(c: Context) = AppWidgetManager.getInstance(c)?.getAppWidgetIds(ComponentName(c, WidgetClue::class.java))?.isNotEmpty() == true

        fun segarkan(c: Context) {
            val m = AppWidgetManager.getInstance(c) ?: return
            val d = Gudang.kini
            for (id in m.getAppWidgetIds(ComponentName(c, WidgetClue::class.java))) {
                val v = if (Build.VERSION.SDK_INT >= 31) RemoteViews(mapOf(
                    SizeF(110f, 90f) to kecil(c, d), SizeF(230f, 80f) to lebar(c, d), SizeF(230f, 230f) to besar(c, d),
                )) else {
                    val o = m.getAppWidgetOptions(id)
                    val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH); val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
                    if (w < 230) kecil(c, d) else if (h < 230) lebar(c, d) else besar(c, d)
                }
                m.updateAppWidget(id, v)
            }
        }

        fun hapusTandaNanti(c: Context) = c.getSystemService(AlarmManager::class.java)
            .set(AlarmManager.RTC, System.currentTimeMillis() + TANDA, Penerima.kirim(c, Penerima.SEGARKAN))

        private fun tombol(c: Context, v: RemoteViews, id: Int, cara: String) = v.setOnClickPendingIntent(id, Kabar.catat(c, cara))
        private fun buka(c: Context) = PendingIntent.getActivity(c, 900, Intent(c, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        internal fun lebar(c: Context, d: Data) = RemoteViews(c.packageName, R.layout.widget_lebar).also { empat(c, it, d) }

        private fun empat(c: Context, v: RemoteViews, d: Data) {
            tombol(c, v, R.id.ucapkan, CatatActivity.SUARA); tombol(c, v, R.id.foto, CatatActivity.FOTO)
            tombol(c, v, R.id.ketik, CatatActivity.KETIK); tombol(c, v, R.id.uang, CatatActivity.UANG)
            val t = d.transaksi.firstOrNull { it.id == d.baruDisimpan }?.takeIf { System.currentTimeMillis() - d.baruPada < TANDA - 1000 }
            val u = d.urung?.takeIf { System.currentTimeMillis() - it.pada < TANDA - 1000 && (t == null || it.pada > d.baruPada) }
            v.setViewVisibility(R.id.tombol, if (t == null && u == null) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.tersimpan, if (t == null && u == null) View.GONE else View.VISIBLE)
            if (u != null) {
                v.setTextViewText(R.id.tersimpan_teks, "${u.teks} selesai")
                v.setOnClickPendingIntent(R.id.batalkan, Penerima.kirim(c, Penerima.URUNGKAN))
            } else if (t != null) {
                v.setTextViewText(R.id.tersimpan_teks, "${t.nama} tersimpan\n${rupiah(t.jumlah).let { if (d.setelan.sembunyiUang) it.samarkan() else it }} dari ${d.dompet.firstOrNull { it.id == t.dompet }?.nama ?: "dompet"}")
                v.setOnClickPendingIntent(R.id.batalkan, Penerima.kirim(c, Penerima.BATAL_CEPAT))
            }
        }

        internal fun kecil(c: Context, d: Data) = RemoteViews(c.packageName, R.layout.widget_kecil).also { v ->
            val p = d.aktif().filter { it.waktu != null }.minByOrNull { it.waktu!! }
            v.setTextViewText(R.id.kapan, p?.waktu?.akrab() ?: "Clue")
            v.setTextViewText(R.id.judul, p?.judul ?: "Apa yang mau dicatat?")
            tombol(c, v, R.id.ucapkan, CatatActivity.SUARA); tombol(c, v, R.id.foto, CatatActivity.FOTO)
            v.setOnClickPendingIntent(R.id.akar, buka(c))
        }

        internal fun besar(c: Context, d: Data) = RemoteViews(c.packageName, R.layout.widget_besar).also { v ->
            empat(c, v, d)
            listOf(R.id.cepat1, R.id.cepat2, R.id.cepat3).forEachIndexed { i, id ->
                val u = d.uangCepat.getOrNull(i)
                v.setViewVisibility(id, if (u == null) View.INVISIBLE else View.VISIBLE)
                if (u != null) { v.setTextViewText(id, "${u.nama} ${rupiahPendek(u.jumlah)}"); v.setOnClickPendingIntent(id, Penerima.kirim(c, Penerima.UANG_CEPAT, urutan = i)) }
            }
            val hari = LocalDate.now()
            val daftar = (d.terlewat(hari) + d.padaHari(hari) + d.halKecil().filter { it.waktu == null } + d.aktif().filter { it.waktu != null && it.waktu.hari() > hari }.sortedBy { it.waktu }).distinctBy { it.id }
            v.setTextViewText(R.id.judul_daftar, if (daftar.isEmpty()) "Belum ada yang harus diingat" else "Ketuk lingkaran kalau sudah selesai")
            listOf(Triple(R.id.baris1, R.id.teks1, R.id.jam1) to R.id.bulat1, Triple(R.id.baris2, R.id.teks2, R.id.jam2) to R.id.bulat2, Triple(R.id.baris3, R.id.teks3, R.id.jam3) to R.id.bulat3).forEachIndexed { i, (b, bulat) ->
                val p = daftar.getOrNull(i)
                v.setViewVisibility(b.first, if (p == null) View.GONE else View.VISIBLE)
                if (p != null) {
                    v.setTextViewText(b.second, if (d.setelan.sembunyiUang) p.judul.samarkan() else p.judul)
                    v.setTextViewText(b.third, p.waktu?.let { w -> if (w.hari() == hari) w.jam() else w.hari().akrab(hari) } ?: "")
                    v.setImageViewResource(bulat, if (p.tingkat >= Tingkat.PENTING) R.drawable.w_bulat_merah else R.drawable.w_bulat)
                    v.setContentDescription(bulat, "Tandai selesai: ${p.judul}")
                    v.setOnClickPendingIntent(bulat, Penerima.kirim(c, Penerima.SELESAI, p.id))
                    v.setOnClickPendingIntent(b.second, buka(c))
                }
            }
        }
    }
}

/** Tombol Clue di panel cepat (usap layar dari atas). */
class KotakCepat : TileService() {
    override fun onClick() {
        val niat = CatatActivity.niat(this, CatatActivity.SUARA)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 77, niat, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        else @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated") startActivityAndCollapse(niat)
    }
}
