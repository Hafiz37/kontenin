# BE-17 — Pemulihan jadwal

Tanggal verifikasi: 7 Desember 2026 (Asia/Jakarta).

## Perilaku implementasi

- Form tambah, duplikat, edit, pembayaran, pelunasan, dan hapus memakai `JobMutationCoordinator` setelah commit data. Edit membatalkan empat identitas lama sebelum menjadwalkan penggantinya.
- Coordinator memakai satu Mutex untuk mutasi, recovery, dan pemeriksaan/pengiriman notifikasi. Recovery tidak melakukan insert. Kegagalan pengingat ditampilkan sebagai peringatan global dengan aksi **Pulihkan**, termasuk setelah form/detail ditutup.
- Recovery dipanggil saat foreground, `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`, dan pemberian izin exact alarm. Receiver memakai `goAsync`, batas waktu delapan detik, dan selalu menyelesaikan pending result. Foreground berikutnya mencoba kembali pemulihan yang belum selesai.
- Identitas alarm disimpan sebelum memanggil AlarmManager. Pemulihan dapat membatalkan alarm orphan setelah proses mati di antara commit penghapusan dan pembatalan alarm.
- Alarm baru memakai receiver eksplisit dan identitas stabil. Identitas lama yang masih memakai intent implisit dibersihkan ketika key dijadwalkan/dibatalkan.
- Penghapusan membatalkan alarm dan notifikasi dengan pasangan tag/ID yang sama dengan saat pengiriman. Tidak perlu meminta pengguna menutup notifikasi secara manual.
- Receiver mencocokkan timestamp alarm dengan jadwal job terkini; alarm yang sudah jatuh tempo tetap dapat dikirim sebelum acara mulai, sedangkan alarm usang akibat edit/hapus diabaikan. Tanggal notifikasi dikonversi dari epoch day.
- Waktu acara tetap **Asia/Jakarta** sesuai brief. Mengganti zona perangkat tidak menggeser acara menjadi zona lokal perangkat. Pengingat yang waktunya sudah lewat dilewati; jumlah alarm tidak selalu empat.
- Penolakan izin exact alarm memakai fallback inexact. Ini bukan simulasi kegagalan scheduler; pengujian gagal scheduler memakai fault injection terpisah.

## Perbaikan penghalang build

Dependensi `lifecycle-process`, pemakaian properti `ReminderSyncResult.skipped`, dan injeksi coordinator pada pemanggil/test dilengkapi. Error katalog yang menghalangi APK diperbaiki terbatas pada tipe state, factory ViewModel, pengumpulan StateFlow, dan import/referensi Compose.

## Pengujian

Hasil build dan perangkat akan dicatat di `docs/verification/be17/` setelah masing-masing perintah selesai. Jangan menganggap daftar berikut sudah lulus sebelum ada hasilnya:

- Seluruh unit test JVM serta kompilasi APK utama dan APK instrumentasi.
- Recovery idempotent, serialisasi mutasi/recovery, kegagalan setelah commit, retry tanpa insert ulang, perubahan jam/zona dengan clock terinjeksi.
- Room dan AlarmManager pada perangkat: ganti jadwal, hapus notifikasi, registry lintas instance, orphan setelah commit, UI warning dan tombol Pulihkan.
- Fixture sementara pada graph produksi untuk reboot, update APK, process death/force-stop, dan pengiriman alarm nyata.

## Perintah yang dapat diulang

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest --offline --console=plain --max-workers=1
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -e class com.example.kontenin.reminder.ReminderRecoveryDeviceTest,com.example.kontenin.reminder.ReminderWarningUiTest com.example.kontenin.test/androidx.test.runner.AndroidJUnitRunner
```

`RecoveryDeviceJourneyTest` tidak membuat fixture jika argumen `be17Phase` tidak diberikan. Fase `seed`, `verify`, `delivery`, dan `cleanup` digunakan secara eksplisit untuk pengujian lifecycle perangkat. Cleanup hanya menghapus job uji yang ID-nya disimpan; data pengguna tidak dihapus.

## Batas Android

Force-stop membatasi eksekusi sampai aplikasi dibuka kembali. Tidak ada klaim alarm tetap berjalan selama force-stop. Pembatasan baterai/autostart vendor tetap dapat memengaruhi pengiriman boot atau ketepatan alarm; hasil pada satu perangkat tidak menjamin perilaku seluruh vendor.

Referensi API: [AlarmManager](https://developer.android.com/reference/android/app/AlarmManager), [batas goAsync](https://developer.android.com/reference/android/content/BroadcastReceiver).
