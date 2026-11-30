package com.example.d2cplatform.data.model

enum class VoucherType { PERCENT, FIXED_AMOUNT }

// Quy tắc nghiệp vụ: Tiền là số nguyên VND (Long). Voucher KHÔNG trừ phí ship.
data class Voucher(
    val code: String = "",
    val description: String = "",
    val type: VoucherType = VoucherType.FIXED_AMOUNT,
    val discountValue: Long = 0L, // Phần trăm (vd 10 = 10%) hoặc số tiền giảm cố định (vd 20000 = 20.000đ)
    val minOrderAmount: Long = 0L, // Đơn tối thiểu
    val maxDiscount: Long = Long.MAX_VALUE, // Mức giảm tối đa (VND)
    val isExpired: Boolean = false,
    val usageLimit: Int = 100,
    val timesUsed: Int = 0
) {
    // Tính tiền giảm giá (chỉ tính trên tổng tiền món subtotal, không áp dụng cho phí ship)
    fun calculateDiscount(subtotal: Long): Long {
        if (subtotal < minOrderAmount || isExpired || timesUsed >= usageLimit) return 0L
        val discount = when (type) {
            VoucherType.FIXED_AMOUNT -> discountValue
            VoucherType.PERCENT -> (subtotal * discountValue) / 100L
        }
        val cappedDiscount = discount.coerceAtMost(maxDiscount)
        return cappedDiscount.coerceAtMost(subtotal)
    }
}