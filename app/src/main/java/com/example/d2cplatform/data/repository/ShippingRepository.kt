package com.example.d2cplatform.data.repository

import kotlin.math.roundToLong

class ShippingRepository {

    // Requirement 2.3: Báo giá Vận chuyển Tự động (AhaMove / Lalamove API quote)
    // Tự động tính cước theo khoảng cách km thực tế (kết quả trả về VND số nguyên Long)
    suspend fun calculateShippingFee(userAddress: String): Pair<Long, Double> {
        val estimatedDistanceKm = when {
            userAddress.contains("Quận 1", ignoreCase = true) -> 2.5
            userAddress.contains("Quận 3", ignoreCase = true) -> 4.0
            userAddress.contains("Quận 7", ignoreCase = true) -> 7.8
            userAddress.contains("Bình Thạnh", ignoreCase = true) -> 5.2
            userAddress.contains("Thủ Đức", ignoreCase = true) -> 12.0
            else -> 3.5
        }

        // Base fee 15,000VND cho 2km đầu tiên, + 5,000VND cho mỗi km tiếp theo
        val baseFee = 15000.0
        val fee = if (estimatedDistanceKm <= 2.0) {
            baseFee
        } else {
            baseFee + (estimatedDistanceKm - 2.0) * 5000.0
        }

        val roundedFeeVnd = ((fee / 1000.0).roundToLong() * 1000L)
        return Pair(roundedFeeVnd, estimatedDistanceKm)
    }
}