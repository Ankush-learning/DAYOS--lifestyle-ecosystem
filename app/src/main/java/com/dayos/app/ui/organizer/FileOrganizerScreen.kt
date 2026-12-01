package com.dayos.app.ui.organizer

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dayos.app.organizer.ClassificationConfidence
import com.dayos.app.organizer.IncomingFileItem
import com.dayos.app.ui.DayosViewModel
import com.dayos.app.ui.theme.*

@Composable
fun FileOrganizerScreen(
    vm: DayosViewModel,
    onBack: () -> Unit
) {
    val c = DayosTheme.colors
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    val incoming by vm.incomingFiles.collectAsState()
    val imported by vm.importedFiles.collectAsState()
    val rules by vm.fileRules.collectAsState()

    var showAddRule by remember { mutableStateOf(false) }

    val vaultPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            vm.setObsidianVaultUri(uri.toString())
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            vm.enqueueIncomingFileUris(uris, confirmedSourceLabel = "Selected files")
        }
    }

    val sourceFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            vm.setSourceFolderUri(uri.toString())
        }
    }

    val vaultConnected = !settings.obsidianVaultTreeUri.isNullOrBlank()
    val sourceConnected = !settings.sourceFolderTreeUri.isNullOrBlank()
    val totalImportedBytes = imported.filter { !it.isUndone }.sumOf { it.sizeBytes }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = c.textPrimary)
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text("File Organizer", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
            }
        }

        // Obsidian Vault SAF Connection
        item {
            DayosSectionHeader(title = "Obsidian Vault (SAF)")
            DayosSurfaceContainer(elevated = true) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (vaultConnected) "Vault Connected" else "No Vault Selected",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (vaultConnected) c.success else c.textPrimary
                            )
                            Text(
                                text = if (vaultConnected) {
                                    "Safe COPY mode active · ${imported.count { !it.isUndone }} files (${totalImportedBytes / 1024} KB)"
                                } else {
                                    "Select your existing Obsidian folder via Storage Access Framework. Originals are never deleted."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary
                            )
                        }
                    }

                    DayosScrollableChipRow {
                        Button(
                            onClick = { vaultPicker.launch(null) },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (vaultConnected) "Change Vault" else "Connect Vault", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = {
                                filePicker.launch(
                                    arrayOf(
                                        "application/pdf",
                                        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                        "application/zip",
                                        "image/*",
                                        "*/*"
                                    )
                                )
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pick Files", color = c.textPrimary, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // WhatsApp & Downloads Source Workflow
        item {
            DayosSectionHeader(title = "WhatsApp & Downloads Intake")
            DayosSurfaceContainer {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "1. From WhatsApp: open any PDF/PPTX/DOCX → tap Share → select DAYOS. It opens right here pre-classified.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                    Text(
                        text = "2. Or link a folder (Downloads / accessible WhatsApp folder) via SAF and tap Scan Now.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                    DayosScrollableChipRow {
                        OutlinedButton(
                            onClick = { sourceFolderPicker.launch(null) },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp), tint = c.textPrimary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (sourceConnected) "Change Source" else "Link Source Folder", color = c.textPrimary, maxLines = 1, softWrap = false)
                        }
                        if (sourceConnected) {
                            FilledTonalButton(
                                onClick = { vm.scanLinkedSourceFolder() },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Scan Now", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }

        // Incoming Document Queue (Primary Focus)
        item {
            DayosSectionHeader(
                title = "Incoming Review Queue (${incoming.size})"
            )
            if (incoming.isEmpty()) {
                Text(
                    text = "Tap 'Pick Files' to queue PDFs, PPTX, DOCX, or WhatsApp documents for smart categorization into your vault.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary
                )
            }
        }

        items(incoming, key = { it.uri.toString() }) { item ->
            IncomingFileReviewCard(
                item = item,
                onConfirm = { dest, createMd -> vm.importIncomingFile(item, dest, createMd) },
                onDismiss = { vm.dismissIncomingFile(item.uri) }
            )
        }

        // Custom Organization Rules
        item {
            DayosSectionHeader(
                title = "Organization Rules (${rules.size})",
                trailing = {
                    TextButton(onClick = { showAddRule = true }) {
                        Text("+ Add Rule", color = c.accent)
                    }
                }
            )
        }

        items(rules, key = { it.id }) { rule ->
            DayosSurfaceContainer {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(rule.name, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                        Text(
                            "${rule.keywordPattern}  ->  ${rule.destinationRelativePath}",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { vm.deleteFileRule(rule.id) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete rule", tint = c.textTertiary, modifier = Modifier.size(17.dp))
                    }
                }
            }
        }

        // Recently Organized + Undo
        if (imported.isNotEmpty()) {
            item {
                DayosSectionHeader(title = "Import History")
            }
            items(imported.take(15), key = { it.id }) { rec ->
                DayosSurfaceContainer {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rec.originalName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (rec.isUndone) c.textTertiary else c.textPrimary
                            )
                            Text(
                                text = if (rec.isUndone) "Undone" else "${rec.destinationRelativePath}  ·  ${rec.sizeBytes / 1024} KB",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary
                            )
                        }
                        if (!rec.isUndone) {
                            IconButton(onClick = { vm.undoImportedFile(rec) }) {
                                Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo import", tint = c.warning)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    if (showAddRule) {
        AddFileRuleDialog(
            onDismiss = { showAddRule = false },
            onSave = { name, keywords, exts, dest, createMd ->
                vm.addFileRule(name, keywords, exts, dest, createMd)
                showAddRule = false
            }
        )
    }
}

@Composable
private fun IncomingFileReviewCard(
    item: IncomingFileItem,
    onConfirm: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val c = DayosTheme.colors
    var destPath by remember(item.uri) { mutableStateOf(item.classification.suggestedRelativePath) }
    var createMd by remember(item.uri) { mutableStateOf(item.classification.createMarkdownIndex) }

    DayosSurfaceContainer(elevated = true) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = c.textPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                DayosStatusChip(
                    label = when (item.classification.confidence) {
                        ClassificationConfidence.CONFIRMED_RULE -> "Rule"
                        ClassificationConfidence.INFERRED_KEYWORD -> "Inferred"
                        ClassificationConfidence.DEFAULT_INBOX -> "Inbox"
                    },
                    color = if (item.classification.confidence == ClassificationConfidence.CONFIRMED_RULE) c.success else c.accent,
                    backgroundColor = if (item.classification.confidence == ClassificationConfidence.CONFIRMED_RULE) c.successMuted else c.accentMuted
                )
            }

            Text(
                text = item.classification.rationale,
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary
            )

            OutlinedTextField(
                value = destPath,
                onValueChange = { destPath = it },
                label = { Text("Destination folder in vault") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Create Markdown index note", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                Switch(checked = createMd, onCheckedChange = { createMd = it })
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onConfirm(destPath, createMd) },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Copy to Vault")
                }
                TextButton(onClick = onDismiss) {
                    Text("Skip", color = c.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun AddFileRuleDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var keywords by remember { mutableStateOf("") }
    var exts by remember { mutableStateOf("pdf,pptx,docx") }
    var dest by remember { mutableStateOf("Academics/Machine Learning") }
    var createMd by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Organization Rule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Rule name") }, singleLine = true)
                OutlinedTextField(value = keywords, onValueChange = { keywords = it }, label = { Text("Keywords (comma-separated)") }, singleLine = true)
                OutlinedTextField(value = exts, onValueChange = { exts = it }, label = { Text("Extensions (e.g. pdf,docx)") }, singleLine = true)
                OutlinedTextField(value = dest, onValueChange = { dest = it }, label = { Text("Vault destination path") }, singleLine = true)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Create Markdown index", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = createMd, onCheckedChange = { createMd = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name, keywords, exts, dest, createMd) }) { Text("Save Rule") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
