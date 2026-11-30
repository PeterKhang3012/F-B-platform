package com.example.d2cplatform.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.d2cplatform.data.model.CartItem
import com.example.d2cplatform.data.model.OptionItem

@Entity(tableName = "cart_items")
data class CartEntity(
    @PrimaryKey val cartItemId: String,
    val menuItemId: String,
    val menuItemName: String,
    val menuItemImage: String,
    val basePrice: Double,
    val sizeName: String?,
    val sizePriceExtra: Double?,
    val toppingNames: String, // Comma separated names
    val toppingPrices: String, // Comma separated prices
    val toppingIds: String, // Comma separated ids
    val note: String,
    val quantity: Int
) {
    fun toCartItem(): CartItem {
        val size = if (!sizeName.isNullOrEmpty()) OptionItem(id = "size", name = sizeName, priceExtra = sizePriceExtra ?: 0.0) else null
        val toppings = if (toppingNames.isNotEmpty()) {
            val names = toppingNames.split(";")
            val prices = toppingPrices.split(";").map { it.toDoubleOrNull() ?: 0.0 }
            val ids = toppingIds.split(";")
            names.indices.map { i ->
                OptionItem(id = ids.getOrElse(i) { "t_$i" }, name = names[i], priceExtra = prices.getOrElse(i) { 0.0 })
            }
        } else emptyList()

        return CartItem(
            cartItemId = cartItemId,
            menuItemId = menuItemId,
            menuItemName = menuItemName,
            menuItemImage = menuItemImage,
            basePrice = basePrice,
            selectedSize = size,
            selectedToppings = toppings,
            note = note,
            quantity = quantity
        )
    }

    companion object {
        fun fromCartItem(item: CartItem): CartEntity {
            return CartEntity(
                cartItemId = item.cartItemId,
                menuItemId = item.menuItemId,
                menuItemName = item.menuItemName,
                menuItemImage = item.menuItemImage,
                basePrice = item.basePrice,
                sizeName = item.selectedSize?.name,
                sizePriceExtra = item.selectedSize?.priceExtra,
                toppingNames = item.selectedToppings.joinToString(";") { it.name },
                toppingPrices = item.selectedToppings.joinToString(";") { it.priceExtra.toString() },
                toppingIds = item.selectedToppings.joinToString(";") { it.id },
                note = item.note,
                quantity = item.quantity
            )
        }
    }
}