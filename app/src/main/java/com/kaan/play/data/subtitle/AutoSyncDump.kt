package com.kaan.play.data.subtitle

import java.util.Locale

/**
 * Otomatik eşitlemenin teşhis dökümü (yalnızca debug derlemede dosyaya yazılır; çağıran `BuildConfig.DEBUG` ile korur).
 * İçerik yalnızca sayıdır: konuşma dilimlerinin ölçüleri, altyazı satırlarının başlangıç/bitiş zamanları, oynatma konumu,
 * kullanılan senkron ve karar. Ham ses, altyazı metni, adres ve dosya yolu **yazılmaz**.
 */
object AutoSyncDump {
    const val VERSION = 1

    fun json(
        bins: List<SpeechBin>,
        cues: List<SubtitleCue>,
        positionMs: Long,
        sync: SubtitleSync,
        language: String?,
        decision: AutoSyncDecision?,
        createdAtMs: Long,
    ): String = buildString {
        append("{\"version\":").append(VERSION)
        append(",\"createdAtMs\":").append(createdAtMs)
        append(",\"positionMs\":").append(positionMs)
        append(",\"syncOffsetMs\":").append(sync.offsetMs)
        append(",\"syncRate\":").append(num(sync.rate))
        append(",\"language\":").append(language?.filter { it.isLetterOrDigit() || it == '-' }?.take(12)?.let { "\"$it\"" } ?: "null")
        append(",\"decision\":")
        if (decision == null) {
            append("null")
        } else {
            append("{\"verdict\":\"").append(decision.verdict.name).append('"')
            append(",\"offsetMs\":").append(decision.sync?.offsetMs ?: "null")
            append(",\"rate\":").append(decision.sync?.rate?.let { num(it) } ?: "null")
            append(",\"score\":").append(num(decision.score))
            append(",\"z\":").append(num(decision.zScore))
            append(",\"ratio\":").append(num(decision.ratio))
            append('}')
        }
        append(",\"cues\":[")
        cues.forEachIndexed { i, c ->
            if (i > 0) append(',')
            append('[').append(c.startMs).append(',').append(c.endMs).append(']')
        }
        append("],\"bins\":[")
        bins.forEachIndexed { i, b ->
            if (i > 0) append(',')
            append('[').append(b.index).append(',').append(num(b.band)).append(',').append(num(b.total))
            append(',').append(num(b.low)).append(',').append(num(b.high)).append(",[")
            b.sub.forEachIndexed { j, v -> if (j > 0) append(','); append(num(v)) }
            append("]]")
        }
        append("]}")
    }

    private fun num(v: Double): String = if (v.isFinite()) String.format(Locale.ROOT, "%.6g", v) else "0"

    private fun num(v: Float): String = num(v.toDouble())
}
