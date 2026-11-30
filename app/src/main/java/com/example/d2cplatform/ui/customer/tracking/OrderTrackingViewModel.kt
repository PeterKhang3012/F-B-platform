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

    // Luồng trạng thái chuẩn: PLACED -> CONFIRMED -> PACKED -> FINDING_DRIVER -> DRIVER_ARRIVED -> PICKED_UP -> DELIVERING -> DELIVERED
    fun simulateNextStatus() {
        val order = currentOrder.value ?: return
        val nextStatus = when (order.status) {
            OrderStatus.PLACED -> OrderStatus.CONFIRMED
            OrderStatus.CONFIRMED -> OrderStatus.PACKED
            OrderStatus.PACKED -> OrderStatus.FINDING_DRIVER
            OrderStatus.FINDING_DRIVER -> OrderStatus.DRIVER_ARRIVED
            OrderStatus.DRIVER_ARRIVED -> OrderStatus.PICKED_UP
            OrderStatus.PICKED_UP -> OrderStatus.DELIVERING
            OrderStatus.DELIVERING -> OrderStatus.DELIVERED
            else -> order.status
        }
        orderRepository.updateOrderStatus(orderId, nextStatus)
    }

    fun simulateStoreRejection() {
        viewModelScope.launch {
            if (currentOrder.value?.isPaid == true) {
                orderRepository.refundOrder(orderId)
            } else {
                orderRepository.updateOrderStatus(orderId, OrderStatus.REJECTED, "Quán hết nguyên liệu chả cá")
            }
        }
    }
}