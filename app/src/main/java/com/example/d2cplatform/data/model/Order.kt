package com.example.d2cplatform.data.model

data class Order(
    val id: String = "",
    val items: List<CartItem> = emptyList(),
    val deliveryAddress: DeliveryAddress = DeliveryAddress(),
    val subtotal: Double = 0.0,
    val shippingFee: Double = 0.0,
    val voucherCode: String? = null,
    val discountAmount: Double = 0.0,
    val totalAmount: Double = 0.0,
    val paymentMethod: PaymentMethod = PaymentMethod.COD,
    val isPaid: Boolean = false,
    val status: OrderStatus = OrderStatus.PENDING,
    val rejectionReason: String? = null,
    val driverInfo: DriverInfo? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val rating: Int? = null,
    val reviewComment: String? = null
)