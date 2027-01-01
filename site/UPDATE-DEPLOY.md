# Pembaruan APK dalam CINVO

Fitur ini memerlukan Worker terbaru, binding R2 dan metadata APK yang diterbitkan. Saat metadata memiliki versionCode yang sama dengan versi terpasang, popup tidak muncul. Endpoint menggunakan origin API CINVO yang sudah dipakai aplikasi. Update hanya untuk APK ARM64 dan memerlukan persetujuan pengguna pada installer Android. Jangan gunakan mekanisme ini untuk build yang didistribusikan melalui Google Play tanpa memeriksa kebijakannya.

## Status dan menyiapkan rilis

Channel `stable` memiliki metadata 0.3.1 (versionCode 3). Build 0.3.1 tidak menampilkan popup karena itulah versi saat ini; popup baru muncul setelah APK bertanda tangan sama dengan versionCode lebih tinggi dan metadata yang sesuai diterbitkan. Publikasi versi berikutnya belum otomatis oleh workflow. Build Android sudah lolos CI, tetapi alur popup sampai instalasi pada perangkat ARM64 belum diuji menyeluruh.

1. Gunakan signing key permanen CINVO dan simpan backup dengan aman; jangan simpan keystore atau kata sandi di repository. GitHub Actions secrets CINVO_UPDATE_RELEASE_* dipakai oleh workflow signed APK. Build debug CI memakai keystore sementara, sehingga **APK debug yang telah dibagikan memiliki sertifikat berbeda dari kunci rilis yang baru**. Periksa sertifikat APK terpasang dan APK baru menggunakan `apksigner verify --print-certs` dari Android SDK. Android hanya menerima pembaruan bila application ID dan signer kompatibel, serta versionCode meningkat. Jika key berbeda, instalasi pengganti tidak dapat dilakukan; mencopot versi lama dapat menghapus data. Jangan minta pengguna melakukannya tanpa pemberitahuan dan persetujuan.
2. Tingkatkan `versionCode` pada setiap APK baru dan verifikasi perangkat ARM64, package ID `id.zevo.cinvo`, ukuran dan checksum. Fitur ini hanya dapat mendeteksi versi setelah pengguna memasang build yang memuat updater.
3. Hubungkan R2 sebagai `CINVO_APK_BUCKET` pada Worker dan deploy dengan prosedur yang disetujui. Pada bucket, unggah APK terlebih dahulu sebagai `updates/stable/arm64-v8a/<versionCode>.apk` (release) atau `updates/beta-debug/arm64-v8a/<versionCode>.apk` (debug). Hindari mengganti isi object versi yang sudah diterbitkan.
4. Setelah APK tersedia, unggah `updates/stable/arm64-v8a/latest.json` (atau channel `beta-debug`) dengan contoh berikut; nilai harus diganti dengan data APK yang telah diverifikasi:

```json
{"enabled":true,"versionCode":4,"versionName":"0.3.2","sha256":"<64 huruf heksadesimal kecil>","size":49516051,"notes":"Perbaikan dan peningkatan stabilitas."}
```

`size` adalah jumlah byte APK yang sebenarnya; maksimum 250.000.000 byte. `sha256` dihitung dari APK sebenarnya, misalnya `sha256sum namafile.apk`. Jangan menerbitkan placeholder. Metadata disajikan hanya jika valid; server membuat path unduhan sendiri. Uji endpoint metadata dan unduhan dengan HTTPS, termasuk checksum dan signer, sebelum rilis. Menghapus metadata atau mengatur `enabled` ke `false` menghentikan pemberitahuan baru; ini bukan mekanisme pencabutan update yang sudah diunduh.

Aplikasi memverifikasi ukuran, SHA-256, package ID, versi dan sertifikat penandatangan yang sama sebelum membuka installer sistem. Pemeriksaan ini tidak menggantikan verifikasi signature APK oleh Android. Tidak mendukung rotasi signing key otomatis. Instalasi mungkin membutuhkan izin instal aplikasi dari sumber ini.
