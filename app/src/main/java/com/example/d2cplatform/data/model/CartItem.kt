package com.example.d2cplatform.data.model

data class CartItem(
    val cartItemId: String = "",
    val menuItemId: String = "",
    val menuItemName: String = "",
    val menuItemImage: String = "",
    val basePrice: Double = 0.0,
    val selectedSize: OptionItem? = null,
    val selectedToppings: List<OptionItem> = emptyList(),
    val note: String = "",
    val quantity: Int = 1
) {
    val unitPrice: Double
        get() = basePrice + (selectedSize?.priceExtra ?: 0.0) + selectedToppings.sumOf { it.priceExtra }

    val totalPrice: Double
        get() = unitPrice * quantity
}