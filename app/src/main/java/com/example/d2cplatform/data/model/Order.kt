package com.example.d2cplatform.data.model

// Quy tắc nghiệp vụ & logic:
// Tiền là số nguyên VND (Long).
// Tổng tiền = (tiền món + tiền món thêm) - giảm giá + phí ship.
// Tiền thu hộ khi gọi shipper = tổng đơn nếu COD, = 0 nếu đã thanh toán online.
// paymentStatus riêng: UNPAID, PAID, REFUNDED.
data class Order(
    val id: String = "",
    val customerId: String = "cust_123",
    val items: List<CartItem> = emptyList(),
    val deliveryAddress: DeliveryAddress = DeliveryAddress(),
    val baseItemSubtotal: Long = 0L, // Tiền món
    val extraItemSubtotal: Long = 0L, // Tiền món thêm (Topping)
    val subtotal: Long = 0L, // Tiền món + Tiền món thêm
    val shippingFee: Long = 0L,
    val shippingQuoteId: String? = null,
    val deliveryNote: String = "",
    val voucherCode: String? = null,
    val discountAmount: Long = 0L,
    val totalAmount: Long = 0L,
    val codAmount: Long = 0L, // Tiền thu hộ (= totalAmount nếu COD, = 0L nếu online)
    val paymentMethod: PaymentMethod = PaymentMethod.COD,
    val paymentStatus: PaymentStatus = PaymentStatus.UNPAID,
    val isPaid: Boolean = false,
    val status: OrderStatus = OrderStatus.PLACED,
    val rejectionReason: String? = null,
    val refundStatus: String? = null,
    val demoRefundAmount: Long? = null,
    val driverInfo: DriverInfo? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val rating: Int? = null,
    val reviewComment: String? = null
)