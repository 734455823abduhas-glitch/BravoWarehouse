package com.bravo.warehouse.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DateTimeUtils {

    private val numberFormat = DecimalFormat(
        "#,##0.###",
        DecimalFormatSymbols(Locale.US)
    )

    fun formatQty(value: Double): String {
        if (!value.isFinite()) return "0"
        return numberFormat.format(value)
    }

    fun formatCurrency(value: Double, currencySymbol: String): String {
        if (!value.isFinite()) return "0 $currencySymbol"
        val formatted = DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.US)).format(value)
        return "$formatted $currencySymbol"
    }

    fun formatDate(timestamp: Long, dateFormat: String = "dd/MM/yyyy"): String {
        val pattern = when (dateFormat) {
            "yyyy-MM-dd" -> "yyyy-MM-dd"
            "dd-MM-yyyy" -> "dd-MM-yyyy"
            else -> "dd/MM/yyyy"
        }
        return SimpleDateFormat(pattern, Locale.US).format(Date(timestamp))
    }

    fun formatTime(timestamp: Long, timeFormat: String = "24"): String {
        val pattern = if (timeFormat == "12") "hh:mm a" else "HH:mm"
        return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestamp))
    }

    fun formatDateTime(
        timestamp: Long,
        dateFormat: String = "dd/MM/yyyy",
        timeFormat: String = "24"
    ): String = "${formatDate(timestamp, dateFormat)} - ${formatTime(timestamp, timeFormat)}"
}
