package com.example.d2cplatform.data.model

// Quy tắc nghiệp vụ: Tiền là số nguyên VND (Long), không dùng số thực
data class OptionItem(
    val id: String = "",
    val name: String = "",
    val priceExtra: Long = 0L, // Phụ thu tiền món thêm (VND)
    val isAvailable: Boolean = true
)