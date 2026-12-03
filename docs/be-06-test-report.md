# BE-06 — Klien web service Android

Tanggal verifikasi: 4 Desember 2026 (Asia/Jakarta).
Prasyarat BE-05 sudah berada pada HEAD awal `1ae2ffd` (`feat(backend): catalog server`).
Tidak ada perubahan kontrak server maupun implementasi BE-07 dan seterusnya.

## Implementasi

- `contract/CatalogGateway.kt`: model katalog, state Loading/Success/Empty/Error,
  failure bertipe, dan kontrak cancellation/retry untuk integrasi UI berikutnya.
- `data/remote/CatalogDto.kt`, `CatalogApi.kt`, `HttpCatalogGateway.kt`: DTO wajib,
  Retrofit suspend, validasi response dan pemetaan kegagalan. Timeout connect 5 s,
  read/write 10 s, call 15 s; tanpa retry/redirect otomatis dan tanpa fixture fallback.
- `AppContainer.kt` dan factory graph existing `demo/DemoAppFactory.kt`: HTTP gateway
  nyata bersama per proses, injectable, tanpa request saat pembuatan graph.
- Manifest utama/debug: INTERNET dan HTTP lokal hanya debug. Gradle/version catalog:
  serialization compiler, MockWebServer 4.12.0, BuildConfig URL per build dan validasi HTTPS release.
- `CatalogGatewayTest.kt`, `CatalogOfflineTest.kt`, `ApplicationScopeTest.kt`:
  pengujian HTTP nyata lokal, CRUD setelah HTTP gagal, dan lifecycle graph.
- `docs/backend-contracts.md`: signature, semantics, timeout, pembatalan, konfigurasi
  emulator/LAN/release dan batas integrasi.

## Perintah dan hasil nyata

1. `npm test --prefix server`: **7 test lulus**, termasuk list/detail/health,
   404/500, validasi data/startup, dan perubahan katalog setelah restart.
   Percobaan dalam sandbox tidak dapat menjalankan server test; pengulangan dengan
   akses port lokal berhasil. Tidak ada perubahan server untuk membuat test lulus.
2. `./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest
   :app:lintDebug :app:processReleaseMainManifest :app:generateReleaseBuildConfig
   --offline --max-workers=1 --console=plain`:
   **173 unit test lulus**, 0 failure/error/skipped, termasuk **16 CatalogGatewayTest**.
   **BUILD SUCCESSFUL**, 91 task (64 executed, 27 up-to-date). APK debug dan APK
   androidTest berhasil dibuat. Lint: 0 error/fatal, 75 warning; tidak menambahkan suppression.
3. Hasil merge `processDebugMainManifest` dan `processReleaseMainManifest` diperiksa
   dengan parser XML: keduanya memuat INTERNET, debug `usesCleartextTraffic=true`,
   release `usesCleartextTraffic=false`. BuildConfig release yang dihasilkan memakai HTTPS.
4. `./gradlew :app:generateReleaseBuildConfig
   -PcatalogReleaseBaseUrl=http://10.0.2.2:3000/ --offline --max-workers=1 --console=plain`:
   **ditolak sebagaimana diharapkan** (exit 1), dengan pesan konfigurasi
   `catalogReleaseBaseUrl must be an absolute HTTPS base URL ending in /, without credentials/query/fragment`.
5. `./gradlew :app:connectedDebugAndroidTest
   -Pandroid.testInstrumentationRunnerArguments.class=com.example.kontenin.data.CatalogOfflineTest,com.example.kontenin.ApplicationScopeTest
   --offline --max-workers=1 --console=plain`: **BUILD SUCCESSFUL**, emulator
   `pixel_6_api_34` (Android 14/API 34), **1 test lulus**, 0 failure/error/skipped.
   `CatalogOfflineTest` memakai HTTP ke port loopback yang tidak melayani katalog,
   memastikan state error, lalu berhasil create/read/update/payment/delete melalui
   Room dalam graph yang sama. Laporan runner hanya mencatat CatalogOfflineTest,
   sehingga ApplicationScopeTest dijalankan terpisah. Database test terisolasi; tidak
   menulis job ke database pengguna. Tidak menjalankan seluruh suite instrumentasi lama.
6. `./gradlew :app:connectedDebugAndroidTest
   -Pandroid.testInstrumentationRunnerArguments.class=com.example.kontenin.ApplicationScopeTest
   --offline --max-workers=1 --console=plain`: **1 test lulus**, 0 failure/error/skipped,
   diverifikasi dari testcase XML `recreationUsesApplicationGraph`. Gateway katalog
   tetap instance yang sama setelah Activity recreate. Percobaan terpisah pertama
   tidak menjalankan test karena Package Manager emulator belum siap; walaupun Gradle
   mencetak BUILD SUCCESSFUL, hasil itu tidak dihitung lulus. Pengulangan dilakukan
   setelah `sys.boot_completed=1` dan menghasilkan XML sukses. Total instrumentasi
   BE-06 yang benar-benar dijalankan dan lulus: **2 test**.
7. `git diff --check`: lulus.

Percobaan awal memperbaiki import `URI` pada script Gradle. Uji unit pertama
menemukan assertion identitas exception yang tidak cocok dengan coroutine stacktrace
recovery (exception disalin); assertion diperbaiki agar memeriksa propagasi tipe/pesan.
Seluruh test kemudian dijalankan ulang dan lulus; kegagalan awal tidak dihitung lulus.

## Cakupan pengujian HTTP

MockWebServer membuka server HTTP pada loopback dengan port dinamis. Test memanggil
Retrofit/converter/OkHttp nyata, bukan fake gateway:

- 200 daftar/detail dan path GET sesuai kontrak; body request kosong.
- 200 `data: []` → Empty; 404 detail → Http(404), bukan Empty.
- 500, 503, 401, 302 → status HTTP tetap terjaga, bahkan jika body HTML; tidak retry/redirect.
- Malformed JSON, body kosong, field wajib hilang/null, bentuk envelope salah,
  204, field tidak valid, ID duplikat dan ID detail berbeda → InvalidResponse.
- Unknown field ditoleransi; nama/deskripsi dari server dipertahankan sesuai normalisasi kontrak.
- Read timeout dan whole-call timeout → Timeout dengan batas waktu test.
- Koneksi terputus dan connection refused → Network; tidak diganti fixture.
- Cancellation membatalkan OkHttp (EventListener), collection lama hanya menerima
  Loading; setelah respons lama terlambat datang, hasil baru tetap terisolasi tanpa error palsu.
- Flow belum dikoleksi tidak mengirim request; retry eksplisit melakukan request baru.
- Exception milik collector tetap diteruskan, bukan dipetakan sebagai kegagalan HTTP.

## Batas hasil

Tidak ada endpoint HTTPS produksi yang diberikan. Default release
`https://catalog.kontenin.invalid/` adalah placeholder; isi
`-PcatalogReleaseBaseUrl=https://host-katalog-aktual/` sebelum distribusi produksi.
Pengujian perangkat fisik/LAN, HTTPS deployment aktual dan Fragment/UI katalog belum
dilakukan. Task ini menyediakan state dan cancellation contract; layar katalog dan
pengkabelan lifecycle UI termasuk task B berikutnya. Tidak ada klaim pengujian alarm,
backup atau task lanjutan. Tidak membuat commit/merge BE-06.

Laporan build lokal: `app/build/reports/tests/testDebugUnitTest/index.html`,
`app/build/reports/lint-results-debug.html`, dan
`app/build/reports/androidTests/connected/debug/index.html`.
Hasil XML: `app/build/test-results/testDebugUnitTest/` dan
`app/build/outputs/androidTest-results/connected/debug/`.
Salinan bukti 16 test HTTP dan masing-masing test emulator disimpan di
`docs/verification/be06/`; hasil dua eksekusi emulator dipertahankan terpisah agar
tidak tertimpa laporan Gradle dari eksekusi berikutnya.
