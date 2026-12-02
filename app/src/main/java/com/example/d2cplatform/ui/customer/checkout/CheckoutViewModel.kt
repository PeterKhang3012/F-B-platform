package com.example.d2cplatform.ui.customer.checkout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.d2cplatform.data.model.*
import com.example.d2cplatform.data.repository.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class CheckoutUiState(
    val address: DeliveryAddress = DeliveryAddress(),
    val shippingFee: Long = 20000L,
    val distanceKm: Double = 3.5,
    val isCalculatingShipping: Boolean = false,
    val usesLalamove: Boolean = false,
    val quoteId: String? = null,
    val shippingError: String? = null,
    val coordinates: String = "",
    val deliveryNote: String = "",
    val voucherCode: String = "",
    val appliedVoucher: Voucher? = null,
    val discountAmount: Long = 0L,
    val isValidatingVoucher: Boolean = false,
    val usesStoreVoucher: Boolean = false,
    val voucherErrorMessage: String? = null,
    val paymentMethod: PaymentMethod = PaymentMethod.COD,
    val isPlacingOrder: Boolean = false,
    val orderPlacedSuccess: Order? = null,
    val orderPlacedOnServer: Boolean = false,
    val cartIssues: Map<String, List<String>> = emptyMap(),
    val errorMessage: String? = null
)

class CheckoutViewModel(
    private val cartRepository: CartRepository,
    private val shippingRepository: ShippingRepository,
    private val voucherRepository: VoucherRepository,
    private val orderRepository: OrderRepository,
    private val menuRepository: MenuRepository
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

    private var quoteJob: Job? = null

    fun updateAddress(newAddress: String) {
        val updated = _uiState.value.address.copy(address = newAddress)
        _uiState.update { it.copy(address = updated, coordinates = "") }
        refreshShippingQuote()
    }

    fun updateCoordinates(value: String) {
        _uiState.update { it.copy(coordinates = value) }
        refreshShippingQuote()
    }

    fun updateDeliveryNote(value: String) {
        _uiState.update { it.copy(deliveryNote = value) }
    }

    fun updateRecipient(name: String, phone: String) {
        _uiState.update { it.copy(address = it.address.copy(recipientName = name, recipientPhone = phone)) }
    }

    fun refreshShippingQuote() {
        quoteJob?.cancel()
        val checkout = _uiState.value
        _uiState.update { it.copy(isCalculatingShipping = true, quoteId = null, shippingError = null) }
        quoteJob = viewModelScope.launch {
            delay(450)
            try {
                val useLalamove = shippingRepository.usesLalamove() ?: checkout.usesLalamove
                _uiState.update { it.copy(usesLalamove = useLalamove,
                    paymentMethod = if (useLalamove) PaymentMethod.ONLINE_SANDBOX else it.paymentMethod) }
                val quote = shippingRepository.quote(checkout.address.address, checkout.coordinates, useLalamove)
                _uiState.update { it.copy(shippingFee = quote.fee, distanceKm = quote.distanceKm, quoteId = quote.quoteId) }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _uiState.update { it.copy(shippingError = error.message ?: "Không lấy được báo giá giao hàng") }
            } finally {
                if (isActive) {
                    _uiState.update { it.copy(isCalculatingShipping = false) }
                }
            }
        }
    }

    fun applyVoucher(code: String) {
        if (_uiState.value.isPlacingOrder || _uiState.value.isValidatingVoucher) return
        _uiState.update { it.copy(isValidatingVoucher = true, voucherErrorMessage = null) }
        viewModelScope.launch {
            try {
                val connected = menuRepository.refresh()
                val currentSubtotal = subtotal.value
                val result = if (connected) voucherRepository.validateStoreVoucher(code, currentSubtotal)
                    else voucherRepository.validateVoucher(code, currentSubtotal)
                _uiState.update {
                    when (result) {
                        is VoucherValidationResult.Success -> it.copy(
                            voucherCode = result.voucher.code,
                            appliedVoucher = result.voucher,
                            discountAmount = result.discountAmount,
                            usesStoreVoucher = connected
                        )
                        is VoucherValidationResult.Error -> it.copy(voucherErrorMessage = result.reason)
                    }
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _uiState.update { it.copy(voucherErrorMessage = error.message ?: "Không kiểm tra được voucher") }
            } finally {
                _uiState.update { it.copy(isValidatingVoucher = false) }
            }
        }
    }

    fun removeVoucher() {
        if (_uiState.value.isPlacingOrder) return
        _uiState.update {
            it.copy(voucherCode = "", appliedVoucher = null, discountAmount = 0L,
                usesStoreVoucher = false, voucherErrorMessage = null)
        }
    }

    fun setPaymentMethod(method: PaymentMethod) {
        if (!_uiState.value.usesLalamove || method != PaymentMethod.COD) _uiState.update { it.copy(paymentMethod = method) }
    }

    fun placeOrder() {
        val checkout = _uiState.value
        val items = cartItems.value
        if (items.isEmpty() || checkout.isPlacingOrder || checkout.isValidatingVoucher ||
            checkout.isCalculatingShipping || checkout.shippingError != null ||
            (checkout.usesLalamove && checkout.quoteId == null)) return
        _uiState.update { it.copy(isPlacingOrder = true, errorMessage = null, orderPlacedSuccess = null, cartIssues = emptyMap()) }

        viewModelScope.launch {
            val currentSubtotal = items.sumOf { it.totalPrice }
            val total = (currentSubtotal - checkout.discountAmount).coerceAtLeast(0L) + checkout.shippingFee
            val paidOnline = checkout.paymentMethod == PaymentMethod.ONLINE_SANDBOX
            var refundWallet = false
            try {
                val connected = menuRepository.refresh()
                val issues = menuRepository.cartIssues(items)
                if (issues.isNotEmpty()) {
                    _uiState.update { it.copy(cartIssues = issues) }
                    return@launch
                }
                if (checkout.appliedVoucher != null) {
                    require(connected == checkout.usesStoreVoucher) {
                        "Kết nối thực đơn đã thay đổi. Vui lòng áp dụng lại voucher."
                    }
                    if (!connected) {
                        val result = voucherRepository.validateVoucher(checkout.voucherCode, currentSubtotal)
                        require(result is VoucherValidationResult.Success && result.discountAmount == checkout.discountAmount) {
                            "Mức giảm đã thay đổi. Vui lòng áp dụng lại voucher."
                        }
                    }
                }
                if (paidOnline && !connected) {
                    check(UserSession.deduct(total)) {
                        "Số dư ví không đủ (${UserSession.walletBalance.value}đ). Vui lòng nạp thêm hoặc chọn COD!"
                    }
                    refundWallet = true
                }

                val order = Order(
                    items = items,
                    deliveryAddress = checkout.address,
                    subtotal = currentSubtotal,
                    shippingFee = checkout.shippingFee,
                    shippingQuoteId = checkout.quoteId,
                    deliveryNote = checkout.deliveryNote,
                    voucherCode = checkout.voucherCode.ifEmpty { null },
                    discountAmount = checkout.discountAmount,
                    totalAmount = total,
                    codAmount = if (paidOnline) 0L else total,
                    paymentMethod = checkout.paymentMethod,
                    isPaid = paidOnline,
                    paymentStatus = if (paidOnline) PaymentStatus.PAID else PaymentStatus.UNPAID,
                    status = OrderStatus.PLACED
                )
                val placedOrder = orderRepository.placeOrder(order, connected).getOrThrow()
                refundWallet = false
                cartRepository.clearCart()
                _uiState.update {
                    it.copy(orderPlacedSuccess = placedOrder, orderPlacedOnServer = connected,
                        voucherCode = "", appliedVoucher = null,
                        discountAmount = 0L, usesStoreVoucher = false, deliveryNote = "")
                }
            } catch (error: Exception) {
                if (refundWallet) UserSession.refund(total)
                if (error is CancellationException) throw error
                _uiState.update { it.copy(errorMessage = error.message ?: "Không đặt được đơn hàng") }
            } finally {
                _uiState.update { it.copy(isPlacingOrder = false) }
            }
        }
    }

    fun clearPlacedOrder() {
        _uiState.update { it.copy(orderPlacedSuccess = null) }
    }

    fun clearCartIssues() {
        _uiState.update { it.copy(cartIssues = emptyMap()) }
    }

    fun clearErrorMessage() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}