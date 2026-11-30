package com.example.d2cplatform.data.repository

import com.example.d2cplatform.data.local.CartDao
import com.example.d2cplatform.data.local.CartEntity
import com.example.d2cplatform.data.model.CartItem
import com.example.d2cplatform.data.model.MenuItem
import com.example.d2cplatform.data.model.OptionItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class CartRepository(private val cartDao: CartDao) {

    val cartItems: Flow<List<CartItem>> = cartDao.getAllCartItems().map { list ->
        list.map { it.toCartItem() }
    }

    suspend fun addToCart(
        menuItem: MenuItem,
        selectedSize: OptionItem?,
        selectedToppings: List<OptionItem>,
        note: String,
        quantity: Int = 1
    ) = withContext(Dispatchers.IO) {
        val sizeId = selectedSize?.id ?: "no_size"
        val toppingsId = selectedToppings.map { it.id }.sorted().joinToString(",")
        val cleanNote = note.trim()
        val cartItemId = "${menuItem.id}_${sizeId}_${toppingsId}_${cleanNote}"

        val existing = cartDao.getCartItemById(cartItemId)
        val newQuantity = (existing?.quantity ?: 0) + quantity

        val newItem = CartItem(
            cartItemId = cartItemId,
            menuItemId = menuItem.id,
            menuItemName = menuItem.name,
            menuItemImage = menuItem.imageUrl,
            basePrice = menuItem.basePrice,
            selectedSize = selectedSize,
            selectedToppings = selectedToppings,
            note = cleanNote,
            quantity = newQuantity
        )

        cartDao.insertOrUpdate(CartEntity.fromCartItem(newItem))
    }

    suspend fun updateQuantity(cartItemId: String, newQuantity: Int) = withContext(Dispatchers.IO) {
        if (newQuantity <= 0) {
            cartDao.deleteById(cartItemId)
        } else {
            val existing = cartDao.getCartItemById(cartItemId)
            if (existing != null) {
                cartDao.insertOrUpdate(existing.copy(quantity = newQuantity))
            }
        }
    }

    suspend fun deleteCartItem(cartItemId: String) = withContext(Dispatchers.IO) {
        cartDao.deleteById(cartItemId)
    }

    suspend fun clearCart() = withContext(Dispatchers.IO) {
        cartDao.clearCart()
    }
}