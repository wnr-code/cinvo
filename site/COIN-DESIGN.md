# Rancangan implementasi CINVO Coin — belum aktif

Keputusan pemilik: isi Coin melalui Zevo Pay yang sudah ada, satu webhook Trakteer pusat, komentar publik di halaman judul dan komunitas, dan teks komentar boleh disimpan di D1. Login CINVO diperlukan untuk dompet. Jangan deploy/menagih sebelum integrasi dan pengujian selesai.

## Model awal yang diusulkan

- Paket tanpa bonus: Rp10.000 = 50 Coin; Rp20.000 = 100 Coin; Rp50.000 = 250 Coin. Satu komentar = 10 Coin. Nilai dasar setara Rp2.000 per komentar; total yang dibayar saat checkout dapat mencakup biaya penyedia yang harus ditampilkan. Jangan membulatkan tanpa persetujuan.
- Paket dan biaya komentar ditetapkan backend dan disimpan sebagai snapshot pada order. APK tidak menentukan nominal, jumlah Coin atau harga transaksi. Jangan campur pembelian Coin dengan donasi sukarela dalam peringkat donasi.
- CINVO yang menyimpan komentar; Trakteer menangani pembayaran top-up, bukan transaksi pada setiap komentar. Tidak perlu meneruskan teks komentar ke Trakteer atau mengubah Zevo Pay untuk alur ini.

## Perlu diimplementasikan sebelum aktif

1. Order top-up milik akun, idempotency key unik, snapshot paket dan nominal; endpoint pembuatan pembayaran menggunakan kredensial Zevo yang sudah tersedia di backend, bukan APK.
2. Webhook Zevo berautentikasi dan pemeriksaan `payment_id`, `order_id`, referensi, mata uang, nominal dan status; penambahan Coin harus atomik dan sekali saja. Reconciliation status yang terautentikasi harus aman dari balapan dengan webhook; tidak mempercayai redirect atau status klien. Uji callback berulang, tertunda dan tidak cocok, serta kegagalan parsial.
3. Buku besar saldo append-only dengan kredit dan debit unik. Debit 10 Coin dan penyimpanan komentar terjadi dalam satu transaksi database, cek saldo dan idempotensi dari server; request ulang tidak boleh memotong dua kali. Penghapusan/moderasi komentar tidak otomatis mengembalikan saldo tanpa kebijakan yang disetujui.
4. Komentar terkait ID provider/judul yang valid, batas panjang, render teks aman, laporan, moderasi, pembatasan spam, privasi dan penghapusan; nama akun tampil publik dengan pemberitahuan. Hindari mengirim teks ke Zevo jika tidak diperlukan.
5. Rekonsiliasi dan penanganan refund/chargeback, dukungan pengguna, kebijakan masa berlaku, penghapusan akun dan saldo, serta peraturan yang berlaku harus dirumuskan sebelum uang sungguhan diterima.
6. Migrasi D1 dengan backup serta uji migrasi dan rollback yang tidak kehilangan transaksi; tidak menyentuh tabel donasi eksisting tanpa rencana. Pastikan binding database yang digunakan untuk akun, donasi, Coin dan komentar menunjuk database yang sama bila query membutuhkan join.
7. Android: dompet, paket, QRIS/checkout, status pending dan saldo, form komentar dan daftar komunitas/judul. Login akun, rating, akses provider dan pembaruan harus diuji terpisah dan end-to-end.

## Status

Rancangan saja. Belum ada wallet, penagihan Coin, komentar publik atau fitur moderasi yang siap digunakan. Belum ada perubahan atau deploy Zevo Pay; pengguna telah mengizinkan perubahan bila diperlukan, namun jalur top-up yang ada secara prinsip tidak memerlukannya.

## Penempatan antarmuka yang direncanakan

- Detail drama: bagian **Diskusi** setelah informasi judul dan sebelum konten rekomendasi; pratinjau singkat dan tombol lihat semua. Halaman diskusi menampilkan judul drama yang jelas, daftar komentar dan tombol tulis komentar.
- Komunitas: satu daftar lintas judul, dengan nama drama dan provider pada setiap kartu, agar komentar tidak kehilangan konteks. Membuka kartu menuju diskusi judul terkait. Navigasi utama tetap tersedia saat berpindah provider.
- Komposer: tampilkan saldo, harga 10 Coin dan nama akun yang akan terlihat publik sebelum konfirmasi. Jika saldo kurang, tawarkan isi Coin tanpa kehilangan draf; jangan potong saldo hingga konfirmasi server. Setelah dikirim, tampilkan status menunggu moderasi, bukan mengklaim langsung tayang.
- Dompet: saldo, paket dengan nilai Coin dan nominal, status transaksi serta riwayat; jumlah akhir dan potensi biaya dipastikan sebelum pengguna membayar. Selalu bedakan pending dari berhasil.

Status implementasi tambahan: skema D1 dan handler komentar nonaktif telah dibuat sebagai pekerjaan lokal. Pengujian SQLite memeriksa debit atomik, saldo tidak negatif saat dua permintaan bersamaan, dan idempotensi dasar. Handler belum dirutekan. Alur top-up, penyelesaian webhook, moderasi, seluruh UI Android, pengujian D1/Android terpadu, kebijakan transaksi dan migrasi produksi masih belum selesai. Jangan mengaktifkan flag atau melakukan migrasi untuk pengguna hingga semuanya tersedia.

## Progres implementasi lokal

Endpoint dompet, buat order, status order dan komentar ditambahkan di Worker, tetapi hanya menjawab jika `CINVO_COIN_ENABLED=true`; flag tidak disetel di produksi. Order Coin menggunakan referensi `coin-<UUID>` agar tidak mungkin tertukar dengan UUID donasi biasa. Webhook yang ada diperluas setelah persetujuan pemilik: verifikasi HMAC tetap sama dan transaksi non-Coin kembali ke handler donasi semula. Webhook Coin menggunakan pencocokan nominal, mata uang, referensi dan ID, serta transaksi D1 untuk event dan kredit. Pengujian lokal masih memakai mock D1 untuk fungsi webhook dan SQLite untuk trigger; ini belum menggantikan uji integrasi D1 dan provider yang sebenarnya.

Masih wajib: limiter pembuatan order, penanganan pembatalan/refund dan rekonsiliasi, moderasi, UI Android dan pengujian end-to-end, serta perbaikan integrasi peringkat donasi/akun. Jangan aktifkan pembayaran atau deploy migrasi sebelum semuanya tuntas.

Penambahan berikutnya: batas per akun untuk order dan komentar, endpoint moderasi backend dengan token rahasia terpisah dan log perubahan yang tidak dapat diubah, serta pengujian SQLite untuk query event dan pembatasan. Semua tetap nonaktif dan belum diterapkan ke D1 produksi. Penolakan/penyembunyian komentar belum memiliki kebijakan pengembalian Coin; jangan mulai menagih sampai kebijakan tersebut ditetapkan dan dijelaskan kepada pengguna. Antarmuka moderasi dan aplikasi Android juga belum dibuat.

Keputusan pemilik: komentar ditolak sebelum tayang dikembalikan 10 Coin secara otomatis satu kali. Trigger lokal menjalankan pengembalian dalam transaksi moderasi; komentar yang sudah dikembalikan tidak dapat diterbitkan ulang. Komentar yang disembunyikan setelah sempat tayang belum otomatis dikembalikan; kebijakan kondisi itu belum ditetapkan.

## Profil dan tanda identitas (pekerjaan lokal belum aktif)

Pemilik menyetujui nama, foto, dan sampul terlihat publik; sampul bawaan Aurora/Ocean/Sunset disiapkan. Endpoint profil draft hanya mendukung nama dan pilihan sampul: unggah foto, penghapusan foto, penyimpanan gambar aman, moderasi, akses profil publik, integrasi komentar dan sinkronisasi Android belum tersedia. Jangan klaim unggah sudah bekerja atau aktifkan endpoint sampai lengkap.

Mahkota Coin terpisah dari border/mahkota donasi: hak Coin harus berasal dari kredit top-up terverifikasi; donasi hanya dari pembayaran PAID yang sudah mendapat persetujuan publik. Tingkat bulanan disetujui pemilik: Bronze Rp1–49.999, Silver Rp50.000–99.999, Gold Rp100.000 ke atas; bulan mengikuti Asia/Jakarta. Mekanisme donasi akun dan persetujuannya belum selesai, sehingga lencana belum siap dipublikasikan. Komponen Compose dompet baru masih presentasional dan belum dihubungkan ke APK; belum dikompilasi.

Status lanjutan: layar diskusi Android dan integrasi data nama profil serta lencana terverifikasi ke API komentar telah dibuat dalam draft. Build Android untuk commit 3df6024 sukses; revisi kecil setelahnya masih perlu build ulang. Komponen layar belum dihubungkan ke navigasi. Retry komentar mempertahankan ID ketika respons tidak pasti, tetapi persistensi andal melintasi force-close/crash masih perlu diselesaikan sebelum pembayaran diaktifkan. Uji SQLite lokal kini juga menjalankan query komentar bersama tabel akun, Coin, profil dan donasi. Unggah avatar ke server, peninjauan foto, rekonsiliasi pembayaran, tampilan dompet terhubung, dan E2E tetap belum selesai.

## Progres lanjutan yang masih gated

- Outbox komentar terenkripsi menyimpan ID dan isi sebelum request; satu request tidak dapat ditimpa request berbeda, dan pembersihan mensyaratkan ID yang sama. Uji emulator untuk versi dasar penyimpanan terenkripsi berhasil; build dan uji revisi terbaru masih berjalan.
- Status order Coin dapat melakukan rekonsiliasi dengan respons Zevo yang diautentikasi, memeriksa payment/order/amount/requested_amount/currency sebelum kredit; callback dan rekonsiliasi tidak boleh mengkredit dua kali. Perlu uji integrasi Zevo dan D1 nyata serta penanganan refund/chargeback.
- Draft unggah avatar menggunakan binding Cloudflare Images dan R2 privat, persetujuan publik, pembatasan ukuran/permintaan, re-encode WebP, penghapusan metadata, antrean moderasi dan kontrol akses. Ini **belum dikonfigurasi, diterapkan atau diuji dengan Cloudflare nyata**. Diperlukan peninjauan keamanan, batas/biaya binding, uji objek tertinggal dan pembersihan gambar lama, serta alat moderasi praktis sebelum produksi. Jangan set CINVO_AVATAR_ENABLED.
- Layar editor, dompet dan diskusi masih belum terhubung ke navigasi. Perlu implementasi/tes alur QRIS, draft order yang dipulihkan setelah crash, penempatan UI, state gambar, kebijakan penggunaan dan refund, serta uji akun nyata.

Uji emulator `53115659206` berhasil untuk penyimpanan outbox dasar. Daftar order terbaru dan flag baca dompet terpisah telah ditambahkan agar pengguna tetap dapat menemukan order dan membaca saldo saat penjualan baru dijeda. Avatar upload/moderasi masih draf: status, metadata stripping, transisi moderasi dan sebagian penghapusan diujikan memakai mock/SQLite, belum diuji pada binding Cloudflare yang nyata. Diperlukan prosedur penghapusan objek R2 lama/yatim dan siklus retensi sebelum aktivasi.

## Uji terbatas Coin — persiapan 2027-01-01

- Dompet telah dihubungkan ke menu Profil dalam draft APK; akses tetap memerlukan sesi akun. Belum dipublikasikan dan belum dibuktikan dengan login Google nyata.
- Pengujian sintetis menggunakan runtime Worker dan D1 lokal menjalankan pembuatan ulang order dengan ID sama, penolakan signature/nominal salah, callback, replay, dan balapan callback dengan rekonsiliasi status. Saldo bertambah satu kali untuk tiap order. Tes ini tidak membuat pembayaran dan tidak menyentuh D1 produksi.
- D1 menghitung perubahan trigger saldo bersama update order: respons `changes` dapat bernilai 2. Handler telah diperbaiki agar transaksi yang berhasil tidak salah dikembalikan sebagai kegagalan webhook.
- Mode beta hanya mengizinkan satu `CINVO_COIN_BETA_ACCOUNT` jika `CINVO_COIN_BETA_MODE=true`; jika mode atau identitas tidak sesuai, pembuatan order ditolak dan UI menyatakan penjualan tidak tersedia. Ini masih draft, belum disetel di produksi. Penyelesaian order yang sudah dibuat tetap tersedia ketika penjualan dijeda.
- D1 produksi saat ini belum memiliki tabel akun/Coin; akun Google, migrasi dengan backup, backend dan APK bertanda tangan masih perlu dirakit dan diuji terpadu sebelum transaksi nyata. Jangan kirim APK ini seolah-olah Coin sudah berfungsi dan jangan membuka penjualan publik untuk percobaan.
