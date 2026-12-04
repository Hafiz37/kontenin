# BE-08 — Serializer dan validator JSON

Verifikasi: 5 Desember 2026 (Asia/Jakarta).
Prasyarat: commit BE-07 `b8604cb` ada pada ancestry branch BE-08 dan `main` lokal.
Tidak memverifikasi ulang status remote hosting.

Implementasi: `backup/BackupDocument.kt` (DTO envelope dan job terpisah Entity),
`BackupSerializer.kt` (JSON ketat, UTF-8, stream terbatas pada dispatcher IO),
`BackupValidator.kt` (validasi seluruh dokumen dengan error bertipe), dan
`backup/BackupValidationTest.kt`. Kontrak ditambahkan ke backend-contracts.md.
Plugin/library serialization existing dipakai ulang; build/catalog diberi keterangan
pemakaian bersama, tanpa mengganti versi dependensi.

Perintah aktual:

`./gradlew :app:testDebugUnitTest --offline --max-workers=1 --console=plain`

Hasil: BUILD SUCCESSFUL; XML melaporkan **199 test**, 0 failure, 0 error,
0 skipped, termasuk **10 BackupValidationTest**. Percobaan pertama terhalang
filesystem read-only pada lock cache ~/.gradle; pengulangan dengan akses cache
berhasil. Warning konfigurasi AGP eksperimental dan fallback target Kotlin dari
JDK 25 ke JVM 24 masih berasal dari konfigurasi proyek existing.

Cakupan test BE-08:

- Round-trip seluruh field, teks Indonesia, newline, Unicode, string opsional
  kosong, daftar kosong, ID/fee Long.MAX_VALUE.
- Setiap field envelope/job diuji hilang, null, boolean, object, dan tipe primitif
  salah. Angka berkutip, pecahan, eksponen, overflow Long/Int ditolak.
- App salah, schema -1/0/2, ID nonpositif/duplikat ditolak.
- Satu record invalid setelah record valid menolak seluruh hasil; uang negatif,
  dibayar > fee, tanggal tidak representable, jam/durasi, panjang teks/shareloc.
- Batas bisnis valid, timestamp Long epoch millis dan tanggal sebelum epoch.
- Tepat 1000 job dan tepat 10 MiB diterima; lebih dari batas ditolak dengan pesan
  khusus. Sumber oversized hanya dibaca batas + 1 byte dan tidak ditutup serializer.
- JSON rusak/UTF-8 invalid; ekspor invalid tidak menulis byte; IOException diteruskan.

`git diff --check`: lulus.

Tidak menjalankan instrumentasi Android, SAF, transaksi impor/rollback, token atau
reschedule setelah impor. BE-08 tidak menyentuh database; pembuktian transaksi dan
integrasi engine merupakan task berikutnya. Tidak membuat commit atau merge BE-08.
