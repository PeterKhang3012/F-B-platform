package com.example.d2cplatform.data.model

// Snapshot thông tin từng món ăn trong đơn hàng tại thời điểm đặt đơn
data class OrderItem(
    val cartItemId: String = "",
    val menuItemId: String = "",
    val menuItemName: String = "",
    val menuItemImage: String = "",
    val basePrice: Long = 0L, // Giá gốc món (VND số nguyên)
    val selectedSize: OptionItem? = null, // Size đã chọn (bắt buộc)
    val selectedToppings: List<OptionItem> = emptyList(), // Danh sách topping
    val note: String = "", // Ghi chú đặc biệt cho bếp (vd: "không hành, dị ứng đậu phộng")
    val quantity: Int = 1
) {
    val unitPrice: Long
        get() = basePrice + (selectedSize?.priceExtra ?: 0L) + selectedToppings.sumOf { it.priceExtra }

    val totalPrice: Long
        get() = unitPrice * quantity
}