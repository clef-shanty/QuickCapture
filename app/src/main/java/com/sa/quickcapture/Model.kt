package com.sa.quickcapture

import androidx.compose.ui.text.input.TextFieldValue

/** What the capture screen starts with and how Enter behaves. */
enum class Mode { NOTE, BULLETS, TASKS }

/** One editable line of the note. */
enum class BlockType { PARAGRAPH, H1, H2, H3, BULLET, TASK, QUOTE }

const val MAX_INDENT = 4

data class Block(
    val id: Long,
    val type: BlockType,
    val value: TextFieldValue = TextFieldValue(""),
    val checked: Boolean = false,
    val indent: Int = 0,
)

val BlockType.isList: Boolean get() = this == BlockType.BULLET || this == BlockType.TASK
val BlockType.isHeading: Boolean get() = this == BlockType.H1 || this == BlockType.H2 || this == BlockType.H3

fun Mode.startType(): BlockType = when (this) {
    Mode.NOTE -> BlockType.PARAGRAPH
    Mode.BULLETS -> BlockType.BULLET
    Mode.TASKS -> BlockType.TASK
}
