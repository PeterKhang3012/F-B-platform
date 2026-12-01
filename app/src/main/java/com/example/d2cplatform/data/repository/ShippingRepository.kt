package com.example.d2cplatform.data.repository

import android.content.Context
import android.location.Geocoder
import com.example.d2cplatform.data.remote.StoreApi
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToLong

data class ShippingQuote(
    val fee: Long,
    val distanceKm: Double,
    val quoteId: String? = null
)

class ShippingRepository(private val context: Context) {
    private val api = StoreApi()

    suspend fun usesLalamove(): Boolean? = try {
        api.shippingConfig().optString("provider") == "lalamove"
    } catch (_: IOException) {
        null
    }

    @Suppress("DEPRECATION")
    suspend fun quote(address: String, coordinates: String, useLalamove: Boolean): ShippingQuote {
        if (!useLalamove) {
            val (fee, distance) = estimate(address)
            return ShippingQuote(fee, distance)
        }
        require(address.isNotBlank()) { "Nhập địa chỉ nhận hàng" }
        val point = if (coordinates.isNotBlank()) {
            val values = coordinates.split(',').map { it.trim().toDoubleOrNull() }
            val lat = values.getOrNull(0)
            val lng = values.getOrNull(1)
            require(values.size == 2 && lat != null && lng != null &&
                lat in -90.0..90.0 && lng in -180.0..180.0) { "Tọa độ phải theo dạng vĩ độ, kinh độ" }
            lat to lng
        } else withContext(Dispatchers.IO) {
            val match = try {
                Geocoder(context).getFromLocationName("$address, Việt Nam", 1)?.firstOrNull()
            } catch (_: IOException) {
                null
            }
            require(match != null && match.hasLatitude() && match.hasLongitude()) {
                "Chưa tìm được tọa độ. Nhập vĩ độ, kinh độ của địa chỉ nhận hàng."
            }
            match.latitude to match.longitude
        }
        val quote = api.shippingQuote(address, point.first, point.second)
        return ShippingQuote(quote.getLong("fee"), quote.getDouble("distanceKm"), quote.getString("quoteId"))
    }

    private fun estimate(userAddress: String): Pair<Long, Double> {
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