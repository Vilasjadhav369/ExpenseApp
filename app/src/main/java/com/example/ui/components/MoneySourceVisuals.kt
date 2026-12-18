package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.domain.MoneyReceivedSource

object MoneySourceVisuals {

    fun iconFor(source: MoneyReceivedSource): ImageVector {
        return when (source) {
            MoneyReceivedSource.PARENTS -> Icons.Rounded.FamilyRestroom
            MoneyReceivedSource.ALLOWANCE -> Icons.Rounded.AccountBalanceWallet
            MoneyReceivedSource.STIPEND -> Icons.Rounded.WorkOutline
            MoneyReceivedSource.GIFT -> Icons.Rounded.CardGiftcard
            MoneyReceivedSource.REFUND -> Icons.Rounded.Replay
            MoneyReceivedSource.OTHER -> Icons.Rounded.Payments
        }
    }

    fun accentColorFor(source: MoneyReceivedSource): Color {
        return when (source) {
            MoneyReceivedSource.PARENTS -> Color(0xFF0B6E4F)
            MoneyReceivedSource.ALLOWANCE -> Color(0xFF1976D2)
            MoneyReceivedSource.STIPEND -> Color(0xFF6A4C93)
            MoneyReceivedSource.GIFT -> Color(0xFFD85A7F)
            MoneyReceivedSource.REFUND -> Color(0xFFB56A0D)
            MoneyReceivedSource.OTHER -> Color(0xFF3E564E)
        }
    }
}
