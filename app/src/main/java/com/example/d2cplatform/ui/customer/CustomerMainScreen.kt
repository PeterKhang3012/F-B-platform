package com.example.d2cplatform.ui.customer

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.d2cplatform.data.local.AppDatabase
import com.example.d2cplatform.data.model.DeliveryAddress
import com.example.d2cplatform.data.repository.*
import com.example.d2cplatform.ui.customer.auth.LoginScreen
import com.example.d2cplatform.ui.customer.auth.LoginViewModel
import com.example.d2cplatform.ui.customer.cart.CartScreen
import com.example.d2cplatform.ui.customer.cart.CartViewModel
import com.example.d2cplatform.ui.customer.checkout.CheckoutScreen
import com.example.d2cplatform.ui.customer.checkout.CheckoutViewModel
import com.example.d2cplatform.ui.customer.history.OrderHistoryScreen
import com.example.d2cplatform.ui.customer.history.OrderHistoryViewModel
import com.example.d2cplatform.ui.customer.menu.MenuScreen
import com.example.d2cplatform.ui.customer.menu.MenuViewModel
import com.example.d2cplatform.ui.customer.profile.ProfileScreen
import com.example.d2cplatform.ui.customer.tracking.OrderTrackingScreen
import com.example.d2cplatform.ui.customer.tracking.OrderTrackingViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

sealed class CustomerScreen(val route: String, val title: String) {
    object Login : CustomerScreen("customer_login", "Đăng nhập")
    object Menu : CustomerScreen("customer_menu", "Thực đơn")
    object Cart : CustomerScreen("customer_cart", "Giỏ hàng")
    object Checkout : CustomerScreen("customer_checkout", "Thanh toán")
    object Tracking : CustomerScreen("customer_tracking/{orderId}", "Theo dõi") {
        fun createRoute(orderId: String) = "customer_tracking/$orderId"
    }
    object History : CustomerScreen("customer_history", "Lịch sử đơn")
    object Profile : CustomerScreen("customer_profile", "Tài khoản")
}

@Composable
fun CustomerMainScreen(
    onSwitchRole: () -> Unit = {},
    navController: NavHostController = rememberNavController()
) {
    val context = LocalContext.current.applicationContext

    // Use singletons for Database and OrderRepository
    val db = remember { AppDatabase.getDatabase(context) }
    val cartRepository = remember { CartRepository(db.cartDao()) }
    val menuRepository = remember { MenuRepository() }
    val shippingRepository = remember { ShippingRepository(context) }
    val voucherRepository = remember { VoucherRepository() }
    val orderRepository = remember { OrderRepository.instance }

    // Initialize ViewModels
    val loginViewModel = remember { LoginViewModel() }
    val authState by loginViewModel.uiState.collectAsState()
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val messages = remember { SnackbarHostState() }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    // Đặt sẵn địa chỉ mặc định cho checkout
    val checkoutViewModel = remember { CheckoutViewModel(cartRepository, shippingRepository, voucherRepository, orderRepository, menuRepository) }

    LaunchedEffect(Unit) {
        val defaultAddress = DeliveryAddress(
            address = "123 Nguyễn Huệ, Quận 1, TP.HCM",
            recipientName = "Nguyễn Văn Tân",
            recipientPhone = "0912345678"
        )
        checkoutViewModel.updateAddress(defaultAddress.address)
        checkoutViewModel.updateRecipient(defaultAddress.recipientName, defaultAddress.recipientPhone)
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                orderRepository.syncStore().forEach { message ->
                    launch { messages.showSnackbar(message) }
                }
                delay(3000)
            }
        }
    }

    val menuViewModel = remember { MenuViewModel(menuRepository, cartRepository, orderRepository) }
    val cartViewModel = remember { CartViewModel(cartRepository, menuRepository) }
    val historyViewModel = remember { OrderHistoryViewModel(orderRepository, cartRepository, menuRepository) }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val bottomNavItems = listOf(
        CustomerScreen.Menu to Icons.Default.RestaurantMenu,
        CustomerScreen.History to Icons.Default.History,
        CustomerScreen.Profile to Icons.Default.Person
    )

    val showBottomBar = currentRoute in listOf(CustomerScreen.Menu.route, CustomerScreen.History.route, CustomerScreen.Profile.route)

    Scaffold(
        snackbarHost = { SnackbarHost(messages) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomNavItems.forEach { (screen, icon) ->
                        NavigationBarItem(
                            selected = (currentRoute == screen.route),
                            onClick = {
                                navController.navigate(screen.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(icon, contentDescription = screen.title) },
                            label = { Text(screen.title) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = CustomerScreen.Menu.route, // BỎ QUA LOGIN BÊN TRONG, VÀO THẲNG MENU LUÔN!
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(CustomerScreen.Menu.route) {
                MenuScreen(
                    viewModel = menuViewModel,
                    userWalletBalance = authState.walletBalance,
                    onNavigateToCart = { navController.navigate(CustomerScreen.Cart.route) },
                    onSwitchRole = onSwitchRole
                )
            }

            composable(CustomerScreen.Cart.route) {
                CartScreen(
                    viewModel = cartViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToMenu = {
                        navController.navigate(CustomerScreen.Menu.route) {
                            popUpTo(navController.graph.findStartDestination().id) { inclusive = true }
                        }
                    },
                    onNavigateToCheckout = { navController.navigate(CustomerScreen.Checkout.route) }
                )
            }

            composable(CustomerScreen.Checkout.route) {
                CheckoutScreen(
                    viewModel = checkoutViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onOrderPlaced = { orderId ->
                        // Việc trừ tiền ví đã được xử lý an toàn bên trong CheckoutViewModel.placeOrder()
                        navController.navigate(CustomerScreen.Tracking.createRoute(orderId)) {
                            popUpTo(CustomerScreen.Menu.route)
                        }
                    }
                )
            }

            composable(
                route = CustomerScreen.Tracking.route,
                arguments = listOf(navArgument("orderId") { type = NavType.StringType })
            ) { backStackEntry ->
                val orderId = backStackEntry.arguments?.getString("orderId") ?: ""
                val trackingViewModel = remember(orderId) { OrderTrackingViewModel(orderId, orderRepository) }

                OrderTrackingScreen(
                    viewModel = trackingViewModel,
                    onNavigateBack = { navController.navigate(CustomerScreen.Menu.route) }
                )
            }

            composable(CustomerScreen.History.route) {
                OrderHistoryScreen(
                    viewModel = historyViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToCart = { navController.navigate(CustomerScreen.Cart.route) },
                    onNavigateToTracking = { orderId ->
                        navController.navigate(CustomerScreen.Tracking.createRoute(orderId))
                    }
                )
            }

            composable(CustomerScreen.Profile.route) {
                ProfileScreen(
                    authState = authState,
                    onLogout = {
                        loginViewModel.logout()
                        // Khi đăng xuất, quay lại màn hình Login chung của MainActivity bằng cách finish activity
                        // Hoặc gọi callback onSwitchRole
                        onSwitchRole()
                    }
                )
            }
        }
    }
}