package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data object ExpensesRoute

@Serializable
data class AddEditExpenseRoute(
    val expenseId: Long = -1L,
    val recurringRuleId: Long = -1L,
    val repeatExpenseId: Long = -1L
)

@Serializable
data object MoneyReceivedRoute

@Serializable
data class AddEditMoneyReceivedRoute(
    val entryId: Long = -1L,
    val recurringRuleId: Long = -1L
)

@Serializable
data object RecurringRulesRoute

@Serializable
data object PeopleRoute

@Serializable
data class PersonDetailRoute(val personId: Long)

@Serializable
data object BudgetsRoute

@Serializable
data object SettingsRoute

@Serializable
data object GlobalSearchRoute

@Serializable
data object WalletsRoute

@Serializable
data object DataHealthRoute

