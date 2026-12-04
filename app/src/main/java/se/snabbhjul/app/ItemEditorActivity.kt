package se.snabbhjul.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.widget.LinearLayout
import android.widget.Toast
import java.util.Collections

/** Ändra en plats i hjulet: namn, ikon, app och genvägar. */
class ItemEditorActivity : Activity() {

    private var items = mutableListOf<ItemCfg>()
    private var idx = 0
    private val item get() = items[idx]
    private lateinit var body: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        idx = intent.getIntExtra("i", 0)
        body = screen("Ändra")
    }

    override fun onResume() {
        super.onResume()
        items = Config.load(this)
        if (idx !in items.indices) { finish(); return }
        render()
    }

    private fun save() = Config.save(this, items)

    private fun render() {
        // Behåll rubriken (första vyn), bygg om resten
        while (body.childCount > 1) body.removeViewAt(1)

        body.addView(label("Namn i hjulet", 14f, Ui.MUTED))
        body.addView(input("Namn", item.label).apply {
            onChange { item.label = it.trim().ifEmpty { "?" }; save() }
        })

        body.addView(label(if (item.isGroup) "Emoji" else "Egen emoji (lämna tomt för appens ikon)", 14f, Ui.MUTED))
        body.addView(input("Emoji", item.emoji).apply {
            onChange { item.emoji = firstGrapheme(it); save() }
        })

        if (item.isGroup) {
            body.addView(label("Det här är en grupp. Den öppnar ingen app själv; dra ut till en genväg.", 14f, Ui.MUTED))
        } else {
            body.addView(row(iconView(item.pkg, ""), "Öppnar " + appName(item.pkg), "Tryck för att byta app", onClick = {
                AppPicker.show(this) { pkg, name ->
                    item.pkg = pkg
                    if (item.label.isBlank() || item.label == "?") item.label = name
                    save()
                    render()
                }
            }))
        }

        body.addView(label("Genvägar (dra vidare utåt i hjulet)", 20f, bold = true).apply {
            setPadding(0, dpx(20), 0, dpx(8))
        })
        if (item.shortcuts.isEmpty()) body.addView(label("Inga genvägar än.", 15f, Ui.MUTED))
        item.shortcuts.forEachIndexed { k, s ->
            body.addView(row(
                iconView("", s.emoji, 36), s.label, Actions.describe(this, s.act),
                onClick = { editShortcut(k) },
                onUp = if (k > 0) ({ moveShortcut(k, -1) }) else null,
                onDown = if (k < item.shortcuts.lastIndex) ({ moveShortcut(k, 1) }) else null,
                onDelete = { item.shortcuts.removeAt(k); save(); render() },
            ))
        }
        body.addView(button("+ Lägg till genväg") { addShortcut() })

        body.addView(button("Ta bort ur hjulet") {
            confirm("Ta bort ${item.label}?", "Den försvinner ur hjulet tillsammans med sina genvägar.", "Ta bort") {
                items.removeAt(idx)
                save()
                finish()
            }
        }.apply { (layoutParams as? LinearLayout.LayoutParams)?.topMargin = dpx(24) })
    }

    private fun moveShortcut(k: Int, d: Int) {
        Collections.swap(item.shortcuts, k, k + d)
        save()
        render()
    }

    private fun addSc(s: ShortcutCfg) {
        item.shortcuts += s
        save()
        render()
    }

    private fun addShortcut() {
        if (item.shortcuts.size >= Config.MAX_SHORTCUTS) {
            Toast.makeText(this, "Högst ${Config.MAX_SHORTCUTS} genvägar per app", Toast.LENGTH_SHORT).show()
            return
        }
        val have = item.shortcuts.filter { it.act.type == "std" }.map { it.act.value }.toSet()
        val entries = mutableListOf<Pair<String, () -> Unit>>()
        Presets.suggestFor(item.pkg).filter { it.id !in have }.forEach { p ->
            entries += "${p.emoji}   ${p.label}" to { addSc(p.toShortcut()) }
        }
        entries += "📋   Fler färdiga genvägar…" to { pickCategory(have) }
        entries += "💡   Philips Hue…" to { huePickShortcut { addSc(it) } }
        CustomKind.all.forEach { k -> entries += "${k.emoji}   ${k.title}…" to { customDialog(k) } }
        entries += "📱   Öppna en annan app…" to {
            AppPicker.show(this) { pkg, name -> addSc(ShortcutCfg(name, "📱", Act("app", pkg))) }
        }
        AlertDialog.Builder(this)
            .setTitle("Lägg till genväg")
            .setItems(entries.map { it.first }.toTypedArray()) { _, w -> entries[w].second() }
            .setNegativeButton("Avbryt", null)
            .show()
    }

    private fun pickCategory(have: Set<String>) {
        val cats = Presets.categories
        AlertDialog.Builder(this)
            .setTitle("Färdiga genvägar")
            .setItems(cats.toTypedArray()) { _, w -> pickPreset(cats[w], have) }
            .setNegativeButton("Avbryt", null)
            .show()
    }

    private fun pickPreset(cat: String, have: Set<String>) {
        val list = Presets.all.filter { it.cat == cat && it.id !in have }
        AlertDialog.Builder(this)
            .setTitle(cat)
            .setItems(list.map { "${it.emoji}   ${it.label}" }.toTypedArray()) { _, w -> addSc(list[w].toShortcut()) }
            .setNegativeButton("Avbryt", null)
            .show()
    }

    private fun customDialog(k: CustomKind) {
        val value = input(k.hint, "", k.inputType)
        val name = input("Namn i hjulet (valfritt)")
        formDialog(k.title, listOf(value, name)) { (v, n) ->
            if (v.isBlank()) return@formDialog
            addSc(ShortcutCfg(n.trim().ifEmpty { v.trim().take(14) }, k.emoji, Act(k.type, v.trim())))
        }
    }

    private fun editShortcut(k: Int) {
        val s = item.shortcuts[k]
        val kind = CustomKind.byType(s.act.type)
        val fields = mutableListOf(input("Namn", s.label), input("Emoji", s.emoji))
        if (kind != null) fields += input(kind.hint, s.act.value, kind.inputType)
        formDialog("Ändra genväg", fields) { vals ->
            s.label = vals[0].trim().ifEmpty { s.label }
            s.emoji = firstGrapheme(vals[1]).ifEmpty { s.emoji }
            if (kind != null && vals[2].isNotBlank()) s.act = Act(s.act.type, vals[2].trim())
            save()
            render()
        }
    }
}
