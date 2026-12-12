package com.amuka.alarm.core.common

import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Renders ASCII digits using the CLDR digit set for the active locale
 * (Arabic-Indic ٠-٩ for ar, Extended ۰-۹ for ur). Latin-digit locales
 * are a fast identity path. Used for math problems and countdown text
 * so numbers read natively in every launch locale (REQ-141, T-1302).
 */
object LocalizedDigits {

    /** Digit set for [locale]: index i holds the glyph for digit i. */
    fun digitsFor(locale: Locale): CharArray {
        // CLDR digit sets are always 10 contiguous glyphs starting at zeroDigit.
        val zero = DecimalFormatSymbols.getInstance(locale).zeroDigit
        return CharArray(10) { i -> (zero.code + i).toChar() }
    }

    /** Maps ASCII 0-9 in [text] to [digits]. Identity when the set is ASCII. */
    fun localize(text: String, digits: CharArray): String {
        if (digits.size < 10) return text
        var foreign = false
        for (i in 0..9) if (digits[i] != '0' + i) { foreign = true; break }
        if (!foreign) return text
        val sb = StringBuilder(text.length)
        for (c in text) sb.append(if (c in '0'..'9') digits[c - '0'] else c)
        return sb.toString()
    }

    fun localize(text: String, locale: Locale): String =
        localize(text, digitsFor(locale))
}
