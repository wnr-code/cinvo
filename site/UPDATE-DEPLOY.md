# Pembaruan APK dalam CINVO

APK beta 0.3.2 (versionCode 4, ARM64) memeriksa channel `stable-github` pada origin API CINVO. Metadata channel tersebut sudah diterbitkan dengan versionCode 4, sehingga aplikasi 0.3.2 tidak menampilkan popup sampai versi lebih tinggi yang valid diterbitkan. Popup dan pengunduhan ada di dalam aplikasi; instalasi selalu memerlukan persetujuan sistem Android. Pengujian menyeluruh popup hingga instalasi pada perangkat ARM64 nyata masih diperlukan.

## Penandatanganan

Workflow `.github/workflows/signed-apk.yml` memakai secrets GitHub Actions yang sudah ada: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` dan `ANDROID_KEY_PASSWORD`. Jangan mengubah atau menimpa secrets tanpa memastikan sertifikatnya sama. Kunci asli dan cadangan kata sandinya harus tetap disimpan aman di luar repositori.

Sertifikat yang benar SHA-256 `18a65d42523d17113d83cffb1bf3f1b60b394380bb99ba40b709bea44edc4a6e`. APK lama 0.3.0 debug serta 0.3.1 yang sempat dibagikan menggunakan kunci berbeda; tidak dapat diperbarui langsung ke 0.3.2. Penggunanya harus diberi tahu bahwa mencopot aplikasi dapat menghapus data lokal.

## Menerbitkan versi berikutnya

1. Naikkan `versionCode` dan `versionName`, jalankan build, uji di perangkat dan verifikasi dengan `apksigner verify --print-certs` bahwa sertifikatnya cocok. Pastikan application ID `id.zevo.cinvo` dan ABI `arm64-v8a`.
2. Unggah APK ke bucket R2 `cinvo-apk` dengan key baru `updates/stable-github/arm64-v8a/<versionCode>.apk`. Jangan mengganti isi object versi yang sudah dipublikasikan.
3. Setelah APK terunggah dan terverifikasi, terbitkan `updates/stable-github/arm64-v8a/latest.json` dengan nilai aktual:

```json
{"enabled":true,"versionCode":5,"versionName":"0.3.3","sha256":"<SHA-256 APK aktual dalam 64 huruf heksadesimal kecil>","size":43769370,"notes":"Catatan pembaruan."}
```

`size` harus jumlah byte APK sebenarnya (contoh di atas hanya ilustrasi), maksimum 250.000.000 byte. Hitung hash menggunakan `sha256sum`. Jangan menerbitkan placeholder. Worker membuat path unduhan sendiri; uji metadata dan download melalui HTTPS, termasuk checksum dan signer. Menghapus metadata atau mengatur `enabled` menjadi `false` menonaktifkan pemberitahuan baru. Menerbitkan metadata berikutnya belum otomatis melalui workflow.
4. Untuk landing page, unggah APK juga dengan key `cinvo-beta-<versionName>-arm64.apk`, lalu perbarui `site/apk-download.mjs`, versi dan informasi halaman serta deploy Worker. Lihat `LANDING-DEPLOY.md`.

Aplikasi memeriksa ukuran, SHA-256, package ID, versi dan sertifikat yang sama sebelum membuka installer sistem, yang juga memverifikasi APK. Rotasi signing key otomatis belum didukung. Pengguna mungkin perlu mengizinkan CINVO menginstal aplikasi dari sumber ini.

## Draft gerbang update wajib

Mulai APK dengan gerbang baru, setiap startup menunggu respons metadata yang valid dengan `policyReady: true`. Saat offline, metadata tidak siap, APK rusak, atau server gagal, aplikasi menahan akses dan menampilkan coba lagi. ABI selain ARM64 saat ini tidak didukung oleh jalur ini. Ini keputusan pemilik; pengguna tidak dapat memakai fitur lokal ketika pemeriksaan gagal.

**Urutan rilis wajib:** deploy Worker yang mengirim `policyReady: true`, unggah APK signed yang diverifikasi, lalu terbitkan `latest.json` yang valid. Validasi URL dan metadata sebelum membagikan APK baru. Jangan nonaktifkan atau hapus manifest setelah APK dengan gerbang ini terpasang: itu akan menahan pengguna di layar pemeriksaan. Untuk mematikan kewajiban, terbitkan manifest valid dengan `required: false`; versi metadata boleh sama dengan versi terpasang. Metadata `required: true` hanya efektif bagi APK yang memahami field tersebut; APK lama tetap memperlihatkan pilihan nanti. Penginstalan tetap memerlukan persetujuan Android.
