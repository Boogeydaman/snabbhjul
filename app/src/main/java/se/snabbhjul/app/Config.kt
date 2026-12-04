package se.snabbhjul.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject

/** Vad en genväg gör. [type] är t.ex. "std" (färdig genväg), "call", "nav", "link" eller "app". */
class Act(val type: String, val value: String = "")

/** En genväg i ytterringen. */
class ShortcutCfg(var label: String, var emoji: String, var act: Act)

/**
 * En plats i hjulet. Har den ett [pkg] öppnas den appen när man släpper på den;
 * utan [pkg] är den en grupp som bara samlar genvägar.
 * Tom [emoji] betyder att appens egen ikon visas.
 */
class ItemCfg(
    var label: String,
    var pkg: String,
    var emoji: String,
    val shortcuts: MutableList<ShortcutCfg> = mutableListOf(),
) {
    val isGroup get() = pkg.isEmpty()
}

/** Sparar och läser hjulets innehåll. */
object Config {
    const val MAX_ITEMS = 8
    const val MAX_SHORTCUTS = 5
    private const val KEY = "wheel_v1"

    fun load(c: Context): MutableList<ItemCfg> {
        val s = c.prefs.getString(KEY, null)
        if (s != null) {
            try { return parse(s) } catch (e: Exception) { /* trasig data: börja om */ }
        }
        return defaults(c).also { save(c, it) }
    }

    fun save(c: Context, items: List<ItemCfg>) {
        c.prefs.edit().putString(KEY, toJson(items)).apply()
    }

    fun reset(c: Context): MutableList<ItemCfg> = defaults(c).also { save(c, it) }

    private fun toJson(items: List<ItemCfg>): String {
        val arr = JSONArray()
        for (it in items) {
            val subs = JSONArray()
            for (s in it.shortcuts) {
                subs.put(JSONObject()
                    .put("label", s.label).put("emoji", s.emoji)
                    .put("type", s.act.type).put("value", s.act.value))
            }
            arr.put(JSONObject()
                .put("label", it.label).put("pkg", it.pkg).put("emoji", it.emoji)
                .put("shortcuts", subs))
        }
        return arr.toString()
    }

    private fun parse(s: String): MutableList<ItemCfg> {
        val arr = JSONArray(s)
        return MutableList(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            val subs = o.getJSONArray("shortcuts")
            ItemCfg(
                o.getString("label"), o.optString("pkg"), o.optString("emoji"),
                MutableList(subs.length()) { j ->
                    val so = subs.getJSONObject(j)
                    ShortcutCfg(so.getString("label"), so.optString("emoji"),
                        Act(so.getString("type"), so.optString("value")))
                },
            )
        }
    }

    /** Standardhjulet, anpassat efter vilka appar som finns på telefonen. */
    fun defaults(c: Context): MutableList<ItemCfg> {
        val pm = c.packageManager
        fun installed(vararg p: String) = p.firstOrNull { pm.getLaunchIntentForPackage(it) != null }
        fun resolves(i: Intent) = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
            ?.takeIf { it != "android" && pm.getLaunchIntentForPackage(it) != null }

        val out = mutableListOf<ItemCfg>()
        fun add(label: String, emoji: String, pkg: String?, vararg ids: String) {
            val subs = ids.mapNotNull { Presets.byId[it]?.toShortcut() }.toMutableList()
            out += ItemCfg(label, pkg ?: "", if (pkg == null) emoji else "", subs)
        }

        add("Klocka", "⏰", installed(*CLOCKS) ?: resolves(Intent(AlarmClock.ACTION_SHOW_ALARMS)),
            "alarms", "set_alarm", "timers", "timer5")
        installed(MAPS)?.let { add("Maps", "🗺️", it, "nav_home", "nav_work", "gas", "food") }
        add("Kalender", "📅", installed(*CALENDARS), "cal_today", "cal_tomorrow", "cal_new")
        add("Kamera", "📷", resolves(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),
            "photo", "video", "gallery")
        add("Telefon", "📞", resolves(Intent(Intent.ACTION_DIAL)), "dial", "calllog", "contacts", "sms_app")
        add("Inställn.", "⚙️", resolves(Intent(Settings.ACTION_SETTINGS)), "torch", "wifi", "bluetooth", "sound")
        return out
    }
}
