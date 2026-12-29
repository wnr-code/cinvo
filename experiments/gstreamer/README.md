# GStreamer: pengujian terpisah

`./smoke.sh` memeriksa instalasi GStreamer lokal menggunakan sumber video dan audio sintetis. Tidak menggunakan URL provider, DRM, kunci, atau video pengguna. Dibutuhkan `gst-launch-1.0`, `gst-inspect-1.0`, dan elemen GStreamer Base termasuk Opus/Ogg.

Ini hanya smoke test desktop, bukan prototipe Android dan bukan uji `gst-plugins-rs`. Hasil lulus tidak membuktikan stream ShortMax dapat diputar. Media3 tetap digunakan di APK. Pengujian Android, performa, subtitle, ukuran APK, serta kompatibilitas plugin harus dilakukan secara terpisah sebelum keputusan integrasi.
