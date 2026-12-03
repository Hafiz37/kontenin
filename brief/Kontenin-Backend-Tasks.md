# Kontenin — Task Backend dan Integrasi Android v1.1

Tanggal: 3 Desember 2026  
Tim: **2 orang — Backend A dan Backend B**  
Sumber: `brief-kontenin.md`, `PRD-Kontenin-v0.1.md`, `DESIGN.md`, `Kontenin-Frontend-Tasks.md`, dan pemeriksaan kode aktual.  
Status: **rencana pengerjaan; seluruh task BE belum diverifikasi selesai**.

## 1. Tujuan dan cara memakai

Melanjutkan frontend Kontenin yang menggunakan Kotlin, Jetpack Compose, Material 3, MVVM, dan DI manual menjadi aplikasi dengan penyimpanan permanen, integrasi perangkat, dan web service nyata. Dokumen ini mengikuti delapan bagian per task pada dokumen frontend: judul, subbab detail, pekerjaan/tujuan, prompt AI, file dibuat, file diubah, testing steps, branch/commit.

Empat materi wajib pengguna adalah **Intent Android, Fragment Android, database Android, dan web service Android**. Intent dan Fragment merupakan komponen/integrasi Android, bukan backend server; keduanya tetap termasuk pekerjaan tim ini. Room memenuhi database di perangkat. Web service mencakup server HTTP yang dibuat tim dan klien Android yang memanggilnya.

Dokumen Simpanin dan TASK-DISTRIBUTION di luar folder brief **bukan acuan** dokumen ini. Dokumen sumber lama tidak diubah oleh pembuatan rencana ini.

### 1.1 Perubahan cakupan yang disengaja

Permintaan terbaru untuk web service menggantikan larangan server/API/izin INTERNET pada brief lama **hanya untuk fitur katalog acara**. Fitur utama — job, pembayaran, rekap, pengingat, dan backup — tetap lokal dan dapat digunakan tanpa internet. Tidak menambahkan login, sinkronisasi job, cloud backup, atau pengiriman data pelanggan ke server.

**[ASUMSI RENCANA]** Web service menyediakan katalog referensi jenis acara, misalnya Akad, Resepsi, dan Lamaran, beserta deskripsi singkat. Pengguna membuka katalog dari Form Job, melihat detail, lalu memilih “Gunakan acara ini”. Nama acara dikembalikan ke form; pengguna tetap dapat mengetik bebas. Ini memperluas sumber pilihan acara tanpa mengganti aturan autocomplete dari riwayat job. Katalog tidak mengubah ejaan/data job lama secara otomatis.

**[ASUMSI RENCANA]** Stack server: Node.js + Express, data katalog dari file JSON yang dikelola tim. API hanya baca, sehingga database server dan panel admin tidak diperlukan. Database Android tetap Room/SQLite. Jika rubrik dosen ternyata meminta CRUD melalui HTTP atau database server, itu perlu perluasan kontrak API; rencana ini tidak mengklaim memenuhi syarat tambahan tersebut.

### 1.2 Keputusan teknis

| Bagian | Rancangan |
|---|---|
| Data utama | Room, Entity/DAO, Flow, coroutine, transaksi, skema versi 1 |
| Aturan bisnis | Pakai ulang validator, rekap, formatter, dan aturan frontend yang sudah benar; pindahkan aturan bersama dari paket demo bila diperlukan |
| API Android | Retrofit + OkHttp + converter kotlinx.serialization |
| JSON cadangan | kotlinx.serialization, sesuai rekomendasi PRD; ditetapkan sebagai asumsi rencana |
| Fragment | Activity khusus katalog dengan CatalogListFragment dan CatalogDetailFragment; UI tetap Compose melalui ComposeView |
| Navigasi utama | Navigation Compose tetap untuk Beranda, Form, Detail Job, Rekap, Pengaturan |
| Intent eksplisit | Form membuka CatalogActivity; hasil pilihan kembali melalui Activity Result; notifikasi membuka MainActivity dengan jobId |
| Intent implisit | ACTION_VIEW untuk Maps, Intent pengaturan OS, SAF untuk ekspor/impor |
| Pengingat | AlarmManager exact bila diizinkan, fallback inexact bila tidak; bukan WorkManager untuk janji presisi alarm |
| Waktu dan uang | Asia/Jakarta; tanggal epoch day; waktu mulai menit; timestamp epoch millis; rupiah Long |
| Dependensi | Versi kompatibel dengan toolchain aktual, dikunci di version catalog/lockfile; jangan menebak versi terbaru |

ComposeView dapat dipasang pada Fragment; komposisinya mengikuti lifecycle view Fragment dengan `DisposeOnViewTreeLifecycleDestroyed`. Acuan: [Compose in Views](https://developer.android.com/develop/ui/compose/migrate/interoperability-apis/compose-in-views). Intent dipakai untuk interaksi antar-Activity/aplikasi: [Android Intents](https://developer.android.com/training/basics/intents). Room menyimpan data lokal: [Room](https://developer.android.com/training/data-storage/room). Pemilihan alarm dan izin mengikuti [Schedule alarms](https://developer.android.com/develop/background-work/services/alarms), bukan asumsi lama bahwa setAlarmClock selalu bebas izin.

## 2. Aturan sumber dan integrasi kode aktual

- Keputusan terisi pada PRD §10 dan DESIGN §10A/10B didahulukan daripada kalimat lama yang belum diperbarui, kecuali perubahan cakupan eksplisit di dokumen ini.
- Package aktual adalah `com.example.kontenin`, bukan placeholder `com.contoh.kontenin` pada rencana frontend.
- `AppContainer` saat ini membuat DemoJobGateway, DemoReminderGateway, DemoBackupGateway, dan DemoExternalActionGateway. Penggantian adapter harus nyata; keberadaan interface saja bukan backend selesai.
- Kontrak ReminderGateway saat ini menerima tanggal/jam tanpa jobId ketika menjadwalkan. BE-01 wajib merancang perubahan menjadi menerima Job atau identitas lengkap agar pembatalan, edit, dan notifikasi menunjuk job yang benar. Update implementasi demo dan test yang bergantung padanya.
- BackupGateway menggunakan String bernama filePath/destinationPath. SAF menghasilkan content URI, bukan filesystem path. BE-01 menetapkan representasi URI serta token hasil validasi impor; jangan memakai `File(uri.path)`.
- Permission launcher dan Activity Result dimiliki host UI/lifecycle. Repository/adapter tidak menyimpan referensi Activity yang bocor.
- Bentrok tetap peringatan nonblokir; duplikat mengosongkan tanggal/acara dan mengembalikan dibayar ke 0. Piutang memakai `sekarang >= waktu selesai` dan dibayar < fee.
- Pertahankan lima layar, tema, aksesibilitas, dan semua fitur PRD yang sudah dibuat. Hanya tambahkan akses katalog dan layar katalog yang diperlukan.
- Konflik format judul notifikasi FR-4 versus DESIGN D-12 diselesaikan sebagai **[ASUMSI RENCANA]**: judul memakai H-7/H-3/H-1/3 jam lagi sesuai jenis pengingat; isi memuat nama hari aktual, tanggal mulai, rentang jam, dan alamat jika ada. Catat keputusan di BE-01.
- Jangan memakai fallbackToDestructiveMigration. Jangan memasukkan data asli sebelum skema final dan gerbang penerimaan lulus. Perubahan skema setelah ada data asli memerlukan rencana migrasi dan persetujuan pemilik sesuai brief.

## 3. Pembagian dua orang dan urutan kerja

**Backend A — fondasi dan logika inti (BE-01–BE-10):** database, repository, aturan bisnis, server API, klien HTTP, mesin alarm, serialisasi, transaksi backup, pengujian dan handoff. Porsi A sengaja lebih berat karena menangani arsitektur, konsistensi data, rollback, dan pemulihan pengingat.

**Backend B — integrasi Android (BE-11–BE-20):** Intent, Fragment, hasil pilihan katalog, integrasi UI HTTP, izin sistem, receiver/notifikasi, pemasangan pemulihan alarm, SAF, pengujian perangkat dan dokumentasi.

**Urutan wajib: A menyelesaikan BE-01 sampai BE-10 terlebih dahulu, kemudian B melanjutkan BE-11 sampai BE-20.** Tidak ada task A yang menunggu implementasi B. Tiap task dikerjakan setelah task sebelumnya selesai dan digabungkan. Jumlah 10:10 adalah pembagian jumlah tugas, bukan pembagian beban yang sama; waktu A diperkirakan lebih panjang, tanpa menetapkan durasi sebelum pengerjaan.

| ID | Pemilik | Tugas | Prasyarat urutan |
|---|---|---|---|
| BE-01 | A | Tetapkan kontrak dan fondasi backend | Audit frontend |
| BE-02 | A | Bangun Room Entity, DAO, dan database | BE-01 |
| BE-03 | A | Implementasikan JobGateway persisten | BE-02 |
| BE-04 | A | Hubungkan pembayaran dan aturan bisnis ke data nyata | BE-03 |
| BE-05 | A | Bangun server REST katalog acara | BE-04 |
| BE-06 | A | Bangun klien web service Android | BE-05 |
| BE-07 | A | Bangun mesin pengingat dan pemulihan jadwal | BE-06 |
| BE-08 | A | Tetapkan serializer dan validator cadangan JSON | BE-07 |
| BE-09 | A | Bangun mesin ekspor dan impor atomik | BE-08 |
| BE-10 | A | Verifikasi fondasi dan serahkan hasil A ke B | BE-09 |
| BE-11 | B | Implementasikan Intent Maps dan pengaturan sistem | BE-10 |
| BE-12 | B | Bangun host katalog dengan dua Fragment Android | BE-11 |
| BE-13 | B | Hubungkan Intent eksplisit dan hasil pilihan katalog | BE-12 |
| BE-14 | B | Sambungkan Fragment ke katalog online | BE-13 |
| BE-15 | B | Implementasikan izin nyata dan uji alarm awal | BE-14 |
| BE-16 | B | Bangun receiver, notifikasi, dan Intent Detail Job | BE-15 |
| BE-17 | B | Pulihkan jadwal setelah mutasi, reboot, dan update | BE-16 |
| BE-18 | B | Integrasikan ekspor dan impor melalui SAF | BE-17 |
| BE-19 | B | Verifikasi alur aplikasi dan perangkat Android | BE-18 |
| BE-20 | B | Finalisasi dokumentasi dan serah terima dua orang | BE-19 |

### 3.1 Batas tanggung jawab dan gerbang A → B

A membangun layanan inti yang dapat diuji tanpa picker, Fragment, atau permission launcher milik B. Mesin backup menerima stream/snapshot; mesin pengingat menerima job, clock, dan status izin melalui dependency yang dapat diinjeksi. A juga membangun adapter AlarmManager dengan pengecekan kemampuan exact/fallback; test dapat memakai fake platform atau instrumentasi terkontrol. Integrasi layar dan broadcast produksi dilakukan B.

Pada BE-10, A menyerahkan: build yang berhasil, Room/CRUD nyata, API yang dapat dijalankan, klien HTTP teruji, mesin alarm dan backup teruji, kontrak stabil, serta daftar integrasi Android yang masih terbuka. A tidak wajib menunggu uji notifikasi lewat UI, SAF picker, atau Fragment karena itu milik B. B memulai dari hasil gabungan BE-10, tidak membuat ulang mesin tersebut.

A memiliki `data/`, `domain/`, `server/`, inti `backup/`, serta kalkulator/scheduler/recovery pengingat. B memiliki `platform/`, `ui/catalog/`, receiver/notifikasi, permission flow, dan pengkabelan lifecycle. B boleh menyesuaikan adapter integrasi tanpa mengubah aturan data; bug fondasi yang ditemukan dicatat dan diperbaiki sebelum melanjutkan. File bersama mengikuti pemilik tahap aktif; tidak ada pengerjaan paralel yang diwajibkan.

## 4. Kontrak data dan layanan

### 4.1 Database Android

Tabel `jobs` mengikuti seluruh field model Job aktual dan PRD §7: id Long auto-generate; namaPengantin1/2; tanggal; jamMulaiMenit; durasiMenit; acara; alamat; shareloc; sumberJob; fee; dibayar; catatan; createdAt; updatedAt. Index tanggal. Tidak menyimpan status lunas, sisa, jam selesai, ataupun piutang sebagai kolom.

Validasi tetap: nama/acara/sumber 1–50 karakter; alamat maksimal 300; catatan maksimal 1000; jam 0–1439; durasi 30–1440 kelipatan 30; fee >= 0; dibayar 0..fee; shareloc kosong atau http(s). Normalisasi trim/spasi mengikuti aturan lama. Operasi tulis dan normalisasi yang harus konsisten menggunakan transaksi. Skema awal diekspor ke `app/schemas/`.

Katalog hanya disimpan dalam state/memori selama sesi. Belum ada tabel katalog atau cache permanen. Tanpa internet, input manual dan saran dari job lokal tetap tersedia. Data job tidak bergantung pada ID katalog: yang disimpan adalah nama acara.

### 4.2 API katalog v1

| Method/path | Hasil sukses | Kegunaan |
|---|---|---|
| GET /api/v1/health | 200, `{"status":"ok"}` | Pemeriksaan server |
| GET /api/v1/event-types | 200, `{"data":[{"id":"akad","name":"Akad","description":"Pelaksanaan akad nikah."}]}` | Daftar katalog |
| GET /api/v1/event-types/{id} | 200, `{"data":{"id":"akad","name":"Akad","description":"Pelaksanaan akad nikah."}}` | Detail katalog |

Error: `{"error":{"code":"NOT_FOUND","message":"Acara tidak ditemukan"}}`, HTTP 404 untuk ID yang tidak ada; 500 untuk kegagalan internal tanpa stack trace. ID unik, nama 1–50 karakter, deskripsi maksimal 500 karakter. Respons JSON UTF-8. File data server divalidasi saat startup. Tidak ada endpoint POST/PUT/DELETE dalam versi ini karena katalog dibaca pengguna dan dikelola pengembang melalui file data.

Server harus benar-benar dijalankan dan dapat dijangkau Android saat demo; fixture dalam APK bukan bukti web service. Simpan lockfile dan cara start/test server. Base URL dikonfigurasi per build, tidak di-hardcode tersebar. Endpoint rilis memakai HTTPS; bila demo lokal memakai HTTP, izinkan hanya pada build debug. Dokumentasikan alamat host emulator/perangkat serta port aktual. INTERNET ditambahkan karena permintaan web service; kegagalan jaringan tidak memblokir CRUD Room.

### 4.3 Konsistensi alarm dan backup

Room dan AlarmManager tidak dapat menjadi satu transaksi atomik. Setelah CRUD berhasil, jalankan sinkronisasi alarm; bila gagal, laporkan job sudah tersimpan tetapi pengingat perlu dipulihkan. Retry alarm tidak boleh membuat job kedua. Reschedule saat startup/boot/update memulihkan keadaan dari database sebagai sumber kebenaran.

Impor: pilih URI → baca snapshot terbatas → validasi seluruhnya → tampilkan jumlah → konfirmasi pengguna → batalkan alarm lama → ganti jobs dalam satu transaksi → reschedule. Jika transaksi gagal, rollback dan reschedule dari database lama. Jika reschedule gagal setelah commit, data impor tetap tersimpan; laporkan peringatan dan sediakan pemulihan, jangan menyatakan rollback data terjadi. Gunakan snapshot/token validasi agar isi yang dikonfirmasi sama dengan yang diimpor. Blokir mutasi lain selama penggantian data.

## 5. Konvensi file dan prompt AI

| Alias | Lokasi relatif root |
|---|---|
| K/ | app/src/main/java/com/example/kontenin/ |
| R/ | app/src/main/res/ |
| T/ | app/src/test/java/com/example/kontenin/ |
| A/ | app/src/androidTest/java/com/example/kontenin/ |
| S/ | server/ |

Nama file baru adalah rencana, bukan klaim sudah dibuat. Gunakan file setara yang sudah ada; jangan menduplikasi fungsi. File yang dibuat pada task sebelumnya menjadi file yang diubah pada task berikutnya.

**Instruksi umum prompt AI:** baca sumber di folder brief, dokumen ini, kode aktual, dan aturan repository. Implementasikan hanya task yang dipilih beserta prasyarat yang sudah selesai. Jaga pekerjaan orang lain. Gunakan strings.xml, error bertipe, coroutine untuk I/O, dan DI manual. Jangan memanggil database/jaringan pada main thread. Jangan menulis ulang UI atau aturan bisnis yang sudah benar. Laporkan file aktual, perintah test, hasil nyata, dan blocker; pengujian yang belum dijalankan tetap ditulis belum diuji. Branch/commit di bawah hanya usulan untuk implementasi nanti.

---

## BE-01 — Tetapkan kontrak dan fondasi backend

### 1. Judul

Tetapkan kontrak dan fondasi backend. **Penanggung jawab: A.**

### 2. Subbab detail

Prasyarat: Audit frontend selesai dan digabungkan. Acuan: keputusan dan kontrak §1–4 dokumen ini serta fitur terkait pada PRD/brief.

Audit kontrak aktual dan pisahkan dependency produksi/demo. Tetapkan perubahan signature pengingat menjadi berbasis Job/jobId, mekanisme request izin dari UI, dan backup berbasis URI/snapshot token. Tentukan Application-scoped container agar Activity katalog, receiver, dan MainActivity memakai database yang sama. Catat asumsi katalog, JSON, judul notifikasi, serta batas offline. Tambahkan dependensi kompatibel secara terpusat tanpa mengklaim adapter nyata sudah ada.

Tetapkan kontrak terpisah untuk BackupEngine (stream/snapshot, validasi, commit) dan host SAF; ReminderScheduler/ReminderRecovery (logika dan adapter sistem) serta permission launcher/receiver. Kontrak ini harus cukup bagi A menyelesaikan BE-10 tanpa kode B. Review B bukan prasyarat pengerjaan A.

### 3. Apa yang dilakukan dan supaya apa

Mencegah kedua orang mengimplementasikan kontrak berbeda dan memastikan integrasi dapat dilakukan bertahap. Task diterima setelah perilaku tersebut dibuktikan oleh testing steps; bukan hanya file berhasil dibuat.

### 4. Prompt AI

> Kerjakan BE-01: tetapkan kontrak dan fondasi backend, mengikuti instruksi umum §5. Prasyarat Audit frontend harus sudah selesai. Implementasikan seluruh detail task ini, pertahankan kontrak hasil tahap sebelumnya dan jalankan testing steps. Jangan mengerjakan task berikutnya atau mengklaim pengujian yang belum dijalankan.

### 5. File yang dibuat dan bagaimana

- `K/KonteninApplication.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `docs/backend-decisions.md` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `docs/backend-contracts.md` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.

### 6. File yang diubah dan bagaimana

- `K/contract/*.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/AppContainer.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/MainActivity.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/demo/*Gateway.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `app/src/main/AndroidManifest.xml` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `gradle/libs.versions.toml` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `app/build.gradle.kts` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `test terdampak` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.

### 7. Testing steps

1. Build frontend tetap berhasil dengan adapter demo setelah perubahan kontrak.
2. Cocokkan setiap signature dengan dokumen; scheduling membawa identitas job dan akses URI tidak memakai filesystem path.
3. Periksa lifecycle container dan tidak ada Activity disimpan sebagai singleton.

### 8. Branch & commit message

- Branch: `codex/be-01-contracts`
- Commit message: `feat(backend): contracts`

---

## BE-02 — Bangun Room Entity, DAO, dan database

### 1. Judul

Bangun Room Entity, DAO, dan database. **Penanggung jawab: A.**

### 2. Subbab detail

Prasyarat: BE-01 selesai dan digabungkan. Acuan: keputusan dan kontrak §1–4 dokumen ini serta fitur terkait pada PRD/brief.

Buat JobEntity dan mapper model, JobDao untuk observasi, insert/update/delete, pembayaran, query rentang kandidat bentrok, snapshot, dan replace-all transaksional. Gunakan Long untuk uang/ID, index tanggal, exportSchema, dan versi awal 1. Hindari destructive migration. Tidak memasukkan seed demo ke database produksi.

### 3. Apa yang dilakukan dan supaya apa

Menyediakan penyimpanan permanen dengan skema yang sesuai model yang sudah digunakan frontend. Task diterima setelah perilaku tersebut dibuktikan oleh testing steps; bukan hanya file berhasil dibuat.

### 4. Prompt AI

> Kerjakan BE-02: bangun room entity, dao, dan database, mengikuti instruksi umum §5. Prasyarat BE-01 harus sudah selesai. Implementasikan seluruh detail task ini, pertahankan kontrak hasil tahap sebelumnya dan jalankan testing steps. Jangan mengerjakan task berikutnya atau mengklaim pengujian yang belum dijalankan.

### 5. File yang dibuat dan bagaimana

- `K/data/local/JobEntity.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `K/data/local/JobDao.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `K/data/local/KonteninDatabase.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `K/data/local/JobMapper.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `app/schemas/` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `A/data/JobDaoTest.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.

### 6. File yang diubah dan bagaimana

- `K/AppContainer.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `app/build.gradle.kts` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `gradle/libs.versions.toml` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.

### 7. Testing steps

1. Insert, tutup database, buka ulang; seluruh field tetap identik.
2. Observer menerima perubahan update/delete; query tanggal mengembalikan kandidat yang tepat.
3. Gagalkan replace-all di tengah transaksi; data awal tetap utuh.

### 8. Branch & commit message

- Branch: `codex/be-02-room`
- Commit message: `feat(backend): room`

---

## BE-03 — Implementasikan JobGateway persisten

### 1. Judul

Implementasikan JobGateway persisten. **Penanggung jawab: A.**

### 2. Subbab detail

Prasyarat: BE-02 selesai dan digabungkan. Acuan: keputusan dan kontrak §1–4 dokumen ini serta fitur terkait pada PRD/brief.

Implementasikan RoomJobGateway melalui DAO. Sambungkan adapter produksi ke ViewModel existing tanpa menyalin UI. createdAt tetap saat edit; updatedAt berubah; duplikat mendapat ID baru. Validasi ulang di boundary penyimpanan. Tangani record tidak ditemukan, error I/O, ketuk ganda dan pembatalan coroutine dengan benar. Gateway demo tetap tersedia hanya untuk preview/test atau mode demo eksplisit.

### 3. Apa yang dilakukan dan supaya apa

Membuat tambah, lihat, ubah, duplikat, dan hapus benar-benar tersimpan setelah proses dimulai ulang. Task diterima setelah perilaku tersebut dibuktikan oleh testing steps; bukan hanya file berhasil dibuat.

### 4. Prompt AI

> Kerjakan BE-03: implementasikan jobgateway persisten, mengikuti instruksi umum §5. Prasyarat BE-02 harus sudah selesai. Implementasikan seluruh detail task ini, pertahankan kontrak hasil tahap sebelumnya dan jalankan testing steps. Jangan mengerjakan task berikutnya atau mengklaim pengujian yang belum dijalankan.

### 5. File yang dibuat dan bagaimana

- `K/data/RoomJobGateway.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `A/data/RoomJobGatewayTest.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.

### 6. File yang diubah dan bagaimana

- `K/AppContainer.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/presentation/jobform/JobFormViewModel.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/presentation/jobdetail/JobDetailViewModel.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/ui/debug/DemoControls.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.

### 7. Testing steps

1. Tambah/edit job, matikan proses, buka lagi; data terbaru tetap ada.
2. Duplikat tidak mengubah sumber; hapus tidak muncul kembali setelah restart.
3. Kegagalan simpan tidak dilaporkan sukses; ketuk ganda tidak membuat dua job.

### 8. Branch & commit message

- Branch: `codex/be-03-persistent-crud`
- Commit message: `feat(backend): persistent crud`

---

## BE-04 — Hubungkan pembayaran dan aturan bisnis ke data nyata

### 1. Judul

Hubungkan pembayaran dan aturan bisnis ke data nyata. **Penanggung jawab: A.**

### 2. Subbab detail

Prasyarat: BE-03 selesai dan digabungkan. Acuan: keputusan dan kontrak §1–4 dokumen ini serta fitur terkait pada PRD/brief.

Pakai ulang PaymentValidator, RecapCalculator, HomeRules dan normalisasi autocomplete. Ekstrak aturan bentrok dari demo ke domain bersama bila diperlukan, lalu gunakan untuk demo maupun Room. Bentrok memakai menit absolut, kandidat tanggal ±1, excludeId, dan tidak memblokir Tetap Simpan. Update pembayaran atomik. Rekap mengikuti tanggal acara, minggu Senin, piutang semua periode setelah acara selesai.

### 3. Apa yang dilakukan dan supaya apa

Memastikan aturan frontend tidak berubah ketika sumber data beralih ke database. Task diterima setelah perilaku tersebut dibuktikan oleh testing steps; bukan hanya file berhasil dibuat.

### 4. Prompt AI

> Kerjakan BE-04: hubungkan pembayaran dan aturan bisnis ke data nyata, mengikuti instruksi umum §5. Prasyarat BE-03 harus sudah selesai. Implementasikan seluruh detail task ini, pertahankan kontrak hasil tahap sebelumnya dan jalankan testing steps. Jangan mengerjakan task berikutnya atau mengklaim pengujian yang belum dijalankan.

### 5. File yang dibuat dan bagaimana

- `K/domain/ConflictRules.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `T/domain/ConflictRulesTest.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `A/data/PaymentPersistenceTest.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.

### 6. File yang diubah dan bagaimana

- `K/data/RoomJobGateway.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/demo/DemoConflictRules.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/presentation/recap/RecapViewModel.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `validator/aturan existing jika diperlukan` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.

### 7. Testing steps

1. Uji lintas tengah malam, durasi 24 jam, berurutan tanpa jeda, dan edit mengecualikan diri sendiri.
2. Uji fee 0, DP, lunas, serta fee lebih kecil daripada dibayar ditolak tanpa perubahan database.
3. Bandingkan rekap dengan fixture FE-15 dan pastikan pembayaran langsung memperbarui piutang.

### 8. Branch & commit message

- Branch: `codex/be-04-business-rules`
- Commit message: `feat(backend): business rules`

---

## BE-05 — Bangun server REST katalog acara

### 1. Judul

Bangun server REST katalog acara. **Penanggung jawab: A.**

### 2. Subbab detail

Prasyarat: BE-04 selesai dan digabungkan. Acuan: keputusan dan kontrak §1–4 dokumen ini serta fitur terkait pada PRD/brief.

Buat server Express sesuai tiga endpoint §4.2. Pisahkan aplikasi dari proses listen agar bisa diuji. Muat dan validasi file data saat startup; sediakan minimal Akad, Resepsi, Lamaran. Pastikan content type JSON, status 200/404/500, dan error konsisten. Sertakan skrip start/test, lockfile, konfigurasi port, serta petunjuk emulator dan perangkat fisik. API tidak menerima/mencatat payload job pengguna.

### 3. Apa yang dilakukan dan supaya apa

Menyediakan web service sungguhan yang dibuat dan dijalankan oleh tim. Task diterima setelah perilaku tersebut dibuktikan oleh testing steps; bukan hanya file berhasil dibuat.

### 4. Prompt AI

> Kerjakan BE-05: bangun server rest katalog acara, mengikuti instruksi umum §5. Prasyarat BE-04 harus sudah selesai. Implementasikan seluruh detail task ini, pertahankan kontrak hasil tahap sebelumnya dan jalankan testing steps. Jangan mengerjakan task berikutnya atau mengklaim pengujian yang belum dijalankan.

### 5. File yang dibuat dan bagaimana

- `S/package.json` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `S/package-lock.json` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `S/src/app.js` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `S/src/server.js` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `S/data/event-types.json` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `S/test/catalog.test.js` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `S/README.md` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.

### 6. File yang diubah dan bagaimana

- `docs/backend-contracts.md` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.

### 7. Testing steps

1. Jalankan server; request health, daftar, dan detail menghasilkan body sesuai kontrak.
2. ID tidak ada menghasilkan 404; data sumber invalid membuat startup gagal dengan pesan operasional.
3. Ubah katalog server dan restart; request berikutnya menampilkan perubahan tanpa rebuild APK.

### 8. Branch & commit message

- Branch: `codex/be-05-catalog-server`
- Commit message: `feat(backend): catalog server`

---

## BE-06 — Bangun klien web service Android

### 1. Judul

Bangun klien web service Android. **Penanggung jawab: A.**

### 2. Subbab detail

Prasyarat: BE-05 selesai dan digabungkan. Acuan: keputusan dan kontrak §1–4 dokumen ini serta fitur terkait pada PRD/brief.

Buat DTO, Retrofit service dan HttpCatalogGateway. Konfigurasi base URL per build dan timeout terbatas. Map response menjadi state loading/success/empty/error; tangani timeout, jaringan putus, non-2xx, JSON invalid, dan pembatalan request. Jangan membuat retry tanpa batas atau mengganti response gagal dengan fixture seolah berhasil. Tambahkan INTERNET; pengecualian cleartext hanya debug jika demo lokal memerlukannya.

### 3. Apa yang dilakukan dan supaya apa

Menghubungkan aplikasi ke server HTTP dengan penanganan kegagalan yang terukur. Task diterima setelah perilaku tersebut dibuktikan oleh testing steps; bukan hanya file berhasil dibuat.

### 4. Prompt AI

> Kerjakan BE-06: bangun klien web service android, mengikuti instruksi umum §5. Prasyarat BE-05 harus sudah selesai. Implementasikan seluruh detail task ini, pertahankan kontrak hasil tahap sebelumnya dan jalankan testing steps. Jangan mengerjakan task berikutnya atau mengklaim pengujian yang belum dijalankan.

### 5. File yang dibuat dan bagaimana

- `K/contract/CatalogGateway.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `K/data/remote/CatalogDto.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `K/data/remote/CatalogApi.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `K/data/remote/HttpCatalogGateway.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `T/data/CatalogGatewayTest.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `app/src/debug/AndroidManifest.xml bila diperlukan` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.

### 6. File yang diubah dan bagaimana

- `K/AppContainer.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `app/src/main/AndroidManifest.xml` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `app/build.gradle.kts` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `gradle/libs.versions.toml` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `docs/backend-contracts.md` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.

### 7. Testing steps

1. Uji menggunakan server HTTP test: 200, kosong, 404, 500, malformed JSON, timeout.
2. Request yang dibatalkan tidak menghasilkan error UI palsu atau callback usang.
3. Periksa konfigurasi release tidak mengizinkan HTTP umum; dependency server lokal tidak wajib bagi CRUD job.

### 8. Branch & commit message

- Branch: `codex/be-06-http-client`
- Commit message: `feat(backend): http client`

---

## BE-07 — Bangun mesin pengingat dan pemulihan jadwal

### 1. Judul

Bangun mesin pengingat dan pemulihan jadwal. **Penanggung jawab: A.**

### 2. Subbab detail

Prasyarat: BE-06 selesai dan digabungkan. Acuan: keputusan dan kontrak §1–4 dokumen ini serta fitur terkait pada PRD/brief.

Hitung H-7/H-3/H-1 pukul 08.00 WIB dan tiga jam sebelum mulai. Hanya jadwalkan waktu > sekarang; yang lewat dilewati tanpa bunyi langsung. Gunakan AppClock. Identitas PendingIntent stabil per jobId dan jenis, satu pembuat bersama untuk schedule/cancel, FLAG_IMMUTABLE. Hindari overflow rumus id*4 menjadi Int: gunakan data URI unik berisi Long jobId/jenis; gunakan tag notifikasi berbasis identitas lengkap. Pembayaran tidak memengaruhi jadwal.

Tambahkan ReminderRecovery dan JobMutationCoordinator inti: mutasi Room selesai sebelum efek alarm, kegagalan scheduler tidak mengulang insert, cancel/schedule idempotent dan reschedule dari database. Bangun adapter AlarmManager dengan capability check serta fallback inexact; permission launcher, receiver/notifikasi, dan hook boot/startup belum dipasang. Pakai target receiver uji pada instrumentasi bila diperlukan. Perubahan waktu diuji melalui clock terinjeksi. Hasil A belum membuktikan notifikasi produksi berbunyi; integrasi akhir milik B pada BE-15–BE-17.

### 3. Apa yang dilakukan dan supaya apa

Menghasilkan pengingat deterministik, dapat dibatalkan, dan tidak saling menimpa antar-job. Task diterima setelah perilaku tersebut dibuktikan oleh testing steps; bukan hanya file berhasil dibuat.

### 4. Prompt AI

> Kerjakan BE-07: bangun mesin pengingat dan pemulihan jadwal, mengikuti instruksi umum §5. Prasyarat BE-06 harus sudah selesai. Implementasikan seluruh detail task ini, pertahankan kontrak hasil tahap sebelumnya dan jalankan testing steps. Jangan mengerjakan task berikutnya atau mengklaim pengujian yang belum dijalankan.

### 5. File yang dibuat dan bagaimana

- `K/reminder/ReminderTimeCalculator.kt; K/reminder/ReminderIdentity.kt` — perhitungan dan identitas stabil.
- `K/reminder/ReminderScheduler.kt; K/reminder/ReminderRecovery.kt; K/domain/JobMutationCoordinator.kt` — mesin, adapter AlarmManager, dan pemulihan.
- `T/reminder/ReminderTimeCalculatorTest.kt; T/reminder/ReminderRecoveryTest.kt; A/reminder/AlarmAdapterTest.kt` — pengujian inti dan adapter tanpa UI B.

### 6. File yang diubah dan bagaimana

- `K/AppContainer.kt; docs/backend-contracts.md; docs/backend-decisions.md` — dependency inti dan cara B memasang host/receiver nanti.

### 7. Testing steps

1. Uji lintas bulan/tahun, jam sistem bukan WIB, acara masa lalu dan kurang dari tiga jam.
2. Uji ID Long besar dan beberapa jenis pengingat; tidak ada identitas tabrakan.
3. Schedule berulang tidak menggandakan alarm; cancel memakai identitas yang sama.

### 8. Branch & commit message

- Branch: `codex/be-07-job-alarms`
- Commit message: `feat(backend): job alarms`

---

## BE-08 — Tetapkan serializer dan validator cadangan JSON

### 1. Judul

Tetapkan serializer dan validator cadangan JSON. **Penanggung jawab: A.**

### 2. Subbab detail

Prasyarat: BE-07 selesai dan digabungkan. Acuan: keputusan dan kontrak §1–4 dokumen ini serta fitur terkait pada PRD/brief.

Buat DTO backup app/schemaVersion/exportedAt/jobs sesuai PRD, terpisah dari Entity. Validasi semua field dan tipe, ID positif unik, timestamp/tanggal representable, uang dan panjang teks, sebelum menulis database. Tolak app salah, versi tidak didukung, ID ganda, tipe salah dan satu job invalid. Versi awal hanya mendukung schemaVersion 1; versi lebih lama nanti harus punya converter eksplisit. Tetapkan batas baca 10 MiB dan 1000 job sebagai [ASUMSI RENCANA], berikan pesan khusus bila terlampaui.

### 3. Apa yang dilakukan dan supaya apa

Membuat format cadangan konsisten dan mencegah file invalid merusak data. Task diterima setelah perilaku tersebut dibuktikan oleh testing steps; bukan hanya file berhasil dibuat.

### 4. Prompt AI

> Kerjakan BE-08: tetapkan serializer dan validator cadangan json, mengikuti instruksi umum §5. Prasyarat BE-07 harus sudah selesai. Implementasikan seluruh detail task ini, pertahankan kontrak hasil tahap sebelumnya dan jalankan testing steps. Jangan mengerjakan task berikutnya atau mengklaim pengujian yang belum dijalankan.

### 5. File yang dibuat dan bagaimana

- `K/backup/BackupDocument.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `K/backup/BackupSerializer.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `K/backup/BackupValidator.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `T/backup/BackupValidationTest.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.

### 6. File yang diubah dan bagaimana

- `docs/backend-contracts.md` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `gradle/libs.versions.toml` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `app/build.gradle.kts` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.

### 7. Testing steps

1. Round-trip seluruh field dengan karakter Indonesia, newline, kosong opsional dan ID besar.
2. Uji field hilang/null/tipe salah, duplikat ID, schema 0/lebih baru dan nilai dibayar > fee.
3. Satu record invalid menolak seluruh file; batas ukuran/jumlah menghasilkan error jelas.

### 8. Branch & commit message

- Branch: `codex/be-08-backup-format`
- Commit message: `feat(backend): backup format`

---

## BE-09 — Bangun mesin ekspor dan impor atomik

### 1. Judul

Bangun mesin ekspor dan impor atomik. **Penanggung jawab: A.**

### 2. Subbab detail

Prasyarat: BE-08 selesai dan digabungkan. Acuan: §4.3, PRD FR-7 dan EC-16–18.

Buat BackupEngine untuk ekspor snapshot konsisten ke OutputStream dan baca/validasi InputStream tanpa ketergantungan picker. Pertahankan snapshot/token yang dikonfirmasi. Setelah konfirmasi melalui pemanggil, blokir mutasi bersamaan, batalkan alarm lama melalui mesin BE-07, replace-all dalam satu transaksi Room, lalu reschedule. Jika transaksi gagal, rollback dan pulihkan jadwal data lama. Jika reschedule gagal setelah commit, hasil membedakan sukses data dengan warning pengingat. Token hilang berarti validasi/konfirmasi harus diulang. Pertahankan ID dan pastikan insert berikutnya tidak bentrok. Integrasi content URI dan dialog produksi baru dilakukan B pada BE-18.

### 3. Apa yang dilakukan dan supaya apa

Memastikan restore bersifat semua-atau-tidak-sama-sekali untuk data dan dapat memulihkan pengingat. Task diterima setelah perilaku tersebut dibuktikan oleh testing steps; bukan hanya file berhasil dibuat.

### 4. Prompt AI

> Kerjakan BE-09: bangun mesin ekspor dan impor atomik, mengikuti instruksi umum §5. Prasyarat BE-08 harus sudah selesai. Implementasikan seluruh detail task ini, pertahankan kontrak hasil tahap sebelumnya dan jalankan testing steps. Jangan mengerjakan task berikutnya atau mengklaim pengujian yang belum dijalankan.

### 5. File yang dibuat dan bagaimana

- `K/backup/BackupEngine.kt; K/backup/ValidatedBackupStore.kt` — ekspor stream, snapshot validasi, impor transaksional.
- `A/backup/BackupImportTransactionTest.kt; A/backup/BackupRoundTripTest.kt` — test dengan stream/file sementara dan scheduler terinjeksi.

### 6. File yang diubah dan bagaimana

- `K/data/local/JobDao.kt; K/contract/BackupGateway.kt; K/AppContainer.kt; docs/backend-contracts.md` — layanan backup inti; UI demo tidak boleh mengklaim file produksi telah tersimpan.

### 7. Testing steps

1. Ekspor → hapus → impor; seluruh field/ID kembali dan jadwal masa depan dipulihkan.
2. Batal konfirmasi, file invalid dan kegagalan transaksi mempertahankan data lama; alarm lama dipulihkan.
3. Gagalkan scheduler setelah commit; data baru tetap ada dan warning/retry pemulihan tidak mengimpor ulang.
4. Impor ID tinggi lalu tambah job; tidak ada primary key collision.

### 8. Branch & commit message

- Branch: `codex/be-09-saf-import`
- Commit message: `feat(backend): saf import`

---

## BE-10 — Verifikasi fondasi dan serahkan hasil A ke B

### 1. Judul

Verifikasi fondasi dan serahkan hasil A ke B. **Penanggung jawab: A.**

### 2. Subbab detail

Prasyarat: BE-09 selesai dan digabungkan.

Verifikasi hasil BE-01–BE-09: database persisten, aturan bisnis, kontrak HTTP, serializer, transaksi backup, scheduler dan recovery inti. Uji klien ke server nyata melalui integration test tanpa Fragment. Jalankan build, lint, unit test, test server, dan instrumentasi data yang tersedia. Rekam skema versi 1; jika berubah, wajib migrasi dan test preservasi data. Buat handoff kontrak dan daftar pemasangan yang harus dilakukan B. Tidak mensyaratkan Fragment, permission launcher, receiver produksi atau picker SAF yang belum menjadi tugas A. Semua hasil perangkat yang belum tersedia dicatat sebagai blocker, bukan lulus.

### 3. Apa yang dilakukan dan supaya apa

Menyelesaikan pekerjaan inti A dan menyediakan titik serah terima yang dapat dijalankan B tanpa menunggu tugas A lain. Gerbang ini adalah penerimaan fondasi, bukan penerimaan seluruh aplikasi.

### 4. Prompt AI

> Kerjakan BE-10: verifikasi fondasi dan serahkan hasil a ke b, mengikuti instruksi umum §5. Prasyarat BE-09 harus sudah selesai. Implementasikan seluruh detail task ini, pertahankan kontrak hasil tahap sebelumnya dan jalankan testing steps. Jangan mengerjakan task berikutnya atau mengklaim pengujian yang belum dijalankan.

### 5. File yang dibuat dan bagaimana

- `docs/backend-foundation-handoff.md` — kontrak, setup server, dependency dan checklist integrasi B.
- `docs/backend-data-test-report.md` — bukti uji database, HTTP, backup stream, alarm/recovery inti.

### 6. File yang diubah dan bagaimana

- `File implementasi yang terbukti gagal` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `S/README.md` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `docs/backend-contracts.md` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.

### 7. Testing steps

1. Jalankan :app:testDebugUnitTest, :app:assembleDebug, :app:lintDebug, test server dan instrumentasi fondasi yang tersedia; catat hasil nyata.
2. Uji 1000 job, round-trip stream, rollback dan gagal scheduler setelah commit; data tidak parsial dan insert tidak diulang.
3. Buktikan klien menerima respons server nyata melalui integration test tanpa menunggu layar katalog.
4. Pastikan handoff menyebut seluruh integrasi BE-11–BE-20 yang belum ada; tidak ada dependensi fondasi pada implementasi B.

### 8. Branch & commit message

- Branch: `codex/be-10-data-api-verification`
- Commit message: `test(backend): data api verification`

---

## BE-11 — Implementasikan Intent Maps dan pengaturan sistem

### 1. Judul

Implementasikan Intent Maps dan pengaturan sistem. **Penanggung jawab: B.**

### 2. Subbab detail

Prasyarat: BE-10 selesai dan digabungkan. Acuan: keputusan dan kontrak §1–4 dokumen ini serta fitur terkait pada PRD/brief.

Ganti DemoExternalActionGateway dengan adapter Android. ACTION_VIEW hanya menerima URI http(s) yang valid. Buka pengaturan aplikasi/notifikasi/alarm sesuai versi OS melalui host UI. Tangani ActivityNotFoundException dan kegagalan akses. Pertahankan perilaku tombol Maps tersembunyi ketika link kosong/bermasalah, tanpa preflight jaringan. Jangan menambahkan CALL_PHONE atau akses penyimpanan luas.

### 3. Apa yang dilakukan dan supaya apa

Menghubungkan tombol frontend ke aplikasi Maps dan pengaturan perangkat yang nyata. Task diterima setelah perilaku tersebut dibuktikan oleh testing steps; bukan hanya file berhasil dibuat.

### 4. Prompt AI

> Kerjakan BE-11: implementasikan intent maps dan pengaturan sistem, mengikuti instruksi umum §5. Prasyarat BE-10 harus sudah selesai. Implementasikan seluruh detail task ini, pertahankan kontrak hasil tahap sebelumnya dan jalankan testing steps. Jangan mengerjakan task berikutnya atau mengklaim pengujian yang belum dijalankan.

### 5. File yang dibuat dan bagaimana

- `K/platform/AndroidExternalActionGateway.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `A/platform/ExternalIntentTest.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.

### 6. File yang diubah dan bagaimana

- `K/AppContainer.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/MainActivity.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/ui/screens/settings/SettingsScreen.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `R/values/strings.xml` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.

### 7. Testing steps

1. Link valid membuka handler Maps/browser yang tersedia.
2. Link kosong/invalid dan tidak ada handler menghasilkan pesan tanpa crash.
3. Kembali dari Settings memperbarui status izin, bukan memakai state lama.

### 8. Branch & commit message

- Branch: `codex/be-11-android-intents`
- Commit message: `feat(backend): android intents`

---

## BE-12 — Bangun host katalog dengan dua Fragment Android

### 1. Judul

Bangun host katalog dengan dua Fragment Android. **Penanggung jawab: B.**

### 2. Subbab detail

Prasyarat: BE-11 selesai dan digabungkan. Acuan: keputusan dan kontrak §1–4 dokumen ini serta fitur terkait pada PRD/brief.

Buat CatalogActivity berbasis FragmentActivity, FragmentContainerView, CatalogListFragment dan CatalogDetailFragment. Gunakan Fragment navigation/back stack untuk alur daftar-detail; argumen detail hanya catalogId. Tiap Fragment memasang ComposeView dengan lifecycle view yang benar dan tema existing. Gunakan fake data hanya untuk tahap ini. Jangan menambahkan ulang fragment awal ketika savedInstanceState sudah ada.

### 3. Apa yang dilakukan dan supaya apa

Memenuhi penggunaan Fragment nyata tanpa menulis ulang lima layar Compose yang sudah ada. Task diterima setelah perilaku tersebut dibuktikan oleh testing steps; bukan hanya file berhasil dibuat.

### 4. Prompt AI

> Kerjakan BE-12: bangun host katalog dengan dua fragment android, mengikuti instruksi umum §5. Prasyarat BE-11 harus sudah selesai. Implementasikan seluruh detail task ini, pertahankan kontrak hasil tahap sebelumnya dan jalankan testing steps. Jangan mengerjakan task berikutnya atau mengklaim pengujian yang belum dijalankan.

### 5. File yang dibuat dan bagaimana

- `K/ui/catalog/CatalogActivity.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `K/ui/catalog/CatalogListFragment.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `K/ui/catalog/CatalogDetailFragment.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `R/layout/activity_catalog.xml` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `A/catalog/CatalogFragmentTest.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.

### 6. File yang diubah dan bagaimana

- `app/src/main/AndroidManifest.xml` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `app/build.gradle.kts` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `gradle/libs.versions.toml` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `R/values/strings.xml` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.

### 7. Testing steps

1. Daftar → detail → Back kembali ke daftar; Back berikutnya menutup Activity.
2. Rotasi/recreate tidak menggandakan Fragment atau kehilangan catalogId.
3. View Fragment yang dihancurkan melepaskan komposisi; tema dan font besar tetap sesuai.

### 8. Branch & commit message

- Branch: `codex/be-12-catalog-fragments`
- Commit message: `feat(backend): catalog fragments`

---

## BE-13 — Hubungkan Intent eksplisit dan hasil pilihan katalog

### 1. Judul

Hubungkan Intent eksplisit dan hasil pilihan katalog. **Penanggung jawab: B.**

### 2. Subbab detail

Prasyarat: BE-12 selesai dan digabungkan. Acuan: keputusan dan kontrak §1–4 dokumen ini serta fitur terkait pada PRD/brief.

Tambahkan aksi Lihat katalog acara pada Form Job, bukan mengganti autocomplete. Buka CatalogActivity dengan Activity Result API dan Intent eksplisit. Tombol Gunakan acara ini mengembalikan nama acara; batal tidak mengubah draft. Validasi hasil sebelum mengisi field, pertahankan semua field lain dan normalisasi lama. CatalogActivity tidak diekspor untuk aplikasi luar.

### 3. Apa yang dilakukan dan supaya apa

Menghasilkan alur Fragment yang berguna bagi pencatatan job dan dapat didemokan sebagai Intent eksplisit. Task diterima setelah perilaku tersebut dibuktikan oleh testing steps; bukan hanya file berhasil dibuat.

### 4. Prompt AI

> Kerjakan BE-13: hubungkan intent eksplisit dan hasil pilihan katalog, mengikuti instruksi umum §5. Prasyarat BE-12 harus sudah selesai. Implementasikan seluruh detail task ini, pertahankan kontrak hasil tahap sebelumnya dan jalankan testing steps. Jangan mengerjakan task berikutnya atau mengklaim pengujian yang belum dijalankan.

### 5. File yang dibuat dan bagaimana

- `K/platform/CatalogResultContract.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `A/catalog/CatalogSelectionTest.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.

### 6. File yang diubah dan bagaimana

- `K/ui/catalog/CatalogActivity.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/ui/catalog/CatalogDetailFragment.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/ui/screens/jobform/JobFormScreen.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/presentation/jobform/JobFormViewModel.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `R/values/strings.xml` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.

### 7. Testing steps

1. Isi draft, pilih acara melalui katalog, kembali; hanya acara berubah.
2. Batalkan katalog; semua isi draft utuh.
3. Recreate form saat perjalanan katalog; hasil diterapkan satu kali dan nilai hasil yang invalid ditolak.

### 8. Branch & commit message

- Branch: `codex/be-13-catalog-result`
- Commit message: `feat(backend): catalog result`

---

## BE-14 — Sambungkan Fragment ke katalog online

### 1. Judul

Sambungkan Fragment ke katalog online. **Penanggung jawab: B.**

### 2. Subbab detail

Prasyarat: BE-13 selesai dan digabungkan. Acuan: keputusan dan kontrak §1–4 dokumen ini serta fitur terkait pada PRD/brief.

Ganti fake katalog dengan CatalogGateway HTTP. Tambahkan CatalogViewModel dan state terpisah daftar/detail. Sediakan loading, kosong, error dan Coba lagi. Observasi state sesuai lifecycle Fragment. Tanpa internet, tampilkan pesan katalog tidak tersedia dan tetap izinkan kembali untuk mengisi acara manual. Pilihan hasil tetap melalui kontrak BE-13.

### 3. Apa yang dilakukan dan supaya apa

Menyatukan Fragment, Intent, dan web service menjadi satu alur pengguna yang nyata. Task diterima setelah perilaku tersebut dibuktikan oleh testing steps; bukan hanya file berhasil dibuat.

### 4. Prompt AI

> Kerjakan BE-14: sambungkan fragment ke katalog online, mengikuti instruksi umum §5. Prasyarat BE-13 harus sudah selesai. Implementasikan seluruh detail task ini, pertahankan kontrak hasil tahap sebelumnya dan jalankan testing steps. Jangan mengerjakan task berikutnya atau mengklaim pengujian yang belum dijalankan.

### 5. File yang dibuat dan bagaimana

- `K/presentation/catalog/CatalogViewModel.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `K/presentation/catalog/CatalogUiState.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `A/catalog/CatalogNetworkJourneyTest.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.

### 6. File yang diubah dan bagaimana

- `K/ui/catalog/CatalogListFragment.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/ui/catalog/CatalogDetailFragment.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/AppContainer.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `R/values/strings.xml` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.

### 7. Testing steps

1. Jalankan server nyata, lihat daftar/detail, pilih acara, simpan job, buka ulang.
2. Matikan server/internet; tampilkan error, kembali ke form, simpan manual tetap berhasil.
3. Ubah data server, refresh katalog; perubahan tampil tanpa mengubah job lama.

### 8. Branch & commit message

- Branch: `codex/be-14-catalog-integration`
- Commit message: `feat(backend): catalog integration`

---

## BE-15 — Implementasikan izin nyata dan uji alarm awal

### 1. Judul

Implementasikan izin nyata dan uji alarm awal. **Penanggung jawab: B.**

### 2. Subbab detail

Prasyarat: BE-14 selesai dan digabungkan. Acuan: keputusan dan kontrak §1–4 dokumen ini serta fitur terkait pada PRD/brief.

Request POST_NOTIFICATIONS pada OS yang memerlukannya setelah penjelasan simpan pertama; penolakan tidak menggagalkan simpan. Cek kemampuan exact alarm dan arahkan ke pengaturan izin; fallback ke inexact. Uji Pengingat memakai jalur scheduler yang sama dengan pengingat job. Catat OS aktual Poco X3 GT jika tersedia. Persistensi status sudah-pernah-ditanya dapat memakai DataStore; status izin aktual selalu dibaca ulang dari OS.

Gunakan ReminderScheduler dari BE-07; jangan membuat ulang mesin. Buat receiver notifikasi uji minimal untuk jalur Uji Pengingat agar task ini bisa diuji sebelum receiver job BE-16; gunakan namespace identitas khusus uji. BE-16 melengkapi receiver produksi. Izin dan pesan UI tidak mengubah hasil commit database.

### 3. Apa yang dilakukan dan supaya apa

Menguji integrasi izin dan kelayakan alarm lebih awal sebelum seluruh pengingat dibangun. Task diterima setelah perilaku tersebut dibuktikan oleh testing steps; bukan hanya file berhasil dibuat.

### 4. Prompt AI

> Kerjakan BE-15: implementasikan izin nyata dan uji alarm awal, mengikuti instruksi umum §5. Prasyarat BE-14 harus sudah selesai. Implementasikan seluruh detail task ini, pertahankan kontrak hasil tahap sebelumnya dan jalankan testing steps. Jangan mengerjakan task berikutnya atau mengklaim pengujian yang belum dijalankan.

### 5. File yang dibuat dan bagaimana

- `K/platform/PermissionCoordinator.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `K/reminder/AndroidReminderGateway.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `K/data/settings/SettingsStore.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.

### 6. File yang diubah dan bagaimana

- `K/contract/ReminderGateway.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/ui/screens/settings/SettingsScreen.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/MainActivity.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `app/src/main/AndroidManifest.xml` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `R/values/strings.xml` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.

### 7. Testing steps

1. Izinkan/tolak notifikasi; job tetap tersimpan dan banner sesuai keadaan aktual.
2. Tolak exact alarm; fallback berjalan tanpa SecurityException.
3. Jadwalkan alarm uji sekitar satu menit, matikan layar, catat target/waktu muncul dan izin aktual; jika tidak ada perangkat tulis belum diuji.

### 8. Branch & commit message

- Branch: `codex/be-15-permissions-alarm-spike`
- Commit message: `feat(backend): permissions alarm spike`

---

## BE-16 — Bangun receiver, notifikasi, dan Intent Detail Job

### 1. Judul

Bangun receiver, notifikasi, dan Intent Detail Job. **Penanggung jawab: B.**

### 2. Subbab detail

Prasyarat: BE-15 selesai dan digabungkan. Acuan: keputusan dan kontrak §1–4 dokumen ini serta fitur terkait pada PRD/brief.

Receiver membaca job terbaru di Room dengan eksekusi singkat/asinkron yang diselesaikan dengan benar. Periksa job masih ada dan trigger masih cocok dengan jadwal terkini agar alarm lama akibat edit tidak memunculkan notifikasi salah. Channel pengingat_job, importance HIGH. PendingIntent eksplisit membuka MainActivity membawa jobId; tangani cold start dan onNewIntent tanpa navigasi ganda. ID tidak ada menampilkan pesan lalu Beranda.

### 3. Apa yang dilakukan dan supaya apa

Mengubah alarm menjadi notifikasi yang membuka job yang benar dengan data terbaru. Task diterima setelah perilaku tersebut dibuktikan oleh testing steps; bukan hanya file berhasil dibuat.

### 4. Prompt AI

> Kerjakan BE-16: bangun receiver, notifikasi, dan intent detail job, mengikuti instruksi umum §5. Prasyarat BE-15 harus sudah selesai. Implementasikan seluruh detail task ini, pertahankan kontrak hasil tahap sebelumnya dan jalankan testing steps. Jangan mengerjakan task berikutnya atau mengklaim pengujian yang belum dijalankan.

### 5. File yang dibuat dan bagaimana

- `K/reminder/ReminderReceiver.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `K/reminder/JobNotificationFactory.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `K/platform/NotificationRouteHandler.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `A/reminder/NotificationNavigationTest.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.

### 6. File yang diubah dan bagaimana

- `K/MainActivity.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/ui/navigation/KonteninNavHost.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `app/src/main/AndroidManifest.xml` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `R/values/strings.xml` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.

### 7. Testing steps

1. Alarm membaca nama/alamat terbaru; job dihapus tidak menghasilkan notifikasi.
2. Ketuk notifikasi saat aplikasi mati dan saat terbuka; Detail benar tanpa duplikasi back stack.
3. Hapus job setelah notifikasi tampil, lalu ketuk; Job tidak ditemukan dan kembali aman.

### 8. Branch & commit message

- Branch: `codex/be-16-notifications`
- Commit message: `feat(backend): notifications`

---

## BE-17 — Pulihkan jadwal setelah mutasi, reboot, dan update

### 1. Judul

Pulihkan jadwal setelah mutasi, reboot, dan update. **Penanggung jawab: B.**

### 2. Subbab detail

Prasyarat: BE-16 selesai dan digabungkan. Acuan: keputusan dan kontrak §1–4 dokumen ini serta fitur terkait pada PRD/brief.

Implementasikan coordinator mutasi agar schedule/cancel dilakukan tepat satu tempat setelah commit database. Tambah/duplikat menjadwalkan, edit membatalkan lama lalu menjadwalkan baru, hapus membatalkan alarm dan notifikasi terkait. rescheduleAll idempotent saat startup, BOOT_COMPLETED, MY_PACKAGE_REPLACED, perubahan waktu/zona, dan setelah izin berubah. Serialisasi operasi yang dapat saling bertabrakan. Pisahkan sukses data dari gagal pengingat; sediakan retry pemulihan tanpa mengulangi insert.

ReminderRecovery dan JobMutationCoordinator sudah dibuat A pada BE-07. Task B hanya memasang receiver sistem, hook lifecycle, dan pemanggilan coordinator pada ViewModel; jangan menyalin ulang mesin atau menjadwalkan alarm dua kali.

### 3. Apa yang dilakukan dan supaya apa

Menjaga konsistensi database dan layanan sistem termasuk setelah proses aplikasi terhenti. Task diterima setelah perilaku tersebut dibuktikan oleh testing steps; bukan hanya file berhasil dibuat.

### 4. Prompt AI

> Kerjakan BE-17: pulihkan jadwal setelah mutasi, reboot, dan update, mengikuti instruksi umum §5. Prasyarat BE-16 harus sudah selesai. Implementasikan seluruh detail task ini, pertahankan kontrak hasil tahap sebelumnya dan jalankan testing steps. Jangan mengerjakan task berikutnya atau mengklaim pengujian yang belum dijalankan.

### 5. File yang dibuat dan bagaimana

- `K/reminder/RescheduleReceiver.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `K/domain/JobMutationCoordinator.kt` sudah ada dari BE-07; gunakan sebagai dependensi, bukan file baru.
- `A/reminder/ReminderRecoveryTest.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.

### 6. File yang diubah dan bagaimana

- `K/reminder/ReminderScheduler.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/AppContainer.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/presentation/jobform/JobFormViewModel.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/presentation/jobdetail/JobDetailViewModel.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `app/src/main/AndroidManifest.xml` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.

### 7. Testing steps

1. Edit/hapus job; alarm lama tidak berbunyi. Simpan sukses tetapi scheduler gagal; job hanya satu dan warning terlihat.
2. Reboot/update aplikasi dan buka kembali; jadwal masa depan dipulihkan tanpa duplikasi.
3. Uji pemulihan setelah penghentian proses; bedakan force-stop yang membatasi eksekusi Android dari proses mati biasa.

### 8. Branch & commit message

- Branch: `codex/be-17-alarm-recovery`
- Commit message: `feat(backend): alarm recovery`

---

## BE-18 — Integrasikan ekspor dan impor melalui SAF

### 1. Judul

Integrasikan ekspor dan impor melalui SAF. **Penanggung jawab: B.**

### 2. Subbab detail

Prasyarat: BE-17 selesai dan digabungkan. Acuan: keputusan dan kontrak §1–4 dokumen ini serta fitur terkait pada PRD/brief.

Gunakan CreateDocument melalui host Activity Result dan ContentResolver, nama kontenin-backup-YYYYMMDD.json. Ambil snapshot konsisten dari Room; tulis UTF-8 ke content URI dengan stream yang selalu ditutup. Jangan meminta MANAGE_EXTERNAL_STORAGE. Kesalahan write dan pembatalan tidak dilaporkan sukses; file parsial dibersihkan sebisanya tanpa menghapus file lain. UI menampilkan nama/lokasi yang tersedia dari provider, bukan mengarang absolute path.

Selain ekspor, sambungkan OpenDocument ke BackupEngine BE-09: content URI dibaca lewat ContentResolver, validasi snapshot, dialog jumlah job dan Ganti Data/Batal, kemudian commit token yang sama. Tangani token hilang setelah process death dengan validasi/konfirmasi ulang. UI harus membedakan rollback data dari sukses impor dengan warning pemulihan alarm. Seluruh transaksi dan serializer tetap milik mesin A; B mengerjakan picker, URI, state UI dan penanganan hasil.

### 3. Apa yang dilakukan dan supaya apa

Memberikan file cadangan yang benar-benar dapat disimpan dan dipindahkan pengguna. Task diterima setelah perilaku tersebut dibuktikan oleh testing steps; bukan hanya file berhasil dibuat.

### 4. Prompt AI

> Kerjakan BE-18: integrasikan ekspor dan impor melalui saf, mengikuti instruksi umum §5. Prasyarat BE-17 harus sudah selesai. Implementasikan seluruh detail task ini, pertahankan kontrak hasil tahap sebelumnya dan jalankan testing steps. Jangan mengerjakan task berikutnya atau mengklaim pengujian yang belum dijalankan.

### 5. File yang dibuat dan bagaimana

- `K/backup/AndroidBackupGateway.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `K/platform/BackupDocumentCoordinator.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `A/backup/BackupExportTest.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.

### 6. File yang diubah dan bagaimana

- `K/presentation/settings/BackupController.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/ui/screens/settings/SettingsScreen.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/AppContainer.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `R/values/strings.xml` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.

### 7. Testing steps

1. Pilih tujuan melalui CreateDocument, ekspor dan baca file asli; seluruh field sesuai snapshot Room. Batal/write gagal tidak dilaporkan sukses.
2. OpenDocument → validasi → konfirmasi → impor mengembalikan data dan pengingat; batal mempertahankan data lama.
3. Uji file rusak, token hilang setelah process death, kegagalan transaksi dan warning scheduler; UI sesuai hasil mesin A.
4. Round-trip ekspor → hapus → impor melalui picker sistem membuktikan alur nyata, bukan hanya stream test A.

### 8. Branch & commit message

- Branch: `codex/be-18-saf-export`
- Commit message: `feat(backend): saf export`

---

## BE-19 — Verifikasi alur aplikasi dan perangkat Android

### 1. Judul

Verifikasi alur aplikasi dan perangkat Android. **Penanggung jawab: B.**

### 2. Subbab detail

Prasyarat: BE-18 selesai dan digabungkan. Acuan: keputusan dan kontrak §1–4 dokumen ini serta fitur terkait pada PRD/brief.

Jalankan perjalanan pengguna terpadu dengan adapter produksi: katalog HTTP → pilih acara → simpan Room → bentrok → edit → pembayaran → rekap → Maps → notifikasi → ekspor/impor. Uji offline, izin ditolak, boot/update, rotasi dan process death. Target toleransi pengingat ≤5 menit mengikuti OQ-11; fallback inexact tidak menjamin target sehingga hasil harus dicatat jujur. Uji minimum API 26 serta perangkat/API yang mencakup izin Android 12 dan 13+; API aktual dicatat.

### 3. Apa yang dilakukan dan supaya apa

Menunjukkan empat materi wajib bekerja dalam aplikasi dan menjaga pengalaman frontend. Task diterima setelah perilaku tersebut dibuktikan oleh testing steps; bukan hanya file berhasil dibuat.

### 4. Prompt AI

> Kerjakan BE-19: verifikasi alur aplikasi dan perangkat android, mengikuti instruksi umum §5. Prasyarat BE-18 harus sudah selesai. Implementasikan seluruh detail task ini, pertahankan kontrak hasil tahap sebelumnya dan jalankan testing steps. Jangan mengerjakan task berikutnya atau mengklaim pengujian yang belum dijalankan.

### 5. File yang dibuat dan bagaimana

- `A/BackendJourneyTest.kt` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `docs/backend-device-test-report.md` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `docs/backend-qa-checklist.md` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.

### 6. File yang diubah dan bagaimana

- `File integrasi yang gagal` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `K/ui/debug/DemoControls.kt` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `R/values/strings.xml` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.

### 7. Testing steps

1. Jalankan :app:connectedDebugAndroidTest bila perangkat tersedia; tulis blocker bila tidak.
2. Di Poco X3 GT bila tersedia, ukur alarm layar mati/Doze/reboot; tulis versi OS dan selisih waktu aktual.
3. Cek light/dark, font 200%, TalkBack, Back Fragment dan draft form; pastikan produksi tidak diam-diam memakai DemoGateway.

### 8. Branch & commit message

- Branch: `codex/be-19-device-verification`
- Commit message: `test(backend): device verification`

---

## BE-20 — Finalisasi dokumentasi dan serah terima dua orang

### 1. Judul

Finalisasi dokumentasi dan serah terima dua orang. **Penanggung jawab: B.**

### 2. Subbab detail

Prasyarat: BE-19 selesai dan digabungkan. Acuan: keputusan dan kontrak §1–4 dokumen ini serta fitur terkait pada PRD/brief.

Tulis cara menjalankan Android dan server, konfigurasi jaringan demo, ERD jobs, diagram alur Fragment/Intent, daftar endpoint, struktur gateway, alur backup dan alarm, serta kontribusi A/B. Rekonsiliasi README dengan scope offline-plus-katalog; dokumen sumber lama diberi rujukan perubahan jika diperbarui nanti. Pisahkan hasil aktual dari rencana dan blocker. Tidak menyatakan siap produksi/Play Store hanya karena build berhasil.

### 3. Apa yang dilakukan dan supaya apa

Menyediakan bahan demonstrasi dan bukti penerimaan yang dapat diperiksa dosen maupun anggota tim. Task diterima setelah perilaku tersebut dibuktikan oleh testing steps; bukan hanya file berhasil dibuat.

### 4. Prompt AI

> Kerjakan BE-20: finalisasi dokumentasi dan serah terima dua orang, mengikuti instruksi umum §5. Prasyarat BE-19 harus sudah selesai. Implementasikan seluruh detail task ini, pertahankan kontrak hasil tahap sebelumnya dan jalankan testing steps. Jangan mengerjakan task berikutnya atau mengklaim pengujian yang belum dijalankan.

### 5. File yang dibuat dan bagaimana

- `docs/backend-handoff.md` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `docs/backend-acceptance.md` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.
- `docs/backend-demo-guide.md` — bagian implementasi/dokumentasi sesuai detail task; gunakan file existing bila setara.

### 6. File yang diubah dan bagaimana

- `README.md` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `docs/backend-decisions.md` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `docs/backend-contracts.md` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.
- `laporan hasil uji BE-10/19` — sambungkan kontrak/perilaku task ini, tanpa menimpa pekerjaan anggota lain.

### 7. Testing steps

1. Anggota lain mengikuti README dari checkout bersih, menyalakan server dan menjalankan demo.
2. Cocokkan checklist §7 dengan bukti; yang belum diuji tetap terbuka.
3. A menjelaskan aliran data/API/backup, B menjelaskan Intent/Fragment/alarm; keduanya dapat menjalankan aplikasi lengkap.

### 8. Branch & commit message

- Branch: `codex/be-20-backend-handoff`
- Commit message: `docs(backend): backend handoff`

---

## 6. Skenario demo pembagian dua orang

**Demo Backend A:** tambah job → tutup/buka proses → data Room tetap ada → ubah pembayaran → rekap berubah → ekspor/hapus/impor → seluruh data kembali. Tunjukkan database melalui Database Inspector, mesin backup beserta rollback, mesin alarm/recovery melalui test, dan server melalui request HTTP. Setelah tahap B selesai, alur picker/notifikasi dapat didemokan bersama. Ubah katalog di server, restart server, dan buktikan Android menerima data baru.

**Demo Backend B:** buka katalog dari Form lewat Intent eksplisit → pindah ListFragment ke DetailFragment → pilih acara dan kembali → buka Maps melalui Intent implisit → izinkan/tolak notifikasi → jadwalkan uji pengingat → tekan notifikasi untuk membuka Detail Job. Tunjukkan perilaku saat offline dan setelah rotasi/Back.

**Demo bersama:** jalankan alur penuh pada satu build dengan data fiktif; jelaskan bahwa server hanya menyuplai katalog, sedangkan data pelanggan dan transaksi pembayaran tetap lokal.

## 7. Gerbang selesai backend dan integrasi

- [ ] **Database Android:** Entity/DAO/Room nyata; CRUD dan pembayaran bertahan setelah proses dibuka ulang; skema diekspor; tidak ada destructive migration.
- [ ] **Intent Android:** eksplisit ke Activity katalog dan Detail via notifikasi; implisit Maps/pengaturan; SAF ekspor/impor; hasil/batal/error tertangani.
- [ ] **Fragment Android:** dua Fragment katalog benar-benar aktif pada Activity; lifecycle, argumen, back stack, rotasi dan pemulihan state diuji.
- [ ] **Web service Android:** server milik tim berjalan; GET daftar/detail dipanggil melalui HTTP oleh Android; perubahan data server tampil tanpa rebuild APK; failure tidak disamarkan fixture.
- [ ] Form, duplikat, bentrok nonblokir, pembayaran, autocomplete lokal, rekap dan piutang mengikuti PRD serta hasil frontend.
- [ ] Semua fitur utama tetap bekerja tanpa internet; katalog menampilkan error yang jelas dan input manual tetap tersedia.
- [ ] Empat jenis alarm, permission denial, tap notifikasi, reboot/update dan reschedule telah diuji; hasil reliabilitas/perangkat tercatat.
- [ ] Ekspor/impor nyata lulus round-trip, konfirmasi, invalid file, rollback, dan gagal pemulihan alarm setelah commit.
- [ ] Tidak ada data demo otomatis di penyimpanan produksi, tidak ada ketergantungan DemoGateway tersembunyi, tidak ada data pelanggan dikirim ke API katalog.
- [ ] Build, lint, unit test, server test, serta instrumentasi/perangkat mempunyai bukti hasil; blocker penerimaan ditutup.
- [ ] Dokumentasi, kontribusi A/B, konfigurasi server dan checklist demo dapat diikuti anggota lain.
- [ ] Skema dinyatakan final sebelum data asli dimasukkan; pekerjaan belum diuji tidak ditandai lulus.

**Bukan hasil dokumen ini:** kode backend, server yang sudah berjalan, APK baru, atau test aplikasi yang telah lulus. Dokumen ini menyiapkan tugas dan kriteria penerimaan untuk implementasi berikutnya. Tidak ada tenggat pasti atau jaminan penilaian dosen yang diasumsikan.
