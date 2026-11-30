package com.example.d2cplatform.ui.customer.checkout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.d2cplatform.data.model.*
import com.example.d2cplatform.data.repository.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class CheckoutUiState(
    val address: DeliveryAddress = DeliveryAddress(),
    val shippingFee: Long = 20000L,
    val distanceKm: Double = 3.5,
    val isCalculatingShipping: Boolean = false,
    val voucherCode: String = "",
    val appliedVoucher: Voucher? = null,
    val discountAmount: Long = 0L,
    val voucherErrorMessage: String? = null,
    val paymentMethod: PaymentMethod = PaymentMethod.COD,
    val isPlacingOrder: Boolean = false,
    val orderPlacedSuccess: Order? = null,
    val errorMessage: String? = null
)

class CheckoutViewModel(
    private val cartRepository: CartRepository,
    private val shippingRepository: ShippingRepository,
    private val voucherRepository: VoucherRepository,
    private val orderRepository: OrderRepository
) : ViewModel() {

    val cartItems: StateFlow<List<CartItem>> = cartRepository.cartItems.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val subtotal: StateFlow<Long> = cartItems.map { list ->
        list.sumOf { it.totalPrice }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0L
    )

    private val _uiState = MutableStateFlow(CheckoutUiState())
    val uiState: StateFlow<CheckoutUiState> = _uiState.asStateFlow()

    val availableVouchers: List<Voucher> = voucherRepository.getAvailableVouchers()

    init {
        calculateShippingQuote(_uiState.value.address.address)
    }

    fun updateAddress(newAddress: String) {
        val updated = _uiState.value.address.copy(address = newAddress)
        _uiState.update { it.copy(address = updated) }
        calculateShippingQuote(newAddress)
    }

    fun calculateShippingQuote(address: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isCalculatingShipping = true) }
            val (fee, distance) = shippingRepository.calculateShippingFee(address)
            _uiState.update {
                it.copy(
                    shippingFee = fee,
                    distanceKm = distance,
                    isCalculatingShipping = false
                )
            }
            revalidateVoucherIfApplied()
        }
    }

    fun applyVoucher(code: String) {
        val currentSubtotal = subtotal.value
        when (val result = voucherRepository.validateVoucher(code, currentSubtotal)) {
            is VoucherValidationResult.Success -> {
                _uiState.update {
                    it.copy(
                        voucherCode = code,
                        appliedVoucher = result.voucher,
                        discountAmount = result.discountAmount,
                        voucherErrorMessage = null
                    )
                }
            }
            is VoucherValidationResult.Error -> {
                _uiState.update {
                    it.copy(
                        voucherErrorMessage = result.reason
                    )
                }
            }
        }
    }

    fun removeVoucher() {
        _uiState.update {
            it.copy(
                voucherCode = "",
                appliedVoucher = null,
                discountAmount = 0L,
                voucherErrorMessage = null
            )
        }
    }

    private fun revalidateVoucherIfApplied() {
        val currentCode = _uiState.value.voucherCode
        if (currentCode.isNotEmpty()) {
            applyVoucher(currentCode)
        }
    }

    fun setPaymentMethod(method: PaymentMethod) {
        _uiState.update { it.copy(paymentMethod = method) }
    }

    fun placeOrder() {
        viewModelScope.launch {
            val items = cartItems.value
            if (items.isEmpty()) return@launch

            _uiState.update { it.copy(isPlacingOrder = true, errorMessage = null) }

            val currentSubtotal = subtotal.value
            val currentShippingFee = _uiState.value.shippingFee
            val currentDiscount = _uiState.value.discountAmount

            val total = (currentSubtotal - currentDiscount).coerceAtLeast(0L) + currentShippingFee

            // LOGIC KIỂM TRA & TRỪ TIỀN ATOMIC (CHỐNG RACE CONDITION)
            if (_uiState.value.paymentMethod == PaymentMethod.ONLINE_SANDBOX) {
                // Sử dụng hàm deduct để vừa kiểm tra vừa trừ tiền cùng 1 lúc cho an toàn tuyệt đối
                val isDeducted = UserSession.deduct(total)
                if (!isDeducted) {
                    _uiState.update {
                        it.copy(
                            isPlacingOrder = false,
                            errorMessage = "Số dư ví không đủ (${UserSession.walletBalance.value}đ). Vui lòng nạp thêm hoặc chọn COD!"
                        )
                    }
                    return@launch
                }
            }

            val codAmount = if (_uiState.value.paymentMethod == PaymentMethod.COD) total else 0L

            val orderToPlace = Order(
                items = items,
                deliveryAddress = _uiState.value.address,
                subtotal = currentSubtotal,
                shippingFee = currentShippingFee,
                voucherCode = _uiState.value.voucherCode.ifEmpty { null },
                discountAmount = currentDiscount,
                totalAmount = total,
                codAmount = codAmount,
                paymentMethod = _uiState.value.paymentMethod,
                isPaid = (_uiState.value.paymentMethod == PaymentMethod.ONLINE_SANDBOX),
                status = OrderStatus.PLACED
            )

            val result = orderRepository.placeOrder(orderToPlace)
            result.fold(
                onSuccess = { placedOrder ->
                    cartRepository.clearCart()
                    _uiState.update { it.copy(isPlacingOrder = false, orderPlacedSuccess = placedOrder) }
                },
                onFailure = { error ->
                    // LOGIC HOÀN TIỀN KHI LỖI: Nếu quán đang Đóng cửa/Bận -> Đặt lỗi -> Hoàn lại ngay tiền vào ví!
                    if (_uiState.value.paymentMethod == PaymentMethod.ONLINE_SANDBOX) {
                        UserSession.refund(total)
                    }
                    _uiState.update { it.copy(isPlacingOrder = false, errorMessage = error.message) }
                }
            )
        }
    }

    fun clearErrorMessage() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}