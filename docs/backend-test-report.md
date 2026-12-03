# Audit frontend dan verifikasi BE-01

Tanggal: 3 Desember 2026, Asia/Jakarta. Basis frontend: `ad2ee0c`.

## Audit prasyarat

Pemeriksaan repository menemukan lima layar, validator dan suite frontend pada HEAD.
`frontend-acceptance.md`/`frontend-test-report.md` menyatakan frontend selesai, sementara
`frontend-handoff.md`/`IMPLEMENTATION_STATUS.md` masih memuat status parsial lama.
Tidak ditemukan commit terpisah bernama audit. Atas instruksi pengguna untuk memeriksa
langsung sampai selesai, audit dan perbaikan kontrak dilaksanakan dalam working tree
BE-01 ini. Tidak mengklaim sudah merge/commit atau ada persetujuan B.

Temuan yang ditangani:
- AppContainer dibuat ulang per Activity → Application-scoped lazy graph, manifest dan
  akses applicationContext bersama; tidak menyimpan Activity/launcher.
- Dependensi demo tersembunyi di container/presenter → constructor interface wajib,
  graph demo eksplisit di DemoAppFactory dan host demo terpisah.
- Scheduling tanggal/jam tanpa ID → menerima Job hasil simpan; edit/cancel diuji per ID.
- Request izin dari gateway → PermissionRequestHost milik UI; callback batal/ditolak
  tetap menyimpan, callback ulang tidak membuat job tambahan.
- Backup memakai path dan sumber dibaca ulang saat confirm → DocumentUri, token snapshot
  sekali pakai, discard pada batal, penolakan token palsu/replay dan sumber tidak dikenal.
- Batas mesin/host belum jelas → BackupEngine, BackupDocumentHost,
  ReminderScheduler/Recovery/AlarmPort/Delivery dan dokumentasi A/B.

## Perintah dan hasil

1. Percobaan awal `./gradlew :app:testDebugUnitTest :app:assembleDebug
   :app:assembleDebugAndroidTest :app:lintDebug --offline`:
   sandbox awal tidak dapat menulis lock cache Gradle; dijalankan ulang dengan akses
   cache yang diizinkan. Unit test saat itu UP-TO-DATE (bukan eksekusi test baru).
   Build APK selesai, lint mengalami kegagalan internal FIR pada KonteninNavHost.
   Karena source berubah selama iterasi, hasil ini tidak dipakai sebagai kelulusan final.
2. Build setelah perubahan/dependensi: `./gradlew :app:testDebugUnitTest
   :app:assembleDebug :app:assembleDebugAndroidTest --console=plain`:
   **BUILD SUCCESSFUL**, 72 tasks executed. 154 unit test, 0 failure/error/skipped.
3. Verifikasi final setelah pengujian callback izin ditambahkan:
   `./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest
   :app:lintDebug --offline --max-workers=2 --console=plain`.
   **BUILD SUCCESSFUL** (81 tasks: 18 executed, 63 up-to-date).
   155 unit test, 0 failure/error/skipped. APK debug dan APK androidTest berhasil;
   lint selesai tanpa error. Warning lint tercantum pada laporan HTML/XML Gradle.
   Kegagalan internal lint percobaan awal tidak terulang; tidak ada suppress lint ditambahkan.
4. `git diff --check`: lulus.
5. Pemeriksaan signature dan lifecycle: `rg` pada kontrak/call-site memastikan schedule
   menerima Job, confirmImport menerima ImportSnapshotToken, akses cadangan menerima
   DocumentUri; tidak ada `filePath`, `destinationPath` atau `File(uri.path)` di source.
   Path filesystem hanya muncul sebagai kasus penolakan di unit test. AppContainer
   tidak menyimpan Context/Activity. Manifest menunjuk KonteninApplication;
   MainActivity mengambil graph Application. Database nyata belum ada.
6. `adb devices`: awalnya tidak ada perangkat. AVD API 34 lokal ditemukan dan
   `emulator -accel-check` menyatakan KVM dapat digunakan. Percobaan instrumentasi pertama selesai: 12 test, 6 lulus dan 6 gagal.
   `ApplicationScopeTest.recreationUsesApplicationGraph` lulus di API 34.
   Dua test backup memakai judul dialog yang sudah tidak sesuai strings.xml,
   tiga test detail mengasumsikan kartu lazy list sudah terlihat tanpa scrolling,
   dan test draft menemukan tombol tutup belum meminta konfirmasi.
   Ekspektasi/scroll test diperbaiki dan form diberi konfirmasi buang draft
   (termasuk tombol back). Pengulangan suite dicatat di bawah.

## Bukti pengujian baru/terdampak

`BackendFoundationTest`: validasi tidak memutasi data; token palsu, discard dan replay
ditolak; kegagalan commit demo menjaga data lama; identitas dua job terisolasi,
edit mengganti jadwal ID sama dan cancel tidak menghapus job lain; URI content diterima,
filesystem path/file URI ditolak.

`JobFormReminderTest`: Job yang dikirim ke scheduler sama dengan hasil persistensi;
callback UI dibutuhkan sebelum simpan, izin cancelled tetap menyimpan sekali walaupun
callback diulang. Suite alur demo backup, form, pengaturan dan test frontend lain tetap
dijalankan.

`ApplicationScopeTest`: ActivityScenario menjalankan MainActivity, memeriksa graph
Application dan ContextThemeWrapper sama, recreate Activity lalu memeriksa identitas
graph/gateway tetap sama. Status runtime dicatat pada hasil instrumentasi.

## Batas klaim

Pengujian demo bukan bukti Room, server HTTP, alarm OS, notifikasi, permission dialog
OS, JSON serializer, rollback database atau SAF nyata. Itu task berikutnya. TalkBack,
font 200%, performa 1000 job di perangkat fisik dan Poco X3 GT tidak diuji dalam BE-01.
Tidak ada adapter produksi atau data asli yang ditambahkan. Hasil audit tidak
mengubah pengujian perangkat fisik yang belum dilakukan menjadi klaim lulus.

## Tindak lanjut audit emulator

Perbaikan frontend dibatasi pada temuan audit prasyarat, bukan task BE berikutnya:
konfirmasi buang draft menggunakan resource yang ada, label Buang ditambahkan ke
strings.xml, dan state penanda input disimpan di SavedStateHandle. Selama save/izin
berlangsung, navigasi tutup tidak membuang pending draft. Test UI menggulir konten
sebelum klik dan membedakan judul dialog dari tombol berlatar belakang.

Verifikasi ulang **lulus**:
- `./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest
  :app:lintDebug --offline --max-workers=1 --console=plain`: BUILD SUCCESSFUL,
  81 tasks (28 executed, 53 up-to-date), 155 unit test tanpa failure/error,
  kedua APK berhasil dan lint tanpa error (warning nonblokir masih tercatat).
- `./gradlew :app:connectedDebugAndroidTest --offline --max-workers=1 --console=plain`:
  BUILD SUCCESSFUL, **12 test, 0 failure/error/skipped**, emulator API 34.
  Lifecycle Application, backup, detail/pembayaran/hapus, validasi form, navigasi dan
  konfirmasi buang draft seluruhnya lulus setelah perbaikan.
- `git diff --check`: lulus setelah seluruh perubahan.

Laporan yang dihasilkan Gradle:
`app/build/reports/tests/testDebugUnitTest/index.html`,
`app/build/reports/androidTests/connected/debug/index.html`, dan
`app/build/reports/lint-results-debug.html`.

Kesimpulan: audit frontend untuk gerbang BE-01 dan testing steps BE-01 telah
terpenuhi pada working tree ini. Penggabungan Git belum dilakukan. Pengujian fisik
serta adapter backend nyata tetap di luar klaim hasil ini.
