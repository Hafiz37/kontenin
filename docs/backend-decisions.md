# Keputusan BE-01 — fondasi backend

Tanggal: 3 Desember 2026 (Asia/Jakarta). Pemilik: A.

## Status dan audit prasyarat

Frontend FE-01–20 ada pada HEAD `ad2ee0c`. Acceptance frontend dan kode lima layar
sudah tersedia; `frontend-handoff.md` serta `IMPLEMENTATION_STATUS.md` masih memuat
status lama yang bertentangan dengan acceptance. Pengguna meminta pemeriksaan
langsung dan kelanjutan BE-01, sehingga audit kode dan pengujian dilakukan dalam
pekerjaan ini. Ini **bukan klaim adanya commit audit terpisah yang sudah digabungkan**.
Hasil/perintah aktual dicatat di `backend-test-report.md`; penggabungan Git belum dilakukan.

Audit menemukan: container dibuat ulang oleh MainActivity; gateway pengingat tidak
membawa ID; backup menerima string path dan membuka pilihan lagi ketika konfirmasi;
ViewModel memiliki fallback demo tersembunyi. BE-01 mengganti titik-titik tersebut.
Audit emulator juga menemukan konfirmasi buang draft belum terhubung, serta test UI
memakai judul lama/tidak menggulir lazy list. Perbaikan prasyarat ini disertakan;
hasil pengulangan test ada di laporan. Ini tidak memperluas implementasi ke BE-02.
Dokumen ini dan `backend-contracts.md` menggantikan contoh kontrak backend lama dalam
handoff frontend. Model Job, validator, bentrok nonblokir, pembayaran, rekap, lima
layar dan tema frontend tetap menjadi acuan.

## Lifecycle dan dependency

`KonteninApplication.container` adalah lazy instance per proses. Manifest mendaftarkan
Application ini. MainActivity mengambil instance itu; Activity katalog dan receiver
nantinya memakai `Context.appContainer` melalui applicationContext. Jangan membuat
AppContainer/Room sendiri di Activity, Fragment, receiver atau ViewModel. Pada BE-02/03,
satu database Room dibangun oleh composition root Application dan diinjeksi ke seluruh
repository/layanan. **Database itu belum diimplementasikan di BE-01.**

`AppContainer` hanya menerima interface gateway dan clock. `DemoAppFactory` merupakan
composition root demo eksplisit, memakai satu DemoJobGateway bersama backup dan semua
ViewModel. Tidak ada seed demo dalam konstruksi produksi. Aplikasi saat ini masih
memilih graph demo dan menampilkan label demo, termasuk build release; keberadaan
dependensi Room/HTTP bukan bukti adapter produksi. Mengganti graph dilakukan ketika
adapter nyata selesai, bukan menggunakan stub yang menyatakan sukses.

PermissionRequestHost dan BackupDocumentHost dimiliki UI/lifecycle. Jangan simpan
Activity, launcher, callback UI atau host tersebut dalam Application/container,
repository atau ViewModel. UI meneruskan hasil izin; Granted/Denied/Cancelled tidak
menghalangi penyimpanan job. Status produksi harus dibaca dari OS kembali saat resume.
PermissionPreview hanya untuk kontrol simulasi, bukan jalur untuk memberi izin OS.
MainActivity saat ini memasang DemoPermissionRequestHost secara eksplisit.

## Keputusan produk dan asumsi

- **Katalog [ASUMSI]**: server Node.js + Express dengan file JSON tervalidasi saat
  startup, API baca saja `/api/v1/health`, `/api/v1/event-types`, dan
  `/api/v1/event-types/{id}`. Bentuk respons/error mengikuti rencana backend §4.2.
  ID unik, nama 1–50, deskripsi maksimal 500 karakter. Pilihan mengembalikan nama
  acara ke form; ID katalog tidak disimpan dalam job. Nama lama tidak diganti otomatis.
- **Offline**: hanya katalog memakai jaringan, disimpan di memori sesi. Input manual,
  saran riwayat lokal, CRUD, pembayaran, rekap, alarm dan backup tetap lokal. Tidak ada
  login, sinkronisasi job atau unggahan data pelanggan. INTERNET ditambahkan ketika
  klien HTTP diintegrasikan; HTTPS rilis, pengecualian HTTP hanya debug lokal.
- **JSON [ASUMSI]**: kotlinx.serialization, envelope `app="kontenin"`,
  `schemaVersion=1`, `exportedAt` epoch millis, `jobs` memuat seluruh field Job.
  Ini menggantikan pilihan org.json di brief awal. Serializer/validator belum dibuat.
  Tolak versi lebih baru, JSON rusak, ID duplikat, field wajib hilang dan satu job
  tidak valid; tidak ada impor parsial. Batas snapshot awal 10 MiB [ASUMSI], dapat
  diinjeksi untuk pengujian. Token hanya berlaku selama proses/engine hidup.
- **Notifikasi [ASUMSI]**: judul berawalan H-7/H-3/H-1/3 jam lagi, lalu acara dan
  nama pengantin; isi hari aktual, tanggal, rentang waktu dan alamat bila ada.
  Ketukan membawa jobId. Kunci alarm `(jobId, ReminderKind)` stabil, tidak memakai
  jam/tanggal saja atau integer hasil penyempitan Long yang bisa bertabrakan.
- **Waktu**: Asia/Jakarta; H-7/H-3/H-1 pukul 08.00 dan tiga jam sebelum mulai;
  timestamp yang sudah lewat dilewati. Demo menggunakan zona ini juga.
- **Konsistensi**: transaksi Room tidak mencakup AlarmManager. Simpan data berhasil
  tetap berhasil bila alarm perlu pemulihan; retry alarm tidak mengulang insert.
  Impor mengganti seluruh jobs secara atomik dari snapshot tervalidasi; commit gagal
  memulihkan alarm database lama, sedangkan kegagalan reschedule setelah commit
  menghasilkan peringatan pemulihan, bukan klaim rollback.
- **Skema**: Room versi 1, exportSchema, index tanggal, seluruh field Job aktual,
  tanpa kolom turunan status/sisa/piutang, tanpa destructive migration. Implementasi
  Entity/DAO/transaksi termasuk BE-02 dan seterusnya, bukan pekerjaan ini.

## Dependensi terpusat

Versi dikunci di `gradle/libs.versions.toml`: Room 2.7.2, Fragment 1.8.9,
Retrofit + converter kotlinx.serialization 3.0.0, OkHttp 4.12.0,
kotlinx.serialization JSON 1.9.0. Tidak mengganti toolchain frontend. Pemilihan ini
mengutamakan kompatibilitas dengan Kotlin 2.2.10 yang tercatat di catalog, minSdk 26,
dan toolchain repository; bukan klaim versi terbaru. Build aktual adalah gerbang
verifikasi kompatibilitas. Processor Room/KSP dan ekspor skema diaktifkan pada BE-02;
plugin compiler serialization/DTO pada tahap implementasi serializer, belum dibutuhkan
oleh interface/stream BE-01. Alias compiler/testing Room sudah disediakan.

Acuan resmi yang diperiksa:
[Room](https://developer.android.com/jetpack/androidx/releases/room),
[Fragment](https://developer.android.com/jetpack/androidx/releases/fragment),
[Retrofit changelog](https://github.com/square/retrofit/blob/trunk/CHANGELOG.md),
[kotlinx.serialization 1.9.0](https://github.com/Kotlin/kotlinx.serialization/releases/tag/v1.9.0).
Retrofit 3.0 menggunakan OkHttp 4.12; serialization 1.9 mensyaratkan Kotlin 2.2.

## Pembagian A → B

A mengimplementasikan database/repository, API/klien, BackupEngine, kalkulator,
ReminderScheduler/ReminderRecovery dan adapter AlarmManager dengan port platform
teruji. B mengimplementasikan picker SAF/ContentResolver, permission launcher,
receiver/notifikasi, Intent/Fragment dan lifecycle pemulihan. A memakai fake stream,
clock dan alarm port untuk menyelesaikan BE-10 tanpa kode atau review B.
Tidak ada receiver, SAF nyata, server, Room database atau alarm OS yang diklaim selesai
oleh BE-01. Tidak melanjutkan task BE-02 sampai BE-20 dalam perubahan ini.

## Keputusan BE-07 — Mesin pengingat dan pemulihan jadwal

Tanggal: 4 Desember 2026 (Asia/Jakarta). Pemilik: A.

### Prasyarat
BE-06 selesai dan digabungkan. Kontrak `ReminderScheduler.kt` sudah didefinisikan di BE-01.

### Implementasi inti

**ReminderTimeCalculator** (`K/reminder/ReminderTimeCalculator.kt`):
- Perhitungan deterministik 4 pengingat: H-7, H-3, H-1 pukul 08.00 WIB, dan 3 jam sebelum mulai.
- Zona waktu Asia/Jakarta di-hardcode; clock diinjeksi via `AppClock` untuk pengujian.
- Hanya mengembalikan `triggerAtMillis > now`; yang lewat dihitung sebagai `skipped`.
- Tidak bergantung pada sistem waktu perangkat; uji lintas bulan/tahun via `FixedClock`.

**ReminderIdentity** (`K/reminder/ReminderIdentity.kt`):
- Identitas stabil per `(jobId, ReminderKind)` menggunakan data URI: `kontenin://reminder/job/<jobId>/kind/<KIND>`.
- Tag notifikasi: `kontenin-reminder-<jobId>-<KIND>`.
- `generateUniqueRequestCode`: masking `(jobId & 0xFFFFFFFF) * 4 + kindIndex` menghindari overflow Int.
- Satu pembuat bersama untuk schedule dan cancel; `FLAG_IMMUTABLE` pada PendingIntent.

**JobMutationCoordinator** (`K/domain/JobMutationCoordinator.kt`):
- `Mutex` serialisasi semua mutasi: save, update, delete, payment.
- Mutasi Room selesai sebelum panggil `ReminderScheduler.schedule/cancel`.
- Kegagalan scheduler → `needsRecovery=true`, tidak mengulang insert database.
- `cancel` idempotent menggunakan identitas yang sama.

**ReminderSchedulerImpl** (`K/reminder/ReminderSchedulerImpl.kt`):
- Implementasi `ReminderScheduler` dan `ReminderRecovery`.
- `schedule(job)`: hitung waktu, panggil `alarmPort.schedule` EXACT, fallback INEXACT pada `SecurityException`.
- `cancel(jobId)`: batalkan 4 kunci via `alarmPort.cancel`.
- `recover(reason)`: baca database via `JobGateway`, susun ulang jadwal masa depan, batalkan kunci stale. Idempoten.

**AlarmManagerAdapter** (`K/reminder/AlarmManagerAdapter.kt`):
- Implementasi `ReminderAlarmPort` dengan `AlarmManager`.
- Capability check: `exactAlarmPermissionChecker` lambda + notifikasi runtime.
- Fallback inexact otomatis pada `SecurityException` atau izin exact ditolak.
- Registry `registeredKeys()` milik adapter (in-memory), bukan query OS.
- `PendingIntent` pakai `FLAG_IMMUTABLE | FLAG_UPDATE_CURRENT`, request code dari `ReminderIdentity`.
- Receiver/action dikonfigurasi via string, tidak mengimpor kelas B.

### Testing
- `T/reminder/ReminderTimeCalculatorTest.kt`: uji lintas bulan/tahun, jam sistem bukan WIB, acara masa lalu, kurang dari 3 jam.
- `T/reminder/ReminderRecoveryTest.kt`: uji recover idempoten, cancel stale keys, large jobId, schedule/cancel same identity.
- `A/reminder/AlarmAdapterTest.kt`: instrumentasi uji adapter AlarmManager dengan receiver test.

### Integrasi B
- `AppContainer` diperluas: `reminderScheduler`, `reminderRecovery`, `jobMutationCoordinator`, `reminderTimeCalculator`.
- B memasang `PermissionRequestHost`, `BackupDocumentHost`, receiver, notifikasi, boot/startup hook pada BE-15–BE-17.
- A tidak mengklaim notifikasi produksi berbunyi; integrasi akhir milik B.
