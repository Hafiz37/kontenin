package com.example.kontenin.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.example.kontenin.R
import com.example.kontenin.contract.ExternalActionGateway
import com.example.kontenin.contract.OpenMapsResult
import com.example.kontenin.contract.OpenSystemSettingsResult
import com.example.kontenin.contract.SystemSettingsTarget
import java.lang.ref.WeakReference

/**
 * UI-owned launcher hook so external Intents are started from an active Activity
 * without retaining an Activity reference inside the Application graph.
 */
fun interface ExternalActionHost {
    fun launchIntent(intent: Intent)
}

/**
 * Production Android adapter for [ExternalActionGateway].
 *
 * - Validates Maps links locally as http(s) URIs with a non-blank host (no network preflight).
 * - Opens OS-version-appropriate app/notification/exact-alarm settings via the attached UI host,
 *   falling back to applicationContext with FLAG_ACTIVITY_NEW_TASK when no host is attached.
 * - Catches ActivityNotFoundException and SecurityException and returns Error results without crashing.
 */
class AndroidExternalActionGateway(
    context: Context,
    private val sdkInt: Int = Build.VERSION.SDK_INT,
    private val customLauncher: ((Intent) -> Unit)? = null
) : ExternalActionGateway {

    private val appContext: Context = context.applicationContext

    @Volatile
    private var hostRef: WeakReference<ExternalActionHost>? = null

    fun attachHost(host: ExternalActionHost) {
        hostRef = WeakReference(host)
    }

    fun detachHost(host: ExternalActionHost) {
        val current = hostRef?.get()
        if (current === host || current == null) {
            hostRef = null
        }
    }

    override suspend fun openMaps(address: String): OpenMapsResult {
        val uri = parseValidHttpUri(address)
            ?: return OpenMapsResult.Error(appContext.getString(R.string.err_invalid_maps_link))

        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }

        return try {
            launch(intent)
            OpenMapsResult.Success
        } catch (_: ActivityNotFoundException) {
            OpenMapsResult.Error(appContext.getString(R.string.err_no_maps_app))
        } catch (_: SecurityException) {
            OpenMapsResult.Error(appContext.getString(R.string.err_maps_access_denied))
        } catch (_: IllegalArgumentException) {
            OpenMapsResult.Error(appContext.getString(R.string.err_invalid_maps_link))
        }
    }

    override suspend fun openSystemSettings(): OpenSystemSettingsResult =
        openSystemSettings(SystemSettingsTarget.APP_DETAILS)

    override suspend fun openSystemSettings(target: SystemSettingsTarget): OpenSystemSettingsResult {
        val candidates = buildSettingsIntents(target)
        var lastErrorWasSecurity = false

        for (intent in candidates) {
            try {
                launch(intent)
                return OpenSystemSettingsResult.Success
            } catch (_: ActivityNotFoundException) {
                // Try the next OS-appropriate fallback intent.
            } catch (_: SecurityException) {
                lastErrorWasSecurity = true
                // Try the next fallback intent.
            } catch (_: IllegalArgumentException) {
                // Try the next fallback intent.
            }
        }

        val messageRes = if (lastErrorWasSecurity) {
            R.string.err_settings_access_denied
        } else {
            R.string.err_open_settings_failed
        }
        return OpenSystemSettingsResult.Error(appContext.getString(messageRes))
    }

    internal fun parseValidHttpUri(raw: String): Uri? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.any { it.isWhitespace() }) return null

        val uri = try {
            Uri.parse(trimmed)
        } catch (_: Exception) {
            return null
        }

        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (uri.host.isNullOrBlank()) return null
        return uri
    }

    internal fun buildSettingsIntents(target: SystemSettingsTarget): List<Intent> {
        val packageName = appContext.packageName
        val packageUri = Uri.fromParts("package", packageName, null)
        val appDetailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
        val generalSettingsIntent = Intent(Settings.ACTION_SETTINGS)

        return when (target) {
            SystemSettingsTarget.NOTIFICATION -> buildList {
                if (sdkInt >= Build.VERSION_CODES.O) {
                    add(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                        }
                    )
                }
                add(appDetailsIntent)
                add(generalSettingsIntent)
            }

            SystemSettingsTarget.EXACT_ALARM -> buildList {
                if (sdkInt >= Build.VERSION_CODES.S) {
                    add(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri))
                }
                add(appDetailsIntent)
                add(generalSettingsIntent)
            }

            SystemSettingsTarget.APP_DETAILS -> listOf(
                appDetailsIntent,
                generalSettingsIntent
            )
        }
    }

    private fun launch(intent: Intent) {
        val custom = customLauncher
        if (custom != null) {
            custom(intent)
            return
        }

        val host = hostRef?.get()
        if (host != null) {
            host.launchIntent(intent)
        } else {
            val fallbackIntent = Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(fallbackIntent)
        }
    }
}
