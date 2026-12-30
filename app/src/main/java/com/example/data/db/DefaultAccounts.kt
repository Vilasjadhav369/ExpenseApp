package com.example.data.db

object AccountTypes {
    const val CASH = "CASH"
    const val UPI_BANK = "UPI_BANK"
    const val CARD = "CARD"
    const val OTHER = "OTHER"

    fun displayLabel(type: String): String = when (type) {
        CASH -> "Cash"
        UPI_BANK -> "UPI / Bank"
        CARD -> "Card"
        else -> "Wallet"
    }

    fun paymentMethodLabelForType(type: String): String = when (type) {
        CASH -> "Cash"
        UPI_BANK -> "UPI"
        CARD -> "Card"
        else -> "Other"
    }

    fun defaultIconKey(type: String): String = when (type) {
        CASH -> "payments"
        UPI_BANK -> "account_balance"
        CARD -> "credit_card"
        else -> "account_balance_wallet"
    }

    fun defaultColorArgb(type: String): Long = when (type) {
        CASH -> 0xFF5D7F94L
        UPI_BANK -> 0xFF0A7B52L
        CARD -> 0xFF7D7496L
        else -> 0xFF4B7D6BL
    }
}

object DefaultAccounts {
    val seedList: List<AccountEntity> = listOf(
        AccountEntity(
            name = "UPI / Bank",
            type = AccountTypes.UPI_BANK,
            openingBalancePaise = 0L,
            iconKey = "account_balance",
            colorArgb = 0xFF0A7B52L,
            isDefault = true,
            sortOrder = 1,
            createdAt = 0L
        ),
        AccountEntity(
            name = "Cash",
            type = AccountTypes.CASH,
            openingBalancePaise = 0L,
            iconKey = "payments",
            colorArgb = 0xFF5D7F94L,
            isDefault = true,
            sortOrder = 2,
            createdAt = 0L
        ),
        AccountEntity(
            name = "Card",
            type = AccountTypes.CARD,
            openingBalancePaise = 0L,
            iconKey = "credit_card",
            colorArgb = 0xFF7D7496L,
            isDefault = true,
            sortOrder = 3,
            createdAt = 0L
        )
    )
}
