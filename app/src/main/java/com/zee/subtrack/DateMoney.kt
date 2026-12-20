package com.zee.subtrack

import java.text.NumberFormat
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

fun dayStart(millis: Long): Long = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
fun todayMillis(): Long = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
fun addBillingMonths(baseMillis: Long, months: Int, billingDay: Int): Long {
    val base = Instant.ofEpochMilli(baseMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    val target = YearMonth.from(base).plusMonths(months.toLong())
    val day = billingDay.coerceIn(1, target.lengthOfMonth())
    return target.atDay(day).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
}
fun formatDate(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.US))
fun formatMoney(amount: Long, currency: String = "NGN"): String {
    val locale = if (currency == "NGN") Locale("en", "NG") else Locale.US
    return try { NumberFormat.getCurrencyInstance(locale).apply { this.currency = java.util.Currency.getInstance(currency) }.format(amount / 100.0) }
    catch (_: Exception) { "${currency} ${(amount / 100.0)}" }
}
