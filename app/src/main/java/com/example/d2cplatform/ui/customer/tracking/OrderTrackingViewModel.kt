package com.example.d2cplatform.ui.customer.tracking

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.d2cplatform.data.model.Order
import com.example.d2cplatform.data.model.OrderStatus
import com.example.d2cplatform.data.repository.OrderRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class OrderTrackingViewModel(
    private val orderId: String,
    private val orderRepository: OrderRepository
) : ViewModel() {

    val currentOrder: StateFlow<Order?> = orderRepository.getOrderById(orderId).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    // Helper functions to simulate store owner status updates for demo video recording!
    fun simulateNextStatus() {
        val order = currentOrder.value ?: return
        val nextStatus = when (order.status) {
            OrderStatus.PENDING -> OrderStatus.PREPARING
            OrderStatus.PREPARING -> OrderStatus.PACKED
            OrderStatus.PACKED -> OrderStatus.DELIVERING
            OrderStatus.DELIVERING -> OrderStatus.COMPLETED
            else -> order.status
        }
        orderRepository.updateOrderStatus(orderId, nextStatus)
    }

    fun simulateStoreRejection() {
        viewModelScope.launch {
            if (currentOrder.value?.isPaid == true) {
                orderRepository.refundOrder(orderId)
            } else {
                orderRepository.updateOrderStatus(orderId, OrderStatus.CANCELLED, "Quán hết nguyên liệu chả cá")
            }
        }
    }
}