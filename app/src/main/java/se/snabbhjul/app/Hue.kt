package se.snabbhjul.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.pow

/**
 * Styr Philips Hue via bryggan i hemnätverket (Hues lokala API).
 *
 * En Hue-genväg sparas som texten "rum|åtgärd|värde|rumsnamn",
 * t.ex. "3|color|FF0000|Vardagsrum" eller "0|toggle||Alla lampor".
 */
object Hue {
    private const val IP = "hue_ip"
    private const val USER = "hue_user"

    class Op(val label: String, val emoji: String, val op: String, val arg: String)

    val ops = listOf(
        Op("Av/på", "💡", "toggle", ""),
        Op("Tänd", "🔆", "on", ""),
        Op("Släck", "🌑", "off", ""),
        Op("Varmvitt", "🕯️", "ct", "454"),
        Op("Neutralt", "☀️", "ct", "333"),
        Op("Kallvitt", "❄️", "ct", "200"),
        Op("Röd", "🔴", "color", "FF0000"),
        Op("Orange", "🟠", "color", "FF7A00"),
        Op("Gul", "🟡", "color", "FFD000"),
        Op("Grön", "🟢", "color", "00FF40"),
        Op("Blå", "🔵", "color", "0040FF"),
        Op("Lila", "🟣", "color", "8000FF"),
        Op("Rosa", "🌸", "color", "FF3C96"),
        Op("Dämpat 30 %", "🌙", "bri", "77"),
        Op("Fullt ljus", "💯", "bri", "254"),
    )

    /** Standardgenvägarna när man lägger till ett helt Hue-rum i hjulet. */
    val roomDefaults = listOf("toggle", "454", "77", "FF0000", "0040FF")

    fun shortcut(roomId: String, roomName: String, op: Op) =
        ShortcutCfg(op.label, op.emoji, Act("hue", listOf(roomId, op.op, op.arg, roomName).joinToString("|")))

    fun describe(value: String): String {
        val p = value.split("|")
        return p.getOrNull(3)?.takeIf { it.isNotEmpty() } ?: "rum ${p.getOrNull(0) ?: "?"}"
    }

    fun paired(c: Context) = c.prefs.getString(IP, null) != null && c.prefs.getString(USER, null) != null

    fun save(c: Context, ip: String, user: String) {
        c.prefs.edit().putString(IP, ip).putString(USER, user).apply()
    }

    fun forget(c: Context) {
        c.prefs.edit().remove(IP).remove(USER).apply()
    }

    private fun base(c: Context) = "http://${c.prefs.getString(IP, "")}/api/${c.prefs.getString(USER, "")}"

    private fun http(method: String, url: String, body: String? = null): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 4000
            conn.readTimeout = 6000
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    /** Bryggan svarar med en lista med "error" när något är fel. */
    private fun obj(text: String): JSONObject {
        if (text.trimStart().startsWith("[")) throw IOException(errorOf(text) ?: "Oväntat svar från bryggan")
        return JSONObject(text)
    }

    private fun errorOf(text: String): String? = runCatching {
        val a = JSONArray(text)
        (0 until a.length()).firstNotNullOfOrNull { a.getJSONObject(it).optJSONObject("error")?.optString("description") }
    }.getOrNull()

    /** Hittar bryggor i nätverket via Hues egen söktjänst. */
    fun discover(): List<String> {
        val a = JSONArray(http("GET", "https://discovery.meethue.com"))
        return (0 until a.length()).map { a.getJSONObject(it).getString("internalipaddress") }
    }

    /** Ber bryggan om en nyckel. null = knappen på bryggan är inte tryckt än. */
    fun tryPair(ip: String): String? {
        val a = JSONArray(http("POST", "http://$ip/api", """{"devicetype":"snabbhjul#android"}"""))
        val o = a.getJSONObject(0)
        o.optJSONObject("success")?.let { return it.getString("username") }
        val err = o.optJSONObject("error")
        if (err?.optInt("type") == 101) return null
        throw IOException(err?.optString("description") ?: "Oväntat svar från bryggan")
    }

    /** Rum och zoner, med "Alla lampor" först. */
    fun rooms(c: Context): List<Pair<String, String>> {
        val o = obj(http("GET", "${base(c)}/groups"))
        val list = o.keys().asSequence()
            .map { it to o.getJSONObject(it) }
            .filter { it.second.optString("type") in setOf("Room", "Zone", "LightGroup") }
            .map { it.first to it.second.optString("name", "Rum ${it.first}") }
            .sortedBy { it.second.lowercase() }
            .toList()
        return listOf("0" to "Alla lampor") + list
    }

    /** Scener för ett rum (alla scener för "Alla lampor"). */
    fun scenes(c: Context, roomId: String): List<Pair<String, String>> {
        val o = obj(http("GET", "${base(c)}/scenes"))
        return o.keys().asSequence()
            .map { it to o.getJSONObject(it) }
            .filter { roomId == "0" || it.second.optString("group") == roomId }
            .map { it.first to it.second.optString("name", "Scen") }
            .distinctBy { it.second }
            .sortedBy { it.second.lowercase() }
            .toList()
    }

    fun run(c: Context, value: String) {
        val p = value.split("|")
        val room = p.getOrElse(0) { "0" }
        val op = p.getOrElse(1) { "toggle" }
        val arg = p.getOrElse(2) { "" }
        val body = when (op) {
            "on" -> JSONObject().put("on", true)
            "off" -> JSONObject().put("on", false)
            "toggle" -> {
                val st = obj(http("GET", "${base(c)}/groups/$room"))
                JSONObject().put("on", !st.getJSONObject("state").optBoolean("any_on"))
            }
            "ct" -> JSONObject().put("on", true).put("ct", arg.toInt()).put("bri", 254)
            "color" -> {
                val (x, y) = rgbToXy(Color.parseColor("#$arg"))
                JSONObject().put("on", true).put("xy", JSONArray().put(x).put(y)).put("bri", 254)
            }
            "bri" -> JSONObject().put("on", true).put("bri", arg.toInt())
            "scene" -> JSONObject().put("scene", arg)
            else -> throw IOException("Okänd Hue-åtgärd")
        }
        val res = http("PUT", "${base(c)}/groups/$room/action", body.toString())
        errorOf(res)?.let { throw IOException(it) }
    }

    /** Kör i bakgrunden; visar ett meddelande bara om något går fel. */
    fun runAsync(c: Context, value: String) {
        val app = c.applicationContext
        if (!paired(app)) {
            Toast.makeText(app, "Hue är inte anslutet. Anslut i Snabbhjul.", Toast.LENGTH_LONG).show()
            return
        }
        Thread {
            try {
                run(app, value)
            } catch (e: Exception) {
                Handler(Looper.getMainLooper()).post {
                    Toast.makeText(app, "Hue: ${e.message ?: "bryggan svarade inte"}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    /** sRGB-färg → Hues xy-färgrymd. */
    private fun rgbToXy(color: Int): Pair<Double, Double> {
        fun lin(v: Int): Double {
            val f = v / 255.0
            return if (f > 0.04045) ((f + 0.055) / 1.055).pow(2.4) else f / 12.92
        }
        val r = lin(Color.red(color)); val g = lin(Color.green(color)); val b = lin(Color.blue(color))
        val x = r * 0.664511 + g * 0.154324 + b * 0.162028
        val y = r * 0.283881 + g * 0.668433 + b * 0.047685
        val z = r * 0.000088 + g * 0.072310 + b * 0.986039
        val sum = x + y + z
        return if (sum == 0.0) 0.3227 to 0.329 else (x / sum) to (y / sum)
    }
}

// --- Skärmflöden för Hue ----------------------------------------------------

/** Kör [work] i bakgrunden med en "vänta"-ruta, och sedan [done] på skärmen. */
fun <T> Activity.bg(message: String, work: () -> T, done: (T) -> Unit, failed: ((Throwable) -> Unit)? = null) {
    val d = AlertDialog.Builder(this).setMessage(message).setCancelable(false).show()
    Thread {
        val r = runCatching(work)
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            d.dismiss()
            r.fold(done) { e ->
                if (failed != null) failed(e)
                else Toast.makeText(this, "Något gick fel: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }.start()
}

/** Ser till att Hue är anslutet och kör sedan [then]. */
fun Activity.hueEnsurePaired(then: () -> Unit) {
    if (Hue.paired(this)) then() else huePair(then)
}

fun Activity.huePair(then: () -> Unit) {
    AlertDialog.Builder(this)
        .setTitle("Anslut till Philips Hue")
        .setMessage(
            "1. Se till att telefonen är på samma wifi som Hue-bryggan.\n" +
                "2. Tryck på den runda knappen ovanpå bryggan.\n" +
                "3. Tryck på Anslut här inom 30 sekunder."
        )
        .setPositiveButton("Anslut") { _, _ ->
            bg("Letar efter Hue-bryggan…", { Hue.discover() }, { ips ->
                if (ips.isEmpty()) hueManualIp(then) else huePairAt(ips.first(), then)
            }, { hueManualIp(then) })
        }
        .setNeutralButton("Ange IP själv") { _, _ -> hueManualIp(then) }
        .setNegativeButton("Avbryt", null)
        .show()
}

private fun Activity.hueManualIp(then: () -> Unit) {
    val field = input("t.ex. 192.168.1.20", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
    formDialog("Hue-bryggans IP-adress", listOf(field)) { (ip) ->
        if (ip.isNotBlank()) huePairAt(ip.trim(), then)
    }
    Toast.makeText(this, "Hittade ingen brygga automatiskt. Adressen står i Hue-appen under Inställningar → Bryggor.", Toast.LENGTH_LONG).show()
}

private fun Activity.huePairAt(ip: String, then: () -> Unit) {
    bg("Ansluter… Tryck på knappen på bryggan om du inte redan gjort det.", {
        var user: String? = null
        for (i in 0 until 15) {
            user = Hue.tryPair(ip)
            if (user != null) break
            Thread.sleep(2000)
        }
        user
    }, { user ->
        if (user == null) {
            Toast.makeText(this, "Knappen på bryggan trycktes inte. Försök igen.", Toast.LENGTH_LONG).show()
        } else {
            Hue.save(this, ip, user)
            Toast.makeText(this, "Ansluten till Hue", Toast.LENGTH_SHORT).show()
            then()
        }
    })
}

fun Activity.huePickRoom(onPick: (id: String, name: String) -> Unit) {
    bg("Hämtar rum från Hue…", { Hue.rooms(this) }, { rooms ->
        AlertDialog.Builder(this)
            .setTitle("Välj rum")
            .setItems(rooms.map { it.second }.toTypedArray()) { _, w -> onPick(rooms[w].first, rooms[w].second) }
            .setNeutralButton("Koppla från Hue") { _, _ -> Hue.forget(this) }
            .setNegativeButton("Avbryt", null)
            .show()
    })
}

/** Låter användaren välja rum och vad som ska hända, och ger tillbaka genvägen. */
fun Activity.huePickShortcut(onPick: (ShortcutCfg) -> Unit) = hueEnsurePaired {
    huePickRoom { id, name ->
        val labels = Hue.ops.map { "${it.emoji}   ${it.label}" } + "🎬   Scen…"
        AlertDialog.Builder(this)
            .setTitle(name)
            .setItems(labels.toTypedArray()) { _, w ->
                if (w < Hue.ops.size) onPick(Hue.shortcut(id, name, Hue.ops[w]))
                else bg("Hämtar scener…", { Hue.scenes(this, id) }, { scenes ->
                    if (scenes.isEmpty()) {
                        Toast.makeText(this, "Inga scener i $name", Toast.LENGTH_SHORT).show()
                    } else {
                        AlertDialog.Builder(this)
                            .setTitle("Scener i $name")
                            .setItems(scenes.map { it.second }.toTypedArray()) { _, s ->
                                onPick(Hue.shortcut(id, name, Hue.Op(scenes[s].second, "🎬", "scene", scenes[s].first)))
                            }
                            .setNegativeButton("Avbryt", null)
                            .show()
                    }
                })
            }
            .setNegativeButton("Avbryt", null)
            .show()
    }
}
