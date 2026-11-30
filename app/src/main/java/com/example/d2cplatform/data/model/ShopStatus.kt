package com.example.d2cplatform.data.model

// Trạng thái hoạt động của cửa hàng (Mở cửa / Bận / Đóng cửa)
data class ShopStatus(
    val isOpen: Boolean = true,
    val isBusy: Boolean = false,
    val busyUntil: Long = 0L, // Timestamp thời điểm hết bận ms
    val busyUntilMessage: String = ""
)