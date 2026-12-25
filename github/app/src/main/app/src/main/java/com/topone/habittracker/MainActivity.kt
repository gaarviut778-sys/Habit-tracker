package com.topone.habittracker

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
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

    // Список задач: текст + выполнена или нет
    private val tasks = ArrayList<Pair<String, Boolean>>()
    private lateinit var inputField: EditText
    private lateinit var taskList: LinearLayout
    private lateinit var counter: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadToday()
        buildUi()
    }

    // Загружаем задачи за СЕГОДНЯШНИЙ день из памяти планшета
    private fun loadToday() {
        val prefs = getSharedPreferences("tracker", Context.MODE_PRIVATE)
        val saved = prefs.getString(todayKey(), "") ?: ""
        for (line in saved.split("\n")) {
            if (line.length > 2) {
                tasks.add(Pair(line.substring(2), line[0] == '1'))
            }
        }
    }

    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

    // Весь экран собирается из кода — без XML-разметки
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
            setPadding(0, dp(4), 0, dp(16))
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
                tasks.add(Pair(text, false))
                inputField.setText("")
                saveAndRefresh()
            }
        }
        root.addView(addButton, marginParams(dp(10)))

        val listTitle = TextView(this).apply {
            text = "Задачи на сегодня"
            textSize = 18f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(20), 0, dp(4))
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

    private fun refreshTasks() {
        taskList.removeAllViews()
        var doneCount = 0
        for ((index, task) in tasks.withIndex()) {
            val text = task.first
            val done = task.second
            if (done) doneCount++

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setBackgroundColor(Color.parseColor("#1C1F26"))
                setPadding(dp(14), dp(12), dp(8), dp(12))
            }
            row.layoutParams = marginParams(dp(8))

            val box = CheckBox(this).apply {
                isChecked = done
                text = text
                textSize = 16f
                setTextColor(if (done) Color.parseColor("#6B7280") else Color.WHITE)
                // Выполненная задача — зачёркнутая
                if (done) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            }
            box.setOnCheckedChangeListener { _, checked ->
                tasks[index] = Pair(text, checked)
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
        for ((text, done) in tasks) {
            sb.append(if (done) "1|" else "0|").append(text).append("\n")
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
