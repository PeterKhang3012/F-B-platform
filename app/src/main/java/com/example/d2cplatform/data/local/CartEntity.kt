package com.example.d2cplatform.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.d2cplatform.data.model.CartItem
import com.example.d2cplatform.data.model.OptionItem

// Entity lưu giỏ hàng bằng Room DB với số tiền là Long (VND)
@Entity(tableName = "cart_items")
data class CartEntity(
    @PrimaryKey val cartItemId: String,
    val menuItemId: String,
    val menuItemName: String,
    val menuItemImage: String,
    val basePrice: Long,
    val sizeName: String?,
    val sizePriceExtra: Long?,
    val toppingNames: String,
    val toppingPrices: String,
    val toppingIds: String,
    val note: String,
    val quantity: Int
) {
    fun toCartItem(): CartItem {
        val size = if (!sizeName.isNullOrEmpty()) OptionItem(id = "size", name = sizeName, priceExtra = sizePriceExtra ?: 0L) else null
        val toppings = if (toppingNames.isNotEmpty()) {
            val names = toppingNames.split(";")
            val prices = toppingPrices.split(";").map { it.toLongOrNull() ?: 0L }
            val ids = toppingIds.split(";")
            names.indices.map { i ->
                OptionItem(id = ids.getOrElse(i) { "t_$i" }, name = names[i], priceExtra = prices.getOrElse(i) { 0L })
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