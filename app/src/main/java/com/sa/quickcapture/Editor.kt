package com.sa.quickcapture

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.filled.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.StrikethroughS
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun blockTextStyle(t: BlockType): TextStyle = when (t) {
    BlockType.H1 -> TextStyle(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold)
    BlockType.H2 -> TextStyle(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
    BlockType.H3 -> TextStyle(fontSize = 19.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold)
    else -> TextStyle(fontSize = 17.sp, lineHeight = 26.sp)
}

private fun hintFor(t: BlockType) = when (t) {
    BlockType.PARAGRAPH -> "Write something…"
    BlockType.BULLET -> "List item"
    BlockType.TASK -> "To-do"
    BlockType.QUOTE -> "Quote"
    else -> "Heading"
}

/** One line of the note, drawn the way Obsidian's reading view shows it. */
@Composable
fun BlockRow(block: Block, vm: CaptureViewModel, showHint: Boolean) {
    val cs = MaterialTheme.colorScheme
    val focusRequester = remember { FocusRequester() }
    val isFocused = vm.focusedId == block.id
    val pending = vm.pendingFocus

    LaunchedEffect(pending) {
        if (pending == block.id) {
            withFrameNanos { }
            runCatching { focusRequester.requestFocus() }
            if (vm.pendingFocus == block.id) vm.pendingFocus = null
        }
    }

    val done = block.type == BlockType.TASK && block.checked
    val style = blockTextStyle(block.type).copy(
        color = if (done || block.type == BlockType.QUOTE) cs.onSurfaceVariant else cs.onSurface,
        textDecoration = if (done) TextDecoration.LineThrough else null,
    )
    val lineDp = with(LocalDensity.current) { style.lineHeight.toDp() }
    val transform = remember(isFocused, cs) {
        InlineMarkdown(
            showMarkers = isFocused,
            accent = cs.primary,
            faint = cs.onSurface.copy(alpha = 0.35f),
            codeBg = cs.surfaceVariant,
            markBg = Color(0x66FFD54F),
        )
    }

    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .padding(top = if (block.type.isHeading) 10.dp else 3.dp, bottom = 3.dp)
            .padding(start = (block.indent * 24).dp),
    ) {
        when (block.type) {
            BlockType.BULLET -> Box(Modifier.width(24.dp).height(lineDp), contentAlignment = Alignment.CenterStart) {
                Box(Modifier.padding(start = 6.dp).size(6.dp).background(cs.onSurface, CircleShape))
            }
            BlockType.TASK -> Box(
                Modifier
                    .width(34.dp)
                    .height(lineDp)
                    .clickable(role = Role.Checkbox) { vm.toggleChecked(block.id) }
                    .semantics { contentDescription = if (block.checked) "Done" else "Not done" },
                contentAlignment = Alignment.CenterStart,
            ) {
                val shape = RoundedCornerShape(6.dp)
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(shape)
                        .background(if (block.checked) cs.primary else Color.Transparent)
                        .border(2.dp, if (block.checked) cs.primary else cs.outline, shape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (block.checked) Icon(Icons.Filled.Check, null, Modifier.size(16.dp), tint = cs.onPrimary)
                }
            }
            BlockType.QUOTE -> Box(
                Modifier.padding(end = 12.dp).width(3.dp).fillMaxHeight().background(cs.primary, RoundedCornerShape(2.dp)),
            )
            else -> Unit
        }
        BasicTextField(
            value = block.value,
            onValueChange = { vm.onValueChange(block.id, it) },
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .onFocusChanged { vm.onFocusChanged(block.id, it.isFocused) }
                .onPreviewKeyEvent { e ->
                    val sel = block.value.selection
                    e.type == KeyEventType.KeyDown && e.key == Key.Backspace &&
                        sel.collapsed && sel.start == 0 && vm.backspaceAtStart(block.id)
                },
            textStyle = style,
            cursorBrush = SolidColor(cs.primary),
            visualTransformation = transform,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            decorationBox = { inner ->
                Box {
                    if (block.value.text.isEmpty() && showHint) {
                        Text(
                            hintFor(block.type),
                            style = style.copy(color = cs.onSurfaceVariant.copy(alpha = 0.6f), textDecoration = null),
                        )
                    }
                    inner()
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModeSelector(mode: Mode, onSelect: (Mode) -> Unit, modifier: Modifier = Modifier, showIcons: Boolean = true) {
    val items = listOf(
        Triple(Mode.NOTE, "Note", Icons.Outlined.Description),
        Triple(Mode.BULLETS, "Bullets", Icons.AutoMirrored.Filled.FormatListBulleted),
        Triple(Mode.TASKS, "Tasks", Icons.Filled.Checklist),
    )
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        items.forEachIndexed { i, (m, label, icon) ->
            SegmentedButton(
                selected = mode == m,
                onClick = { onSelect(m) },
                shape = SegmentedButtonDefaults.itemShape(index = i, count = items.size),
                icon = { if (showIcons) Icon(icon, null, Modifier.size(18.dp)) },
            ) { Text(label) }
        }
    }
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(icon, contentDescription = label) }
}

/** Formatting bar that sits on top of the keyboard. */
@Composable
fun FormatToolbar(vm: CaptureViewModel) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        ToolButton(Icons.AutoMirrored.Filled.FormatListBulleted, "Add bullet") { vm.addItem(BlockType.BULLET) }
        ToolButton(Icons.Outlined.CheckBox, "Add checkbox") { vm.addItem(BlockType.TASK) }
        ToolButton(Icons.Filled.Title, "Heading") { vm.cycleHeading() }
        ToolButton(Icons.Filled.FormatBold, "Bold") { vm.wrap("**") }
        ToolButton(Icons.Filled.FormatItalic, "Italic") { vm.wrap("*") }
        ToolButton(Icons.Filled.StrikethroughS, "Strikethrough") { vm.wrap("~~") }
        ToolButton(Icons.Filled.Highlight, "Highlight") { vm.wrap("==") }
        ToolButton(Icons.Filled.Code, "Code") { vm.wrap("`") }
        ToolButton(Icons.Filled.Link, "Link to note") { vm.wrap("[[", "]]") }
        ToolButton(Icons.Filled.FormatQuote, "Quote") { vm.toggleType(BlockType.QUOTE) }
        ToolButton(Icons.AutoMirrored.Filled.FormatIndentDecrease, "Outdent") { vm.indent(-1) }
        ToolButton(Icons.AutoMirrored.Filled.FormatIndentIncrease, "Indent") { vm.indent(1) }
    }
}
