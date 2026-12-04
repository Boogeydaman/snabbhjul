package se.snabbhjul.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.text.InputType

const val MAPS = "com.google.android.apps.maps"
val CLOCKS = arrayOf("com.google.android.deskclock", "com.sec.android.app.clockpackage", "com.android.deskclock")
val CALENDARS = arrayOf("com.google.android.calendar", "com.samsung.android.calendar")
private const val DAY = 24L * 60 * 60 * 1000

/** En färdig genväg. [keywords] avgör vilka appar den föreslås för (delar av paketnamnet). */
class Preset(
    val id: String,
    val label: String,
    val emoji: String,
    val keywords: List<String>,
    val run: Context.() -> Boolean,
) {
    fun toShortcut() = ShortcutCfg(label, emoji, Act("std", id))
}

object Presets {
    private val clock = listOf("clock")
    private val maps = listOf("maps")
    private val cal = listOf("calendar")
    private val cam = listOf("camera")
    private val photos = listOf("photos", "gallery")
    private val phone = listOf("dialer", "phone", "contacts")
    private val msg = listOf("messag", "mms")
    private val settings = listOf("settings")

    val all = listOf(
        Preset("alarms", "Alarm", "🔔", clock) { go(Intent(AlarmClock.ACTION_SHOW_ALARMS)) },
        Preset("set_alarm", "Nytt alarm", "➕", clock) { go(Intent(AlarmClock.ACTION_SET_ALARM)) },
        Preset("timers", "Timer", "⏲️", clock) { go(Intent(AlarmClock.ACTION_SHOW_TIMERS)) },
        Preset("timer5", "5 min", "⏱️", clock) {
            go(Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, 5 * 60)
                .putExtra(AlarmClock.EXTRA_MESSAGE, "Snabbtimer")
                .putExtra(AlarmClock.EXTRA_SKIP_UI, false))
        },
        Preset("nav_home", "Hem", "🏠", maps) { maps("google.navigation:q=Home") },
        Preset("nav_work", "Jobb", "💼", maps) { maps("google.navigation:q=Work") },
        Preset("gas", "Bensin", "⛽", maps) { maps("geo:0,0?q=" + Uri.encode("bensinstation")) },
        Preset("food", "Mat nära", "🍽️", maps) { maps("geo:0,0?q=" + Uri.encode("restaurang")) },
        Preset("cal_today", "Idag", "📅", cal) { calendarAt(System.currentTimeMillis()) },
        Preset("cal_tomorrow", "Imorgon", "➡️", cal) { calendarAt(System.currentTimeMillis() + DAY) },
        Preset("cal_new", "Ny händelse", "➕", cal) {
            go(Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI))
        },
        Preset("photo", "Foto", "📸", cam) { go(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) },
        Preset("video", "Video", "🎥", cam) { go(Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA)) },
        Preset("gallery", "Bilder", "🖼️", cam + photos) {
            openPackage("com.google.android.apps.photos") ||
                go(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY))
        },
        Preset("dial", "Knappsats", "☎️", phone) { go(Intent(Intent.ACTION_DIAL)) },
        Preset("calllog", "Senaste", "🕘", phone) { go(Intent(Intent.ACTION_VIEW, CallLog.Calls.CONTENT_URI)) },
        Preset("contacts", "Kontakter", "👤", phone) {
            go(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI))
        },
        Preset("sms_app", "SMS", "💬", phone + msg) {
            go(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING))
        },
        Preset("torch", "Ficklampa", "🔦", settings) { Torch.toggle(this) },
        Preset("wifi", "Wi‑Fi", "📶", settings) { go(Intent(Settings.ACTION_WIFI_SETTINGS)) },
        Preset("bluetooth", "Bluetooth", "🔵", settings) { go(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
        Preset("sound", "Ljud", "🔊", settings) { go(Intent(Settings.ACTION_SOUND_SETTINGS)) },
        Preset("display", "Skärm", "🔆", settings) { go(Intent(Settings.ACTION_DISPLAY_SETTINGS)) },
        Preset("battery", "Batteri", "🔋", settings) { go(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) },
        Preset("dnd", "Stör ej", "🌙", settings) { go(Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS)) },
    )
    val byId = all.associateBy { it.id }

    fun suggestFor(pkg: String): List<Preset> =
        if (pkg.isEmpty()) emptyList()
        else all.filter { p -> p.keywords.any { pkg.contains(it, ignoreCase = true) } }
}

/** Egna genvägar där man själv skriver in nummer, adress eller länk. */
class CustomKind(
    val type: String,
    val title: String,
    val emoji: String,
    val hint: String,
    val inputType: Int,
) {
    companion object {
        val all = listOf(
            CustomKind("call", "Ring ett nummer", "📞", "Telefonnummer", InputType.TYPE_CLASS_PHONE),
            CustomKind("sms", "SMS till ett nummer", "💬", "Telefonnummer", InputType.TYPE_CLASS_PHONE),
            CustomKind("nav", "Navigera till en adress", "🧭", "Adress, t.ex. Storgatan 1, Malmö",
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS),
            CustomKind("search", "Sök i Maps", "🔍", "Sökord, t.ex. apotek", InputType.TYPE_CLASS_TEXT),
            CustomKind("link", "Webblänk eller app-länk", "🔗", "https://… eller spotify:…",
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI),
        )
        fun byType(t: String) = all.firstOrNull { it.type == t }
    }
}

object Actions {
    /** Kör en genväg. Returnerar false om ingen app kunde ta hand om den. */
    fun run(c: Context, act: Act): Boolean = with(c) {
        val v = act.value.trim()
        when (act.type) {
            "std" -> Presets.byId[v]?.run?.invoke(this) ?: false
            "app" -> openPackage(v)
            "call" -> go(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(v))))
            "sms" -> go(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(v))))
            "nav" -> maps("google.navigation:q=" + Uri.encode(v))
            "search" -> maps("geo:0,0?q=" + Uri.encode(v))
            "link" -> go(Intent(Intent.ACTION_VIEW, Uri.parse(if (v.contains(":")) v else "https://$v")))
            else -> false
        }
    }

    /** Kort beskrivning för redigeraren. */
    fun describe(c: Context, act: Act): String = when (act.type) {
        "std" -> "Färdig genväg"
        "app" -> "Öppnar " + c.appName(act.value)
        "call" -> "Ringer " + act.value
        "sms" -> "SMS till " + act.value
        "nav" -> "Navigerar till " + act.value
        "search" -> "Söker efter " + act.value
        "link" -> act.value
        else -> ""
    }
}

// --- Hjälpfunktioner -------------------------------------------------------

/** Startar en aktivitet. Returnerar false om ingen app kan hantera den. */
fun Context.go(intent: Intent): Boolean = try {
    startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (e: ActivityNotFoundException) {
    false
} catch (e: SecurityException) {
    false
}

/** Öppnar den första installerade appen av [packages]. */
fun Context.openPackage(vararg packages: String): Boolean =
    packages.any { p -> packageManager.getLaunchIntentForPackage(p)?.let { go(it) } ?: false }

fun Context.appName(pkg: String): String = try {
    packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
} catch (e: Exception) {
    pkg
}

private fun Context.maps(uri: String): Boolean {
    val i = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
    return go(Intent(i).setPackage(MAPS)) || go(i)
}

private fun Context.calendarAt(millis: Long): Boolean = go(
    Intent(
        Intent.ACTION_VIEW,
        CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(millis.toString()).build(),
    )
)

val Context.prefs get() = getSharedPreferences("snabbhjul", Context.MODE_PRIVATE)

/** Ficklampa av/på utan att öppna någon app. */
object Torch {
    @Volatile var on = false
    private var callback: CameraManager.TorchCallback? = null

    private fun cm(c: Context) = c.getSystemService(CameraManager::class.java)

    fun watch(c: Context) {
        val cb = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { on = enabled }
        }
        runCatching { cm(c).registerTorchCallback(cb, Handler(Looper.getMainLooper())) }
        callback = cb
    }

    fun unwatch(c: Context) {
        callback?.let { runCatching { cm(c).unregisterTorchCallback(it) } }
        callback = null
    }

    fun toggle(c: Context): Boolean = try {
        val m = cm(c)
        val id = m.cameraIdList.firstOrNull {
            m.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
        if (id == null) false else { m.setTorchMode(id, !on); on = !on; true }
    } catch (e: Exception) {
        false
    }
}
