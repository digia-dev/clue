package id.clue.app

import android.app.Application
import id.clue.app.sistem.Gudang
import id.clue.app.sistem.Kabar

class Clue : Application() {
    override fun onCreate() {
        super.onCreate()
        Kabar.siapkan(this)
        Gudang.siap(this)
    }
}
