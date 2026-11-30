package com.example.d2cplatform.data.repository

import com.example.d2cplatform.data.model.MenuItem
import com.example.d2cplatform.data.model.OptionGroup
import com.example.d2cplatform.data.model.OptionItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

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

    private val menuState = MutableStateFlow(mockMenu)

    fun getMenu(): Flow<List<MenuItem>> = menuState

    fun getCategories(): List<String> = listOf("Tất cả", "Món chính", "Món thêm", "Thức uống")
}