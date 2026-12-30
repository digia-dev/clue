package id.clue.app.sistem

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailabilityLight
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofenceStatusCodes
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import id.clue.app.data.*
import java.util.Locale

/**
 * Pengingat saat tiba di atau pergi dari suatu tempat. Pagar lokasinya dijaga layanan Google di ponsel,
 * atau oleh Android sendiri kalau layanan Google tidak ada. Clue tidak menyimpan riwayat lokasi.
 */
@SuppressLint("MissingPermission")
object Lokasi {
    fun izinDekat(c: Context) = c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    fun izinPenuh(c: Context) = izinDekat(c) && (Build.VERSION.SDK_INT < 29 || c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED)
    fun nyala(c: Context) = c.getSystemService(LocationManager::class.java)?.isLocationEnabled == true
    private fun adaGoogle(c: Context) = runCatching { GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(c) == ConnectionResult.SUCCESS }.getOrDefault(false)

    private fun pref(c: Context) = c.getSharedPreferences("lokasi", Context.MODE_PRIVATE)
    private fun kunci(id: Long, pergi: Boolean) = "$id/${if (pergi) "pergi" else "tiba"}"

    /** Memasang pagar untuk pengingat yang masih menunggu tempat. Tidak berbuat apa-apa kalau tidak ada yang berubah. */
    fun atur(c: Context, d: Data, paksa: Boolean = false) {
        val perlu = d.pengingat.filter { it.selesaiPada == null && it.menungguTempat }.mapNotNull { p -> d.tempat.firstOrNull { it.id == p.tempat }?.let { it to p.saatPergi } }.distinctBy { (t, x) -> kunci(t.id, x) }
        val lama = pref(c).getString("pasang", "").orEmpty()
        if (perlu.isEmpty() && lama.isEmpty()) return
        val boleh = izinPenuh(c)
        val tanda = if (!boleh) "" else perlu.joinToString(";") { (t, x) -> "${kunci(t.id, x)}=${t.lintang},${t.bujur},${t.jari}" }
        if (tanda == lama && !paksa) return
        val dulu = lama.split(';').filter { it.isNotBlank() }.map { it.substringBefore('=') }
        pref(c).edit().putString("pasang", tanda).apply()
        try { if (adaGoogle(c)) lewatGoogle(c, dulu, if (boleh) perlu else emptyList()) else lewatAndroid(c, dulu, if (boleh) perlu else emptyList()) }
        catch (e: Exception) { gagal(c, e) }
    }

    private fun gagal(c: Context, e: Exception) {
        Log.w("Clue", "Pagar lokasi belum terpasang: ${e.javaClass.simpleName} ${e.message}")
        // Dicoba lagi saat data berikutnya berubah atau Clue dibuka.
        pref(c).edit().putString("pasang", "gagal").apply()
    }

    private fun pi(c: Context, k: String) = PendingIntent.getBroadcast(c, k.hashCode(), Intent(c, PenerimaLokasi::class.java).setAction("id.clue.LOKASI").putExtra(KUNCI, k), PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)

    private fun lewatGoogle(c: Context, dulu: List<String>, perlu: List<Pair<Tempat, Boolean>>) {
        val g = LocationServices.getGeofencingClient(c)
        val satu = pi(c, "google")
        g.removeGeofences(satu).addOnCompleteListener {
            if (perlu.isEmpty()) return@addOnCompleteListener
            val r = GeofencingRequest.Builder().setInitialTrigger(0).addGeofences(perlu.map { (t, x) ->
                Geofence.Builder().setRequestId(kunci(t.id, x)).setCircularRegion(t.lintang, t.bujur, t.jari.toFloat()).setExpirationDuration(Geofence.NEVER_EXPIRE).setNotificationResponsiveness(60_000)
                    .setTransitionTypes(if (x) Geofence.GEOFENCE_TRANSITION_EXIT else Geofence.GEOFENCE_TRANSITION_ENTER).build()
            }).build()
            try { g.addGeofences(r, satu).addOnFailureListener { e -> gagal(c, e) } } catch (e: SecurityException) { gagal(c, e) }
        }
    }

    private fun lewatAndroid(c: Context, dulu: List<String>, perlu: List<Pair<Tempat, Boolean>>) {
        val lm = c.getSystemService(LocationManager::class.java)
        dulu.forEach { lm.removeProximityAlert(pi(c, it)) }
        perlu.forEach { (t, x) -> lm.addProximityAlert(t.lintang, t.bujur, t.jari.toFloat(), -1, pi(c, kunci(t.id, x))) }
    }

    internal const val KUNCI = "kunci"
    internal fun terjadi(c: Context, k: String) {
        val id = k.substringBefore('/').toLongOrNull() ?: return
        val pergi = k.endsWith("/pergi")
        if (Gudang.kini.pengingat.none { it.selesaiPada == null && it.menungguTempat && it.tempat == id && it.saatPergi == pergi }) return
        Gudang.ubah(c, false) { it.sampaiDi(id, pergi, System.currentTimeMillis()) }
        Penjadwal.jalankan(c)
    }

    /** Posisi sekarang, satu kali saja. Hasilnya null kalau tidak didapat dalam 25 detik. */
    fun sekarang(c: Context, hasil: (Location?) -> Unit) {
        val lm = c.getSystemService(LocationManager::class.java)
        if (!izinDekat(c) || !nyala(c)) { hasil(null); return }
        val sumber = lm.getProviders(true).filter { it != LocationManager.PASSIVE_PROVIDER }
        if (sumber.isEmpty()) { hasil(null); return }
        val utama = Handler(Looper.getMainLooper()); val daftar = mutableListOf<LocationListener>(); var selesai = false; var terbaik: Location? = null
        fun tutup() { if (selesai) return; selesai = true; daftar.forEach(lm::removeUpdates); utama.removeCallbacksAndMessages(null); hasil(terbaik) }
        try {
            for (s in sumber) {
                val l = object : LocationListener {
                    override fun onLocationChanged(x: Location) { if (terbaik == null || x.accuracy < terbaik!!.accuracy) terbaik = x; if (x.accuracy <= 60) tutup() }
                    override fun onProviderDisabled(p: String) {}
                    override fun onProviderEnabled(p: String) {}
                    @Deprecated("Android 9 masih memanggilnya") override fun onStatusChanged(p: String?, n: Int, b: Bundle?) {}
                }
                daftar += l; lm.requestLocationUpdates(s, 0L, 0f, l, Looper.getMainLooper())
            }
        } catch (e: Exception) { Log.w("Clue", "Lokasi: ${e.javaClass.simpleName}") }
        if (!selesai) utama.postDelayed({ tutup() }, 25_000)
    }

    /** Mencari alamat lewat layanan ponsel. Dipanggil di luar thread utama. */
    @Suppress("DEPRECATION")
    fun cari(c: Context, teks: String): List<Address> = if (!Geocoder.isPresent()) emptyList() else Geocoder(c, Locale("id", "ID")).getFromLocationName(teks, 6).orEmpty().filter { it.hasLatitude() && it.hasLongitude() }
}

class PenerimaLokasi : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Gudang.siap(c)
        val k = i.getStringExtra(Lokasi.KUNCI) ?: return
        if (k == "google") {
            val e = GeofencingEvent.fromIntent(i) ?: return
            if (e.hasError()) { if (e.errorCode == GeofenceStatusCodes.GEOFENCE_NOT_AVAILABLE) Log.w("Clue", "Lokasi ponsel dimatikan"); return }
            e.triggeringGeofences?.forEach { Lokasi.terjadi(c, it.requestId) }
        } else {
            val masuk = i.getBooleanExtra(LocationManager.KEY_PROXIMITY_ENTERING, true)
            if (masuk != k.endsWith("/pergi")) Lokasi.terjadi(c, k)
        }
    }
}
