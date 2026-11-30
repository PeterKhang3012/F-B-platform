package com.example.d2cplatform.ui.customer.checkout

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.d2cplatform.data.model.PaymentMethod
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheckoutScreen(
    viewModel: CheckoutViewModel,
    onNavigateBack: () -> Unit,
    onOrderPlaced: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val subtotal by viewModel.subtotal.collectAsState()
    val cartItems by viewModel.cartItems.collectAsState()

    var inputVoucherCode by remember { mutableStateOf("") }
    var inputAddressText by remember { mutableStateOf(uiState.address.address) }

    val currencyFormat = remember { NumberFormat.getCurrencyInstance(Locale("vi", "VN")) }

    val finalTotal = (subtotal - uiState.discountAmount).coerceAtLeast(0.0) + uiState.shippingFee

    // Navigate to tracking screen once order is placed successfully
    LaunchedEffect(uiState.orderPlacedSuccess) {
        uiState.orderPlacedSuccess?.let { order ->
            onOrderPlaced(order.id)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Thanh toán đơn hàng", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Quay lại")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Button(
                        onClick = { viewModel.placeOrder() },
                        enabled = cartItems.isNotEmpty() && !uiState.isPlacingOrder,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        if (uiState.isPlacingOrder) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White)
                        } else {
                            Text(
                                text = "ĐẶT ĐƠN HÀNG • ${currencyFormat.format(finalTotal)}",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Requirement 2.3: Báo giá vận chuyển tự động theo địa chỉ
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Địa chỉ nhận hàng (AhaMove/Lalamove)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = inputAddressText,
                        onValueChange = {
                            inputAddressText = it
                            viewModel.updateAddress(it)
                        },
                        label = { Text("Địa chỉ chi tiết") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (uiState.isCalculatingShipping) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Đang kết nối API AhaMove/Lalamove báo giá ship...", fontSize = 13.sp, color = Color.Gray)
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "🛵 Phí ship AhaMove: ${currencyFormat.format(uiState.shippingFee)} (${uiState.distanceKm} km)",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }

            // Requirement 2.4: Áp mã giảm giá Voucher
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ConfirmationNumber, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Voucher Khuyến Mãi", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = inputVoucherCode,
                            onValueChange = { inputVoucherCode = it.uppercase() },
                            placeholder = { Text("Nhập mã (VD: GIAM10)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(onClick = { viewModel.applyVoucher(inputVoucherCode) }) {
                            Text("Áp dụng")
                        }
                    }

                    // Display Error message if voucher is invalid
                    uiState.voucherErrorMessage?.let { err ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(err, color = Color.Red, fontSize = 13.sp)
                    }

                    // Applied voucher details
                    uiState.appliedVoucher?.let { voucher ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFFE8F5E9)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("🎉 Đã áp dụng: ${voucher.code}", fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32))
                                    Text(voucher.description, fontSize = 12.sp, color = Color.DarkGray)
                                }
                                TextButton(onClick = {
                                    viewModel.removeVoucher()
                                    inputVoucherCode = ""
                                }) {
                                    Text("Gỡ", color = Color.Red)
                                }
                            }
                        }
                    }
                }
            }

            // Requirement 2.5: Phương thức thanh toán (COD / Online Sandbox)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Payment, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Phương thức thanh toán", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    PaymentMethod.entries.forEach { method ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = (uiState.paymentMethod == method),
                                onClick = { viewModel.setPaymentMethod(method) }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(method.displayName, fontSize = 15.sp)
                        }
                    }
                }
            }

            // Requirement 2.4: Chi tiết hóa đơn minh bạch
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Chi tiết hóa đơn", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Tiền món ăn & Topping:", color = Color.Gray, fontSize = 14.sp)
                        Text(currencyFormat.format(subtotal), fontSize = 14.sp)
                    }

                    if (uiState.discountAmount > 0) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Giảm giá Voucher:", color = Color(0xFF2E7D32), fontSize = 14.sp)
                            Text("-${currencyFormat.format(uiState.discountAmount)}", color = Color(0xFF2E7D32), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Phí giao hàng (AhaMove):", color = Color.Gray, fontSize = 14.sp)
                        Text("+${currencyFormat.format(uiState.shippingFee)}", fontSize = 14.sp)
                    }

                    Divider(modifier = Modifier.padding(vertical = 10.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("TỔNG CỘNG THANH TOÁN:", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            currencyFormat.format(finalTotal),
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "ℹ️ Mã giảm giá không được áp dụng để trừ vào phí giao hàng.",
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                }
            }

            // Error Dialog / Banner if store is busy or closed (Requirement 2.5)
            uiState.errorMessage?.let { errorMsg ->
                AlertDialog(
                    onDismissRequest = { viewModel.clearErrorMessage() },
                    confirmButton = {
                        TextButton(onClick = { viewModel.clearErrorMessage() }) {
                            Text("Đã hiểu")
                        }
                    },
                    title = { Text("Không thể đặt hàng", color = Color.Red, fontWeight = FontWeight.Bold) },
                    text = { Text(errorMsg) }
                )
            }
        }
    }
}