package com.example.d2cplatform.ui.customer.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.d2cplatform.data.model.Order
import com.example.d2cplatform.data.model.OrderStatus
import com.example.d2cplatform.ui.customer.review.ReviewDialog
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderHistoryScreen(
    viewModel: OrderHistoryViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToCart: () -> Unit,
    onNavigateToTracking: (String) -> Unit
) {
    val orders by viewModel.orders.collectAsState()
    var selectedOrderForReview by remember { mutableStateOf<Order?>(null) }
    val currencyFormat = remember { NumberFormat.getCurrencyInstance(Locale("vi", "VN")) }
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Lịch sử đơn hàng", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Quay lại")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (orders.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.History,
                        contentDescription = null,
                        modifier = Modifier.size(72.dp),
                        tint = Color.LightGray
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Bạn chưa có đơn hàng nào", fontSize = 18.sp, color = Color.Gray)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(orders) { order ->
                    OrderHistoryRow(
                        order = order,
                        currencyFormat = currencyFormat,
                        dateFormat = dateFormat,
                        onOrderClick = { onNavigateToTracking(order.id) },
                        onReorderClick = {
                            viewModel.reorder(order) {
                                onNavigateToCart()
                            }
                        },
                        onReviewClick = { selectedOrderForReview = order }
                    )
                }
            }
        }
    }

    selectedOrderForReview?.let { order ->
        ReviewDialog(
            orderId = order.id,
            onDismiss = { selectedOrderForReview = null },
            onSubmitReview = { orderId, rating, comment ->
                viewModel.submitReview(orderId, rating, comment)
            }
        )
    }
}

@Composable
fun OrderHistoryRow(
    order: Order,
    currencyFormat: NumberFormat,
    dateFormat: SimpleDateFormat,
    onOrderClick: () -> Unit,
    onReorderClick: () -> Unit,
    onReviewClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOrderClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mã đơn: ${order.id}", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = when (order.status) {
                        OrderStatus.COMPLETED -> Color(0xFFE8F5E9)
                        OrderStatus.CANCELLED -> Color(0xFFFFEBEE)
                        else -> MaterialTheme.colorScheme.primaryContainer
                    }
                ) {
                    Text(
                        text = order.status.displayName,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = when (order.status) {
                            OrderStatus.COMPLETED -> Color(0xFF2E7D32)
                            OrderStatus.CANCELLED -> Color.Red
                            else -> MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(dateFormat.format(Date(order.createdAt)), fontSize = 12.sp, color = Color.Gray)

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(10.dp))

            order.items.forEach { item ->
                Text(
                    text = "• ${item.quantity}x ${item.menuItemName}" + (item.selectedSize?.let { " (${it.name})" } ?: ""),
                    fontSize = 14.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tổng tiền: ${currencyFormat.format(order.totalAmount)}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Requirement 5.3: Nút Đánh giá (chỉ hiện khi giao thành công)
                    if (order.status == OrderStatus.COMPLETED) {
                        if (order.rating != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFB300), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(2.dp))
                                Text("${order.rating}/5", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            OutlinedButton(
                                onClick = onReviewClick,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Đánh giá", fontSize = 13.sp)
                            }
                        }
                    }

                    // Requirement 5.4: Nút "Đặt lại đơn này"
                    Button(
                        onClick = onReorderClick,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Đặt lại", fontSize = 13.sp)
                    }
                }
            }
        }
    }
}