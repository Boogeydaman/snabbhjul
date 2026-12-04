package se.snabbhjul.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.text.InputType
import android.view.KeyEvent

const val MAPS = "com.google.android.apps.maps"
val CLOCKS = arrayOf("com.google.android.deskclock", "com.sec.android.app.clockpackage", "com.android.deskclock")
val CALENDARS = arrayOf("com.google.android.calendar", "com.samsung.android.calendar")
private const val DAY = 24L * 60 * 60 * 1000

/**
 * En färdig genväg.
 * [keywords] avgör vilka appar den föreslås för (delar av paketnamnet).
 * [run] får paketnamnet på appen den ligger under (tomt i en grupp), så att
 * t.ex. "Nytt mejl" öppnas i just den mejlappen.
 */
class Preset(
    val id: String,
    val label: String,
    val emoji: String,
    val cat: String,
    val keywords: List<String>,
    val run: Context.(pkg: String) -> Boolean,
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
    private val mail = listOf("gm", "mail", "outlook")
    private val music = listOf("spotify", "music", "soundcloud", "podcast", "tidal", "deezer")
    private val spotify = listOf("spotify")
    private val youtube = listOf("youtube")
    private val web = listOf("chrome", "browser", "firefox", "opera", "edge", "brave", "sbrowser")
    private val google = listOf("googlequicksearchbox")
    private val settings = listOf("settings")
    private val none = emptyList<String>()

    val categories = listOf(
        "Snabbkontroller", "Klocka", "Kalender", "Karta", "Kamera och bilder",
        "Telefon och meddelanden", "Mejl", "Musik och video", "Webb och sök", "Inställningar",
    )

    val all = listOf(
        // Snabbkontroller: gör något direkt utan att öppna en app
        Preset("torch", "Ficklampa", "🔦", "Snabbkontroller", settings) { Torch.toggle(this) },
        Preset("play_pause", "Spela/paus", "⏯️", "Snabbkontroller", music + youtube) { mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) },
        Preset("next", "Nästa", "⏭️", "Snabbkontroller", music) { mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) },
        Preset("prev", "Föregående", "⏮️", "Snabbkontroller", music) { mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) },
        Preset("vol_up", "Volym upp", "🔊", "Snabbkontroller", none) { volume(AudioManager.ADJUST_RAISE) },
        Preset("vol_down", "Volym ner", "🔉", "Snabbkontroller", none) { volume(AudioManager.ADJUST_LOWER) },
        Preset("vibrate", "Ljud/vibration", "📳", "Snabbkontroller", none) { toggleVibrate() },

        Preset("alarms", "Alarm", "🔔", "Klocka", clock) { go(Intent(AlarmClock.ACTION_SHOW_ALARMS)) },
        Preset("set_alarm", "Nytt alarm", "➕", "Klocka", clock) { go(Intent(AlarmClock.ACTION_SET_ALARM)) },
        Preset("timers", "Timer", "⏲️", "Klocka", clock) { go(Intent(AlarmClock.ACTION_SHOW_TIMERS)) },
        Preset("timer1", "1 min", "⏱️", "Klocka", none) { timer(1) },
        Preset("timer5", "5 min", "⏱️", "Klocka", clock) { timer(5) },
        Preset("timer10", "10 min", "⏱️", "Klocka", none) { timer(10) },
        Preset("timer25", "25 min", "🍅", "Klocka", none) { timer(25) },

        Preset("cal_today", "Idag", "📅", "Kalender", cal) { calendarAt(System.currentTimeMillis()) },
        Preset("cal_tomorrow", "Imorgon", "➡️", "Kalender", cal) { calendarAt(System.currentTimeMillis() + DAY) },
        Preset("cal_new", "Ny händelse", "➕", "Kalender", cal) {
            go(Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI))
        },

        Preset("nav_home", "Hem", "🏠", "Karta", maps) { maps("google.navigation:q=Home") },
        Preset("nav_work", "Jobb", "💼", "Karta", maps) { maps("google.navigation:q=Work") },
        Preset("walk_home", "Gå hem", "🚶", "Karta", none) { maps("google.navigation:q=Home&mode=w") },
        Preset("transit_home", "Buss/tåg hem", "🚌", "Karta", none) {
            maps("https://www.google.com/maps/dir/?api=1&destination=Home&travelmode=transit")
        },
        Preset("gas", "Bensin", "⛽", "Karta", maps) { mapSearch("bensinstation") },
        Preset("charge", "Laddstation", "🔌", "Karta", none) { mapSearch("laddstation") },
        Preset("food", "Mat nära", "🍽️", "Karta", maps) { mapSearch("restaurang") },
        Preset("grocery", "Matbutik", "🛒", "Karta", none) { mapSearch("matbutik") },
        Preset("pharmacy", "Apotek", "💊", "Karta", none) { mapSearch("apotek") },
        Preset("parking", "Parkering", "🅿️", "Karta", none) { mapSearch("parkering") },

        Preset("photo", "Foto", "📸", "Kamera och bilder", cam) { go(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) },
        Preset("selfie", "Selfie", "🤳", "Kamera och bilder", cam) {
            go(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                .putExtra("android.intent.extras.CAMERA_FACING", 1)
                .putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
                .putExtra("android.intent.extra.USE_FRONT_CAMERA", true))
        },
        Preset("video", "Video", "🎥", "Kamera och bilder", cam) { go(Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA)) },
        Preset("gallery", "Bilder", "🖼️", "Kamera och bilder", cam + photos) {
            openPackage("com.google.android.apps.photos") ||
                go(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY))
        },

        Preset("dial", "Knappsats", "☎️", "Telefon och meddelanden", phone) { go(Intent(Intent.ACTION_DIAL)) },
        Preset("calllog", "Senaste", "🕘", "Telefon och meddelanden", phone) {
            go(Intent(Intent.ACTION_VIEW, CallLog.Calls.CONTENT_URI))
        },
        Preset("contacts", "Kontakter", "👤", "Telefon och meddelanden", phone) {
            go(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI))
        },
        Preset("new_contact", "Ny kontakt", "➕", "Telefon och meddelanden", none) {
            go(Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI))
        },
        Preset("sms_app", "SMS", "💬", "Telefon och meddelanden", phone + msg) {
            go(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING))
        },

        Preset("mail_new", "Nytt mejl", "✉️", "Mejl", mail) { pkg ->
            val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
            (pkg.isNotEmpty() && go(Intent(i).setPackage(pkg))) || go(i)
        },
        Preset("mail_app", "Mejlappen", "📥", "Mejl", none) {
            go(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL))
        },

        Preset("spotify_search", "Sök", "🔍", "Musik och video", spotify) {
            go(Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search")).setPackage("com.spotify.music"))
        },
        Preset("spotify_liked", "Gillade låtar", "💚", "Musik och video", spotify) {
            go(Intent(Intent.ACTION_VIEW, Uri.parse("spotify:collection:tracks")).setPackage("com.spotify.music"))
        },
        Preset("spotify_library", "Bibliotek", "📚", "Musik och video", spotify) {
            go(Intent(Intent.ACTION_VIEW, Uri.parse("spotify:collection")).setPackage("com.spotify.music"))
        },
        Preset("yt_search", "Sök", "🔍", "Musik och video", youtube) {
            go(Intent(Intent.ACTION_SEARCH).setPackage("com.google.android.youtube").putExtra("query", ""))
        },
        Preset("yt_subs", "Prenumerationer", "📺", "Musik och video", youtube) {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/feed/subscriptions"))
            go(Intent(i).setPackage("com.google.android.youtube")) || go(i)
        },
        Preset("music_app", "Musikappen", "🎵", "Musik och video", none) {
            go(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC))
        },

        Preset("google_search", "Sök", "🔍", "Webb och sök", google) {
            go(Intent("android.search.action.GLOBAL_SEARCH"))
        },
        Preset("assistant", "Assistent", "🎙️", "Webb och sök", google) { go(Intent(Intent.ACTION_VOICE_COMMAND)) },
        Preset("new_tab", "Google", "🌐", "Webb och sök", web) { pkg ->
            val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))
            (pkg.isNotEmpty() && go(Intent(i).setPackage(pkg))) || go(i)
        },
        Preset("browser", "Webbläsaren", "🧭", "Webb och sök", none) {
            go(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER))
        },
        Preset("calculator", "Miniräknare", "🧮", "Webb och sök", none) {
            go(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR))
        },

        Preset("internet", "Internet", "🌐", "Inställningar", settings) {
            if (Build.VERSION.SDK_INT >= 29) go(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
            else go(Intent(Settings.ACTION_WIRELESS_SETTINGS))
        },
        Preset("wifi", "Wi‑Fi", "📶", "Inställningar", settings) { go(Intent(Settings.ACTION_WIFI_SETTINGS)) },
        Preset("bluetooth", "Bluetooth", "🔵", "Inställningar", settings) { go(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
        Preset("data", "Mobildata", "📱", "Inställningar", none) {
            go(Intent(Settings.ACTION_DATA_USAGE_SETTINGS)) || go(Intent(Settings.ACTION_WIRELESS_SETTINGS))
        },
        Preset("airplane", "Flygläge", "✈️", "Inställningar", none) { go(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)) },
        Preset("location", "Plats", "📍", "Inställningar", none) { go(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
        Preset("nfc", "NFC", "📲", "Inställningar", none) { go(Intent(Settings.ACTION_NFC_SETTINGS)) },
        Preset("sound", "Ljud", "🔊", "Inställningar", settings) {
            if (Build.VERSION.SDK_INT >= 29) go(Intent(Settings.Panel.ACTION_VOLUME))
            else go(Intent(Settings.ACTION_SOUND_SETTINGS))
        },
        Preset("dnd", "Stör ej", "🌙", "Inställningar", none) { go(Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS)) },
        Preset("display", "Skärm", "🔆", "Inställningar", none) { go(Intent(Settings.ACTION_DISPLAY_SETTINGS)) },
        Preset("battery", "Batteri", "🔋", "Inställningar", none) { go(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) },
        Preset("storage", "Lagring", "💾", "Inställningar", none) { go(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) },
        Preset("apps", "Appar", "🧩", "Inställningar", none) { go(Intent(Settings.ACTION_APPLICATION_SETTINGS)) },
        Preset("accessibility", "Tillgänglighet", "♿", "Inställningar", none) {
            go(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        },
        Preset("date", "Datum och tid", "🕰️", "Inställningar", none) { go(Intent(Settings.ACTION_DATE_SETTINGS)) },
        Preset("app_info", "Appinfo", "ℹ️", "Inställningar", none) { pkg ->
            pkg.isNotEmpty() && go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
        },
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
            CustomKind("whatsapp", "WhatsApp-chatt", "🟢", "Telefonnummer", InputType.TYPE_CLASS_PHONE),
            CustomKind("mail", "Mejla en adress", "✉️", "Mejladress",
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS),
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
    /**
     * Kör en genväg. [pkg] är appen genvägen ligger under (tomt i en grupp).
     * Returnerar false om ingen app kunde ta hand om den.
     */
    fun run(c: Context, act: Act, pkg: String = ""): Boolean = with(c) {
        val v = act.value.trim()
        when (act.type) {
            "std" -> Presets.byId[v]?.run?.invoke(this, pkg) ?: false
            "app" -> openPackage(v)
            "call" -> go(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(v))))
            "sms" -> go(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(v))))
            "whatsapp" -> {
                val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + waNumber(v)))
                go(Intent(i).setPackage("com.whatsapp")) || go(i)
            }
            "mail" -> go(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + v)))
            "nav" -> maps("google.navigation:q=" + Uri.encode(v))
            "search" -> mapSearch(v)
            "link" -> go(Intent(Intent.ACTION_VIEW, Uri.parse(if (v.contains(":")) v else "https://$v")))
            "hue" -> { Hue.runAsync(this, v); true }
            else -> false
        }
    }

    /** Kort beskrivning för redigeraren. */
    fun describe(c: Context, act: Act): String = when (act.type) {
        "std" -> Presets.byId[act.value]?.cat ?: "Färdig genväg"
        "app" -> "Öppnar " + c.appName(act.value)
        "call" -> "Ringer " + act.value
        "sms" -> "SMS till " + act.value
        "whatsapp" -> "WhatsApp till " + act.value
        "mail" -> "Mejl till " + act.value
        "nav" -> "Navigerar till " + act.value
        "search" -> "Söker efter " + act.value
        "link" -> act.value
        "hue" -> "Philips Hue · " + Hue.describe(act.value)
        else -> ""
    }

    /** 070-123 45 67 → 46701234567 (svenskt nummer om ingen landskod anges). */
    private fun waNumber(v: String): String {
        var d = v.filter { it.isDigit() || it == '+' }
        d = when {
            d.startsWith("+") -> d.drop(1)
            d.startsWith("00") -> d.drop(2)
            d.startsWith("0") -> "46" + d.drop(1)
            else -> d
        }
        return d.filter { it.isDigit() }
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

private fun Context.mapSearch(q: String) = maps("geo:0,0?q=" + Uri.encode(q))

private fun Context.timer(minutes: Int) = go(
    Intent(AlarmClock.ACTION_SET_TIMER)
        .putExtra(AlarmClock.EXTRA_LENGTH, minutes * 60)
        .putExtra(AlarmClock.EXTRA_MESSAGE, "Snabbtimer $minutes min")
        .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
)

private fun Context.calendarAt(millis: Long): Boolean = go(
    Intent(
        Intent.ACTION_VIEW,
        CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(millis.toString()).build(),
    )
)

/** Skickar en mediaknapp (spela/paus, nästa …) till den app som spelar. */
private fun Context.mediaKey(code: Int): Boolean {
    val am = getSystemService(AudioManager::class.java)
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    return true
}

private fun Context.volume(direction: Int): Boolean {
    getSystemService(AudioManager::class.java)
        .adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
    return true
}

/** Växlar mellan ljud och vibration. */
private fun Context.toggleVibrate(): Boolean = try {
    val am = getSystemService(AudioManager::class.java)
    am.ringerMode = if (am.ringerMode == AudioManager.RINGER_MODE_NORMAL) AudioManager.RINGER_MODE_VIBRATE
    else AudioManager.RINGER_MODE_NORMAL
    true
} catch (e: SecurityException) {
    // Kräver ibland Stör ej-behörighet; öppna ljudinställningarna i stället.
    go(Intent(Settings.ACTION_SOUND_SETTINGS))
}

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
