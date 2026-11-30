package com.example.d2cplatform.data.repository

import com.example.d2cplatform.data.model.Voucher
import com.example.d2cplatform.data.model.VoucherType

sealed class VoucherValidationResult {
    data class Success(val voucher: Voucher, val discountAmount: Double) : VoucherValidationResult()
    data class Error(val reason: String) : VoucherValidationResult()
}

class VoucherRepository {

    private val availableVouchers = listOf(
        Voucher(
            code = "GIAM10",
            description = "Giảm 10% cho đơn từ 100k (Tối đa 30k)",
            type = VoucherType.PERCENT,
            discountValue = 10.0,
            minOrderAmount = 100000.0,
            maxDiscount = 30000.0
        ),
        Voucher(
            code = "ANNGON20K",
            description = "Giảm 20.000đ cho đơn từ 80k",
            type = VoucherType.FIXED_AMOUNT,
            discountValue = 20000.0,
            minOrderAmount = 80000.0
        ),
        Voucher(
            code = "VIP50K",
            description = "Giảm 50.000đ cho đơn từ 200k",
            type = VoucherType.FIXED_AMOUNT,
            discountValue = 50000.0,
            minOrderAmount = 200000.0
        ),
        Voucher(
            code = "HETNAN",
            description = "Voucher đã hết hạn sử dụng",
            type = VoucherType.FIXED_AMOUNT,
            discountValue = 15000.0,
            minOrderAmount = 50000.0,
            isExpired = true
        )
    )

    fun getAvailableVouchers(): List<Voucher> = availableVouchers.filter { !it.isExpired }

    // Requirement 2.4: Kiểm tra áp voucher (Voucher KHÔNG được trừ vào phí giao hàng)
    fun validateVoucher(code: String, subtotal: Double): VoucherValidationResult {
        val voucher = availableVouchers.find { it.code.equals(code.trim(), ignoreCase = true) }
            ?: return VoucherValidationResult.Error("Mã giảm giá không tồn tại!")

        if (voucher.isExpired) {
            return VoucherValidationResult.Error("Mã giảm giá đã hết hạn sử dụng!")
        }

        if (subtotal < voucher.minOrderAmount) {
            val missing = String.format("%,.0f", voucher.minOrderAmount - subtotal)
            return VoucherValidationResult.Error("Đơn hàng chưa đạt tối thiểu ${String.format("%,.0f", voucher.minOrderAmount)}đ (Thiếu ${missing}đ)")
        }

        val discount = voucher.calculateDiscount(subtotal)
        return VoucherValidationResult.Success(voucher, discount)
    }
}