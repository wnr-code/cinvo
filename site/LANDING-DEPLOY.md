# Landing page unduhan CINVO

`landing.html` adalah sumber halaman. `landing-page.mjs` mengekspor HTML yang sama untuk Cloudflare Worker; setelah mengedit HTML, perbarui modul dengan JSON string encoding dan jalankan tes sinkronisasi.

Landing produksi berada di `https://cinvo.zevo.biz.id/`. Route `/unduh/cinvo-beta-arm64.apk` menggunakan binding R2 `CINVO_APK_BUCKET`, bucket `cinvo-apk`, dan key `cinvo-beta-0.3.2-arm64.apk`. Tanpa binding atau objek, route mengembalikan 503. Ketika menerbitkan APK berikutnya, unggah dan verifikasi objek versi baru sebelum mengubah key dan label landing; jangan mengganti objek versi yang sudah diterbitkan.

APK yang diterbitkan adalah beta release ARM64 0.3.2, versionCode 4, 43.769.370 byte, SHA-256 `06c760be5a0001a9597b0bb2268656cb781c58d6de0a114c8c209f896c21b769`. APK ini ditandatangani dengan kunci GitHub Actions yang telah ada. Sertifikatnya berbeda dari APK debug 0.3.0 dan APK 0.3.1 yang sempat dibagikan, sehingga pengguna APK tersebut perlu mencopot dan memasang ulang, dengan risiko kehilangan data lokal. Tidak ada jaminan seluruh fungsi beta sudah siap produksi.

Ikuti `UPDATE-DEPLOY.md` untuk menerbitkan versi berikutnya. Tes: `node --test site/tests/*.test.mjs android/tests/*.test.mjs`.
