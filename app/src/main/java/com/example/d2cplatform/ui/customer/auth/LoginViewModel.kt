package com.example.d2cplatform.ui.customer.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.d2cplatform.data.model.DeliveryAddress
import com.example.d2cplatform.data.repository.UserSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val email: String = "tan.customer@gmail.com",
    val pass: String = "123456",
    val customerName: String = "Nguyễn Văn Tân",
    val phone: String = "0912345678",
    val address: String = "123 Nguyễn Huệ, Quận 1, TP.HCM",
    val walletBalance: Long = 500000L,
    val isLoggedIn: Boolean = false,
    val isRegisterMode: Boolean = false,
    val errorMessage: String? = null
)

class LoginViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    init {
        // Lắng nghe realtime sự thay đổi của Ví điện tử từ UserSession
        viewModelScope.launch {
            UserSession.walletBalance.collect { balance ->
                _uiState.update { it.copy(walletBalance = balance) }
            }
        }
    }

    fun updateEmail(email: String) {
        _uiState.update { it.copy(email = email) }
    }

    fun updatePass(pass: String) {
        _uiState.update { it.copy(pass = pass) }
    }

    fun updateName(name: String) {
        _uiState.update { it.copy(customerName = name) }
    }

    fun updatePhone(phone: String) {
        _uiState.update { it.copy(phone = phone) }
    }

    fun updateAddress(address: String) {
        _uiState.update { it.copy(address = address) }
    }

    fun toggleMode() {
        _uiState.update { it.copy(isRegisterMode = !it.isRegisterMode, errorMessage = null) }
    }

    fun login() {
        if (_uiState.value.email.isEmpty() || _uiState.value.pass.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Vui lòng nhập đầy đủ Email và Mật khẩu!") }
            return
        }
        _uiState.update { it.copy(isLoggedIn = true, errorMessage = null) }
    }

    fun quickGuestLogin() {
        _uiState.update {
            it.copy(
                email = "tan.guest@gmail.com",
                customerName = "Nguyễn Văn Tân (Khách hàng)",
                phone = "0912345678",
                address = "123 Nguyễn Huệ, Quận 1, TP.HCM",
                isLoggedIn = true,
                errorMessage = null
            )
        }
    }

    fun logout() {
        _uiState.update { it.copy(isLoggedIn = false) }
    }

    fun getDeliveryAddress(): DeliveryAddress {
        val state = _uiState.value
        return DeliveryAddress(
            address = state.address,
            recipientName = state.customerName,
            recipientPhone = state.phone
        )
    }
}