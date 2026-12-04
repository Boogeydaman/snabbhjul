package se.snabbhjul.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.icu.text.BreakIterator
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView

/** Gemensamma färger och byggstenar för skärmarna. */
object Ui {
    val BG = Color.rgb(20, 22, 28)
    val CARD = Color.rgb(31, 36, 51)
    val MUTED = Color.rgb(183, 188, 203)
    val ACCENT = Color.rgb(91, 124, 255)
}

fun Context.dpx(v: Number) = (v.toFloat() * resources.displayMetrics.density).toInt()

fun Context.label(text: String, size: Float = 16f, color: Int = Color.WHITE, bold: Boolean = false) =
    TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dpx(6), 0, dpx(6))
    }

fun Context.button(text: String, onClick: () -> Unit) = Button(this).apply {
    this.text = text
    isAllCaps = false
    textSize = 16f
    setOnClickListener { onClick() }
}

/** Sätter upp en skärm med rubrik och rullning; returnerar ytan att lägga innehåll i. */
fun Activity.screen(title: String): LinearLayout {
    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dpx(20), dpx(20), dpx(20), dpx(32))
    }
    root.addView(label(title, 28f, bold = true))
    setContentView(ScrollView(this).apply {
        fitsSystemWindows = true
        setBackgroundColor(Ui.BG)
        addView(root)
    })
    return root
}

/** Appens ikon, eller en emoji om en sådan är vald. */
fun Context.iconView(pkg: String, emoji: String, sizeDp: Int = 40): View {
    val s = dpx(sizeDp)
    if (emoji.isEmpty() && pkg.isNotEmpty()) {
        val d = runCatching { packageManager.getApplicationIcon(pkg) }.getOrNull()
        if (d != null) return ImageView(this).apply {
            setImageDrawable(d)
            layoutParams = LinearLayout.LayoutParams(s, s)
        }
    }
    return TextView(this).apply {
        text = emoji.ifEmpty { "❔" }
        textSize = sizeDp * 0.5f
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(s, s)
    }
}

/** En rad i en lista: ikon, text, och knappar för att flytta och ta bort. */
fun Context.row(
    icon: View,
    title: String,
    subtitle: String?,
    onClick: (() -> Unit)?,
    onUp: (() -> Unit)? = null,
    onDown: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
): View {
    val r = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dpx(12), dpx(8), dpx(4), dpx(8))
        background = GradientDrawable().apply { setColor(Ui.CARD); cornerRadius = dpx(14).toFloat() }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { bottomMargin = dpx(8) }
        onClick?.let { f -> setOnClickListener { f() } }
    }
    r.addView(icon)
    val texts = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dpx(12), 0, dpx(4), 0)
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    }
    texts.addView(label(title, 17f).apply { setPadding(0, 0, 0, 0) })
    if (!subtitle.isNullOrEmpty()) texts.addView(label(subtitle, 13f, Ui.MUTED).apply {
        setPadding(0, 0, 0, 0)
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
    })
    r.addView(texts)
    fun small(sym: String, desc: String, f: (() -> Unit)?) = TextView(this).apply {
        text = sym
        textSize = 18f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        contentDescription = desc
        layoutParams = LinearLayout.LayoutParams(dpx(44), dpx(44))
        if (f == null) visibility = View.INVISIBLE else setOnClickListener { f() }
    }
    if (onUp != null || onDown != null) {
        r.addView(small("▲", "Flytta upp", onUp))
        r.addView(small("▼", "Flytta ner", onDown))
    }
    if (onDelete != null) r.addView(small("✕", "Ta bort", onDelete))
    return r
}

fun Context.input(hint: String, value: String = "", type: Int = InputType.TYPE_CLASS_TEXT) = EditText(this).apply {
    this.hint = hint
    setText(value)
    inputType = type or (if (type == InputType.TYPE_CLASS_TEXT) InputType.TYPE_TEXT_FLAG_CAP_SENTENCES else 0)
    textSize = 16f
    setSingleLine(true)
}

fun EditText.onChange(f: (String) -> Unit) = addTextChangedListener(object : TextWatcher {
    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
    override fun afterTextChanged(s: Editable?) { f(s?.toString() ?: "") }
})

/** Första tecknet (en hel emoji räknas som ett tecken). */
fun firstGrapheme(s: String): String {
    val t = s.trim()
    if (t.isEmpty()) return ""
    val bi = BreakIterator.getCharacterInstance()
    bi.setText(t)
    val end = bi.next()
    return if (end == BreakIterator.DONE) t else t.substring(0, end)
}

/** Dialog med textfält; [onOk] får fältens innehåll. */
fun Activity.formDialog(title: String, fields: List<EditText>, onOk: (List<String>) -> Unit) {
    val box = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dpx(20), dpx(8), dpx(20), 0)
        fields.forEach { addView(it) }
    }
    AlertDialog.Builder(this)
        .setTitle(title)
        .setView(box)
        .setPositiveButton("Spara") { _, _ -> onOk(fields.map { it.text.toString() }) }
        .setNegativeButton("Avbryt", null)
        .show()
}

fun Activity.confirm(title: String, message: String, yes: String, onYes: () -> Unit) {
    AlertDialog.Builder(this)
        .setTitle(title)
        .setMessage(message)
        .setPositiveButton(yes) { _, _ -> onYes() }
        .setNegativeButton("Avbryt", null)
        .show()
}

/** Lista med alla installerade appar, med sökfält. */
object AppPicker {
    fun show(a: Activity, onPick: (pkg: String, name: String) -> Unit) {
        val pm = a.packageManager
        val all: List<Pair<String, ResolveInfo>> = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0,
        )
            .filter { it.activityInfo.packageName != a.packageName }
            .distinctBy { it.activityInfo.packageName }
            .map { it.loadLabel(pm).toString() to it }
            .sortedBy { it.first.lowercase() }
        var shown = all

        val adapter = object : BaseAdapter() {
            override fun getCount() = shown.size
            override fun getItem(p: Int) = shown[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, convert: View?, parent: ViewGroup?): View {
                val (name, ri) = shown[p]
                val v = (convert as? LinearLayout) ?: LinearLayout(a).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(a.dpx(16), a.dpx(8), a.dpx(16), a.dpx(8))
                    addView(ImageView(a).apply { layoutParams = LinearLayout.LayoutParams(a.dpx(36), a.dpx(36)) })
                    addView(TextView(a).apply {
                        textSize = 16f
                        setTextColor(Color.WHITE)
                        setPadding(a.dpx(14), 0, 0, 0)
                    })
                }
                (v.getChildAt(0) as ImageView).setImageDrawable(ri.loadIcon(pm))
                (v.getChildAt(1) as TextView).text = name
                return v
            }
        }

        val search = a.input("Sök app")
        val list = ListView(a).apply {
            this.adapter = adapter
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, a.dpx(420))
        }
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(a.dpx(16), a.dpx(4), a.dpx(16), 0)
            addView(search)
            addView(list)
        }
        val dialog = AlertDialog.Builder(a)
            .setTitle("Välj app")
            .setView(box)
            .setNegativeButton("Avbryt", null)
            .show()
        search.onChange { q ->
            shown = if (q.isBlank()) all else all.filter { it.first.contains(q.trim(), ignoreCase = true) }
            adapter.notifyDataSetChanged()
        }
        list.setOnItemClickListener { _, _, p, _ ->
            val (name, ri) = shown[p]
            dialog.dismiss()
            onPick(ri.activityInfo.packageName, name)
        }
    }
}
