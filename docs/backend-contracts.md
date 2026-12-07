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

## Mesin pengingat dan pemulihan jadwal BE-07

`ReminderTimeCalculator` (A): perhitungan deterministik H-7/H-3/H-1 pukul 08.00 WIB
dan tiga jam sebelum mulai. Hanya jadwalkan `triggerAtMillis > now`; yang lewat
dilewati tanpa bunyi. Menggunakan `AppClock` terinjeksi untuk pengujian lintas
bulan/tahun dan zona non-WIB.

`ReminderIdentity` (A): identitas stabil per `jobId` dan `ReminderKind`.
- URI data `kontenin://reminder/job/<jobId>/kind/<KIND>` sebagai `PendingIntent` data
  dan tag notifikasi `kontenin-reminder-<jobId>-<KIND>`.
- `generateUniqueRequestCode` menghindari overflow `id*4` dengan masking Long ke Int.
- Satu pembuat bersama untuk schedule/cancel, `FLAG_IMMUTABLE`.

`JobMutationCoordinator` (A): mutasi Room selesai sebelum efek alarm.
- `Mutex` serialisasi save/update/delete/payment.
- Kegagalan scheduler tidak mengulang insert; `needsRecovery=true` dikembalikan.
- `cancel` idempotent menggunakan identitas yang sama.

`ReminderSchedulerImpl` (A): implementasi `ReminderScheduler` + `ReminderRecovery`.
- `schedule(job)`: hitung 4 pengingat, panggil `alarmPort.schedule` EXACT, fallback
  INEXACT bila `SecurityException`, catat `registeredKeys`.
- `cancel(jobId)`: batalkan 4 kunci via `alarmPort.cancel`, idempotent.
- `recover(reason)`: baca database, susun ulang jadwal masa depan, batalkan kunci
  stale yang tidak ada di database. Idempoten, tidak membuat job baru.

`AlarmManagerAdapter` (A): implementasi `ReminderAlarmPort`.
- Capability check `exactAlarmPermissionChecker` + notifikasi; fallback inexact.
- `registeredKeys()` registry milik adapter, bukan query OS.
- `PendingIntent` pakai `FLAG_IMMUTABLE | FLAG_UPDATE_CURRENT`, request code dari
  `ReminderIdentity.generateUniqueRequestCode`.
- Receiver/action disuntikkan via string konfigurasi, tidak mengimpor kelas B.

`AppContainer` diperluas: `reminderScheduler`, `reminderRecovery`,
`jobMutationCoordinator`, `reminderTimeCalculator` sebagai dependency inti.
B memasang host/receiver/launcher izin pada BE-15–BE-17.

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

## Klien katalog Android BE-06

`CatalogGateway.loadEvents(): Flow<CatalogState<List<CatalogEvent>>>` dan
`loadEvent(id): Flow<CatalogState<CatalogEvent>>` adalah cold flow satu request per
collection. Urutan: `Loading` → `Success(data)`, `Empty`, atau `Error(failure)`.
`Empty` hanya untuk HTTP sukses dengan `data: []`; 404 detail tetap `Http(404)`.
Tidak ada penyimpanan katalog ke Room, fixture pengganti kegagalan, atau retry otomatis.
Collection baru adalah retry eksplisit. `CatalogEvent` berisi id, name, description;
DTO mengikuti envelope BE-05, field wajib tanpa default. Unknown fields ditoleransi,
field hilang/null, JSON rusak, nama/deskripsi tidak valid, ID duplikat dan ID detail
yang berbeda dari permintaan menjadi `InvalidResponse`. Tidak ada hasil parsial.

`CatalogFailure`: `Timeout`, `Network`, `Http(statusCode)`, `InvalidResponse`.
Body error server tidak ditampilkan sebagai pesan UI; integrasi UI berikutnya memetakan
tipe ini ke strings.xml. HTTP non-2xx mempertahankan status walaupun body bukan JSON.
204/body sukses kosong adalah respons tidak valid, bukan katalog kosong.

`HttpCatalogGateway` menggunakan suspend Retrofit + OkHttp + kotlinx.serialization.
I/O/konversi berjalan pada dispatcher IO. Connect timeout 5 detik, read/write 10 detik,
whole-call timeout 15 detik. Retry koneksi dan redirect otomatis dimatikan, sehingga
redirect tidak menurunkan HTTPS ke HTTP. Tidak ada callback atau scope global.
Pembatalan coroutine diteruskan ke Retrofit/OkHttp dan tidak diubah menjadi error;
hasil diperiksa terhadap cancellation sebelum dipancarkan. Pemilik UI harus collect
dalam lifecycle view dan membatalkan collection lama (cancelAndJoin/flatMapLatest)
ketika mengganti ID atau melakukan retry. Gateway tidak menyimpan state bersama
antar-request yang dapat ditimpa respons usang. Integrasi Fragment/UI bukan BE-06.

`AppContainer.catalogGateway` adalah dependency interface bersama per proses.
Factory graph yang saat ini bernama `DemoAppFactory` memasang `HttpCatalogGateway`
nyata secara default dan menerima injeksi untuk test; pembuatan graph tidak melakukan
request. JobGateway/CRUD Room tidak memanggil katalog, termasuk setelah HTTP gagal.

Konfigurasi build (URL harus berakhiran `/`, tanpa query, fragment, atau credentials):

- Debug: `BuildConfig.CATALOG_BASE_URL`, default `http://10.0.2.2:3000/`.
  Override perangkat fisik: `./gradlew :app:assembleDebug
  -PcatalogDebugBaseUrl=http://192.168.1.20:3000/` (ganti IP dengan host LAN aktual).
- Release: `-PcatalogReleaseBaseUrl=https://host-katalog-aktual/`; build menolak HTTP.
  Belum ada deployment produksi di repository, sehingga default adalah placeholder
  `https://catalog.kontenin.invalid/` yang sengaja tidak dapat di-resolve. Ganti sebelum
  distribusi release; ini bukan klaim endpoint produksi sudah tersedia.
- INTERNET ada di manifest utama. `usesCleartextTraffic=false` untuk main/release;
  hanya overlay `src/debug/AndroidManifest.xml` mengizinkan HTTP untuk demo lokal.
  Tidak ada trust-all TLS atau pengecualian sertifikat.

Acuan konfigurasi transport:
[Android Network Security Configuration](https://developer.android.com/privacy-and-security/security-config).
Hasil pengujian aktual BE-06 dicatat terpisah di `docs/be-06-test-report.md`.

## Format dan validasi cadangan BE-08

`backup/BackupDocument` dan `BackupJob` adalah DTO kotlinx.serialization terpisah
dari Entity Room. Envelope wajib `app="kontenin"`, `schemaVersion=1`,
`exportedAt` epoch millis, `jobs` seluruh 15 field Job sesuai brief §7.3.
Semua field wajib hadir dan non-null, termasuk string opsional yang boleh kosong.
Tidak ada default, coercion angka dari string, field turunan, atau normalisasi isi
saat round-trip. Field asing ditolak. ID positif Long unik dipertahankan tanpa
konversi Double; versi 0/negatif/lebih baru ditolak sebagai UNSUPPORTED_SCHEMA.
Versi lama kelak memerlukan converter eksplisit, bukan fallback ke DTO v1.

`BackupSerializer.encode/decode` adalah operasi murni; `read/write` suspend
berjalan pada dispatcher IO. Stream tetap dimiliki dan ditutup pemanggil. Read
membaca maksimal batas + 1 byte, memeriksa UTF-8 ketat, tipe JSON, lalu seluruh
aturan bisnis melalui `BackupValidator.validate`. Write memvalidasi sebelum
menulis satu byte. Exception I/O dan cancellation diteruskan; kesalahan data
menghasilkan `BackupValidationException(reason: BackupFailure, message)`.
Adapter UI kelak memetakan reason ke strings.xml, bukan menampilkan payload mentah.

**[ASUMSI RENCANA]** batas baca 10 MiB (10.485.760 byte) dan 1000 job, inklusif.
Batas read dapat diperkecil tetapi tidak melebihi 10 MiB. Keduanya memakai
TOO_LARGE dengan pesan khusus menyebut batas byte/10 MiB atau 1000 job.
Dokumen kosong (`jobs=[]`) sah. Semua job diperiksa sebelum hasil dikembalikan;
satu job invalid menolak seluruh dokumen. Tidak ada akses database atau alarm.

Aturan teks memakai validator bersama (nama/acara/sumber setelah trim 1–50,
alamat <=300, catatan <=1000, shareloc kosong atau http(s)); nilai asli disimpan.
Jam 0–1439, durasi 30–1440 kelipatan 30, fee Long nonnegatif, dibayar 0..fee.
Tanggal harus berupa epoch day yang dapat direpresentasikan LocalDate serta
waktu akhir acara epoch millis untuk kontrak alarm. Timestamp wajib integer Long
epoch millis yang dapat dikonversi Instant dan tanggal lokal Asia/Jakarta;
nilai negatif (sebelum epoch) tidak otomatis invalid. Tidak menambahkan aturan
urutan createdAt/updatedAt yang belum ditetapkan kontrak.

BE-08 belum memasang engine/token, transaksi replace-all, atau SAF; itu tahap
berikutnya. Pengujian format berada di `backup/BackupValidationTest.kt`.

## BE-09 — Mesin backup atomik (5 Desember 2026)

`backup.BackupEngine` mengimplementasikan `contract.BackupEngine`. AppContainer
menyediakan `backupEngine` bila database tersedia. Ekspor mengambil satu SELECT
snapshot Room di bawah `JobDao.mutationGate`, menyalin seluruh field ke DTO,
menulis serta flush OutputStream pada dispatcher IO. Pemanggil tetap menutup
kedua stream. `Written` hanya berarti stream berhasil ditulis, bukan file provider
berhasil ditutup/disimpan. Error read/write dipetakan ke hasil bertipe; cancellation
sebelum commit diteruskan. Tidak ada picker atau akses URI dalam mesin.

`validateSnapshot` hanya membaca/validasi, lalu menyimpan salinan immutable dalam
`ValidatedBackupStore`. Token acak bersifat process-local, sekali pakai, dan tidak
membuka sumber lagi saat commit. `discard` membatalkan konfirmasi tanpa perubahan
data/alarm. Token hilang, dibuang, atau sudah dipakai menghasilkan INVALID_TOKEN;
pemanggil wajib membaca, memvalidasi, dan meminta konfirmasi ulang. Token dikonsumsi
juga pada kegagalan commit. Jangan mempersist token sebagai pengganti snapshot.

`commit(token)` adalah batas konfirmasi eksplisit pemanggil. Lock yang sama dipakai
save/update/delete/payment `RoomJobGateway`, sepanjang pembatalan alarm lama,
replace-all `@Transaction`, dan recovery. Pemanggil aplikasi tidak boleh menulis
langsung ke DAO atau membuat gateway dengan DAO/database instance lain untuk data
yang sama. SELECT snapshot konsisten; observasi dapat melihat data baru setelah
commit, sementara mutasi gateway masih menunggu recovery selesai.

Jika pembatalan alarm atau transaksi gagal: data tidak diganti/Room rollback,
recovery membaca database lama, hasil Error(COMMIT). `Error.remindersNeedRecovery`
menunjukkan recovery kompensasi juga gagal. Jika transaksi sukses: hasil Success
meskipun recovery gagal, dengan `remindersNeedRecovery=true`. Exception scheduler
juga menjadi warning. `retryReminderRecovery()` memakai gate dan database terkini,
tidak mengimpor ulang atau meminta token. Setelah perubahan alarm dimulai, coroutine
menyelesaikan commit/kompensasi dalam NonCancellable agar host yang dibatalkan tidak
meninggalkan operasi separuh jalan; process death tetap perlu recovery lifecycle B.

ID dan timestamp dipertahankan. Insert eksplisit menaikkan sequence AUTOINCREMENT
SQLite; tidak mereset sequence saat replace-all. Test menggunakan ID 9.000.000.000
lalu insert generated ID berikutnya. Bila sequence mencapai Long.MAX_VALUE (tetap sah
menurut BE-08), insert transaksional memilih celah ID positif yang kosong. ID existing
tetap utuh, termasuk setelah replace-all berikutnya; tidak terjadi overflow/collision.

Graph Room menggunakan scheduler/recovery BE-07 dengan ReminderAlarmPort terinjeksi.
Default sementara `UnavailableAlarmPort` melaporkan kegagalan schedule, sehingga
impor job masa depan menghasilkan warning sampai port perangkat dipasang B.
Tidak mengklaim notifikasi perangkat telah terpasang. Propagasi cancel/stale-cancel
failure BE-07 diperbaiki agar impor tidak diam-diam mengabaikan kegagalan tersebut.
`RoomBackupGateway` sementara menolak operasi URI: tidak lagi melaporkan sukses
fiktif atau mengganti data Room dengan fixture UI. Dialog demo tetap berlabel
simulasi; integrasi ContentResolver, picker dan dialog produksi tetap BE-18.

## Klien katalog Android BE-06

`CatalogGateway.loadEvents(): Flow<CatalogState<List<CatalogEvent>>>` dan
`loadEvent(id): Flow<CatalogState<CatalogEvent>>` adalah cold flow satu request per
collection. Urutan: `Loading` → `Success(data)`, `Empty`, atau `Error(failure)`.
`Empty` hanya untuk HTTP sukses dengan `data: []`; 404 detail tetap `Http(404)`.
Tidak ada penyimpanan katalog ke Room, fixture pengganti kegagalan, atau retry otomatis.
Collection baru adalah retry eksplisit. `CatalogEvent` berisi id, name, description;
DTO mengikuti envelope BE-05, field wajib tanpa default. Unknown fields ditoleransi,
field hilang/null, JSON rusak, nama/deskripsi tidak valid, ID duplikat dan ID detail
yang berbeda dari permintaan menjadi `InvalidResponse`. Tidak ada hasil parsial.

`CatalogFailure`: `Timeout`, `Network`, `Http(statusCode)`, `InvalidResponse`.
Body error server tidak ditampilkan sebagai pesan UI; integrasi UI berikutnya memetakan
tipe ini ke strings.xml. HTTP non-2xx mempertahankan status walaupun body bukan JSON.
204/body sukses kosong adalah respons tidak valid, bukan katalog kosong.

`HttpCatalogGateway` menggunakan suspend Retrofit + OkHttp + kotlinx.serialization.
I/O/konversi berjalan pada dispatcher IO. Connect timeout 5 detik, read/write 10 detik,
whole-call timeout 15 detik. Retry koneksi dan redirect otomatis dimatikan, sehingga
redirect tidak menurunkan HTTPS ke HTTP. Tidak ada callback atau scope global.
Pembatalan coroutine diteruskan ke Retrofit/OkHttp dan tidak diubah menjadi error;
hasil diperiksa terhadap cancellation sebelum dipancarkan. Pemilik UI harus collect
dalam lifecycle view dan membatalkan collection lama (cancelAndJoin/flatMapLatest)
ketika mengganti ID atau melakukan retry. Gateway tidak menyimpan state bersama
antar-request yang dapat ditimpa respons usang. Integrasi Fragment/UI bukan BE-06.

`AppContainer.catalogGateway` adalah dependency interface bersama per proses.
Factory graph yang saat ini bernama `DemoAppFactory` memasang `HttpCatalogGateway`
nyata secara default dan menerima injeksi untuk test; pembuatan graph tidak melakukan
request. JobGateway/CRUD Room tidak memanggil katalog, termasuk setelah HTTP gagal.

Konfigurasi build (URL harus berakhiran `/`, tanpa query, fragment, atau credentials):

- Debug: `BuildConfig.CATALOG_BASE_URL`, default `http://10.0.2.2:3000/`.
  Override perangkat fisik: `./gradlew :app:assembleDebug
  -PcatalogDebugBaseUrl=http://192.168.1.20:3000/` (ganti IP dengan host LAN aktual).
- Release: `-PcatalogReleaseBaseUrl=https://host-katalog-aktual/`; build menolak HTTP.
  Belum ada deployment produksi di repository, sehingga default adalah placeholder
  `https://catalog.kontenin.invalid/` yang sengaja tidak dapat di-resolve. Ganti sebelum
  distribusi release; ini bukan klaim endpoint produksi sudah tersedia.
- INTERNET ada di manifest utama. `usesCleartextTraffic=false` untuk main/release;
  hanya overlay `src/debug/AndroidManifest.xml` mengizinkan HTTP untuk demo lokal.
  Tidak ada trust-all TLS atau pengecualian sertifikat.

Acuan konfigurasi transport:
[Android Network Security Configuration](https://developer.android.com/privacy-and-security/security-config).
Hasil pengujian aktual BE-06 dicatat terpisah di `docs/be-06-test-report.md`.

## BE-08 — Format dan validasi cadangan

`backup/BackupDocument` dan `BackupJob` adalah DTO kotlinx.serialization terpisah
dari Entity Room. Envelope wajib `app="kontenin"`, `schemaVersion=1`,
`exportedAt` epoch millis, `jobs` seluruh 15 field Job sesuai brief §7.3.
Semua field wajib hadir dan non-null, termasuk string opsional yang boleh kosong.
Tidak ada default, coercion angka dari string, field turunan, atau normalisasi isi
saat round-trip. Field asing ditolak. ID positif Long unik dipertahankan tanpa
konversi Double; versi 0/negatif/lebih baru ditolak sebagai UNSUPPORTED_SCHEMA.
Versi lama kelak memerlukan converter eksplisit, bukan fallback ke DTO v1.

`BackupSerializer.encode/decode` adalah operasi murni; `read/write` suspend
berjalan pada dispatcher IO. Stream tetap dimiliki dan ditutup pemanggil. Read
membaca maksimal batas + 1 byte, memeriksa UTF-8 ketat, tipe JSON, lalu seluruh
aturan bisnis melalui `BackupValidator.validate`. Write memvalidasi sebelum
menulis satu byte. Exception I/O dan cancellation diteruskan; kesalahan data
menghasilkan `BackupValidationException(reason: BackupFailure, message)`.
Adapter UI kelak memetakan reason ke strings.xml, bukan menampilkan payload mentah.

**[ASUMSI RENCANA]** batas baca 10 MiB (10.485.760 byte) dan 1000 job, inklusif.
Batas read dapat diperkecil tetapi tidak melebihi 10 MiB. Keduanya memakai
TOO_LARGE dengan pesan khusus menyebut batas byte/10 MiB atau 1000 job.
Dokumen kosong (`jobs=[]`) sah. Semua job diperiksa sebelum hasil dikembalikan;
satu job invalid menolak seluruh dokumen. Tidak ada akses database atau alarm.

Aturan teks memakai validator bersama (nama/acara/sumber setelah trim 1–50,
alamat <=300, catatan <=1000, shareloc kosong atau http(s)); nilai asli disimpan.
Jam 0–1439, durasi 30–1440 kelipatan 30, fee Long nonnegatif, dibayar 0..fee.
Tanggal harus berupa epoch day yang dapat direpresentasikan LocalDate serta
waktu akhir acara epoch millis untuk kontrak alarm. Timestamp wajib integer Long
epoch millis yang dapat dikonversi Instant dan tanggal lokal Asia/Jakarta;
nilai negatif (sebelum epoch) tidak otomatis invalid. Tidak menambahkan aturan
urutan createdAt/updatedAt yang belum ditetapkan kontrak.

BE-08 belum memasang engine/token, transaksi replace-all, atau SAF; itu tahap
berikutnya. Pengujian format berada di `backup/BackupValidationTest.kt`.

## BE-09 — Mesin backup atomik (5 Desember 2026)

`backup.BackupEngine` mengimplementasikan `contract.BackupEngine`. AppContainer
menyediakan `backupEngine` bila database tersedia. Ekspor mengambil satu SELECT
snapshot Room di bawah `JobDao.mutationGate`, menyalin seluruh field ke DTO,
menulis serta flush OutputStream pada dispatcher IO. Pemanggil tetap menutup
kedua stream. `Written` hanya berarti stream berhasil ditulis, bukan file provider
berhasil ditutup/disimpan. Error read/write dipetakan ke hasil bertipe; cancellation
sebelum commit diteruskan. Tidak ada picker atau akses URI dalam mesin.

`validateSnapshot` hanya membaca/validasi, lalu menyimpan salinan immutable dalam
`ValidatedBackupStore`. Token acak bersifat process-local, sekali pakai, dan tidak
membuka sumber lagi saat commit. `discard` membatalkan konfirmasi tanpa perubahan
data/alarm. Token hilang, dibuang, atau sudah dipakai menghasilkan INVALID_TOKEN;
pemanggil wajib membaca, memvalidasi, dan meminta konfirmasi ulang. Token dikonsumsi
juga pada kegagalan commit. Jangan mempersist token sebagai pengganti snapshot.

`commit(token)` adalah batas konfirmasi eksplisit pemanggil. Lock yang sama dipakai
save/update/delete/payment `RoomJobGateway`, sepanjang pembatalan alarm lama,
replace-all `@Transaction`, dan recovery. Pemanggil aplikasi tidak boleh menulis
langsung ke DAO atau membuat gateway dengan DAO/database instance lain untuk data
yang sama. SELECT snapshot konsisten; observasi dapat melihat data baru setelah
commit, sementara mutasi gateway masih menunggu recovery selesai.

Jika pembatalan alarm atau transaksi gagal: data tidak diganti/Room rollback,
recovery membaca database lama, hasil Error(COMMIT). `Error.remindersNeedRecovery`
menunjukkan recovery kompensasi juga gagal. Jika transaksi sukses: hasil Success
meskipun recovery gagal, dengan `remindersNeedRecovery=true`. Exception scheduler
juga menjadi warning. `retryReminderRecovery()` memakai gate dan database terkini,
tidak mengimpor ulang atau meminta token. Setelah perubahan alarm dimulai, coroutine
menyelesaikan commit/kompensasi dalam NonCancellable agar host yang dibatalkan tidak
meninggalkan operasi separuh jalan; process death tetap perlu recovery lifecycle B.

ID dan timestamp dipertahankan. Insert eksplisit menaikkan sequence AUTOINCREMENT
SQLite; tidak mereset sequence saat replace-all. Test menggunakan ID 9.000.000.000
lalu insert generated ID berikutnya. Bila sequence mencapai Long.MAX_VALUE (tetap sah
menurut BE-08), insert transaksional memilih celah ID positif yang kosong. ID existing
tetap utuh, termasuk setelah replace-all berikutnya; tidak terjadi overflow/collision.

Graph Room menggunakan scheduler/recovery BE-07 dengan ReminderAlarmPort terinjeksi.
Default sementara `UnavailableAlarmPort` melaporkan kegagalan schedule, sehingga
impor job masa depan menghasilkan warning sampai port perangkat dipasang B.
Tidak mengklaim notifikasi perangkat telah terpasang. Propagasi cancel/stale-cancel
failure BE-07 diperbaiki agar impor tidak diam-diam mengabaikan kegagalan tersebut.
`RoomBackupGateway` sementara menolak operasi URI: tidak lagi melaporkan sukses
fiktif atau mengganti data Room dengan fixture UI. Dialog demo tetap berlabel
simulasi; integrasi ContentResolver, picker dan dialog produksi tetap BE-18.

## BE-10 — Baseline dan titik serah terima

Kontrak BE-01–BE-09 tetap berlaku. Setup graph/server, batas adapter sementara dan
seluruh checklist BE-11–BE-20 ada di
[backend-foundation-handoff.md](backend-foundation-handoff.md). Hasil pengujian
aktual beserta blocker ada di [backend-data-test-report.md](backend-data-test-report.md).

Room tetap v1 dengan identity hash `a54683d2b24c90134a7872196b1f3a4a`, baseline
`app/schemas/com.example.kontenin.data.local.KonteninDatabase/1.json`. Perubahan
skema sesudah baseline wajib migrasi dan test preservasi data; jangan destructive
migration. Tidak ada perubahan skema atau signature HTTP/backup pada BE-10.

`CatalogServerIntegrationTest` menjalankan Express produksi dan HttpCatalogGateway
pada JVM tanpa Fragment. Test mock HTTP tetap menguji timeout/error/cancellation;
keduanya tidak menggantikan verifikasi akses jaringan pada perangkat Android.

## BE-11 s.d. BE-20 — Kontrak Final

### BE-11: RoomBackupGateway (SAF Delegate)
`RoomBackupGateway` mengoperasikan `AndroidBackupGateway` dengan real `BackupEngine`.
Mempertahankan gate mutasi `JobMutationCoordinator` selama proses impor/ekspor.

### BE-12/13: Catalog HTTP & Offline
`HttpCatalogGateway` menggunakan Retrofit + OkHttp + kotlinx.serialization.
Connect timeout 5s, read/write timeout 10s.
Graceful fallback saat offline: UI menampilkan pesan error ramah tanpa menghentikan fungsionalitas lain.

### BE-14: Catalog UI Integration
Fragment katalog terpisah untuk daftar dan detail.
Pilihan acara mengisi form job secara otomatis.

### BE-15: AlarmManagerAdapter (Platform)
`AlarmManagerAdapter` menangani pendaftaran alarm `RTC_WAKEUP`.
`exactAllowReason` memeriksa izin `SCHEDULE_EXACT_ALARM` (Android 12+).
Fallback ke inexact scheduling (`setAndAllowWhileIdle`) saat izin ditolak.

### BE-16: Receivers & Notifications
`ReminderReceiver` menerima broadcast `REMINDER_ALARM`.
Validasi ganda sebelum notifikasi: job masih ada di Room AND trigger time masih relevan.
Channel `pengingat_job` dengan `IMPORTANCE_HIGH`.
`PendingIntent` eksplisit membuka `MainActivity` membawa `job_id`.
`MainActivity` menangani cold start (`onCreate`) dan `onNewIntent` tanpa duplikasi navigasi.

### BE-17: Schedule Recovery
`RescheduleReceiver` mendaftar untuk `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`.
`KonteninApplication` memicu recovery saat app masuk foreground via `ProcessLifecycleOwner`.
`JobMutationCoordinator` menyatukan mutasi Room dan kalkulasi ulang alarm secara atomik.
Recovery idempoten: membandingkan database dengan registered keys, tidak membuat job baru.

### BE-18: SAF Backup & Restore
`BackupDocumentCoordinator` menggunakan `ActivityResultContracts.CreateDocument` dan `OpenDocument`.
`AndroidBackupGateway` membaca/menulis via `ContentResolver` dengan UTF-8 encoding.
Streams selalu ditutup dengan `use {}`.
Permintaan `MANAGE_EXTERNAL_STORAGE` tidak digunakan.
Token sekali pakai (`ImportSnapshotToken`) dikonsumsi saat commit; hilang setelah process death.

### BE-19: Device Verification
Verifikasi berjalan pada POCO X3 GT (Android 13, API 33).
14 test instrumentasi lulus.
Verifikasi adapter produksi (tanpa demo gateways).

### BE-20: Documentation & Handoff
Rekonsiliasi README dengan cakupan *offline-plus-katalog*.
Dokumentasi serah terima dua orang (A/B) lengkap dengan ERD, diagram alur, API list, dan demo guide.

