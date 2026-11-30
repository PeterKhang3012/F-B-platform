package com.example.d2cplatform.ui.customer.checkout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.d2cplatform.data.model.*
import com.example.d2cplatform.data.repository.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class CheckoutUiState(
    val address: DeliveryAddress = DeliveryAddress(),
    val shippingFee: Double = 20000.0,
    val distanceKm: Double = 3.5,
    val isCalculatingShipping: Boolean = false,
    val voucherCode: String = "",
    val appliedVoucher: Voucher? = null,
    val discountAmount: Double = 0.0,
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

    val subtotal: StateFlow<Double> = cartItems.map { list ->
        list.sumOf { it.totalPrice }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0.0
    )

    private val _uiState = MutableStateFlow(CheckoutUiState())
    val uiState: StateFlow<CheckoutUiState> = _uiState.asStateFlow()

    val availableVouchers: List<Voucher> = voucherRepository.getAvailableVouchers()

    init {
        // Calculate initial shipping fee for default address
        calculateShippingQuote(_uiState.value.address.address)
    }

    fun updateAddress(newAddress: String) {
        val updated = _uiState.value.address.copy(address = newAddress)
        _uiState.update { it.copy(address = updated) }
        calculateShippingQuote(newAddress)
    }

    // Requirement 2.3: Call AhaMove/Lalamove shipping quote API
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

    // Requirement 2.4: Áp Voucher & Kiểm tra mã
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
                discountAmount = 0.0,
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

    // Requirement 2.5: Đặt hàng & kiểm tra xem quán có mở hay không
    fun placeOrder() {
        viewModelScope.launch {
            val items = cartItems.value
            if (items.isEmpty()) return@launch

            _uiState.update { it.copy(isPlacingOrder = true, errorMessage = null) }

            val currentSubtotal = subtotal.value
            val currentShippingFee = _uiState.value.shippingFee
            val currentDiscount = _uiState.value.discountAmount

            // Formula: (Món + Topping) - Voucher + Phí giao hàng
            val total = (currentSubtotal - currentDiscount).coerceAtLeast(0.0) + currentShippingFee

            val orderToPlace = Order(
                items = items,
                deliveryAddress = _uiState.value.address,
                subtotal = currentSubtotal,
                shippingFee = currentShippingFee,
                voucherCode = _uiState.value.voucherCode.ifEmpty { null },
                discountAmount = currentDiscount,
                totalAmount = total,
                paymentMethod = _uiState.value.paymentMethod,
                isPaid = (_uiState.value.paymentMethod == PaymentMethod.ONLINE_SANDBOX)
            )

            val result = orderRepository.placeOrder(orderToPlace)
            result.fold(
                onSuccess = { placedOrder ->
                    cartRepository.clearCart()
                    _uiState.update { it.copy(isPlacingOrder = false, orderPlacedSuccess = placedOrder) }
                },
                onFailure = { error ->
                    _uiState.update { it.copy(isPlacingOrder = false, errorMessage = error.message) }
                }
            )
        }
    }

    fun clearErrorMessage() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}