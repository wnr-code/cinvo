# CINVO — audit autentikasi dan rancangan UniversalLoginHandler

Status: audit statis source Android dan adapter repository, serta pengamatan halaman login WeTV dalam keadaan belum masuk. Fondasi UniversalLoginHandler WeTV sedang diintegrasikan setelah audit; modul tersebut belum mendukung isolasi profil, logout, callback atau provider lain. Ini bukan klaim audit lengkap perilaku server, audit keamanan menyeluruh, atau pembuktian login dengan akun nyata. Branch `feature/archive-local-library`, commit `4752d88`. Tidak ada kredensial, cookie, atau token yang dikumpulkan untuk audit ini.

## Ringkasan

- Saat audit awal, CINVO belum memiliki UniversalLoginHandler, callback OAuth Android terdaftar, atau logout per provider. Implementasi fondasi sesudah audit terbatas pada alur WeTV; callback dan logout tetap unsupported.
- WeTV memiliki tombol akun dan pembacaan status dari atribut DOM resmi. Status signed-in, persistensi akun sungguhan, dan login sosial belum diverifikasi dengan akun nyata. WeTV dapat mencabut atau mengakhiri sesi kapan saja.
- WebView Android yang ada menggunakan penyimpanan default bersama; ini bukan isolasi profil per provider yang kuat. Situs berbeda biasanya dibatasi kebijakan origin/cookie browser, tetapi provider bisa memakai domain identitas pihak ketiga yang sama. Jangan menjanjikan logout terisolasi dengan memanggil `removeAllCookies()` atau `WebStorage.deleteAllData()` pada penyimpanan bersama.
- Google tidak mengizinkan OAuth melalui embedded user-agent yang dikendalikan aplikasi. Custom Tab merupakan pengalaman browser dalam konteks aplikasi dan bisa diluncurkan otomatis, tetapi merupakan proses/penyimpanan browser yang terpisah dari WebView. Menyelesaikan login WeTV di Custom Tab **tidak otomatis** membuat WebView WeTV masuk. Diperlukan integrasi/handoff resmi yang didukung WeTV, atau arsitektur tampilan yang memakai sesi browser tersebut secara konsisten. Jika tidak tersedia, tampilkan metode sebagai tidak didukung; jangan mengakali, menyalin cookie, atau mengklaim berhasil.

## Inventaris WebView dan tombol

Semua lokasi di `android/app/src/main/java/id/zevo/cinvo/MainActivity.kt`; nomor baris mengacu pada commit audit.

| Lokasi | Fungsi | Navigasi/keterkaitan login |
|---|---|---|
| 1113 | Dialog donasi profil | Hanya `https://cinvo.zevo.biz.id/donasi`; bridge QR; bukan login provider. |
| 1587 | `ArchivedOfficialPlayer` untuk ShortMax dan ReelShort | WebView + WebChromeClient default. Navigasi utama dibatasi host awal `www.shorttv.live` / `www.reelshort.com`; tombol `Halaman / akun` menampilkan halaman resmi, bukan handler login. Redirect OAuth lintas host diblokir; popup/callback belum ditangani khusus. |
| 1813 | `WeTVPlayer` | Host navigasi utama `wetv.vip`; third-party cookies diizinkan untuk WebView ini. Tombol `Akun` memanggil `WeTVLogin`. Redirect utama lintas host diblokir; tidak ada penanganan popup/callback OAuth khusus. |
| 2028, 2129 | Dua dialog donasi di pemutar | Hanya `/donasi`; bridge QR; bukan login provider. |

`WeTVLogin.kt`: pemicu `header ... span.login` / `profile_button`; pemeriksaan `header [dt-eid="profile_button"]` pada origin WeTV dengan `is_login=0/1`, selain itu `unknown`. Pemantauan dan flush cookie ada pada kode beta, tetapi tidak membuktikan keberhasilan login atau mendukung logout.

Manifest hanya memiliki launcher `MainActivity`; tidak ada intent filter callback, App Links, Activity Result OAuth, atau penanganan redirect khusus. Tidak ditemukan `onCreateWindow`, pengelolaan popup OAuth, maupun fitur logout per provider di source Android yang ditinjau. `Diagnostics` memiliki stage `login` dan laporan beta menyertakan versi/build type; tidak mengirim password atau cookie secara sengaja.

## Matriks provider

Ini adalah status **implementasi CINVO yang ditemukan**, bukan daftar definitif seluruh metode login situs provider. URL berikut adalah origin halaman/katalog yang diketahui, bukan asumsi URL login/callback.

| Provider | Integrasi saat ini | Tombol/URL login yang terkonfirmasi di CINVO | Metode dan callback |
|---|---|---|---|
| WeTV (`wetv.vip`) | WebView resmi khusus dan tombol Akun | Tombol profil pada halaman episode memunculkan dialog login; tidak ada URL login statis terverifikasi. Pada halaman publik yang diuji terlihat pilihan Google, Facebook, dan Line. | Hasil login, callback, logout, dan dukungan resmi Google/Facebook di dalam CINVO belum terverifikasi. Google tidak boleh dijalankan dalam embedded user-agent yang dikendalikan CINVO. |
| ShortMax (`www.shorttv.live`) | Pemutar resmi WebView untuk jalur halaman resmi; konten lain memakai player CINVO | Tombol `Halaman / akun` membuka permukaan situs; tombol/URL autentikasi spesifik tidak ditemukan dalam kode. | Belum dipetakan/dibuktikan. Redirect lintas host utama diblokir. |
| ReelShort (`www.reelshort.com`) | Pemutar resmi WebView untuk jalur tertentu; fallback katalog/detail melalui HTTP | Tombol `Halaman / akun`; tidak ada tombol/URL autentikasi spesifik di kode. | Belum dipetakan/dibuktikan. Redirect lintas host utama diblokir. |
| NetShort (`netshort.com`), FlickReels (`www.flickreels.net`), MoboReels (`www.moboreels.com`), Sereal+ | Adapter katalog/detail dan player CINVO; tidak ditemukan WebView login khusus | Tidak ditemukan tombol atau URL login provider dalam source Android yang diaudit. | Metode, callback, dan handoff resmi belum diverifikasi; jangan menganggap login ke situs otomatis mengautentikasi player/API CINVO. |
| PineDrama, DramaBox, Melolo, FreeReels | Ditampilkan tetapi `ready=false` | Tidak ditemukan implementasi login aktif. | Belum dipetakan; tetap nonaktif sampai ada integrasi resmi dan pengujian. |
| DramaNova, GoodShort | Nama ada dalam model backend; bukan platform aktif dalam daftar UI yang diaudit. | Tidak ditemukan handler login. | Belum dipetakan. |

Adaptasi server-side `site/*-catalog.mjs`, `*-detail.mjs`, dan provider lain mengambil/menormalkan katalog atau metadata; ini bukan bukti dukungan transfer sesi user. `ReelshortClient` memiliki jalur fallback HTTP dan parser; jangan masukkan HTML/cookie autentikasi ke layanan parsing tanpa desain privasi dan dukungan resmi.

## Rancangan modul tunggal

`UniversalLoginHandler` menjadi satu orchestrator yang dimiliki lapisan aplikasi, dengan adapter per provider sebagai konfigurasi/implementasi kecil. Ia mengelola lifecycle, routing, state machine, hasil, pengembalian ke halaman, dan logout; bukan kumpulan aturan yang disalin di setiap player.

Contoh kontrak desain (belum diimplementasikan):

```kotlin
interface ProviderAuthAdapter {
    val provider: ProviderId
    fun capabilities(): Set<AuthCapability> // hanya capability yang terbukti
    suspend fun detectSession(): SessionStatus // Unknown, SignedOut, SignedIn
    suspend fun startLogin(context: LoginContext): AuthLaunch
    suspend fun verifyCompletion(result: AuthResult): SessionStatus
    suspend fun logout(): LogoutResult
}
interface UniversalLoginHandler {
    suspend fun begin(provider: ProviderId, returnTarget: SafeReturnTarget): LoginResult
    suspend fun onCallback(event: CallbackEvent): LoginResult
    suspend fun logout(provider: ProviderId): LogoutResult
    fun observe(provider: ProviderId): StateFlow<SessionStatus>
}
```

State machine: `Idle → Starting → AwaitingUser → Verifying → Authenticated`, dengan cabang `Cancelled`, `Failed`, `Unsupported`, `TimedOut`, dan `Unknown`. Hanya verifikasi provider yang sah menandai `Authenticated`; callback diterima atau cookie tersedia saja tidak membuktikan sesi. Simpan return target sebagai provider ID + judul/episode ID yang sudah tervalidasi, bukan URL sembarang. Setelah verifikasi, navigasikan kembali ke halaman provider yang sama; jika batal/gagal pulihkan tampilan dan jelaskan tanpa menganggap login berhasil. Jalur WebView yang hanya mengubah DOM perlu watcher bounded, pembatalan, dan pengujian provider; `onPageFinished` bukan bukti autentikasi.

### Isolasi dan penyimpanan

- Jika `WebViewFeature.MULTI_PROFILE` tersedia, evaluasi `WebViewCompat.setProfile` sebelum WebView digunakan dan profil bernama tetap untuk setiap provider. Gunakan `Profile.getCookieManager()` dan storage milik profil yang benar, termasuk untuk flush dan logout; jangan memakai `CookieManager.getInstance()` global untuk profil terpisah. `ProfileStore` dan urutan lifecycle perlu diuji dengan versi AndroidX WebKit 1.16.0 yang digunakan proyek serta WebView aktual.
- Migrasi dari profil default tidak boleh diam-diam menyalin cookie, token, atau storage. Pengguna mungkin perlu login ulang. Jelaskan sebelum migrasi.
- Jika MULTI_PROFILE tidak didukung: jangan mengklaim isolasi kuat atau menawarkan logout yang menghapus semua data provider. Tampilkan `Unsupported` untuk fitur yang tidak bisa dijamin, atau gunakan mekanisme logout resmi yang sudah dibuktikan aman per provider. Alternatif proses/data-directory per provider perlu studi lifecycle, kompatibilitas dan biaya; belum dipilih.
- Flush hanya membantu penyimpanan cookie yang memang dapat dipersist; server menentukan masa berlaku dan dapat memakai session cookies/local storage/layanan lain. Jangan menjamin sesi permanen.
- Logout: utamakan logout resmi provider dan konfirmasi status; hapus profil khusus provider hanya jika API dan lifecycle aman serta tersedia. Jelaskan bahwa sesi sistem Google/Facebook atau browser tidak otomatis terhapus; jangan menghapus sesi provider lain.

### Redirect, OAuth, privasi

- Per adapter tetapkan hanya origin/URI callback resmi yang diketahui, exact scheme/host/port/path dan keterkaitan transaksi. Tolak redirect yang tidak cocok, userinfo, downgrade HTTP, dan open redirect. Jangan mencetak URL callback, query, cookie, token, atau informasi akun dalam log/laporan.
- Untuk integrasi OAuth **yang memang diotorisasi untuk CINVO**, gunakan flow resmi dan library teruji, validasi callback/transaksi dan `state`, PKCE bila berlaku, serta verified App Links atau mekanisme redirect terdaftar. Penguasaan callback tidak boleh diasumsikan: hanya provider/pemilik OAuth client yang bisa mengonfigurasikannya.
- Browser Custom Tab dapat dibuka otomatis, dengan tombol kembali ke CINVO, tetapi tetap menggunakan browser sistem. Pengembalian otomatis dan sesi dalam WebView hanya bisa diklaim setelah callback resmi dan handoff sesi provider terbukti. Jika pengguna mewajibkan seluruh pengalaman tetap WebView, metode Google yang dilarang harus ditandai tidak tersedia.
- Jangan menyuntik script, bridge, user-agent spoof, mengumpulkan password, membaca atau memindahkan cookie/token, atau merutekan halaman identitas Google ke WebView untuk menyiasati pembatasan. Pastikan tampilan donasi/QR tidak digunakan sebagai jembatan autentikasi.
- Diagnostik terbatas pada ID provider yang diizinkan, kategori hasil/stage, versi dan build type; tanpa URL lengkap, password, token, cookie, alamat email, atau halaman login. Hindari logging WebView/HTTP yang mengandung data sensitif.

## Tahapan dan kriteria terima

1. Per provider, kumpulkan dokumentasi resmi, metode login yang benar-benar tersedia, daftar origin dan callback yang sah, tindakan logout, cara memverifikasi sesi, serta hak integrasi. Unknown tetap unknown. Uji pada akun uji milik pengguna dan perangkat bersih; jangan meminta password dikirim ke pengembang.
2. Implementasikan orchestrator + adapter WeTV terlebih dahulu tanpa mengubah filter navigasi menjadi allow-all. Feature gate login sosial yang belum didukung. Jangan mengganggu pemutar, kontrol VIP atau tombol navigasi.
3. Uji unit: state/cancel/timeout, origin/callback tidak valid, callback duplikat, akun salah provider, serta diagnostik tanpa rahasia. Uji instrumentation: dua profil provider, logout A tidak mengubah B, app background/restart, beralih judul/episode, pembatalan dan error jaringan, serta perangkat tanpa MULTI_PROFILE. Uji provider autentikasi nyata secara manual tanpa merekam kredensial. Uji alur callback resmi bila memang tersedia.
4. Baru aktifkan adapter lain setelah metode, mekanisme sesi, callback dan logout provider dibuktikan. Bila provider tidak menyediakan integrasi, tampilkan keterbatasannya, bukan simulasi sukses.

## Sumber teknis

- Google OAuth policy, larangan embedded user-agent: https://developers.google.com/identity/protocols/oauth2/policies
- Android perbandingan WebView dan Custom Tabs serta penyimpanan sesi: https://developer.android.com/develop/ui/views/layout/webapps/in-app-browsing-embedded-web
- Android WebView profile dan feature detection: https://developer.android.com/reference/androidx/webkit/Profile ; https://developer.android.com/reference/androidx/webkit/WebViewFeature
- Android WebViewCompat.setProfile: https://developer.android.com/reference/kotlin/androidx/webkit/WebViewCompat
