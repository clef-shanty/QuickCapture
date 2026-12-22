package com.sa.quickcapture

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 4.dp),
    )
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(12.dp))
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 12.dp))
    }
}

@Composable
private fun LoadingRow() {
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: CaptureViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.onTreePicked(uri)
    }
    LaunchedEffect(Unit) { vm.loadVaults() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).imePadding(),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            item { SectionTitle("Vault location") }
            item {
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.Folder, null) },
                    headlineContent = { Text(vm.treeLabel ?: "Not set") },
                    supportingContent = {
                        Text("The folder that holds your vaults (like Documents/Obsidian), or one vault folder.")
                    },
                    trailingContent = {
                        FilledTonalButton(onClick = { picker.launch(null) }) {
                            Text(if (vm.treeLabel == null) "Choose" else "Change")
                        }
                    },
                )
            }
            vm.settingsError?.let { err ->
                item {
                    Text(err, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 20.dp))
                }
            }

            if (vm.treeLabel != null) {
                item { SectionTitle("Vault") }
                if (vm.loadingVaults) item { LoadingRow() }
                items(vm.vaults, key = { "v:" + it.docId }) { v ->
                    RadioRow(v.name, selected = v.docId == vm.vaultDocId) { vm.selectVault(v) }
                }
            }

            if (vm.vaultDocId != null) {
                item { SectionTitle("Capture folder") }
                item {
                    OutlinedTextField(
                        value = vm.folder,
                        onValueChange = vm::updateFolder,
                        label = { Text("Folder in the vault") },
                        supportingText = { Text("Pick one below or type a path. Empty = vault root. Missing folders are created on save.") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    )
                }
                if (vm.loadingFolders) item { LoadingRow() }
                val typed = vm.folder.trim().trim('/')
                val shown = if (typed.isEmpty() || typed in vm.folders) vm.folders
                else vm.folders.filter { it.contains(typed, ignoreCase = true) }
                item(key = "root") { RadioRow("/ (vault root)", typed.isEmpty()) { vm.updateFolder("") } }
                items(shown, key = { "f:$it" }) { f -> RadioRow(f, typed == f) { vm.updateFolder(f) } }
            }

            item { SectionTitle("New captures") }
            item {
                ListItem(
                    headlineContent = { Text("Open as a pop-up") },
                    supportingContent = { Text("A floating card over what you're doing. Turn off to open full screen.") },
                    trailingContent = { Switch(checked = vm.popup, onCheckedChange = vm::updatePopup) },
                )
            }
            item {
                Text(
                    "Start in",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
                )
                ModeSelector(vm.defaultMode, vm::updateDefaultMode, Modifier.padding(horizontal = 20.dp))
            }
            item {
                OutlinedTextField(
                    value = vm.namePattern,
                    onValueChange = vm::updateNamePattern,
                    label = { Text("File name date format") },
                    supportingText = { Text("Preview: ${vm.previewName()}.md  (your title goes after the date; empty = title only)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp),
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("Add properties") },
                    supportingContent = { Text("Frontmatter with the created date and tags") },
                    trailingContent = { Switch(checked = vm.frontmatter, onCheckedChange = vm::updateFrontmatter) },
                )
            }
            if (vm.frontmatter) {
                item {
                    Row(Modifier.padding(horizontal = 20.dp)) {
                        OutlinedTextField(
                            value = vm.tags,
                            onValueChange = vm::updateTags,
                            label = { Text("Tags, comma separated") },
                            placeholder = { Text("inbox, capture") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            item { Spacer(Modifier.width(1.dp)) }
        }
    }
}
