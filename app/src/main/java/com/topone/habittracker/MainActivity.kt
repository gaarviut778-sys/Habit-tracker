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
import android.view.ViewAnimationUtils
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private data class Task(val text: String, val done: Boolean, val color: Int)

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

    private val tabs = arrayOf("Сегодня", "Неделя", "Месяц", "Корзина", "Настройки")

    private var tab = 0
    private var selectedColor = 5
    private var viewYear = 2026
    private var viewMonth = 11
    private var selectedDay = ""
    private var darkTheme = true
    private var notifyEnabled = true
    private var animate = false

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
            ColorStateList.valueOf(Color.parseColor("#33FFFFFF"))
        else
            ColorStateList.valueOf(Color.parseColor("#22000000"))
        return RippleDrawable(color, rcolor(bgColor, radiusDp), mask)
    }

    private fun press(v: View) {
        v.setOnTouchListener { view, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN ->
                    view.animate().scaleX(0.95f).scaleY(0.95f).setDuration(80).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    view.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
            }
            false
        }
    }

    private fun show() {
        val v = buildRoot()
        setContentView(v)
        if (animate) {
            animate = false
            v.post {
                val cx = v.width / 2
                val cy = v.height / 2
                val radius = Math.max(v.width, v.height).toFloat()
                val reveal = ViewAnimationUtils.createCircularReveal(v, cx, cy, 0f, radius)
                reveal.duration = 420
                reveal.start()
            }
        }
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

    private fun loadBin(): ArrayList<Pair<String, Task>> {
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

    private fun saveBin(list: List<Pair<String, Task>>) {
        val sb = StringBuilder()
        for (item in list) {
            sb.append(item.first).append("|").append(item.second.color).append("|")
                .append(item.second.text).append("\n")
        }
        prefs().edit().putString("deleted", sb.toString()).apply()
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
        root.setPadding(dp(16), dp(12), dp(16), dp(12))
        root.addView(header())
        root.addView(tabsRow())
        val body: View = when (tab) {
            0 -> todayView()
            1 -> weekView()
            2 -> monthView()
            3 -> binView()
            else -> settingsView()
        }
        root.addView(body, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        return root
    }

    private fun header(): View {
        val v = LinearLayout(this)
        v.orientation = LinearLayout.VERTICAL
        val title = TextView(this)
        title.text = "TopONE Трекер"
        title.textSize = 24f
        title.setTextColor(cText())
        title.setTypeface(Typeface.DEFAULT_BOLD)
        v.addView(title)
        val dateLine = TextView(this)
        val sdf = SimpleDateFormat("EEEE, d MMMM yyyy", Locale("ru"))
        dateLine.text = sdf.format(Date())
        dateLine.textSize = 13f
        dateLine.setTextColor(cSub())
        dateLine.setPadding(0, dp(2), 0, dp(10))
        v.addView(dateLine)
        return v
    }

    private fun tabsRow(): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        for (i in tabs.indices) {
            val pill = TextView(this)
            pill.text = tabs[i]
            pill.gravity = Gravity.CENTER
            pill.textSize = 12f
            pill.setPadding(dp(2), dp(9), dp(2), dp(9))
            pill.setTextColor(if (i == tab) Color.WHITE else cSub())
            pill.background = if (i == tab) ripple(cAccent(), 20) else ripple(cCard(), 20)
            val p = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            if (i > 0) p.leftMargin = dp(5)
            pill.layoutParams = p
            pill.setOnClickListener {
                if (tab != i) { tab = i; animate = true; show() }
            }
            press(pill)
            row.addView(pill)
        }
        return row
    }

    private fun todayView(): View {
        val key = todayKey()
        val tasks = loadDay(key)
        var done = 0
        for (t in tasks) if (t.done) done++

        val outer = LinearLayout(this)
        outer.orientation = LinearLayout.VERTICAL
        val scroll = ScrollView(this)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(0, dp(8), 0, dp(8))
        scroll.addView(box)

        val counter = TextView(this)
        counter.text = "Выполнено: $done из ${tasks.size}"
        counter.textSize = 14f
        counter.setTextColor(cSub())
        box.addView(counter)

        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        bar.max = if (tasks.isEmpty()) 1 else tasks.size
        bar.progress = done
        bar.progressTintList = ColorStateList.valueOf(cAccent())
        bar.backgroundTintList = ColorStateList.valueOf(cCard())
        box.addView(bar, cardParams(8))

        val input = EditText(this)
        input.hint = "Новая задача на сегодня"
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
                tasks.add(Task(text, false, selectedColor))
                saveDay(key, tasks)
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
            dot.setOnClickListener {
                selectedColor = i
                show()
            }
            press(dot)
            prow.addView(dot)
        }
        box.addView(prow, cardParams(2))

        val lt = TextView(this)
        lt.text = "Задачи на сегодня"
        lt.textSize = 17f
        lt.setTextColor(cText())
        lt.setTypeface(Typeface.DEFAULT_BOLD)
        lt.setPadding(0, dp(16), 0, dp(4))
        box.addView(lt)

        for (index in tasks.indices) {
            box.addView(taskRow(key, tasks, index))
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

    private fun taskRow(key: String, tasks: ArrayList<Task>, index: Int): View {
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
            tasks[index] = Task(t.text, checked, t.color)
            saveDay(key, tasks)
            updateReminder()
            show()
        }
        cb.setOnLongClickListener {
            tasks.removeAt(index)
            saveDay(key, tasks)
            val bin = loadBin()
            bin.add(Pair(key, Task(t.text, false, t.color)))
            saveBin(bin)
            updateReminder()
            show()
            true
        }
        row.addView(cb)
        return row
    }

    private fun weekView(): View {
        val scroll = ScrollView(this)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(0, dp(8), 0, dp(8))
        scroll.addView(box)

        val title = TextView(this)
        title.text = "Последние 7 дней"
        title.textSize = 17f
        title.setTextColor(cText())
        title.setTypeface(Typeface.DEFAULT_BOLD)
        box.addView(title)

        val df = SimpleDateFormat("d MMMM", Locale("ru"))
        val wd = SimpleDateFormat("EEEE", Locale("ru"))
        for (i in 6 downTo 0) {
            val c = Calendar.getInstance()
            c.add(Calendar.DAY_OF_YEAR, -i)
            val key = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)
            val day = loadDay(key)
            var done = 0
            for (t in day) if (t.done) done++
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.background = rcolor(cCard(), 16)
            row.setPadding(dp(14), dp(12), dp(14), dp(12))
            row.layoutParams = cardParams(8)
            row.gravity = Gravity.CENTER_VERTICAL

            val left = LinearLayout(this)
            left.orientation = LinearLayout.VERTICAL
            val l1 = TextView(this)
            l1.text = df.format(c.time)
            l1.textSize = 15f
            l1.setTextColor(cText())
            left.addView(l1)
            val l2 = TextView(this)
            l2.text = wd.format(c.time)
            l2.textSize = 12f
            l2.setTextColor(cSub())
            left.addView(l2)
            row.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            val right = TextView(this)
            right.text = if (day.isEmpty()) "нет задач" else "$done из ${day.size}"
            right.textSize = 14f
            right.setTextColor(
                if (day.isNotEmpty() && done == day.size) Color.parseColor("#46A758") else cSub())
            row.addView(right)
            box.addView(row)
        }
        return scroll
    }

    private fun monthView(): View {
        val outer = LinearLayout(this)
        outer.orientation = LinearLayout.VERTICAL

        val nav = LinearLayout(this)
        nav.orientation = LinearLayout.HORIZONTAL
        nav.gravity = Gravity.CENTER
        nav.setPadding(0, dp(8), 0, dp(4))

        val prev = TextView(this)
        prev.text = "‹"
        prev.gravity = Gravity.CENTER
        prev.textSize = 20f
        prev.setTextColor(cText())
        prev.background = ripple(cCard(), 14)
        prev.layoutParams = LinearLayout.LayoutParams(dp(48), dp(44))
        prev.setOnClickListener {
            viewMonth--
            if (viewMonth < 0) { viewMonth = 11; viewYear-- }
            selectedDay = ""
            animate = true
            show()
        }
        press(prev)
        nav.addView(prev)

        val mTitle = TextView(this)
        val sdf = SimpleDateFormat("MMMM yyyy", Locale("ru"))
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
        next.layoutParams = LinearLayout.LayoutParams(dp(48), dp(44))
        next.setOnClickListener {
            viewMonth++
            if (viewMonth > 11) { viewMonth = 0; viewYear++ }
            selectedDay = ""
            animate = true
            show()
        }
        press(next)
        nav.addView(next)
        outer.addView(nav)

        val scroll = ScrollView(this)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        scroll.addView(box)

        val week = arrayOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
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
        box.addView(wrow, cardParams(10))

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
            var colored = false
            if (dayNum >= 1) {
                val key = keyFor(viewYear, viewMonth, dayNum)
                val day = loadDay(key)
                var done = 0
                for (t in day) if (t.done) done++
                val bg: Int = when {
                    selectedDay == key -> Color.parseColor("#2E4FC7")
                    viewYear == todayY && viewMonth == todayM && dayNum == todayD -> cAccent()
                    day.isNotEmpty() && done == day.size -> Color.parseColor("#2F7A45")
                    day.isNotEmpty() -> Color.parseColor("#39489C")
                    else -> 0
                }
                if (bg != 0) {
                    cellBox.background = ripple(bg, 10)
                    colored = true
                }
                cellBox.setOnClickListener {
                    selectedDay = key
                    show()
                }
                val num = TextView(this)
                num.text = dayNum.toString()
                num.textSize = 13f
                num.gravity = Gravity.CENTER
                num.setTextColor(if (colored) Color.WHITE else cText())
                cellBox.addView(num)
            }
            val p = LinearLayout.LayoutParams(0, dp(46), 1f)
            p.setMargins(dp(1), dp(2), dp(1), dp(2))
            row!!.addView(cellBox, p)
            cell++
        }

        if (selectedDay.isNotEmpty()) {
            val st = TextView(this)
            val pd = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(selectedDay) ?: Date()
            val dfd = SimpleDateFormat("d MMMM yyyy", Locale("ru"))
            st.text = "Задачи за " + dfd.format(pd)
            st.textSize = 16f
            st.setTextColor(cText())
            st.setTypeface(Typeface.DEFAULT_BOLD)
            st.setPadding(0, dp(16), 0, dp(4))
            box.addView(st)

            val day = loadDay(selectedDay)
            if (day.isEmpty()) {
                val empty = TextView(this)
                empty.text = "В этот день задач не было"
                empty.textSize = 14f
                empty.setTextColor(cSub())
                empty.setPadding(0, dp(8), 0, 0)
                box.addView(empty)
            }
            for (t in day) {
                val cb = CheckBox(this)
                cb.isChecked = t.done
                cb.text = t.text
                cb.textSize = 15f
                cb.isEnabled = false
                cb.setTextColor(if (t.done) cSub() else cText())
                cb.background = rcolor(cCard(), 12)
                cb.setPadding(dp(14), dp(12), dp(8), dp(12))
                if (t.done) cb.paintFlags = cb.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                box.addView(cb, cardParams(6))
            }
        }

        outer.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        return outer
    }

    private fun binView(): View {
        val scroll = ScrollView(this)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(0, dp(8), 0, dp(8))
        scroll.addView(box)

        val title = TextView(this)
        title.text = "Корзина"
        title.textSize = 17f
        title.setTextColor(cText())
        title.setTypeface(Typeface.DEFAULT_BOLD)
        box.addView(title)

        val bin = loadBin()
        if (bin.isEmpty()) {
            val empty = TextView(this)
            empty.text = "Пока пусто. Удалённые задачи попадут сюда, и их можно будет вернуть."
            empty.textSize = 14f
            empty.setTextColor(cSub())
            empty.setPadding(0, dp(10), 0, 0)
            box.addView(empty)
        }
        for (index in bin.indices) {
            val item = bin[index]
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
            dv.text = "удалено из: " + SimpleDateFormat("d MMMM yyyy", Locale("ru")).format(pd)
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
                val b = loadBin()
                val restored = b[index]
                b.removeAt(index)
                saveBin(b)
                val key = todayKey()
                val tasks = loadDay(key)
                tasks.add(Task(restored.second.text, false, restored.second.color))
                saveDay(key, tasks)
                show()
            }
            press(back)
            row.addView(back)
            box.addView(row)
        }
        return scroll
    }

    private fun settingsView(): View {
        val scroll = ScrollView(this)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(0, dp(8), 0, dp(8))
        scroll.addView(box)

        val title = TextView(this)
        title.text = "Настройки"
        title.textSize = 17f
        title.setTextColor(cText())
        title.setTypeface(Typeface.DEFAULT_BOLD)
        box.addView(title)

        val tl = TextView(this)
        tl.text = "Тема оформления"
        tl.textSize = 13f
        tl.setTextColor(cSub())
        tl.setPadding(0, dp(12), 0, dp(6))
        box.addView(tl)

        val trow = LinearLayout(this)
        trow.orientation = LinearLayout.HORIZONTAL
        val darkB = TextView(this)
        darkB.text = "Тёмная"
        darkB.gravity = Gravity.CENTER
        darkB.textSize = 14f
        darkB.setPadding(0, dp(12), 0, dp(12))
        darkB.setTextColor(if (darkTheme) Color.WHITE else cSub())
        darkB.background = if (darkTheme) ripple(cAccent(), 20) else ripple(cCard(), 20)
        darkB.setOnClickListener { darkTheme = true; saveSettings(); animate = true; show() }
        press(darkB)
        trow.addView(darkB, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val lightB = TextView(this)
        lightB.text = "Светлая"
        lightB.gravity = Gravity.CENTER
        lightB.textSize = 14f
        lightB.setPadding(0, dp(12), 0, dp(12))
        lightB.setTextColor(if (!darkTheme) Color.WHITE else cSub())
        lightB.background = if (!darkTheme) ripple(cAccent(), 20) else ripple(cCard(), 20)
        lightB.setOnClickListener { darkTheme = false; saveSettings(); animate = true; show() }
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
        nCb.text = "Напоминание, пока есть невыполненные задачи"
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
            saveBin(ArrayList())
            show()
        }
        press(clear)
        box.addView(clear, cardParams(14))

        val about = TextView(this)
        about.text = "TopONE Трекер, версия 2.1"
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


