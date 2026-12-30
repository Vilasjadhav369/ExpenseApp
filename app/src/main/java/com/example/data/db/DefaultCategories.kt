package com.example.data.db

/**
 * Muted, harmonious pastel-mineral category palette that keeps Emerald as the single signature accent.
 */
object DefaultCategories {
    val seedList: List<CategoryEntity> = listOf(
        CategoryEntity(
            name = "Food",
            iconKey = "restaurant",
            colorArgb = 0xFFB87860L, // Muted terracotta
            isDefault = true,
            sortOrder = 1
        ),
        CategoryEntity(
            name = "Transport",
            iconKey = "directions_car",
            colorArgb = 0xFF5D7F94L, // Slate blue
            isDefault = true,
            sortOrder = 2
        ),
        CategoryEntity(
            name = "Rent",
            iconKey = "home",
            colorArgb = 0xFF4B7D6BL, // Sage emerald
            isDefault = true,
            sortOrder = 3
        ),
        CategoryEntity(
            name = "Bills",
            iconKey = "receipt_long",
            colorArgb = 0xFFA68652L, // Warm ochre
            isDefault = true,
            sortOrder = 4
        ),
        CategoryEntity(
            name = "Shopping",
            iconKey = "shopping_bag",
            colorArgb = 0xFF7D7496L, // Dusty lavender
            isDefault = true,
            sortOrder = 5
        ),
        CategoryEntity(
            name = "Health",
            iconKey = "medical_services",
            colorArgb = 0xFFA8646BL, // Muted rose
            isDefault = true,
            sortOrder = 6
        ),
        CategoryEntity(
            name = "Entertainment",
            iconKey = "movie",
            colorArgb = 0xFF5B877CL, // Soft teal
            isDefault = true,
            sortOrder = 7
        ),
        CategoryEntity(
            name = "Other",
            iconKey = "category",
            colorArgb = 0xFF6B7772L, // Neutral slate
            isDefault = true,
            sortOrder = 8
        )
    )
}
