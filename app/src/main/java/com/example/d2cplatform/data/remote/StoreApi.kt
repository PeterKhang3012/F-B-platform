package com.example.d2cplatform.data.remote

import com.example.d2cplatform.data.model.MenuItem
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

    suspend fun redeemVoucher(code: String, subtotal: Long, discount: Long, purchaseId: String) =
        withContext(Dispatchers.IO) {
            val request = JSONObject().put("code", code).put("subtotal", subtotal)
                .put("expectedDiscount", discount).put("purchaseId", purchaseId)
            try {
                api.request("/vouchers/redeem", request)
            } catch (_: java.io.IOException) {
                api.request("/vouchers/redeem", request)
            }
        }

    private fun JSONObject.options(itemId: String, key: String): List<OptionItem> =
        getJSONArray(key).objects().filter { it.optBoolean("available", true) }.map {
            val name = it.getString("name")
            OptionItem("$itemId:$key:$name", name, it.getLong("surcharge"))
        }
}
