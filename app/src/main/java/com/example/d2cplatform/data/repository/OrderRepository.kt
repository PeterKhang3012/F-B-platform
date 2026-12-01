package com.example.d2cplatform.data.repository

import com.example.d2cplatform.data.model.CartItem
import com.example.d2cplatform.data.model.DeliveryAddress
import com.example.d2cplatform.data.model.DriverInfo
import com.example.d2cplatform.data.model.OptionItem
import com.example.d2cplatform.data.model.Order
import com.example.d2cplatform.data.model.OrderStatus
import com.example.d2cplatform.data.model.PaymentMethod
import com.example.d2cplatform.data.model.PaymentStatus
import com.example.d2cplatform.data.model.ShopStatus
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class OrderRepository {

    companion object {
        val instance = OrderRepository()
    }

    private val ordersState = MutableStateFlow<List<Order>>(emptyList())
    private val storeStatusState = MutableStateFlow(ShopStatus(isOpen = true, isBusy = false))
    private val firestore = runCatching { FirebaseFirestore.getInstance() }.getOrNull()

    fun getOrders(): Flow<List<Order>> = ordersState

    fun getAllOrdersSnapshot(): List<Order> = ordersState.value

    fun getOrderById(orderId: String): Flow<Order?> = ordersState.map { list ->
        list.find { it.id == orderId }
    }

    fun getStoreStatus(): Flow<ShopStatus> = storeStatusState

    fun setStoreStatus(isOpen: Boolean, isBusy: Boolean, busyMsg: String = "") {
        storeStatusState.value = ShopStatus(isOpen = isOpen, isBusy = isBusy, busyUntilMessage = busyMsg)
    }

    suspend fun placeOrder(order: Order, beforePlacement: suspend () -> Unit = {}): Result<Order> {
        val store = storeStatusState.value
        if (!store.isOpen) {
            return Result.failure(Exception("Quán hiện đang ĐÓNG CỬA! Vui lòng quay lại sau."))
        }
        if (store.isBusy) {
            val msg = if (store.busyUntilMessage.isNotEmpty()) store.busyUntilMessage else "Quán đang bận xử lý nhiều đơn! Vui lòng đợi trong giây lát."
            return Result.failure(Exception(msg))
        }

        val generatedId = "ORD_${System.currentTimeMillis().toString().takeLast(6)}"
        val codAmount = if (order.paymentMethod == PaymentMethod.COD) order.totalAmount else 0L

        val newOrder = order.copy(
            id = generatedId,
            codAmount = codAmount,
            status = OrderStatus.PLACED,
            createdAt = System.currentTimeMillis()
        )

        beforePlacement()
        val updated = listOf(newOrder) + ordersState.value
        ordersState.value = updated

        // Ghi trực tiếp đơn hàng lên Cloud Firestore
        runCatching {
            firestore?.collection("orders")?.document(generatedId)?.set(
                mapOf(
                    "id" to generatedId,
                    "customerId" to newOrder.customerId,
                    "deliveryAddress" to newOrder.deliveryAddress.address,
                    "subtotal" to newOrder.subtotal,
                    "shippingFee" to newOrder.shippingFee,
                    "discountAmount" to newOrder.discountAmount,
                    "totalAmount" to newOrder.totalAmount,
                    "paymentMethod" to newOrder.paymentMethod.name,
                    "paymentStatus" to newOrder.paymentStatus.name,
                    "status" to newOrder.status.name,
                    "createdAt" to newOrder.createdAt
                )
            )
        }

        return Result.success(newOrder)
    }

    fun updateOrderStatus(orderId: String, newStatus: OrderStatus, rejectionReason: String? = null) {
        val currentList = ordersState.value.toMutableList()
        val index = currentList.indexOfFirst { it.id == orderId }
        if (index != -1) {
            var order = currentList[index].copy(
                status = newStatus,
                rejectionReason = rejectionReason,
                updatedAt = System.currentTimeMillis()
            )

            // FIX LỖI "MẤT TIỀN KHÁCH HÀNG": Tự động cộng tiền hoàn vào Ví Khách Hàng khi Quán Từ Chối Đơn
            if (newStatus == OrderStatus.REJECTED && order.isPaid) {
                UserSession.refund(order.totalAmount)
                order = order.copy(paymentStatus = PaymentStatus.REFUNDED)
            }

            // TỰ ĐỘNG CHUYỂN TRẠNG THÁI THANH TOÁN (COD) KHI GIAO THÀNH CÔNG
            if (newStatus == OrderStatus.DELIVERED && !order.isPaid) {
                order = order.copy(isPaid = true, paymentStatus = PaymentStatus.PAID)
            }

            // Sinh Mock Driver khi tìm tài xế
            if (newStatus == OrderStatus.FINDING_DRIVER || newStatus == OrderStatus.DELIVERING) {
                if (order.driverInfo == null) {
                    order = order.copy(
                        driverInfo = DriverInfo(
                            name = "Nguyễn Văn Tài (AhaMove)",
                            phone = "0909123456",
                            licensePlate = "59-P1 123.45"
                        )
                    )
                }
            }

            currentList[index] = order
            ordersState.value = currentList

            runCatching {
                firestore?.collection("orders")?.document(orderId)?.update(
                    mapOf(
                        "status" to newStatus.name,
                        "paymentStatus" to order.paymentStatus.name,
                        "rejectionReason" to (rejectionReason ?: ""),
                        "updatedAt" to System.currentTimeMillis()
                    )
                )
            }
        }
    }

    suspend fun refundOrder(orderId: String): Boolean {
        // Hàm này giờ chỉ để gọi updateOrderStatus, việc cộng tiền đã tự động được xử lý bên trong updateOrderStatus
        val order = ordersState.value.find { it.id == orderId } ?: return false
        if (order.isPaid) {
            updateOrderStatus(
                orderId = orderId,
                newStatus = OrderStatus.REJECTED,
                rejectionReason = "Quán từ chối đơn - Đã tự động hoàn tiền ${order.totalAmount}đ vào ví của bạn"
            )
            return true
        }
        return false
    }

    suspend fun submitReview(orderId: String, rating: Int, comment: String): Boolean {
        val currentList = ordersState.value.toMutableList()
        val index = currentList.indexOfFirst { it.id == orderId }
        if (index != -1 && currentList[index].status == OrderStatus.DELIVERED) {
            currentList[index] = currentList[index].copy(rating = rating, reviewComment = comment)
            ordersState.value = currentList

            runCatching {
                firestore?.collection("orders")?.document(orderId)?.update(
                    mapOf(
                        "rating" to rating,
                        "reviewComment" to comment
                    )
                )
            }
            return true
        }
        return false
    }
}