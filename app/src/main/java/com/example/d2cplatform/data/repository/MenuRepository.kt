package com.example.d2cplatform.data.repository

import com.example.d2cplatform.data.model.MenuItem
import com.example.d2cplatform.data.model.OptionGroup
import com.example.d2cplatform.data.model.OptionItem
import com.example.d2cplatform.data.model.CartItem
import com.example.d2cplatform.data.remote.StoreApi
import com.example.d2cplatform.data.remote.ApiError
import org.json.JSONException
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class MenuRepository {

    private val sizeOptionGroup = OptionGroup(
        id = "grp_size",
        title = "Kích cỡ phần ăn (Bắt buộc chọn 1)",
        isRequired = true,
        options = listOf(
            OptionItem(id = "sz_regular", name = "Tô thường", priceExtra = 0L),
            OptionItem(id = "sz_large", name = "Tô lớn (+15.000đ)", priceExtra = 15000L),
            OptionItem(id = "sz_special", name = "Tô đặc biệt (+25.000đ)", priceExtra = 25000L)
        )
    )

    private val toppingOptionGroup = OptionGroup(
        id = "grp_topping",
        title = "Món ăn kèm tùy chọn (Chọn nhiều)",
        isRequired = false,
        options = listOf(
            OptionItem(id = "tp_cha", name = "Thêm chả cá", priceExtra = 10000L),
            OptionItem(id = "tp_gio", name = "Thêm giò heo", priceExtra = 15000L),
            OptionItem(id = "tp_mamtom", name = "Mắm tôm riêng", priceExtra = 5000L),
            OptionItem(id = "tp_trung", name = "Trứng chần", priceExtra = 8000L)
        )
    )

    private val mockMenu = listOf(
        MenuItem(
            id = "m1",
            name = "Bún Riêu Cua Trống Đồng",
            description = "Bún riêu cua đồng thơm ngon, nước dùng đậm đà kèm riêu cua béo ngậy.",
            basePrice = 45000L,
            category = "Món chính",
            imageUrl = "https://images.unsplash.com/photo-1555126634-323283e090fa?w=400&q=80",
            isAvailable = true,
            optionGroups = listOf(sizeOptionGroup, toppingOptionGroup)
        ),
        MenuItem(
            id = "m2",
            name = "Bún Chả Cá Đà Nẵng",
            description = "Chả cá thác lác dai ngon, nước lèo ngọt thanh nấu từ xương cá tươi.",
            basePrice = 50000L,
            category = "Món chính",
            imageUrl = "https://images.unsplash.com/photo-1585032226651-759b368d7246?w=400&q=80", // Fixed Bún chả cá
            isAvailable = true,
            optionGroups = listOf(sizeOptionGroup, toppingOptionGroup)
        ),
        MenuItem(
            id = "m3",
            name = "Chả Cá Chiên Thêm",
            description = "Dĩa chả cá chiên nóng hổi 5 miếng.",
            basePrice = 20000L,
            category = "Món thêm",
            imageUrl = "https://images.unsplash.com/photo-1565557623262-b51c2513a641?w=400&q=80",
            isAvailable = true,
            optionGroups = emptyList()
        ),
        MenuItem(
            id = "m4",
            name = "Giò Heo Hầm Mềm",
            description = "1 khoanh giò heo hầm măng giòn ngọt.",
            basePrice = 25000L,
            category = "Món thêm",
            imageUrl = "https://images.unsplash.com/photo-1514516872591-6c2e391bb328?w=400&q=80", // Fixed Giò heo
            isAvailable = true,
            optionGroups = emptyList()
        ),
        MenuItem(
            id = "m5",
            name = "Trà Đào Cam Sả",
            description = "Trà đào mát lạnh giải nhiệt ngày nóng.",
            basePrice = 20000L,
            category = "Thức uống",
            imageUrl = "https://images.unsplash.com/photo-1556679343-c7306c1976bc?w=400&q=80",
            isAvailable = true,
            optionGroups = emptyList()
        ),
        MenuItem(
            id = "m6",
            name = "Nước Mía Tắc Mát Lạnh",
            description = "Nước mía nguyên chất thơm mùi tắc.",
            basePrice = 12000L,
            category = "Thức uống",
            imageUrl = "https://images.unsplash.com/photo-1622240506921-042a4e71c172?w=400&q=80",
            isAvailable = true,
            optionGroups = emptyList()
        )
    )

    private val api = StoreApi()
    private val refreshLock = Mutex()
    private val menuState = MutableStateFlow<List<MenuItem>>(emptyList())
    private val categoriesState = MutableStateFlow<List<String>>(emptyList())
    private val statusState = MutableStateFlow<String?>("Đang tải thực đơn…")
    private var connectedBefore = false

    val categories = categoriesState.asStateFlow()
    val status = statusState.asStateFlow()

    fun getMenu(): Flow<List<MenuItem>> = menuState

    // Returns whether checkout should use the connected store instead of the local demo.
    suspend fun refresh(): Boolean = refreshLock.withLock {
        try {
            val menu = api.menu()
            connectedBefore = true
            categoriesState.value = menu.categories
            menuState.value = menu.items
            statusState.value = if (menu.items.isEmpty()) "Quán chưa có món trong thực đơn" else null
            true
        } catch (error: IOException) {
            statusState.value = if (connectedBefore) "Mất kết nối máy chủ. Đang hiển thị thực đơn đã tải."
                else "Đang hiển thị thực đơn mẫu vì chưa kết nối máy chủ."
            if (connectedBefore) throw error
            menuState.value = mockMenu
            categoriesState.value = mockMenu.map { it.category }.distinct()
            false
        } catch (error: ApiError) {
            statusState.value = "Không tải được thực đơn từ máy chủ."
            throw error
        } catch (error: JSONException) {
            statusState.value = "Dữ liệu thực đơn từ máy chủ không hợp lệ."
            throw error
        }
    }

    fun checkCart(cart: List<CartItem>) {
        val menu = menuState.value.associateBy { it.id }
        for (line in cart) {
            val item = menu[line.menuItemId]
            val sizeGroup = item?.optionGroups?.firstOrNull { it.isRequired }
            val sizes = sizeGroup?.options.orEmpty()
            val toppings = item?.optionGroups?.firstOrNull { !it.isRequired }?.options.orEmpty()
            require(item?.isAvailable == true && item.basePrice == line.basePrice &&
                (sizeGroup == null || line.selectedSize in sizes) &&
                line.selectedToppings.all { it in toppings }) {
                "${line.menuItemName} đã đổi giá hoặc không còn lựa chọn đã chọn. Vui lòng cập nhật giỏ hàng."
            }
        }
    }
}
