package com.example.d2cplatform.ui.customer.checkout

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocalActivity
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.d2cplatform.data.model.PaymentMethod
import com.example.d2cplatform.ui.common.PriceText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheckoutScreen(
    viewModel: CheckoutViewModel,
    onNavigateBack: () -> Unit,
    onOrderPlaced: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val cartItems by viewModel.cartItems.collectAsState()
    val subtotal by viewModel.subtotal.collectAsState()
    val context = LocalContext.current

    var inputAddressText by remember { mutableStateOf(uiState.address.address) }
    var inputVoucherCode by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        viewModel.clearCartIssues()
        viewModel.refreshShippingQuote()
    }

    LaunchedEffect(uiState.orderPlacedSuccess) {
        uiState.orderPlacedSuccess?.let { order ->
            val message = if (uiState.orderPlacedOnServer) "Đã gửi đơn đến quán. Mã đơn: ${order.id}"
                else "Đã tạo đơn demo trên thiết bị. Đơn chưa được gửi đến quán."
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            viewModel.clearPlacedOrder()
            onOrderPlaced(order.id)
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            viewModel.clearErrorMessage()
        }
    }

    val finalTotal = (subtotal - uiState.discountAmount).coerceAtLeast(0L) + uiState.shippingFee

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Thanh toán đơn hàng", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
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
                    if (uiState.cartIssues.isNotEmpty()) {
                        TextButton(onClick = onNavigateBack) { Text("Về giỏ hàng để cập nhật") }
                    }
                    Button(
                        onClick = { viewModel.placeOrder() },
                        enabled = cartItems.isNotEmpty() && uiState.cartIssues.isEmpty() && !uiState.isPlacingOrder && !uiState.isValidatingVoucher && !uiState.isCalculatingShipping && uiState.shippingError == null &&
                            (!uiState.usesLalamove || uiState.quoteId != null),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        if (uiState.isPlacingOrder) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White)
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("ĐẶT ĐƠN HÀNG • ", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                PriceText(priceVnd = finalTotal, color = Color.White, fontSize = 16.sp)
                            }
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
            if (uiState.cartIssues.isNotEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Giỏ hàng có món cần cập nhật", fontWeight = FontWeight.Bold)
                        cartItems.filter { it.cartItemId in uiState.cartIssues }.forEach { item ->
                            Text("${item.menuItemName}: ${uiState.cartIssues.getValue(item.cartItemId).joinToString(" ")}")
                        }
                    }
                }
            }
            // Address & Shipping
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
                        Text("Địa chỉ nhận hàng", fontWeight = FontWeight.Bold, fontSize = 16.sp)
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
                    OutlinedTextField(uiState.deliveryNote, viewModel::updateDeliveryNote,
                        label = { Text("Ghi chú giao hàng") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    if (uiState.usesLalamove) {
                        OutlinedTextField(uiState.address.recipientName,
                            { viewModel.updateRecipient(it, uiState.address.recipientPhone) },
                            label = { Text("Tên người nhận") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        OutlinedTextField(uiState.address.recipientPhone,
                            { viewModel.updateRecipient(uiState.address.recipientName, it) },
                            label = { Text("Số điện thoại người nhận") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        OutlinedTextField(uiState.coordinates, viewModel::updateCoordinates,
                            label = { Text("Tọa độ khi cần (vĩ độ, kinh độ)") },
                            modifier = Modifier.fillMaxWidth(), singleLine = true)
                        Text("Lalamove Sandbox dùng đơn không thu hộ trong bản demo.")
                    }
                    if (uiState.isCalculatingShipping) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Đang lấy báo giá giao hàng…", fontSize = 13.sp, color = Color.Gray)
                        }
                    } else {
                        uiState.shippingError?.let {
                            Text(it, color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = viewModel::refreshShippingQuote) { Text("Lấy lại báo giá") }
                        }
                        if (uiState.shippingError == null) {
                            Text(if (uiState.usesLalamove) "Báo giá Lalamove Sandbox" else "Phí ước tính demo")
                            Text("Khoảng cách: ${uiState.distanceKm} km", fontSize = 13.sp, color = Color.DarkGray)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Phí giao hàng: ", fontSize = 14.sp)
                                PriceText(priceVnd = uiState.shippingFee, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                            if (uiState.usesLalamove) {
                                TextButton(onClick = viewModel::refreshShippingQuote) { Text("Lấy lại báo giá") }
                            }
                        }
                    }
                }
            }

            // Voucher Input
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LocalActivity, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Mã Khuyến Mãi (Voucher)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    if (uiState.appliedVoucher != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFE8F5E9), RoundedCornerShape(8.dp))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Đã áp dụng: ${uiState.voucherCode}", fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32))
                                Text("Giảm: -${uiState.discountAmount}đ", fontSize = 13.sp, color = Color(0xFF2E7D32))
                            }
                            Text(
                                "Bỏ chọn",
                                color = Color.Red,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { viewModel.removeVoucher() }
                            )
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = inputVoucherCode,
                                onValueChange = { inputVoucherCode = it.uppercase() },
                                label = { Text("Nhập mã") },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = { viewModel.applyVoucher(inputVoucherCode) },
                                enabled = inputVoucherCode.isNotBlank() &&
                                    !uiState.isValidatingVoucher && !uiState.isPlacingOrder
                            ) {
                                Text("Áp dụng")
                            }
                        }
                        uiState.voucherErrorMessage?.let { err ->
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(err, color = Color.Red, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Payment Methods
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
                    Spacer(modifier = Modifier.height(10.dp))

                    if (!uiState.usesLalamove) {
                        PaymentMethodRow(
                            title = "Thanh toán tiền mặt (COD)",
                            subtitle = "Thanh toán cho tài xế khi nhận hàng",
                            selected = uiState.paymentMethod == PaymentMethod.COD,
                            onClick = { viewModel.setPaymentMethod(PaymentMethod.COD) }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    PaymentMethodRow(
                        title = "Thanh toán Online Sandbox",
                        subtitle = "Giả lập thanh toán thẻ/ví điện tử (Trừ tiền tự động)",
                        selected = uiState.paymentMethod == PaymentMethod.ONLINE_SANDBOX,
                        onClick = { viewModel.setPaymentMethod(PaymentMethod.ONLINE_SANDBOX) }
                    )
                }
            }

            // Receipt Summary
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Chi tiết thanh toán", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Tổng tiền món (${cartItems.sumOf { it.quantity }} món)", fontSize = 14.sp)
                        PriceText(priceVnd = subtotal, fontSize = 14.sp)
                    }
                    Spacer(modifier = Modifier.height(4.dp))

                    if (uiState.discountAmount > 0) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Giảm giá Voucher", fontSize = 14.sp, color = Color(0xFF2E7D32))
                            PriceText(priceVnd = -uiState.discountAmount, fontSize = 14.sp, color = Color(0xFF2E7D32))
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Phí giao hàng (AhaMove)", fontSize = 14.sp)
                        PriceText(priceVnd = uiState.shippingFee, fontSize = 14.sp)
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Tổng cộng thanh toán", fontWeight = FontWeight.Black, fontSize = 16.sp)
                        PriceText(priceVnd = finalTotal, fontWeight = FontWeight.Black, fontSize = 18.sp, color = MaterialTheme.colorScheme.primary)
                    }

                    if (uiState.paymentMethod == PaymentMethod.COD) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Tiền cần chuẩn bị thu hộ: ${finalTotal}đ", fontSize = 13.sp, color = Color.Gray)
                    }
                }
            }
        }
    }
}

@Composable
fun PaymentMethodRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                RoundedCornerShape(8.dp)
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = null // Handled by Row click
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(subtitle, fontSize = 12.sp, color = Color.Gray)
        }
    }
}