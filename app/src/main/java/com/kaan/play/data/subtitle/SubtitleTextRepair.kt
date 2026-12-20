package com.kaan.play.data.subtitle

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/**
 * Bozuk Türkçe altyazılar için iki saf (Android'siz) yardımcı; [SubtitleCharset] kullanır:
 *
 * - **Karışık UTF-8:** dosyanın çoğu UTF-8, birkaç satırı eski kod sayfasıyla (ör. windows-1254) yazılmış. Katı UTF-8
 *   çözümü tek bozuk satır yüzünden bütün dosyayı eski kod sayfasına düşürüyor, UTF-8 satırlar "ÅŸ" gibi çıkıyordu.
 * - **Çift kodlama:** UTF-8 metin bir kez windows-1252/Latin-1 sanılıp yeniden UTF-8 kaydedilmiş ("Ä°htiyaÃ§").
 */
object SubtitleTextRepair {

    private val UTF8 = StandardCharsets.UTF_8

    /** Geçerli çok baytlı UTF-8 dizilerinin yüksek baytlı dizilere oranı ve en az sayısı (karışık UTF-8 kabulü). */
    const val MIXED_MIN_RATIO = 0.9
    const val MIXED_MIN_VALID = 5

    /** Çift kodlanmış Türkçe harf örüntüleri (ç ö ü ı İ ş Ş ğ Ğ Ç Ö Ü). */
    val DOUBLE_ENCODED_PATTERNS = listOf("Ã§", "Ã¶", "Ã¼", "Ä±", "Ä°", "ÅŸ", "Åž", "ÄŸ", "Äž", "Ã‡", "Ã–", "Ãœ")
    const val REPAIR_MIN_PATTERNS = 5

    private const val TURKISH_LETTERS = "çöüığşİĞŞÇÖÜ"

    /** Yüksek baytlı dizilerin sayımı: geçerli çok baytlı UTF-8 dizileri ve geçersiz (tek başına kalan) yüksek baytlar. */
    data class Utf8Census(val valid: Int, val invalid: Int) {
        val mostlyUtf8: Boolean
            get() = valid >= MIXED_MIN_VALID && valid >= MIXED_MIN_RATIO * (valid + invalid)
    }

    fun utf8Census(b: ByteArray): Utf8Census {
        var valid = 0
        var invalid = 0
        var i = 0
        while (i < b.size) {
            val v = b[i].toInt() and 0xFF
            if (v < 0x80) {
                i++
                continue
            }
            val len = utf8SequenceLength(b, i)
            if (len > 0) {
                valid++
                i += len
            } else {
                invalid++
                i++
            }
        }
        return Utf8Census(valid, invalid)
    }

    /** [i]'de başlayan geçerli (en kısa biçimli, vekil olmayan, ≤ U+10FFFF) çok baytlı UTF-8 dizisinin uzunluğu; değilse 0. */
    private fun utf8SequenceLength(b: ByteArray, i: Int): Int {
        fun at(k: Int) = if (k < b.size) b[k].toInt() and 0xFF else -1
        fun cont(k: Int) = at(k) in 0x80..0xBF
        val lead = at(i)
        return when (lead) {
            in 0xC2..0xDF -> if (cont(i + 1)) 2 else 0
            0xE0 -> if (at(i + 1) in 0xA0..0xBF && cont(i + 2)) 3 else 0
            in 0xE1..0xEC, 0xEE, 0xEF -> if (cont(i + 1) && cont(i + 2)) 3 else 0
            0xED -> if (at(i + 1) in 0x80..0x9F && cont(i + 2)) 3 else 0 // vekil (surrogate) yok
            0xF0 -> if (at(i + 1) in 0x90..0xBF && cont(i + 2) && cont(i + 3)) 4 else 0
            in 0xF1..0xF3 -> if (cont(i + 1) && cont(i + 2) && cont(i + 3)) 4 else 0
            0xF4 -> if (at(i + 1) in 0x80..0x8F && cont(i + 2) && cont(i + 3)) 4 else 0
            else -> 0
        }
    }

    /** Satır sonlarıyla birlikte bayt satırları ('\n' ile; UTF-8 ve tek baytlı kod sayfalarında güvenli). */
    fun splitLines(b: ByteArray): List<ByteArray> {
        val out = ArrayList<ByteArray>()
        var start = 0
        for (i in b.indices) {
            if (b[i] == '\n'.code.toByte()) {
                out += b.copyOfRange(start, i + 1)
                start = i + 1
            }
        }
        if (start < b.size) out += b.copyOfRange(start, b.size)
        return out
    }

    fun strictUtf8(b: ByteArray): String? = try {
        UTF8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(b)).toString()
    } catch (_: CharacterCodingException) {
        null
    }

    /**
     * Karışık dosyayı satır satır çözer: katı UTF-8 olan satır UTF-8, olmayan satır [legacyFor] ile seçilen kod sayfasıyla.
     * [legacyFor] bozuk satırların birleşik baytlarını alır (kod sayfası kuralı tek satırdan değil hepsinden karar versin).
     */
    fun decodeMixed(b: ByteArray, legacyFor: (ByteArray) -> Charset): String {
        val lines = splitLines(b)
        val decoded = lines.map { strictUtf8(it) }
        val badBytes = lines.filterIndexed { i, _ -> decoded[i] == null }.fold(ByteArray(0)) { acc, l -> acc + l }
        val legacy = if (badBytes.isEmpty()) UTF8 else legacyFor(badBytes)
        return lines.indices.joinToString("") { i -> decoded[i] ?: String(lines[i], legacy) }
    }

    /** Örüntü sayısı; Latin-1 üzerinden bozulmuş metindeki U+0080–U+009F denetim karakterleri windows-1252 karşılığıyla sayılır. */
    fun patternCount(text: String): Int {
        val normalized = if (text.any { it.code in 0x80..0x9F }) {
            String(CharArray(text.length) { k -> text[k].let { c -> LATIN1_CONTROL_AS_CP1252[c] ?: c } })
        } else {
            text
        }
        return DOUBLE_ENCODED_PATTERNS.sumOf { p -> occurrences(normalized, p) }
    }

    private val LATIN1_CONTROL_AS_CP1252: Map<Char, Char> by lazy {
        CP1252_HIGH.entries.associate { (c, b) -> (b.toInt() and 0xFF).toChar() to c }
    }

    private fun turkishLetterCount(text: String): Int = text.count { it in TURKISH_LETTERS }

    private fun occurrences(text: String, needle: String): Int {
        var n = 0
        var i = text.indexOf(needle)
        while (i >= 0) {
            n++
            i = text.indexOf(needle, i + needle.length)
        }
        return n
    }

    /** windows-1252'nin 0x80–0x9F aralığındaki karakterleri -> bayt (Latin-1 denetim karakterleri de olduğu gibi bayt sayılır). */
    private val CP1252_HIGH: Map<Char, Byte> by lazy {
        val cs = Charset.forName("windows-1252")
        buildMap {
            for (v in 0x80..0x9F) {
                val s = String(byteArrayOf(v.toByte()), cs)
                if (s.length == 1 && s[0] != '\uFFFD') put(s[0], v.toByte())
            }
        }
    }

    /** Satırı windows-1252 (yoksa Latin-1) baytlarına geri çevirir; bu kod sayfalarında olmayan karakter varsa null. */
    private fun toCp1252(line: String): ByteArray? {
        val out = ByteArray(line.length)
        for ((k, c) in line.withIndex()) {
            out[k] = when {
                c.code <= 0xFF -> c.code.toByte()
                else -> CP1252_HIGH[c] ?: return null
            }
        }
        return out
    }

    /**
     * Çift kodlamayı onarır: örüntüler ≥ [REPAIR_MIN_PATTERNS] ve gerçek Türkçe harflerden sıksa her satır windows-1252'ye
     * geri çevrilip UTF-8 olarak çözülür (olmayan satır olduğu gibi kalır). Örüntü sayısı azalmazsa null (onarım yok).
     */
    fun repairDoubleEncoding(text: String): String? {
        val before = patternCount(text)
        if (before < REPAIR_MIN_PATTERNS || before <= turkishLetterCount(text)) return null
        val repaired = text.split('\n').joinToString("\n") { line ->
            if (line.all { it.code < 0x80 }) line
            else toCp1252(line)?.let(::strictUtf8) ?: line
        }
        return repaired.takeIf { patternCount(it) < before }
    }
}
