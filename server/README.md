# Server katalog Kontenin

Server Express ini menyediakan katalog jenis acara yang bersifat baca saja. Server
tidak memiliki endpoint untuk menerima job, data pelanggan, atau perubahan katalog
melalui HTTP. Sumber katalog dikelola tim di `data/event-types.json`.

## Menjalankan

Gunakan Node.js 20 atau lebih baru. Dari direktori `server/`:

```bash
npm ci
npm start
```

Server mendengarkan di `0.0.0.0:3000` secara default agar dapat dijangkau dari
perangkat lain di jaringan. Port dapat diubah melalui `PORT`, misalnya:

```bash
PORT=8080 npm start
```

Untuk memeriksa ketiga endpoint dari komputer yang menjalankan server:

```bash
curl http://localhost:3000/api/v1/health
curl http://localhost:3000/api/v1/event-types
curl http://localhost:3000/api/v1/event-types/akad
```

## Android emulator dan perangkat fisik

- Android Studio Emulator: gunakan host `10.0.2.2` untuk mencapai komputer host,
  misalnya `http://10.0.2.2:3000/api/v1/event-types`.
- Perangkat fisik: hubungkan komputer dan perangkat ke jaringan yang sama, lalu
  gunakan alamat IPv4 LAN komputer, misalnya
  `http://192.168.1.20:3000/api/v1/event-types`. Alamat contoh harus diganti dengan
  alamat aktual (`ip addr` di Linux atau `ipconfig` di Windows). Izinkan koneksi
  masuk pada firewall untuk port yang dipilih.
- `localhost` pada Android menunjuk perangkat/emulator itu sendiri, bukan komputer.

HTTP di atas untuk demo jaringan lokal. Konfigurasi aplikasi Android harus menunjuk
host yang sesuai per build; deployment rilis harus menggunakan HTTPS.

## API dan data katalog

- `GET /api/v1/health` → `200 {"status":"ok"}`
- `GET /api/v1/event-types` → `200 {"data":[...]}`
- `GET /api/v1/event-types/:id` → `200 {"data":{...}}` atau `404`:
  `{"error":{"code":"NOT_FOUND","message":"Acara tidak ditemukan"}}`
- Kegagalan internal → `500` dengan envelope JSON `INTERNAL_ERROR` tanpa stack trace.

Saat startup, server membaca dan memvalidasi `data/event-types.json`. Tiap item
memerlukan ID unik, nama 1–50 karakter, dan deskripsi teks maksimal 500 karakter.
Jika file rusak atau tidak valid, server berhenti dengan pesan operasional. Untuk
memuat perubahan data, edit file lalu restart server. `EVENT_TYPES_FILE` dapat
menunjuk file katalog lain; ini juga memudahkan verifikasi konfigurasi.

## Test

```bash
npm test
```

Suite menggunakan HTTP request lokal untuk memeriksa status, body, content type,
validasi startup, error internal dan perubahan katalog setelah restart.

## Gerbang fondasi BE-10

Setelah `npm ci`, dari root repository jalankan:

```bash
./gradlew :app:testDebugUnitTest --tests 'com.example.kontenin.data.CatalogServerIntegrationTest'
```

Test JVM ini menjalankan `src/server.js` melalui `startServer({port: 0})`, membaca
port dinamis, lalu memakai `HttpCatalogGateway` produksi untuk daftar, seluruh
detail dan 404. Test menutup proses server dan koneksi setelah selesai. Node wajib
tersedia di PATH; kegagalan startup membuat test gagal, bukan skip. Ini bukti klien
Kotlin menerima respons Express nyata tanpa Fragment; jangkauan jaringan Android
fisik tetap diuji pada BE-14/19. Server tetap dapat dijalankan manual pada port 3000.

Lihat [handoff A ke B](../docs/backend-foundation-handoff.md) dan
[hasil verifikasi fondasi](../docs/backend-data-test-report.md).

## Perangkat fisik melalui USB (ADB reverse)

Tidak perlu satu jaringan Wi-Fi. Aktifkan USB debugging, pastikan perangkat
berstatus `device` pada `adb devices -l`, lalu dari root proyek:

```bash
adb -s SERIAL_HANDPHONE reverse tcp:3000 tcp:3000
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest \
  -PcatalogDebugBaseUrl=http://127.0.0.1:3000/
adb -s SERIAL_HANDPHONE install -r app/build/outputs/apk/debug/app-debug.apk
adb -s SERIAL_HANDPHONE install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s SERIAL_HANDPHONE shell am instrument -w -r \
  -e liveCatalog true \
  -e class com.example.kontenin.data.CatalogDeviceIntegrationTest \
  com.example.kontenin.test/androidx.test.runner.AndroidJUnitRunner
```

Ganti `SERIAL_HANDPHONE` dengan serial dari ADB. Jalankan `npm start` di
`server/` pada terminal terpisah sebelum test. Test opt-in ini menggunakan
`CatalogGateway` milik Application untuk daftar, seluruh detail, dan HTTP 404;
tanpa server, test gagal. Tanpa argumen `liveCatalog=true`, test ini dilewati
agar suite biasa tetap dapat berjalan offline. Mapping USB perlu dipasang ulang
setelah koneksi/perangkat direset. URL localhost di sini menjangkau laptop karena
ada ADB reverse. Layar katalog masih merupakan integrasi BE-12–BE-14.
