package com.example.todo_app

import android.app.DatePickerDialog
import android.content.ContentValues
import android.database.SQLException
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.todo_app.ui.theme.TodoAppTheme
import java.text.SimpleDateFormat
import java.util.*

// Date formats
private val dbDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
private val displayDateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())

// Data model
data class Task(
    val id: Long,
    val name: String,
    val addedDate: String, // 'YYYY-MM-DD'
    val dueDate: String    // 'YYYY-MM-DD'
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TodoAppTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    TaskScreen()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskScreen() {
    // UI state
    var taskName by remember { mutableStateOf("") }
    var taskDueDateDbString by remember { mutableStateOf("") }   // 'YYYY-MM-DD' for DB
    var taskDueDateDisplayString by remember { mutableStateOf("") } // formatted display
    var taskList by remember { mutableStateOf(listOf<Task>()) }

    // --- NEW: Filter State ---
    var filterStartDateDb by remember { mutableStateOf("") }
    var filterStartDateDisplay by remember { mutableStateOf("") }
    var filterEndDateDb by remember { mutableStateOf("") }
    var filterEndDateDisplay by remember { mutableStateOf("") }

    // Error dialog state
    var showErrorDialog by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }

    val context = LocalContext.current
    val dbHelper = remember { DatabaseHelper(context.applicationContext) }

    // --- DB functions ---

    // --- UPDATED: readTasks now accepts optional filter dates ---
    fun readTasks(startDate: String? = null, endDate: String? = null) {
        val db = dbHelper.readableDatabase
        val projection = arrayOf(
            TaskContract.TaskEntry.COLUMN_NAME_TASK_ID,
            TaskContract.TaskEntry.COLUMN_NAME_TASK_NAME,
            TaskContract.TaskEntry.COLUMN_NAME_ADDED_DATE,
            TaskContract.TaskEntry.COLUMN_NAME_DUE_DATE
        )
        val sortOrder = "${TaskContract.TaskEntry.COLUMN_NAME_DUE_DATE} ASC"

        // --- NEW: Filter Logic ---
        val selection: String?
        val selectionArgs: Array<String>?

        // If both dates are provided, build the WHERE ... BETWEEN ... query
        if (startDate != null && endDate != null) {
            // We use date() to ensure SQLite compares them as dates, not text
            selection = "date(${TaskContract.TaskEntry.COLUMN_NAME_DUE_DATE}) BETWEEN date(?) AND date(?)"
            selectionArgs = arrayOf(startDate, endDate)
        } else {
            // If no dates, show all tasks (no filter)
            selection = null
            selectionArgs = null
        }
        // --- End of New Logic ---

        val cursor = db.query(
            TaskContract.TaskEntry.TABLE_NAME,
            projection,
            selection,       // <-- Pass in our new selection
            selectionArgs,   // <-- Pass in our new arguments
            null,
            null,
            sortOrder
        )

        val tasks = mutableListOf<Task>()
        cursor.use {
            while (it.moveToNext()) {
                val itemId = it.getLong(it.getColumnIndexOrThrow(TaskContract.TaskEntry.COLUMN_NAME_TASK_ID))
                val itemName = it.getString(it.getColumnIndexOrThrow(TaskContract.TaskEntry.COLUMN_NAME_TASK_NAME))
                val itemAddedDate = it.getString(it.getColumnIndexOrThrow(TaskContract.TaskEntry.COLUMN_NAME_ADDED_DATE))
                val itemDueDate = it.getString(it.getColumnIndexOrThrow(TaskContract.TaskEntry.COLUMN_NAME_DUE_DATE))
                tasks.add(Task(itemId, itemName, itemAddedDate, itemDueDate))
            }
        }
        taskList = tasks
    }

    // This is your client-side validation
    fun validateDatesOrShowError(addedDateStr: String, dueDateStr: String): Boolean {
        return try {
            val added = dbDateFormat.parse(addedDateStr)
            val due = dbDateFormat.parse(dueDateStr)
            if (added == null || due == null) {
                errorMessage = "Invalid date format."
                showErrorDialog = true
                false
            } else if (due.before(added)) {
                errorMessage = "Due date cannot be earlier than the added date."
                showErrorDialog = true
                false
            } else {
                true
            }
        } catch (e: Exception) {
            errorMessage = "Date parsing error."
            showErrorDialog = true
            false
        }
    }

    fun addTask() {
        val db = dbHelper.writableDatabase
        val currentDate = dbDateFormat.format(Date()) // 'YYYY-MM-DD'

        if (taskDueDateDbString.isBlank()) {
            Toast.makeText(context, "Please pick a due date", Toast.LENGTH_SHORT).show()
            return
        }

        if (!validateDatesOrShowError(currentDate, taskDueDateDbString)) {
            return
        }

        val values = ContentValues().apply {
            put(TaskContract.TaskEntry.COLUMN_NAME_TASK_NAME, taskName)
            put(TaskContract.TaskEntry.COLUMN_NAME_ADDED_DATE, currentDate)
            put(TaskContract.TaskEntry.COLUMN_NAME_DUE_DATE, taskDueDateDbString)
        }

        try {
            val rowId = db.insert(TaskContract.TaskEntry.TABLE_NAME, null, values)
            if (rowId == -1L) {
                errorMessage = "Failed to save task."
                showErrorDialog = true
            } else {
                // success
                taskName = ""
                taskDueDateDbString = ""
                taskDueDateDisplayString = ""
                readTasks(null, null) // <-- Refresh list showing all tasks
            }
        } catch (e: SQLException) {
            errorMessage = e.message ?: "An unknown database error occurred."
            showErrorDialog = true
        }
    }

    fun deleteTask(taskId: Long) {
        val db = dbHelper.writableDatabase
        val selection = "${TaskContract.TaskEntry.COLUMN_NAME_TASK_ID} = ?"
        val selectionArgs = arrayOf("$taskId")
        db.delete(TaskContract.TaskEntry.TABLE_NAME, selection, selectionArgs)
        readTasks(null, null) // <-- Refresh list showing all tasks
    }

    // Your platform DatePicker helper function
    fun showPlatformDatePicker(context: android.content.Context, onDateSelectedMillis: (Long) -> Unit) {
        val calendar = Calendar.getInstance()
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH)
        val day = calendar.get(Calendar.DAY_OF_MONTH)

        DatePickerDialog(
            context,
            { _, y, m, d ->
                val c = Calendar.getInstance().apply {
                    set(Calendar.YEAR, y)
                    set(Calendar.MONTH, m)
                    set(Calendar.DAY_OF_MONTH, d)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                onDateSelectedMillis(c.timeInMillis)
            },
            year, month, day
        ).show()
    }

    // --- THIS IS THE FIX ---
    // Initial load
    LaunchedEffect(Unit) {
        readTasks(null, null) // <-- Was "LaunchedNoEffect"
    }
    // --- END OF FIX ---

    // Error dialog (shared)
    if (showErrorDialog) {
        AlertDialog(
            onDismissRequest = { showErrorDialog = false },
            title = { Text("Error") },
            text = { Text(errorMessage) },
            confirmButton = {
                TextButton(onClick = { showErrorDialog = false }) {
                    Text("OK")
                }
            }
        )
    }

    // --- UI ---
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = "My To-Do List", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = taskName,
            onValueChange = { taskName = it },
            label = { Text("Task name") },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        // --- Add Task Date Picker ---
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()

        LaunchedEffect(isPressed) {
            if (isPressed) {
                showPlatformDatePicker(context) { millis ->
                    val selectedDate = Date(millis)
                    taskDueDateDbString = dbDateFormat.format(selectedDate)
                    taskDueDateDisplayString = displayDateFormat.format(selectedDate)
                }
            }
        }

        OutlinedTextField(
            value = taskDueDateDisplayString,
            onValueChange = { },
            label = { Text("Due Date") },
            readOnly = true,
            modifier = Modifier.fillMaxWidth(),
            interactionSource = interactionSource
        )

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = {
                if (taskName.isNotBlank() && taskDueDateDbString.isNotBlank()) {
                    addTask()
                } else {
                    Toast.makeText(context, "All fields are required", Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Save Task")
        }

        Spacer(modifier = Modifier.height(16.dp))

        // --- NEW: FILTER UI ---

        Text(text = "Filter by Due Date", style = MaterialTheme.typography.titleMedium)

        Spacer(modifier = Modifier.height(8.dp))

        // --- "From" Date Picker ---
        val fromInteractionSource = remember { MutableInteractionSource() }
        val isFromPressed by fromInteractionSource.collectIsPressedAsState()

        LaunchedEffect(isFromPressed) {
            if (isFromPressed) {
                showPlatformDatePicker(context) { millis ->
                    val selectedDate = Date(millis)
                    filterStartDateDb = dbDateFormat.format(selectedDate)
                    filterStartDateDisplay = displayDateFormat.format(selectedDate)
                }
            }
        }
        OutlinedTextField(
            value = filterStartDateDisplay,
            onValueChange = { },
            label = { Text("From Date") },
            readOnly = true,
            modifier = Modifier.fillMaxWidth(),
            interactionSource = fromInteractionSource
        )

        Spacer(modifier = Modifier.height(8.dp))

        // --- "To" Date Picker ---
        val toInteractionSource = remember { MutableInteractionSource() }
        val isToPressed by toInteractionSource.collectIsPressedAsState()

        LaunchedEffect(isToPressed) {
            if (isToPressed) {
                showPlatformDatePicker(context) { millis ->
                    val selectedDate = Date(millis)
                    filterEndDateDb = dbDateFormat.format(selectedDate)
                    filterEndDateDisplay = displayDateFormat.format(selectedDate)
                }
            }
        }
        OutlinedTextField(
            value = filterEndDateDisplay,
            onValueChange = { },
            label = { Text("To Date") },
            readOnly = true,
            modifier = Modifier.fillMaxWidth(),
            interactionSource = toInteractionSource
        )

        Spacer(modifier = Modifier.height(8.dp))

        // --- Filter and Clear Buttons ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Button(
                onClick = {
                    if (filterStartDateDb.isNotBlank() && filterEndDateDb.isNotBlank()) {
                        readTasks(filterStartDateDb, filterEndDateDb)
                    } else {
                        Toast.makeText(context, "Please select 'From' and 'To' dates", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Filter")
            }

            Spacer(modifier = Modifier.width(16.dp))

            Button(
                onClick = {
                    // Clear fields and run readTasks with nulls to show all
                    filterStartDateDb = ""
                    filterStartDateDisplay = ""
                    filterEndDateDb = ""
                    filterEndDateDisplay = ""
                    readTasks(null, null)
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Clear")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        // --- END OF NEW UI ---

        LazyColumn(modifier = Modifier.fillMaxWidth()) {
            items(taskList) { task ->
                TaskItem(
                    task = task,
                    onDelete = { deleteTask(task.id) }
                )
            }
        }
    }
}

// Helper: format DB date for display safely
private fun formatDisplayDate(dbDate: String): String {
    return try {
        val parsedDate = dbDateFormat.parse(dbDate)
        if (parsedDate != null) displayDateFormat.format(parsedDate) else dbDate
    } catch (e: Exception) {
        dbDate
    }
}

@Composable
fun TaskItem(task: Task, onDelete: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = task.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = "Added: ${formatDisplayDate(task.addedDate)}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Due: ${formatDisplayDate(task.dueDate)}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete task")
            }
        }
    }
}