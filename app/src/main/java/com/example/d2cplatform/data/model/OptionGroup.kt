package com.example.d2cplatform.data.model

data class OptionGroup(
    val id: String = "",
    val title: String = "",
    val isRequired: Boolean = false, // true: Chọn 1 (bắt buộc - Size), false: Chọn nhiều (Topping)
    val options: List<OptionItem> = emptyList()
)