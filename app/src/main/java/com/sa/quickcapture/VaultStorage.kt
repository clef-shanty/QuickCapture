package com.sa.quickcapture

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Finds vaults and folders and writes notes through the Storage Access Framework. */
object VaultStorage {
    data class Entry(val docId: String, val name: String, val isDir: Boolean)
    data class Vault(val name: String, val docId: String)
    data class Saved(val vault: String, val path: String)

    private val COLS = arrayOf(
        Document.COLUMN_DOCUMENT_ID,
        Document.COLUMN_DISPLAY_NAME,
        Document.COLUMN_MIME_TYPE,
    )

    fun children(ctx: Context, tree: Uri, parentId: String): List<Entry> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        val out = mutableListOf<Entry>()
        ctx.contentResolver.query(uri, COLS, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                out += Entry(c.getString(0), c.getString(1) ?: "", c.getString(2) == Document.MIME_TYPE_DIR)
            }
        }
        return out
    }

    fun displayName(ctx: Context, tree: Uri, docId: String): String {
        val uri = DocumentsContract.buildDocumentUriUsingTree(tree, docId)
        val name = ctx.contentResolver.query(uri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
        return name ?: docId.substringAfterLast('/').substringAfterLast(':')
    }

    /** Short label for the picked folder, e.g. "Documents/Obsidian". */
    fun treeLabel(treeUri: String?): String? {
        treeUri ?: return null
        return runCatching {
            val id = DocumentsContract.getTreeDocumentId(Uri.parse(treeUri))
            id.substringAfter(':').ifBlank { "Storage root" }
        }.getOrNull()
    }

    /**
     * Vaults under the picked folder: the folder itself if it has .obsidian,
     * else each subfolder that has .obsidian. With none found, offers the
     * folder and its subfolders so you can still choose.
     */
    fun findVaults(ctx: Context, tree: Uri): List<Vault> {
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        val kids = children(ctx, tree, rootId)
        val rootName = displayName(ctx, tree, rootId)
        if (kids.any { it.isDir && it.name == ".obsidian" }) return listOf(Vault(rootName, rootId))
        val dirs = kids.filter { it.isDir && !it.name.startsWith(".") }.sortedBy { it.name.lowercase() }
        val found = dirs.filter { d -> children(ctx, tree, d.docId).any { it.isDir && it.name == ".obsidian" } }
        return if (found.isNotEmpty()) {
            found.map { Vault(it.name, it.docId) }
        } else {
            listOf(Vault(rootName, rootId)) + dirs.map { Vault(it.name, it.docId) }
        }
    }

    /** Folder paths inside a vault, 4 levels deep at most, hidden folders skipped. */
    fun listFolders(ctx: Context, tree: Uri, vaultId: String): List<String> {
        val out = mutableListOf<String>()
        val queue = mutableListOf(vaultId to "")
        while (queue.isNotEmpty() && out.size < 500) {
            val (id, path) = queue.removeAt(0)
            val depth = if (path.isEmpty()) 0 else path.count { it == '/' } + 1
            if (depth >= 4) continue
            children(ctx, tree, id)
                .filter { it.isDir && !it.name.startsWith(".") }
                .forEach {
                    val p = if (path.isEmpty()) it.name else "$path/${it.name}"
                    out += p
                    queue += it.docId to p
                }
        }
        return out.sortedBy { it.lowercase() }
    }

    fun fileBase(pattern: String, title: String): String {
        val date = if (pattern.isBlank()) "" else
            runCatching { SimpleDateFormat(pattern, Locale.getDefault()).format(Date()) }.getOrDefault("")
        val raw = listOf(date, title).filter { it.isNotBlank() }.joinToString(" ")
        val clean = raw
            .replace(Regex("""[\\/:*?"<>|#^\[\]]"""), "-")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trimEnd('.')
            .take(100)
        return clean.ifBlank {
            "Capture " + SimpleDateFormat("yyyy-MM-dd HHmmss", Locale.US).format(Date())
        }
    }

    /** Writes the note as a new .md file in the vault's capture folder. */
    fun save(ctx: Context, prefs: Prefs, title: String, content: String): Saved {
        val tree = prefs.treeUri?.let(Uri::parse)
            ?: error("Choose your vault location in Settings first")
        val vaultId = prefs.vaultDocId ?: error("Choose a vault in Settings first")
        try {
            var dirId = vaultId
            val segs = prefs.folder.split('/').map { it.trim() }.filter { it.isNotEmpty() }
            for (seg in segs) {
                val existing = children(ctx, tree, dirId).firstOrNull { it.isDir && it.name == seg }
                dirId = existing?.docId ?: run {
                    val parent = DocumentsContract.buildDocumentUriUsingTree(tree, dirId)
                    val created = DocumentsContract.createDocument(ctx.contentResolver, parent, Document.MIME_TYPE_DIR, seg)
                        ?: error("Couldn't create the folder \"$seg\"")
                    DocumentsContract.getDocumentId(created)
                }
            }
            val taken = children(ctx, tree, dirId).map { it.name.lowercase() }.toSet()
            val base = fileBase(prefs.namePattern, title)
            var fileName = "$base.md"
            var n = 1
            while (fileName.lowercase() in taken) fileName = "$base ${n++}.md"

            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, dirId)
            // octet-stream keeps the ".md" name exactly as given (no extra extension)
            val fileUri = DocumentsContract.createDocument(ctx.contentResolver, parent, "application/octet-stream", fileName)
                ?: error("Couldn't create the note file")
            ctx.contentResolver.openOutputStream(fileUri, "w")?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                ?: error("Couldn't write the note")
            val actual = runCatching { displayName(ctx, tree, DocumentsContract.getDocumentId(fileUri)) }.getOrDefault(fileName)
            return Saved(prefs.vaultName ?: "", (segs + actual).joinToString("/"))
        } catch (e: SecurityException) {
            throw IllegalStateException("Lost access to the vault folder. Pick it again in Settings.", e)
        }
    }
}
