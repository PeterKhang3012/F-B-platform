package com.example.d2cplatform.ui.customer.cart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.d2cplatform.data.model.CartItem
import com.example.d2cplatform.data.repository.CartRepository
import com.example.d2cplatform.data.repository.MenuRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CartViewModel(
    private val cartRepository: CartRepository,
    private val menuRepository: MenuRepository
) : ViewModel() {

    val cartItems: StateFlow<List<CartItem>> = cartRepository.cartItems.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val cartSubtotal: StateFlow<Long> = cartRepository.cartItems.combine(cartRepository.cartItems) { items, _ ->
        items.sumOf { it.totalPrice }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0L
    )

    val issues = menuRepository.observeCartIssues(cartRepository.cartItems).stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap()
    )
    private val _refreshError = MutableStateFlow<String?>(null)
    val refreshError = _refreshError.asStateFlow()

    suspend fun refreshMenu() {
        try {
            menuRepository.refresh()
            _refreshError.value = null
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            _refreshError.value = "Chưa kiểm tra được thực đơn mới nhất. Vui lòng thử lại."
        }
    }

    fun updateQuantity(cartItemId: String, newQuantity: Int) {
        viewModelScope.launch {
            cartRepository.updateQuantity(cartItemId, newQuantity)
        }
    }

    fun deleteItem(cartItemId: String) {
        viewModelScope.launch {
            cartRepository.deleteCartItem(cartItemId)
        }
    }

    fun clearCart() {
        viewModelScope.launch {
            cartRepository.clearCart()
        }
    }
}