package com.example.d2cplatform.ui.customer.menu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.d2cplatform.data.model.CartItem
import com.example.d2cplatform.data.model.MenuItem
import com.example.d2cplatform.data.model.OptionItem
import com.example.d2cplatform.data.model.StoreStatus
import com.example.d2cplatform.data.repository.CartRepository
import com.example.d2cplatform.data.repository.MenuRepository
import com.example.d2cplatform.data.repository.OrderRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MenuViewModel(
    private val menuRepository: MenuRepository,
    private val cartRepository: CartRepository,
    private val orderRepository: OrderRepository
) : ViewModel() {

    val storeStatus: StateFlow<StoreStatus> = orderRepository.getStoreStatus().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = StoreStatus()
    )

    val menuItems: StateFlow<List<MenuItem>> = menuRepository.getMenu().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val categories: List<String> = menuRepository.getCategories()

    val cartItems: StateFlow<List<CartItem>> = cartRepository.cartItems.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val cartTotalCount: StateFlow<Int> = cartRepository.cartItems.combine(cartRepository.cartItems) { items, _ ->
        items.sumOf { it.quantity }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    val cartTotalPrice: StateFlow<Double> = cartRepository.cartItems.combine(cartRepository.cartItems) { items, _ ->
        items.sumOf { it.totalPrice }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0.0
    )

    fun addToCart(
        menuItem: MenuItem,
        selectedSize: OptionItem?,
        selectedToppings: List<OptionItem>,
        note: String,
        quantity: Int
    ) {
        viewModelScope.launch {
            cartRepository.addToCart(
                menuItem = menuItem,
                selectedSize = selectedSize,
                selectedToppings = selectedToppings,
                note = note,
                quantity = quantity
            )
        }
    }
}