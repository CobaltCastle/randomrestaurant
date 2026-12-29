package com.randomrestaurant.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CuisineEmojiTest {
    @Test
    fun findsAnEmojiForCommonCuisines() {
        assertEquals("🌮", cuisineEmoji("Mexican"))
        assertEquals("🌮", cuisineEmoji("Tex-Mex"))
        assertEquals("🍕", cuisineEmoji(" pizza "))
        assertEquals("🍣", cuisineEmoji("Japanese"))
        assertEquals("🍔", cuisineEmoji("American"))
        assertEquals("🍟", cuisineEmoji("Fast Food"))
        assertEquals("🥩", cuisineEmoji("Steakhouse"))
    }

    @Test
    fun specificWordsWinOverGeneralOnes() {
        assertEquals("🍗", cuisineEmoji("American Chicken Wings"))
        assertEquals("🍖", cuisineEmoji("Barbecue"))
    }

    @Test
    fun shortWordsOnlyMatchWhole() {
        // "tea" isn't in "Team", nor "bar" in "Barnyard".
        assertNull(cuisineEmoji("Team Barnyard"))
        assertNull(cuisineEmoji("Fusion"))
        assertNull(cuisineEmoji(""))
    }
}
