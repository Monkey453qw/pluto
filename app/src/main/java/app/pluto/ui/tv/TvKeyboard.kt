package app.pluto.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.pluto.ui.i18n.Text
import app.pluto.ui.theme.accent

const val TV_KEY_SPACE = "Space"
const val TV_KEY_BACKSPACE = "Backspace"
const val TV_KEY_CLEAR = "Clear"
const val TV_KEY_SUBMIT = "Submit"

private val KeyShape = RoundedCornerShape(8.dp)

object TvKeyboardLogic {
    val rows: List<List<String>> = listOf(
        listOf("A", "B", "C", "D", "E", "F", "G"),
        listOf("H", "I", "J", "K", "L", "M", "N"),
        listOf("O", "P", "Q", "R", "S", "T", "U"),
        listOf("V", "W", "X", "Y", "Z", "-", "_"),
        listOf("0", "1", "2", "3", "4", "5", "6"),
        listOf("7", "8", "9", TV_KEY_SPACE, TV_KEY_BACKSPACE, TV_KEY_CLEAR, TV_KEY_SUBMIT),
    )

    fun applyKey(current: String, key: String): String = when (key) {
        TV_KEY_SPACE -> "$current "
        TV_KEY_BACKSPACE -> if (current.isEmpty()) current else current.dropLast(1)
        TV_KEY_CLEAR -> ""
        TV_KEY_SUBMIT -> current
        else -> current + key.lowercase()
    }
}

@Composable
internal fun TvOnScreenKeyboard(
    onKey: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    submitLabel: String = "Done",
    firstKeyRequester: FocusRequester? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TvKeyboardLogic.rows.forEachIndexed { rowIndex, row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                row.forEachIndexed { colIndex, key ->
                    val isFirst = rowIndex == 0 && colIndex == 0
                    val keyMod = if (isFirst && firstKeyRequester != null) {
                        Modifier
                            .weight(keyWeight(key))
                            .focusRequester(firstKeyRequester)
                    } else {
                        Modifier.weight(keyWeight(key))
                    }
                    TvKeyboardButton(
                        label = keyLabel(key, submitLabel),
                        isAction = key == TV_KEY_SUBMIT,
                        onClick = { if (key == TV_KEY_SUBMIT) onSubmit() else onKey(key) },
                        modifier = keyMod,
                    )
                }
            }
        }
    }
}

@Composable
private fun TvKeyboardButton(
    label: String,
    isAction: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> MaterialTheme.colorScheme.primary
        isAction -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = if (focused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val border = if (focused) accent() else MaterialTheme.colorScheme.outline

    Box(
        modifier = modifier
            .heightIn(min = 42.dp)
            .semantics { contentDescription = label }
            .onFocusChanged { focused = it.isFocused }
            .clip(KeyShape)
            .background(bg)
            .border(if (focused) 2.dp else 1.dp, border, KeyShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 6.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

private fun keyWeight(key: String): Float = when (key) {
    TV_KEY_BACKSPACE, TV_KEY_SUBMIT -> 1.6f
    TV_KEY_SPACE, TV_KEY_CLEAR -> 1.3f
    else -> 1f
}

private fun keyLabel(key: String, submitLabel: String): String = when (key) {
    TV_KEY_SUBMIT -> submitLabel
    else -> key
}
