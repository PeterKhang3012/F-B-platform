package com.example.d2cplatform.data.model

/**
 * Luồng trạng thái đơn chuẩn theo quy định đề bài:
 * PLACED -> CONFIRMED -> PACKED -> FINDING_DRIVER -> DRIVER_ARRIVED -> PICKED_UP -> DELIVERING -> DELIVERED
 * Nhánh phụ: REJECTED (quán từ chối), CANCELLED (tự hủy do quán không xác nhận)
 * Chữ hiển thị: DELIVERED = "Giao thành công"
 */
enum class OrderStatus(val displayName: String) {
    PLACED("Chờ quán xác nhận"),
    CONFIRMED("Quán đã xác nhận"),
    PACKED("Bếp đã đóng gói"),
    FINDING_DRIVER("Đang tìm tài xế"),
    DRIVER_ARRIVED("Tài xế đã đến quán"),
    PICKED_UP("Tài xế đã lấy món"),
    DELIVERING("Tài xế đang giao"),
    DELIVERED("Giao thành công"),
    REJECTED("Đã bị từ chối"),
    CANCELLED("Đơn đã tự hủy")
}