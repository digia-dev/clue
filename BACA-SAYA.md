# Clue untuk Android

Aplikasi pencatat dan pengingat pribadi. Kotlin dan Jetpack Compose, Android 9 ke atas.

- `data/`: isi data, pembaca kalimat, mesin pengingat, dan laporan. Tidak menyentuh Android, jadi mudah diuji.
- `sistem/`: penyimpanan, alarm, notifikasi, widget, email, Google Calendar, dan PDF.
- `ui/`: semua layar.

Membangun: `gradle :app:assembleRelease` dengan Android SDK 36. Menguji: `gradle :app:testDebugUnitTest`.

Agar pembaruan bisa dipasang di atas versi lama, berkas .apk harus ditandatangani dengan kunci yang sama.
Kuncinya `clue-rilis.jks`, dan sandinya ada di `kunci.properties`. Salin `kunci.properties` ke folder ini sebelum membangun.
Kedua berkas itu tidak disertakan dalam arsip kode.
