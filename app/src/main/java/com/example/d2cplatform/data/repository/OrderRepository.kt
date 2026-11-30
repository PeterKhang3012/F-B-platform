package com.example.d2cplatform.data.repository

import com.example.d2cplatform.data.model.DriverInfo
import com.example.d2cplatform.data.model.Order
import com.example.d2cplatform.data.model.OrderStatus
import com.example.d2cplatform.data.model.StoreStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class OrderRepository {

    private val ordersState = MutableStateFlow<List<Order>>(emptyList())
    private val storeStatusState = MutableStateFlow(StoreStatus(isOpen = true, isBusy = false))

    fun getOrders(): Flow<List<Order>> = ordersState

    fun getOrderById(orderId: String): Flow<Order?> = ordersState.map { list ->
        list.find { it.id == orderId }
    }

    fun getStoreStatus(): Flow<StoreStatus> = storeStatusState

    // Set Store status (simulates Store owner setting status)
    fun setStoreStatus(isOpen: Boolean, isBusy: Boolean, busyMsg: String = "") {
        storeStatusState.value = StoreStatus(isOpen = isOpen, isBusy = isBusy, busyUntilMessage = busyMsg)
    }

    // Requirement 2.5: Chặn đặt hàng khi quán bận / đóng cửa
    suspend fun placeOrder(order: Order): Result<Order> {
        val store = storeStatusState.value
        if (!store.isOpen) {
            return Result.failure(Exception("Quán hiện đang ĐÓNG CỬA! Vui lòng quay lại sau."))
        }
        if (store.isBusy) {
            val msg = if (store.busyUntilMessage.isNotEmpty()) store.busyUntilMessage else "Quán đang bận xử lý nhiều đơn! Vui lòng đợi trong giây lát."
            return Result.failure(Exception(msg))
        }

        val generatedId = "ORD_${System.currentTimeMillis().toString().takeLast(6)}"
        val newOrder = order.copy(id = generatedId, status = OrderStatus.PENDING)

        val updated = listOf(newOrder) + ordersState.value
        ordersState.value = updated
        return Result.success(newOrder)
    }

    // Simulation of store changing status & driver dispatch (Requirement 3.1, 4.1, 4.2, 5.1)
    fun updateOrderStatus(orderId: String, newStatus: OrderStatus, rejectionReason: String? = null) {
        val currentList = ordersState.value.toMutableList()
        val index = currentList.indexOfFirst { it.id == orderId }
        if (index != -1) {
            var order = currentList[index].copy(status = newStatus, rejectionReason = rejectionReason)
            if (newStatus == OrderStatus.DELIVERING && order.driverInfo == null) {
                order = order.copy(driverInfo = DriverInfo())
            }
            currentList[index] = order
            ordersState.value = currentList
        }
    }

    // Requirement 2.5: Hàm hoàn tiền (nếu quán từ chối đơn online)
    suspend fun refundOrder(orderId: String): Boolean {
        val order = ordersState.value.find { it.id == orderId } ?: return false
        if (order.isPaid) {
            // Process refund simulation
            updateOrderStatus(orderId, OrderStatus.CANCELLED, "Quán từ chối đơn - Đã hoàn tiền ${String.format("%,.0f", order.totalAmount)}đ vào tài khoản")
            return true
        }
        return false
    }

    // Requirement 5.3: Đánh giá đơn hàng
    suspend fun submitReview(orderId: String, rating: Int, comment: String): Boolean {
        val currentList = ordersState.value.toMutableList()
        val index = currentList.indexOfFirst { it.id == orderId }
        if (index != -1 && currentList[index].status == OrderStatus.COMPLETED) {
            currentList[index] = currentList[index].copy(rating = rating, reviewComment = comment)
            ordersState.value = currentList
            return true
        }
        return false
    }
}