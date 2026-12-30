# CINVO

**Cinema & Video · Stories Beyond Limits.** Proyek aplikasi Android dan halaman prototipe `https://cinvo.zevo.biz.id`.

## Status
- Website menggunakan katalog nyata NetShort, ShortMax, FlickReels, dan ReelShort; identitas judul dan episode tetap mengikuti masing-masing penyedia.
- Detail NetShort, ShortMax, FlickReels, dan ReelShort menampilkan daftar episode dan tanda akses yang dibaca dari sumber. Jika status tidak diketahui, status tidak ditebak.
- Pemutaran katalog NetShort sudah diuji pada web dan Media3 Android untuk sejumlah episode. Pada pengaturan bahasa Indonesia, versi NetShort Indonesia yang terhubung oleh sumber diprioritaskan bila tersedia; subtitle Indonesia dipilih jika sumber menyediakannya.
- Pemutaran ReelShort mengikuti batas berbayar sumber: hanya episode sebelum `paid_start` (atau buku yang ditandai `is_paid=0`) yang dilayani, dan URL stream yang kebetulan ada pada SSR episode berbayar tidak diperlakukan sebagai hak akses. Verifikasi end-to-end dari Worker produksi masih diperlukan karena `reelshort.com` memblokir sebagian alamat IP pusat data.
- Pemutaran ShortMax dan FlickReels belum terbukti dapat digunakan di CINVO. Proxy ShortMax bersifat eksperimental; jangan menganggap video tersedia hanya karena playlist atau segmen berhasil diambil. Lima penyedia lain (PineDrama, DramaBox, Melolo, FreeReels, GoodShort) belum terhubung sebagai katalog video produksi.
- Bahasa antarmuka tidak menerjemahkan suara atau subtitle secara otomatis. Metadata serta akses tetap bergantung pada sumber. Tidak ada katalog contoh atau pengalihan ke pemutar pihak ketiga.
- API dan halaman CINVO tidak menggunakan Sansekai sebagai upstream produksi. Akun, premium, dan laporan otomatis belum selesai.
- Donasi sukarela memakai Zevo Pay QRIS melalui backend Worker dan D1 khusus; secret tidak ada di klien, percobaan idempoten, dan status hanya dianggap lunas setelah diverifikasi melalui API atau callback. Transaksi pembayaran nyata belum diuji end-to-end; jangan klaim telah berhasil sebelum diverifikasi.

## Android & CI
- Build dijalankan menggunakan **JDK 27**, **Gradle 9.9.4**, **Android Gradle Plugin 9.5.3**, Kotlin 2.4.21 dan Android compile SDK 37.1.
- JDK untuk menjalankan build berbeda dari target bytecode Android; bytecode ditargetkan ke JVM 17 agar kompatibel dengan toolchain Android. Versi- versi tersebut perlu terus diverifikasi lewat CI, termasuk lint dan pengujian perangkat.
- `./gradlew :app:assembleDebug :app:testDebugUnitTest` dari direktori `android` menghasilkan debug APK bila build sukses.
- Workflow `.github/workflows/android.yml` mengunggah `CINVO-debug-apk` sebagai artifact; uji emulator bisa dijalankan manual. Debug APK bukan release production dan sertifikat debug dapat berubah antar runner.
- Tidak ada keystore atau rahasia produksi disertakan. Logo aplikasi berasal dari aset yang disediakan pemilik proyek.

## Website
`site/index.html` adalah sumber HTML; `site/page.mjs` adalah modul hasil serialisasi HTML untuk Worker. Katalog diproses dari sumber asli melalui route server-side, tanpa menyimpan video atau gambar di R2. Pengambilan dari halaman utama tidak menjamin seluruh rilis atau seluruh episode terdaftar. Header cache respons katalog menyarankan maksimum 120 detik; perilaku cache dapat berbeda menurut konfigurasi CDN.

Jalankan tes Worker dengan `node --test site/tests/*.test.mjs`. Deployment Worker dilakukan terpisah dari push GitHub dan harus mempertahankan binding dan secret yang sudah ada. Jangan menyimpan credential di repo atau klien.

Versi debug belum merupakan rilis produksi. Pembayaran premium, laporan error lengkap, hak pemutaran, serta integrasi penyedia lain belum selesai.

## Donasi Zevo Pay
- Worker membutuhkan secret `CGS_APP_API_KEY`, `CGS_WH_SECRET` dan binding D1 `DONATION_DB`; skema awal berada di `site/donations-schema.sql`. Pertahankan seluruh binding saat deployment.
- Tidak ada penyimpanan raw IP, nama, email, atau secret checkout di D1 CINVO. Pembatasan percobaan memakai digest terikat waktu; callback yang tidak cocok tidak diakui.
- Uji otomatis menggunakan respons simulasi, bukan transaksi sungguhan. Konfirmasi webhook di Zevo Pay dan lakukan pengujian transaksi nyata hanya dengan persetujuan pemilik; redirect kembali bukan bukti lunas.

### Metadata FlickReels yang disediakan pengguna
Katalog FlickReels menggabungkan data beranda sumber dengan snapshot 1.454 judul dari CSV yang diberikan pengguna. Snapshot hanya memuat ID, judul, dan halaman episode pertama; bukan daftar URL video atau bukti akses. Judul dan status akses episode tetap diperiksa pada sumber saat dibuka. Jika metadata sumber tidak tersedia, snapshot masih dapat dicari, tetapi detail dan pemutaran tidak dijamin. URL media untuk episode terbuka diperoleh ulang dari halaman episode publik yang dipilih dan tidak disimpan sebagai URL permanen.

Pilihan ID/EN meminta katalog berbahasa sesuai sumber untuk NetShort, ShortMax, FlickReels, dan ReelShort; versi bahasa menggunakan identitas sumbernya masing-masing. Snapshot FlickReels ID dan EN dipisahkan dan bukan bukti akses episode. Bila judul, poster, atau subtitle bahasa yang dipilih tidak tersedia dari sumber, aplikasi tidak membuat terjemahan atau poster sumber palsu; APK menampilkan poster cadangan CINVO untuk gambar yang gagal dimuat. ShortMax dapat menampilkan nomor episode ketika sumber tidak menyediakan ID episode, tanpa menganggap nomor tersebut sebagai ID sumber dan tanpa mengubah status akses.
