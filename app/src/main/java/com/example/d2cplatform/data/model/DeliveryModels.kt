package com.example.d2cplatform.data.model

data class DriverInfo(
    val name: String = "Nguyễn Văn Tài",
    val phone: String = "0909123456",
    val licensePlate: String = "59-P1 123.45"
)

data class DeliveryAddress(
    val address: String = "123 Nguyễn Huệ, Quận 1, TP.HCM",
    val recipientName: String = "Nguyễn Văn Tân",
    val recipientPhone: String = "0912345678",
    val latitude: Double = 10.7769,
    val longitude: Double = 106.7009
)

data class StoreStatus(
    val isOpen: Boolean = true,
    val isBusy: Boolean = false,
    val busyUntilMessage: String = ""
)