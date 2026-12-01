package com.example.d2cplatform.data.model

internal fun findCartIssues(cart: List<CartItem>, menu: List<MenuItem>): Map<String, List<String>> {
    val byId = menu.associateBy(MenuItem::id)
    return buildMap {
        for (line in cart) {
            val issues = validateLine(line, byId[line.menuItemId])
            if (issues.isNotEmpty()) put(line.cartItemId, issues)
        }
    }
}

private fun validateLine(line: CartItem, item: MenuItem?): List<String> {
    if (item == null) return listOf("Món đã bị gỡ khỏi thực đơn. Hãy xóa dòng này.")
    if (!item.isAvailable) return listOf("Món đang hết hàng. Hãy xóa dòng này hoặc chờ quán mở bán lại.")

    val sizeGroup = item.optionGroups.firstOrNull { it.isRequired }
    val toppings = item.optionGroups.firstOrNull { !it.isRequired }?.options.orEmpty()
    val savedSize = line.selectedSize
    // Room stores the size name and price. Old and current cart rows can have a placeholder ID.
    val size = savedSize?.let { saved -> sizeGroup?.options?.find { it.name == saved.name } }
    val selectedToppings = line.selectedToppings.map { saved -> toppings.find { it.name == saved.name } }
    val issues = buildList {
        if (savedSize != null && size == null) add("Size “${savedSize.name}” không còn. Hãy chọn lại size.")
        if (savedSize == null && sizeGroup != null) add("Món cần chọn size. Hãy chọn lại món.")
        line.selectedToppings.zip(selectedToppings).forEach { (saved, current) ->
            when {
                current == null -> add("Topping “${saved.name}” đã bị gỡ. Hãy chọn lại topping.")
                !current.isAvailable -> add("Topping “${saved.name}” đang hết hàng. Hãy chọn lại topping.")
            }
        }
    }
    if (issues.isNotEmpty()) return issues

    val unitPrice = item.basePrice + (size?.priceExtra ?: 0L) + selectedToppings.filterNotNull().sumOf { it.priceExtra }
    return if (unitPrice != line.unitPrice) {
        listOf("Giá đã đổi từ ${line.unitPrice}đ thành ${unitPrice}đ mỗi phần. Hãy chọn lại món để xác nhận giá mới.")
    } else emptyList()
}
