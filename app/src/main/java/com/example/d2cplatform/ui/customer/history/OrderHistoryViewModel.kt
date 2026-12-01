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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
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

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    fun clearMessage() {
        _message.value = null
    }

    fun reorder(order: Order, onComplete: () -> Unit) {
        if (order.status != OrderStatus.DELIVERED) return
        viewModelScope.launch {
            try {
                menuRepository.refresh()
                require(order.items.isNotEmpty()) { "Đơn cũ thiếu chi tiết món để đặt lại." }
                val menu = menuRepository.getMenu().first().associateBy { it.id }
                val currentItems = order.items.map { line ->
                    val item = menu[line.menuItemId]
                    require(item?.isAvailable == true) { "${line.menuItemName} đã hết hàng hoặc không còn bán." }
                    val sizeGroup = item.optionGroups.firstOrNull { it.isRequired }
                    val size = sizeGroup?.options?.find { it.name == line.selectedSize?.name }
                    require(sizeGroup == null || size != null) { "Size của ${line.menuItemName} không còn." }
                    val availableToppings = item.optionGroups.firstOrNull { !it.isRequired }?.options.orEmpty()
                    val toppings = line.selectedToppings.map { old ->
                        requireNotNull(availableToppings.find { it.isAvailable && it.name == old.name }) {
                            "Topping ${old.name} của ${line.menuItemName} không còn."
                        }
                    }
                    Triple(item, size, toppings)
                }
                order.items.zip(currentItems).forEach { (line, current) ->
                    cartRepository.addToCart(current.first, current.second, current.third, line.note, line.quantity)
                }
                onComplete()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _message.value = error.message ?: "Không thể đặt lại đơn."
            }
        }
    }

    fun submitReview(orderId: String, rating: Int, comment: String) {
        viewModelScope.launch {
            try {
                if (!orderRepository.submitReview(orderId, rating, comment)) {
                    _message.value = "Chỉ đánh giá được đơn đã giao."
                } else {
                    _message.value = "Đã lưu đánh giá."
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _message.value = error.message ?: "Không lưu được đánh giá."
            }
        }
    }
}
