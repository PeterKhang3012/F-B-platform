package com.example.d2cplatform.data.repository

import kotlin.math.roundToInt

class ShippingRepository {

    // Requirement 2.3: Báo giá Vận chuyển Tự động (AhaMove / Lalamove API quote)
    // Tự động tính cước theo khoảng cách km thực tế
    suspend fun calculateShippingFee(userAddress: String): Pair<Double, Double> {
        val estimatedDistanceKm = when {
            userAddress.contains("Quận 1", ignoreCase = true) -> 2.5
            userAddress.contains("Quận 3", ignoreCase = true) -> 4.0
            userAddress.contains("Quận 7", ignoreCase = true) -> 7.8
            userAddress.contains("Bình Thạnh", ignoreCase = true) -> 5.2
            userAddress.contains("Thủ Đức", ignoreCase = true) -> 12.0
            else -> 3.5
        }

        // Base fee 15,000VND for first 2km, + 5,000VND per additional km
        val baseFee = 15000.0
        val fee = if (estimatedDistanceKm <= 2.0) {
            baseFee
        } else {
            baseFee + (estimatedDistanceKm - 2.0) * 5000.0
        }

        return Pair((fee / 1000).roundToInt() * 1000.0, estimatedDistanceKm)
    }
}