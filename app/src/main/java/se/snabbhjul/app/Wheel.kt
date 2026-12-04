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
import android.widget.Toast

/** En genväg i ytterringen, t.ex. Klocka → Alarm. */
class Shortcut(val label: String, val emoji: String, val run: Context.() -> Unit)

/** En app i hjulet. */
class WheelApp(
    val label: String,
    val emoji: String,
    val open: Context.() -> Unit,
    val shortcuts: List<Shortcut>,
)

// ---------------------------------------------------------------------------
// Hjulets innehåll. Lägg till, ta bort eller flytta appar här.
// Hjulet fungerar med valfritt antal appar (bäst 4–8) och 1–4 genvägar per app.
// ---------------------------------------------------------------------------
object Wheel {
    val apps = listOf(
        WheelApp(
            "Klocka", "⏰",
            open = { tryAll({ openPackage(*CLOCKS) }, { go(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }) },
            shortcuts = listOf(
                Shortcut("Alarm", "🔔") { tryAll({ go(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }) },
                Shortcut("Nytt alarm", "➕") { tryAll({ go(Intent(AlarmClock.ACTION_SET_ALARM)) }) },
                Shortcut("Timer", "⏲️") { tryAll({ go(Intent(AlarmClock.ACTION_SHOW_TIMERS)) }) },
                Shortcut("5 min", "⏱️") {
                    tryAll({
                        go(Intent(AlarmClock.ACTION_SET_TIMER)
                            .putExtra(AlarmClock.EXTRA_LENGTH, 5 * 60)
                            .putExtra(AlarmClock.EXTRA_MESSAGE, "Snabbtimer")
                            .putExtra(AlarmClock.EXTRA_SKIP_UI, false))
                    })
                },
            ),
        ),
        WheelApp(
            "Maps", "🗺️",
            open = { tryAll({ openPackage(MAPS) }, { go(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0"))) }) },
            shortcuts = listOf(
                Shortcut("Hem", "🏠") { tryAll({ maps("google.navigation:q=Home") }) },
                Shortcut("Jobb", "💼") { tryAll({ maps("google.navigation:q=Work") }) },
                Shortcut("Bensin", "⛽") { tryAll({ maps("geo:0,0?q=" + Uri.encode("bensinstation")) }) },
                Shortcut("Mat nära", "🍽️") { tryAll({ maps("geo:0,0?q=" + Uri.encode("restaurang")) }) },
            ),
        ),
        WheelApp(
            "Kalender", "📅",
            open = { tryAll({ openPackage(*CALENDARS) }, { calendarAt(System.currentTimeMillis()) }) },
            shortcuts = listOf(
                Shortcut("Idag", "📅") { tryAll({ calendarAt(System.currentTimeMillis()) }) },
                Shortcut("Imorgon", "➡️") { tryAll({ calendarAt(System.currentTimeMillis() + DAY) }) },
                Shortcut("Ny händelse", "➕") {
                    tryAll({ go(Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)) })
                },
            ),
        ),
        WheelApp(
            "Kamera", "📷",
            open = { tryAll({ go(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }) },
            shortcuts = listOf(
                Shortcut("Foto", "📸") { tryAll({ go(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }) },
                Shortcut("Video", "🎥") { tryAll({ go(Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA)) }) },
                Shortcut("Bilder", "🖼️") {
                    tryAll(
                        { openPackage("com.google.android.apps.photos") },
                        { go(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)) },
                    )
                },
            ),
        ),
        WheelApp(
            "Telefon", "📞",
            open = { tryAll({ go(Intent(Intent.ACTION_DIAL)) }) },
            shortcuts = listOf(
                Shortcut("Knappsats", "☎️") { tryAll({ go(Intent(Intent.ACTION_DIAL)) }) },
                Shortcut("Senaste", "🕘") { tryAll({ go(Intent(Intent.ACTION_VIEW, CallLog.Calls.CONTENT_URI)) }) },
                Shortcut("Kontakter", "👤") {
                    tryAll({ go(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)) })
                },
                Shortcut("SMS", "💬") {
                    tryAll({ go(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING)) })
                },
            ),
        ),
        WheelApp(
            "Inställn.", "⚙️",
            open = { tryAll({ go(Intent(Settings.ACTION_SETTINGS)) }) },
            shortcuts = listOf(
                Shortcut("Ficklampa", "🔦") { tryAll({ Torch.toggle(this) }) },
                Shortcut("Wi‑Fi", "📶") { tryAll({ go(Intent(Settings.ACTION_WIFI_SETTINGS)) }) },
                Shortcut("Bluetooth", "🔵") { tryAll({ go(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }) },
                Shortcut("Ljud", "🔊") { tryAll({ go(Intent(Settings.ACTION_SOUND_SETTINGS)) }) },
            ),
        ),
    )
}

private const val MAPS = "com.google.android.apps.maps"
private val CLOCKS = arrayOf("com.google.android.deskclock", "com.sec.android.app.clockpackage", "com.android.deskclock")
private val CALENDARS = arrayOf("com.google.android.calendar", "com.samsung.android.calendar")
private const val DAY = 24L * 60 * 60 * 1000

// --- Hjälpfunktioner -------------------------------------------------------

/** Startar en aktivitet. Returnerar false om ingen app kan hantera den. */
fun Context.go(intent: Intent): Boolean = try {
    startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (e: ActivityNotFoundException) {
    false
}

/** Öppnar den första installerade appen av [packages]. */
fun Context.openPackage(vararg packages: String): Boolean =
    packages.any { p -> packageManager.getLaunchIntentForPackage(p)?.let { go(it) } ?: false }

/** Provar alternativen i tur och ordning; säger till om inget fungerade. */
fun Context.tryAll(vararg attempts: () -> Boolean) {
    if (attempts.none { it() }) {
        Toast.makeText(this, "Hittade ingen app för det här", Toast.LENGTH_SHORT).show()
    }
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
