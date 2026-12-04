# BE-09 — Mesin ekspor dan impor atomik

Tanggal verifikasi: 5 Desember 2026 (Asia/Jakarta).
Prasyarat BE-08: commit `04d1113` ada pada ancestry branch aktif dan `main` lokal.
Status remote tidak diverifikasi. Tidak membuat commit/merge atau mengerjakan BE-10/18.

## Implementasi aktual

- `backup/BackupEngine.kt`, `ValidatedBackupStore.kt`, `BackupMapping.kt`: stream,
  snapshot validasi, token sekali pakai, commit atomik, rollback/recovery dan retry.
- `data/local/JobDao.kt`, `data/RoomJobGateway.kt`: gate bersama semua mutasi gateway,
  transaksi Room replace-all existing, alokasi aman setelah ID tinggi/Long.MAX_VALUE.
- `contract/BackupEngine.kt`, `contract/BackupGateway.kt`: retry pengingat dan flag
  kegagalan pemulihan pada Error tanpa mengubah arti hasil Success.
- `AppContainer.kt`, `demo/DemoAppFactory.kt`: mesin stream memakai Room dan mesin
  scheduler BE-07; port alarm dapat diinjeksi. Default sementara memberi warning
  bila schedule belum tersedia, bukan sukses palsu.
- `data/RoomBackupGateway.kt`: adapter URI sementara tidak lagi mengklaim menulis
  file atau mengimpor fixture ke database produksi. SAF/dialog produksi tetap BE-18.
- `reminder/ReminderSchedulerImpl.kt`: kegagalan cancel diteruskan, termasuk stale
  alarm cleanup. `UnavailableAlarmPort.kt`: batas integrasi perangkat yang eksplisit.
- Test Android baru: `backup/BackupImportTransactionTest.kt`,
  `BackupRoundTripTest.kt`, dan fixture bersama `BackupTestFixture.kt`.
- `reminder/AlarmAdapterTest.kt`: perbaikan sintaks matcher dan nama metode tanpa
  spasi untuk menghilangkan blocker compile/D8 existing; assertion tidak dilonggarkan.

## Perintah aktual dan hasil

Percobaan awal unit test + assemble instrumentasi terhalang sintaks
`instanceOf<...::class.java>` pada test BE-07. Setelah diperbaiki, percobaan
instrumentasi terhalang nama coroutine test dengan spasi (DEX target lama).
Keduanya diperbaiki sebelum pengulangan pengujian.

Emulator yang dipakai: `pixel_6_api_34`, Android 14/API 34, x86_64, headless,
read-only AVD. Room nyata; port alarm fake terinjeksi dan logika BE-07 nyata.

```sh
./gradlew :app:testDebugUnitTest :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.package=com.example.kontenin.backup \
  --offline --max-workers=1 --console=plain
```

Hasil akhir: **BUILD SUCCESSFUL**, 199 unit test dan 12 test instrumentasi BE-09,
0 failure, 0 error, 0 skipped (dihitung dari XML hasil Gradle). `git diff --check`
lulus. Tidak ada perubahan skema database. Build masih mengeluarkan warning
konfigurasi AGP eksperimental/JDK 25 dan deprecation Unsafe dari toolchain.

Hasil XML: `app/build/test-results/testDebugUnitTest/` dan
`app/build/outputs/androidTest-results/connected/debug/`.


## Bukti perilaku yang diuji

- Ekspor ke file sementara → hapus → validasi/impor: semua field/ID/timestamp
  identik, empat jadwal masa depan kembali dengan waktu dan identitas yang sama.
- File invalid, discard konfirmasi, token hilang di engine baru: data/alarm tetap.
- Trigger SQLite menggagalkan insert kedua setelah DELETE dan satu insert sukses:
  rollback seluruh data, alarm lama dipulihkan, token gagal tidak dapat dipakai ulang.
- Scheduler mengembalikan failure ataupun melempar exception setelah commit:
  Success dengan warning, data impor tetap; retry tidak mengulang impor dan tidak
  menimpa pembayaran yang diubah setelah commit.
- Kegagalan cancel membatalkan impor; kegagalan recovery sesudah rollback dilaporkan
  dan retry kemudian menjadwalkan database lama.
- Mutasi pembayaran bersamaan menunggu gate selama import/recovery berlangsung.
- Mengubah byte sumber setelah validasi tidak mengubah snapshot yang diimpor.
- Host coroutine dibatalkan saat commit: data dan jadwal tetap diselesaikan.
- ID 9.000.000.000 serta Long.MAX_VALUE dipertahankan; insert berikutnya bebas
  collision, termasuk setelah replace-all kosong dengan sequence yang sudah maksimum.
- OutputStream gagal tulis tidak menghasilkan Written dan tidak ditutup mesin.

Belum diuji: SAF/content URI, dialog produksi, notifikasi fisik, reboot/process-death
perangkat dan reliabilitas alarm OS. Itu bukan klaim hasil test dengan fake alarm port.
Tidak menjalankan seluruh suite UI Android atau lint dalam task ini.
