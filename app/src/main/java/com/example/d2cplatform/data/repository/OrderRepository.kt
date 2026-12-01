package com.example.d2cplatform.data.repository

import android.content.Context
import com.example.d2cplatform.data.remote.objects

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
import com.example.d2cplatform.data.remote.StoreApi
import java.util.UUID
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import org.json.JSONObject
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

    private val storeApi = StoreApi()
    private val remoteOrders = mutableSetOf<String>()
    private lateinit var deviceKey: String
    @Volatile private var fcmToken: String? = null
    private var registeredFcmToken: String? = null

    fun initialize(context: Context) {
        val preferences = context.getSharedPreferences("customer_orders", Context.MODE_PRIVATE)
        deviceKey = preferences.getString("device_key", null) ?: UUID.randomUUID().toString().also {
            preferences.edit().putString("device_key", it).apply()
        }
    }

    fun updateFcmToken(token: String) {
        fcmToken = token
    }
    private val confirmations = mutableSetOf<String>()
    private var pendingPlacement: Pair<Order, String>? = null

    fun getOrders(): Flow<List<Order>> = ordersState

    fun getAllOrdersSnapshot(): List<Order> = ordersState.value.filterNot { it.id in remoteOrders }

    fun getOrderById(orderId: String): Flow<Order?> = ordersState.map { list ->
        list.find { it.id == orderId }
    }

    fun getStoreStatus(): Flow<ShopStatus> = storeStatusState

    fun setStoreStatus(isOpen: Boolean, isBusy: Boolean, busyMsg: String = "") {
        storeStatusState.value = ShopStatus(isOpen = isOpen, isBusy = isBusy, busyUntilMessage = busyMsg)
    }

    suspend fun placeOrder(order: Order, connected: Boolean): Result<Order> {
        val store = storeStatusState.value
        if (!connected && !store.isOpen) {
            return Result.failure(Exception("Quán hiện đang ĐÓNG CỬA! Vui lòng quay lại sau."))
        }
        if (!connected && store.isBusy) {
            val msg = if (store.busyUntilMessage.isNotEmpty()) store.busyUntilMessage else "Quán đang bận xử lý nhiều đơn! Vui lòng đợi trong giây lát."
            return Result.failure(Exception(msg))
        }

        val generatedId = "ORD_${UUID.randomUUID()}"
        val codAmount = if (order.paymentMethod == PaymentMethod.COD) order.totalAmount else 0L

        var newOrder = order.copy(
            id = generatedId,
            codAmount = codAmount,
            status = OrderStatus.PLACED,
            createdAt = System.currentTimeMillis()
        )

        if (connected) {
            val retry = pendingPlacement?.takeIf { (previous, _) ->
                previous.copy(id = newOrder.id, createdAt = newOrder.createdAt, updatedAt = newOrder.updatedAt) == newOrder
            }
            val (request, key) = retry ?: (newOrder to deviceKey)
            pendingPlacement = request to key
            try {
                val status = storeApi.placeOrder(request, key, fcmToken)
                newOrder = applyRemoteStatus(request, status)
                remoteOrders.add(request.id)
                pendingPlacement = null
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (error !is IOException) pendingPlacement = null
                return Result.failure(error)
            }
        }
        val placed = newOrder
        ordersState.update { listOf(placed) + it.filterNot { row -> row.id == placed.id } }

        // Express already persists connected demo orders.
        if (!connected) runCatching {
            firestore?.collection("orders")?.document(newOrder.id)?.set(
                mapOf(
                    "id" to newOrder.id,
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

    suspend fun syncStore(): List<String> {
        try {
            val shop = storeApi.shopStatus()
            val status = shop.getString("status")
            setStoreStatus(status != "CLOSED", status == "BUSY", "Quán đang bận, vui lòng thử lại sau.")
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            return emptyList()
        }

        val messages = mutableListOf<String>()
        val history = try {
            val token = fcmToken
            if (token != null && token != registeredFcmToken) {
                try {
                    storeApi.notifications(deviceKey, token)
                    registeredFcmToken = token
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                }
            }
            storeApi.history(deviceKey)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            return emptyList()
        }
        val known = ordersState.value.associateBy { it.id }
        val orders = history.map { data ->
            val id = data.getString("id")
            val previous = known[id]
            remoteOrders.add(id)
            if (data.optBoolean("confirmed") && confirmations.add(id) &&
                (previous != null || data.optString("status") == "CONFIRMED")) {
                messages.add("Quán đang chuẩn bị món")
            }
            applyRemoteStatus(previous ?: parseOrder(data), data)
        }
        ordersState.update { current ->
            val remoteIds = orders.mapTo(mutableSetOf()) { it.id }
            (orders + current.filterNot { it.id in remoteIds }).sortedByDescending { it.createdAt }
        }
        return messages
    }

    private fun parseOrder(data: JSONObject): Order {
        val paid = data.optBoolean("paid")
        val payment = if (data.optString("payment") == "ONLINE") PaymentMethod.ONLINE_SANDBOX else PaymentMethod.COD
        val total = data.optLong("total")
        val items = data.optJSONArray("items").objects().mapIndexed { index, row ->
            val id = row.getString("menuItemId")
            fun option(value: JSONObject, type: String): OptionItem {
                val name = value.getString("name")
                return OptionItem("$id:$type:$name", name, value.getLong("surcharge"))
            }
            CartItem(cartItemId = "${data.getString("id")}-$index", menuItemId = id,
                menuItemName = row.getString("menuItemName"), basePrice = row.getLong("basePrice"),
                selectedSize = option(row.getJSONObject("size"), "sizes"),
                selectedToppings = row.getJSONArray("toppings").objects().map { option(it, "toppings") },
                note = row.optString("note"), quantity = row.getInt("quantity"))
        }
        return Order(id = data.getString("id"), items = items,
            deliveryAddress = DeliveryAddress(address = data.optString("address"),
                recipientName = data.optString("customerName"), recipientPhone = data.optString("customerPhone")),
            subtotal = data.optLong("subtotal"), shippingFee = data.optLong("shippingFee"),
            deliveryNote = data.optString("note"),
            voucherCode = data.optString("voucherCode").takeIf { it.isNotBlank() },
            discountAmount = data.optLong("discountAmount"), totalAmount = total,
            paymentMethod = payment, isPaid = paid, codAmount = if (payment == PaymentMethod.COD) total else 0,
            paymentStatus = if (paid) PaymentStatus.PAID else PaymentStatus.UNPAID,
            createdAt = data.optLong("createdAt"))
    }

    private fun applyRemoteStatus(order: Order, data: JSONObject): Order {
        val raw = data.optString("status")
        val providerStatus = data.optString("providerStatus")
        val status = if (providerStatus in listOf("CANCELED", "CANCELLED", "REJECTED", "EXPIRED")) OrderStatus.CANCELLED
            else if (raw == "PENDING") OrderStatus.PLACED
            else OrderStatus.entries.find { it.name == raw } ?: order.status
        val driver = data.optJSONObject("driver")
        return order.copy(
            status = status,
            rating = data.optInt("rating").takeIf { it in 1..5 },
            reviewComment = data.optString("reviewComment").takeIf { it.isNotBlank() },
            updatedAt = data.optLong("updatedAt", order.updatedAt),
            rejectionReason = data.optString("reason").takeIf { it.isNotBlank() } ?: order.rejectionReason,
            driverInfo = driver?.let { DriverInfo(it.optString("name"), it.optString("phone"), it.optString("plate")) }
                ?: order.driverInfo,
            isPaid = order.isPaid || status == OrderStatus.DELIVERED,
            paymentStatus = when {
                data.optString("refundStatus") == "REFUNDED" -> PaymentStatus.REFUNDED
                status == OrderStatus.DELIVERED -> PaymentStatus.PAID
                else -> order.paymentStatus
            }
        )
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
        if (rating !in 1..5) return false
        if (orderId in remoteOrders) {
            val updated = storeApi.review(orderId, deviceKey, rating, comment)
            ordersState.update { list -> list.map { if (it.id == orderId) applyRemoteStatus(it, updated) else it } }
            return true
        }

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