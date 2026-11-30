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
            OptionItem(id = "sz_regular", name = "Tô thường", priceExtra = 0.0),
            OptionItem(id = "sz_large", name = "Tô lớn (+15.000đ)", priceExtra = 15000.0),
            OptionItem(id = "sz_special", name = "Tô đặc biệt (+25.000đ)", priceExtra = 25000.0)
        )
    )

    private val toppingOptionGroup = OptionGroup(
        id = "grp_topping",
        title = "Món ăn kèm tùy chọn (Chọn nhiều)",
        isRequired = false,
        options = listOf(
            OptionItem(id = "tp_cha", name = "Thêm chả cá", priceExtra = 10000.0),
            OptionItem(id = "tp_gio", name = "Thêm giò heo", priceExtra = 15000.0),
            OptionItem(id = "tp_mamtom", name = "Mắm tôm riêng", priceExtra = 5000.0),
            OptionItem(id = "tp_trung", name = "Trứng chần", priceExtra = 8000.0)
        )
    )

    private val mockMenu = listOf(
        MenuItem(
            id = "m1",
            name = "Bún Riêu Cua Trồng Đồng",
            description = "Bún riêu cua đồng thơm ngon, nước dùng đậm đà kèm riêu cua béo ngậy.",
            basePrice = 45000.0,
            category = "Món chính",
            imageUrl = "https://images.unsplash.com/photo-1596797038530-2c107229654b",
            isAvailable = true,
            optionGroups = listOf(sizeOptionGroup, toppingOptionGroup)
        ),
        MenuItem(
            id = "m2",
            name = "Bún Chả Cá Đà Nẵng",
            description = "Chả cá thác lác dai ngon, nước lèo ngọt thanh nấu từ xương cá tươi.",
            basePrice = 50000.0,
            category = "Món chính",
            imageUrl = "https://images.unsplash.com/photo-1569718212165-3a8278d5f624",
            isAvailable = true,
            optionGroups = listOf(sizeOptionGroup, toppingOptionGroup)
        ),
        MenuItem(
            id = "m3",
            name = "Chả Cá Chiên Thêm",
            description = "Dĩa chả cá chiên nóng hổi 5 miếng.",
            basePrice = 20000.0,
            category = "Món thêm",
            imageUrl = "",
            isAvailable = true,
            optionGroups = emptyList()
        ),
        MenuItem(
            id = "m4",
            name = "Giò Heo Hầm Mềm",
            description = "1 khoanh giò heo hầm măng giòn ngọt.",
            basePrice = 25000.0,
            category = "Món thêm",
            imageUrl = "",
            isAvailable = true,
            optionGroups = emptyList()
        ),
        MenuItem(
            id = "m5",
            name = "Trà Đào Cam Sả",
            description = "Trà đào mát lạnh giải nhiệt ngày nóng.",
            basePrice = 20000.0,
            category = "Thức uống",
            imageUrl = "",
            isAvailable = true,
            optionGroups = emptyList()
        ),
        MenuItem(
            id = "m6",
            name = "Nước Mía Tắc Mát Lạnh",
            description = "Nước mía nguyên chất thơm mùi tắc.",
            basePrice = 12000.0,
            category = "Thức uống",
            imageUrl = "",
            isAvailable = true,
            optionGroups = emptyList()
        )
    )

    private val menuState = MutableStateFlow(mockMenu)

    fun getMenu(): Flow<List<MenuItem>> = menuState

    fun getCategories(): List<String> = listOf("Tất cả", "Món chính", "Món thêm", "Thức uống")
}