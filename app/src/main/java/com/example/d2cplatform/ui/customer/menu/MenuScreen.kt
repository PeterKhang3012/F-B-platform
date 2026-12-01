package com.example.d2cplatform.ui.customer.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import com.example.d2cplatform.data.model.MenuItem
import com.example.d2cplatform.ui.common.PriceText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuScreen(
    viewModel: MenuViewModel,
    userWalletBalance: Long = 500000L,
    onNavigateToCart: () -> Unit,
    onSwitchRole: () -> Unit = {}
) {
    val storeStatus by viewModel.storeStatus.collectAsState()
    val menuItems by viewModel.menuItems.collectAsState()
    val cartCount by viewModel.cartTotalCount.collectAsState()
    val cartTotalPrice by viewModel.cartTotalPrice.collectAsState()

    val categories by viewModel.categories.collectAsState()
    val menuStatus by viewModel.menuStatus.collectAsState()
    LaunchedEffect(viewModel) {
        while (true) {
            viewModel.refreshMenu()
            delay(5000)
        }
    }

    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var selectedItemForDetail by remember { mutableStateOf<MenuItem?>(null) }

    val filteredItems = remember(menuItems, selectedCategory, categories) {
        if (selectedCategory == null || selectedCategory !in categories) menuItems
        else menuItems.filter { it.category == selectedCategory }
    }

    Scaffold(
        floatingActionButton = {
            if (cartCount > 0) {
                ExtendedFloatingActionButton(
                    onClick = onNavigateToCart,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Badge(
                            containerColor = Color.White,
                            contentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Text(cartCount.toString(), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Icon(Icons.Default.ShoppingCart, contentDescription = "Cart")
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Xem Giỏ Hàng", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("•", fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.width(8.dp))
                        PriceText(priceVnd = cartTotalPrice, color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp)
                    }
                }
            }
        },
        floatingActionButtonPosition = FabPosition.Center
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(Color(0xFFF8F9FA)) // Nền xám pastel siêu nhạt
        ) {
            // Header Image Cover (Giả lập ảnh bìa quán)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.9f), MaterialTheme.colorScheme.primary)
                            )
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 48.dp, start = 12.dp, end = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = onSwitchRole,
                            modifier = Modifier.background(Color.Black.copy(alpha = 0.25f), CircleShape)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại", tint = Color.White)
                        }
                        IconButton(
                            onClick = onSwitchRole,
                            modifier = Modifier.background(Color.Black.copy(alpha = 0.25f), CircleShape)
                        ) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = "Đổi vai trò", tint = Color.White)
                        }
                    }
                }
            }

            // Shop Info Card (Overlapping header)
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .offset(y = (-45).dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(6.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("Bún Riêu & Chả Cá Cô Ba", fontWeight = FontWeight.Black, fontSize = 24.sp, color = Color(0xFF1E1E1E))
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFC107), modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("4.8 (999+ đánh giá)", fontSize = 14.sp, color = Color(0xFF616161), fontWeight = FontWeight.Medium)
                            Text("  •  1.5 km", fontSize = 14.sp, color = Color.Gray)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("📍 123 Nguyễn Huệ, P. Bến Nghé, Quận 1", fontSize = 14.sp, color = Color(0xFF616161))

                        HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), color = Color(0xFFEEEEEE))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("💳 Ví của bạn: ", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color(0xFF424242))
                                PriceText(priceVnd = userWalletBalance, fontSize = 15.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                            }
                            if (storeStatus.isOpen && !storeStatus.isBusy) {
                                Surface(
                                    color = Color(0xFFE8F5E9),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text("Đang Mở Cửa", color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Alert Banner
            if (!storeStatus.isOpen || storeStatus.isBusy) {
                item {
                    val isClosed = !storeStatus.isOpen
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .offset(y = (-24).dp),
                        colors = CardDefaults.cardColors(containerColor = if (isClosed) Color(0xFFFFEBEE) else Color(0xFFFFF3E0)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Info, contentDescription = null, tint = if (isClosed) Color.Red else Color(0xFFE65100), modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (isClosed) "QUÁN ĐANG ĐÓNG CỬA - Không thể nhận đơn!" else "QUÁN ĐANG BẬN - Đơn hàng chuẩn bị chậm hơn",
                                color = if (isClosed) Color.Red else Color(0xFFE65100),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }

            // Categories
            item {
                Text(
                    "Thực Đơn Món Ngon",
                    fontWeight = FontWeight.Black,
                    fontSize = 20.sp,
                    color = Color(0xFF212121),
                    modifier = Modifier.padding(horizontal = 16.dp).offset(y = (-10).dp)
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).offset(y = (-4).dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(listOf(null) + categories) { category ->
                        val isSelected = (selectedCategory?.takeIf { it in categories }) == category
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.White,
                            border = if (isSelected) null else androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE0E0E0)),
                            modifier = Modifier.clickable { selectedCategory = category }
                        ) {
                            Text(
                                text = category ?: "Tất cả",
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else Color(0xFF616161),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                fontSize = 14.sp
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            menuStatus?.let { message ->
                item { Text(message, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
            }

            // Menu Items List
            items(filteredItems) { item ->
                MenuItemRow(
                    menuItem = item,
                    onItemClick = { if (item.isAvailable) selectedItemForDetail = item }
                )
            }

            item {
                Spacer(modifier = Modifier.height(100.dp)) // padding for FAB
            }
        }
    }

    // Detail BottomSheet
    selectedItemForDetail?.let { selected -> menuItems.find { it.id == selected.id && it.isAvailable } }?.let { item ->
        ItemDetailBottomSheet(
            menuItem = item,
            onDismiss = { selectedItemForDetail = null },
            onAddToCart = { menuItem, selectedSize, selectedToppings, note, quantity ->
                viewModel.addToCart(menuItem, selectedSize, selectedToppings, note, quantity)
            }
        )
    }
}

@Composable
fun MenuItemRow(
    menuItem: MenuItem,
    onItemClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clickable(onClick = onItemClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Hiển thị ảnh của món ăn
            if (menuItem.imageUrl.isNotEmpty()) {
                AsyncImage(
                    model = menuItem.imageUrl,
                    contentDescription = menuItem.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(90.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFFEEEEEE))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(90.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Restaurant, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = menuItem.name + if (menuItem.isAvailable) "" else " · Hết hàng",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF212121),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 22.sp
                )
                if (menuItem.description.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = menuItem.description,
                        fontSize = 13.sp,
                        color = Color(0xFF757575),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 18.sp
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PriceText(priceVnd = menuItem.basePrice, fontSize = 16.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(8.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Thêm", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}