package com.example.d2cplatform.ui.customer.tracking

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.example.d2cplatform.data.model.OrderStatus
import com.example.d2cplatform.data.model.PaymentStatus
import com.example.d2cplatform.ui.common.OrderStatusTimeline
import com.example.d2cplatform.ui.common.PriceText
import com.example.d2cplatform.ui.common.StatusBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderTrackingScreen(
    viewModel: OrderTrackingViewModel,
    onNavigateBack: () -> Unit
) {
    val order by viewModel.currentOrder.collectAsState()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Theo dõi đơn hàng", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                }
            )
        }
    ) { innerPadding ->
        order?.let { currentOrder ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFF5F5F5))
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Status Header Banner
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = when (currentOrder.status) {
                            OrderStatus.REJECTED, OrderStatus.CANCELLED -> Color(0xFFFFEBEE)
                            OrderStatus.DELIVERED -> Color(0xFFE8F5E9)
                            else -> MaterialTheme.colorScheme.primaryContainer
                        }
                    ),
                    elevation = CardDefaults.cardElevation(0.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = currentOrder.status.displayName,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black,
                                color = when (currentOrder.status) {
                                    OrderStatus.REJECTED, OrderStatus.CANCELLED -> Color.Red
                                    OrderStatus.DELIVERED -> Color(0xFF2E7D32)
                                    else -> MaterialTheme.colorScheme.onPrimaryContainer
                                }
                            )

                            StatusBadge(
                                text = when (currentOrder.paymentStatus) {
                                    PaymentStatus.REFUNDED -> "Đã hoàn tiền"
                                    PaymentStatus.PAID -> "Đã thanh toán"
                                    else -> "Thanh toán COD"
                                },
                                containerColor = if (currentOrder.isPaid) Color(0xFFE8F5E9) else Color(0xFFFFF3E0),
                                contentColor = if (currentOrder.isPaid) Color(0xFF2E7D32) else Color(0xFFE65100)
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = when (currentOrder.status) {
                                OrderStatus.PLACED -> "Đang chờ chủ quán kiểm tra và xác nhận đơn..."
                                OrderStatus.CONFIRMED -> "Quán đã nhận đơn! Bếp đang chế biến món ăn."
                                OrderStatus.PACKED -> "Đã đóng gói xong! Hệ thống đang gọi tài xế AhaMove."
                                OrderStatus.FINDING_DRIVER -> "Hệ thống đang điều phối tài xế giao hàng..."
                                OrderStatus.DRIVER_ARRIVED -> "Tài xế đã đến quán nhận món."
                                OrderStatus.PICKED_UP -> "Tài xế đã nhận món từ quán."
                                OrderStatus.DELIVERING -> "Tài xế đang trên đường giao đến bạn."
                                OrderStatus.DELIVERED -> "Đơn hàng đã giao thành công! Cảm ơn bạn."
                                OrderStatus.REJECTED -> currentOrder.rejectionReason ?: "Đơn hàng đã bị từ chối."
                                OrderStatus.CANCELLED -> "Chuyến giao hàng đã bị hủy hoặc hết hạn."
                            },
                            fontSize = 14.sp,
                            color = Color.DarkGray
                        )
                        val refundAmount = currentOrder.demoRefundAmount
                        if (refundAmount != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Đã hoàn vào ví demo: ")
                                PriceText(priceVnd = refundAmount)
                            }
                        } else if (currentOrder.refundStatus == "REQUESTED") {
                            Text("Đang chờ xử lý hoàn tiền", color = MaterialTheme.colorScheme.primary)
                        } else if (currentOrder.refundStatus == "FAILED") {
                            Text("Hoàn tiền chưa thành công", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                // Timeline Component
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("Tiến độ đơn hàng", fontWeight = FontWeight.Black, fontSize = 16.sp)
                        Spacer(modifier = Modifier.height(16.dp))
                        OrderStatusTimeline(currentStatus = currentOrder.status)
                    }
                }

                // Driver Info Card (chỉ hiện khi có tài xế)
                currentOrder.driverInfo?.let { driver ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(2.dp)
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.AutoMirrored.Filled.DirectionsBike, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Thông tin tài xế giao hàng", fontWeight = FontWeight.Black, fontSize = 16.sp)
                            }
                            Spacer(modifier = Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Tài xế: ${driver.name}", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("Biển số xe: ${driver.licensePlate}", fontSize = 13.sp, color = Color.DarkGray)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text("SĐT: ${driver.phone}", fontSize = 13.sp, color = Color.DarkGray)
                                }

                                Button(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_DIAL, "tel:${driver.phone}".toUri())
                                        context.startActivity(intent)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.Phone, contentDescription = "Gọi", modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Gọi tài xế", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Order Items Summary
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Món đã đặt", fontWeight = FontWeight.Black, fontSize = 16.sp)
                            Text(
                                text = "Hình thức: ${currentOrder.paymentMethod.displayName}",
                                fontSize = 12.sp,
                                color = Color.Gray
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        currentOrder.items.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${item.quantity}x ${item.menuItemName}", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    item.selectedSize?.let { Text("Size: ${it.name}", fontSize = 13.sp, color = Color.Gray) }
                                    if (item.selectedToppings.isNotEmpty()) {
                                        Text("Topping: " + item.selectedToppings.joinToString { it.name }, fontSize = 13.sp, color = Color.Gray)
                                    }
                                    if (item.note.isNotEmpty()) {
                                        Text("Ghi chú: ${item.note}", fontSize = 13.sp, color = Color(0xFFE65100))
                                    }
                                }
                                PriceText(priceVnd = item.totalPrice, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = Color.LightGray.copy(alpha = 0.3f))
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Tổng cộng thanh toán:", fontWeight = FontWeight.Black, fontSize = 16.sp)
                            PriceText(priceVnd = currentOrder.totalAmount, fontSize = 18.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        } ?: run {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
    }
}