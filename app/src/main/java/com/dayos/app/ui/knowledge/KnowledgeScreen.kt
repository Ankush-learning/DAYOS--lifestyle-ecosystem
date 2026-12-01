package com.dayos.app.ui.knowledge

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dayos.app.data.local.entity.NoteEntity
import com.dayos.app.ui.DayosViewModel
import com.dayos.app.ui.theme.*

@Composable
fun KnowledgeScreen(
    vm: DayosViewModel,
    onBack: () -> Unit
) {
    val c = DayosTheme.colors
    val notes by vm.notes.collectAsState()
    var query by remember { mutableStateOf("") }
    var editingNote by remember { mutableStateOf<NoteEntity?>(null) }
    var creatingNew by remember { mutableStateOf(false) }

    val filtered = remember(notes, query) {
        if (query.isBlank()) notes
        else notes.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.contentMarkdown.contains(query, ignoreCase = true) ||
                it.tagsCsv.contains(query, ignoreCase = true) ||
                it.folder.contains(query, ignoreCase = true)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = c.textPrimary)
                    }
                    Text(
                        "Knowledge",
                        style = MaterialTheme.typography.headlineMedium,
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = { vm.createDailyNote() },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Daily Note", style = MaterialTheme.typography.labelLarge, color = c.textPrimary, maxLines = 1, softWrap = false)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search notes, tags, [[links]]...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No notes yet. Create Markdown notes with [[wikilinks]] and folders.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(filtered, key = { it.id }) { note ->
                        val backlinksCount = notes.count {
                            it.id != note.id && it.contentMarkdown.contains("[[${note.title}]]", ignoreCase = true)
                        }
                        DayosSurfaceContainer {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { editingNote = note }
                                    .padding(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(note.folder.uppercase(), style = MaterialTheme.typography.labelMedium, color = c.textTertiary)
                                    if (backlinksCount > 0) {
                                        Text("$backlinksCount backlink(s)", style = MaterialTheme.typography.labelMedium, color = c.accent)
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(note.title, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = note.contentMarkdown.replace("\n", " "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { creatingNew = true },
            containerColor = c.accent,
            contentColor = c.background,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        ) {
            Icon(Icons.Outlined.Add, contentDescription = "New note")
        }
    }

    if (creatingNew || editingNote != null) {
        NoteEditorDialog(
            initial = editingNote,
            onDismiss = {
                creatingNew = false
                editingNote = null
            },
            onSave = { id, title, content, folder, tags ->
                vm.upsertNote(id, title, content, folder, tags)
                creatingNew = false
                editingNote = null
            },
            onDelete = { id ->
                vm.deleteNote(id)
                editingNote = null
            }
        )
    }
}

@Composable
private fun NoteEditorDialog(
    initial: NoteEntity?,
    onDismiss: () -> Unit,
    onSave: (String?, String, String, String, String) -> Unit,
    onDelete: (String) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var folder by remember { mutableStateOf(initial?.folder ?: "DSA") }
    var tags by remember { mutableStateOf(initial?.tagsCsv ?: "") }
    var content by remember { mutableStateOf(initial?.contentMarkdown ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New Markdown Note" else "Edit Note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = folder, onValueChange = { folder = it }, label = { Text("Folder") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = tags, onValueChange = { tags = it }, label = { Text("Tags") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Markdown (use [[Note Title]] for links)") },
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { if (title.isNotBlank()) onSave(initial?.id, title, content, folder, tags) }) {
                Text("Save")
            }
        },
        dismissButton = {
            Row {
                if (initial != null) {
                    TextButton(onClick = { onDelete(initial.id) }) {
                        Text("Delete", color = DayosTheme.colors.danger)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
