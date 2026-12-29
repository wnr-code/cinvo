# CINVO

**Cinema & Video · Stories Beyond Limits.** Proyek aplikasi Android dan halaman prototipe `https://cinvo.zevo.biz.id`.

## Status
- Android native Kotlin / Compose: beranda, pencarian dan filter, detail serta pemutar untuk satu video demonstrasi. Katalog fiktif, bukan konten produksi.
- Website adalah prototipe terpisah, tidak menandakan API atau APK sudah selesai.
- Katalog contoh dimuat dari API CINVO dengan cadangan lokal saat jaringan gagal. Belum ada video asli, akun, atau katalog produksi. Sumber video dan poster nyata memerlukan izin, dan direncanakan diputar langsung dari penyedia yang mengizinkan.

## Android & CI
- Build dijalankan menggunakan **JDK 27**, **Gradle 9.9.4**, **Android Gradle Plugin 9.5.3**, Kotlin 2.4.21 dan Android compile SDK 37.1.
- JDK untuk menjalankan build berbeda dari target bytecode Android; bytecode ditargetkan ke JVM 17 agar kompatibel dengan toolchain Android. Versi- versi tersebut perlu terus diverifikasi lewat CI, termasuk lint dan pengujian perangkat.
- `./gradlew :app:assembleDebug :app:testDebugUnitTest` dari direktori `android` menghasilkan debug APK bila build sukses.
- Workflow `.github/workflows/android.yml` mengunggah `CINVO-debug-apk` sebagai artifact; uji emulator bisa dijalankan manual. Debug APK bukan release production dan sertifikat debug dapat berubah antar runner.
- Tidak ada keystore atau rahasia produksi disertakan. Logo aplikasi berasal dari aset yang disediakan pemilik proyek.

## Website
`site/index.html` dan `site/worker.mjs` adalah halaman contoh dan API katalog contoh untuk subdomain. Worker saat ini dikelola terpisah; push ke GitHub **tidak otomatis** memperbarui domain. Semua judul adalah contoh fiktif, dan pemutar menggunakan video demonstrasi publik dari MDN.
