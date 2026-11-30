package com.example.d2cplatform.ui.customer.tracking

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Warning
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
import com.example.d2cplatform.data.model.Order
import com.example.d2cplatform.data.model.OrderStatus
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderTrackingScreen(
    viewModel: OrderTrackingViewModel,
    onNavigateBack: () -> Unit
) {
    val order by viewModel.currentOrder.collectAsState()
    val context = LocalContext.current
    val currencyFormat = remember { NumberFormat.getCurrencyInstance(Locale("vi", "VN")) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Theo dõi đơn hàng ${order?.id ?: ""}", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Quay lại")
                    }
                }
            )
        }
    ) { innerPadding ->
        order?.let { currentOrder ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Status Header Banner
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = when (currentOrder.status) {
                            OrderStatus.CANCELLED -> Color(0xFFFFEBEE)
                            OrderStatus.COMPLETED -> Color(0xFFE8F5E9)
                            else -> MaterialTheme.colorScheme.primaryContainer
                        }
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = currentOrder.status.displayName,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = when (currentOrder.status) {
                                OrderStatus.CANCELLED -> Color.Red
                                OrderStatus.COMPLETED -> Color(0xFF2E7D32)
                                else -> MaterialTheme.colorScheme.onPrimaryContainer
                            }
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = when (currentOrder.status) {
                                OrderStatus.PENDING -> "Đang chờ chủ quán kiểm tra và xác nhận đơn..."
                                OrderStatus.PREPARING -> "Bếp đang chế biến món ăn theo yêu cầu của bạn."
                                OrderStatus.PACKED -> "Đã đóng gói xong! Hệ thống đang gọi tài xế AhaMove."
                                OrderStatus.DELIVERING -> "Tài xế đang trên đường giao món đến địa chỉ của bạn."
                                OrderStatus.COMPLETED -> "Đơn hàng đã được giao thành công! Cảm ơn bạn."
                                OrderStatus.CANCELLED -> currentOrder.rejectionReason ?: "Đơn hàng đã bị hủy."
                            },
                            fontSize = 14.sp,
                            color = Color.DarkGray
                        )
                    }
                }

                // Requirement 5.1: Live Timeline Tracker
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Tiến độ đơn hàng", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Spacer(modifier = Modifier.height(16.dp))

                        val steps = listOf(
                            OrderStatus.PENDING,
                            OrderStatus.PREPARING,
                            OrderStatus.PACKED,
                            OrderStatus.DELIVERING,
                            OrderStatus.COMPLETED
                        )

                        val currentStepIndex = steps.indexOf(currentOrder.status)

                        steps.forEachIndexed { index, status ->
                            val isPassed = index <= currentStepIndex && currentOrder.status != OrderStatus.CANCELLED
                            val isCurrent = index == currentStepIndex && currentOrder.status != OrderStatus.CANCELLED

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val circleColor by animateColorAsState(
                                    if (isPassed) MaterialTheme.colorScheme.primary else Color.LightGray, label = ""
                                )

                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(circleColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isPassed) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    } else {
                                        Text("${index + 1}", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column {
                                    Text(
                                        text = status.displayName,
                                        fontSize = 15.sp,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isPassed) MaterialTheme.colorScheme.onSurface else Color.Gray
                                    )
                                }
                            }

                            if (index < steps.size - 1) {
                                Box(
                                    modifier = Modifier
                                        .padding(start = 13.dp)
                                        .height(24.dp)
                                        .width(2.dp)
                                        .background(if (index < currentStepIndex && currentOrder.status != OrderStatus.CANCELLED) MaterialTheme.colorScheme.primary else Color.LightGray)
                                )
                            }
                        }
                    }
                }

                // Requirement 4.2: Driver Information Card (AhaMove / Lalamove)
                currentOrder.driverInfo?.let { driver ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(2.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.DirectionsBike, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Thông tin tài xế giao hàng", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            }
                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Tài xế: ${driver.name}", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text("Biển số xe: ${driver.licensePlate}", fontSize = 13.sp, color = Color.DarkGray)
                                    Text("SĐT: ${driver.phone}", fontSize = 13.sp, color = Color.DarkGray)
                                }

                                Button(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${driver.phone}"))
                                        context.startActivity(intent)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                                ) {
                                    Icon(Icons.Default.Phone, contentDescription = "Gọi", modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Gọi tài xế", fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }

                // Order items list summary
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Món đã đặt", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Spacer(modifier = Modifier.height(10.dp))

                        currentOrder.items.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${item.quantity}x ${item.menuItemName}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    item.selectedSize?.let { Text("Size: ${it.name}", fontSize = 12.sp, color = Color.Gray) }
                                    if (item.selectedToppings.isNotEmpty()) {
                                        Text("Topping: " + item.selectedToppings.joinToString { it.name }, fontSize = 12.sp, color = Color.Gray)
                                    }
                                    if (item.note.isNotEmpty()) {
                                        Text("Ghi chú: ${item.note}", fontSize = 12.sp, color = Color(0xFFE65100))
                                    }
                                }
                                Text(currencyFormat.format(item.totalPrice), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Tổng cộng thanh toán:", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(currencyFormat.format(currentOrder.totalAmount), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                // Demo Simulation Helper Buttons (For video recording!)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("🎬 Nút Mô Phỏng Trạng Thái (Hỗ trợ quay Video Demo):", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.simulateNextStatus() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Chuyển Trạng Thái Kế", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { viewModel.simulateStoreRejection() },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Red)
                            ) {
                                Text("Từ Chối Đơn", fontSize = 12.sp)
                            }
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