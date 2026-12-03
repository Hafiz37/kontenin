# Kontrak backend BE-01

Package aktual: `com.example.kontenin.contract`. Definisi Kotlin adalah sumber
signature; dokumen ini menetapkan semantik yang wajib dipertahankan A dan B.

## Job dan container

`JobGateway` tetap: `observeAllJobs(): Flow<List<Job>>`,
`observeJob(id: Long): Flow<Job?>`, `saveJob(draft): JobResult`,
`updateJob(id, draft): JobResult`, `deleteJob(id): DeleteResult`,
`updatePayment(id, dibayar): PaymentUpdateResult`,
`checkConflict(tanggal, jamMulaiMenit, durasiMenit, excludeId): ConflictCheckResult`.
Operasi mutasi/check adalah suspend. `JobResult.Success.job` memuat ID hasil simpan;
objek inilah yang dikirim ke pengingat, bukan draft sebelum ID dialokasikan.

`AppContainer(jobGateway, reminderGateway, backupGateway, externalActionGateway,
clock)` menerima interface, tidak memilih demo secara tersembunyi. Factory ViewModel
menggunakan dependency bersama. `KonteninApplication.container` dan
`Context.appContainer` adalah jalur akses bersama per proses. Tidak ada database
nyata hingga BE-02/03. Preview/test membuat graph terisolasi melalui DemoAppFactory.

## Pengingat dan izin

`ReminderGateway` menyediakan suspend:
- `getNotificationPermissionStatus(): PermissionStatus`
- `getExactAlarmPermissionStatus(): PermissionStatus`
- `getPermissionStatus(): PermissionStatus` (alias status notifikasi frontend lama)
- `testReminder(): TestReminderResult`
- `scheduleJobReminders(job: Job): ReminderScheduleResult`
- `cancelJobReminders(jobId: Long): Unit`

`ReminderScheduleResult(scheduledCount, skippedCount, needsRecovery=false)`
memisahkan jadwal dilewati dari kegagalan sinkronisasi. Job wajib sudah memiliki
ID positif. Edit mengganti empat kunci job yang sama; pembatalan tidak memengaruhi
job lain. Demo menyimpan jadwal menurut ID untuk pengujian, tanpa alarm OS.
BE-01 mempertahankan pemanggilan frontend setelah save. Saat orkestrasi repository
nyata dipasang, tetapkan satu pemilik sinkronisasi dan hapus panggilan ganda; operasi
scheduler tetap idempoten. Pemulihan tidak boleh membuat job baru.

`PermissionRequestHost` (UI/B), metode non-suspend:
- `requestNotificationPermission(onResult: (RequestPermissionResult) -> Unit)`
- `requestExactAlarmPermission(onResult: (RequestPermissionResult) -> Unit)`

Host mengikat launcher pada lifecycle, meluncurkan dialog/Settings dari aksi pengguna,
mengirim Granted/Denied/Cancelled sekali, serta membaca ulang kemampuan OS setelah
kembali. Gateway tidak meminta izin. Form memanggil `onRationaleContinue()`, lalu
host; callback `onNotificationPermissionResult(result)` menyimpan pending draft
sekali, termasuk bila ditolak/dibatalkan. Callback tidak disimpan dalam singleton.
DemoPermissionRequestHost hanya mengubah state simulasi. CancelledPermissionRequestHost
adalah default aman untuk preview/test yang belum memasang host.

Kontrak inti A pada `ReminderScheduler.kt`:
- `ReminderScheduler.schedule(job: Job): ReminderSyncResult` dan
  `cancel(jobId: Long): ReminderSyncResult` (suspend).
- `ReminderRecovery.recover(reason: RecoveryReason): ReminderSyncResult` (suspend).
  Reason: STARTUP, BOOT, PACKAGE_REPLACED, PERMISSION_CHANGED, MUTATION, IMPORT, RETRY.
- `ReminderAlarmPort.registeredKeys(): Set<ReminderKey>`,
  `capabilities(): ReminderCapabilities`,
  `schedule(alarm: ReminderAlarm, precision: AlarmPrecision): AlarmResult`,
  `cancel(key: ReminderKey): AlarmResult` (suspend).
- `ReminderKey(jobId: Long, kind: ReminderKind)`; kind H7, H3, H1, THREE_HOURS.
  `ReminderAlarm(key, triggerAtMillis)`; precision EXACT atau INEXACT.
- `ReminderCapabilities(notificationsAllowed, exactAlarmsAllowed)`;
  `AlarmResult.Scheduled(precision)`, Cancelled atau Failed.
- `ReminderSyncResult(scheduled, skipped, needsRecovery)`.
- `ReminderDelivery.deliver(alarm: ReminderAlarm)` (suspend, B): receiver memuat ulang
  job dari database bersama; job hilang diabaikan. Jangan mempercayai teks/alamat
  dari extras. Adapter perlu menolak delivery jadwal lama setelah edit, menggunakan
  triggerAtMillis yang dibandingkan dengan jadwal job terbaru, bukan memakai extras sebagai data job.

Clock diinjeksi ke implementasi scheduler. Adapter A mengecek izin exact kembali
saat memasang alarm; bila ditolak gunakan inexact, tangani perubahan izin tanpa crash.
Recovery membaca database sebagai sumber kebenaran dan menyusun ulang jadwal masa
depan; adapter menyimpan metadata kunci/generasi agar alarm usang bisa dibatalkan.
Registry `registeredKeys()` dimiliki adapter, bukan query daftar alarm OS; recovery
membatalkan kunci yang tidak lagi ada di database. Target PendingIntent disuntikkan
sebagai konfigurasi component/action, sehingga adapter A tidak mengimpor kelas receiver
B yang belum ada. Test A dapat memasang receiver test atau fake alarm port.
B hanya memanggil recovery pada event lifecycle; A mengujinya dengan fake platform.

## Backup engine, URI adapter dan SAF host

`DocumentUri(value: String)` hanya menerima URI content dengan authority. Tidak ada
`filePath`, `destinationPath`, `File(uri.path)` atau asumsi file lokal. Provider
mungkin hanya menyediakan stream. Nama saran `kontenin-backup-YYYYMMDD.json` bukan URI.
URI dibungkus setelah hasil picker; stream dibuka dengan ContentResolver oleh adapter B.

`BackupGateway` (adapter URI; suspend kecuali discard):
- `exportToJson(destination: DocumentUri): ExportResult`
- `validateImport(source: DocumentUri): ImportValidationResult`
- `confirmImport(token: ImportSnapshotToken): ImportResult`
- `discardImport(token: ImportSnapshotToken): Unit`

Hasil:
- `ExportResult.Success(uri, jobCount)`, Error(message, reason), Cancelled.
- `ImportValidationResult.Valid(token, jobCount, preview)` atau Invalid(message, reason).
- `ImportResult.Success(importedCount, remindersNeedRecovery=false)` atau Error(message, reason).
- `BackupFailure`: IO, TOO_LARGE, INVALID_FORMAT, UNSUPPORTED_SCHEMA, INVALID_JOB,
  INVALID_TOKEN, COMMIT. UI memetakan reason ke strings.xml; teks demo tetap simulasi.

`BackupEngine` (A, tidak bergantung Android/SAF):
- `exportSnapshot(output: OutputStream): BackupWriteResult` (suspend).
- `validateSnapshot(input: InputStream, maxBytes: Long = 10485760): ImportValidationResult` (suspend).
- `commit(token: ImportSnapshotToken): ImportResult` (suspend).
- `discard(token: ImportSnapshotToken): Unit`.
- `BackupWriteResult.Written(jobCount)` atau Failed(reason).

Pemilik stream adalah pemanggil (adapter URI), dengan `use` untuk menutup termasuk
saat exception/cancellation. Engine mengerjakan I/O di dispatcher IO, mengambil snapshot
konsisten untuk ekspor, membaca maksimal batas + 1 byte untuk mendeteksi terlalu besar,
dan memvalidasi seluruh envelope/field/ID sebelum mengembalikan token. Engine tidak
menyimpan stream/Activity. Token menunjuk salinan immutable di registry engine,
bukan URI/file yang dapat berubah. Menutup picker tidak boleh memutasi database.

Token opaque, lokal proses, sekali pakai: token asing, kadaluarsa/proses mati, discard,
atau sudah dikonsumsi menghasilkan INVALID_TOKEN tanpa mutasi. Commit yang gagal juga
menghabiskan token; retry memerlukan validasi baru. UI menyimpan token serta jumlah,
membuang token pada batal/pergantian pilihan/onCleared. Confirm memakai token yang
sama; tidak membuka ulang sumber. Demo menerapkan aturan token dengan fixture,
menolak sumber tidak dikenal (tidak lagi fallback otomatis ke tiga job).

Urutan engine commit A: ambil gate mutasi bersama CRUD → konsumsi snapshot → batalkan
alarm lama → transaksi replace-all → reschedule dari database → lepaskan gate.
Validasi tidak menyentuh database/alarm. Transaksi gagal: rollback dan recovery dari
database lama. Setelah commit sukses, kegagalan alarm menghasilkan Success dengan
remindersNeedRecovery=true, bukan Error yang mendorong impor ulang. Cancellation
setelah commit harus tetap menyelesaikan pencatatan/pemulihan dalam cleanup terkontrol.
Tidak boleh swallow cancellation sebagai sukses sebelum commit.

`BackupDocumentHost` (UI/B):
- `createDocument(suggestedName: String, onResult: (DocumentUri?) -> Unit)`
- `openDocument(onResult: (DocumentUri?) -> Unit)`

MIME `application/json`, null berarti batal. Host Activity Result dan launcher hidup
di UI; bukan bagian BackupEngine. Grant cukup selama stream dibaca; jika diperlukan
melintasi proses, host mengurus persistable grant dan pelepasannya. Token snapshot
tetap tidak dipersist lintas proses. Controller menerima hasil melalui
`onImportDocumentSelected(source)` dan `executeExport(destinationUri=uri)`;
`onSelectImportFixture`/tujuan default tetap khusus demo.

## Gerbang pengujian A tanpa B

Inject clock, fake ReminderAlarmPort, database test dan ByteArrayInput/OutputStream.
Buktikan identitas alarm, fallback, recovery idempoten, validasi snapshot immutable,
token sekali pakai, rollback transaksi, dan warning alarm setelah commit. BE-01 hanya
menguji kontrak/demo serta wiring container; suite database/serializer/alarm nyata
baru wajib pada task implementasinya. Tidak menunggu Fragment, picker, receiver atau
review B untuk menyelesaikan fondasi BE-10.

## API katalog acara BE-05

Server katalog berada di `server/`, memakai Node.js + Express dan file
`server/data/event-types.json` yang divalidasi sebelum server mulai menerima request.
Data setiap acara berbentuk `{ "id": string, "name": string,
"description": string }`; ID harus unik, nama 1–50 karakter, dan deskripsi
maksimal 500 karakter. Katalog minimal berisi Akad, Resepsi, dan Lamaran.

Endpoint v1 hanya baca:

- `GET /api/v1/health` → `200 application/json; charset=utf-8`,
  `{"status":"ok"}`.
- `GET /api/v1/event-types` → `200 application/json; charset=utf-8`,
  `{"data":[...]}`.
- `GET /api/v1/event-types/:id` → `200 application/json; charset=utf-8`,
  `{"data":{...}}` atau `404` dengan
  `{"error":{"code":"NOT_FOUND","message":"Acara tidak ditemukan"}}`.

Error internal menjadi HTTP 500 dengan JSON
`{"error":{"code":"INTERNAL_ERROR","message":"Terjadi kesalahan internal"}}`;
respons tidak memuat stack trace. Rute yang tidak dikenal juga memakai envelope
error yang sama dengan kode `NOT_FOUND` dan pesan `Rute tidak ditemukan`.
Endpoint tidak menerima body/mutasi dan tidak mengumpulkan atau mencatat payload
job pelanggan. Port dibaca dari `PORT` (default 3000). Untuk demo lokal, emulator
Android memakai `10.0.2.2:<port>`; perangkat fisik memakai alamat IP LAN komputer
yang menjalankan server dan port yang sama. Jaringan lokal/firewall harus mengizinkan
koneksi masuk. Katalog tidak dipersist di Android dan dapat berubah setelah file
diubah serta server direstart; nama acara job tetap menjadi data lokal.
