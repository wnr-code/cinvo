# Landing page unduhan CINVO

`landing.html` adalah sumber halaman. `landing-page.mjs` mengekspor isi HTML yang sama untuk Cloudflare Worker; setelah mengedit HTML, perbarui modul dengan JSON string encoding dan jalankan tes sinkronisasi.

Route `/unduh/cinvo-beta-arm64.apk` menggunakan R2 binding `CINVO_APK_BUCKET` dan objek dengan key tetap `cinvo-beta-arm64.apk`. Tanpa binding atau objek, route mengembalikan 503; tidak ada URL unduhan atau kredensial palsu yang disisipkan. Jangan mengunggah APK atau mengubah konfigurasi produksi tanpa memeriksa lingkungan dan persetujuan penerbitan.

Sebelum terbit: pilih dan tinjau APK, hubungkan binding bucket di konfigurasi deployment Cloudflare, unggah objek, periksa checksum, perbarui versi/arsitektur/ukuran dan label debug pada halaman jika perlu, lalu uji GET dan HEAD melalui domain produksi. File yang dipakai pratinjau lokal adalah build debug ARM64 `CINVO-Beta-ReelShort-Login-arm64.apk` (49.516.051 byte, SHA-256 `2846e1323c3308fcfe18975bb5761400172cbda2f23ea08972f535419b87e66a`); ini bukan rilis produksi.

Tes: `node --test site/tests/*.test.mjs android/tests/*.test.mjs`.
