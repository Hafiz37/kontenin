# Backend Demo Guide - Kontenin

**Project:** Kontenin - Wedding Content Creator Job Manager  
**Version:** 1.0.0-alpha  
**Date:** 2026-12-07  
**Audience:** Instructors, Team Members, Stakeholders  
**Duration:** 15-20 minutes

---

## 1. Quick Start (Clean Checkout)

### 1.1 Prerequisites
- Android Studio Hedgehog+ with JDK 17
- Android device (API 26+) with USB debugging
- Node.js 18+ for catalog server

### 1.2 Clone & Build
```bash
# Clone repository
git clone <repository-url>
cd kontenin

# Start catalog server (separate terminal)
cd server
npm install
npm start
# Server runs on http://localhost:3000

# Build Android app
cd ..
export JAVA_HOME=/opt/android-studio/jbr
./gradlew :app:assembleDebug

# Install on device
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### 1.3 Verify Installation
- App icon "Kontenin" appears on device
- Launch app → shows Home screen with "Belum ada job mendatang"
- Settings → "Izin Notifikasi" shows current permission status

---

## 2. Demo Script

### Scene 1: Create Job with Catalog (2 min)

**Narrative:** "WCC receives a new job inquiry, picks event from catalog, saves job."

**Steps:**
1. Tap **FAB (+)** → "Tambah Job"
2. Tap **"Lihat katalog acara"** (top-right)
3. Wait for catalog to load from HTTP server
4. Tap **"Resepsi Pernikahan"** → **"Gunakan acara ini"**
5. Form auto-fills: Acara="Resepsi", Durasi=4 jam
6. Fill remaining fields:
   - **Nama Pengantin 1:** "Andi"
   - **Nama Pengantin 2:** "Sari"
   - **Tanggal:** Tomorrow + 10 days
   - **Jam Mulai:** 10:00
   - **Sumber Job:** "Instagram"
   - **Fee:** 3.500.000
   - **Alamat:** "Gedung Harmoni, Jl. Merpati No. 12, Sleman"
   - **Shareloc:** Paste Google Maps link
7. Tap **"Simpan Job (Utama)"**
8. **Verify:** Job appears in Home → "Mendatang" tab

**Key Points to Highlight:**
- ✅ Catalog loads from real HTTP server
- ✅ Autocomplete for Acara & Sumber Job
- ✅ Money field formats Rupiah automatically
- ✅ Date picker with Indonesian locale
- ✅ Validation: required fields enforced

---

### Scene 2: Conflict Detection (1 min)

**Narrative:** "WCC tries to double-book, system catches it."

**Steps:**
1. Tap **FAB (+)** → Create second job
2. Use **same date** as Scene 1
3. Set **Jam Mulai:** 11:00 (overlaps with 10:00-14:00)
4. Fill required fields, tap **Simpan**
5. **Observe:** Conflict dialog appears showing existing job
6. Tap **"Batal"** → Return to form
7. Change time to non-overlapping (e.g., 15:00)
8. Tap **Simpan** → Success

**Key Points:**
- ✅ Real-time conflict check before save
- ✅ Non-blocking dialog with conflicting job details
- ✅ User can proceed or cancel

---

### Scene 3: Reminder Scheduling (1 min)

**Narrative:** "System automatically schedules 4 reminder layers."

**Steps:**
1. Open created job → **Detail**
2. Check notification status: Settings → "Alarm tepat waktu" = "Aktif"
3. Explain: 4 alarms scheduled automatically:
   - **H-7:** 7 days before at 08:00
   - **H-3:** 3 days before at 08:00
   - **H-1:** 1 day before at 08:00
   - **3 Jam:** 3 hours before event start
4. Verify via terminal:
   ```bash
   adb shell dumpsys alarm | grep kontenin
   ```
5. Shows 4 `RTC_WAKEUP` alarms for this jobId

**Key Points:**
- ✅ No manual reminder setup needed
- ✅ Exact alarms when permission granted
- ✅ Automatic reschedule on edit

---

### Scene 4: Payment Tracking (1 min)

**Narrative:** "Client pays DP, WCC tracks remaining balance."

**Steps:**
1. Open job detail
2. Tap **"Ubah Pembayaran"**
3. Enter **1.000.000** (DP received)
3. Tap **"Simpan"**
4. **Observe:** Payment chip shows **"Kurang Rp 2.500.000"**
5. Tap chip → **"Tandai Lunas"** → Enter remaining 2.500.000
6. Chip changes to **"Lunas"** (green)

**Key Points:**
- ✅ Inline payment dialog
- ✅ Validation: cannot exceed fee
- ✅ Visual status chip (Belum Lunas / Kurang / Lunas)

---

### Scene 5: Edit Job → Reminder Reschedule (1 min)

**Narrative:** "Event date changes, reminders auto-reschedule."

**Steps:**
1. Open job → **Edit** (pencil icon)
2. Change **Tanggal** to +5 days later
3. Tap **Simpan**
4. Verify alarms:
   ```bash
   adb shell dumpsys alarm | grep kontenin
   ```
5. **Old alarms cancelled, new alarms at correct times**

**Key Points:**
- ✅ Atomic: cancel old + schedule new
- ✅ No duplicate alarms

---

### Scene 6: Recap & Receivables (1 min)

**Narrative:** "Financial dashboard shows performance."

**Steps:**
1. Tap **Rekap** tab (bottom nav)
2. Select **Periode:** "Minggu Ini"
3. **Observe:**
   - Total Fee: Rp 3.500.000
   - Total Dibayar: Rp 1.000.000
   - Total Sisa: Rp 2.500.000
4. Scroll → **Per Sumber Job:** "Instagram: 1 job, sisa Rp 2.500.000"
5. Scroll → **Piutang:** Shows job with outstanding balance
6. Switch to **Bulan Ini** → Aggregates correctly

**Key Points:**
- ✅ Period segmentation (Hari/Minggu/Bulan)
- ✅ Source breakdown
- ✅ Cross-period receivables

---

### Scene 7: Maps Integration (30 sec)

**Narrative:** "One-tap navigation to venue."

**Steps:**
1. Open job detail
2. Tap **"Buka Maps"** button
3. System chooser: Google Maps / Waze / etc.
4. Opens venue location

**Key Points:**
- ✅ Validates URL scheme (http/https)
- ✅ Proper intent chooser
- ✅ Error handling for invalid links

---

### Scene 8: Export Backup (SAF) (1 min)

**Narrative:** "Self-contained backup to user-chosen location."

**Steps:**
1. Settings → **Ekspor Data**
2. SAF picker appears: **"kontenin-backup-20261207.json"**
3. Navigate to **Download** folder → **Save**
4. **Toast/Snackbar:** "Data berhasil diekspor: 1 job"
5. Verify file:
   ```bash
   adb shell "cat /sdcard/Download/kontenin-backup-*.json" | head -30
   ```
6. Shows valid JSON with all job fields

**Key Points:**
- ✅ Standard Android document picker (no custom UI)
- ✅ User chooses location (Downloads, Drive, etc.)
- ✅ UTF-8 JSON, no MANAGE_EXTERNAL_STORAGE needed

---

### Scene 8b: Import Backup (SAF) (1 min)

**Narrative:** "Restore data after phone switch or accidental delete."

**Steps:**
1. **Delete the job** from app (Detail → Hapus → Confirm)
2. Home shows empty: "Belum ada job mendatang"
3. Settings → **Impor Data**
4. SAF picker → Select the exported `.json` file
5. **Dialog:** "Semua data saat ini akan diganti dengan isi file (1 job)"
6. Tap **"Ganti Data"**
7. **Snackbar:** "Impor berhasil: 1 job"
8. **Verify:** Job restored with ALL fields intact
9. Check reminders: `adb shell dumpsys alarm | grep kontenin` → 4 alarms active

**Key Points:**
- ✅ Validates file before confirmation
- ✅ Atomic replace + alarm reschedule
- ✅ Token-based: process death requires re-validation

---

### Scene 9: Offline Mode (30 sec)

**Narrative:** "Works without internet."

**Steps:**
1. Enable **Airplane Mode** on device
2. Open Catalog → Shows "Tidak ada koneksi internet"
3. Create job manually → Works normally
4. Edit/Delete/View recap → All work
5. Disable Airplane Mode → Catalog loads again

**Key Points:**
- ✅ Room database = fully offline
- ✅ HTTP catalog = graceful fallback
- ✅ No silent failures

---

### Scene 10: Permission Flows (30 sec)

**Narrative:** "Respects Android 12+/13+ permissions."

**Steps:**
1. Settings → **"Alarm tepat waktu"**
2. Shows current status
3. Tap → Opens system exact alarm settings
4. Settings → **"Izin Notifikasi"**
5. Shows rationale → System permission dialog
6. Deny → Job still saves, reminders use inexact

**Key Points:**
- ✅ Non-blocking rationale dialog
- ✅ Graceful degradation when denied
- ✅ Status reflects actual system state

---

## 3. Technical Deep-Dive (For Technical Audience)

### 3.1 Data Flow: Save Job
```
JobFormViewModel
    → JobMutationCoordinator.saveJobWithReminderResult(draft)
        → RoomJobGateway.saveJob() [Room DB]
        → ReminderSchedulerImpl.schedule(job)
            → ReminderTimeCalculator.calculateReminderTimes()
            → AlarmManagerAdapter.schedule() [AlarmManager]
        → MutationOutcome<JobResult, ReminderSyncResult>
```

### 3.2 Alarm Delivery Flow
```
AlarmManager (RTC_WAKEUP)
    → ReminderReceiver (BroadcastReceiver)
        → goAsync() + CoroutineScope(Dispatchers.IO)
        → JobGateway.observeJob(jobId).firstOrNull()
        → ReminderTimeCalculator.calculateNextAlarm() [validates trigger]
        → JobNotificationFactory.build() [NotificationCompat]
        → NotificationManager.notify() [Heads-up]
```

### 3.3 Recovery Flow
```
System Broadcast (BOOT_COMPLETED, etc.)
    → RescheduleReceiver
        → goAsync() + CoroutineScope
        → AppContainer.reminderRecovery.recover(reason)
            → JobMutationCoordinator.recoverWhileLocked()
                → ReminderSchedulerImpl.recover()
                    → Compare DB jobs vs registered alarms
                    → Schedule missing / Cancel stale
```

### 3.4 Backup Flow
```
Export:
SettingsScreen
    → BackupController.onExportClick()
    → BackupDocumentCoordinator.launchCreateDocument()
    → SAF CreateDocument picker → DocumentUri
    → AndroidBackupGateway.exportToJson()
        → ContentResolver.openOutputStream(uri)
        → BackupEngine.exportSnapshot() [Room snapshot + Serializer]

Import:
SettingsScreen
    → BackupController.onImportClick()
    → BackupDocumentCoordinator.launchOpenDocument()
    → SAF OpenDocument picker → DocumentUri
    → AndroidBackupGateway.validateImport()
        → ContentResolver.openInputStream(uri)
        → BackupEngine.validateSnapshot() → ImportSnapshotToken
    → User confirms → BackupController.confirmImport()
    → AndroidBackupGateway.confirmImport()
        → BackupEngine.commit() [Mutation lock + Replace + Reschedule]
```

---

## 4. Verification Checklist (Post-Demo)

### 4.1 Functional Verification
- [ ] Job created, appears in Home
- [ ] Conflict detected correctly
- [ ] 4 alarms scheduled (verify via `dumpsys alarm`)
- [ ] Payment chip updates correctly
- [ ] Edit reschedules alarms
- [ ] Recap aggregates correctly
- [ ] Maps opens venue
- [ ] Export creates valid JSON file
- [ ] Import restores job + alarms
- [ ] Offline mode works
- [ ] Permissions handled gracefully

### 4.2 Code Verification
- [ ] No `DemoJobGateway` in production build
- [ ] `RoomBackupGateway` delegates to `AndroidBackupGateway`
- [ ] `JobMutationCoordinator` used in ViewModels
- [ ] `ProcessLifecycleOwner` triggers recovery
- [ ] `RescheduleReceiver` registered in Manifest

### 4.3 Device Verification
- [ ] POCO (API 33) - all features work
- [ ] Minimum API 26 - app installs (emulator test)
- [ ] Android 12+ exact alarm permission
- [ ] Android 13+ notification permission

---

## 5. Troubleshooting

### 5.1 Common Issues

| Issue | Cause | Fix |
|-------|-------|-----|
| Catalog empty | Server not running | `cd server && npm start` |
| Alarms not firing | Exact alarm permission denied | Settings → Apps → Kontenin → Alarm tepat waktu → Allow |
| Notification not showing | Notification permission denied | Settings → Apps → Kontenin → Notifications → Allow |
| Export fails | SAF picker cancelled | User must select location |
| Import fails | File corrupted/wrong format | Use file from successful export |
| Gradle build fails | JDK mismatch | `export JAVA_HOME=/opt/android-studio/jbr` |

### 5.2 Debug Commands

```bash
# View alarms
adb shell dumpsys alarm | grep kontenin

# View notifications
adb shell dumpsys notification | grep -A 5 kontenin

# View logcat for reminders
adb logcat | grep -E "ReminderReceiver|ReminderScheduler|RescheduleReceiver"

# View database
adb shell run-as com.example.kontenin sqlite3 databases/kontenin.db "SELECT * FROM jobs;"

# Clear app data (reset)
adb shell pm clear com.example.kontenin

# Force stop
adb shell am force-stop com.example.kontenin

# Reboot device (for BOOT_COMPLETED test)
adb reboot
```

---

## 6. Known Demo Limitations

| Limitation | Workaround |
|------------|------------|
| Real alarm wait time | Use "Uji Pengingat" in Settings for instant simulation |
| Device reboot takes time | Skip BOOT_COMPLETED demo, show code instead |
| SAF picker varies by device | Show screenshots for different Android versions |
| Catalog server local only | Use same Wi-Fi or adb reverse for device |
| TalkBack demo | Requires enabling accessibility service |

---

## 7. Cleanup After Demo

```bash
# Clear app data for next demo
adb shell pm clear com.example.kontenin

# Stop catalog server
# Ctrl+C in server terminal

# Uninstall app (optional)
adb uninstall com.example.kontenin
```

---

## 8. Contact & References

**Documentation:**
- `docs/backend-handoff.md` - Full technical handoff
- `docs/backend-acceptance.md` - Acceptance criteria
- `docs/backend-device-test-report.md` - Device test results
- `docs/backend-qa-checklist.md` - QA verification checklist

**Code Entry Points:**
- `MainActivity.kt` - App entry, intent handling
- `KonteninApplication.kt` - DI container, recovery
- `AppContainer.kt` - Production wiring
- `DemoAppFactory.kt` - Environment-specific wiring

**Team Contacts:**
- **Team A (Data/Logic):** Room, Business Logic, Backup Engine, Catalog
- **Team B (Platform):** AlarmManager, Notifications, SAF, Recovery, Device Testing

---

**End of Demo Guide**

*Prepared for BE-20 Final Handoff*  
*Version 1.0.0-alpha*  
*Date: 2026-12-07*