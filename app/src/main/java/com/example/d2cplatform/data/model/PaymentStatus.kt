package com.example.d2cplatform.data.model

// Trang thái thanh toán riêng: UNPAID, PAID, REFUNDED theo quy định đề bài
enum class PaymentStatus(val displayName: String) {
    UNPAID("Chưa thanh toán"),
    PAID("Đã thanh toán"),
    REFUNDED("Đã hoàn tiền")
}