package com.sa.quickcapture

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CaptureViewModel(app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)

    // ---- editor state ----
    var mode by mutableStateOf(Mode.NOTE)
        private set
    var title by mutableStateOf("")
    val blocks = mutableStateListOf<Block>()
    var focusedId by mutableStateOf<Long?>(null)
        private set
    private var lastFocusedId: Long? = null
    /** Block that should take focus on the next frame. */
    var pendingFocus by mutableStateOf<Long?>(null)
    var saving by mutableStateOf(false)
        private set
    private var nextId = 1L

    // ---- settings state ----
    var destination by mutableStateOf(prefs.destinationLabel())
        private set
    var treeLabel by mutableStateOf(VaultStorage.treeLabel(prefs.treeUri))
        private set
    var vaultDocId by mutableStateOf(prefs.vaultDocId)
        private set
    var vaults by mutableStateOf<List<VaultStorage.Vault>>(emptyList())
        private set
    var folders by mutableStateOf<List<String>>(emptyList())
        private set
    var loadingVaults by mutableStateOf(false)
        private set
    var loadingFolders by mutableStateOf(false)
        private set
    var settingsError by mutableStateOf<String?>(null)
        private set
    var folder by mutableStateOf(prefs.folder)
        private set
    var defaultMode by mutableStateOf(prefs.defaultMode)
        private set
    var namePattern by mutableStateOf(prefs.namePattern)
        private set
    var frontmatter by mutableStateOf(prefs.frontmatter)
        private set
    var tags by mutableStateOf(prefs.tags)
        private set
    var popup by mutableStateOf(prefs.popup)
        private set

    fun updatePopup(v: Boolean) {
        popup = v
        prefs.popup = v
    }

    init {
        val draft = prefs.draft
        mode = prefs.draftMode ?: prefs.defaultMode
        title = prefs.draftTitle
        if (!draft.isNullOrBlank()) Markdown.parse(draft).forEach { blocks += newBlock(it) }
        if (blocks.isEmpty()) blocks += newBlock(ParsedLine(mode.startType(), ""))
        pendingFocus = blocks.last().id
    }

    private fun newBlock(p: ParsedLine) =
        Block(nextId++, p.type, TextFieldValue(p.text, TextRange(p.text.length)), p.checked, p.indent)

    private fun indexOf(id: Long) = blocks.indexOfFirst { it.id == id }

    private fun activeIndex(): Int {
        val id = focusedId ?: lastFocusedId
        val i = if (id == null) -1 else indexOf(id)
        return if (i >= 0) i else blocks.lastIndex
    }

    fun onFocusChanged(id: Long, focused: Boolean) {
        if (focused) {
            focusedId = id
            lastFocusedId = id
        } else if (focusedId == id) {
            focusedId = null
        }
    }

    // ---- mode ----

    fun switchMode(m: Mode) {
        mode = m
        if (m != Mode.NOTE) {
            val target = m.startType()
            for (i in blocks.indices) {
                val b = blocks[i]
                if (b.type == BlockType.PARAGRAPH || b.type.isList) {
                    blocks[i] = b.copy(type = target, checked = target == BlockType.TASK && b.checked)
                }
            }
        }
        pendingFocus = blocks[activeIndex()].id
    }

    // ---- typing ----

    private val shortcuts = listOf(
        "- [ ] " to (BlockType.TASK to false),
        "- [x] " to (BlockType.TASK to true),
        "[ ] " to (BlockType.TASK to false),
        "[x] " to (BlockType.TASK to true),
        "[] " to (BlockType.TASK to false),
        "- " to (BlockType.BULLET to false),
        "* " to (BlockType.BULLET to false),
        "+ " to (BlockType.BULLET to false),
        "### " to (BlockType.H3 to false),
        "## " to (BlockType.H2 to false),
        "# " to (BlockType.H1 to false),
        "> " to (BlockType.QUOTE to false),
    )

    /** Markdown typed at the start of a line turns the line into that block (WYSIWYG). */
    private fun shortcut(type: BlockType, text: String): Triple<BlockType, Int, Boolean>? {
        val allowed = when (type) {
            BlockType.PARAGRAPH -> shortcuts
            BlockType.BULLET -> shortcuts.filter { it.second.first == BlockType.TASK && !it.first.startsWith("-") }
            else -> emptyList()
        }
        val hit = allowed.firstOrNull { text.startsWith(it.first) } ?: return null
        return Triple(hit.second.first, hit.first.length, hit.second.second)
    }

    fun onValueChange(id: Long, v: TextFieldValue) {
        val i = indexOf(id)
        if (i < 0) return
        val b = blocks[i]
        if (v.text.contains('\n')) {
            split(i, b, v)
            return
        }
        var type = b.type
        var checked = b.checked
        var value = v
        if (v.text != b.value.text) {
            shortcut(b.type, v.text)?.let { (t, len, chk) ->
                type = t
                checked = chk
                value = TextFieldValue(
                    v.text.substring(len),
                    TextRange((v.selection.start - len).coerceAtLeast(0), (v.selection.end - len).coerceAtLeast(0)),
                )
            }
        }
        blocks[i] = b.copy(type = type, checked = checked, value = value)
    }

    /** Enter (or a multi-line paste) splits the line; list lines continue the list. */
    private fun split(i: Int, b: Block, v: TextFieldValue) {
        val parts = v.text.split('\n')
        if (parts.size == 2 && parts[0].isEmpty() && parts[1].isEmpty() && b.type != BlockType.PARAGRAPH) {
            // Enter on an empty list line: step out of the list, like Obsidian
            blocks[i] = when {
                b.indent > 0 -> b.copy(indent = b.indent - 1, value = TextFieldValue(""))
                mode == Mode.NOTE || b.type != mode.startType() ->
                    b.copy(type = BlockType.PARAGRAPH, checked = false, value = TextFieldValue(""))
                else -> b.copy(value = TextFieldValue(""))
            }
            pendingFocus = b.id
            return
        }
        val cont = if (b.type.isHeading) BlockType.PARAGRAPH else b.type
        val first = parts.first()
        blocks[i] = b.copy(value = TextFieldValue(first, TextRange(first.length)))
        val added = parts.drop(1).mapIndexed { k, part ->
            val blk = newBlock(Markdown.parseLine(part, cont, b.indent))
            if (k == 0 && parts.size == 2) blk.copy(value = TextFieldValue(blk.value.text, TextRange(0))) else blk
        }
        blocks.addAll(i + 1, added)
        pendingFocus = added.last().id
    }

    /** Backspace at the start of a line: outdent, then plain text, then join the line above. */
    fun backspaceAtStart(id: Long): Boolean {
        val i = indexOf(id)
        if (i < 0) return false
        val b = blocks[i]
        when {
            b.indent > 0 -> blocks[i] = b.copy(indent = b.indent - 1)
            b.type != BlockType.PARAGRAPH && (mode == Mode.NOTE || b.type != mode.startType()) ->
                blocks[i] = b.copy(type = BlockType.PARAGRAPH, checked = false)
            i > 0 -> {
                val prev = blocks[i - 1]
                val joined = prev.value.text + b.value.text
                blocks[i - 1] = prev.copy(value = TextFieldValue(joined, TextRange(prev.value.text.length)))
                blocks.removeAt(i)
                pendingFocus = prev.id
            }
            else -> return false
        }
        return true
    }

    fun toggleChecked(id: Long) {
        val i = indexOf(id)
        if (i >= 0) blocks[i] = blocks[i].copy(checked = !blocks[i].checked)
    }

    // ---- toolbar ----

    /** Bullet / checkbox buttons: turn an empty line into that item, or add one below. */
    fun addItem(t: BlockType) {
        val i = activeIndex()
        val b = blocks[i]
        if (b.value.text.isBlank()) {
            blocks[i] = b.copy(type = t, checked = false)
            pendingFocus = b.id
        } else {
            val nb = newBlock(ParsedLine(t, "", indent = if (b.type.isList) b.indent else 0))
            blocks.add(i + 1, nb)
            pendingFocus = nb.id
        }
    }

    fun toggleType(t: BlockType) {
        val i = activeIndex()
        val b = blocks[i]
        blocks[i] = if (b.type == t) b.copy(type = BlockType.PARAGRAPH, checked = false, indent = 0)
        else b.copy(type = t, checked = false, indent = if (t.isList) b.indent else 0)
        pendingFocus = b.id
    }

    fun cycleHeading() {
        val i = activeIndex()
        val b = blocks[i]
        val next = when (b.type) {
            BlockType.H1 -> BlockType.H2
            BlockType.H2 -> BlockType.H3
            BlockType.H3 -> BlockType.PARAGRAPH
            else -> BlockType.H1
        }
        blocks[i] = b.copy(type = next, checked = false, indent = 0)
        pendingFocus = b.id
    }

    fun indent(delta: Int) {
        val i = activeIndex()
        val b = blocks[i]
        if (b.type.isList) blocks[i] = b.copy(indent = (b.indent + delta).coerceIn(0, MAX_INDENT))
        pendingFocus = b.id
    }

    /** Wraps the selection in markers, or removes them if already there. */
    fun wrap(open: String, close: String = open) {
        val i = activeIndex()
        val b = blocks[i]
        val v = b.value
        val t = v.text
        val s = v.selection.min
        val e = v.selection.max
        val wrapped = s >= open.length &&
            t.regionMatches(s - open.length, open, 0, open.length) &&
            t.regionMatches(e, close, 0, close.length)
        val nv = if (wrapped) {
            TextFieldValue(
                t.substring(0, s - open.length) + t.substring(s, e) + t.substring(e + close.length),
                TextRange(s - open.length, e - open.length),
            )
        } else {
            TextFieldValue(
                t.substring(0, s) + open + t.substring(s, e) + close + t.substring(e),
                TextRange(s + open.length, e + open.length),
            )
        }
        blocks[i] = b.copy(value = nv)
        pendingFocus = b.id
    }

    /** Tap below the last line: continue there. */
    fun focusEnd() {
        val last = blocks.last()
        if (last.value.text.isBlank()) {
            pendingFocus = last.id
            return
        }
        val type = when {
            mode != Mode.NOTE -> mode.startType()
            last.type.isList -> last.type
            else -> BlockType.PARAGRAPH
        }
        val nb = newBlock(ParsedLine(type, "", indent = if (type.isList) last.indent else 0))
        blocks += nb
        pendingFocus = nb.id
    }

    fun clearAll() {
        blocks.clear()
        title = ""
        blocks += newBlock(ParsedLine(mode.startType(), ""))
        pendingFocus = blocks.last().id
        prefs.draft = null
        prefs.draftTitle = ""
    }

    /** Text shared from another app is added to the capture. */
    fun appendShared(text: String, subject: String?) {
        if (title.isBlank() && !subject.isNullOrBlank()) title = subject.trim()
        if (blocks.size == 1 && blocks[0].value.text.isBlank()) blocks.clear()
        val fallback = mode.startType()
        text.replace("\r\n", "\n").split('\n').filter { it.isNotBlank() }
            .forEach { blocks += newBlock(Markdown.parseLine(it, fallback)) }
        if (blocks.isEmpty()) blocks += newBlock(ParsedLine(fallback, ""))
        pendingFocus = blocks.last().id
    }

    fun saveDraft() {
        prefs.draft = Markdown.serialize(blocks).takeIf { it.isNotBlank() }
        prefs.draftTitle = title
        prefs.draftMode = mode
    }

    // ---- send to vault ----

    private fun fileContent(body: String): String {
        if (!prefs.frontmatter) return body
        val created = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US).format(Date())
        val tagList = prefs.tags.split(',').map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() }
        return buildString {
            append("---\ncreated: ").append(created).append('\n')
            if (tagList.isNotEmpty()) {
                append("tags:\n")
                tagList.forEach { append("  - ").append(it).append('\n') }
            }
            append("---\n")
            append(body)
        }
    }

    fun save(onResult: (Result<VaultStorage.Saved>) -> Unit) {
        if (saving) return
        val body = Markdown.serialize(blocks)
        val name = title.trim()
        if (body.isBlank() && name.isBlank()) {
            onResult(Result.failure(IllegalStateException("Nothing to send yet")))
            return
        }
        saving = true
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching { VaultStorage.save(getApplication(), prefs, name, fileContent(body)) }
            }
            saving = false
            if (r.isSuccess) clearAll()
            onResult(r)
        }
    }

    // ---- settings ----

    fun onTreePicked(uri: Uri) {
        val resolver = getApplication<Application>().contentResolver
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        prefs.treeUri?.let { old ->
            if (old != uri.toString()) runCatching { resolver.releasePersistableUriPermission(Uri.parse(old), flags) }
        }
        runCatching { resolver.takePersistableUriPermission(uri, flags) }
        prefs.treeUri = uri.toString()
        prefs.vaultName = null
        prefs.vaultDocId = null
        vaultDocId = null
        vaults = emptyList()
        folders = emptyList()
        treeLabel = VaultStorage.treeLabel(prefs.treeUri)
        destination = prefs.destinationLabel()
        loadVaults()
    }

    fun loadVaults() {
        val tree = prefs.treeUri?.let(Uri::parse) ?: return
        loadingVaults = true
        settingsError = null
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { VaultStorage.findVaults(getApplication(), tree) } }
            loadingVaults = false
            r.onSuccess { list ->
                vaults = list
                when {
                    vaultDocId == null && list.size == 1 -> selectVault(list[0])
                    vaultDocId != null -> loadFolders()
                    else -> Unit
                }
            }.onFailure {
                settingsError = "Couldn't read that folder. Choose it again. (${it.message})"
            }
        }
    }

    fun selectVault(v: VaultStorage.Vault) {
        prefs.vaultName = v.name
        prefs.vaultDocId = v.docId
        vaultDocId = v.docId
        destination = prefs.destinationLabel()
        loadFolders()
    }

    private fun loadFolders() {
        val tree = prefs.treeUri?.let(Uri::parse) ?: return
        val id = prefs.vaultDocId ?: return
        loadingFolders = true
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { VaultStorage.listFolders(getApplication(), tree, id) } }
            loadingFolders = false
            folders = r.getOrDefault(emptyList())
        }
    }

    fun updateFolder(v: String) {
        folder = v
        prefs.folder = v.trim().trim('/')
        destination = prefs.destinationLabel()
    }

    fun updateDefaultMode(m: Mode) {
        defaultMode = m
        prefs.defaultMode = m
    }

    fun updateNamePattern(v: String) {
        namePattern = v
        prefs.namePattern = v
    }

    fun updateFrontmatter(v: Boolean) {
        frontmatter = v
        prefs.frontmatter = v
    }

    fun updateTags(v: String) {
        tags = v
        prefs.tags = v
    }

    fun previewName(): String = VaultStorage.fileBase(namePattern, "Title")
}
