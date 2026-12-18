package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalGroceryStore
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.ui.graphics.vector.ImageVector

object CategoryVisuals {

    val availableIcons: List<Pair<String, ImageVector>> = listOf(
        "restaurant" to Icons.Rounded.Restaurant,
        "directions_car" to Icons.Rounded.DirectionsCar,
        "home" to Icons.Rounded.Home,
        "receipt_long" to Icons.Rounded.ReceiptLong,
        "shopping_bag" to Icons.Rounded.ShoppingBag,
        "medical_services" to Icons.Rounded.MedicalServices,
        "movie" to Icons.Rounded.Movie,
        "category" to Icons.Rounded.Category,
        "coffee" to Icons.Rounded.Coffee,
        "groceries" to Icons.Rounded.LocalGroceryStore,
        "flight" to Icons.Rounded.Flight,
        "school" to Icons.Rounded.School,
        "fitness" to Icons.Rounded.FitnessCenter,
        "gift" to Icons.Rounded.CardGiftcard,
        "bolt" to Icons.Rounded.Bolt,
        "book" to Icons.Rounded.Book,
        "pets" to Icons.Rounded.Pets,
        "wallet" to Icons.Rounded.AccountBalanceWallet
    )

    val availableColors: List<Long> = listOf(
        0xFF0B6E4FL,
        0xFFE07A5FL,
        0xFF3D7A9EL,
        0xFFC87A14L,
        0xFF7B5EA7L,
        0xFFC6333BL,
        0xFF2B9348L,
        0xFF53635DL,
        0xFF00838FL,
        0xFFAD1457L,
        0xFF2E5AAAL,
        0xFF6D4C41L
    )

    val paymentMethods: List<Pair<String, ImageVector>> = listOf(
        "UPI" to Icons.Rounded.PhoneAndroid,
        "Cash" to Icons.Rounded.Payments,
        "Card" to Icons.Rounded.CreditCard,
        "Bank" to Icons.Rounded.AccountBalance,
        "Other" to Icons.Rounded.AccountBalanceWallet
    )

    fun iconForKey(key: String): ImageVector {
        return availableIcons.firstOrNull { it.first == key }?.second ?: Icons.Rounded.Category
    }

    fun paymentIcon(method: String): ImageVector {
        return paymentMethods.firstOrNull { it.first.equals(method, ignoreCase = true) }?.second
            ?: Icons.Rounded.Payments
    }
}
