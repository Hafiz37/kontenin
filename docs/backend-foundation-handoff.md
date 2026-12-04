# BE-10 — Serah terima fondasi A ke B

Tanggal: 5 Desember 2026 (Asia/Jakarta). Prasyarat BE-09: commit `856eb73`
tercakup pada branch aktif dan `main` lokal. Status merge remote tidak diverifikasi.
Ini gerbang fondasi, bukan penerimaan seluruh aplikasi. Bukti dan blocker ada di
[laporan data](backend-data-test-report.md); signature Kotlin serta
[kontrak backend](backend-contracts.md) tetap sumber kontrak.

## Menjalankan fondasi

1. Gunakan Android SDK sesuai `local.properties`, JDK/toolchain Gradle proyek,
   wrapper `./gradlew`, Node >=20 dan npm. Dependency Android ada di
   `gradle/libs.versions.toml`; Room/KSP, coroutine, Retrofit/OkHttp dan serializer
   sudah dipasang. Dependency server memakai `server/package-lock.json`.
2. Jalankan `cd server && npm ci && npm start`. Default port 3000;
   `PORT` dan `EVENT_TYPES_FILE` dapat diatur. Detail endpoint/setup:
   [server README](../server/README.md).
3. Debug emulator: `http://10.0.2.2:3000/`; perangkat fisik: IPv4 LAN host dengan
   port yang sama. Override `-PcatalogDebugBaseUrl=http://HOST:3000/` saat build.
   Release wajib `-PcatalogReleaseBaseUrl=https://HOST/`; default `.invalid`
   belum merupakan deployment. HTTP hanya diizinkan manifest debug.
4. `cd server && npm test`, lalu dari root:
   `./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug`.
   Unit suite memulai proses Node/Express sungguhan pada port dinamis untuk
   `CatalogServerIntegrationTest`; Node dan `npm ci` wajib tersedia, tanpa Fragment.
5. Hubungkan emulator/perangkat, jalankan instrumentasi fondasi dengan perintah
   tepat di laporan data. Kegagalan koneksi/perangkat bukan hasil lulus.

## Titik sambung dan invariannya

- `KonteninApplication` memiliki Room `kontenin.db` dan graph per proses melalui
  `Context.appContainer`. Factory bernama `DemoAppFactory` masih transisional:
  jalur normal memakai Room dan HTTP nyata, tetapi reminder/external action masih
  demo, alarm port default `UnavailableAlarmPort`, dan gateway URI belum SAF.
  Jangan menganggap layar demo sebagai bukti notifikasi/file produksi.
- `RoomJobGateway`: Flow daftar/detail; ID/timestamp dari database; pembayaran
  dan validasi bisnis tetap milik fondasi. Simpan nama acara, bukan ID katalog.
  Tidak ada ketergantungan internet untuk CRUD atau saran lokal.
- `HttpCatalogGateway`: cold Flow Loading → Success/Empty/Error; cancel koleksi
  lama saat request baru; retry eksplisit. Timeout/Network/Http/InvalidResponse
  berbeda. Endpoint health/list/detail hanya GET, envelope `data`, error 404/500.
- `ReminderSchedulerImpl` dan kalkulator memakai clock terinjeksi. Identitas
  `(jobId Long, kind)` untuk H7/H3/H1/THREE_HOURS. Recovery membaca Room,
  menjadwal ulang masa depan dan membatalkan kunci usang; tidak melakukan insert.
  `AlarmManagerAdapter` menerima action target, bukan kelas receiver B.
- `AppContainer.backupEngine` memakai DAO, scheduler dan recovery bersama.
  Export memakai snapshot; caller memiliki/menutup stream. Validasi dibatasi
  10 MiB dan menghasilkan token snapshot. Konfirmasi hanya commit token itu;
  cancel → discard. Token hilang setelah process death → validasi/konfirmasi ulang.
- Commit backup menahan gate mutasi, membatalkan alarm lama, replace-all dalam
  transaksi, lalu recovery. SQL gagal → rollback; scheduler gagal setelah commit
  → `Success(..., remindersNeedRecovery=true)`. Retry hanya
  `retryReminderRecovery()`, bukan commit/import/insert ulang.

## Baseline skema

`app/schemas/com.example.kontenin.data.local.KonteninDatabase/1.json` adalah
baseline Room v1 yang sudah dilacak Git. Identity hash
`a54683d2b24c90134a7872196b1f3a4a`; SHA-256
`c775f8b204a557efee9bf9e0382dfd719c8618c3aa7b4ed4486e2b733ff6b9dc`.
Tabel jobs: 16 field model, primary key Long auto-increment dan index tanggal.
BE-10 tidak mengubah skema. Jangan overwrite baseline atau memakai destructive
migration; perubahan berikutnya wajib version bump, Migration dan test preservasi
seluruh field/ID/pembayaran/timestamp dari v1. Versi envelope backup 1 terpisah
secara konseptual dari versi Room.

## Checklist pemasangan B — belum diterima sebagai fitur produksi

- [ ] BE-11: Intent Maps dan Settings melalui ExternalActionGateway; tangani
  aplikasi tujuan tidak tersedia dan alamat/shareloc sesuai kontrak.
- [ ] BE-12: Activity host katalog dan dua Fragment Android, lifecycle/navigation.
- [ ] BE-13: Intent eksplisit dan hasil pilihan katalog ke form; simpan nama acara,
  pertahankan input manual dan draft saat rotasi/kembali.
- [ ] BE-14: koleksi CatalogGateway di lifecycle Fragment, loading/error/empty/retry,
  respons server nyata pada Android, pembatalan request lama dan fallback lokal.
- [ ] BE-15: PermissionRequestHost/launcher notifikasi dan exact alarm; baca ulang
  kemampuan OS setelah kembali, denial/cancel tidak menghilangkan draft; injeksikan
  adapter alarm nyata dan presentasikan hasil warning, bukan sukses demo.
- [ ] BE-16: receiver/notifikasi/channel dan Intent Detail Job. Muat ulang job dari
  Room; abaikan job hilang dan delivery jadwal usang; extras bukan sumber data job.
- [ ] BE-17: satu pemilik sinkronisasi save/edit/delete/payment; pasang recovery
  startup/boot/package replaced/permission change/retry. Hapus pemanggilan demo
  ganda, tampilkan warning jika data berhasil tetapi sinkronisasi gagal. Recovery
  tidak boleh mengulangi save. Verifikasi lifecycle/process death pada perangkat.
- [ ] BE-18: CreateDocument/OpenDocument, ContentResolver stream dengan `use`,
  MIME JSON, content URI tanpa asumsi path lokal; konfirmasi jumlah/token,
  progress/error/cancel dan warning recovery. Ganti RoomBackupGateway sementara.
- [ ] BE-19: regresi UI dan perangkat API 26/31/33+, denial, exact/inexact, reboot,
  update, process death, offline, SAF provider, notifikasi dan navigasi nyata.
- [ ] BE-20: dokumentasi/demo akhir, bukti perangkat, checklist penerimaan dua orang
  dan tutup blocker. Hasil BE-10 tidak menggantikan penerimaan aplikasi BE-19/20.

B menggunakan mesin A tanpa membuat ulang aturan bisnis/serializer/transaksi.
Test fondasi memakai stream dan alarm port terinjeksi; tidak memerlukan Fragment,
permission launcher, receiver produksi atau picker SAF milik B.
