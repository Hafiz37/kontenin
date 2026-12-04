package com.example.kontenin.reminder

import android.net.Uri
import com.example.kontenin.contract.ReminderKey
import com.example.kontenin.contract.ReminderKind

object ReminderIdentity {

    private const val SCHEME = "kontenin"
    private const val AUTHORITY = "reminder"
    private const val PATH_JOB = "job"
    private const val PATH_KIND = "kind"

    fun toUri(key: ReminderKey): Uri {
        return Uri.Builder()
            .scheme(SCHEME)
            .authority(AUTHORITY)
            .appendPath(PATH_JOB)
            .appendPath(key.jobId.toString())
            .appendPath(PATH_KIND)
            .appendPath(key.kind.name)
            .build()
    }

    fun toNotificationTag(key: ReminderKey): String {
        return "kontenin-reminder-${key.jobId}-${key.kind.name}"
    }

    fun fromUri(uri: Uri): ReminderKey? {
        if (uri.scheme != SCHEME || uri.authority != AUTHORITY) return null
        val pathSegments = uri.pathSegments
        if (pathSegments.size != 4) return null
        if (pathSegments[0] != PATH_JOB || pathSegments[2] != PATH_KIND) return null
        val jobId = pathSegments[1].toLongOrNull() ?: return null
        val kind = ReminderKind.values().firstOrNull { it.name == pathSegments[3] } ?: return null
        return ReminderKey(jobId, kind)
    }

    fun toPendingIntentRequestCode(key: ReminderKey): Int {
        val kindIndex = when (key.kind) {
            ReminderKind.H7 -> 0
            ReminderKind.H3 -> 1
            ReminderKind.H1 -> 2
            ReminderKind.THREE_HOURS -> 3
        }
        val jobIdPart = (key.jobId and 0xFFFFFFFFL).toInt()
        return (jobIdPart * 4) + kindIndex
    }

    fun generateUniqueRequestCode(jobId: Long, kind: ReminderKind): Int {
        val kindIndex = when (kind) {
            ReminderKind.H7 -> 0
            ReminderKind.H3 -> 1
            ReminderKind.H1 -> 2
            ReminderKind.THREE_HOURS -> 3
        }
        val jobIdPart = (jobId and 0xFFFFFFFFL).toInt()
        return (jobIdPart * 4) + kindIndex
    }
}