package com.topone.habittracker

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private data class Habit(
        val id: String, val name: String, val color: Int,
        val freq: String, val time: String
    )
    private data class Note(
        val id: String, val color: Int, val time: Long,
        val pinned: Boolean, val text: String
    )
    private data class Task(val text: String, val done: Boolean, val color: Int)

    private val notePalette = intArrayOf(
        Color.parseColor("#E8B4B8"),
        Color.parseColor("#F5C79E"),
        Color.parseColor("#F6E3A1"),
        Color.parseColor("#B7E0C0"),
        Color.parseColor("#AED9E7"),
        Color.parseColor("#CBB8E8"),
        Color.parseColor("#EFC3D8")
    )

    private val habitColors = intArrayOf(
        Color.parseColor("#E5484D"),
        Color.parseColor("#F76B15"),
        Color.parseColor("#F5D90A"),
        Color.parseColor("#46A758"),
        Color.parseColor("#00A2C7"),
        Color.parseColor("#4C6EF5"),
        Color.parseColor("#8E4EC6"),
        Color.parseColor("#E93D82"),
        Color.parseColor("#FF8A65")
    )

    private val MONTHS = arrayOf(
        "январь", "февраль", "март", "апрель", "май", "июнь",
        "июль", "август", "сентябрь", "октябрь", "ноябрь", "декабрь"
    )
    private val MONTHS_G = arrayOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря"
    )
    private val WD = arrayOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

    private var screen = "notes"
    private var openDay = ""
    private var editingNote: String? = null
    private var noteMenuOpen = false
    private var noteColorSel = 3
    private var draftTitle = ""
    private var draftText = ""
    private var editHabit: String? = null
    private var habitFreqSel = "daily"
    private var habitColorSel = 3
    private var armedDelete: String? = null
    private var searchQ = ""
    private var searchColor = -1
    private var selectedColor = 5
    private var viewYear = 2026
    private var viewMonth = 0
    private var themeIdx = 0
    private var notifyEnabled = true
    private var sortMode = "date"
    private val saveTimer = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        themeIdx = prefs().getInt("themeIdx", 0)
        notifyEnabled = prefs().getBoolean("notify", true)
        sortMode = prefs().getString("sort", "date") ?: "date"
        val cal = Calendar.getInstance()
        viewYear = cal.get(Calendar.YEAR)
        viewMonth = cal.get(Calendar.MONTH)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        updateReminder()
        show()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1) updateReminder()
    }

    override fun onBackPressed() {
        if (screen == "note") {
            flushEditor()
            draftTitle = ""
            draftText = ""
            screen = "notes"
            show()
        } else if (screen == "day") {
            screen = "calendar"
            show()
        } else if (screen == "hedit") {
            screen = "more"
            show()
        } else {
            super.onBackPressed()
        }
    }

    // ---------- ТЕМА ----------
    private fun cBg(): Int = when (themeIdx) {
        1 -> Color.parseColor("#1E2226")
        2 -> Color.parseColor("#F3EDE4")
        else -> Color.parseColor("#EEF2EF")
    }
    private fun cCard(): Int = when (themeIdx) {
        1 -> Color.parseColor("#262B30")
        2 -> Color.parseColor("#F8F3EA")
        else -> Color.parseColor("#F4F8F5")
    }
    private fun cText(): Int = when (themeIdx) {
        1 -> Color.parseColor("#E8ECEA")
        2 -> Color.parseColor("#4A4136")
        else -> Color.parseColor("#2E3B36")
    }
    private fun cSub(): Int = when (themeIdx) {
        1 -> Color.parseColor("#8F9A96")
        2 -> Color.parseColor("#8B7F6E")
        else -> Color.parseColor("#7C8A84")
    }
    private fun cAccent(): Int = when (themeIdx) {
        1 -> Color.parseColor("#6FC5A8")
        2 -> Color.parseColor("#D9B98A")
        else -> Color.parseColor("#8FD6BC")
    }
    private fun cAccT(): Int = when (themeIdx) {
        1 -> Color.parseColor("#1E2226")
        else -> Color.parseColor("#2E3B36")
    }
    private fun cDeep(): Int = when (themeIdx) {
        1 -> Color.parseColor("#1A1E22")
        else -> Color.parseColor("#E4EAE6")
    }

    // ---------- ХРАНИЛИЩЕ ----------
    private fun prefs() = getSharedPreferences("tracker", Context.MODE_PRIVATE)

    private fun loadHabits(): ArrayList<Habit> {
        val list = ArrayList<Habit>()
        val raw = prefs().getString("habits", "") ?: ""
        for (line in raw.split("\n")) {
            if (line.isBlank()) continue
            val p = line.split("|", limit = 5)
            if (p.size == 5) list.add(
                Habit(p[0], p[1], p[2].toIntOrNull() ?: 3,
                    p[3], if (p[4] == "-") "" else p[4])
            )
        }
        return list
    }

    private fun saveHabits(list: List<Habit>) {
        val sb = StringBuilder()
        for (h in list) {
            sb.append(h.id).append("|").append(h.name.replace("|", "/"))
                .append("|").append(h.color).append("|").append(h.freq)
                .append("|").append(if (h.time.isEmpty()) "-" else h.time).append("\n")
        }
        prefs().edit().putString("habits", sb.toString()).apply()
    }

    private fun loadMarks(key: String): MutableSet<String> {
        val raw = prefs().getString("marks_" + key, "") ?: ""
        return raw.split(";").filter { it.isNotBlank() }.toMutableSet()
    }

    private fun saveMarks(key: String, set: Set<String>) {
        prefs().edit().putString("marks_" + key, set.joinToString(";")).apply()
    }

    private fun loadDay(key: String): ArrayList<Task> {
        val list = ArrayList<Task>()
        val saved = prefs().getString("day_" + key, "") ?: ""
        for (line in saved.split("\n")) {
            if (line.isEmpty()) continue
            val parts = line.split("|", limit = 3)
            if (parts.size == 3) {
                list.add(Task(parts[2], parts[0] == "1", parts[1].toIntOrNull() ?: 5))
            }
        }
        return list
    }

    private fun saveDay(key: String, list: List<Task>) {
        val sb = StringBuilder()
        for (t in list) {
            sb.append(if (t.done) "1|" else "0|").append(t.color).append("|")
                .append(t.text).append("\n")
        }
        prefs().edit().putString("day_" + key, sb.toString()).apply()
    }

    private fun loadBinTasks(): ArrayList<Pair<String, Task>> {
        val list = ArrayList<Pair<String, Task>>()
        val saved = prefs().getString("deleted", "") ?: ""
        for (line in saved.split("\n")) {
            if (line.isEmpty()) continue
            val parts = line.split("|", limit = 3)
            if (parts.size == 3) {
                list.add(Pair(parts[0], Task(parts[2], false, parts[1].toIntOrNull() ?: 5)))
            }
        }
        return list
    }

    private fun saveBinTasks(list: List<Pair<String, Task>>) {
        val sb = StringBuilder()
        for (item in list) {
            sb.append(item.first).append("|").append(item.second.color).append("|")
                .append(item.second.text).append("\n")
        }
        prefs().edit().putString("deleted", sb.toString()).apply()
    }

    private fun loadNoteIds(): ArrayList<String> {
        val raw = prefs().getString("noteIds", "") ?: ""
        return ArrayList(raw.split(",").filter { it.isNotBlank() })
    }

    private fun saveNoteIds(ids: List<String>) {
        prefs().edit().putString("noteIds", ids.joinToString(",")).apply()
    }

    private fun loadNote(id: String): Note? {
        val raw = prefs().getString("note_" + id, "") ?: return null
        val p = raw.split("|", limit = 4)
        if (p.size < 4) return null
        return Note(id, p[0].toIntOrNull() ?: 3, p[1].toLongOrNull() ?: 0L,
            p[2] == "1", p[3])
    }

    private fun storeNote(id: String, color: Int, pinned: Boolean, title: String, text: String) {
        val full = if (title.isBlank()) text else title + "\n" + text
        prefs().edit().putString(
            "note_" + id,
            color.toString() + "|" + System.currentTimeMillis().toString() + "|" +
                (if (pinned) "1" else "0") + "|" + full.replace("|", "/")
        ).apply()
    }

    private fun loadIds(key: String): ArrayList<String> {
        val raw = prefs().getString(key, "") ?: ""
        return ArrayList(raw.split(",").filter { it.isNotBlank() })
    }

    private fun saveIds(key: String, ids: List<String>) {
        prefs().edit().putString(key, ids.joinToString(",")).apply()
    }

    // ---------- ДАТЫ И СТАТИСТИКА ----------
    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun keyOf(y: Int, m: Int, d: Int): String =
        String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)

    private fun parseKey(k: String): Date {
        val p = k.split("-")
        val c = Calendar.getInstance()
        c.set(p[0].toInt(), p[1].toInt() - 1, p[2].toInt(), 12, 0, 0)
        return c.time
    }

    private fun fmtRu(k: String): String {
        val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(k) ?: Date()
        return SimpleDateFormat("d MMMM yyyy", Locale("ru")).format(d)
    }

    private fun requiredOn(h: Habit, key: String): Boolean {
        if (h.freq == "weekdays") {
            val cal = Calendar.getInstance()
            cal.time = parseKey(key)
            val wd = cal.get(Calendar.DAY_OF_WEEK)
            return wd != Calendar.SATURDAY && wd != Calendar.SUNDAY
        }
        return h.freq != "week3"
    }

    private fun dayFull(key: String): Boolean {
        val marks = loadMarks(key)
        val req = loadHabits().filter { requiredOn(it, key) }
        if (req.isEmpty()) return false
        for (h in req) if (!marks.contains(h.id)) return false
        return true
    }

    private fun streak(): Int {
        var n = 0
        val now = Calendar.getInstance()
        for (i in 0..3650) {
            val c = Calendar.getInstance()
            c.timeInMillis = now.timeInMillis
            c.add(Calendar.DAY_OF_YEAR, -i)
            val k = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)
            val req = loadHabits().filter { requiredOn(it, k) }
            if (req.isEmpty()) continue
            val marks = loadMarks(k)
            var all = true
            for (h in req) if (!marks.contains(h.id)) { all = false; break }
            if (all) n++
            else if (i > 0) break
        }
        return n
    }

    private fun bestStreak(): Int {
        var minKey: String? = null
        for (k in prefs().all.keys) {
            if (k.startsWith("marks_")) {
                val v = k.substring(6)
                if (minKey == null || v < minKey) minKey = v
            }
        }
        if (minKey == null) return 0
        var best = 0
        var cur = 0
        val c = Calendar.getInstance()
        c.time = parseKey(minKey)
        val end = parseKey(todayKey())
        while (!c.time.after(end)) {
            val k = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)
            if (dayFull(k)) { cur++; if (cur > best) best = cur } else cur = 0
            c.add(Calendar.DAY_OF_YEAR, 1)
        }
        return best
    }

    // ---------- БАЗОВЫЕ ВИДЖЕТЫ ----------
    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()

    private fun rcolor(color: Int, radiusDp: Int): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(color)
        d.cornerRadius = dp(radiusDp).toFloat()
        return d
    }

    private fun ripple(bgColor: Int, radiusDp: Int): RippleDrawable {
        val mask = rcolor(Color.WHITE, radiusDp)
        val color = if (themeIdx == 1)
            ColorStateList.valueOf(Color.parseColor("#22FFFFFF"))
        else
            ColorStateList.valueOf(Color.parseColor("#1A000000"))
        return RippleDrawable(color, rcolor(bgColor, radiusDp), mask)
    }

    private fun press(v: View) {
        v.setOnTouchListener { view, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN ->
                    view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(80).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    view.animate().scaleX(1f).scaleY(1f).setDuration(130).start()
            }
            false
        }
    }

    private fun cardParams(top: Int): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        p.topMargin = dp(top)
        return p
    }

    private fun softCard(padV: Int): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.background = rcolor(cCard(), 20)
        c.setPadding(dp(16), dp(padV), dp(16), dp(padV))
        return c
    }

    private fun show() {
        window.statusBarColor = cBg()
        setContentView(buildRoot())
    }

    private fun buildRoot(): View {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(cBg())
        val body: View = when (screen) {
            "note" -> noteEditor()
            "day" -> dayView()
            "calendar" -> calendarView()
            "search" -> searchView()
            "more" -> moreView()
            "hedit" -> habitEditor()
            else -> notesView()
        }
        root.addView(body, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(bottomBar())
        return root
    }

    private fun headerView(title: String, withBack: Boolean, onBack: () -> Unit): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(10), 0, dp(6))
        if (withBack) {
            val back = TextView(this)
            back.text = "‹"
            back.textSize = 24f
            back.setTextColor(cText())
            back.gravity = Gravity.CENTER
            back.background = ripple(cCard(), 14)
            back.layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
            back.setOnClickListener { onBack() }
            press(back)
            row.addView(back)
            val t = TextView(this)
            t.text = " " + title
            t.textSize = 19f
            t.setTextColor(cText())
            t.setTypeface(Typeface.DEFAULT_BOLD)
            row.addView(t)
        } else {
            val t = TextView(this)
            t.text = title
            t.textSize = 22f
            t.setTextColor(cText())
            t.setTypeface(Typeface.DEFAULT_BOLD)
            row.addView(t)
        }
        return row
    }

    private fun bottomBar(): View {
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.setBackgroundColor(cCard())
        bar.setPadding(dp(6), dp(6), dp(6), dp(10))
        val tabs = arrayOf(
            arrayOf("notes", "📝", "Записи"),
            arrayOf("calendar", "📅", "Календарь"),
            arrayOf("search", "🔍", "Поиск"),
            arrayOf("more", "☰", "Прочее")
        )
        for (t in tabs) {
            val item = LinearLayout(this)
            item.orientation = LinearLayout.VERTICAL
            item.gravity = Gravity.CENTER
            item.background = ripple(cCard(), 14)
            item.setPadding(0, dp(6), 0, dp(6))
            val active = screen == t[0]
            val ic = TextView(this)
            ic.text = t[1]
            ic.textSize = 18f
            ic.gravity = Gravity.CENTER
            ic.setTextColor(if (active) cAccent() else cSub())
            item.addView(ic)
            val lb = TextView(this)
            lb.text = t[2]
            lb.textSize = 10f
            lb.gravity = Gravity.CENTER
            lb.setTextColor(if (active) cAccent() else cSub())
            item.addView(lb)
            item.setOnClickListener { screen = t[0]; show() }
            val p = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            item.layoutParams = p
            press(item)
            bar.addView(item)
        }
        return bar
    }

    // ---------- ЗАПИСИ ----------
    private fun sortedNotes(): ArrayList<Note> {
        val list = ArrayList<Note>()
        for (id in loadNoteIds()) {
            val n = loadNote(id)
            if (n != null) list.add(n)
        }
        list.sortByDescending { it.time }
        list.sortByDescending { it.pinned }
        val st = sortMode
        if (st != "date") {
            list.sortWith(Comparator { a, b ->
                val pin = (if (b.pinned) 1 else 0) - (if (a.pinned) 1 else 0)
                if (pin != 0) return@Comparator pin
                if (st == "alpha") {
                    (a.text.split("\n")[0]).compareTo(b.text.split("\n")[0], ignoreCase = true)
                } else {
                    a.color - b.color
                }
            })
        }
        return list
    }

    private fun noteCard(n: Note): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.background = rcolor(cCard(), 18)
        row.setPadding(0, dp(12), dp(12), dp(12))
        row.layoutParams = cardParams(12)
        row.gravity = Gravity.CENTER_VERTICAL

        val stripe = View(this)
        stripe.setBackgroundColor(notePalette[n.color])
        stripe.layoutParams = LinearLayout.LayoutParams(dp(5), ViewGroup.LayoutParams.MATCH_PARENT)
        row.addView(stripe)

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(12), 0, 0, 0)
        val first = n.text.split("\n")
        val title = TextView(this)
        title.text = ((if (first.isEmpty() || first[0].isBlank()) "Без названия" else first[0])
            .take(60)) + if (n.pinned) "  📌" else ""
        title.textSize = 16f
        title.setTextColor(cText())
        title.setTypeface(Typeface.DEFAULT_BOLD)
        title.setSingleLine(true)
        col.addView(title)
        if (first.size > 1 && first[1].isNotBlank()) {
            val prev = TextView(this)
            prev.text = first[1].take(60)
            prev.textSize = 13f
            prev.setTextColor(cSub())
            prev.setSingleLine(true)
            col.addView(prev)
        }
        row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val time = TextView(this)
        time.text = SimpleDateFormat("d MMM", Locale("ru")).format(Date(n.time))
        time.textSize = 12f
        time.setTextColor(cSub())
        row.addView(time)

        row.setOnClickListener { editingNote = n.id; noteMenuOpen = false; screen = "note"; show() }
        return row
    }

    private fun notesView(): View {
        val outer = FrameLayout(this)
        val scroll = ScrollView(this)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(14), 0, dp(14), dp(20))
        scroll.addView(box)
        outer.addView(scroll, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        box.addView(headerView("Записи", false, {}))

        val notes = sortedNotes()
        if (notes.isEmpty()) {
            box.addView(softCard(14).also {
                val t = TextView(this)
                t.text = "Пока пусто. Нажми «+», чтобы создать первую заметку — сценарии, мысли, идеи."
                t.textSize = 14f
                t.setTextColor(cSub())
                it.addView(t)
            })
        }
        for (n in notes) box.addView(noteCard(n))

        val fab = TextView(this)
        fab.text = "+"
        fab.textSize = 26f
        fab.setTextColor(cAccT())
        fab.gravity = Gravity.CENTER
        fab.background = ripple(cAccent(), 30)
        val fp = FrameLayout.LayoutParams(dp(58), dp(58), Gravity.BOTTOM or Gravity.END)
        fp.rightMargin = dp(16)
        fp.bottomMargin = dp(16)
        fab.layoutParams = fp
        fab.setOnClickListener {
            editingNote = null
            draftTitle = ""
            draftText = ""
            noteColorSel = 3
            noteMenuOpen = false
            screen = "note"
            show()
        }
        press(fab)
        outer.addView(fab)
        return outer
    }

    private fun flushEditor() {
        val title = draftTitle
        val text = draftText
        if (editingNote == null) {
            if (title.isBlank() && text.isBlank()) return
            val id = System.currentTimeMillis().toString() + (0..999).random()
            val ids = loadNoteIds()
            ids.add(0, id)
            saveNoteIds(ids)
            storeNote(id, noteColorSel, false, title, text)
            editingNote = id
        } else {
            val pinned = loadNote(editingNote!!)?.pinned ?: false
            storeNote(editingNote!!, noteColorSel, pinned, title, text)
        }
    }

    private fun noteEditor(): View {
        if (editingNote != null && draftTitle.isEmpty() && draftText.isEmpty()) {
            val n = loadNote(editingNote!!)
            if (n != null) {
                val lines = n.text.split("\n")
                if (lines.size > 1) {
                    draftTitle = lines[0]
                    draftText = lines.drop(1).joinToString("\n")
                } else {
                    draftText = n.text
                }
                noteColorSel = n.color
            }
        }

        val outer = LinearLayout(this)
        outer.orientation = LinearLayout.VERTICAL
        outer.setPadding(dp(14), 0, dp(14), dp(8))

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(0, dp(10), 0, dp(4))

        val back = TextView(this)
        back.text = "‹"
        back.textSize = 24f
        back.setTextColor(cText())
        back.gravity = Gravity.CENTER
        back.background = ripple(cCard(), 14)
        back.layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
        back.setOnClickListener {
            flushEditor()
            draftTitle = ""
            draftText = ""
            screen = "notes"
            show()
        }
        press(back)
        head.addView(back)

        val titleField = EditText(this)
        titleField.hint = "Название"
        titleField.setHintTextColor(cSub())
        titleField.setTextColor(cText())
        titleField.textSize = 17f
        titleField.setText(draftTitle)
        titleField.background = rcolor(cCard(), 14)
        titleField.setPadding(dp(12), dp(10), dp(12), dp(10))
        titleField.setSingleLine(true)
        val tp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        tp.leftMargin = dp(8)
        tp.rightMargin = dp(8)
        titleField.layoutParams = tp
        head.addView(titleField)

        val dots = TextView(this)
        dots.text = "⋯"
        dots.textSize = 20f
        dots.setTextColor(cText())
        dots.gravity = Gravity.CENTER
        dots.background = ripple(cCard(), 14)
        dots.layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
        head.addView(dots)
        outer.addView(head)

        dots.setOnClickListener { noteMenuOpen = !noteMenuOpen; flushEditor(); show() }

        if (noteMenuOpen) {
            val menu = LinearLayout(this)
            menu.orientation = LinearLayout.VERTICAL
            menu.background = rcolor(cCard(), 18)
            menu.setPadding(dp(6), dp(4), dp(6), dp(4))
            val pinnedNow = if (editingNote != null) {
                loadNote(editingNote!!)?.pinned == true
            } else false
            val actions = arrayOf(
                "pin" to if (pinnedNow) "📌 Открепить" else "📌 Закрепить",
                "arch" to "🗄 В архив",
                "trash" to "🗑 В корзину"
            )
            for (a in actions) {
                val mi = TextView(this)
                mi.text = a.second
                mi.textSize = 15f
                mi.setTextColor(cText())
                mi.setPadding(dp(12), dp(12), dp(12), dp(12))
                mi.background = ripple(cCard(), 12)
                mi.setOnClickListener {
                    flushEditor()
                    if (editingNote != null) {
                        val ids = loadNoteIds()
                        val note = loadNote(editingNote!!)
                        if (note != null) {
                            if (a.first == "pin") {
                                storeNote(note.id, note.color, !note.pinned, draftTitle, draftText)
                            } else if (a.first == "arch") {
                                ids.remove(note.id)
                                saveNoteIds(ids)
                                val arc = loadIds("archiveIds")
                                arc.add(0, note.id)
                                saveIds("archiveIds", arc)
                            } else if (a.first == "trash") {
                                ids.remove(note.id)
                                saveNoteIds(ids)
                                val tr = loadIds("trashIds")
                                tr.add(0, note.id)
                                saveIds("trashIds", tr)
                            }
                        }
                    }
                    noteMenuOpen = false
                    screen = if (a.first == "pin") "note" else "notes"
                    draftTitle = ""
                    draftText = ""
                    show()
                }
                menu.addView(mi)
            }
            outer.addView(menu, cardParams(8))
        }

        val dotsRow = LinearLayout(this)
        dotsRow.orientation = LinearLayout.HORIZONTAL
        dotsRow.setPadding(0, dp(12), 0, 0)
        for (i in notePalette.indices) {
            val dot = TextView(this)
            dot.text = if (i == noteColorSel) "✓" else ""
            dot.gravity = Gravity.CENTER
            dot.textSize = 13f
            dot.setTextColor(cAccT())
            dot.background = ripple(notePalette[i], 15)
            val p = LinearLayout.LayoutParams(dp(34), dp(34))
            p.rightMargin = dp(8)
            dot.layoutParams = p
            dot.setOnClickListener {
                noteColorSel = i
                flushEditor()
                show()
            }
            press(dot)
            dotsRow.addView(dot)
        }
        outer.addView(dotsRow)

        val textField = EditText(this)
        textField.hint = "Пиши здесь…"
        textField.setHintTextColor(cSub())
        textField.setTextColor(cText())
        textField.textSize = 16f
        textField.setText(draftText)
        textField.background = rcolor(cCard(), 14)
        textField.setPadding(dp(14), dp(14), dp(14), dp(14))
        textField.gravity = Gravity.TOP
        val tp2 = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        tp2.topMargin = dp(12)
        tp2.bottomMargin = dp(8)
        outer.addView(textField, tp2)

        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                draftTitle = titleField.text.toString()
                draftText = textField.text.toString()
                saveTimer.removeCallbacks(autosave)
                saveTimer.postDelayed(autosave, 500)
            }
        }
        titleField.addTextChangedListener(watcher)
        textField.addTextChangedListener(watcher)

        return outer
    }

    private val autosave = Runnable { flushEditor() }

    // ---------- КАЛЕНДАРЬ ----------
    private fun vLine(): View {
        val v = View(this)
        v.setBackgroundColor(cBg())
        v.layoutParams = LinearLayout.LayoutParams(dp(1), ViewGroup.LayoutParams.MATCH_PARENT)
        return v
    }

    private fun hLine(): View {
        val v = View(this)
        v.setBackgroundColor(cBg())
        v.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
        return v
    }

    private fun dayCell(num: Int, key: String, dim: Boolean, isToday: Boolean, habits: List<Habit>): LinearLayout {
        val cellBox = LinearLayout(this)
        cellBox.orientation = LinearLayout.VERTICAL
        cellBox.gravity = Gravity.CENTER
        if (isToday) cellBox.background = ripple(cAccent(), 12)
        else cellBox.background = ripple(cCard(), 10)

        val m = loadMarks(key)
        var hasDots = false
        for (h in habits) if (m.contains(h.id)) { hasDots = true; break }

        val numV = TextView(this)
        numV.text = num.toString()
        numV.textSize = 13f
        numV.gravity = Gravity.CENTER
        numV.setTextColor(when {
            isToday -> cAccT()
            dim -> cSub()
            hasDots -> cText()
            else -> cText()
        })
        if (dim) numV.alpha = 0.45f
        numV.setPadding(0, dp(6), 0, 0)
        cellBox.addView(numV)

        if (hasDots) {
            val dts = LinearLayout(this)
            dts.orientation = LinearLayout.HORIZONTAL
            var shown = 0
            for (h in habits) {
                if (m.contains(h.id) && shown < 4) {
                    val dot = View(this)
                    dot.background = rcolor(habitColors[h.color], 2)
                    val dpar = LinearLayout.LayoutParams(dp(6), dp(6))
                    dpar.rightMargin = dp(2)
                    dot.layoutParams = dpar
                    dts.addView(dot)
                    shown++
                }
            }
            dts.setPadding(0, dp(5), 0, dp(4))
            cellBox.addView(dts)
        }

        cellBox.setOnClickListener { openDay = key; screen = "day"; show() }
        return cellBox
    }

    private fun calendarView(): View {
        val outer = LinearLayout(this)
        outer.orientation = LinearLayout.VERTICAL
        outer.setPadding(dp(14), 0, dp(14), 0)
        outer.addView(headerView("Календарь", false, {}))

        val scroll = ScrollView(this)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(0, dp(4), 0, dp(20))
        scroll.addView(box)
        outer.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val habits = loadHabits()
        val key = todayKey()
        val marks = loadMarks(key)
        val undone = habits.filter { requiredOn(it, key) && !marks.contains(it.id) }

        if (habits.isNotEmpty()) {
            val rem = softCard(13)
            if (undone.isNotEmpty()) {
                val t1 = TextView(this)
                t1.text = "Осталось сегодня"
                t1.textSize = 12f
                t1.setTextColor(cSub())
                rem.addView(t1)
                val t2 = TextView(this)
                t2.text = undone.joinToString(", ") {
                    it.name + if (it.time.isNotEmpty()) " · " + it.time else ""
                }
                t2.textSize = 15f
                t2.setTextColor(cText())
                t2.setTypeface(Typeface.DEFAULT_BOLD)
                t2.setPadding(0, dp(3), 0, 0)
                rem.addView(t2)
            } else {
                val t2 = TextView(this)
                t2.text = "Все привычки выполнены — день закрыт 🌿"
                t2.textSize = 15f
                t2.setTextColor(cText())
                t2.setTypeface(Typeface.DEFAULT_BOLD)
                rem.addView(t2)
            }
            box.addView(rem, cardParams(6))
        }

        val streakRow = softCard(13)
        val st = TextView(this)
        st.text = "Серия: " + streak() + " дн."
        st.textSize = 15f
        st.setTextColor(cText())
        st.setTypeface(Typeface.DEFAULT_BOLD)
        streakRow.addView(st)
        box.addView(streakRow, cardParams(10))

        val todayCard = softCard(16)
        val tt = TextView(this)
        tt.text = "Сегодня"
        tt.textSize = 13f
        tt.setTextColor(cSub())
        todayCard.addView(tt)
        if (habits.isEmpty()) {
            val e = TextView(this)
            e.text = "Привычек пока нет — добавь их во вкладке «Прочее». А задачи добавляй тапом по любому дню ниже."
            e.textSize = 13f
            e.setTextColor(cSub())
            e.setPadding(0, dp(8), 0, 0)
            todayCard.addView(e)
        }
        val crow = LinearLayout(this)
        crow.orientation = LinearLayout.HORIZONTAL
        for (h in habits) {
            val colw = LinearLayout(this)
            colw.orientation = LinearLayout.VERTICAL
            colw.gravity = Gravity.CENTER
            val done = marks.contains(h.id)
            val circ = TextView(this)
            circ.text = if (done) "✓" else ""
            circ.textSize = 20f
            circ.gravity = Gravity.CENTER
            circ.setTextColor(Color.WHITE)
            circ.background = ripple(if (done) habitColors[h.color] else cDeep(), 26)
            circ.layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
            circ.setOnClickListener {
                val mk = loadMarks(todayKey())
                if (mk.contains(h.id)) mk.remove(h.id) else mk.add(h.id)
                saveMarks(todayKey(), mk)
                updateReminder()
                show()
            }
            press(circ)
            colw.addView(circ)
            val nm = TextView(this)
            nm.text = h.name
            nm.textSize = 11f
            nm.gravity = Gravity.CENTER
            nm.setTextColor(cSub())
            nm.setPadding(0, dp(5), 0, 0)
            nm.maxWidth = dp(64)
            nm.setSingleLine(true)
            colw.addView(nm)
            crow.addView(colw)
        }
        todayCard.addView(crow)
        box.addView(todayCard, cardParams(10))

        val monthCard = softCard(16)
        val nav = LinearLayout(this)
        nav.orientation = LinearLayout.HORIZONTAL
        nav.gravity = Gravity.CENTER
        val prev = TextView(this)
        prev.text = "‹"
        prev.gravity = Gravity.CENTER
        prev.textSize = 20f
        prev.setTextColor(cText())
        prev.background = ripple(cBg(), 14)
        prev.layoutParams = LinearLayout.LayoutParams(dp(44), dp(42))
        prev.setOnClickListener {
            viewMonth--
            if (viewMonth < 0) { viewMonth = 11; viewYear-- }
            show()
        }
        press(prev)
        nav.addView(prev)

        val mTitle = TextView(this)
        mTitle.text = MONTHS[viewMonth] + " " + viewYear
        mTitle.textSize = 16f
        mTitle.setTextColor(cText())
        mTitle.setTypeface(Typeface.DEFAULT_BOLD)
        mTitle.gravity = Gravity.CENTER
        mTitle.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        nav.addView(mTitle)

        val next = TextView(this)
        next.text = "›"
        next.gravity = Gravity.CENTER
        next.textSize = 20f
        next.setTextColor(cText())
        next.background = ripple(cBg(), 14)
        next.layoutParams = LinearLayout.LayoutParams(dp(44), dp(42))
        next.setOnClickListener {
            viewMonth++
            if (viewMonth > 11) { viewMonth = 0; viewYear++ }
            show()
        }
        press(next)
        nav.addView(next)
        monthCard.addView(nav)

        val wrow = LinearLayout(this)
        for (i in WD.indices) {
            val tv = TextView(this)
            tv.text = WD[i]
            tv.gravity = Gravity.CENTER
            tv.textSize = 11f
            tv.setTextColor(if (i >= 5) cAccent() else cSub())
            tv.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            wrow.addView(tv)
        }
        monthCard.addView(wrow, cardParams(10))

        val first = Calendar.getInstance()
        first.set(viewYear, viewMonth, 1, 12, 0, 0)
        val offset = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val daysIn = first.getActualMaximum(Calendar.DAY_OF_MONTH)

        val pm = Calendar.getInstance()
        pm.set(viewYear, viewMonth, 1, 12, 0, 0)
        pm.add(Calendar.MONTH, -1)
        val prevDays = pm.getActualMaximum(Calendar.DAY_OF_MONTH)

        val nm = Calendar.getInstance()
        nm.set(viewYear, viewMonth, 1, 12, 0, 0)
        nm.add(Calendar.MONTH, 1)
        val nmY = nm.get(Calendar.YEAR)
        val nmM = nm.get(Calendar.MONTH)
        val pmY = pm.get(Calendar.YEAR)
        val pmM = pm.get(Calendar.MONTH)

        val total = offset + daysIn
        val trail = (7 - total % 7) % 7
        val cellsTotal = total + trail

        val tc = Calendar.getInstance()
        val todayY = tc.get(Calendar.YEAR)
        val todayM = tc.get(Calendar.MONTH)
        val todayD = tc.get(Calendar.DAY_OF_MONTH)

        var col = 0
        var row: LinearLayout? = null
        for (i in 0 until cellsTotal) {
            if (col == 0) {
                row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
            } else {
                row!!.addView(vLine())
            }

            val dayNum = i - offset + 1
            val k: String
            val dim: Boolean
            if (dayNum < 1) {
                k = keyOf(pmY, pmM, prevDays + dayNum)
                dim = true
            } else if (dayNum > daysIn) {
                k = keyOf(nmY, nmM, dayNum - daysIn)
                dim = true
            } else {
                k = keyOf(viewYear, viewMonth, dayNum)
                dim = false
            }
            val isToday = !dim && viewYear == todayY && viewMonth == todayM && dayNum == todayD
            row!!.addView(dayCell(
                if (dayNum < 1) prevDays + dayNum
                else if (dayNum > daysIn) dayNum - daysIn
                else dayNum,
                k, dim, isToday, habits),
                LinearLayout.LayoutParams(0, dp(52), 1f))

            col++
            if (col == 7) {
                monthCard.addView(row)
                if (i < cellsTotal - 1) monthCard.addView(hLine())
                col = 0
            }
        }
        box.addView(monthCard, cardParams(12))

        // СТАТИСТИКА
        val statCard = softCard(16)
        val stT = TextView(this)
        stT.text = "Статистика за 30 дней"
        stT.textSize = 17f
        stT.setTextColor(cText())
        stT.setTypeface(Typeface.DEFAULT_BOLD)
        statCard.addView(stT)

        val barsWrap = LinearLayout(this)
        barsWrap.orientation = LinearLayout.HORIZONTAL
        barsWrap.gravity = Gravity.BOTTOM
        val bwrap = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(90))
        bwrap.topMargin = dp(12)
        barsWrap.layoutParams = bwrap
        for (i in 29 downTo 0) {
            val c = Calendar.getInstance()
            c.add(Calendar.DAY_OF_YEAR, -i)
            val k = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)
            val req = habits.filter { requiredOn(it, k) }
            val pct = if (req.isEmpty()) 0 else {
                val mk = loadMarks(k)
                var dn = 0
                for (h in req) if (mk.contains(h.id)) dn++
                dn * 100 / req.size
            }
            val bar = View(this)
            bar.background = rcolor(cAccent(), 4)
            val bp = LinearLayout.LayoutParams(0, dp(3 + pct * 84 / 100), 1f)
            bp.setMargins(dp(1), 0, dp(1), 0)
            bar.layoutParams = bp
            barsWrap.addView(bar)
        }
        statCard.addView(barsWrap)

        for (h in habits) {
            var dn = 0
            var tt2 = 0
            for (i in 0..29) {
                val c = Calendar.getInstance()
                c.add(Calendar.DAY_OF_YEAR, -i)
                val k = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)
                if (requiredOn(h, k)) {
                    tt2++
                    if (loadMarks(k).contains(h.id)) dn++
                }
            }
            val row2 = LinearLayout(this)
            row2.orientation = LinearLayout.HORIZONTAL
            row2.gravity = Gravity.CENTER_VERTICAL
            row2.setPadding(0, dp(10), 0, 0)
            val dot = View(this)
            dot.background = rcolor(habitColors[h.color], 7)
            dot.layoutParams = LinearLayout.LayoutParams(dp(14), dp(14))
            row2.addView(dot)
            val nmt = TextView(this)
            nmt.text = " " + h.name
            nmt.textSize = 14f
            nmt.setTextColor(cText())
            nmt.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            row2.addView(nmt)
            val pc = TextView(this)
            pc.text = (if (tt2 > 0) dn * 100 / tt2 else 0).toString() + "%"
            pc.textSize = 14f
            pc.setTextColor(cText())
            pc.setTypeface(Typeface.DEFAULT_BOLD)
            row2.addView(pc)
            statCard.addView(row2)
        }

        val wdCnt = intArrayOf(0, 0, 0, 0, 0, 0, 0)
        for (i in 0..29) {
            val c = Calendar.getInstance()
            c.add(Calendar.DAY_OF_YEAR, -i)
            val k = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)
            if (dayFull(k)) wdCnt[(c.get(Calendar.DAY_OF_WEEK) + 5) % 7]++
        }
        var bw = -1
        for (i in 0..6) if (bw < 0 || wdCnt[i] > wdCnt[bw]) bw = i
        val foot = TextView(this)
        foot.text = "Лучший день недели: " + (if (wdCnt[bw] > 0) WD[bw] else "—") +
            "  ·  Лучшая серия: " + bestStreak() + " дн."
        foot.textSize = 13f
        foot.setTextColor(cSub())
        foot.setPadding(0, dp(12), 0, 0)
        statCard.addView(foot)
        box.addView(statCard, cardParams(12))

        return outer
    }

    private fun dayView(): View {
        val outer = LinearLayout(this)
        outer.orientation = LinearLayout.VERTICAL
        outer.setPadding(dp(14), 0, dp(14), 0)
        outer.addView(headerView(fmtRu(openDay), true, { screen = "calendar"; show() }))

        val scroll = ScrollView(this)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(0, dp(4), 0, dp(20))
        scroll.addView(box)
        outer.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val tasks = loadDay(openDay)
        var done = 0
        for (t in tasks) if (t.done) done++

        val counter = TextView(this)
        counter.text = "Задачи — выполнено: $done из ${tasks.size}"
        counter.textSize = 13f
        counter.setTextColor(cSub())
        box.addView(counter)

        val input = EditText(this)
        input.hint = "Новая задача на этот день"
        input.setHintTextColor(cSub())
        input.setTextColor(cText())
        input.textSize = 16f
        input.background = rcolor(cCard(), 14)
        input.setPadding(dp(14), dp(13), dp(14), dp(13))
        box.addView(input, cardParams(8))

        val add = TextView(this)
        add.text = "Добавить"
        add.gravity = Gravity.CENTER
        add.textSize = 15f
        add.setTypeface(Typeface.DEFAULT_BOLD)
        add.setTextColor(cAccT())
        add.background = ripple(cAccent(), 14)
        add.setPadding(0, dp(13), 0, dp(13))
        add.setOnClickListener {
            val text = input.text.toString().trim()
                .replace("|", " ").replace("\n", " ")
            if (text.isNotEmpty()) {
                val list = loadDay(openDay)
                list.add(Task(text, false, selectedColor))
                saveDay(openDay, list)
                updateReminder()
                show()
            }
        }
        press(add)
        box.addView(add, cardParams(10))

        val pt = TextView(this)
        pt.text = "Цвет новой задачи"
        pt.textSize = 13f
        pt.setTextColor(cSub())
        pt.setPadding(0, dp(12), 0, dp(6))
        box.addView(pt)

        val prow = LinearLayout(this)
        prow.orientation = LinearLayout.HORIZONTAL
        for (i in habitColors.indices) {
            val dot = TextView(this)
            dot.text = if (i == selectedColor) "✓" else ""
            dot.gravity = Gravity.CENTER
            dot.textSize = 13f
            dot.setTextColor(Color.WHITE)
            dot.background = ripple(habitColors[i], 15)
            val p = LinearLayout.LayoutParams(dp(34), dp(34))
            p.rightMargin = dp(7)
            dot.layoutParams = p
            dot.setOnClickListener { selectedColor = i; show() }
            press(dot)
            prow.addView(dot)
        }
        box.addView(prow, cardParams(2))

        if (tasks.isEmpty()) {
            val e = TextView(this)
            e.text = "Задач на этот день пока нет"
            e.textSize = 14f
            e.setTextColor(cSub())
            e.setPadding(0, dp(10), 0, 0)
            box.addView(e)
        }
        for (index in tasks.indices) {
            val t = tasks[index]
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.background = rcolor(cCard(), 16)
            row.layoutParams = cardParams(8)

            val stripe = View(this)
            stripe.setBackgroundColor(habitColors[t.color])
            stripe.layoutParams = LinearLayout.LayoutParams(dp(5), ViewGroup.LayoutParams.MATCH_PARENT)
            row.addView(stripe)

            val cb = CheckBox(this)
            cb.isChecked = t.done
            cb.text = t.text
            cb.textSize = 15f
            cb.setTextColor(if (t.done) cSub() else cText())
            cb.setPadding(dp(10), dp(12), dp(8), dp(12))
            if (t.done) cb.paintFlags = cb.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            cb.setOnCheckedChangeListener { _, checked ->
                val list = loadDay(openDay)
                if (index < list.size) {
                    list[index] = Task(t.text, checked, t.color)
                    saveDay(openDay, list)
                    updateReminder()
                    show()
                }
            }
            cb.setOnLongClickListener {
                val list = loadDay(openDay)
                if (index < list.size) {
                    list.removeAt(index)
                    saveDay(openDay, list)
                    val bin = loadBinTasks()
                    bin.add(Pair(openDay, Task(t.text, false, t.color)))
                    saveBinTasks(bin)
                    updateReminder()
                    show()
                }
                true
            }
            row.addView(cb)
            box.addView(row)
        }

        val hint = TextView(this)
        hint.text = "Удерживай задачу, чтобы убрать её в корзину (Корзина — во вкладке «Прочее»)"
        hint.textSize = 12f
        hint.setTextColor(cSub())
        hint.setPadding(0, dp(10), 0, dp(6))
        box.addView(hint)

        val lt = TextView(this)
        lt.text = "Привычки этого дня"
        lt.textSize = 17f
        lt.setTextColor(cText())
        lt.setTypeface(Typeface.DEFAULT_BOLD)
        lt.setPadding(0, dp(16), 0, dp(4))
        box.addView(lt)

        val habits = loadHabits()
        val marks = loadMarks(openDay)
        if (habits.isEmpty()) {
            val e = TextView(this)
            e.text = "Привычек ещё нет — создай их во вкладке «Прочее»."
            e.textSize = 14f
            e.setTextColor(cSub())
            e.setPadding(0, dp(6), 0, 0)
            box.addView(e)
        }
        for (h in habits) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.background = rcolor(cCard(), 18)
            row.setPadding(dp(14), dp(6), dp(8), dp(6))
            row.layoutParams = cardParams(10)
            row.gravity = Gravity.CENTER_VERTICAL

            val dot = View(this)
            dot.background = rcolor(habitColors[h.color], 7)
            dot.layoutParams = LinearLayout.LayoutParams(dp(16), dp(16))
            row.addView(dot)

            val cb = CheckBox(this)
            cb.isChecked = marks.contains(h.id)
            cb.text = h.name + if (h.time.isNotEmpty()) "  ·  " + h.time else ""
            cb.textSize = 15f
            cb.setTextColor(cText())
            cb.setPadding(dp(12), dp(10), dp(8), dp(10))
            cb.setOnCheckedChangeListener { _, checked ->
                val mk = loadMarks(openDay)
                if (checked) mk.add(h.id) else mk.remove(h.id)
                saveMarks(openDay, mk)
                updateReminder()
            }
            row.addView(cb)
            box.addView(row)
        }
        return outer
    }

    // ---------- ПОИСК ----------
    private fun searchView(): View {
        val outer = LinearLayout(this)
        outer.orientation = LinearLayout.VERTICAL
        outer.setPadding(dp(14), 0, dp(14), 0)
        outer.addView(headerView("Поиск", false, {}))

        val input = EditText(this)
        input.hint = "Название или текст…"
        input.setHintTextColor(cSub())
        input.setTextColor(cText())
        input.textSize = 16f
        input.setText(searchQ)
        input.background = rcolor(cCard(), 14)
        input.setPadding(dp(14), dp(12), dp(14), dp(12))
        outer.addView(input, cardParams(10))

        val chips = LinearLayout(this)
        chips.orientation = LinearLayout.HORIZONTAL
        val all = TextView(this)
        all.text = "Все"
        all.textSize = 13f
        all.setTextColor(if (searchColor < 0) cAccT() else cSub())
        all.gravity = Gravity.CENTER
        all.background = if (searchColor < 0) ripple(cAccent(), 14) else ripple(cCard(), 14)
        all.setPadding(dp(14), dp(8), dp(14), dp(8))
        all.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        chips.addView(all)
        for (i in notePalette.indices) {
            val dot = View(this)
            if (searchColor == i) {
                val sel = GradientDrawable()
                sel.setColor(notePalette[i])
                sel.cornerRadius = dp(15).toFloat()
                sel.setStroke(dp(2), cText())
                dot.background = sel
            } else {
                dot.background = ripple(notePalette[i], 15)
            }
            val p = LinearLayout.LayoutParams(dp(32), dp(32))
            p.leftMargin = dp(10)
            dot.layoutParams = p
            dot.contentDescription = "цвет " + (i + 1)
            chips.addView(dot)
        }
        outer.addView(chips, cardParams(10))

        val resBox = LinearLayout(this)
        resBox.orientation = LinearLayout.VERTICAL
        outer.addView(resBox, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        fun rebuild() {
            resBox.removeAllViews()
            val q = searchQ.lowercase(Locale.getDefault())
            val res = sortedNotes().filter { n ->
                if (searchColor >= 0 && n.color != searchColor) return@filter false
                if (q.isEmpty()) return@filter true
                n.text.lowercase(Locale.getDefault()).contains(q)
            }
            val info = TextView(this)
            info.text = if (res.isEmpty()) "Ничего не найдено" else "Найдено: " + res.size
            info.textSize = 13f
            info.setTextColor(cSub())
            info.setPadding(0, dp(10), 0, dp(2))
            resBox.addView(info)
            for (n in res) resBox.addView(noteCard(n))
        }

        all.setOnClickListener { searchColor = -1; show() }
        for (i in 0 until chips.childCount - 1) {
            val dot = chips.getChildAt(i + 1)
            dot.setOnClickListener { searchColor = i; show() }
        }

        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                searchQ = s?.toString() ?: ""
                rebuild()
            }
        })
        rebuild()
        return outer
    }

    // ---------- ПРОЧЕЕ ----------
    private fun habitRow(h: Habit): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.background = rcolor(cCard(), 16)
        row.setPadding(dp(14), dp(10), dp(8), dp(10))
        row.layoutParams = cardParams(10)
        row.gravity = Gravity.CENTER_VERTICAL

        val dot = View(this)
        dot.background = rcolor(habitColors[h.color], 8)
        dot.layoutParams = LinearLayout.LayoutParams(dp(18), dp(18))
        row.addView(dot)

        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(12), 0, 0, 0)
        val nm = TextView(this)
        nm.text = h.name
        nm.textSize = 15f
        nm.setTextColor(cText())
        col.addView(nm)
        val sub = TextView(this)
        sub.text = (when (h.freq) {
            "weekdays" -> "По будням"
            "week3" -> "3 раза в неделю"
            else -> "Каждый день"
        }) + if (h.time.isNotEmpty()) " · " + h.time else ""
        sub.textSize = 12f
        sub.setTextColor(cSub())
        col.addView(sub)
        row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val ed = TextView(this)
        ed.text = "✏️"
        ed.textSize = 14f
        ed.gravity = Gravity.CENTER
        ed.background = ripple(cBg(), 12)
        ed.layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
        ed.setOnClickListener { editHabit = h.id; habitColorSel = h.color; habitFreqSel = h.freq; screen = "hedit"; show() }
        press(ed)
        row.addView(ed)

        val del = TextView(this)
        del.text = if (armedDelete == h.id) "Точно?" else "🗑"
        del.textSize = 13f
        del.gravity = Gravity.CENTER
        del.setTextColor(if (armedDelete == h.id) Color.WHITE else cText())
        del.background = ripple(if (armedDelete == h.id) Color.parseColor("#C46A5A") else cBg(), 12)
        del.layoutParams = LinearLayout.LayoutParams(dp(48), dp(42))
        del.setOnClickListener {
            if (armedDelete == h.id) {
                val list = loadHabits().filter { it.id != h.id }
                saveHabits(list)
                val keys = prefs().all.keys.filter { it.startsWith("marks_") }
                for (k in keys) {
                    val mk = loadMarks(k.substring(6))
                    if (mk.remove(h.id)) saveMarks(k.substring(6), mk)
                }
                armedDelete = null
                updateReminder()
                show()
            } else {
                armedDelete = h.id
                show()
            }
        }
        press(del)
        row.addView(del)
        return row
    }

    private fun moreView(): View {
        val outer = LinearLayout(this)
        outer.orientation = LinearLayout.VERTICAL
        outer.setPadding(dp(14), 0, dp(14), 0)
        outer.addView(headerView("Прочее", false, {}))

        val scroll = ScrollView(this)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(0, dp(4), 0, dp(20))
        scroll.addView(box)
        outer.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val themeCard = softCard(16)
        val tT = TextView(this)
        tT.text = "Тема"
        tT.textSize = 13f
        tT.setTextColor(cSub())
        themeCard.addView(tT)
        val tRow = LinearLayout(this)
        val names = arrayOf("🌿 Мятная", "🌙 Тёмная", "🌾 Тёплая")
        for (i in 0..2) {
            val chip = TextView(this)
            chip.text = names[i]
            chip.textSize = 13f
            chip.gravity = Gravity.CENTER
            chip.setPadding(dp(10), dp(9), dp(10), dp(9))
            chip.setTextColor(if (themeIdx == i) cAccT() else cSub())
            chip.background = if (themeIdx == i) ripple(cAccent(), 14) else ripple(cBg(), 14)
            val p = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            if (i > 0) p.leftMargin = dp(8)
            chip.layoutParams = p
            chip.setOnClickListener {
                themeIdx = i
                prefs().edit().putInt("themeIdx", i).apply()
                show()
            }
            press(chip)
            tRow.addView(chip)
        }
        themeCard.addView(tRow, cardParams(10))
        box.addView(themeCard)

        val sortCard = softCard(16)
        val sT = TextView(this)
        sT.text = "Сортировка заметок"
        sT.textSize = 13f
        sT.setTextColor(cSub())
        sortCard.addView(sT)
        val sRow = LinearLayout(this)
        val sorts = arrayOf("date" to "По дате", "alpha" to "По алфавиту", "color" to "По цвету")
        for (i in sorts.indices) {
            val chip = TextView(this)
            chip.text = sorts[i].second
            chip.textSize = 13f
            chip.gravity = Gravity.CENTER
            chip.setPadding(dp(8), dp(9), dp(8), dp(9))
            chip.setTextColor(if (sortMode == sorts[i].first) cAccT() else cSub())
            chip.background = if (sortMode == sorts[i].first) ripple(cAccent(), 14) else ripple(cBg(), 14)
            val p = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            if (i > 0) p.leftMargin = dp(8)
            chip.layoutParams = p
            chip.setOnClickListener {
                sortMode = sorts[i].first
                prefs().edit().putString("sort", sortMode).apply()
                show()
            }
            press(chip)
            sRow.addView(chip)
        }
        sortCard.addView(sRow, cardParams(10))
        box.addView(sortCard, cardParams(12))

        val habCard = softCard(16)
        val hT = TextView(this)
        hT.text = "Привычки"
        hT.textSize = 16f
        hT.setTextColor(cText())
        hT.setTypeface(Typeface.DEFAULT_BOLD)
        habCard.addView(hT)
        val addB = TextView(this)
        addB.text = "+ Добавить привычку"
        addB.textSize = 14f
        addB.gravity = Gravity.CENTER
        addB.setTextColor(cAccT())
        addB.background = ripple(cAccent(), 14)
        addB.setPadding(0, dp(12), 0, dp(12))
        addB.layoutParams = cardParams(10)
        addB.setOnClickListener { editHabit = null; habitFreqSel = "daily"; habitColorSel = 3; screen = "hedit"; show() }
        press(addB)
        habCard.addView(addB)
        val habits = loadHabits()
        if (habits.isEmpty()) {
            val e = TextView(this)
            e.text = "Пока ни одной. Привычка — то, что отмечаешь по дням в календаре."
            e.textSize = 13f
            e.setTextColor(cSub())
            e.setPadding(0, dp(6), 0, 0)
            habCard.addView(e)
        }
        for (h in habits) habCard.addView(habitRow(h))
        box.addView(habCard)

        val archCard = softCard(16)
        val aT = TextView(this)
        aT.text = "Архив (" + loadIds("archiveIds").size + ")"
        aT.textSize = 16f
        aT.setTextColor(cText())
        aT.setTypeface(Typeface.DEFAULT_BOLD)
        archCard.addView(aT)
        val arch = loadIds("archiveIds")
        if (arch.isEmpty()) {
            val e = TextView(this)
            e.text = "Пусто. Заметки уходят сюда из меню «⋯»."
            e.textSize = 13f
            e.setTextColor(cSub())
            e.setPadding(0, dp(6), 0, 0)
            archCard.addView(e)
        }
        for (id in arch) {
            val n = loadNote(id) ?: continue
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(10), 0, 0)
            val stripe = View(this)
            stripe.background = rcolor(notePalette[n.color], 3)
            stripe.layoutParams = LinearLayout.LayoutParams(dp(5), dp(30))
            row.addView(stripe)
            val tv = TextView(this)
            tv.text = " " + (n.text.split("\n")[0].ifBlank { "Без названия" }).take(40)
            tv.textSize = 14f
            tv.setTextColor(cText())
            tv.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            row.addView(tv)
            val back = TextView(this)
            back.text = "Вернуть"
            back.textSize = 12f
            back.gravity = Gravity.CENTER
            back.setTextColor(cAccT())
            back.background = ripple(cAccent(), 12)
            back.setPadding(dp(12), dp(8), dp(12), dp(8))
            back.setOnClickListener {
                val a = loadIds("archiveIds")
                a.remove(id)
                saveIds("archiveIds", a)
                val ids = loadNoteIds()
                ids.add(0, id)
                saveNoteIds(ids)
                show()
            }
            press(back)
            row.addView(back)
            archCard.addView(row)
        }
        box.addView(archCard, cardParams(12))

        val trashCard = softCard(16)
        val trT = TextView(this)
        trT.text = "Корзина"
        trT.textSize = 16f
        trT.setTextColor(cText())
        trT.setTypeface(Typeface.DEFAULT_BOLD)
        trashCard.addView(trT)

        val tasksBin = loadBinTasks()
        val sb1 = TextView(this)
        sb1.text = "Задачи (" + tasksBin.size + ")"
        sb1.textSize = 13f
        sb1.setTextColor(cSub())
        sb1.setPadding(0, dp(10), 0, dp(2))
        trashCard.addView(sb1)
        if (tasksBin.isEmpty()) {
            val e = TextView(this)
            e.text = "Пусто"
            e.textSize = 13f
            e.setTextColor(cSub())
            trashCard.addView(e)
        }
        for (index in tasksBin.indices) {
            val item = tasksBin[index]
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(8), 0, 0)
            val stripe = View(this)
            stripe.background = rcolor(habitColors[item.second.color], 3)
            stripe.layoutParams = LinearLayout.LayoutParams(dp(5), dp(28))
            row.addView(stripe)
            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
            col.setPadding(dp(10), 0, 0, 0)
            val tv = TextView(this)
            tv.text = item.second.text.take(40)
            tv.textSize = 14f
            tv.setTextColor(cText())
            col.addView(tv)
            val dv = TextView(this)
            dv.text = "было: " + fmtRu(item.first)
            dv.textSize = 11f
            dv.setTextColor(cSub())
            col.addView(dv)
            row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val back = TextView(this)
            back.text = "Вернуть"
            back.textSize = 12f
            back.gravity = Gravity.CENTER
            back.setTextColor(cAccT())
            back.background = ripple(cAccent(), 12)
            back.setPadding(dp(12), dp(8), dp(12), dp(8))
            back.setOnClickListener {
                val b = loadBinTasks()
                val restored = b[index]
                b.removeAt(index)
                saveBinTasks(b)
                val list = loadDay(restored.first)
                list.add(Task(restored.second.text, false, restored.second.color))
                saveDay(restored.first, list)
                updateReminder()
                show()
            }
            press(back)
            row.addView(back)
            trashCard.addView(row)
        }

        val notesBin = loadIds("trashIds")
        val sb2 = TextView(this)
        sb2.text = "Записи (" + notesBin.size + ")"
        sb2.textSize = 13f
        sb2.setTextColor(cSub())
        sb2.setPadding(0, dp(12), 0, dp(2))
        trashCard.addView(sb2)
        if (notesBin.isEmpty()) {
            val e = TextView(this)
            e.text = "Пусто. Удалённые заметки лежат здесь вечно, пока сам не сотрёшь."
            e.textSize = 13f
            e.setTextColor(cSub())
            e.setPadding(0, dp(2), 0, 0)
            trashCard.addView(e)
        }
        for (id in notesBin) {
            val n = loadNote(id) ?: continue
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(8), 0, 0)
            val stripe = View(this)
            stripe.background = rcolor(notePalette[n.color], 3)
            stripe.layoutParams = LinearLayout.LayoutParams(dp(5), dp(28))
            row.addView(stripe)
            val tv = TextView(this)
            tv.text = " " + (n.text.split("\n")[0].ifBlank { "Без названия" }).take(40)
            tv.textSize = 14f
            tv.setTextColor(cText())
            tv.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            row.addView(tv)
            val rest = TextView(this)
            rest.text = "↩"
            rest.textSize = 16f
            rest.gravity = Gravity.CENTER
            rest.setTextColor(cAccT())
            rest.background = ripple(cAccent(), 12)
            rest.layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
            rest.setOnClickListener {
                val t = loadIds("trashIds")
                t.remove(id)
                saveIds("trashIds", t)
                val ids = loadNoteIds()
                ids.add(0, id)
                saveNoteIds(ids)
                show()
            }
            press(rest)
            row.addView(rest)
            val kill = TextView(this)
            kill.text = "✕"
            kill.textSize = 14f
            kill.gravity = Gravity.CENTER
            kill.setTextColor(cText())
            kill.background = ripple(cBg(), 12)
            kill.layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
            (kill.layoutParams as LinearLayout.LayoutParams).leftMargin = dp(6)
            kill.setOnClickListener {
                val t = loadIds("trashIds")
                t.remove(id)
                saveIds("trashIds", t)
                prefs().edit().remove("note_" + id).apply()
                show()
            }
            press(kill)
            row.addView(kill)
            trashCard.addView(row)
        }
        box.addView(trashCard, cardParams(12))

        val about = TextView(this)
        about.text = "TopONE Трекер · версия 4.1 · данные хранятся на устройстве"
        about.textSize = 12f
        about.setTextColor(cSub())
        about.gravity = Gravity.CENTER
        about.setPadding(0, dp(14), 0, 0)
        box.addView(about)

        return outer
    }

    // ---------- РЕДАКТОР ПРИВЫЧКИ ----------
    private fun habitEditor(): View {
        val outer = LinearLayout(this)
        outer.orientation = LinearLayout.VERTICAL
        outer.setPadding(dp(14), 0, dp(14), 0)
        outer.addView(headerView(
            if (editHabit != null) "Редактировать" else "Новая привычка",
            true, { screen = "more"; show() }))

        val scroll = ScrollView(this)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(0, dp(4), 0, dp(20))
        scroll.addView(box)
        outer.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val hb = editHabit?.let { id -> loadHabits().find { it.id == id } }

        val name = EditText(this)
        name.hint = "Название (например, чтение)"
        name.setHintTextColor(cSub())
        name.setTextColor(cText())
        name.textSize = 16f
        name.setText(hb?.name ?: "")
        name.background = rcolor(cCard(), 14)
        name.setPadding(dp(14), dp(13), dp(14), dp(13))
        box.addView(name, cardParams(8))

        val cT = TextView(this)
        cT.text = "Цвет"
        cT.textSize = 13f
        cT.setTextColor(cSub())
        cT.setPadding(0, dp(16), 0, dp(6))
        box.addView(cT)
        val cRow = LinearLayout(this)
        for (i in habitColors.indices) {
            val dot = TextView(this)
            dot.text = if (i == habitColorSel) "✓" else ""
            dot.gravity = Gravity.CENTER
            dot.textSize = 13f
            dot.setTextColor(Color.WHITE)
            dot.background = ripple(habitColors[i], 15)
            val p = LinearLayout.LayoutParams(dp(34), dp(34))
            p.rightMargin = dp(7)
            dot.layoutParams = p
            dot.setOnClickListener { habitColorSel = i; show() }
            press(dot)
            cRow.addView(dot)
        }
        box.addView(cRow)

        val fT = TextView(this)
        fT.text = "Частота"
        fT.textSize = 13f
        fT.setTextColor(cSub())
        fT.setPadding(0, dp(16), 0, dp(6))
        box.addView(fT)
        val fRow = LinearLayout(this)
        val freqs = arrayOf("daily" to "Каждый день", "weekdays" to "Будни", "week3" to "3 раза в неделю")
        for (i in freqs.indices) {
            val chip = TextView(this)
            chip.text = freqs[i].second
            chip.textSize = 12f
            chip.gravity = Gravity.CENTER
            chip.setPadding(dp(8), dp(9), dp(8), dp(9))
            chip.setTextColor(if (habitFreqSel == freqs[i].first) cAccT() else cSub())
            chip.background = if (habitFreqSel == freqs[i].first) ripple(cAccent(), 14) else ripple(cCard(), 14)
            val p = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            if (i > 0) p.leftMargin = dp(6)
            chip.layoutParams = p
            chip.setOnClickListener { habitFreqSel = freqs[i].first; show() }
            press(chip)
            fRow.addView(chip)
        }
        box.addView(fRow)

        val tiT = TextView(this)
        tiT.text = "Время напоминания (не обязательно)"
        tiT.textSize = 13f
        tiT.setTextColor(cSub())
        tiT.setPadding(0, dp(16), 0, dp(6))
        box.addView(tiT)
        val timeF = EditText(this)
        timeF.hint = "например, 20:00"
        timeF.setHintTextColor(cSub())
        timeF.setTextColor(cText())
        timeF.textSize = 16f
        timeF.setText(hb?.time ?: "")
        timeF.background = rcolor(cCard(), 14)
        timeF.setPadding(dp(14), dp(13), dp(14), dp(13))
        box.addView(timeF, cardParams(4))

        val save = TextView(this)
        save.text = "Сохранить"
        save.gravity = Gravity.CENTER
        save.textSize = 15f
        save.setTypeface(Typeface.DEFAULT_BOLD)
        save.setTextColor(cAccT())
        save.background = ripple(cAccent(), 16)
        save.setPadding(0, dp(14), 0, dp(14))
        save.setOnClickListener {
            val nmText = name.text.toString().trim().replace("|", "/")
            if (nmText.isEmpty()) {
                screen = "more"
                show()
                return@setOnClickListener
            }
            val tm = timeF.text.toString().trim()
            val list = loadHabits()
            if (hb != null) {
                val idx = list.indexOfFirst { it.id == hb.id }
                if (idx >= 0) list[idx] = Habit(hb.id, nmText, habitColorSel, habitFreqSel, tm)
            } else {
                list.add(Habit(System.currentTimeMillis().toString(), nmText, habitColorSel, habitFreqSel, tm))
            }
            saveHabits(list)
            updateReminder()
            screen = "more"
            show()
        }
        press(save)
        box.addView(save, cardParams(16))

        return outer
    }

    // ---------- УВЕДОМЛЕНИЕ ----------
    private fun updateReminder() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED) {
            return
        }
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel("reminder_ch", "Напоминания",
                    NotificationManager.IMPORTANCE_DEFAULT))
        }
        val key = todayKey()
        val undoneTasks = loadDay(key).count { !it.done }
        val undoneHabits = loadHabits().filter { requiredOn(it, key) && !loadMarks(key).contains(it.id) }
        val hasSomething = undoneTasks > 0 || undoneHabits.isNotEmpty()
        if (notifyEnabled && hasSomething) {
            val text = when {
                undoneTasks > 0 && undoneHabits.isNotEmpty() ->
                    "Задач осталось: $undoneTasks · Привычек: " + undoneHabits.size
                undoneTasks > 0 -> "Задач осталось: $undoneTasks"
                else -> "Осталось: " + undoneHabits.take(2).joinToString(", ") {
                    it.name + if (it.time.isNotEmpty()) " · " + it.time else ""
                }
            }
            val b = if (Build.VERSION.SDK_INT >= 26) {
                Notification.Builder(this, "reminder_ch")
            } else {
                Notification.Builder(this)
            }
            b.setContentTitle("TopONE Трекер")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
            nm.notify(1, b.build())
        } else {
            nm.cancel(1)
        }
    }
}


