package com.example.domain

/**
 * Pure 100% offline keyword-to-category matcher for instant category suggestions while typing a note.
 */
object AutoCategoryMatcher {

    private val keywordRules: List<Pair<String, List<String>>> = listOf(
        "food" to listOf(
            "chai", "tea", "coffee", "cafe", "breakfast", "lunch", "dinner", "snack",
            "zomato", "swiggy", "blinkit", "zepto", "instamart", "bigbasket", "grocery",
            "groceries", "milk", "mess", "canteen", "tiffin", "biryani", "pizza", "burger",
            "restaurant", "bakery", "fruit", "veg", "sabzi", "maggi", "dosa", "idli", "thali"
        ),
        "entertainment" to listOf(
            "movie", "cinema", "pvr", "inox", "bookmyshow", "game", "steam", "concert",
            "trip", "outing", "party", "club", "bowling", "turf"
        ),
        "transport" to listOf(
            "uber", "ola", "rapido", "auto", "rickshaw", "cab", "taxi", "metro", "bus",
            "train", "irctc", "flight", "petrol", "diesel", "fuel", "parking", "toll",
            "commute", "ticket", "pass"
        ),
        "rent" to listOf(
            "rent", "hostel", "pg", "flat", "room", "deposit", "maintenance", "broker", "landlord"
        ),
        "bills" to listOf(
            "wifi", "broadband", "internet", "jio", "airtel", "vi", "bsnl", "recharge",
            "mobile", "electricity", "power", "water", "gas", "cylinder", "lpg", "dth",
            "bill", "emi", "subscription", "icloud", "youtube", "spotify", "netflix"
        ),
        "shopping" to listOf(
            "amazon", "flipkart", "myntra", "ajio", "meesho", "nykaa", "clothes", "shirt",
            "shoes", "jeans", "shopping", "mall", "electronics", "charger", "earphones", "book"
        ),
        "health" to listOf(
            "pharmacy", "medical", "medicine", "med", "doctor", "clinic", "hospital",
            "apollo", "1mg", "pharmeasy", "lab", "test", "gym", "protein", "health", "dental"
        )
    )

    fun suggestCategoryId(
        note: String,
        categories: List<CategoryInfo>
    ): Long? {
        val clean = note.trim().lowercase()
        if (clean.length < 2 || categories.isEmpty()) return null

        val tokens = clean.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.toSet()

        // 1. Direct match against user's category names
        categories.firstOrNull { cat ->
            val catLower = cat.name.trim().lowercase()
            catLower.isNotEmpty() && (catLower in tokens || clean.contains(catLower))
        }?.let { return it.id }

        // 2. Match everyday keywords to standard category names
        for ((targetCategoryKey, keywords) in keywordRules) {
            val matchedKeyword = keywords.any { kw ->
                kw in tokens || (kw.length >= 4 && clean.contains(kw))
            }
            if (matchedKeyword) {
                val matchingCat = categories.firstOrNull { cat ->
                    cat.name.trim().lowercase().contains(targetCategoryKey)
                }
                if (matchingCat != null) return matchingCat.id
            }
        }

        return null
    }
}
