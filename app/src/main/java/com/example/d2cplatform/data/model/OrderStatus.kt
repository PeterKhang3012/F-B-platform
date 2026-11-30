package com.example.d2cplatform.data.model

enum class OrderStatus(val displayName: String) {
    PENDING("Chờ quán xác nhận"),
    PREPARING("Quán đang chuẩn bị món"),
    PACKED("Đã đóng gói - Chờ shipper"),
    DELIVERING("Shipper đang giao hàng"),
    COMPLETED("Giao thành công"),
    CANCELLED("Đơn bị từ chối/Hủy")
}