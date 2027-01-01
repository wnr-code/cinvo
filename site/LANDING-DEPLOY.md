# Landing page unduhan CINVO

`landing.html` adalah sumber halaman. `landing-page.mjs` mengekspor HTML yang sama untuk Cloudflare Worker; setelah mengedit HTML, perbarui modul dengan JSON string encoding dan jalankan tes sinkronisasi.

Landing produksi berada di `https://cinvo.zevo.biz.id/`. Route `/unduh/cinvo-beta-arm64.apk` menggunakan binding R2 `CINVO_APK_BUCKET`, bucket `cinvo-apk`, dan key `cinvo-beta-0.3.1-arm64.apk`. Tanpa binding atau objek, route mengembalikan 503. Ketika menerbitkan APK berikutnya, unggah dan verifikasi objek versi baru sebelum mengubah key dan label landing; jangan mengganti objek versi yang sudah diterbitkan.

APK yang diterbitkan adalah beta release ARM64 0.3.1, versionCode 3, 43.769.370 byte, SHA-256 `c2b6ece13830777adb6e4a77f2b745308e00556b651d41982d242b9a5b578d67`. Ini menggunakan signing key tetap yang berbeda dari beta debug sebelumnya. Pengguna beta debug lama perlu mencopot dan memasang ulang satu kali, dengan risiko kehilangan data lokal. Tidak ada jaminan seluruh fungsi beta sudah siap produksi.

Ikuti `UPDATE-DEPLOY.md` untuk menerbitkan pembaruan versi berikutnya, termasuk menandatangani dengan kunci tetap dan memeriksa metadata, checksum serta installer. Tes: `node --test site/tests/*.test.mjs android/tests/*.test.mjs`.
