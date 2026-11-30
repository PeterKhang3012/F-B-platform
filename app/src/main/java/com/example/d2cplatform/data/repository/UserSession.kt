package com.example.d2cplatform.data.repository

import kotlinx.coroutines.flow.MutableStateFlow

// Singleton quản lý phiên đăng nhập và Ví điện tử (Dùng chung toàn App)
object UserSession {
    val walletBalance = MutableStateFlow(500000L) // Ví mặc định 500.000đ

    @Synchronized
    fun deduct(amount: Long): Boolean {
        if (walletBalance.value >= amount) {
            walletBalance.value -= amount
            return true
        }
        return false
    }

    @Synchronized
    fun refund(amount: Long) {
        walletBalance.value += amount
    }
}