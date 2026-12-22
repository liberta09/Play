package com.kaan.play.data.subtitle

import java.util.Locale

/**
 * "Tümü büyük harf" (Android'siz): Türkçe kurallarıyla büyük harf (i → İ, ı → I). Karakter karakter çevrilir ve
 * uzunluk korunur (çevirisi birden çok karakter olan harf, ör. ß, olduğu gibi kalır); böylece biçim aralıkları (span)
 * aynı konumlarda kalır.
 */
object SubtitleTextCase {

    private val TURKISH = Locale.forLanguageTag("tr")

    fun upper(text: String): String {
        if (text.isEmpty()) return text
        val out = CharArray(text.length)
        for (i in text.indices) {
            val c = text[i]
            val u = if (c.isSurrogate()) null else c.toString().uppercase(TURKISH)
            out[i] = if (u != null && u.length == 1) u[0] else c
        }
        return String(out)
    }
}
