package com.example.d2cplatform.ui.customer.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.d2cplatform.data.model.Order
import com.example.d2cplatform.data.model.OrderStatus
import com.example.d2cplatform.data.repository.CartRepository
import com.example.d2cplatform.data.repository.MenuRepository
import com.example.d2cplatform.data.repository.OrderRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class OrderHistoryViewModel(
    private val orderRepository: OrderRepository,
    private val cartRepository: CartRepository,
    private val menuRepository: MenuRepository
) : ViewModel() {

    val orders: StateFlow<List<Order>> = orderRepository.getOrders().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // Requirement 5.4: Tái mua hàng ("Đặt lại đơn này")
    fun reorder(order: Order, onComplete: () -> Unit) {
        viewModelScope.launch {
            val menuList = menuRepository.getMenu().first()
            order.items.forEach { cartItem ->
                val menuItem = menuList.find { it.id == cartItem.menuItemId }
                if (menuItem != null) {
                    cartRepository.addToCart(
                        menuItem = menuItem,
                        selectedSize = cartItem.selectedSize,
                        selectedToppings = cartItem.selectedToppings,
                        note = cartItem.note,
                        quantity = cartItem.quantity
                    )
                }
            }
            onComplete()
        }
    }

    // Requirement 5.3: Đánh giá đơn hàng
    fun submitReview(orderId: String, rating: Int, comment: String) {
        viewModelScope.launch {
            orderRepository.submitReview(orderId, rating, comment)
        }
    }
}