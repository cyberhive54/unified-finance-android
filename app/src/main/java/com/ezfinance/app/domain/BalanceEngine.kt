package com.ezfinance.app.domain

/**
 * Kotlin port of src/lib/balance/index.ts. The parity contract is the golden
 * vectors in app/src/test/resources/balance-golden.json, generated from the web
 * engine by android/tools/generate-golden.mjs. Any mismatch fails the JVM tests.
 *
 * Sign conventions are the locked ones: 'in' adds, 'out' subtracts; a positive
 * contact/group balance means they owe you; currencies are never netted silently.
 */
object BalanceEngine {

    /**
     * Audit M8: settlement dust threshold follows the currency's minor unit —
     * zero-decimal currencies (JPY, KRW, VND, CLP) have no cents, so 0.01 is
     * meaningless there; half a minor unit is the smallest settleable grain.
     */
    fun settlementThreshold(currency: String): Double =
        if (currency.uppercase() in ZERO_DECIMAL_CURRENCIES) 0.5 else 0.01

    private val ZERO_DECIMAL_CURRENCIES = setOf("JPY", "KRW", "VND", "CLP")

    fun signedAmount(amount: Double, direction: String): Double =
        if (direction == "in") amount else -amount

    private fun isLive(deletedAt: String?): Boolean = deletedAt == null

    /**
     * Audit H4: currencies are never netted silently (module invariant above).
     * Callers must group by currency first; a mixed-currency input is a bug, not data.
     */
    private fun requireSingleCurrency(entries: List<LedgerEntry>, owner: String) {
        val currencies = entries.map { it.currency }.distinct()
        require(currencies.size <= 1) {
            "$owner cannot net multiple currencies (${currencies.sorted().joinToString(", ")}); group by currency first"
        }
    }

    fun computeAccountBalance(
        entries: List<LedgerEntry>,
        accountId: String,
        openingBalance: Double = 0.0,
    ): Double {
        val matching = entries.filter { it.accountId == accountId && isLive(it.deletedAt) }
        requireSingleCurrency(matching, "computeAccountBalance")
        var balance = openingBalance
        for (entry in matching) {
            balance += signedAmount(entry.amount, entry.direction)
        }
        return balance
    }

    fun computeContactBalance(entries: List<LedgerEntry>, contactId: String): Double {
        val matching = entries.filter { it.contactId == contactId && isLive(it.deletedAt) }
        requireSingleCurrency(matching, "computeContactBalance")
        var balance = 0.0
        for (entry in matching) {
            balance += signedAmount(entry.amount, entry.direction)
        }
        return balance
    }

    private fun resolveCurrency(
        expenses: List<SplitExpense>,
        shares: List<SplitShare>,
        settlements: List<Settlement>,
        explicitCurrency: String?,
    ): String? {
        if (explicitCurrency != null) return explicitCurrency

        val currencies = LinkedHashSet<String>()
        expenses.filter { isLive(it.deletedAt) }.forEach { currencies.add(it.currency) }
        shares.forEach { currencies.add(it.currency) }
        settlements.forEach { currencies.add(it.currency) }

        return when {
            currencies.isEmpty() -> null
            currencies.size > 1 -> throw IllegalArgumentException(
                "computeSplitNet cannot net multiple currencies (${currencies.sorted().joinToString(", ")}); pass an explicit currency",
            )
            else -> currencies.first()
        }
    }

    fun computeSplitNet(
        expenses: List<SplitExpense>,
        shares: List<SplitShare>,
        settlements: List<Settlement>,
        memberId: String,
        currency: String? = null,
    ): Double {
        val target = resolveCurrency(expenses, shares, settlements, currency) ?: return 0.0
        val deletedExpenseIds = expenses.filter { !isLive(it.deletedAt) }.map { it.id }.toSet()

        var net = 0.0
        for (share in shares) {
            if (share.currency != target) continue
            if (share.userId != memberId && share.contactId != memberId) continue
            if (share.splitExpenseId in deletedExpenseIds) continue
            net += (share.paidAmount ?: 0.0) - share.shareAmount
        }
        for (settlement in settlements) {
            if (settlement.currency != target) continue
            if (settlement.fromUserId == memberId) net += settlement.amount
            else if (settlement.toUserId == memberId) net -= settlement.amount
        }
        return net
    }

    fun simplifyDebts(balances: List<BalanceInput>): List<SimplifiedDebt> {
        val netsByCurrency = LinkedHashMap<String, MutableMap<String, Double>>()
        for (balance in balances) {
            val nets = netsByCurrency.getOrPut(balance.currency) { LinkedHashMap() }
            when (balance) {
                is BalanceInput.Net -> nets[balance.userId] = (nets[balance.userId] ?: 0.0) + balance.amount
                is BalanceInput.Pairwise -> {
                    nets[balance.fromUserId] = (nets[balance.fromUserId] ?: 0.0) - balance.amount
                    nets[balance.toUserId] = (nets[balance.toUserId] ?: 0.0) + balance.amount
                }
            }
        }

        val suggestions = mutableListOf<SimplifiedDebt>()
        for (currency in netsByCurrency.keys.sorted()) {
            val threshold = settlementThreshold(currency)
            val nets = netsByCurrency[currency] ?: continue
            val debtors = nets.filter { it.value < -threshold }
                .map { it.key to roundMoney(-it.value) }
                .filter { it.second > threshold }
                .sortedWith(compareByDescending<Pair<String, Double>> { it.second }.thenBy { it.first })
                .toMutableList()
            val creditors = nets.filter { it.value > threshold }
                .map { it.key to roundMoney(it.value) }
                .filter { it.second > threshold }
                .sortedWith(compareByDescending<Pair<String, Double>> { it.second }.thenBy { it.first })
                .toMutableList()

            var d = 0
            var c = 0
            while (d < debtors.size && c < creditors.size) {
                val debtor = debtors[d]
                val creditor = creditors[c]
                val payment = roundMoney(minOf(debtor.second, creditor.second))
                if (payment > threshold) {
                    suggestions += SimplifiedDebt(debtor.first, creditor.first, payment, currency)
                }
                debtors[d] = debtor.first to roundMoney(debtor.second - payment)
                creditors[c] = creditor.first to roundMoney(creditor.second - payment)
                if (debtors[d].second <= threshold) d++
                if (creditors[c].second <= threshold) c++
            }
        }
        return suggestions
    }

    private fun rateFor(currency: String, rates: Map<String, RateSnapshot>): RateSnapshot {
        if (currency == "USD" && rates[currency] == null) {
            return RateSnapshot(1.0, "", false)
        }
        return rates[currency] ?: throw IllegalArgumentException("Missing historical exchange rate for $currency")
    }

    fun convertToDisplay(
        amountByCurrency: Map<String, Double>,
        rates: Map<String, RateSnapshot>,
        displayCurrency: String,
    ): DisplayConversion {
        var totalUsd = 0.0
        var estimated = false
        for ((currency, amount) in amountByCurrency) {
            if (!amount.isFinite() || amount == 0.0) continue
            val rate = rateFor(currency, rates)
            totalUsd += amount / rate.rateToUsd
            estimated = estimated || rate.estimated
        }
        val displayRate = rateFor(displayCurrency, rates)
        return DisplayConversion(totalUsd * displayRate.rateToUsd, estimated || displayRate.estimated)
    }

    fun groupBalancesByCurrency(entries: List<LedgerEntry>): Map<String, Double> {
        val totals = LinkedHashMap<String, Double>()
        for (entry in entries) {
            if (!isLive(entry.deletedAt)) continue
            totals[entry.currency] = (totals[entry.currency] ?: 0.0) + signedAmount(entry.amount, entry.direction)
        }
        return totals
    }
}
