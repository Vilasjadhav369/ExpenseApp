package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MoneyTitleStyle

/**
 * Tactile numeric keypad for both PIN lock entry and fast amount-first payment logging,
 * with spring press-scale motion and subtle haptic feedback.
 */
@Composable
fun NumericKeypad(
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
    leftKeyLabel: String? = null,
    onLeftKey: (() -> Unit)? = null,
    enabled: Boolean = true,
    testTagPrefix: String = "keypad"
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9")
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { digit ->
                    KeypadButton(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("${testTagPrefix}_$digit"),
                        enabled = enabled,
                        onClick = { onDigit(digit[0]) }
                    ) {
                        Text(
                            text = digit,
                            style = MoneyTitleStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (leftKeyLabel != null && onLeftKey != null) {
                KeypadButton(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_left"),
                    enabled = enabled,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    onClick = onLeftKey
                ) {
                    Text(
                        text = leftKeyLabel,
                        style = MoneyTitleStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Box(modifier = Modifier.weight(1f).height(58.dp))
            }

            KeypadButton(
                modifier = Modifier
                    .weight(1f)
                    .testTag("${testTagPrefix}_0"),
                enabled = enabled,
                onClick = { onDigit('0') }
            ) {
                Text(
                    text = "0",
                    style = MoneyTitleStyle,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            KeypadButton(
                modifier = Modifier
                    .weight(1f)
                    .testTag("${testTagPrefix}_backspace"),
                enabled = enabled,
                isDestructiveOrDelete = true,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                onClick = onBackspace
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Backspace,
                    contentDescription = "Backspace",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun KeypadButton(
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    isDestructiveOrDelete: Boolean = false,
    content: @Composable () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "keypad_press_scale"
    )

    Surface(
        onClick = {
            haptics.performHapticFeedback(
                if (isDestructiveOrDelete) HapticFeedbackType.LongPress
                else HapticFeedbackType.TextHandleMove
            )
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .height(58.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, ledgerColors.hairlineBorder)
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

/**
 * Pure helper for safely appending decimal rupee keypad characters (max 2 paise digits).
 */
object AmountInputBuffer {
    private const val MAX_RUPEE_DIGITS = 9

    fun appendDigit(current: String, digit: Char): String {
        if (!digit.isDigit()) return current
        val dotIdx = current.indexOf('.')
        if (dotIdx >= 0) {
            val decimals = current.substring(dotIdx + 1)
            return if (decimals.length >= 2) current else current + digit
        }
        val clean = if (current == "0") "" else current
        if (clean.length >= MAX_RUPEE_DIGITS) return current
        return clean + digit
    }

    fun appendDecimal(current: String): String {
        if (current.contains('.')) return current
        return if (current.isEmpty()) "0." else "$current."
    }

    fun backspace(current: String): String {
        return if (current.isEmpty()) "" else current.dropLast(1)
    }
}
