package com.topone.habittracker

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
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
        Color.parseColor("#E93D82")
    )

    private val tasks = ArrayList<Task>()
    private var selectedColor = 5

    private lateinit var inputField: EditText
    private lateinit var taskList: LinearLayout
    private lateinit var counter: TextView
    private lateinit var paletteRow: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadToday()
        buildUi()
    }

    private fun loadToday() {
        val prefs = getSharedPreferences("tracker", Context.MODE_PRIVATE)
        val saved = prefs.getString(todayKey(), "") ?: ""
        for (line in saved.split("\n")) {
            if (line.isEmpty()) continue
            val parts = line.split("|", limit = 3)
            if (parts.size == 3) {
                tasks.add(Task(parts[2], parts[0] == "1", parts[1].toIntOrNull() ?: 5))
            } else if (parts.size == 2) {
                tasks.add(Task(parts[1], parts[0] == "1", 5))
            }
        }
    }

    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

    private fun buildUi() {
        window.statusBarColor = Color.parseColor("#0F1115")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F1115"))
            setPadding(dp(20), dp(24), dp(20), dp(16))
        }

        val title = TextView(this).apply {
            text = "TopONE Трекер"
            textSize = 26f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        }
        root.addView(title)

        counter = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#8A8F98"))
            setPadding(0, dp(4), 0, dp(12))
        }
        root.addView(counter)

        inputField = EditText(this).apply {
            hint = "Новая задача на сегодня"
            setHintTextColor(Color.parseColor("#6B7280"))
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setBackgroundColor(Color.parseColor("#1C1F26"))
        }
        root.addView(inputField, marginParams(dp(8)))

        val addButton = Button(this).apply {
            text = "Добавить"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#4C6EF5"))
        }
        addButton.setOnClickListener {
            val text = inputField.text.toString().trim()
                .replace("|", " ").replace("\n", " ")
            if (text.isNotEmpty()) {
                tasks.add(Task(text, false, selectedColor))
                inputField.setText("")
                saveAndRefresh()
            }
        }
        root.addView(addButton, marginParams(dp(10)))

        val paletteTitle = TextView(this).apply {
            text = "Цвет задачи"
            textSize = 14f
            setTextColor(Color.parseColor("#8A8F98"))
            setPadding(0, dp(12), 0, dp(6))
        }
        root.addView(paletteTitle)

        paletteRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(paletteRow, marginParams(dp(6)))
        buildPalette()

        val listTitle = TextView(this).apply {
            text = "Задачи на сегодня"
            textSize = 18f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(16), 0, dp(4))
        }
        root.addView(listTitle)

        taskList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(taskList) }
        root.addView(
            scroll,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )

        val hint = TextView(this).apply {
            text = "Удерживай задачу, чтобы удалить её"
            textSize = 12f
            setTextColor(Color.parseColor("#6B7280"))
            setPadding(0, dp(8), 0, 0)
        }
        root.addView(hint)

        setContentView(root)
        refreshTasks()
    }

    private fun buildPalette() {
        paletteRow.removeAllViews()
        for (i in palette.indices) {
            val dot = TextView(this).apply {
                text = if (i == selectedColor) "✓" else ""
                gravity = Gravity.CENTER
                textSize = 15f
                setTextColor(Color.WHITE)
                setBackgroundColor(palette[i])
            }
            dot.layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                rightMargin = dp(6)
            }
            dot.setOnClickListener {
                selectedColor = i
                buildPalette()
            }
            paletteRow.addView(dot)
        }
    }

    private fun refreshTasks() {
        taskList.removeAllViews()
        var doneCount = 0
        for ((index, task) in tasks.withIndex()) {
            if (task.done) doneCount++

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setBackgroundColor(Color.parseColor("#1C1F26"))
            }
            row.layoutParams = marginParams(dp(8))

            val stripe = View(this)
            stripe.setBackgroundColor(palette[task.color])
            stripe.layoutParams = LinearLayout.LayoutParams(dp(5), ViewGroup.LayoutParams.MATCH_PARENT)
            row.addView(stripe)

            val box = CheckBox(this).apply {
                isChecked = task.done
                setText(task.text)
                textSize = 16f
                setTextColor(if (task.done) Color.parseColor("#6B7280") else Color.WHITE)
                setPadding(dp(10), dp(12), dp(8), dp(12))
                if (task.done) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            }
            box.setOnCheckedChangeListener { _, checked ->
                tasks[index] = Task(task.text, checked, task.color)
                saveAndRefresh()
            }
            box.setOnLongClickListener {
                tasks.removeAt(index)
                saveAndRefresh()
                true
            }
            row.addView(box)
            taskList.addView(row)
        }
        counter.text = "Выполнено: $doneCount из ${tasks.size}"
    }

    private fun saveAndRefresh() {
        val prefs = getSharedPreferences("tracker", Context.MODE_PRIVATE)
        val sb = StringBuilder()
        for (task in tasks) {
            sb.append(if (task.done) "1|" else "0|").append(task.color).append("|")
                .append(task.text).append("\n")
        }
        prefs.edit().putString(todayKey(), sb.toString()).apply()
        refreshTasks()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun marginParams(top: Int): LinearLayout.LayoutParams {
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        params.topMargin = top
        return params
    }
}
