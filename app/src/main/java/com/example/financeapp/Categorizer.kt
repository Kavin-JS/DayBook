package com.example.financeapp

/** Keyword based categoriser tuned for Indian bank statements (UPI / NEFT / IMPS narrations). */
object Categorizer {
    const val INVESTMENT = "Investment"

    /**
     * Short keywords must match a whole word ("ola", "vi"), longer ones only need to start a word
     * so that "UPI-SWIGGYLTD" still matches "swiggy". A leading "=" forces a whole-word match.
     */
    fun keywordRegex(keywords: List<String>): Regex? {
        val clean = keywords.map { it.trim() }.filter { it.removePrefix("=").length >= 2 }
        if (clean.isEmpty()) return null
        return Regex(
            clean.joinToString("|") { kw ->
                val whole = kw.startsWith("=")
                val word = kw.removePrefix("=")
                val e = Regex.escape(word)
                if (whole || word.length <= 3) "\\b$e\\b" else "\\b$e"
            },
            RegexOption.IGNORE_CASE
        )
    }

    /** Splits "mess, canteen" into keywords. */
    fun parseKeywords(text: String): List<String> =
        text.split(',', '\n', ';').map { it.trim().lowercase() }.filter { it.length >= 2 }.distinct()

    private class Rule(val category: String, keywords: List<String>) {
        val regex = keywordRegex(keywords)!!

        fun matches(text: String) = regex.containsMatchIn(text)
    }

    private val investmentRule = Rule(
        INVESTMENT,
        listOf(
            "zerodha", "groww", "upstox", "angel one", "angelone", "kite", "coin", "mutual fund",
            "sip", "nse", "bse", "cams", "kfin", "mf", "ppf", "nps", "demat", "smallcase",
            "indmoney", "iccl", "nsccl", "fixed deposit", "recurring deposit", "sovereign gold",
            "paytm money", "et money"
        )
    )

    private val creditRules = listOf(
        Rule("Salary", listOf("salary", "payroll", "stipend", "sal cr")),
        Rule("Interest", listOf("interest", "int pd", "int.pd")),
        Rule("Refund", listOf("refund", "reversal", "reversed", "cashback"))
    )

    private val expenseRules = listOf(
        Rule("Bank Charges", listOf("charges", "chrg", "penalty", "annual fee", "sms alert", "min bal", "gst")),
        Rule(
            "Food & Dining",
            listOf(
                "swiggy", "zomato", "restaurant", "cafe", "coffee", "starbucks", "dominos", "pizza",
                "mcdonald", "kfc", "burger", "biryani", "bakery", "canteen", "juice", "tea", "eatery",
                "food", "dhaba", "hotel", "canteen", "=mess", "tuck shop", "tuckshop", "snack",
                "tiffin", "cafeteria", "kitchen", "food court", "foodcourt", "refectory", "bhavan",
                "stall", "sweets", "icecream", "ice cream", "shawarma", "chaat", "paratha", "dosa", "idli"
            )
        ),
        Rule(
            "Groceries",
            listOf(
                "bigbasket", "blinkit", "zepto", "instamart", "grofers", "dmart", "reliance fresh",
                "supermarket", "grocer", "provision", "nature's basket", "more retail", "vegetable", "milk"
            )
        ),
        Rule(
            "Transport",
            listOf(
                "uber", "ola", "rapido", "irctc", "redbus", "metro", "fuel", "petrol", "diesel", "hpcl",
                "bpcl", "iocl", "indian oil", "fastag", "railway", "bus", "parking", "cab"
            )
        ),
        Rule("Travel", listOf("makemytrip", "goibibo", "cleartrip", "ixigo", "indigo", "air india", "vistara", "oyo", "airline")),
        Rule(
            "Shopping",
            listOf(
                "amazon", "flipkart", "myntra", "ajio", "meesho", "nykaa", "decathlon", "ikea", "croma",
                "reliance digital", "lifestyle", "westside", "max fashion", "shoppers stop", "pantaloons"
            )
        ),
        Rule(
            "Bills & Utilities",
            listOf(
                "electricity", "tneb", "tangedco", "bescom", "water", "gas", "broadband", "airtel", "jio",
                "vodafone", "vi", "bsnl", "recharge", "postpaid", "prepaid", "dth", "tata play", "act fibernet",
                "bill pay", "billdesk"
            )
        ),
        Rule(
            "Entertainment",
            listOf("netflix", "spotify", "prime video", "hotstar", "youtube", "bookmyshow", "pvr", "inox", "steam", "playstation", "gaming", "cinema", "movie")
        ),
        Rule("Health", listOf("pharmacy", "apollo", "medplus", "hospital", "clinic", "1mg", "pharmeasy", "netmeds", "diagnostic", "medical", "dental")),
        Rule("Education", listOf("tuition", "college", "university", "udemy", "coursera", "course", "exam", "school", "library", "stationery", "xerox")),
        Rule("Rent & Housing", listOf("rent", "housing", "maintenance", "landlord", "hostel fee", "hostel rent", "hostel due")),
        Rule("Insurance", listOf("insurance", "lic", "premium")),
        Rule("Cash Withdrawal", listOf("atm", "cash wdl", "cash withdrawal", "nfs"))
    )

    private val transferRegex = Regex("\\b(upi|neft|imps|rtgs)", RegexOption.IGNORE_CASE)

    /** Categories that can hold a spending budget. */
    val expenseCategories: List<String> = expenseRules.map { it.category } + listOf("Transfers", "Other")

    /** Categories offered in the "change category" picker. */
    val allCategories: List<String> =
        listOf(INVESTMENT) + expenseRules.map { it.category } +
            creditRules.map { it.category } + listOf("Income", "Transfers", "Other")

    private val noiseWords = setOf(
        "upi", "neft", "imps", "rtgs", "ach", "nach", "pos", "ecom", "cr", "dr", "p2m", "p2a", "p2p",
        "payment", "pay", "paid", "to", "from", "by", "via", "ref", "txn", "na", "debit", "credit",
        "transfer", "mob", "mobile", "bank", "ltd", "pvt", "the", "and", "for", "chq", "atm", "mandate",
        "autopay", "trf", "inb", "ibl", "ybl", "axl", "apl", "oksbi", "okaxis", "okicici", "okhdfcbank",
        "paytm", "hdfcbank", "icici", "sbi", "axisbank", "ptsbi", "pthdfc", "ptaxis", "yapl", "fbl",
        "kotak", "idfcfirst", "federal", "indus", "freecharge", "postbank", "cnrb", "boi", "unionbank",
        "hdfc", "sbin", "utib", "icic", "yesb", "kkbk", "barb", "punb", "mrch", "merchant", "collect"
    )

    /**
     * A short, stable key for who a payment went to, taken from the bank narration.
     * "UPI/P2M/4455/AMMA CANTEEN/okaxis" and "UPI-AMMA CANTEEN-q123@ybl-99" both give "amma canteen".
     * Returns "" when nothing usable is found.
     */
    fun merchantKey(description: String): String {
        val tokens = Regex("[a-z]+").findAll(description.lowercase())
            .map { it.value }
            .filter { it.length >= 3 && it !in noiseWords }
            .toList()
        val out = ArrayList<String>()
        for (t in tokens) {
            if (out.isEmpty() || out.last() != t) out.add(t)
            if (out.size == 2) break
        }
        return out.joinToString(" ")
    }

    /** These cannot be removed: investments drive the money totals, the other two are the fallbacks. */
    val REQUIRED: Set<String> = setOf(INVESTMENT, "Other", "Income")

    /** Not spending, so they never get a budget. */
    val NON_SPENDING: Set<String> = setOf(INVESTMENT, "Salary", "Interest", "Refund", "Income")

    /**
     * Order of precedence: learned payee rule, then the user's own category keywords,
     * then the built-in keywords. A removed built-in category falls back to Other or Income.
     */
    fun classify(
        description: String,
        type: TransactionType,
        rules: Map<String, String>,
        config: CategoryConfig = CategoryConfig.EMPTY
    ): Pair<String, Boolean> {
        val learned = rules[merchantKey(description)]
        if (learned != null && learned in config.activeSet) return learned to (learned == INVESTMENT)

        config.customMatch(description)?.let { return it to false }

        val (category, investment) = categorize(description, type)
        if (category in config.hidden) {
            return (if (type == TransactionType.CREDIT) "Income" else "Other") to false
        }
        return category to investment
    }

    /** @return category and whether it should be treated as an investment flow. */
    fun categorize(description: String, type: TransactionType): Pair<String, Boolean> {
        if (investmentRule.matches(description)) return INVESTMENT to true
        if (type == TransactionType.CREDIT) {
            val hit = creditRules.firstOrNull { it.matches(description) }
            return (hit?.category ?: "Income") to false
        }
        val hit = expenseRules.firstOrNull { it.matches(description) }
        if (hit != null) return hit.category to false
        if (transferRegex.containsMatchIn(description)) return "Transfers" to false
        return "Other" to false
    }
}

/** The user's category setup: their own categories (with optional keywords) and removed built-ins. */
class CategoryConfig(customDefs: List<Pair<String, String>>, val hidden: Set<String>) {
    val customNames: List<String> = customDefs.map { it.first }
    val keywordsByName: Map<String, String> = customDefs.toMap()

    private val customRules: List<Pair<String, Regex>> = customDefs.mapNotNull { (name, kw) ->
        Categorizer.keywordRegex(Categorizer.parseKeywords(kw))?.let { name to it }
    }

    /** Active categories in display order, with the user's own ones just before "Other". */
    val active: List<String> =
        Categorizer.allCategories.filter { it != "Other" && it !in hidden } +
            customNames.filter { it !in Categorizer.allCategories } + listOf("Other")

    val activeSet: Set<String> = active.toSet()

    /** Active categories that can hold a spending budget. */
    val expenseOptions: List<String> = active.filter { it !in Categorizer.NON_SPENDING }

    fun customMatch(description: String): String? =
        customRules.firstOrNull { it.second.containsMatchIn(description) }?.first

    fun matches(category: String, description: String): Boolean =
        customRules.any { it.first == category && it.second.containsMatchIn(description) }

    companion object {
        val EMPTY = CategoryConfig(emptyList(), emptySet())
    }
}
