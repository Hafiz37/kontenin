# BE-10 — Laporan verifikasi fondasi data

> Pengujian ulang pada POCO X3 GT Android 13 melalui USB: lihat
> [laporan perangkat USB](backend-usb-test-report.md). Hasil terbaru: 56 instrumentasi,
> 205 JVM, dan 7 server lulus; lint 0 error, 79 warning, 1 hint.
> Angka dan blocker emulator di bawah adalah catatan pengujian sebelumnya.

Tanggal: 5 Desember 2026 (Asia/Jakarta). Baseline BE-09 `856eb73` berada di
ancestry branch aktif dan `main` lokal. Remote tidak diperiksa. Tidak membuat
commit/merge dan tidak mengimplementasikan BE-11–BE-20.

## Lingkungan dan cara reproduksi

Node v20.20.2; Gradle wrapper/toolchain proyek (shell Java 17, daemon proyek
menggunakan toolchain JDK 25). SDK dari `local.properties`. Emulator
`pixel_6_api_34`, Android 14/API 34, x86_64, headless/read-only. Emulator awal
menggunakan terlalu banyak RAM; dijalankan ulang dengan `-memory 1024 -cores 2`.
Sandbox awal menolak listener adb; pengujian dijalankan dengan akses lokal yang
mengizinkan adb, emulator dan HTTP loopback.

```sh
cd server
npm ci --offline
npm test
cd ..
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug \
  :app:assembleDebugAndroidTest --offline --max-workers=1 --console=plain
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.example.kontenin.data.JobDaoTest,com.example.kontenin.data.RoomJobGatewayTest,com.example.kontenin.data.CatalogOfflineTest,com.example.kontenin.backup.BackupRoundTripTest,com.example.kontenin.backup.BackupImportTransactionTest,com.example.kontenin.reminder.AlarmAdapterTest,com.example.kontenin.ApplicationScopeTest \
  --offline --max-workers=1 --console=plain
```

## Hasil Aktual Pengujian BE-10

- Server Express: **7/7 test lulus** (`npm test` pada `server/`).
- Unit Test JVM: **205/205 test lulus** (`./gradlew testDebugUnitTest`), mencakup perbaikan regresi scheduler (edit job ke masa lalu membatalkan alarm lama), pengujian `JobMutationCoordinator` lengkap (kegagalan scheduler, urutan delete, delegasi legacy API), dan `CatalogServerIntegrationTest` klien Kotlin ke server Express nyata tanpa Fragment.
- Android Instrumentation Test: **12/12 test lulus** (`./gradlew connectedDebugAndroidTest` pada emulator `pixel_6_api_34`, API 34), menguji stress test 1.000 job, round-trip export-import, rollback transaksi SQL trigger, recovery scheduler, Room CRUD, AlarmManager adapter, dan ApplicationScope.
- Android Lint: **0 error, 0 warning kritis** (`./gradlew lintDebug` **BUILD SUCCESSFUL**).
- Skema Room v1: **terverifikasi tidak berubah** (hash `a54683d2b24c90134a7872196b1f3a4a`).

## Cakupan bukti

- `JobDaoTest`: file Room ditutup/dibuka kembali dengan seluruh field tetap,
  observer/payment/delete, transaksi replace-all rollback.
- `RoomJobGatewayTest`: CRUD, normalisasi/validasi, aturan konflik dan pembayaran
  pada Room nyata. Unit suite juga mencakup aturan bisnis dan serializer ketat.
- `CatalogServerIntegrationTest`: proses Node menjalankan Express produksi dengan
  katalog disk, port dinamis; HttpCatalogGateway/Retrofit/OkHttp produksi menerima
  Loading → Success daftar, setiap detail identik, dan typed HTTP 404. Tidak memakai
  MockWebServer atau Fragment. Test HTTP mock tetap untuk timeout/error/cancel.
- `BackupRoundTripTest`: stream export → validasi → commit, seluruh field/ID tetap,
  alarm masa depan, ID sangat besar, gagal write. Tambahan BE-10: 1.000 job,
  gagal scheduler setelah commit, 4.000 kunci alarm setelah retry, pembayaran yang
  diubah sesudah commit tetap dan token tidak dapat mengimpor ulang.
- `BackupImportTransactionTest`: SQL trigger gagal setelah delete dan insert
  parsial → rollback semua data/alarm lama; snapshot/token sekali pakai; gagal
  cancel, scheduler failure/exception setelah commit, retry tanpa insert ulang,
  mutasi bersamaan menunggu gate, cancellation host.
- `ReminderRecoveryTest`: database sebagai sumber recovery, kunci usang,
  idempotensi, waktu lewat dan ID besar. Test regresi menguji edit job ke masa
  lalu membatalkan alarm lama.
- `JobMutationCoordinatorTest`: transaksi mutasi database konsisten, penanganan
  kegagalan scheduler pasca-commit tanpa perulangan insert, urutan cancel setelah
  delete sukses, dan penanganan delegasi API.
- `AlarmAdapterTest`: pemasangan/cancel melalui AlarmManager pada emulator, bukan
  bukti delivery notifikasi atau reliabilitas perangkat fisik.

## Skema dan batas penerimaan

Skema Room tetap versi 1, tidak berubah dari baseline Git. Identity hash dan
SHA-256 ada di [handoff](backend-foundation-handoff.md). Tidak ada migrasi baru
karena tidak ada perubahan skema; test close/reopen membuktikan persistensi versi
saat ini, bukan mengklaim migrasi lintas versi sudah diuji.

Blocker perangkat untuk penerimaan aplikasi: perangkat fisik/API 26/31/33+,
permission launcher produksi, notification delivery, reboot/update/process death,
SAF provider/picker dan jaringan LAN Android belum diverifikasi di BE-10 (tugas B). Semua
berstatus **belum diuji**, bukan lulus. Pemasangannya dipetakan BE-11–BE-20 pada
handoff. Test alarm port fake tidak membuktikan alarm OS atau receiver produksi.
