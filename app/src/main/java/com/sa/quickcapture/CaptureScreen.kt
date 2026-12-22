package com.sa.quickcapture

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private fun openInObsidian(ctx: Context, saved: VaultStorage.Saved) {
    val uri = Uri.parse("obsidian://open?vault=${Uri.encode(saved.vault)}&file=${Uri.encode(saved.path)}")
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, "Obsidian isn't installed", Toast.LENGTH_SHORT).show()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CaptureScreen(vm: CaptureViewModel, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var confirmClear by remember { mutableStateOf(false) }

    // Keep a line that is about to take focus on screen
    LaunchedEffect(vm.pendingFocus) {
        val id = vm.pendingFocus ?: return@LaunchedEffect
        val idx = vm.blocks.indexOfFirst { it.id == id }
        if (idx >= 0 && listState.layoutInfo.visibleItemsInfo.none { it.index == idx }) listState.scrollToItem(idx)
    }

    val send: () -> Unit = {
        vm.save { r ->
            scope.launch {
                r.onSuccess { saved ->
                    val res = snackbar.showSnackbar(
                        "Saved to ${saved.vault}/${saved.path}",
                        actionLabel = "Open",
                        duration = SnackbarDuration.Short,
                    )
                    if (res == SnackbarResult.ActionPerformed) openInObsidian(ctx, saved)
                }.onFailure { e ->
                    val setup = vm.destination == null
                    val res = snackbar.showSnackbar(
                        e.message ?: "Couldn't save the note",
                        actionLabel = if (setup) "Settings" else null,
                        duration = SnackbarDuration.Long,
                    )
                    if (res == SnackbarResult.ActionPerformed) onSettings()
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Quick Capture") },
                actions = {
                    IconButton(onClick = { confirmClear = true }) { Icon(Icons.Outlined.DeleteSweep, "Clear") }
                    IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, "Settings") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .consumeWindowInsets(pad)
                .imePadding(),
        ) {
            ModeSelector(vm.mode, vm::switchMode, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))

            BasicTextField(
                value = vm.title,
                onValueChange = { vm.title = it.replace('\n', ' ') },
                singleLine = true,
                textStyle = MaterialTheme.typography.titleLarge.copy(
                    color = cs.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 22.sp,
                ),
                cursorBrush = SolidColor(cs.primary),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(onNext = { vm.pendingFocus = vm.blocks.first().id }),
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp),
                decorationBox = { inner ->
                    Box {
                        if (vm.title.isEmpty()) {
                            Text(
                                "Title (optional)",
                                style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp),
                                color = cs.onSurfaceVariant.copy(alpha = 0.6f),
                            )
                        }
                        inner()
                    }
                },
            )

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            ) {
                items(vm.blocks, key = { it.id }) { b ->
                    BlockRow(b, vm, showHint = vm.blocks.size == 1 || vm.focusedId == b.id)
                }
                item(key = "end") {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                vm.focusEnd()
                            },
                    )
                }
            }

            Surface(tonalElevation = 3.dp) {
                Column {
                    HorizontalDivider(color = cs.outlineVariant)
                    FormatToolbar(vm)
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 2.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            vm.destination?.let { "→ $it" } ?: "Set your vault in Settings",
                            modifier = Modifier.weight(1f).clickable(onClick = onSettings),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (vm.destination == null) cs.error else cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(12.dp))
                        Button(onClick = send, enabled = !vm.saving) {
                            if (vm.saving) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.AutoMirrored.Filled.Send, null, Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text("Send to vault")
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear this capture?") },
            text = { Text("The text you've typed will be deleted.") },
            confirmButton = {
                TextButton(onClick = { vm.clearAll(); confirmClear = false }) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}
