package com.example.d2cplatform.data.model

enum class VoucherType { PERCENT, FIXED_AMOUNT }

data class Voucher(
    val code: String = "",
    val description: String = "",
    val type: VoucherType = VoucherType.FIXED_AMOUNT,
    val discountValue: Double = 0.0,
    val minOrderAmount: Double = 0.0,
    val maxDiscount: Double = Double.MAX_VALUE,
    val isExpired: Boolean = false,
    val usageLimit: Int = 100,
    val timesUsed: Int = 0
) {
    fun calculateDiscount(subtotal: Double): Double {
        if (subtotal < minOrderAmount || isExpired || timesUsed >= usageLimit) return 0.0
        val discount = when (type) {
            VoucherType.FIXED_AMOUNT -> discountValue
            VoucherType.PERCENT -> (subtotal * (discountValue / 100.0)).coerceAtMost(maxDiscount)
        }
        return discount.coerceAtMost(subtotal)
    }
}