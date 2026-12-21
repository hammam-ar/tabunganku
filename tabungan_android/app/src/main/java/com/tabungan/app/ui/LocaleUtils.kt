package com.tabungan.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.Collator
import java.util.Locale

fun currentAppLocale(): Locale = Locale.getDefault()

object CurrencySymbolState {
    var current by mutableStateOf("Rp")
}

fun <T> List<T>.sortedAlphabetically(
    localeTag: String,
    selector: (T) -> String
): List<T> {
    val collator = Collator.getInstance(Locale.forLanguageTag(localeTag))
    collator.strength = Collator.PRIMARY
    return sortedWith { first, second ->
        collator.compare(selector(first), selector(second))
    }
}
