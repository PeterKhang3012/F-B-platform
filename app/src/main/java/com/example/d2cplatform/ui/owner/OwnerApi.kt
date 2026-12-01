package com.example.d2cplatform.ui.owner

import com.example.d2cplatform.data.model.OrderStatus
import com.example.d2cplatform.data.repository.OrderRepository
import com.example.d2cplatform.data.remote.ApiError
import com.example.d2cplatform.data.remote.JsonApi
import org.json.JSONArray
import org.json.JSONObject

internal typealias OwnerApi = JsonApi
internal typealias OwnerApiError = ApiError

internal class MockOwnerApi : OwnerApi(JsonApi.DEFAULT_URL) {
    private var isBusy = false
    private var isOpen = true

    override fun request(path: String, body: JSONObject?, method: String): JSONObject {
        if (path == "/owner/login") return JSONObject().put("token", "mock_token")

        if (path.split('/').getOrNull(2) in listOf("groups", "items", "vouchers")) {
            throw OwnerApiError(503, "Kết nối máy chủ để quản lý thực đơn và voucher")
        }

        val orderRepo = OrderRepository.instance

        if (path == "/owner/dashboard") {
            val ordersFromRepo = orderRepo.getAllOrdersSnapshot().map { order ->
                JSONObject().apply {
                    put("id", order.id)
                    put("status", order.status.name)
                    put("total", order.totalAmount)
                    put("payment", order.paymentMethod.displayName)
                    put("address", order.deliveryAddress.address)
                    put("note", "")
                    put("late", false)
                    put("rating", order.rating)
                    put("reviewComment", order.reviewComment ?: "")
                    put("customerName", order.deliveryAddress.recipientName)
                    put("customerPhone", order.deliveryAddress.recipientPhone)
                    put("lines", JSONArray().apply {
                        order.items.forEach { item ->
                            put(JSONObject().apply {
                                put("quantity", item.quantity)
                                put("name", item.menuItemName)
                                put("size", item.selectedSize?.name ?: "Tô thường")
                                put("toppings", JSONArray().apply {
                                    item.selectedToppings.forEach { put(it.name) }
                                })
                                put("note", item.note)
                            })
                        }
                    })
                    order.driverInfo?.let { drv ->
                        put("driver", JSONObject().apply {
                            put("name", drv.name)
                            put("phone", drv.phone)
                            put("plate", drv.licensePlate)
                        })
                    }
                }
            }

            return JSONObject().apply {
                put("demo", true)
                put("shop", JSONObject().apply {
                    put("name", "Bún Riêu & Chả Cá Cô Ba")
                    put("phone", "0912345678")
                    put("address", "123 Nguyễn Huệ, Q.1, TP.HCM")
                    put("status", if (!isOpen) "CLOSED" else if (isBusy) "BUSY" else "OPEN")
                })
                put("orders", JSONArray(ordersFromRepo))
                put("categories", JSONArray())
                put("vouchers", JSONArray())
            }
        }

        val parts = path.split("/")
        var orderId = ""
        for (i in 0 until parts.size) {
            if (parts[i] == "orders" && i + 1 < parts.size) {
                orderId = parts[i + 1]
                break
            }
        }

        if (path.contains("accept")) {
            orderRepo.updateOrderStatus(orderId, OrderStatus.CONFIRMED)
        } else if (path.contains("pack")) {
            orderRepo.updateOrderStatus(orderId, OrderStatus.PACKED)
        } else if (path.contains("dispatch")) {
            orderRepo.updateOrderStatus(orderId, OrderStatus.FINDING_DRIVER)
        } else if (path.contains("reject")) {
            val reason = body?.optString("reason") ?: "Hết nguyên liệu"

            // FIX LỖI "LÝ DO HOÀN TIỀN": Tự thêm dòng chữ xác nhận đã hoàn tiền vào ví nếu đơn đã thanh toán online
            val currentOrder = orderRepo.getAllOrdersSnapshot().find { it.id == orderId }
            val finalReason = if (currentOrder?.isPaid == true) {
                "$reason - Đã tự động hoàn tiền ${currentOrder.totalAmount}đ vào ví"
            } else reason

            orderRepo.updateOrderStatus(orderId, OrderStatus.REJECTED, finalReason)
        } else if (path.contains("demo-next")) {
            val current = orderRepo.getAllOrdersSnapshot().find { it.id == orderId }
            if (current != null) {
                val nextStatus = when (current.status) {
                    OrderStatus.PLACED, OrderStatus.CONFIRMED -> OrderStatus.PACKED
                    OrderStatus.PACKED, OrderStatus.FINDING_DRIVER -> OrderStatus.DRIVER_ARRIVED
                    OrderStatus.DRIVER_ARRIVED -> OrderStatus.PICKED_UP
                    OrderStatus.PICKED_UP -> OrderStatus.DELIVERING
                    OrderStatus.DELIVERING -> OrderStatus.DELIVERED
                    else -> current.status
                }
                orderRepo.updateOrderStatus(orderId, nextStatus)
            }
        } else if (path.contains("mode")) {
            val mode = body?.optString("mode")
            if (mode == "BUSY") {
                isBusy = true
                orderRepo.setStoreStatus(isOpen = true, isBusy = true, busyMsg = "Quán đang bận 15 phút!")
            }
            if (mode == "OPEN") {
                isBusy = false
                isOpen = true
                orderRepo.setStoreStatus(isOpen = true, isBusy = false)
            }
            if (mode == "CLOSED") {
                isOpen = false
                orderRepo.setStoreStatus(isOpen = false, isBusy = false)
            }
        }
        return JSONObject().put("success", true)
    }
}
