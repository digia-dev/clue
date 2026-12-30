package id.clue.app.sistem

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import id.clue.app.data.*

/** Membaca notifikasi, hanya dari aplikasi yang dipilih pengguna. Isinya tidak pernah disimpan atau dikirim keluar ponsel. */
class PendengarBank : NotificationListenerService() {
    override fun onNotificationPosted(n: StatusBarNotification?) {
        if (n == null || n.packageName == packageName) return
        Gudang.siap(this)
        if (Gudang.kini.aplikasiUang.none { it.paket == n.packageName }) return
        if (n.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val x = n.notification.extras
        proses(this, n.packageName, x.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(), (x.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: x.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty(), n.postTime)
    }

    companion object {
        fun aktif(c: Context) = c.packageName in NotificationManagerCompat.getEnabledListenerPackages(c)

        internal fun proses(c: Context, paket: String, judul: String, isi: String, waktu: Long) {
            val a = Gudang.kini.aplikasiUang.firstOrNull { it.paket == paket } ?: return
            val h = PembacaKabar.baca(judul, isi, a.nama) ?: return
            val lama = Gudang.kini.usulan.map { it.id }.toSet()
            val d = Gudang.ubah(c, false) { it.usulkan(Usulan(0, h.nama, h.jumlah, h.masuk, a.dompet, waktu, a.nama)) }
            d.usulan.firstOrNull { it.id !in lama }?.let { Kabar.usulan(c, d, it) }
        }

        /** Aplikasi yang punya ikon di layar utama. Yang namanya mirip bank atau dompet digital ditaruh di atas. */
        fun daftarAplikasi(c: Context): List<Pair<String, String>> {
            val pm = c.packageManager
            return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }.filter { it.first != c.packageName }.distinctBy { it.first }
                .sortedWith(compareByDescending<Pair<String, String>> { mirip(it) }.thenBy { it.second.lowercase() })
        }
        fun mirip(a: Pair<String, String>) = Regex("bca|gopay|gojek|shopee|dana\\b|ovo|brimo|\\bbri\\b|livin|mandiri|\\bbni\\b|wondr|jago|seabank|jenius|linkaja|blu\\b|bsi|cimb|octo|permata|danamon|\\bbank\\b|flip", RegexOption.IGNORE_CASE).containsMatchIn(a.second)

        fun komponen(c: Context) = ComponentName(c, PendengarBank::class.java)
    }
}
