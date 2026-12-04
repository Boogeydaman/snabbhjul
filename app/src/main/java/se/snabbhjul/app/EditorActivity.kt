package se.snabbhjul.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.Toast
import java.util.Collections

/** Listan över vad som ligger i hjulet. */
class EditorActivity : Activity() {

    private lateinit var list: LinearLayout
    private var items = mutableListOf<ItemCfg>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = screen("Redigera hjulet")
        root.addView(label(
            "Tryck på en app för att ändra namn, ikon och genvägar. Pilarna flyttar den " +
                "i hjulet; den översta hamnar rakt upp. Högst ${Config.MAX_ITEMS} platser.",
            15f, Ui.MUTED,
        ))
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dpx(8), 0, dpx(8))
        }
        root.addView(list)
        root.addView(button("+ Lägg till app") { addApp() })
        root.addView(button("+ Lägg till grupp (bara genvägar)") { addGroup() })
        root.addView(button("+ Lägg till Philips Hue-rum") { addHueRoom() })
        root.addView(button("Återställ standardhjulet") {
            confirm("Återställa hjulet?", "Dina ändringar försvinner.", "Återställ") {
                items = Config.reset(this)
                render()
            }
        })
    }

    override fun onResume() {
        super.onResume()
        items = Config.load(this)
        render()
    }

    private fun save() = Config.save(this, items)

    private fun render() {
        list.removeAllViews()
        if (items.isEmpty()) list.addView(label("Hjulet är tomt. Lägg till en app.", 15f, Ui.MUTED))
        items.forEachIndexed { i, it ->
            val n = it.shortcuts.size
            val sub = (if (it.isGroup) "Grupp · " else "") + (if (n == 1) "1 genväg" else "$n genvägar")
            list.addView(row(
                iconView(it.pkg, it.emoji), it.label, sub,
                onClick = { open(i) },
                onUp = if (i > 0) ({ move(i, -1) }) else null,
                onDown = if (i < items.lastIndex) ({ move(i, 1) }) else null,
            ))
        }
    }

    private fun move(i: Int, d: Int) {
        Collections.swap(items, i, i + d)
        save()
        render()
    }

    private fun open(i: Int) = startActivity(Intent(this, ItemEditorActivity::class.java).putExtra("i", i))

    private fun full(): Boolean {
        if (items.size < Config.MAX_ITEMS) return false
        Toast.makeText(this, "Hjulet är fullt (${Config.MAX_ITEMS} platser)", Toast.LENGTH_SHORT).show()
        return true
    }

    private fun addApp() {
        if (full()) return
        AppPicker.show(this) { pkg, name ->
            val subs = Presets.suggestFor(pkg).take(Config.MAX_SHORTCUTS).map { it.toShortcut() }
            items += ItemCfg(name, pkg, "", subs.toMutableList())
            save()
            open(items.lastIndex)
        }
    }

    private fun addHueRoom() {
        if (full()) return
        hueEnsurePaired {
            huePickRoom { id, name ->
                val subs = Hue.ops
                    .filter { it.op in Hue.roomDefaults || it.arg in Hue.roomDefaults }
                    .map { Hue.shortcut(id, name, it) }
                items += ItemCfg(name, "", "💡", subs.toMutableList())
                save()
                open(items.lastIndex)
            }
        }
    }

    private fun addGroup() {
        if (full()) return
        formDialog("Ny grupp", listOf(input("Namn, t.ex. Spel"), input("Emoji, t.ex. 🎮"))) { (name, emoji) ->
            items += ItemCfg(name.trim().ifEmpty { "Grupp" }, "", firstGrapheme(emoji).ifEmpty { "⭐" })
            save()
            open(items.lastIndex)
        }
    }
}
