package hr.senea.quitsmoking.ui.setup

import java.util.Currency
import java.util.Locale

data class CurrencyOption(val code: String, val name: String, val symbol: String)

// Currencies offered in setup: the most common first, then the rest by code. A curated list
// rather than Currency.getAvailableCurrencies(), which also returns historical ones (HRK, DEM…).
private val CURRENCY_CODES = listOf(
    "EUR", "USD", "GBP", "CHF",
    "AED", "ALL", "AUD", "BAM", "BGN", "BRL", "CAD", "CNY", "CZK", "DKK", "HKD", "HUF", "ILS",
    "INR", "ISK", "JPY", "KRW", "MKD", "MXN", "NOK", "NZD", "PLN", "RON", "RSD", "SEK", "SGD",
    "TRY", "UAH", "ZAR"
)

fun currencyOptions(locale: Locale = Locale.getDefault()): List<CurrencyOption> =
    CURRENCY_CODES.mapNotNull { code ->
        runCatching {
            val currency = Currency.getInstance(code)
            CurrencyOption(code, currency.getDisplayName(locale), currency.getSymbol(locale))
        }.getOrNull()
    }
