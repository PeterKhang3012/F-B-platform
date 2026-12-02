package com.example.d2cplatform.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object UserSession {
    private const val INITIAL_BALANCE = 500_000L
    private var offlineBalance = INITIAL_BALANCE
    private val _walletBalance = MutableStateFlow(INITIAL_BALANCE)
    val walletBalance = _walletBalance.asStateFlow()

    fun updateServerBalance(balance: Long) {
        _walletBalance.value = balance
    }

    @Synchronized
    fun deduct(amount: Long): Boolean {
        _walletBalance.value = offlineBalance
        if (offlineBalance < amount) return false
        offlineBalance -= amount
        _walletBalance.value = offlineBalance
        return true
    }

    @Synchronized
    fun refund(amount: Long) {
        offlineBalance += amount
        _walletBalance.value = offlineBalance
    }
}
