package id.clue.app

import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import id.clue.app.data.*
import id.clue.app.sistem.*
import id.clue.app.ui.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Membuka jendela yang sebenarnya di Android 9, 12, 13, dan 16. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 31, 33, 36])
class BukaTest {
    private val k: Context = ApplicationProvider.getApplicationContext()
    private fun buka(i: Intent) = ActivityScenario.launch<android.app.Activity>(i).use { shadowOf(Looper.getMainLooper()).idle(); it.onActivity { a -> assertFalse(a.isFinishing) } }

    @Test fun pertamaKali() { Gudang.ubah(k) { Data() }; buka(Intent(k, MainActivity::class.java)) }
    @Test fun dariNotifikasi() { Gudang.ubah(k) { Data(setelan = Setelan(sudahMulai = true)) }; for (l in listOf("pagi", "malam", "keuangan", "beranda")) buka(Intent(k, MainActivity::class.java).putExtra(MainActivity.LAYAR, l)) }
    @Test fun panelCatat() { for (x in listOf(CatatActivity.KETIK, CatatActivity.UANG, CatatActivity.SUARA, CatatActivity.FOTO)) buka(CatatActivity.niat(k, x)) }
    @Test fun alarm() { val d = Gudang.ubah(k) { it.simpanPengingat(Pengingat(0, "SIM", waktu = System.currentTimeMillis(), tingkat = Tingkat.SANGAT), System.currentTimeMillis()) }; buka(Intent(k, AlarmActivity::class.java).putExtra(Penerima.ID, d.pengingat.last().id)) }
    @Test fun setelahPonselMenyala() { Penerima().onReceive(k, Intent(Intent.ACTION_BOOT_COMPLETED)); assertTrue(shadowOf(k.getSystemService(android.app.AlarmManager::class.java)).scheduledAlarms.isNotEmpty()) }
}
