package com.ledgerlite.app.ui.ledger

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Custom accounting keypad: digits, decimal point, backspace, +, −, done.
 * It never focuses a text field, so the system keyboard is not raised for amounts.
 * “+” means expense; “−” means refund/income (a negative ledger amount).
 */
@Composable
fun LedgerKeyboard(
    isNegative: Boolean,
    doneEnabled: Boolean,
    saving: Boolean,
    onKey: (Char) -> Unit,
    onBackspace: () -> Unit,
    onPositive: () -> Unit,
    onNegative: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            DigitKey("7", Modifier.weight(1f), onKey)
            DigitKey("8", Modifier.weight(1f), onKey)
            DigitKey("9", Modifier.weight(1f), onKey)
            KeySurface(
                onClick = onBackspace,
                enabled = !saving,
                modifier = Modifier
                    .weight(1f)
                    .testTag("keypad_backspace"),
                container = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Backspace,
                    contentDescription = "退格",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            DigitKey("4", Modifier.weight(1f), onKey)
            DigitKey("5", Modifier.weight(1f), onKey)
            DigitKey("6", Modifier.weight(1f), onKey)
            SignKey(
                label = "−",
                selected = isNegative,
                enabled = !saving,
                modifier = Modifier
                    .weight(1f)
                    .testTag("keypad_minus"),
                onClick = onNegative,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            DigitKey("1", Modifier.weight(1f), onKey)
            DigitKey("2", Modifier.weight(1f), onKey)
            DigitKey("3", Modifier.weight(1f), onKey)
            SignKey(
                label = "+",
                selected = !isNegative,
                enabled = !saving,
                modifier = Modifier
                    .weight(1f)
                    .testTag("keypad_plus"),
                onClick = onPositive,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            DigitKey(".", Modifier.weight(1f), onKey, tag = "keypad_dot")
            DigitKey("0", Modifier.weight(1f), onKey)
            KeySurface(
                onClick = onDone,
                enabled = doneEnabled && !saving,
                modifier = Modifier
                    .weight(2f)
                    .testTag("keypad_done"),
                container = if (doneEnabled && !saving) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                contentColor = if (doneEnabled && !saving) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.60f)
                },
            ) {
                Text(
                    text = if (saving) "保存中…" else "完成",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun RowScope.DigitKey(
    label: String,
    modifier: Modifier,
    onKey: (Char) -> Unit,
    tag: String? = null,
) {
    val tagged = if (tag != null) modifier.testTag(tag) else modifier
    KeySurface(
        onClick = { onKey(label[0]) },
        modifier = tagged,
        container = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFeatureSettings = "tnum",
                fontWeight = FontWeight.SemiBold,
            ),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SignKey(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    KeySurface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        container = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        border = if (selected) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
        } else {
            null
        },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
        )
    }
}

@Composable
private fun KeySurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    container: Color,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    border: BorderStroke? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(43.dp),
        shape = RoundedCornerShape(14.dp),
        color = container,
        contentColor = contentColor,
        border = border,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}
