package com.randomrestaurant.app

/**
 * Emoji for words in a cuisine's name, most specific first: "Chicken Wings" is found before
 * "American". All of these exist on Android 8, the oldest version the app supports.
 */
private val emojiByWord: List<Pair<String, List<String>>> = listOf(
    "🍕" to listOf("pizza", "pizzeria"),
    "🍔" to listOf("burger", "hamburger", "cheeseburger"),
    "🌭" to listOf("dog", "dogs"),
    "🍣" to listOf("sushi", "japanese"),
    "🍜" to listOf("ramen", "noodle", "pho", "vietnamese", "thai", "asian"),
    "🥟" to listOf("dumpling", "dim"),
    "🍲" to listOf("pot", "soup", "stew", "korean", "ethiopian", "african"),
    "🥡" to listOf("chinese", "takeout", "szechuan", "sichuan", "cantonese"),
    "🍛" to listOf("curry", "indian", "pakistani", "nepalese"),
    "🌮" to listOf("taco", "mexican", "tex", "mex", "burrito", "taqueria"),
    "🥙" to listOf("greek", "gyro", "kebab", "mediterranean", "middle", "lebanese", "turkish", "falafel", "halal", "shawarma"),
    "🥘" to listOf("spanish", "tapas", "paella", "cajun", "creole"),
    "🍝" to listOf("italian", "pasta"),
    "🥐" to listOf("french", "bakery", "bistro", "pastry"),
    "🥨" to listOf("german", "pretzel"),
    "🍖" to listOf("bbq", "barbecue", "barbeque", "ribs"),
    "🥩" to listOf("steak", "brazilian", "grill"),
    "🍗" to listOf("chicken", "wing", "wings", "soul", "southern"),
    "🍤" to listOf("seafood", "fish", "shrimp", "oyster", "crab", "lobster"),
    "🥖" to listOf("sandwich", "sub", "subs", "deli", "bagel"),
    "🥗" to listOf("salad", "vegan", "vegetarian", "healthy"),
    "🥞" to listOf("breakfast", "brunch", "pancake", "diner"),
    "🍦" to listOf("cream", "gelato", "yogurt"),
    "🍰" to listOf("dessert", "cake"),
    "🍩" to listOf("donut", "doughnut"),
    "☕" to listOf("coffee", "cafe", "café", "tea"),
    "🍷" to listOf("wine", "winery"),
    "🍺" to listOf("bar", "pub", "brewery", "brewpub", "gastropub", "beer"),
    "🍟" to listOf("fast"),
    "🍔" to listOf("american"),
)

private val notLetters = Regex("[^\\p{L}]+")

/** An emoji that fits [cuisine], or null when none of its words are known. */
fun cuisineEmoji(cuisine: String): String? {
    val words = cuisine.lowercase().split(notLetters).filter { it.isNotEmpty() }
    return emojiByWord.firstOrNull { (_, known) ->
        // Longer words also match their endings, like "tacos" or "steakhouse".
        known.any { k -> words.any { it == k || (k.length >= 4 && it.startsWith(k)) } }
    }?.first
}
