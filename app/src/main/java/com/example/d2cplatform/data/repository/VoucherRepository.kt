package com.example.d2cplatform.data.repository

import com.example.d2cplatform.data.model.Voucher
import com.example.d2cplatform.data.model.VoucherType
import com.example.d2cplatform.data.remote.StoreApi

sealed class VoucherValidationResult {
    data class Success(val voucher: Voucher, val discountAmount: Long) : VoucherValidationResult()
    data class Error(val reason: String) : VoucherValidationResult()
}

class VoucherRepository {

    private val availableVouchers = listOf(
        Voucher(
            code = "GIAM10",
            description = "Giảm 10% cho đơn từ 100k (Tối đa 30k)",
            type = VoucherType.PERCENT,
            discountValue = 10L,
            minOrderAmount = 100000L,
            maxDiscount = 30000L
        ),
        Voucher(
            code = "ANNGON20K",
            description = "Giảm 20.000đ cho đơn từ 80k",
            type = VoucherType.FIXED_AMOUNT,
            discountValue = 20000L,
            minOrderAmount = 80000L
        ),
        Voucher(
            code = "VIP50K",
            description = "Giảm 50.000đ cho đơn từ 200k",
            type = VoucherType.FIXED_AMOUNT,
            discountValue = 50000L,
            minOrderAmount = 200000L
        ),
        Voucher(
            code = "HETNAN",
            description = "Voucher đã hết hạn sử dụng",
            type = VoucherType.FIXED_AMOUNT,
            discountValue = 15000L,
            minOrderAmount = 50000L,
            isExpired = true
        )
    )

    private val api = StoreApi()

    suspend fun validateStoreVoucher(code: String, subtotal: Long): VoucherValidationResult.Success {
        val (voucher, amount) = api.validateVoucher(code, subtotal)
        return VoucherValidationResult.Success(voucher, amount)
    }

    suspend fun redeemStoreVoucher(code: String, subtotal: Long, discount: Long, purchaseId: String) {
        api.redeemVoucher(code, subtotal, discount, purchaseId)
    }

    // Requirement 2.4: Kiểm tra áp voucher (Voucher KHÔNG được trừ vào phí giao hàng)
    fun validateVoucher(code: String, subtotal: Long): VoucherValidationResult {
        val voucher = availableVouchers.find { it.code.equals(code.trim(), ignoreCase = true) }
            ?: return VoucherValidationResult.Error("Mã giảm giá không tồn tại!")

        if (voucher.isExpired) {
            return VoucherValidationResult.Error("Mã giảm giá đã hết hạn sử dụng!")
        }

        if (voucher.timesUsed >= voucher.usageLimit) {
            return VoucherValidationResult.Error("Voucher đã hết lượt!")
        }

        if (subtotal < voucher.minOrderAmount) {
            val missing = voucher.minOrderAmount - subtotal
            return VoucherValidationResult.Error("Đơn hàng chưa đạt tối thiểu ${voucher.minOrderAmount}đ (Thiếu ${missing}đ)")
        }

        val discount = voucher.calculateDiscount(subtotal)
        return VoucherValidationResult.Success(voucher, discount)
    }
}