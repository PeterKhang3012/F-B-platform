package com.example.d2cplatform.data.model

// Danh mục nhóm món (vd: Món chính, Món thêm, Thức uống)
data class MenuCategory(
    val id: String = "",
    val name: String = "",
    val displayOrder: Int = 0
)