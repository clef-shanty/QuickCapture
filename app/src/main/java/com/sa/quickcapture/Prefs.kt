package com.sa.quickcapture

import android.content.Context
import androidx.core.content.edit

/** Settings and the unsent draft, kept in SharedPreferences. */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("quick_capture", Context.MODE_PRIVATE)

    /** Storage Access Framework tree the user picked (folder holding the vaults). */
    var treeUri: String?
        get() = sp.getString("tree", null)
        set(v) = sp.edit { putString("tree", v) }

    var vaultName: String?
        get() = sp.getString("vault_name", null)
        set(v) = sp.edit { putString("vault_name", v) }

    var vaultDocId: String?
        get() = sp.getString("vault_doc", null)
        set(v) = sp.edit { putString("vault_doc", v) }

    /** Folder inside the vault, like "Inbox" or "0 Inbox/Captures". Empty = vault root. */
    var folder: String
        get() = sp.getString("folder", "Inbox") ?: "Inbox"
        set(v) = sp.edit { putString("folder", v) }

    var defaultMode: Mode
        get() = runCatching { Mode.valueOf(sp.getString("mode", "NOTE")!!) }.getOrDefault(Mode.NOTE)
        set(v) = sp.edit { putString("mode", v.name) }

    /** Open as a floating card instead of full screen. */
    var popup: Boolean
        get() = sp.getBoolean("popup", true)
        set(v) = sp.edit { putBoolean("popup", v) }

    var namePattern: String
        get() = sp.getString("name_pattern", "yyyy-MM-dd HHmm") ?: "yyyy-MM-dd HHmm"
        set(v) = sp.edit { putString("name_pattern", v) }

    var frontmatter: Boolean
        get() = sp.getBoolean("frontmatter", false)
        set(v) = sp.edit { putBoolean("frontmatter", v) }

    var tags: String
        get() = sp.getString("tags", "") ?: ""
        set(v) = sp.edit { putString("tags", v) }

    var draft: String?
        get() = sp.getString("draft", null)
        set(v) = sp.edit { putString("draft", v) }

    var draftTitle: String
        get() = sp.getString("draft_title", "") ?: ""
        set(v) = sp.edit { putString("draft_title", v) }

    var draftMode: Mode?
        get() = sp.getString("draft_mode", null)?.let { runCatching { Mode.valueOf(it) }.getOrNull() }
        set(v) = sp.edit { putString("draft_mode", v?.name) }

    fun destinationLabel(): String? = vaultName?.let { v ->
        val f = folder.trim('/')
        if (f.isEmpty()) v else "$v / $f"
    }
}
