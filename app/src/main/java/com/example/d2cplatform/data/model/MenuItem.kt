package com.example.d2cplatform.data.model

data class MenuItem(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val basePrice: Double = 0.0,
    val category: String = "Món chính",
    val imageUrl: String = "",
    val isAvailable: Boolean = true,
    val optionGroups: List<OptionGroup> = emptyList()
)