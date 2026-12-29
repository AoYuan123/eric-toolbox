package com.eric.toolbox.modules.meal

import org.junit.Assert.assertEquals
import org.junit.Test

class ShoppingListTest {
    @Test
    fun combinesQuantitiesAcrossRecipesAndPortions() {
        val soup = Recipe("soup", "蛋花汤", "汤类", 10, "", "鸡蛋 2个、姜 2片、盐 少许", "")
        val main = Recipe("main", "番茄炒蛋", "荤菜", 10, "", "鸡蛋 3个、盐 少许", "")
        val list = shoppingList(listOf(soup, main), mapOf("soup" to 1, "main" to 2), 3)
        assertEquals(mapOf("鸡蛋" to "12个", "姜" to "3片", "盐" to "少许"), list)
    }
}
