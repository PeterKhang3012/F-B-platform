package com.example.d2cplatform.data.model

// Quy tắc nghiệp vụ: Tiền là số nguyên VND (Long), không dùng số thực
data class MenuItem(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val basePrice: Long = 0L, // Giá gốc (VND)
    val category: String = "Món chính",
    val imageUrl: String = "",
    val isAvailable: Boolean = true,
    val optionGroups: List<OptionGroup> = emptyList()
)