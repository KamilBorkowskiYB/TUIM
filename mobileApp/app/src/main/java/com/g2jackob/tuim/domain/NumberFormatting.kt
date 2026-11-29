package com.g2jackob.tuim.domain

import java.text.NumberFormat
import java.util.Locale

object NumberFormatting {
    fun quantity(value: Double, locale: Locale = Locale.getDefault()): String =
        format(value, maximumFractionDigits = 3, locale = locale)

    fun price(value: Double, locale: Locale = Locale.getDefault()): String =
        format(value, maximumFractionDigits = 2, locale = locale)

    private fun format(value: Double, maximumFractionDigits: Int, locale: Locale): String =
        NumberFormat.getNumberInstance(locale).apply {
            isGroupingUsed = false
            minimumFractionDigits = 0
            this.maximumFractionDigits = maximumFractionDigits
        }.format(value)
}
