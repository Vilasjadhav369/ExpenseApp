package com.example.data.db

object DefaultCategories {
    val seedList: List<CategoryEntity> = listOf(
        CategoryEntity(
            name = "Food",
            iconKey = "restaurant",
            colorArgb = 0xFFE07A5FL,
            isDefault = true,
            sortOrder = 1
        ),
        CategoryEntity(
            name = "Transport",
            iconKey = "directions_car",
            colorArgb = 0xFF3D7A9EL,
            isDefault = true,
            sortOrder = 2
        ),
        CategoryEntity(
            name = "Rent",
            iconKey = "home",
            colorArgb = 0xFF0B6E4FL,
            isDefault = true,
            sortOrder = 3
        ),
        CategoryEntity(
            name = "Bills",
            iconKey = "receipt_long",
            colorArgb = 0xFFC87A14L,
            isDefault = true,
            sortOrder = 4
        ),
        CategoryEntity(
            name = "Shopping",
            iconKey = "shopping_bag",
            colorArgb = 0xFF7B5EA7L,
            isDefault = true,
            sortOrder = 5
        ),
        CategoryEntity(
            name = "Health",
            iconKey = "medical_services",
            colorArgb = 0xFFC6333BL,
            isDefault = true,
            sortOrder = 6
        ),
        CategoryEntity(
            name = "Entertainment",
            iconKey = "movie",
            colorArgb = 0xFF2B9348L,
            isDefault = true,
            sortOrder = 7
        ),
        CategoryEntity(
            name = "Other",
            iconKey = "category",
            colorArgb = 0xFF53635DL,
            isDefault = true,
            sortOrder = 8
        )
    )
}
