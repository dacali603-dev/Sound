package com.yasaraqat.aljabal

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var recyclerTasks: RecyclerView
    private lateinit var tvEmpty: TextView
    private lateinit var adapter: TaskAdapter

    private val allTasks = mutableListOf<Task>()
    private var currentFilter = "all" // "all", "pending", "done"

    private val prefsName = "yasaraqat_prefs"
    private val tasksKey = "tasks_json"
    private val gson = Gson()

    // استقبال نتيجة تحويل الصوت إلى نص
    private val speechLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                val spokenText = matches?.firstOrNull()
                if (!spokenText.isNullOrBlank()) {
                    addTask(spokenText, "voice", null)
                }
            }
        }

    // استقبال نتيجة اختيار صورة من المعرض
    private val imagePickerLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                try {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) { }
                showImageNoteDialog(uri.toString())
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        recyclerTasks = findViewById(R.id.recyclerTasks)
        tvEmpty = findViewById(R.id.tvEmpty)

        adapter = TaskAdapter(
            onToggleDone = { task ->
                task.isDone = !task.isDone
                saveTasks()
                refreshList()
            },
            onDelete = { task ->
                allTasks.removeAll { it.id == task.id }
                saveTasks()
                refreshList()
            }
        )

        recyclerTasks.layoutManager = LinearLayoutManager(this)
        recyclerTasks.adapter = adapter

        findViewById<Button>(R.id.btnFilterAll).setOnClickListener {
            currentFilter = "all"
            refreshList()
        }
        findViewById<Button>(R.id.btnFilterPending).setOnClickListener {
            currentFilter = "pending"
            refreshList()
        }
        findViewById<Button>(R.id.btnFilterDone).setOnClickListener {
            currentFilter = "done"
            refreshList()
        }

        findViewById<FloatingActionButton>(R.id.fabAdd).setOnClickListener {
            showAddOptionsDialog()
        }

        loadTasks()
        refreshList()
    }

    private fun showAddOptionsDialog() {
        val options = arrayOf("✍️ كتابة مهمة نصية", "🎤 تسجيل صوتي وتحويله لنص", "🖼️ اختيار صورة للمهمة")
        AlertDialog.Builder(this)
            .setTitle("إضافة مهمة جديدة")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showTextTaskDialog()
                    1 -> startVoiceToText()
                    2 -> imagePickerLauncher.launch(arrayOf("image/*"))
                }
            }
            .show()
    }

    private fun showTextTaskDialog() {
        val input = EditText(this).apply {
            hint = "اكتب المهمة هنا..."
            setPadding(40, 30, 40, 30)
        }
        AlertDialog.Builder(this)
            .setTitle("مهمة نصية")
            .setView(input)
            .setPositiveButton("حفظ") { _, _ ->
                val text = input.text.toString().trim()
                if (text.isNotEmpty()) addTask(text, "text", null)
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun showImageNoteDialog(uriString: String) {
        val input = EditText(this).apply {
            hint = "عنوان أو ملاحظة للصورة (اختياري)..."
            setPadding(40, 30, 40, 30)
        }
        AlertDialog.Builder(this)
            .setTitle("مهمة بصورة")
            .setView(input)
            .setPositiveButton("حفظ") { _, _ ->
                val note = input.text.toString().trim().ifEmpty { "مهمة مرفقة بصورة" }
                addTask(note, "image", uriString)
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun startVoiceToText() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "تحدث الآن لتسجيل المهمة...")
        }
        try {
            speechLauncher.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "ميزة تحويل الصوت لنص غير متوفرة على هذا الجهاز", Toast.LENGTH_LONG).show()
        }
    }

    private fun addTask(text: String, type: String, imageUri: String?) {
        val dateStr = SimpleDateFormat("yyyy/MM/dd - hh:mm a", Locale("ar")).format(Date())
        val task = Task(
            id = System.currentTimeMillis(),
            text = text,
            type = type,
            imageUri = imageUri,
            createdAt = dateStr,
            isDone = false
        )
        allTasks.add(0, task)
        saveTasks()
        refreshList()
    }

    private fun refreshList() {
        val filtered = when (currentFilter) {
            "pending" -> allTasks.filter { !it.isDone }
            "done" -> allTasks.filter { it.isDone }
            else -> allTasks
        }
        adapter.submitList(filtered)
        tvEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun saveTasks() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        prefs.edit().putString(tasksKey, gson.toJson(allTasks)).apply()
    }

    private fun loadTasks() {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val json = prefs.getString(tasksKey, null) ?: return
        val type = object : TypeToken<MutableList<Task>>() {}.type
        val loaded: MutableList<Task> = gson.fromJson(json, type) ?: mutableListOf()
        allTasks.clear()
        allTasks.addAll(loaded)
    }

    class TaskAdapter(
        private val onToggleDone: (Task) -> Unit,
        private val onDelete: (Task) -> Unit
    ) : RecyclerView.Adapter<TaskAdapter.TaskViewHolder>() {

        private var items: List<Task> = emptyList()

        fun submitList(list: List<Task>) {
            items = list
            notifyDataSetChanged()
        }

        class TaskViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val cbDone: CheckBox = view.findViewById(R.id.cbDone)
            val tvTaskText: TextView = view.findViewById(R.id.tvTaskText)
            val tvTaskMeta: TextView = view.findViewById(R.id.tvTaskMeta)
            val btnDelete: ImageButton = view.findViewById(R.id.btnDelete)
            val ivTaskImage: ImageView = view.findViewById(R.id.ivTaskImage)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TaskViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_task, parent, false)
            return TaskViewHolder(view)
        }

        override fun getItemCount() = items.size

        override fun onBindViewHolder(holder: TaskViewHolder, position: Int) {
            val task = items[position]
            val typeLabel = when (task.type) {
                "voice" -> "🎤 صوتية"
                "image" -> "🖼️ صورة"
                else -> "✍️ نصية"
            }

            holder.tvTaskText.text = task.text
            holder.tvTaskMeta.text = "$typeLabel • ${task.createdAt}"
            holder.cbDone.setOnCheckedChangeListener(null)
            holder.cbDone.isChecked = task.isDone

            holder.tvTaskText.paintFlags = if (task.isDone) {
                holder.tvTaskText.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            } else {
                holder.tvTaskText.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
            }

            if (!task.imageUri.isNullOrEmpty()) {
                holder.ivTaskImage.visibility = View.VISIBLE
                holder.ivTaskImage.setImageURI(Uri.parse(task.imageUri))
            } else {
                holder.ivTaskImage.visibility = View.GONE
            }

            holder.cbDone.setOnCheckedChangeListener { _, _ -> onToggleDone(task) }
            holder.btnDelete.setOnClickListener { onDelete(task) }
        }
    }
}
