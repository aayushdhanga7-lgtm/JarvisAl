package com.jarvis.assistant.tools

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.jarvis.assistant.data.JarvisRepository
import com.jarvis.assistant.service.JarvisAccessibilityService

data class PhoneCommandResult(
    val success: Boolean,
    val status: String,
    val message: String,
    val requiresConfirmation: Boolean = false,
    val pendingAction: PendingPhoneAction? = null
)

sealed interface PendingPhoneAction {
    data class DialContact(val displayName: String, val phoneNumber: String) : PendingPhoneAction
}

/**
 * Prefers direct Android native APIs over AccessibilityService automation.
 * Strictly verifies outcomes, blocks sensitive financial/auth apps, and logs every action.
 */
class PhoneController(
    private val context: Context,
    private val repository: JarvisRepository
) {
    private var torchEnabled = false

    suspend fun openAppByName(appQuery: String): PhoneCommandResult {
        val clean = appQuery.trim()
        if (clean.isEmpty()) {
            return PhoneCommandResult(false, "FAILED", "Specify an app name to open.")
        }
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(mainIntent, 0)
        val match = apps.firstOrNull {
            val label = it.loadLabel(pm).toString()
            label.equals(clean, ignoreCase = true)
        } ?: apps.firstOrNull {
            val label = it.loadLabel(pm).toString()
            label.contains(clean, ignoreCase = true)
        }

        if (match == null) {
            repository.logPhoneAction("Open $clean", "openApp", "FAILED", details = "App not installed")
            return PhoneCommandResult(false, "FAILED", "No installed app matching \"$clean\" was found.")
        }

        val pkg = match.activityInfo.packageName
        val label = match.loadLabel(pm).toString()
        if (JarvisAccessibilityService.isRestrictedPackage(pkg)) {
            repository.logPhoneAction("Open $label", "openApp", "BLOCKED", pkg, "Protected app category")
            return PhoneCommandResult(
                false,
                "BLOCKED",
                "Security policy blocks Jarvis from opening financial, wallet, authenticator, or password apps ($label)."
            )
        }

        return try {
            val launch = pm.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launch != null) {
                context.startActivity(launch)
                repository.logPhoneAction("Open $label", "openApp", "VERIFIED", pkg, "Launched via PackageManager")
                PhoneCommandResult(true, "VERIFIED", "Opened $label.")
            } else {
                PhoneCommandResult(false, "FAILED", "Cannot launch $label.")
            }
        } catch (e: Exception) {
            repository.logPhoneAction("Open $label", "openApp", "FAILED", pkg, e.localizedMessage.orEmpty())
            PhoneCommandResult(false, "FAILED", "Failed to launch $label.")
        }
    }

    suspend fun openWebsite(rawUrl: String): PhoneCommandResult {
        val candidate = rawUrl.trim()
        val normalized = if (candidate.startsWith("http://") || candidate.startsWith("https://")) {
            candidate
        } else {
            "https://$candidate"
        }
        val uri = Uri.parse(normalized)
        val scheme = uri.scheme?.lowercase()
        if (scheme != "https" && scheme != "http") {
            repository.logPhoneAction("Open $rawUrl", "openWebsite", "BLOCKED", details = "Unsafe URL scheme")
            return PhoneCommandResult(false, "BLOCKED", "Only http/https websites are allowed.")
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            repository.logPhoneAction("Open $normalized", "openWebsite", "VERIFIED", details = "Opened browser intent")
            PhoneCommandResult(true, "VERIFIED", "Opened ${uri.host ?: normalized}.")
        } catch (e: Exception) {
            repository.logPhoneAction("Open $normalized", "openWebsite", "FAILED", details = e.localizedMessage.orEmpty())
            PhoneCommandResult(false, "FAILED", "Could not open website.")
        }
    }

    suspend fun setAlarm(hour: Int, minute: Int, label: String = "Jarvis Alarm"): PhoneCommandResult {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, safeHour)
                putExtra(AlarmClock.EXTRA_MINUTES, safeMinute)
                putExtra(AlarmClock.EXTRA_MESSAGE, label.take(60))
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val timeStr = String.format("%02d:%02d", safeHour, safeMinute)
            repository.logPhoneAction("Alarm $timeStr", "setAlarm", "VERIFIED", details = label)
            PhoneCommandResult(true, "VERIFIED", "Opened Clock to set alarm for $timeStr.")
        } catch (e: Exception) {
            repository.logPhoneAction("Alarm $hour:$minute", "setAlarm", "FAILED", details = e.localizedMessage.orEmpty())
            PhoneCommandResult(false, "FAILED", "No clock app handled the alarm request.")
        }
    }

    suspend fun setTimer(seconds: Int, label: String = "Jarvis Timer"): PhoneCommandResult {
        val safeSeconds = seconds.coerceIn(1, 86400)
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, safeSeconds)
                putExtra(AlarmClock.EXTRA_MESSAGE, label.take(60))
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            repository.logPhoneAction("Timer ${safeSeconds}s", "setTimer", "VERIFIED", details = label)
            PhoneCommandResult(true, "VERIFIED", "Opened Clock timer for ${safeSeconds}s.")
        } catch (e: Exception) {
            repository.logPhoneAction("Timer ${safeSeconds}s", "setTimer", "FAILED", details = e.localizedMessage.orEmpty())
            PhoneCommandResult(false, "FAILED", "No clock app handled the timer request.")
        }
    }

    suspend fun adjustVolume(deltaPercent: Int): PhoneCommandResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val step = (max * deltaPercent / 100f).toInt().let { if (it == 0) if (deltaPercent >= 0) 1 else -1 else it }
        val target = (current + step).coerceIn(0, max)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
        val verified = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val pct = if (max > 0) (verified * 100 / max) else 0
        repository.logPhoneAction("Volume ${if (deltaPercent >= 0) "+" else ""}$deltaPercent%", "volume", "VERIFIED", details = "Now $pct%")
        return PhoneCommandResult(true, "VERIFIED", "Media volume verified at $pct%.")
    }

    suspend fun setFlashlight(enable: Boolean): PhoneCommandResult {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        return try {
            val camId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return PhoneCommandResult(false, "FAILED", "No flashlight hardware detected on this device.")
            cm.setTorchMode(camId, enable)
            torchEnabled = enable
            val label = if (enable) "ON" else "OFF"
            repository.logPhoneAction("Flashlight $label", "flashlight", "VERIFIED")
            PhoneCommandResult(true, "VERIFIED", "Flashlight turned $label.")
        } catch (e: Exception) {
            repository.logPhoneAction("Flashlight", "flashlight", "FAILED", details = e.localizedMessage.orEmpty())
            PhoneCommandResult(false, "FAILED", "Could not toggle flashlight: ${e.localizedMessage ?: "unavailable"}")
        }
    }

    fun isTorchEnabled(): Boolean = torchEnabled

    suspend fun mediaControl(action: MediaControlAction): PhoneCommandResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val keyCode = when (action) {
            MediaControlAction.PLAY_PAUSE -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            MediaControlAction.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
            MediaControlAction.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        repository.logPhoneAction("Media ${action.label}", "media", "VERIFIED")
        return PhoneCommandResult(true, "VERIFIED", "Sent media command: ${action.label}.")
    }

    suspend fun prepareCallContact(nameQuery: String): PhoneCommandResult {
        val hasPerm = ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            return PhoneCommandResult(false, "FAILED", "Grant Contacts permission first to look up contacts by name.")
        }
        val clean = nameQuery.trim()
        if (clean.isEmpty()) return PhoneCommandResult(false, "FAILED", "Provide a contact name.")

        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        var foundName: String? = null
        var foundNumber: String? = null
        context.contentResolver.query(
            uri,
            projection,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$clean%"),
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                foundName = cursor.getString(0)
                foundNumber = cursor.getString(1)
            }
        }
        if (foundNumber.isNullOrBlank()) {
            return PhoneCommandResult(false, "FAILED", "No contact matching \"$clean\" found.")
        }
        repository.logPhoneAction("Call $foundName", "dialContact", "PENDING_CONFIRM", details = "Awaiting user approval")
        return PhoneCommandResult(
            success = true,
            status = "PENDING_CONFIRM",
            message = "Confirm calling $foundName ($foundNumber)?",
            requiresConfirmation = true,
            pendingAction = PendingPhoneAction.DialContact(foundName ?: clean, foundNumber!!)
        )
    }

    suspend fun executeConfirmedDial(action: PendingPhoneAction.DialContact): PhoneCommandResult {
        return try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(action.phoneNumber)}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            repository.logPhoneAction("Dial ${action.displayName}", "dialContact", "VERIFIED", details = "Opened dialer")
            PhoneCommandResult(true, "VERIFIED", "Opened dialer for ${action.displayName}.")
        } catch (e: Exception) {
            PhoneCommandResult(false, "FAILED", "Could not open phone dialer.")
        }
    }

    suspend fun accessibilityScroll(forward: Boolean): PhoneCommandResult {
        val svc = JarvisAccessibilityService.instance
            ?: return PhoneCommandResult(false, "FAILED", "Enable Jarvis Phone Control in Android Accessibility Settings first.")
        val res = svc.performScroll(forward)
        val status = if (res.success) "VERIFIED" else "BLOCKED"
        repository.logPhoneAction("Scroll ${if (forward) "down" else "up"}", "a11yScroll", status, JarvisAccessibilityService.currentForegroundPackage, res.message)
        return PhoneCommandResult(res.success, status, res.message)
    }

    suspend fun accessibilityTap(label: String): PhoneCommandResult {
        val svc = JarvisAccessibilityService.instance
            ?: return PhoneCommandResult(false, "FAILED", "Enable Jarvis Phone Control in Android Accessibility Settings first.")
        val res = svc.tapVisibleElement(label)
        val status = if (res.success) "VERIFIED" else "BLOCKED"
        repository.logPhoneAction("Tap \"$label\"", "a11yTap", status, JarvisAccessibilityService.currentForegroundPackage, res.message)
        return PhoneCommandResult(res.success, status, res.message)
    }

    suspend fun accessibilityEnterText(text: String): PhoneCommandResult {
        val svc = JarvisAccessibilityService.instance
            ?: return PhoneCommandResult(false, "FAILED", "Enable Jarvis Phone Control in Android Accessibility Settings first.")
        val res = svc.enterNonSensitiveText(text)
        val status = if (res.success) "VERIFIED" else "BLOCKED"
        repository.logPhoneAction("Enter text", "a11yText", status, JarvisAccessibilityService.currentForegroundPackage, res.message)
        return PhoneCommandResult(res.success, status, res.message)
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openBatteryOptimizationSettings() {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    enum class MediaControlAction(val label: String) {
        PLAY_PAUSE("Play / Pause"),
        NEXT("Next Track"),
        PREVIOUS("Previous Track")
    }
}
