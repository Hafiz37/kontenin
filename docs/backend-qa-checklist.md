# Backend QA Checklist - BE-19

**Project:** Kontenin  
**Version:** 1.0  
**Test Date:** 2026-12-07  
**Tester:** Backend Team B  
**Device:** POCO (Android 13, API 33)

---

## Pre-Testing Setup

- [ ] Device connected: `adb devices`
- [ ] Latest APK installed
- [ ] All permissions granted (Notifications, Exact Alarm)
- [ ] Network: Wi-Fi connected
- [ ] Clear app data for clean test: `adb shell pm clear com.example.kontenin`

---

## 1. Production Adapters Verification

**Goal:** Ensure no demo gateways in production build

- [ ] JobGateway is RoomJobGateway (not DemoJobGateway)
- [ ] BackupGateway is RoomBackupGateway/AndroidBackupGateway (not DemoBackupGateway)
- [ ] ReminderGateway is AndroidReminderGateway (not DemoReminderGateway)
- [ ] CatalogGateway is HttpCatalogGateway
- [ ] Database: kontenin.db exists in `/data/data/com.example.kontenin/databases/`

**Verification:**
```bash
adb shell run-as com.example.kontenin ls /data/data/com.example.kontenin/databases/
```

---

## 2. End-to-End Journey Test

### 2.1 Catalog → Select → Save
- [ ] Open app, tap "Tambah Job"
- [ ] Tap "Lihat katalog acara"
- [ ] Catalog loads from HTTP (or shows offline message)
- [ ] Select an event
- [ ] Event data populates form
- [ ] Save job
- [ ] Job appears in home screen

### 2.2 Conflict Detection
- [ ] Create job A: Date X, 10:00-14:00
- [ ] Create job B: Same date X, 11:00-13:00
- [ ] Conflict dialog appears
- [ ] Shows correct conflicting job details
- [ ] Can proceed or cancel

### 2.3 Edit & Reminder Rescheduling
- [ ] Create job scheduled +10 days
- [ ] Check alarms: `adb shell dumpsys alarm | grep kontenin | wc -l` (should be 4+)
- [ ] Edit job, change date to +15 days
- [ ] Save
- [ ] Verify old alarms cancelled, new ones scheduled

### 2.4 Payment Update
- [ ] Create job with fee Rp 3,000,000
- [ ] Open detail, tap "Ubah Pembayaran"
- [ ] Enter Rp 1,500,000
- [ ] Payment chip shows "Kurang Rp 1,500,000"

### 2.5 Recap Calculations
- [ ] Create 3 jobs with different fees and payments
- [ ] Open Recap screen
- [ ] Verify "Total fee" sum is correct
- [ ] Verify "Total dibayar" sum is correct
- [ ] Verify "Total sisa" = fee - dibayar
- [ ] Receivables section shows only unpaid/partially paid jobs

### 2.6 Maps Integration
- [ ] Create job with valid Google Maps URL
- [ ] Open detail
- [ ] Tap "Buka Maps"
- [ ] System chooser appears
- [ ] Opens correct location in Maps app

### 2.7 Notification (Real Alarm)
⏱️ **Requires real-time wait**
- [ ] Create job scheduled for +2 hours
- [ ] H1 reminder won't fire (too far)
- [ ] THREE_HOURS reminder scheduled
- [ ] Wait for alarm trigger time
- [ ] Notification appears with job details
- [ ] Tap notification → App opens to job detail

### 2.8 Export/Import SAF
- [ ] Settings → Ekspor Data
- [ ] SAF CreateDocument picker appears
- [ ] Choose Downloads folder
- [ ] Save file `kontenin-backup-YYYYMMDD.json`
- [ ] Verify file exists
- [ ] Delete all jobs in app
- [ ] Settings → Impor Data
- [ ] SAF OpenDocument picker appears
- [ ] Select exported file
- [ ] Confirmation dialog shows correct job count
- [ ] Tap "Ganti Data"
- [ ] All jobs restored with all fields intact
- [ ] Reminders rescheduled

---

## 3. Offline Mode

### 3.1 Catalog Offline
- [ ] Enable airplane mode
- [ ] Try to open catalog
- [ ] Error message: "Tidak ada koneksi internet"
- [ ] Can still fill form manually
- [ ] Disable airplane mode
- [ ] Catalog works again

### 3.2 Local Operations Offline
- [ ] Enable airplane mode
- [ ] Create job (all local to Room)
- [ ] Edit job
- [ ] Delete job
- [ ] View recap
- [ ] All operations work without network

---

## 4. Permissions (Android 12+, 13+)

### 4.1 Notification Permission (Android 13+)
- [ ] Fresh install, first job creation
- [ ] Rationale dialog appears (optional flow)
- [ ] System permission dialog shown
- [ ] Grant permission
- [ ] Job saves successfully
- [ ] **Deny test:** Job still saves, reminders not scheduled

### 4.2 Exact Alarm Permission (Android 12+)
- [ ] Settings → "Alarm tepat waktu"
- [ ] Shows current status (Aktif/Belum aktif)
- [ ] Tap → Opens system settings
- [ ] Toggle permission
- [ ] Return to app
- [ ] Status updates correctly
- [ ] Create job with permission denied → Uses inexact alarms

---

## 5. Lifecycle & State Management

### 5.1 Process Death (Don't Keep Activities)
- [ ] Enable Developer Options → "Don't keep activities"
- [ ] Open job form, fill some fields (don't save)
- [ ] Press Home (process killed)
- [ ] Return to app
- [ ] Draft fields restored from SavedStateHandle

### 5.2 Configuration Change (Rotation)
- [ ] Open job form, fill multiple fields
- [ ] Rotate device (portrait ↔ landscape)
- [ ] All field values preserved
- [ ] Validation errors preserved
- [ ] No data loss

### 5.3 Background & Foreground
- [ ] Open app
- [ ] Press Home (background)
- [ ] Wait 30+ seconds
- [ ] Return to app
- [ ] App resumes correctly
- [ ] ProcessLifecycleOwner triggers recovery check

---

## 6. Boot & Update Recovery

### 6.1 Device Reboot
⏱️ **Requires device reboot**
- [ ] Create 3 jobs with future dates
- [ ] Check alarm count: `adb shell dumpsys alarm | grep kontenin | wc -l`
- [ ] Record count: _____ alarms
- [ ] Reboot device: `adb reboot`
- [ ] Wait for boot complete
- [ ] `adb shell dumpsys alarm | grep kontenin | wc -l`
- [ ] Alarm count matches (or close)
- [ ] BOOT_COMPLETED receiver triggered
- [ ] Logcat shows recovery: `adb logcat | grep Reschedule`

### 6.2 App Update
- [ ] Create jobs with alarms
- [ ] Record alarm count
- [ ] Install new APK: `adb install -r app-debug.apk`
- [ ] MY_PACKAGE_REPLACED broadcast received
- [ ] Alarms restored
- [ ] Data intact

---

## 7. Reminder Accuracy (OQ-11)

### 7.1 Screen Unlocked - Target ≤5 min

**Setup:**
- Screen: Unlocked
- Battery: Not in saver mode
- Doze: Not active

**Test:**
- [ ] Create job for tomorrow at 10:00
- [ ] H1 reminder scheduled for today 08:00
- [ ] Expected trigger: ___________
- [ ] Wait for alarm
- [ ] Actual trigger: ___________
- [ ] Delta: _____ minutes _____ seconds
- [ ] **PASS** if ≤5 min, **DOCUMENTED** if >5 min

### 7.2 Screen Locked / Doze Mode

**Setup:**
- Lock screen for >1 hour
- Let Doze activate

**Test:**
- [ ] Create job with alarm in 2 hours
- [ ] Lock screen
- [ ] Wait for Doze (`adb shell dumpsys deviceidle`)
- [ ] Expected trigger: ___________
- [ ] Actual trigger: ___________
- [ ] Delta: _____ minutes
- [ ] **DOCUMENTED** (inexact alarms may be delayed in Doze)

### 7.3 After Reboot

**Test:**
- [ ] Create job with alarm in 3 hours
- [ ] Reboot device
- [ ] Expected trigger: ___________
- [ ] Actual trigger after boot: ___________
- [ ] Delta: _____ minutes

---

## 8. Accessibility

### 8.1 TalkBack
- [ ] Enable TalkBack (Settings → Accessibility)
- [ ] Navigate through job form
- [ ] All fields have content descriptions
- [ ] Buttons announced correctly ("Simpan", "Batal", etc.)
- [ ] Error messages read aloud
- [ ] Swipe navigation works

### 8.2 Large Font (200%)
- [ ] Settings → Display → Font Size → Largest (or 200%)
- [ ] Open app, navigate all screens
- [ ] Text readable (no cutoff)
- [ ] Buttons not overlapping
- [ ] All content scrollable

### 8.3 Dark Mode
- [ ] Enable dark mode
- [ ] Navigate all screens
- [ ] Text contrast sufficient
- [ ] No white flashes
- [ ] Colors follow Material Design dark theme

---

## 9. Fragment & Navigation

### 9.1 Catalog Activity Back Stack
- [ ] Job Form → "Lihat katalog acara"
- [ ] Catalog list shown
- [ ] Tap event → Detail fragment
- [ ] Tap "Gunakan acara ini"
- [ ] Returns to form with data populated
- [ ] Press Back → Form closes, returns to home
- [ ] No back stack leaks

### 9.2 Bottom Navigation
- [ ] Tap between Home/Recap/Settings
- [ ] State preserved when returning
- [ ] No duplicate destinations on back stack

---

## 10. Database & Data Integrity

### 10.1 Room Database
- [ ] Database file exists: `adb shell run-as com.example.kontenin ls databases/`
- [ ] No corruption after multiple operations
- [ ] Transactions atomic (verify via import rollback test)

### 10.2 Data Migration (if applicable)
- [ ] Install old version (if available)
- [ ] Create data
- [ ] Install new version
- [ ] Data intact after migration

---

## 11. Error Handling

### 11.1 Network Errors
- [ ] Catalog with no internet → Clear error message
- [ ] No app crash

### 11.2 Invalid Data
- [ ] Import corrupted backup file → "File cadangan tidak valid"
- [ ] No data loss
- [ ] Can retry

### 11.3 Storage Errors
- [ ] Export to read-only location → Error shown
- [ ] No partial file left
- [ ] Can retry

---

## 12. Performance

### 12.1 Large Dataset
- [ ] Create 50+ jobs
- [ ] Home screen scrolls smoothly (no jank)
- [ ] Recap calculations fast (<1s)
- [ ] Search/filter responsive

### 12.2 Cold Start
- [ ] Force stop app
- [ ] Launch app
- [ ] Time to first frame: _____ ms
- [ ] Acceptable: <2 seconds

---

## 13. Minimum API Support

### 13.1 API 26 (Android 8.0)
- [ ] Test on API 26 device/emulator if available
- [ ] All features work
- [ ] No crashes
- [ ] Permissions appropriate for API level

### 13.2 Current Device (API 33)
- [ ] All Android 13 features work
- [ ] POST_NOTIFICATIONS permission handled
- [ ] Material You theming

---

## 14. Known Issues to Verify

### 14.1 Expected Behavior
- [ ] Inexact alarms may exceed 5-min tolerance (documented)
- [ ] Doze mode delays background alarms (expected)
- [ ] Process death loses import token (by design)

### 14.2 No Regressions
- [ ] All previous BE tasks (BE-01 through BE-18) still functional
- [ ] No broken tests
- [ ] No demo gateways in production

---

## Sign-Off

### Test Results Summary

**Total Checks:** 100+  
**Passed:** _____  
**Failed:** _____  
**Blocked:** _____  
**Not Applicable:** _____

### Critical Issues Found
1. ___________________________
2. ___________________________
3. ___________________________

### Production Readiness

- [ ] ✅ All critical paths functional
- [ ] ✅ No data corruption
- [ ] ✅ Permissions handled correctly
- [ ] ✅ Offline mode works
- [ ] ✅ Recovery mechanisms functional

**Recommendation:** ☐ APPROVED for Production ☐ NEEDS FIXES ☐ BLOCKED

**Tester Signature:** __________________  
**Date:** 2026-12-07  
**Next Review:** __________________
