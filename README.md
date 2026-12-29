# CINVO

**Cinema & Video · Stories Beyond Limits.** Proyek aplikasi Android dan halaman prototipe `https://cinvo.zevo.biz.id`.

## Status
- Website `https://cinvo.zevo.biz.id` menggunakan katalog nyata yang diambil dari halaman publik NetShort, ShortMax, dan FlickReels. Setiap sumber memiliki ID terpisah; jumlahnya bergantung pada isi halaman yang diambil.
- Detail dan daftar episode NetShort dibaca dari metadata publik. ShortMax menampilkan maksimal 24 tautan episode yang muncul pada halaman detail, bukan jaminan daftar lengkap; akses episode belum diverifikasi. Pemutaran episode katalog dan detail episode platform lain belum terhubung. Lima platform lain belum terhubung; tidak ada konten fiktif sebagai pengganti.
- Halaman `/watch` menyediakan tampilan 9:16, informasi judul dan navigasi episode NetShort/ShortMax; belum ada pemutaran episode katalog.
- Halaman `/player` mendukung URL HTTPS langsung (MP4/WebM, HLS dan DASH) tanpa penyimpanan URL; HLS.js dan dash.js dimuat dari CDN hanya saat dibutuhkan. Ketersediaan format tergantung browser dan CORS sumber. Player belum menerima episode katalog secara otomatis.
- Parser metadata ReelShort bersifat eksperimen lokal dan tidak terhubung ke UI: pengambilan upstream dari Worker gagal HTTP 403 saat diuji.
- Android native memiliki pemilih platform dan pemutar Media3, tetapi pemutaran judul dari platform tersebut belum terhubung.
- API dan halaman CINVO saat ini tidak menggunakan Sansekai sebagai upstream. Respons Sansekai hanya diperiksa sebagai referensi terpisah.

## Android & CI
- Build dijalankan menggunakan **JDK 27**, **Gradle 9.9.4**, **Android Gradle Plugin 9.5.3**, Kotlin 2.4.21 dan Android compile SDK 37.1.
- JDK untuk menjalankan build berbeda dari target bytecode Android; bytecode ditargetkan ke JVM 17 agar kompatibel dengan toolchain Android. Versi- versi tersebut perlu terus diverifikasi lewat CI, termasuk lint dan pengujian perangkat.
- `./gradlew :app:assembleDebug :app:testDebugUnitTest` dari direktori `android` menghasilkan debug APK bila build sukses.
- Workflow `.github/workflows/android.yml` mengunggah `CINVO-debug-apk` sebagai artifact; uji emulator bisa dijalankan manual. Debug APK bukan release production dan sertifikat debug dapat berubah antar runner.
- Tidak ada keystore atau rahasia produksi disertakan. Logo aplikasi berasal dari aset yang disediakan pemilik proyek.

## Website
`site/index.html` adalah sumber HTML; `site/page.mjs` adalah modul hasil serialisasi HTML untuk Worker. Katalog diproses dari sumber asli melalui route server-side, tanpa menyimpan video atau gambar di R2. Pengambilan dari halaman utama tidak menjamin seluruh rilis atau seluruh episode terdaftar. Header cache respons katalog menyarankan maksimum 120 detik; perilaku cache dapat berbeda menurut konfigurasi CDN.

Jalankan tes Worker dengan `node --test site/tests/*.test.mjs`. Deployment Worker dilakukan terpisah dari push GitHub dan harus mempertahankan binding dan secret yang sudah ada. Jangan menyimpan credential di repo atau klien.

Versi debug belum merupakan rilis produksi. Pembayaran, premium, laporan error lengkap, hak pemutaran, episode dan integrasi lima sumber lain belum selesai.
