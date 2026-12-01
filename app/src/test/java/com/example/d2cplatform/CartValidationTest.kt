package com.example.d2cplatform

import com.example.d2cplatform.data.local.CartEntity
import com.example.d2cplatform.data.model.CartItem
import com.example.d2cplatform.data.model.MenuItem
import com.example.d2cplatform.data.model.OptionGroup
import com.example.d2cplatform.data.model.OptionItem
import com.example.d2cplatform.data.model.findCartIssues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CartValidationTest {
    private val size = OptionItem("menu:sizes:Lớn", "Lớn", 10000)
    private val topping = OptionItem("menu:toppings:Chả", "Chả", 5000)
    private val menu = MenuItem(id = "menu", name = "Bún riêu", basePrice = 45000,
        optionGroups = listOf(OptionGroup("sizes", isRequired = true, options = listOf(size)),
            OptionGroup("toppings", options = listOf(topping))))
    private val line = CartItem(cartItemId = "line-1", menuItemId = menu.id, menuItemName = menu.name,
        basePrice = menu.basePrice, selectedSize = size, selectedToppings = listOf(topping))

    @Test
    fun keepsUnchangedSizeAfterRoomRoundTrip() {
        val restored = CartEntity.fromCartItem(line).toCartItem()
        assertEquals("size", restored.selectedSize?.id)
        assertTrue(findCartIssues(listOf(restored), listOf(menu)).isEmpty())
    }

    @Test
    fun distinguishesRemovedItemFromOutOfStock() {
        assertTrue(warning(emptyList()).single().contains("bị gỡ khỏi thực đơn"))
        assertTrue(warning(listOf(menu.copy(isAvailable = false))).single().contains("hết hàng"))
    }

    @Test
    fun identifiesMissingSizeAndToppingOnSameLine() {
        val changed = menu.copy(optionGroups = listOf(OptionGroup("sizes", isRequired = true)))
        val issues = warning(listOf(changed))
        assertEquals(2, issues.size)
        assertTrue(issues.first().contains("Size “Lớn”"))
        assertTrue(issues.last().contains("Topping “Chả”"))
    }

    @Test
    fun distinguishesOutOfStockToppingFromRemovedTopping() {
        val changed = menu.copy(optionGroups = listOf(
            OptionGroup("sizes", isRequired = true, options = listOf(size)),
            OptionGroup("toppings", options = listOf(topping.copy(isAvailable = false)))
        ))
        assertTrue(warning(listOf(changed)).single().contains("Topping “Chả” đang hết hàng"))
        assertTrue(warning(listOf(menu.copy(optionGroups = menu.optionGroups.take(1))))
            .single().contains("Topping “Chả” đã bị gỡ"))
    }

    @Test
    fun identifiesMissingRequiredSize() {
        assertTrue(findCartIssues(listOf(line.copy(selectedSize = null)), listOf(menu))
            .getValue(line.cartItemId).single().contains("cần chọn size"))
    }

    @Test
    fun reportsNewUnitPriceWhenOnlySurchargeChanges() {
        val changed = menu.copy(optionGroups = listOf(
            OptionGroup("sizes", isRequired = true, options = listOf(size.copy(priceExtra = 12000))),
            OptionGroup("toppings", options = listOf(topping))
        ))
        assertTrue(warning(listOf(changed)).single().contains("60000đ thành 62000đ"))
    }

    private fun warning(items: List<MenuItem>): List<String> =
        findCartIssues(listOf(line), items).getValue(line.cartItemId)
}
