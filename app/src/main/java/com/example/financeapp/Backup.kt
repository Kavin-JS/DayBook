package com.example.financeapp

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Plain JSON backup of transactions, payee rules and budgets. Not encrypted. */
object Backup {
    class Data(
        val transactions: List<Transaction>,
        val rules: List<MerchantRule>,
        val budgets: List<Budget>,
        val customCategories: List<CustomCategory> = emptyList(),
        val hiddenCategories: List<HiddenCategory> = emptyList(),
        val goals: List<Goal> = emptyList()
    )

    fun build(
        transactions: List<Transaction>,
        rules: List<MerchantRule>,
        budgets: List<Budget>,
        customCategories: List<CustomCategory> = emptyList(),
        hiddenCategories: List<HiddenCategory> = emptyList(),
        goals: List<Goal> = emptyList()
    ): String {
        val root = JSONObject()
        root.put("app", "FinanceApp")
        root.put("version", 1)

        val tx = JSONArray()
        for (t in transactions) {
            val o = JSONObject()
            o.put("date", t.date)
            o.put("description", t.description)
            o.put("amount", t.amount)
            o.put("type", t.type.name)
            o.put("category", t.category)
            o.put("isInvestment", t.isInvestment)
            o.put("seq", t.seq)
            o.put("note", t.note)
            tx.put(o)
        }
        root.put("transactions", tx)

        val ru = JSONArray()
        for (r in rules) {
            val o = JSONObject()
            o.put("key", r.key)
            o.put("category", r.category)
            ru.put(o)
        }
        root.put("rules", ru)

        val bu = JSONArray()
        for (b in budgets) {
            val o = JSONObject()
            o.put("category", b.category)
            o.put("limit", b.monthlyLimit)
            bu.put(o)
        }
        root.put("budgets", bu)

        val cu = JSONArray()
        for (c in customCategories) {
            val o = JSONObject()
            o.put("name", c.name)
            o.put("keywords", c.keywords)
            cu.put(o)
        }
        root.put("customCategories", cu)

        val hi = JSONArray()
        for (h in hiddenCategories) hi.put(h.name)
        root.put("hiddenCategories", hi)

        val go = JSONArray()
        for (g in goals) {
            val o = JSONObject()
            o.put("name", g.name)
            o.put("target", g.target)
            o.put("saved", g.saved)
            if (g.deadline != null) o.put("deadline", g.deadline)
            go.put(o)
        }
        root.put("goals", go)
        return root.toString()
    }

    fun parse(text: String): Data {
        val root = try {
            JSONObject(text)
        } catch (e: JSONException) {
            throw StatementException("That file is not a FinanceApp backup.")
        }
        if (root.optString("app") != "FinanceApp") {
            throw StatementException("That file is not a FinanceApp backup.")
        }

        val transactions = ArrayList<Transaction>()
        val tx = root.optJSONArray("transactions") ?: JSONArray()
        for (i in 0 until tx.length()) {
            val o = tx.optJSONObject(i) ?: continue
            val type = try {
                TransactionType.valueOf(o.optString("type"))
            } catch (e: IllegalArgumentException) {
                continue
            }
            val description = o.optString("description")
            if (description.isEmpty()) continue
            transactions.add(
                Transaction(
                    date = o.optLong("date"),
                    description = description,
                    amount = o.optDouble("amount"),
                    type = type,
                    category = o.optString("category", "Other"),
                    isInvestment = o.optBoolean("isInvestment", false),
                    seq = o.optInt("seq", 0),
                    note = o.optString("note", "")
                )
            )
        }

        val rules = ArrayList<MerchantRule>()
        val ru = root.optJSONArray("rules") ?: JSONArray()
        for (i in 0 until ru.length()) {
            val o = ru.optJSONObject(i) ?: continue
            val key = o.optString("key")
            val category = o.optString("category")
            if (key.isNotEmpty() && category.isNotEmpty()) rules.add(MerchantRule(key, category))
        }

        val budgets = ArrayList<Budget>()
        val bu = root.optJSONArray("budgets") ?: JSONArray()
        for (i in 0 until bu.length()) {
            val o = bu.optJSONObject(i) ?: continue
            val category = o.optString("category")
            val limit = o.optDouble("limit")
            if (category.isNotEmpty() && limit > 0) budgets.add(Budget(category, limit))
        }

        val custom = ArrayList<CustomCategory>()
        val cu = root.optJSONArray("customCategories") ?: JSONArray()
        for (i in 0 until cu.length()) {
            val o = cu.optJSONObject(i) ?: continue
            val name = o.optString("name")
            if (name.isNotEmpty()) custom.add(CustomCategory(name, o.optString("keywords")))
        }

        val hidden = ArrayList<HiddenCategory>()
        val hi = root.optJSONArray("hiddenCategories") ?: JSONArray()
        for (i in 0 until hi.length()) {
            val name = hi.optString(i)
            if (name.isNotEmpty() && name !in Categorizer.REQUIRED) hidden.add(HiddenCategory(name))
        }

        val goals = ArrayList<Goal>()
        val go = root.optJSONArray("goals") ?: JSONArray()
        for (i in 0 until go.length()) {
            val o = go.optJSONObject(i) ?: continue
            val name = o.optString("name")
            val target = o.optDouble("target")
            if (name.isEmpty() || !(target > 0)) continue
            goals.add(
                Goal(
                    name = name,
                    target = target,
                    saved = o.optDouble("saved", 0.0).let { if (it.isNaN()) 0.0 else it },
                    deadline = if (o.has("deadline")) o.optLong("deadline") else null
                )
            )
        }
        return Data(transactions, rules, budgets, custom, hidden, goals)
    }
}
