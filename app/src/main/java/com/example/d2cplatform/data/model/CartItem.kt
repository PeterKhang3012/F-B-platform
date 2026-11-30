package com.example.d2cplatform.data.model

// Quy tắc nghiệp vụ: Tiền là số nguyên VND (Long), không dùng số thực
data class CartItem(
    val cartItemId: String = "",
    val menuItemId: String = "",
    val menuItemName: String = "",
    val menuItemImage: String = "",
    val basePrice: Long = 0L,
    val selectedSize: OptionItem? = null,
    val selectedToppings: List<OptionItem> = emptyList(),
    val note: String = "",
    val quantity: Int = 1
) {
    val unitPrice: Long
        get() = basePrice + (selectedSize?.priceExtra ?: 0L) + selectedToppings.sumOf { it.priceExtra }

    val totalPrice: Long
        get() = unitPrice * quantity
}