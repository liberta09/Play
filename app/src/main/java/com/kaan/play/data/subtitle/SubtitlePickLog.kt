package com.kaan.play.data.subtitle

/**
 * Altyazı seçiminin tek satırlık günlük metni (Android'siz; birim testli). Yalnızca kaynak türü, dil, listedeki sıra ve
 * neden yazılır; adres, dosya yolu, belirteç ve altyazı metni yazılmaz.
 */
object SubtitlePickLog {
    /** Seçimin nedeni. */
    enum class Reason(val label: String) {
        /** Bu içerikte senkron kaydı olan altyazı ([SubtitleSelection.pickSynced]). */
        Synced("pickSynced"),

        /** Bu içerik için hatırlanan dil. */
        Remembered("hatırlanan"),

        /** Varsayılan sıra ([SubtitleSelection.pickDefault]). */
        Default("pickDefault"),

        /** Kullanıcı seçti. */
        Manual("elle"),

        /** Otomatik eşitleme daha uyumlu altyazıya geçti. */
        AutoSync("otomatik-eşitleme"),
    }

    /** Kaynak türünün günlükteki adı. */
    fun kind(item: SubtitleItem): String = when (item) {
        is SubtitleItem.Embedded -> "gömülü"
        is SubtitleItem.External -> when (item.track.kind) {
            SubtitleKind.Source -> "eklenti"
            SubtitleKind.Online -> "internet"
            SubtitleKind.Local -> "dosya"
            SubtitleKind.Translated -> "çeviri"
        }
    }

    /** Ör. "altyazı seçimi: kaynak=internet dil=tr sıra=3/12 neden=pickDefault"; kapalıysa "altyazı seçimi: kapalı neden=elle". */
    fun line(item: SubtitleItem?, items: List<SubtitleItem>, reason: Reason): String {
        if (item == null) return "altyazı seçimi: kapalı neden=${reason.label}"
        val index = items.indexOf(item)
        val order = if (index >= 0) "${index + 1}/${items.size}" else "-/${items.size}"
        return "altyazı seçimi: kaynak=${kind(item)} dil=${item.language ?: "bilinmiyor"} sıra=$order neden=${reason.label}"
    }
}
