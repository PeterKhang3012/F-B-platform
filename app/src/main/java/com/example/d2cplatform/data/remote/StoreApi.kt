package com.example.d2cplatform.data.remote

import com.example.d2cplatform.data.model.MenuItem
import com.example.d2cplatform.data.model.Order
import org.json.JSONObject.NULL
import com.example.d2cplatform.data.model.OptionGroup
import com.example.d2cplatform.data.model.OptionItem
import com.example.d2cplatform.data.model.Voucher
import com.example.d2cplatform.data.model.VoucherType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else List(length()) { getJSONObject(it) }

internal data class StoreMenu(val categories: List<String>, val items: List<MenuItem>)

internal class StoreApi {
    private val api = JsonApi()

    suspend fun menu(): StoreMenu = withContext(Dispatchers.IO) {
        val result = api.request("/menu")
        val groups = result.getJSONArray("groups").objects()
        val names = groups.associate { it.getString("id") to it.getString("name") }
        val items = result.getJSONArray("items").objects().mapNotNull { item ->
            val id = item.getString("id")
            val category = names[item.getString("groupId")] ?: return@mapNotNull null
            val sizes = item.options(id, "sizes")
            val toppings = item.options(id, "toppings")
            MenuItem(
                id = id,
                name = item.getString("name"),
                category = category,
                basePrice = item.getLong("price"),
                isAvailable = item.getBoolean("available"),
                optionGroups = listOf(
                    OptionGroup("size", "Kích cỡ", true, sizes),
                    OptionGroup("topping", "Topping", false, toppings)
                )
            )
        }
        StoreMenu(names.values.toList(), items)
    }

    suspend fun validateVoucher(code: String, subtotal: Long): Pair<Voucher, Long> = withContext(Dispatchers.IO) {
        val result = api.request("/vouchers/validate", JSONObject().put("code", code).put("subtotal", subtotal))
        val row = result.getJSONObject("voucher")
        Voucher(
            code = row.getString("code"),
            description = row.optString("description"),
            type = VoucherType.valueOf(row.getString("type")),
            discountValue = row.getLong("discountValue"),
            minOrderAmount = row.getLong("minOrderAmount"),
            maxDiscount = row.optLong("maxDiscount", Long.MAX_VALUE),
            usageLimit = row.getInt("usageLimit"),
            timesUsed = row.getInt("timesUsed")
        ) to result.getLong("discountAmount")
    }

    suspend fun shopStatus(): JSONObject = withContext(Dispatchers.IO) {
        api.request("/shop/status")
    }

    suspend fun shippingConfig(): JSONObject = withContext(Dispatchers.IO) {
        api.request("/shipping/config")
    }

    suspend fun shippingQuote(address: String, latitude: Double, longitude: Double): JSONObject =
        withContext(Dispatchers.IO) {
            api.request("/shipping/quote", JSONObject().put("address", address)
                .put("latitude", latitude).put("longitude", longitude))
        }

    suspend fun history(key: String): List<JSONObject> = withContext(Dispatchers.IO) {
        JsonApi().apply { token = key }.request("/customer/orders").getJSONArray("orders").objects()
    }

    suspend fun review(id: String, key: String, rating: Int, comment: String): JSONObject =
        withContext(Dispatchers.IO) {
            JsonApi().apply { token = key }.request("/customer/orders/$id/review",
                JSONObject().put("rating", rating).put("comment", comment))
        }

    suspend fun notifications(key: String, tokenValue: String) = withContext(Dispatchers.IO) {
        JsonApi().apply { token = key }.request("/customer/notifications", JSONObject().put("token", tokenValue))
    }

    suspend fun placeOrder(order: Order, key: String, fcmToken: String?): JSONObject = withContext(Dispatchers.IO) {
        val lines = JSONArray(order.items.map { item ->
            JSONObject().put("menuItemId", item.menuItemId).put("name", item.menuItemName).put("size", item.selectedSize?.name ?: "Mặc định")
                .put("toppings", JSONArray(item.selectedToppings.map { it.name }))
                .put("quantity", item.quantity).put("note", item.note)
        })
        val request = JSONObject().put("id", order.id).put("address", order.deliveryAddress.address)
            .put("lines", lines).put("total", order.totalAmount).put("payment", if (order.isPaid) "ONLINE" else "COD")
            .put("paid", order.isPaid).put("subtotal", order.subtotal).put("shippingFee", order.shippingFee)
            .put("discountAmount", order.discountAmount).put("voucherCode", order.voucherCode ?: NULL)
            .put("quoteId", order.shippingQuoteId ?: NULL).put("note", order.deliveryNote)
            .put("customerName", order.deliveryAddress.recipientName).put("customerPhone", order.deliveryAddress.recipientPhone)
        if (!fcmToken.isNullOrBlank()) request.put("customerToken", fcmToken)
        val client = JsonApi().apply { token = key }
        try {
            client.request("/customer/orders", request)
        } catch (_: java.io.IOException) {
            client.request("/customer/orders", request)
        }
    }

    private fun JSONObject.options(itemId: String, key: String): List<OptionItem> =
        getJSONArray(key).objects().map {
            val name = it.getString("name")
            OptionItem("$itemId:$key:$name", name, it.getLong("surcharge"), it.optBoolean("available", true))
        }
}
