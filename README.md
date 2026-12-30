# CINVO

CINVO adalah aplikasi drama pendek untuk web dan Android, dengan antarmuka Bahasa Indonesia dan Inggris.

## Fitur

- Jelajahi katalog dan tonton episode yang tersedia.
- Simpan judul dan riwayat tonton di perangkat Android pada APK uji terbaru.
- Pilih subtitle yang tersedia atau gunakan terjemahan suara di perangkat untuk konten yang didukung. Model memerlukan unduhan awal.
- Kirim laporan gangguan otomatis dan dukung pengembangan melalui donasi sukarela.

Ketersediaan katalog, episode, pemutaran, dan subtitle dapat berbeda. Episode dengan status akses yang belum diketahui tidak otomatis dianggap terbuka.

## Pengembangan

Jalankan tes website dari direktori proyek:

```sh
node --test site/tests/*.test.mjs
```

Bangun APK debug dan jalankan tes unit Android:

```sh
cd android
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

APK debug ditujukan untuk pengujian, bukan rilis produksi. Penerbitan website dilakukan terpisah dari push kode; pertahankan konfigurasi dan rahasia yang sudah ada. Jangan simpan rahasia di repositori atau aplikasi.
