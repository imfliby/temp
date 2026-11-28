package com.tskmh.todo

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import java.util.UUID

data class TodoItem(val id: String, val title: String, val done: Boolean)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("todos", Context.MODE_PRIVATE)
        setContent {
            MaterialTheme {
                TodoScreen(prefs)
            }
        }
    }
}

private fun loadTodos(prefs: SharedPreferences): List<TodoItem> {
    val raw = prefs.getString("items", null) ?: return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        (0 until array.length()).map { i ->
            val obj = array.getJSONObject(i)
            TodoItem(obj.getString("id"), obj.getString("title"), obj.getBoolean("done"))
        }
    }.getOrDefault(emptyList())
}

private fun saveTodos(prefs: SharedPreferences, todos: List<TodoItem>) {
    val array = JSONArray()
    todos.forEach { item ->
        array.put(
            org.json.JSONObject()
                .put("id", item.id)
                .put("title", item.title)
                .put("done", item.done)
        )
    }
    prefs.edit().putString("items", array.toString()).apply()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodoScreen(prefs: SharedPreferences) {
    val todos = remember { mutableStateListOf<TodoItem>().apply { addAll(loadTodos(prefs)) } }
    var newTitle by remember { mutableStateOf("") }

    fun persist() = saveTodos(prefs, todos.toList())

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Ma To-Do") })
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("Nouvelle tâche") },
                    singleLine = true
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        val title = newTitle.trim()
                        if (title.isNotEmpty()) {
                            todos.add(TodoItem(UUID.randomUUID().toString(), title, false))
                            persist()
                            newTitle = ""
                        }
                    }
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Ajouter")
                }
            }

            Spacer(Modifier.height(16.dp))

            if (todos.isEmpty()) {
                Text(
                    "Aucune tâche pour le moment.\nAjoute-en une avec le bouton + !",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(todos, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = item.done,
                                onCheckedChange = { checked ->
                                    val index = todos.indexOfFirst { it.id == item.id }
                                    if (index >= 0) {
                                        todos[index] = item.copy(done = checked)
                                        persist()
                                    }
                                }
                            )
                            Text(
                                text = item.title,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge,
                                textDecoration = if (item.done) TextDecoration.LineThrough else null
                            )
                            IconButton(
                                onClick = {
                                    todos.removeAll { it.id == item.id }
                                    persist()
                                }
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Supprimer")
                            }
                        }
                    }
                }
            }
        }
    }
}
