# Pengujian BE-01–BE-10 di handphone USB

Tanggal: 5 Desember 2026, Asia/Jakarta. Perangkat: POCO X3 GT (21061110AG),
Android 13/API 33, build TP1A.220624.014. Target ADB dipilih secara eksplisit;
emulator yang juga tersambung tidak dipakai untuk hasil ini.

## Hasil aktual

- Server Express: 7 test lulus, 0 gagal (`npm test`, direktori `server`).
- JVM: 205 test, 0 gagal/error/skip. Termasuk klien Kotlin ke proses Express nyata.
- Build APK debug dan APK instrumentasi: berhasil.
- Lint debug: berhasil, 0 error, **79 warning dan 1 hint**; bukan lint bersih.
- Instrumentasi di handphone: **56 test lulus, 0 gagal/skip**, 123,415 detik.
- Cold start setelah force-stop: berhasil; APK debug hasil build terpasang.
- Skema Room v1 tidak berubah: SHA-256
  `c775f8b204a557efee9bf9e0382dfd719c8618c3aa7b4ed4486e2b733ff6b9dc`.

Bukti mentah: [build](test-evidence/2026-12-05-usb/build.log),
[lint](test-evidence/2026-12-05-usb/lint.log),
[instrumentasi](test-evidence/2026-12-05-usb/instrumentation.log).
Laporan JVM lokal: `app/build/reports/tests/testDebugUnitTest/index.html`.
Laporan lint lokal: `app/build/reports/lint-results-debug.html`.

## Cakupan per task

- BE-01: kontrak dikompilasi; test frontend demo kembali berjalan.
  ApplicationScopeTest membuktikan graph/Room/HTTP bersama bertahan setelah
  Activity recreation; Application tidak menyimpan Activity.
- BE-02: JobDaoTest membuktikan semua field bertahan setelah database ditutup
  dan dibuka, observer/payment/delete/query tanggal, serta rollback replace-all.
- BE-03: RoomJobGatewayTest menguji CRUD, persistensi, duplikasi, timestamp,
  validasi, not-found, dan simpan ganda. RoomFrontendIntegrationTest membuktikan
  job Room tampil pada layar frontend. Close/reopen database diuji otomatis;
  perjalanan tambah/edit lewat UI lalu process death belum diuji lengkap.
- BE-04: unit test aturan konflik/rekap/validator dan test Room pembayaran,
  konflik lintas hari/excludeId, serta rekap teramati lulus. Test integrasi baru
  mengubah pembayaran lewat dialog frontend dan memeriksa nilai pada DAO Room.
- BE-05: test server membuktikan health/list/detail, 404/500, validasi sumber,
  dan perubahan katalog setelah restart.
- BE-06: unit HTTP menguji respons/error/timeout/cancel. Di handphone,
  CatalogDeviceIntegrationTest memakai gateway Application dan menerima
  daftar, seluruh detail, serta 404 dari Express laptop melalui ADB reverse.
  CatalogOfflineTest membuktikan kegagalan katalog tidak menghalangi CRUD Room.
- BE-07: unit kalkulator/identitas/scheduler/recovery/coordinator lulus.
  Enam AlarmAdapterTest berjalan pada OS handphone untuk schedule/cancel,
  identitas, inexact, dan capability. Ini bukan bukti delivery notifikasi;
  exact request dapat fallback inexact karena izin OS.
- BE-08: unit serializer/validator menguji round-trip field, input invalid,
  versi/ID/tipe/uang dan batas ukuran/jumlah.
- BE-09: instrumentasi stream backup, 1.000 job, rollback SQL parsial,
  token sekali pakai, concurrency, serta kegagalan scheduler setelah commit lulus.
  Picker SAF tidak termasuk bukti ini.
- BE-10: build, lint, JVM, server, dan instrumentasi fondasi dijalankan;
  klien-ke-server nyata terbukti pada JVM dan handphone. Handoff tetap berlaku.

## Perbaikan selama pengujian

1. DemoAppFactory sebelumnya melempar `Database required for production gateway`
   untuk pemanggilan demo normal tanpa database, memutus test/preview frontend.
   Sekarang keberadaan database memilih graph Room; Application selalu memasok
   database. Pemanggilan demo eksplisit tanpa database memakai DemoJobGateway.
   Coordinator demo juga memakai gateway yang sama, bukan gateway dummy tanpa data.
2. AlarmAdapterTest sebelumnya mengasumsikan notifikasi selalu diizinkan.
   Assertion sekarang mengikuti permission aktual Android 13; alarm uji dibersihkan
   sesudah setiap test. Tidak memberikan izin notifikasi otomatis pada perangkat.
3. Ditambahkan CatalogDeviceIntegrationTest (opt-in server nyata) dan
   RoomFrontendIntegrationTest (Compose + Room terisolasi). ApplicationScopeTest
   juga memeriksa adapter Room/HTTP aktual.

## Reproduksi

Jalankan `npm start` di `server/`. Ganti `SERIAL` dengan perangkat dari `adb devices -l`.

```bash
adb -s SERIAL reverse tcp:3000 tcp:3000
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest \
  -PcatalogDebugBaseUrl=http://127.0.0.1:3000/ \
  '-Dorg.gradle.jvmargs=-Xmx1024m -XX:MaxMetaspaceSize=512m -XX:ReservedCodeCacheSize=128m -XX:+UseSerialGC -Dfile.encoding=UTF-8' \
  --offline --max-workers=1 --console=plain
./gradlew :app:lintDebug -PcatalogDebugBaseUrl=http://127.0.0.1:3000/ \
  '-Dorg.gradle.jvmargs=-Xmx1024m -XX:MaxMetaspaceSize=512m -XX:ReservedCodeCacheSize=128m -XX:+UseSerialGC -Dfile.encoding=UTF-8' \
  --offline --max-workers=1 --console=plain
adb -s SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
adb -s SERIAL install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s SERIAL shell am instrument -w -r -e liveCatalog true \
  com.example.kontenin.test/androidx.test.runner.AndroidJUnitRunner
```

Build gabungan pertama dihentikan saat lint karena RAM/swap laptop penuh;
build dan lint ulang dengan batas memori di atas berhasil. Tidak mengubah
konfigurasi memori proyek secara permanen.

MIUI mencatat `Permission Denied Activity`/`Abort background activity starts`
ketika runner membuka Activity dari latar belakang. Pada pengujian ini Activity
uji dibuka melalui ADB dengan intent yang sama saat penolakan tersebut muncul:

```bash
adb -s SERIAL shell am start -a android.intent.action.MAIN \
  -c android.intent.category.LAUNCHER -f 0x10008000 \
  -n com.example.kontenin/.MainActivity
# Untuk test Compose, ganti komponen dengan:
# com.example.kontenin/androidx.activity.ComponentActivity
```

Bantuan peluncuran foreground ini dicatat sebagai kondisi pengujian, bukan
perubahan permission/keamanan perangkat. Semua assertion tetap dijalankan runner.
Test menggunakan database terpisah/in-memory; tidak menjalankan clear-data atau
uninstall aplikasi pengguna. Server port 3000 dan mapping reverse dibiarkan aktif
untuk penggunaan USB berikutnya; mapping dapat hilang setelah USB/reboot.

## Batas integrasi frontend

**Belum seluruh aplikasi terhubung ke adapter produksi.** Yang terbukti adalah
frontend ↔ Room untuk daftar/detail/pembayaran, persistence/aturan bisnis,
dan klien HTTP Android ↔ server laptop. Test UI backup lama tetap simulasi demo.

Layar katalog/Activity/Fragment dan hasil pilihan ke Form belum dibuat (BE-12–14).
ReminderGateway dan ExternalActionGateway aplikasi masih demo; alarm port default
masih UnavailableAlarmPort. Receiver/notifikasi/izin/recovery lifecycle produksi
menunggu BE-15–17. RoomBackupGateway masih memberi pesan belum tersedia untuk
picker/URI; SAF produksi menunggu BE-18. Intent Maps/Settings menunggu BE-11.
Jangan menganggap lulusnya fondasi sebagai penerimaan BE-11–20 atau notifikasi,
reboot/Doze, SAF, dan perjalanan UI end-to-end lengkap. API 26/31 belum diuji di sini.
