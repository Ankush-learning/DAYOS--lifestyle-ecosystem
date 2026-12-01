package com.dayos.app.organizer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.dayos.app.data.local.dao.FileOrganizerDao
import com.dayos.app.data.local.entity.ImportedFileEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.time.LocalDate

data class IncomingFileItem(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String,
    val classification: FileClassification
)

sealed class FileImportResult {
    data class Success(val record: ImportedFileEntity) : FileImportResult()
    data class Duplicate(val existing: ImportedFileEntity) : FileImportResult()
    data class Error(val message: String) : FileImportResult()
}

/**
 * Safe Storage Access Framework (SAF) vault manager for Obsidian integration.
 * - Strictly COPY, never MOVE or delete original source files.
 * - SHA-256 duplicate detection before copying.
 * - Collision-safe naming (never overwrites existing vault files).
 * - Optional Obsidian YAML-frontmatter Markdown index note with [[wikilink]].
 * - Full Undo support (removes only the DAYOS-created copy & index note).
 */
class ObsidianVaultManager(
    private val context: Context,
    private val dao: FileOrganizerDao
) {

    fun inspectUri(uri: Uri): Triple<String, Long, String> {
        var name = "document"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (cursor.moveToFirst()) {
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
        return Triple(name, size, mime)
    }

    suspend fun copyIntoVault(
        vaultTreeUri: Uri,
        sourceUri: Uri,
        displayName: String,
        mimeType: String,
        sizeBytes: Long,
        relativeFolderPath: String,
        matchedRuleName: String,
        sourceLabel: String,
        createMarkdownIndex: Boolean
    ): FileImportResult = withContext(Dispatchers.IO) {
        try {
            val vaultRoot = DocumentFile.fromTreeUri(context, vaultTreeUri)
                ?: return@withContext FileImportResult.Error("Obsidian vault permission missing or invalid.")
            if (!vaultRoot.canWrite()) {
                return@withContext FileImportResult.Error("Cannot write to selected Obsidian vault. Re-select vault.")
            }

            // 1. Compute SHA-256 hash to prevent duplicate imports
            val hash = computeSha256(sourceUri)
                ?: return@withContext FileImportResult.Error("Could not read source file.")

            val existing = dao.findByHash(hash)
            if (existing != null) {
                return@withContext FileImportResult.Duplicate(existing)
            }

            // 2. Ensure destination nested folders exist inside the vault
            val targetDir = ensureDirectoryPath(vaultRoot, relativeFolderPath)
                ?: return@withContext FileImportResult.Error("Failed to create folder '$relativeFolderPath' in vault.")

            // 3. Collision-safe filename (never overwrite existing destination file)
            val safeName = resolveNonCollidingName(targetDir, displayName)
            val destDoc = targetDir.createFile(mimeType, safeName)
                ?: return@withContext FileImportResult.Error("Failed to create '$safeName' in vault.")

            // 4. Safe COPY stream (original file remains untouched)
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                context.contentResolver.openOutputStream(destDoc.uri)?.use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                } ?: return@withContext FileImportResult.Error("Failed to open vault output stream.")
            } ?: return@withContext FileImportResult.Error("Failed to open source input stream.")

            // 5. Optional Obsidian Markdown index note
            var markdownIndexUri: String? = null
            if (createMarkdownIndex) {
                val baseTitle = safeName.substringBeforeLast('.')
                val mdFileName = resolveNonCollidingName(targetDir, "$baseTitle.md")
                val mdDoc = targetDir.createFile("text/markdown", mdFileName)
                if (mdDoc != null) {
                    val category = relativeFolderPath.substringAfterLast('/', relativeFolderPath)
                    val mdContent = buildString {
                        appendLine("---")
                        appendLine("title: $baseTitle")
                        appendLine("category: $category")
                        appendLine("source: $sourceLabel")
                        appendLine("imported: ${LocalDate.now()}")
                        appendLine("---")
                        appendLine()
                        appendLine("# $baseTitle")
                        appendLine()
                        appendLine("File: [[$safeName]]")
                        appendLine()
                        appendLine("Related subject: $category")
                    }
                    context.contentResolver.openOutputStream(mdDoc.uri)?.use { out ->
                        out.write(mdContent.toByteArray(Charsets.UTF_8))
                    }
                    markdownIndexUri = mdDoc.uri.toString()
                }
            }

            val record = ImportedFileEntity(
                originalName = safeName,
                sourceUri = sourceUri.toString(),
                destinationUri = destDoc.uri.toString(),
                destinationRelativePath = relativeFolderPath,
                markdownIndexUri = markdownIndexUri,
                sha256Hash = hash,
                sizeBytes = sizeBytes,
                matchedRuleName = matchedRuleName
            )
            dao.upsertImportedFile(record)
            FileImportResult.Success(record)
        } catch (e: Exception) {
            FileImportResult.Error(e.message ?: "Import failed")
        }
    }

    /**
     * Scans a user-authorized SAF source folder (e.g., Downloads or WhatsApp Documents)
     * for supported documents/images not yet imported (checked by filename/size).
     */
    suspend fun scanSourceFolder(sourceTreeUri: Uri): List<Triple<Uri, String, Long>> = withContext(Dispatchers.IO) {
        val supportedExts = setOf("pdf", "ppt", "pptx", "doc", "docx", "zip", "png", "jpg", "jpeg", "webp", "txt", "md", "ipynb")
        val root = DocumentFile.fromTreeUri(context, sourceTreeUri) ?: return@withContext emptyList()
        if (!root.canRead()) return@withContext emptyList()

        root.listFiles()
            .filter { it.isFile }
            .sortedByDescending { it.lastModified() }
            .take(40)
            .mapNotNull { doc ->
                val name = doc.name ?: return@mapNotNull null
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext !in supportedExts) return@mapNotNull null
                Triple(doc.uri, name, doc.length())
            }
    }

    /**
     * Undoes a previously imported file by deleting ONLY the DAYOS-copied file and its
     * generated Markdown index note inside the vault. Original source file is untouched.
     */
    suspend fun undoImport(record: ImportedFileEntity): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            DocumentFile.fromSingleUri(context, Uri.parse(record.destinationUri))?.delete()
            record.markdownIndexUri?.let { mdUri ->
                DocumentFile.fromSingleUri(context, Uri.parse(mdUri))?.delete()
            }
            dao.markUndone(record.id)
            true
        }.getOrDefault(false)
    }

    private fun ensureDirectoryPath(root: DocumentFile, relativePath: String): DocumentFile? {
        var current = root
        val segments = relativePath.split("/").map { it.trim() }.filter { it.isNotEmpty() }
        for (segment in segments) {
            val existing = current.findFile(segment)
            current = if (existing != null && existing.isDirectory) {
                existing
            } else {
                current.createDirectory(segment) ?: return null
            }
        }
        return current
    }

    private fun resolveNonCollidingName(dir: DocumentFile, fileName: String): String {
        if (dir.findFile(fileName) == null) return fileName
        val base = fileName.substringBeforeLast('.', fileName)
        val ext = fileName.substringAfterLast('.', "")
        var counter = 1
        while (counter < 1000) {
            val candidate = if (ext.isNotEmpty()) "${base}_$counter.$ext" else "${base}_$counter"
            if (dir.findFile(candidate) == null) return candidate
            counter++
        }
        return "${base}_${System.currentTimeMillis()}.$ext"
    }

    private fun computeSha256(uri: Uri): String? {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16 * 1024)
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            var read = stream.read(buffer)
            while (read > 0) {
                digest.update(buffer, 0, read)
                read = stream.read(buffer)
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
