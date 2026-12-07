
## Keputusan BE-11–BE-20 — Finalisasi Backend

Tanggal: 7 Desember 2026 (Asia/Jakarta). Pemilik: A & B.

### BE-11: Integration RoomBackupGateway
- `RoomBackupGateway` mengoperasikan `AndroidBackupGateway` dengan real `BackupEngine`.
- Mempertahankan gate mutasi `JobMutationCoordinator` selama proses impor/ekspor.

### BE-12 & BE-13: Catalog HTTP & Offline
- `HttpCatalogGateway` menggunakan Retrofit + OkHttp + kotlinx.serialization.
- Connect timeout 5s, read/write timeout 10s.
- Graceful fallback saat offline: UI menampilkan pesan error ramah tanpa menghentikan fungsionalitas lain.
- Input manual tetap berfungsi penuh tanpa katalog.

### BE-14: Catalog UI Integration
- Fragment katalog terpisah untuk daftar dan detail.
- Pilihan acara mengisi form job secara otomatis.

### BE-15: Alarm Manager Adapter (Platform)
- `AlarmManagerAdapter` menangani pendaftaran alarm `RTC_WAKEUP`.
- `exactAllowReason` memeriksa izin `SCHEDULE_EXACT_ALARM` (Android 12+).
- Fallback ke inexact scheduling (`setAndAllowWhileIdle`) saat izin ditolak.

### BE-16: Receivers & Notifications
- `ReminderReceiver` menerima broadcast `REMINDER_ALARM`.
- Validasi ganda sebelum notifikasi: job masih ada di Room AND trigger time masih relevan.
- Channel `pengingat_job` dengan `IMPORTANCE_HIGH`.
- `PendingIntent` eksplisit membuka `MainActivity` membawa `job_id`.
- `MainActivity` menangani cold start (`onCreate`) dan `onNewIntent` tanpa duplikasi navigasi.

### BE-17: Schedule Recovery
- `RescheduleReceiver` mendaftar untuk `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`.
- `KonteninApplication` memicu recovery saat app masuk foreground via `ProcessLifecycleOwner`.
- `JobMutationCoordinator` menyatukan mutasi Room dan kalkulasi ulang alarm secara atomik.
- Recovery idempoten: membandingkan database dengan registered keys, tidak membuat job baru.

### BE-18: SAF Backup & Restore
- `BackupDocumentCoordinator` menggunakan `ActivityResultContracts.CreateDocument` dan `OpenDocument`.
- `AndroidBackupGateway` membaca/menulis via `ContentResolver` dengan UTF-8 encoding.
- Streams selalu ditutup dengan `use {}`.
- Permintaan `MANAGE_EXTERNAL_STORAGE` tidak digunakan.
- Token sekali pakai (`ImportSnapshotToken`) dikonsumsi saat commit; hilang setelah process death.

### BE-19: Device Verification
- Verifikasi berjalan pada POCO X3 GT (Android 13, API 33).
- 14 test instrumentasi lulus.
- Verifikasi adapter produksi (tanpa demo gateways).

### BE-20: Documentation & Handoff
- Rekonsiliasi README dengan cakupan *offline-plus-katalog*.
- Dokumentasi serah terima dua orang (A/B) lengkap dengan ERD, diagram alur, API list, dan demo guide.
