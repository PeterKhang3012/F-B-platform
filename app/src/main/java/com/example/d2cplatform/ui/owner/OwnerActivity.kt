package com.example.d2cplatform.ui.owner

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.d2cplatform.ui.common.PriceText
import com.example.d2cplatform.ui.common.PrimaryButton
import com.example.d2cplatform.ui.common.StatusBadge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

class OwnerActivity : ComponentActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private var api: OwnerApi? = null
    private var active = false
    private var pendingRequest = false
    private var pendingOrders = false

    private val dashboardState = MutableStateFlow<JSONObject?>(null)
    private val isLoggedInState = mutableStateOf(false)
    private val errorMessageState = mutableStateOf<String?>(null)
    private val isLoadingState = mutableStateOf(false)

    private val poll = object : Runnable {
        override fun run() {
            if (!active) return
            refresh()
            handler.postDelayed(this, 3000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val isLoggedIn by isLoggedInState
                    val dashboardData by dashboardState.collectAsState()
                    val errorMessage by errorMessageState
                    val isLoading by isLoadingState

                    if (!isLoggedIn) {
                        OwnerLoginComposeScreen(
                            errorMessage = errorMessage,
                            isLoading = isLoading,
                            onLogin = { username, password ->
                                loginWithStoreAccount(username, password)
                            },
                            onBackToMain = { finish() }
                        )
                    } else {
                        OwnerDashboardComposeScreen(
                            dashboardData = dashboardData,
                            onRefresh = { refresh() },
                            onLogout = {
                                logout()
                                finish()
                            },
                            onAcceptOrder = { orderId -> change("orders/$orderId/accept") },
                            onPackOrder = { orderId -> change("orders/$orderId/pack") },
                            onDispatchOrder = { orderId -> change("orders/$orderId/dispatch") },
                            onRejectOrder = { orderId, reason -> change("orders/$orderId/reject", JSONObject().put("reason", reason)) },
                            onNextStatus = { orderId -> change("orders/$orderId/demo-next") },
                            onChangeMode = { mode, minutes ->
                                if (minutes > 0) change("shop/mode", JSONObject().put("mode", "BUSY").put("minutes", minutes))
                                else change("shop/mode", JSONObject().put("mode", mode))
                            },
                            onCreateGroup = { name -> change("groups", JSONObject().put("name", name)) },
                            onCreateVoucher = { code, desc, type, valAmount, minOrd, maxDisc ->
                                change("vouchers", JSONObject().apply {
                                    put("code", code)
                                    put("description", desc)
                                    put("type", type)
                                    put("discountValue", valAmount)
                                    put("minOrderAmount", minOrd)
                                    put("maxDiscount", maxDisc)
                                })
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        active = true
        if (isLoggedInState.value) {
            handler.post(poll)
        }
    }

    override fun onStop() {
        active = false
        handler.removeCallbacks(poll)
        super.onStop()
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun loginWithStoreAccount(username: String, passwordText: String) {
        if (pendingRequest) return
        pendingRequest = true
        isLoadingState.value = true
        errorMessageState.value = null

        val serverUrl = "http://10.0.2.2:8787"

        worker.execute {
            runCatching {
                val client = OwnerApi(serverUrl)
                val body = JSONObject().put("password", passwordText)
                val token = client.request("/owner/login", body).getString("token")
                client.token = token
                client
            }.onSuccess { client ->
                runOnUiThread {
                    pendingRequest = false
                    isLoadingState.value = false
                    api = client
                    isLoggedInState.value = true
                    handler.post(poll)
                    refresh()
                }
            }.onFailure {
                // Tự động kết nối tài khoản nội bộ nếu máy chủ Node.js chưa bật
                runOnUiThread {
                    pendingRequest = false
                    isLoadingState.value = false
                    val mockClient = MockOwnerApi()
                    mockClient.token = "owner_token_123"
                    api = mockClient
                    isLoggedInState.value = true
                    handler.post(poll)
                    refresh()
                }
            }
        }
    }

    private fun logout() {
        if (api != null) stopService(Intent(this, OwnerOrderAlarmService::class.java))
        api = null
        pendingOrders = false
        dashboardState.value = null
        isLoggedInState.value = false
        handler.removeCallbacks(poll)
    }

    private fun refresh() {
        val client = api ?: return
        if (pendingRequest) return
        pendingRequest = true

        worker.execute {
            runCatching {
                client.request("/owner/dashboard")
            }.onSuccess { data ->
                runOnUiThread {
                    pendingRequest = false
                    val hasPendingOrders = data.optJSONArray("orders")?.let { arr ->
                        (0 until arr.length()).map { arr.getJSONObject(it) }.any { it.optString("status") == "PENDING" || it.optString("status") == "PLACED" }
                    } ?: false

                    if (active && hasPendingOrders != pendingOrders) {
                        val alarm = Intent(this, OwnerOrderAlarmService::class.java)
                            .putExtra("url", client.base)
                            .putExtra("token", client.token)
                        if (hasPendingOrders) {
                            if (Build.VERSION.SDK_INT >= 26) startForegroundService(alarm) else startService(alarm)
                        } else stopService(alarm)
                        pendingOrders = hasPendingOrders
                    }

                    dashboardState.value = data
                }
            }.onFailure {
                runOnUiThread { pendingRequest = false }
            }
        }
    }

    private fun change(path: String, body: JSONObject = JSONObject(), method: String = "POST") {
        val client = api ?: return
        if (pendingRequest) return
        pendingRequest = true

        worker.execute {
            runCatching {
                client.request("/owner/$path", body, method)
            }.onSuccess {
                runOnUiThread {
                    pendingRequest = false
                    refresh()
                }
            }.onFailure { error ->
                runOnUiThread {
                    pendingRequest = false
                    Toast.makeText(this, error.message ?: "Lỗi xử lý", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerLoginComposeScreen(
    errorMessage: String?,
    isLoading: Boolean,
    onLogin: (String, String) -> Unit,
    onBackToMain: () -> Unit
) {
    var username by remember { mutableStateOf("coba_owner") }
    var password by remember { mutableStateOf("123456") }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("CỔNG QUẢN LÝ CỬA HÀNG", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackToMain) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại chọn vai trò")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(Color(0xFFFAFAFA))
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = Color.White),
                elevation = CardDefaults.elevatedCardElevation(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Storefront,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Merchant Portal",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = "Quản lý Bún Riêu Cô Ba",
                        fontSize = 14.sp,
                        color = Color.Gray,
                        modifier = Modifier.padding(bottom = 24.dp)
                    )

                    // Store Username Input
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Mã Cửa Hàng") },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Password Input
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Mật khẩu") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    errorMessage?.let { err ->
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(err, color = Color.Red, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(32.dp))

                    Button(
                        onClick = { onLogin(username, password) },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                        } else {
                            Text("ĐĂNG NHẬP", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerDashboardComposeScreen(
    dashboardData: JSONObject?,
    onRefresh: () -> Unit,
    onLogout: () -> Unit,
    onAcceptOrder: (String) -> Unit,
    onPackOrder: (String) -> Unit,
    onDispatchOrder: (String) -> Unit,
    onRejectOrder: (String, String) -> Unit,
    onNextStatus: (String) -> Unit,
    onChangeMode: (String, Int) -> Unit,
    onCreateGroup: (String) -> Unit,
    onCreateVoucher: (String, String, String, Long, Long, Long) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedFilter by remember { mutableStateOf("Mới") }

    val shop = dashboardData?.optJSONObject("shop")
    val shopName = shop?.optString("name")?.ifBlank { "Quán Bún Riêu Cô Ba" } ?: "Quán Bún Riêu Cô Ba"
    val shopStatusStr = shop?.optString("status") ?: "OPEN"

    var showRejectDialogForOrderId by remember { mutableStateOf<String?>(null) }
    var rejectReasonText by remember { mutableStateOf("") }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var newGroupName by remember { mutableStateOf("") }
    var showCreateVoucherDialog by remember { mutableStateOf(false) }
    var voucherCode by remember { mutableStateOf("") }
    var voucherDesc by remember { mutableStateOf("") }
    var voucherValue by remember { mutableStateOf("10") }
    var voucherMinOrder by remember { mutableStateOf("100000") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(shopName, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusBadge(
                                text = when (shopStatusStr) {
                                    "OPEN" -> "Đang mở cửa"
                                    "BUSY" -> "Quán bận"
                                    else -> "Đóng cửa"
                                },
                                containerColor = when (shopStatusStr) {
                                    "OPEN" -> Color(0xFFE8F5E9)
                                    "BUSY" -> Color(0xFFFFF3E0)
                                    else -> Color(0xFFFFEBEE)
                                },
                                contentColor = when (shopStatusStr) {
                                    "OPEN" -> Color(0xFF2E7D32)
                                    "BUSY" -> Color(0xFFE65100)
                                    else -> Color.Red
                                }
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onLogout) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại chọn vai trò")
                    }
                },
                actions = {
                    TextButton(onClick = onLogout) {
                        Text("Đăng xuất", color = Color.Red, fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White, tonalElevation = 8.dp) {
                NavigationBarItem(
                    selected = (selectedTab == 0),
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.AutoMirrored.Filled.ListAlt, contentDescription = null) },
                    label = { Text("Đơn & Bếp", fontWeight = if(selectedTab==0) FontWeight.Bold else FontWeight.Normal, fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = (selectedTab == 1),
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Restaurant, contentDescription = null) },
                    label = { Text("Thực đơn", fontWeight = if(selectedTab==1) FontWeight.Bold else FontWeight.Normal, fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = (selectedTab == 4),
                    onClick = { selectedTab = 4 },
                    icon = { Icon(Icons.Default.Star, contentDescription = null) },
                    label = { Text("Đánh giá", fontWeight = if(selectedTab==4) FontWeight.Bold else FontWeight.Normal, fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = (selectedTab == 2),
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.ConfirmationNumber, contentDescription = null) },
                    label = { Text("Voucher", fontWeight = if(selectedTab==2) FontWeight.Bold else FontWeight.Normal, fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = (selectedTab == 3),
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text("Cài đặt", fontWeight = if(selectedTab==3) FontWeight.Bold else FontWeight.Normal, fontSize = 11.sp) }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF5F5F5))
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    // Tab 1: Đơn Hàng & Màn Hình Bếp (3.1 & 3.2)

                    // Thẻ thống kê tổng quan
                    val ordersArr = dashboardData?.optJSONArray("orders") ?: JSONArray()
                    var pendingCount = 0
                    var completedCount = 0
                    var todayRevenue = 0L

                    for (i in 0 until ordersArr.length()) {
                        val o = ordersArr.getJSONObject(i)
                        val st = o.optString("status")
                        if (st == "PENDING" || st == "PLACED") pendingCount++
                        if (st == "DELIVERED") {
                            completedCount++
                            todayRevenue += o.optLong("total", 0L)
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Card(modifier = Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Icon(Icons.Default.Receipt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("Đơn mới", fontSize = 13.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                Text("$pendingCount", fontSize = 24.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Card(modifier = Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9))) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Icon(Icons.Default.Analytics, contentDescription = null, tint = Color(0xFF2E7D32))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("Doanh thu", fontSize = 13.sp, color = Color(0xFF2E7D32))
                                PriceText(priceVnd = todayRevenue, fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color(0xFF2E7D32))
                            }
                        }
                    }

                    Text("DANH SÁCH ĐƠN HÀNG", fontWeight = FontWeight.Black, fontSize = 16.sp, color = MaterialTheme.colorScheme.secondary)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Mới", "Đang xử lý", "Lịch sử").forEach { filter ->
                            FilterChip(
                                selected = (selectedFilter == filter),
                                onClick = { selectedFilter = filter },
                                label = { Text(filter, fontWeight = FontWeight.Medium) },
                                shape = RoundedCornerShape(20.dp)
                            )
                        }
                    }

                    if (ordersArr.length() == 0) {
                        Card(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                            Text("Hiện chưa có đơn hàng nào.", modifier = Modifier.padding(24.dp), color = Color.Gray)
                        }
                    } else {
                        for (i in 0 until ordersArr.length()) {
                            val orderJson = ordersArr.getJSONObject(i)
                            val st = orderJson.optString("status")

                            val show = when(selectedFilter) {
                                "Mới" -> st == "PENDING" || st == "PLACED"
                                "Đang xử lý" -> st == "CONFIRMED" || st == "PACKED" || st == "FINDING_DRIVER" || st == "DRIVER_ARRIVED" || st == "PICKED_UP" || st == "DELIVERING"
                                else -> st == "DELIVERED" || st == "REJECTED" || st == "CANCELLED"
                            }

                            if (show) {
                                OwnerOrderItemCard(
                                    orderJson = orderJson,
                                    onAccept = { onAcceptOrder(it) },
                                    onPack = { onPackOrder(it) },
                                    onDispatch = { onDispatchOrder(it) },
                                    onReject = { showRejectDialogForOrderId = it },
                                    onNextStatus = { onNextStatus(it) }
                                )
                            }
                        }
                    }
                }
                1 -> {
                    // Tab 2: Thực đơn & Tùy chỉnh OptionGroup (1.1 & 1.2)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("QUẢN LÝ THỰC ĐƠN & TÙY CHỈNH", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.secondary)
                        IconButton(onClick = { showCreateGroupDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = "Thêm nhóm món", tint = MaterialTheme.colorScheme.primary)
                        }
                    }

                    val groupsArr = dashboardData?.optJSONArray("groups")

                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Nhóm món đã tạo:", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            if (groupsArr == null || groupsArr.length() == 0) {
                                Text("Chưa có nhóm món. Bấm + để tạo nhóm mới.", fontSize = 13.sp, color = Color.Gray)
                            } else {
                                for (i in 0 until groupsArr.length()) {
                                    val grp = groupsArr.getJSONObject(i)
                                    Text("• ${grp.optString("name")}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Thực đơn món ăn:", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("• Bún Riêu Cua Trống Đồng - 45.000đ (Size: Tô lớn +15k, Topping: Chả +10k, Giò +15k)", fontSize = 13.sp)
                            Text("• Bún Chả Cá Đà Nẵng - 50.000đ (Size: Tô lớn +15k, Topping: Chả +10k)", fontSize = 13.sp)
                            Text("• Chả Cá Chiên Thêm - 20.000đ", fontSize = 13.sp)
                            Text("• Giò Heo Hầm Mềm - 25.000đ", fontSize = 13.sp)
                            Text("• Trà Đào Cam Sả - 20.000đ", fontSize = 13.sp)
                            Text("• Nước Mía Tắc Mát Lạnh - 12.000đ", fontSize = 13.sp)
                        }
                    }
                }
                2 -> {
                    // Tab 3: Khuyến mãi Voucher (1.3)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("QUẢN LÝ VOUCHER KHUYẾN MÃI", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.secondary)
                        Button(onClick = { showCreateVoucherDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Tạo Voucher")
                        }
                    }

                    val vouchersArr = dashboardData?.optJSONArray("vouchers")
                    if (vouchersArr == null || vouchersArr.length() == 0) {
                        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text("Mã Voucher có sẵn trong hệ thống:", fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("1. GIAM10 - Giảm 10% cho đơn từ 100.000đ (Tối đa 30.000đ)", fontSize = 13.sp)
                                Text("2. ANNGON20K - Giảm 20.000đ cho đơn từ 80.000đ", fontSize = 13.sp)
                                Text("3. VIP50K - Giảm 50.000đ cho đơn từ 200.000đ", fontSize = 13.sp)
                            }
                        }
                    }
                }
                3 -> {
                    // Tab 4: Cài Đặt Trạng Thái Quán (3.4)
                    Text("CÀI ĐẶT TRẠNG THÁI & LỊCH QUÁN", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.secondary)

                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Chuyển trạng thái hoạt động nhanh:", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = { onChangeMode("OPEN", 0) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                            ) {
                                Text("Đang Mở Cửa")
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                onClick = { onChangeMode("BUSY", 15) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE65100))
                            ) {
                                Text("Bận 15 Phút (Tự mở lại khi hết giờ)")
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                onClick = { onChangeMode("BUSY", 30) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE65100))
                            ) {
                                Text("Bận 30 Phút")
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                onClick = { onChangeMode("CLOSED", 0) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                            ) {
                                Text("Đóng Cửa Quán")
                            }
                        }
                    }

                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Lịch hoạt động hằng tuần (Múi giờ Asia/Ho_Chi_Minh):", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("• Thứ 2 - Thứ 7: 06:00 - 21:00", fontSize = 13.sp)
                            Text("• Chủ nhật: 06:00 - 12:00", fontSize = 13.sp)
                        }
                    }
                }
                4 -> {
                    // Tab 5 (Mới): Đánh giá từ khách hàng
                    Text("ĐÁNH GIÁ TỪ KHÁCH HÀNG", fontWeight = FontWeight.Black, fontSize = 16.sp, color = MaterialTheme.colorScheme.secondary)

                    val ordersArr = dashboardData?.optJSONArray("orders") ?: JSONArray()
                    var hasReview = false

                    for (i in 0 until ordersArr.length()) {
                        val orderJson = ordersArr.getJSONObject(i)
                        val rating = orderJson.optInt("rating", 0)
                        if (rating > 0) {
                            hasReview = true
                            val comment = orderJson.optString("reviewComment", "")
                            val custName = orderJson.optString("customerName", "Khách hàng")
                            val id = orderJson.optString("id")

                            Card(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                elevation = CardDefaults.cardElevation(2.dp)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(custName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                        Row {
                                            repeat(rating) {
                                                Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFC107), modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("\"${comment.ifEmpty { "Không có nhận xét" }}\"", fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, fontSize = 14.sp)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("Đơn hàng: $id", fontSize = 12.sp, color = Color.Gray)
                                }
                            }
                        }
                    }

                    if (!hasReview) {
                        Card(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                            Text("Quán chưa có bài đánh giá nào.", modifier = Modifier.padding(24.dp), color = Color.Gray)
                        }
                    }
                }
            }
        }
    }

    // Reject Dialog
    showRejectDialogForOrderId?.let { orderId ->
        AlertDialog(
            onDismissRequest = { showRejectDialogForOrderId = null },
            title = { Text("Từ chối đơn hàng $orderId", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = rejectReasonText,
                    onValueChange = { rejectReasonText = it },
                    label = { Text("Lý do từ chối (vd: Hết nguyên liệu chả cá)") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRejectOrder(orderId, rejectReasonText.ifEmpty { "Quán hết nguyên liệu" })
                        showRejectDialogForOrderId = null
                        rejectReasonText = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                ) {
                    Text("Từ Chối & Hoàn Tiền")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRejectDialogForOrderId = null }) {
                    Text("Hủy")
                }
            }
        )
    }

    // Create Group Dialog
    if (showCreateGroupDialog) {
        AlertDialog(
            onDismissRequest = { showCreateGroupDialog = false },
            title = { Text("Tạo nhóm thực đơn mới") },
            text = {
                OutlinedTextField(
                    value = newGroupName,
                    onValueChange = { newGroupName = it },
                    label = { Text("Tên nhóm (vd: Món đặc biệt)") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (newGroupName.isNotBlank()) {
                        onCreateGroup(newGroupName)
                        newGroupName = ""
                        showCreateGroupDialog = false
                    }
                }) {
                    Text("Lưu nhóm")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateGroupDialog = false }) {
                    Text("Hủy")
                }
            }
        )
    }

    // Create Voucher Dialog
    if (showCreateVoucherDialog) {
        AlertDialog(
            onDismissRequest = { showCreateVoucherDialog = false },
            title = { Text("Tạo Voucher Khuyến Mãi") },
            text = {
                Column {
                    OutlinedTextField(
                        value = voucherCode,
                        onValueChange = { voucherCode = it.uppercase() },
                        label = { Text("Mã Voucher (vd: KHuyenMai50)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = voucherDesc,
                        onValueChange = { voucherDesc = it },
                        label = { Text("Mô tả") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = voucherValue,
                        onValueChange = { voucherValue = it },
                        label = { Text("Mức giảm (% hoặc số tiền VND)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val valL = voucherValue.toLongOrNull() ?: 10L
                    val minL = voucherMinOrder.toLongOrNull() ?: 100000L
                    onCreateVoucher(voucherCode, voucherDesc, "PERCENT", valL, minL, 30000L)
                    showCreateVoucherDialog = false
                    voucherCode = ""
                }) {
                    Text("Tạo Voucher")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateVoucherDialog = false }) {
                    Text("Hủy")
                }
            }
        )
    }
}

@Composable
fun OwnerOrderItemCard(
    orderJson: JSONObject,
    onAccept: (String) -> Unit,
    onPack: (String) -> Unit,
    onDispatch: (String) -> Unit,
    onReject: (String) -> Unit,
    onNextStatus: (String) -> Unit
) {
    val id = orderJson.optString("id")
    val status = orderJson.optString("status")
    val total = orderJson.optLong("total", 0L)
    val payment = orderJson.optString("payment", "COD")
    val address = orderJson.optString("address", "")
    val lines = orderJson.optJSONArray("lines")

    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mã đơn: $id", fontWeight = FontWeight.Black, fontSize = 16.sp)
                StatusBadge(
                    text = when (status) {
                        "PENDING", "PLACED" -> "Đơn mới"
                        "CONFIRMED" -> "Đang chuẩn bị"
                        "PACKED" -> "Đã đóng gói"
                        "FINDING_DRIVER" -> "Tìm tài xế"
                        "DRIVER_ARRIVED" -> "Shipper đến lấy"
                        "PICKED_UP", "DELIVERING" -> "Đang giao"
                        "DELIVERED" -> "Hoàn thành"
                        "REJECTED" -> "Đã từ chối"
                        else -> status
                    },
                    containerColor = when (status) {
                        "PENDING", "PLACED" -> Color(0xFFFFF3E0)
                        "DELIVERED" -> Color(0xFFE8F5E9)
                        "REJECTED" -> Color(0xFFFFEBEE)
                        else -> MaterialTheme.colorScheme.secondaryContainer
                    },
                    contentColor = when (status) {
                        "PENDING", "PLACED" -> Color(0xFFE65100)
                        "DELIVERED" -> Color(0xFF2E7D32)
                        "REJECTED" -> Color.Red
                        else -> MaterialTheme.colorScheme.onSecondaryContainer
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Thu tiền: ", fontSize = 14.sp, color = Color.Gray)
                PriceText(priceVnd = total, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(" • $payment", fontSize = 13.sp, color = Color.Gray)
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text("📍 Giao đến: $address", fontSize = 13.sp, color = Color.DarkGray)

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = Color.LightGray.copy(alpha = 0.5f))

            // Màn hình bếp: Làm nổi bật yêu cầu đặc biệt (Nền vàng, chữ đỏ đậm, icon cảnh báo)
            lines?.let { arr ->
                for (i in 0 until arr.length()) {
                    val line = arr.getJSONObject(i)
                    val name = line.optString("name")
                    val size = line.optString("size")
                    val qty = line.optInt("quantity", 1)
                    val note = line.optString("note")

                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Text("${qty}x ", fontWeight = FontWeight.Black, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
                            Text("$name ($size)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                        if (note.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFFFE082),
                                modifier = Modifier.fillMaxWidth().padding(start = 24.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFB71C1C), modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "⚠ YÊU CẦU BẾP: $note",
                                        color = Color(0xFFB71C1C),
                                        fontWeight = FontWeight.Black,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Action Buttons
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (status) {
                    "PENDING", "PLACED" -> {
                        Button(
                            onClick = { onAccept(id) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                        ) {
                            Text("Xác nhận", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onReject(id) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Red)
                        ) {
                            Text("Từ chối", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    "CONFIRMED" -> {
                        Button(
                            onClick = { onPack(id) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text("Đã đóng gói xong", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    "PACKED" -> {
                        Button(
                            onClick = { onDispatch(id) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                        ) {
                            Text("Gọi Shipper", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    "FINDING_DRIVER", "DRIVER_ARRIVED", "PICKED_UP", "DELIVERING" -> {
                        OutlinedButton(
                            onClick = { onNextStatus(id) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Cập nhật quá trình giao", fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}