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

    private data class Task(val text: String, val done: Boolean, val color: Int)
    private data class Note(val id: Long, val color: Int, val time: Long, val text: String)

    private val palette = intArrayOf(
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

    private var screen = "calendar"
    private var openDay = ""
    private var editingNote = -1L
    private var editorSeed = ""
    private var noteColorSelected = 4
    private var selectedColor = 5
    private var viewYear = 2026
    private var viewMonth = 11
    private var darkTheme = true
    private var notifyEnabled = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadSettings()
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
            commitEditor()
            screen = "notes"
            show()
        } else if (screen == "day") {
            screen = "calendar"
            show()
        } else {
            super.onBackPressed()
        }
    }

    private fun cBg() = Color.parseColor(if (darkTheme) "#0F1115" else "#F4F6FA")
    private fun cCard() = Color.parseColor(if (darkTheme) "#1C1F26" else "#FFFFFF")
    private fun cText() = if (darkTheme) Color.WHITE else Color.parseColor("#1A1D23")
    private fun cSub() = Color.parseColor(if (darkTheme) "#8A8F98" else "#5F6470")
    private fun cAccent() = Color.parseColor("#4C6EF5")

    private fun prefs() = getSharedPreferences("tracker", Context.MODE_PRIVATE)

    private fun loadSettings() {
        darkTheme = (prefs().getString("theme", "dark") ?: "dark") == "dark"
        notifyEnabled = (prefs().getString("notify", "1") ?: "1") == "1"
    }

    private fun saveSettings() {
        prefs().edit()
            .putString("theme", if (darkTheme) "dark" else "light")
            .putString("notify", if (notifyEnabled) "1" else "0")
            .apply()
    }

    private fun rcolor(color: Int, radiusDp: Int): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(color)
        d.cornerRadius = dp(radiusDp).toFloat()
        return d
    }

    private fun ripple(bgColor: Int, radiusDp: Int): RippleDrawable {
        val mask = rcolor(Color.WHITE, radiusDp)
        val color = if (darkTheme)
            ColorStateList.valueOf(Color.parseColor("#26FFFFFF"))
        else
            ColorStateList.valueOf(Color.parseColor("#1A000000"))
        return RippleDrawable(color, rcolor(bgColor, radiusDp), mask)
    }

    private fun press(v: View) {
        v.setOnTouchListener { view, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN ->
                    view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(70).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    view.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
            }
            false
        }
    }

    private fun show() {
        setContentView(buildRoot())
    }

    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun keyFor(year: Int, month: Int, day: Int): String {
        val c = Calendar.getInstance()
        c.set(year, month, day, 12, 0, 0)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)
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

    private fun loadNotes(): ArrayList<Note> {
        val ids = (prefs().getString("noteIds", "") ?: "").split(",")
            .filter { it.isNotBlank() }
        val list = ArrayList<Note>()
        for (id in ids) {
            val n = loadNote(id.toLongOrNull() ?: 0L)
            if (n != null) list.add(n)
        }
        list.sortByDescending { it.time }
        return list
    }

    private fun loadNote(id: Long): Note? {
        val raw = prefs().getString("note_" + id, "") ?: return null
        val parts = raw.split("|", limit = 3)
        if (parts.size < 3) return null
        return Note(
            id,
            parts[0].toIntOrNull() ?: 5,
            parts[1].toLongOrNull() ?: 0L,
            parts[2]
        )
    }

    private fun storeNote(id: Long, color: Int, text: String) {
        prefs().edit()
            .putString("note_" + id, color.toString() + "|" + System.currentTimeMillis().toString() + "|" + text)
            .apply()
    }

    private fun addNote(color: Int, text: String): Long {
        val id = System.currentTimeMillis()
        val ids = (prefs().getString("noteIds", "") ?: "").split(",")
            .filter { it.isNotBlank() }.toMutableList()
        ids.add(id.toString())
        prefs().edit().putString("noteIds", ids.joinToString(",")).apply()
        storeNote(id, color, text)
        return id
    }

    private fun noteToBin(id: Long) {
        val ids = (prefs().getString("noteIds", "") ?: "").split(",")
            .filter { it.isNotBlank() && it != id.toString() }
        val binIds = (prefs().getString("binNoteIds", "") ?: "").split(",")
            .filter { it.isNotBlank() }.toMutableList()
        binIds.add(id.toString())
        prefs().edit()
            .putString("noteIds", ids.joinToString(","))
            .putString("binNoteIds", binIds.joinToString(","))
            .apply()
    }

    private fun noteFromBin(id: Long) {
        val ids = (prefs().getString("noteIds", "") ?: "").split(",")
            .filter { it.isNotBlank() }.toMutableList()
        ids.add(id.toString())
        val binIds = (prefs().getString("binNoteIds", "") ?: "").split(",")
            .filter { it.isNotBlank() && it != id.toString() }
        prefs().edit()
            .putString("noteIds", ids.joinToString(","))
            .putString("binNoteIds", binIds.joinToString(","))
            .apply()
    }

    private fun binNoteIds(): ArrayList<Long> {
        val list = ArrayList<Long>()
        val raw = (prefs().getString("binNoteIds", "") ?: "").split(",")
        for (s in raw) {
            val id = s.toLongOrNull()
            if (id != null && prefs().contains("note_" + id)) list.add(id)
        }
        return list
    }

    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()

    private fun cardParams(top: Int): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        p.topMargin = dp(top)
        return p
    }

    private fun buildRoot(): View {
        window.statusBarColor = cBg()
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(cBg())

        val body: View = when (screen) {
            "calendar" -> calendarView()
            "day" -> dayView()
            "notes" -> notesView()
            "note" -> noteEditor()
            "bin" -> binView()
            else -> moreView()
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
        row.setPadding(0, dp(8), 0, dp(4))
        if (withBack) {
            val back = TextView(this)
            back.text = "‹"
            back.textSize = 24f
            back.setTextColor(cText())
            back.gravity = Gravity.CENTER
            back.background = ripple(cCard(), 12)
            back.layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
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
        val pad = dp(6)
        bar.setPadding(pad, pad, pad, pad)

        val tabs = arrayOf(
            arrayOf("Календарь", "📅"),
            arrayOf("Записи", "📝"),
            arrayOf("Корзина", "🗑"),
            arrayOf("Ещё", "☰")
        )
        val names = arrayOf("calendar", "notes", "bin", "more")
        for (i in tabs.indices) {
            val item = LinearLayout(this)
            item.orientation = LinearLayout.VERTICAL
            item.gravity = Gravity.CENTER
            item.background = ripple(cCard(), 12)
            item.setPadding(0, dp(4), 0, dp(4))

            val active = screen == names[i]
            val icon = TextView(this)
            icon.text = tabs[i][1]
            icon.textSize = 17f
            icon.gravity = Gravity.CENTER
            item.addView(icon)
            val label = TextView(this)
            label.text = tabs[i][0]
            label.textSize = 10f
            label.gravity = Gravity.CENTER
            label.setTextColor(if (active) cAccent() else cSub())
            item.addView(label)

            item.setOnClickListener { screen = names[i]; show() }
            val p = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            item.layoutParams = p
            press(item)
            bar.addView(item)
        }
        return bar
    }

    private fun calendarView(): View {
        val outer = LinearLayout(this)
        outer.orientation = LinearLayout.VERTICAL
        outer.setPadding(dp(12), 0, dp(12), 0)
        outer.addView(headerView("Календарь", false, {}))

        val nav = LinearLayout(this)
        nav.orientation = LinearLayout.HORIZONTAL
        nav.gravity = Gravity.CENTER
        nav.setPadding(0, dp(6), 0, dp(2))

        val prev = TextView(this)
        prev.text = "‹"
        prev.gravity = Gravity.CENTER
        prev.textSize = 20f
        prev.setTextColor(cText())
        prev.background = ripple(cCard(), 14)
        prev.layoutParams = LinearLayout.LayoutParams(dp(48), dp(42))
        prev.setOnClickListener {
            viewMonth--
            if (viewMonth < 0) { viewMonth = 11; viewYear-- }
            show()
        }
        press(prev)
        nav.addView(prev)

        val mTitle = TextView(this)
        val sdf = SimpleDateFormat("LLLL yyyy", Locale("ru"))
        val mc = Calendar.getInstance()
        mc.set(viewYear, viewMonth, 1, 12, 0, 0)
        mTitle.text = sdf.format(mc.time)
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
        next.background = ripple(cCard(), 14)
        next.layoutParams = LinearLayout.LayoutParams(dp(48), dp(42))
        next.setOnClickListener {
            viewMonth++
            if (viewMonth > 11) { viewMonth = 0; viewYear++ }
            show()
        }
        press(next)
        nav.addView(next)
        outer.addView(nav)

        val scroll = ScrollView(this)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        scroll.addView(box)

        val week = arrayOf("ПН", "ВТ", "СР", "ЧТ", "ПТ", "СБ", "ВС")
        val wrow = LinearLayout(this)
        for (w in week) {
            val tv = TextView(this)
            tv.text = w
            tv.gravity = Gravity.CENTER
            tv.textSize = 12f
            tv.setTextColor(cSub())
            tv.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            wrow.addView(tv)
        }
        box.addView(wrow, cardParams(6))

        val first = Calendar.getInstance()
        first.set(viewYear, viewMonth, 1, 12, 0, 0)
        val offset = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val daysIn = first.getActualMaximum(Calendar.DAY_OF_MONTH)
        val tc = Calendar.getInstance()
        val todayY = tc.get(Calendar.YEAR)
        val todayM = tc.get(Calendar.MONTH)
        val todayD = tc.get(Calendar.DAY_OF_MONTH)

        var cell = 0
        var row: LinearLayout? = null
        for (d in 1..daysIn + offset) {
            if (cell % 7 == 0) {
                row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                box.addView(row, cardParams(2))
            }
            val cellBox = LinearLayout(this)
            cellBox.orientation = LinearLayout.VERTICAL
            cellBox.gravity = Gravity.CENTER
            val dayNum = d - offset + 1
            if (dayNum >= 1) {
                val key = keyFor(viewYear, viewMonth, dayNum)
                val day = loadDay(key)
                var done = 0
                for (t in day) if (t.done) done++
                val isToday = viewYear == todayY && viewMonth == todayM && dayNum == todayD
                if (isToday) {
                    cellBox.background = rcolor(cAccent(), 10)
                }
                cellBox.setOnClickListener {
                    openDay = key
                    screen = "day"
                    show()
                }
                val num = TextView(this)
                num.text = dayNum.toString()
                num.textSize = 14f
                num.gravity = Gravity.CENTER
                num.setTextColor(if (isToday) Color.WHITE else cText())
                num.setPadding(0, dp(4), 0, 0)
                cellBox.addView(num)
                if (day.isNotEmpty()) {
                    val dot = View(this)
                    dot.background = rcolor(
                        if (done == day.size) Color.parseColor("#46A758")
                        else Color.parseColor("#E5484D"), 2)
                    val dp2 = LinearLayout.LayoutParams(dp(9), dp(9))
                    dp2.topMargin = dp(5)
                    cellBox.addView(dot, dp2)
                }
            }
            val p = LinearLayout.LayoutParams(0, dp(54), 1f)
            p.setMargins(dp(1), dp(1), dp(1), dp(1))
            row!!.addView(cellBox, p)
            cell++
        }

        outer.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        return outer
    }

    private fun dayView(): View {
        val key = openDay
        val tasks = loadDay(key)
        var done = 0
        for (t in tasks) if (t.done) done++

        val outer = LinearLayout(this)
        outer.orientation = LinearLayout.VERTICAL
        outer.setPadding(dp(12), 0, dp(12), 0)

        val pd = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(key) ?: Date()
        val dfd = SimpleDateFormat("d MMMM yyyy", Locale("ru"))
        outer.addView(headerView(dfd.format(pd), true, { screen = "calendar"; show() }))

        val scroll = ScrollView(this)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(0, dp(4), 0, dp(8))
        scroll.addView(box)

        val counter = TextView(this)
        counter.text = "Выполнено: $done из ${tasks.size}"
        counter.textSize = 14f
        counter.setTextColor(cSub())
        box.addView(counter)

        val input = EditText(this)
        input.hint = "Новая задача на этот день"
        input.setHintTextColor(cSub())
        input.setTextColor(cText())
        input.textSize = 16f
        input.setPadding(dp(16), dp(14), dp(16), dp(14))
        input.background = rcolor(cCard(), 14)
        box.addView(input, cardParams(8))

        val add = TextView(this)
        add.text = "Добавить"
        add.gravity = Gravity.CENTER
        add.textSize = 15f
        add.setTypeface(Typeface.DEFAULT_BOLD)
        add.setTextColor(Color.WHITE)
        add.background = ripple(cAccent(), 14)
        add.setPadding(0, dp(13), 0, dp(13))
        add.setOnClickListener {
            val text = input.text.toString().trim()
                .replace("|", " ").replace("\n", " ")
            if (text.isNotEmpty()) {
                val list = loadDay(key)
                list.add(Task(text, false, selectedColor))
                saveDay(key, list)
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
        for (i in palette.indices) {
            val dot = TextView(this)
            dot.text = if (i == selectedColor) "✓" else ""
            dot.gravity = Gravity.CENTER
            dot.textSize = 14f
            dot.setTextColor(Color.WHITE)
            dot.background = ripple(palette[i], 12)
            val p = LinearLayout.LayoutParams(dp(34), dp(34))
            p.rightMargin = dp(5)
            dot.layoutParams = p
            dot.setOnClickListener { selectedColor = i; show() }
            press(dot)
            prow.addView(dot)
        }
        box.addView(prow, cardParams(2))

        val lt = TextView(this)
        lt.text = "Задачи дня"
        lt.textSize = 17f
        lt.setTextColor(cText())
        lt.setTypeface(Typeface.DEFAULT_BOLD)
        lt.setPadding(0, dp(16), 0, dp(4))
        box.addView(lt)

        if (tasks.isEmpty()) {
            val empty = TextView(this)
            empty.text = "В этот день задач пока нет"
            empty.textSize = 14f
            empty.setTextColor(cSub())
            empty.setPadding(0, dp(8), 0, 0)
            box.addView(empty)
        }
        for (index in tasks.indices) {
            box.addView(taskRow(key, index))
        }

        val hint = TextView(this)
        hint.text = "Удерживай задачу, чтобы убрать её в корзину"
        hint.textSize = 12f
        hint.setTextColor(cSub())
        hint.setPadding(0, dp(10), 0, dp(4))
        box.addView(hint)

        outer.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        return outer
    }

    private fun taskRow(key: String, index: Int): View {
        val tasks = loadDay(key)
        val t = tasks[index]
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.background = rcolor(cCard(), 16)
        row.layoutParams = cardParams(8)

        val stripe = View(this)
        stripe.setBackgroundColor(palette[t.color])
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
            val list = loadDay(key)
            if (index < list.size) {
                list[index] = Task(t.text, checked, t.color)
                saveDay(key, list)
                updateReminder()
                show()
            }
        }
        cb.setOnLongClickListener {
            val list = loadDay(key)
            if (index < list.size) {
                list.removeAt(index)
                saveDay(key, list)
                val bin = loadBinTasks()
                bin.add(Pair(key, Task(t.text, false, t.color)))
                saveBinTasks(bin)
                updateReminder()
                show()
            }
            true
        }
        row.addView(cb)
        return row
    }

    private fun notesView(): View {
        val outer = FrameLayout(this)

        val scroll = ScrollView(this)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(12), 0, dp(12), dp(12))
        scroll.addView(box)
        outer.addView(scroll, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        box.addView(headerView("Записи", false, {}))

        val notes = loadNotes()
        if (notes.isEmpty()) {
            val empty = TextView(this)
            empty.text = "Пока нет записей. Нажми «+», чтобы создать первую — сценарии, мысли, идеи."
            empty.textSize = 14f
            empty.setTextColor(cSub())
            empty.setPadding(0, dp(12), 0, 0)
            box.addView(empty)
        }
        val df = SimpleDateFormat("d MMM", Locale("ru"))
        for (note in notes) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.background = rcolor(cCard(), 16)
            row.layoutParams = cardParams(8)
            row.setPadding(0, dp(12), dp(12), dp(12))
            row.gravity = Gravity.CENTER_VERTICAL

            val stripe = View(this)
            stripe.setBackgroundColor(palette[note.color])
            stripe.layoutParams = LinearLayout.LayoutParams(dp(5), ViewGroup.LayoutParams.MATCH_PARENT)
            row.addView(stripe)

            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
            col.setPadding(dp(12), 0, 0, 0)
            val lines = note.text.split("\n")
            val title = TextView(this)
            title.text = if (lines.isEmpty()) "Запись" else lines[0]
            title.textSize = 16f
            title.setTextColor(cText())
            title.setSingleLine(true)
            col.addView(title)
            if (lines.size > 1 && lines[1].isNotBlank()) {
                val preview = TextView(this)
                preview.text = lines[1]
                preview.textSize = 13f
                preview.setTextColor(cSub())
                preview.setSingleLine(true)
                col.addView(preview)
            }
            row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            val time = TextView(this)
            time.text = df.format(Date(note.time))
            time.textSize = 12f
            time.setTextColor(cSub())
            row.addView(time)

            row.setOnClickListener {
                editingNote = note.id
                editorSeed = note.text
                noteColorSelected = note.color
                screen = "note"
                show()
            }
            row.setOnLongClickListener {
                noteToBin(note.id)
                show()
                true
            }
            box.addView(row)
        }

        val hint = TextView(this)
        hint.text = "Удерживай запись, чтобы убрать её в корзину"
        hint.textSize = 12f
        hint.setTextColor(cSub())
        hint.setPadding(0, dp(12), 0, 0)
        box.addView(hint)

        val fab = TextView(this)
        fab.text = "+"
        fab.textSize = 26f
        fab.setTextColor(Color.WHITE)
        fab.gravity = Gravity.CENTER
        fab.background = ripple(cAccent(), 28)
        val fp = FrameLayout.LayoutParams(dp(58), dp(58), Gravity.BOTTOM or Gravity.END)
        fp.rightMargin = dp(16)
        fp.bottomMargin = dp(16)
        fab.layoutParams = fp
        fab.setOnClickListener {
            editingNote = -1L
            editorSeed = ""
            noteColorSelected = 4
            screen = "note"
            show()
        }
        press(fab)
        outer.addView(fab)

        return outer
    }

    private fun noteEditor(): View {
        val outer = LinearLayout(this)
        outer.orientation = LinearLayout.VERTICAL
        outer.setPadding(dp(12), 0, dp(12), 0)
        outer.addView(headerView("Запись", true, {
            commitEditor()
            screen = "notes"
            show()
        }))

        val field = EditText(this)
        field.hint = "Текст записи"
        field.setHintTextColor(cSub())
        field.setTextColor(cText())
        field.textSize = 16f
        field.setText(editorSeed)
        field.minLines = 6
        field.gravity = Gravity.TOP
        field.setPadding(dp(16), dp(14), dp(16), dp(14))
        field.background = rcolor(cCard(), 14)
        outer.addView(field, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(8) })

        val pt = TextView(this)
        pt.text = "Цвет записи"
        pt.textSize = 13f
        pt.setTextColor(cSub())
        pt.setPadding(0, dp(10), 0, dp(6))
        outer.addView(pt)

        val prow = LinearLayout(this)
        prow.orientation = LinearLayout.HORIZONTAL
        for (i in palette.indices) {
            val dot = TextView(this)
            dot.text = if (i == noteColorSelected) "✓" else ""
            dot.gravity = Gravity.CENTER
            dot.textSize = 14f
            dot.setTextColor(Color.WHITE)
            dot.background = ripple(palette[i], 12)
            val p = LinearLayout.LayoutParams(dp(34), dp(34))
            p.rightMargin = dp(5)
            dot.layoutParams = p
            dot.setOnClickListener {
                editorSeed = field.text.toString()
                noteColorSelected = i
                if (editingNote != -1L) storeNote(editingNote, i, editorSeed)
                show()
            }
            press(dot)
            prow.addView(dot)
        }
        outer.addView(prow, cardParams(2))

        val del = TextView(this)
        del.text = "Удалить в корзину"
        del.gravity = Gravity.CENTER
        del.textSize = 14f
        del.setTextColor(Color.WHITE)
        del.background = ripple(Color.parseColor("#B4463F"), 14)
        del.setPadding(0, dp(12), 0, dp(12))
        del.setOnClickListener {
            if (editingNote != -1L) {
                noteToBin(editingNote)
                editingNote = -1L
                editorSeed = ""
            }
            screen = "notes"
            show()
        }
        press(del)
        outer.addView(del, cardParams(12))

        return outer
    }

    private fun commitEditor() {
        val text = editorSeed
        if (text.isBlank()) return
        if (editingNote == -1L) {
            addNote(noteColorSelected, text)
            editingNote = -1L
            editorSeed = ""
        }
    }

    private fun binView(): View {
        val scroll = ScrollView(this)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(12), 0, dp(12), dp(12))
        scroll.addView(box)
        box.addView(headerView("Корзина", false, {}))

        val tasksBin = loadBinTasks()
        val st1 = TextView(this)
        st1.text = "Задачи"
        st1.textSize = 15f
        st1.setTextColor(cText())
        st1.setTypeface(Typeface.DEFAULT_BOLD)
        st1.setPadding(0, dp(10), 0, dp(2))
        box.addView(st1)
        if (tasksBin.isEmpty()) {
            val e = TextView(this)
            e.text = "Пусто"
            e.textSize = 13f
            e.setTextColor(cSub())
            box.addView(e)
        }
        for (index in tasksBin.indices) {
            val item = tasksBin[index]
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.background = rcolor(cCard(), 16)
            row.setPadding(dp(14), dp(10), dp(8), dp(10))
            row.layoutParams = cardParams(8)
            row.gravity = Gravity.CENTER_VERTICAL

            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
            val tv = TextView(this)
            tv.text = item.second.text
            tv.textSize = 15f
            tv.setTextColor(cText())
            col.addView(tv)
            val dv = TextView(this)
            val pd = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(item.first) ?: Date()
            dv.text = "было: " + SimpleDateFormat("d MMMM yyyy", Locale("ru")).format(pd)
            dv.textSize = 12f
            dv.setTextColor(cSub())
            col.addView(dv)
            row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            val back = TextView(this)
            back.text = "Вернуть"
            back.gravity = Gravity.CENTER
            back.textSize = 13f
            back.setTextColor(Color.WHITE)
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
            box.addView(row)
        }

        val notesBin = binNoteIds()
        val st2 = TextView(this)
        st2.text = "Записи"
        st2.textSize = 15f
        st2.setTextColor(cText())
        st2.setTypeface(Typeface.DEFAULT_BOLD)
        st2.setPadding(0, dp(16), 0, dp(2))
        box.addView(st2)
        if (notesBin.isEmpty()) {
            val e = TextView(this)
            e.text = "Пусто"
            e.textSize = 13f
            e.setTextColor(cSub())
            box.addView(e)
        }
        for (id in notesBin) {
            val note = loadNote(id) ?: continue
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.background = rcolor(cCard(), 16)
            row.setPadding(dp(14), dp(10), dp(8), dp(10))
            row.layoutParams = cardParams(8)
            row.gravity = Gravity.CENTER_VERTICAL

            val tv = TextView(this)
            tv.text = note.text.split("\n")[0]
            tv.textSize = 15f
            tv.setTextColor(cText())
            tv.setSingleLine(true)
            row.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            val back = TextView(this)
            back.text = "Вернуть"
            back.gravity = Gravity.CENTER
            back.textSize = 13f
            back.setTextColor(Color.WHITE)
            back.background = ripple(cAccent(), 12)
            back.setPadding(dp(12), dp(8), dp(12), dp(8))
            back.setOnClickListener { noteFromBin(id); show() }
            press(back)
            row.addView(back)
            box.addView(row)
        }
        return scroll
    }

    private fun moreView(): View {
        val scroll = ScrollView(this)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(12), 0, dp(12), dp(12))
        scroll.addView(box)
        box.addView(headerView("Ещё", false, {}))

        val acc = LinearLayout(this)
        acc.orientation = LinearLayout.VERTICAL
        acc.background = rcolor(cCard(), 16)
        acc.setPadding(dp(14), dp(12), dp(14), dp(12))
        val accT = TextView(this)
        accT.text = "Аккаунт и синхронизация"
        accT.textSize = 15f
        accT.setTextColor(cText())
        acc.addView(accT)
        val accS = TextView(this)
        accS.text = "Вход через Google и перенос данных между устройствами — следующий шаг (Firebase)"
        accS.textSize = 12f
        accS.setTextColor(cSub())
        accS.setPadding(0, dp(3), 0, 0)
        acc.addView(accS)
        box.addView(acc, cardParams(6))

        val tl = TextView(this)
        tl.text = "Тема оформления"
        tl.textSize = 13f
        tl.setTextColor(cSub())
        tl.setPadding(0, dp(14), 0, dp(6))
        box.addView(tl)

        val trow = LinearLayout(this)
        val darkB = TextView(this)
        darkB.text = "Тёмная"
        darkB.gravity = Gravity.CENTER
        darkB.textSize = 14f
        darkB.setPadding(0, dp(12), 0, dp(12))
        darkB.setTextColor(if (darkTheme) Color.WHITE else cSub())
        darkB.background = if (darkTheme) ripple(cAccent(), 20) else ripple(cCard(), 20)
        darkB.setOnClickListener { darkTheme = true; saveSettings(); show() }
        press(darkB)
        trow.addView(darkB, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val lightB = TextView(this)
        lightB.text = "Светлая"
        lightB.gravity = Gravity.CENTER
        lightB.textSize = 14f
        lightB.setPadding(0, dp(12), 0, dp(12))
        lightB.setTextColor(if (!darkTheme) Color.WHITE else cSub())
        lightB.background = if (!darkTheme) ripple(cAccent(), 20) else ripple(cCard(), 20)
        lightB.setOnClickListener { darkTheme = false; saveSettings(); show() }
        press(lightB)
        val p2 = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        p2.leftMargin = dp(8)
        trow.addView(lightB, p2)
        box.addView(trow)

        val nRow = LinearLayout(this)
        nRow.orientation = LinearLayout.VERTICAL
        nRow.background = rcolor(cCard(), 16)
        nRow.setPadding(dp(14), dp(12), dp(14), dp(12))
        val nCb = CheckBox(this)
        nCb.isChecked = notifyEnabled
        nCb.text = "Напоминание, пока есть незакрытые задачи"
        nCb.textSize = 14f
        nCb.setTextColor(cText())
        nCb.setOnCheckedChangeListener { _, checked ->
            notifyEnabled = checked
            saveSettings()
            updateReminder()
        }
        nRow.addView(nCb)
        box.addView(nRow, cardParams(14))

        val clear = TextView(this)
        clear.text = "Очистить корзину"
        clear.gravity = Gravity.CENTER
        clear.textSize = 14f
        clear.setTextColor(cText())
        clear.background = ripple(cCard(), 14)
        clear.setPadding(0, dp(12), 0, dp(12))
        clear.setOnClickListener {
            saveBinTasks(ArrayList())
            val edit = prefs().edit()
            for (id in binNoteIds()) edit.remove("note_" + id)
            edit.putString("binNoteIds", "").apply()
            show()
        }
        press(clear)
        box.addView(clear, cardParams(14))

        val about = TextView(this)
        about.text = "TopONE Трекер, версия 3.0"
        about.textSize = 12f
        about.setTextColor(cSub())
        about.setPadding(0, dp(16), 0, 0)
        box.addView(about)

        return scroll
    }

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
        val undone = loadDay(todayKey()).count { !it.done }
        if (notifyEnabled && undone > 0) {
            val b = if (Build.VERSION.SDK_INT >= 26) {
                Notification.Builder(this, "reminder_ch")
            } else {
                Notification.Builder(this)
            }
            b.setContentTitle("TopONE Трекер")
                .setContentText("Напоминание: осталось задач — $undone")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
            nm.notify(1, b.build())
        } else {
            nm.cancel(1)
        }
    }
}



