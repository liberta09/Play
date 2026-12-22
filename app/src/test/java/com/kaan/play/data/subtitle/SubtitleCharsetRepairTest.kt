package com.kaan.play.data.subtitle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

/** 1.4.2: karışık UTF-8 ve çift kodlanmış Türkçe altyazılar; eski davranışın bozulmadığı diller. */
class SubtitleCharsetRepairTest {

    private val turkish = """
        1
        00:00:01,000 --> 00:00:03,000
        İstanbul'da şöyle bir gün: ığdır, çağrı, ÖĞRENCİ ŞEKER.

        2
        00:00:04,000 --> 00:00:06,000
        Çok güzel değil mi? Işık yok, ışık var.
    """.trimIndent()

    private fun bytes(text: String, charset: String) = text.toByteArray(Charset.forName(charset))

    /** Metnin UTF-8 baytları bir kez windows-1252 sanılıp yeniden UTF-8 kaydedilmiş hâli. */
    private fun doubleEncoded(text: String): ByteArray =
        String(text.toByteArray(Charsets.UTF_8), Charset.forName("windows-1252")).toByteArray(Charsets.UTF_8)

    @Test
    fun cleanUtf8Turkish() {
        val d = SubtitleCharset.detect(turkish.toByteArray(Charsets.UTF_8), "tur")
        assertEquals(turkish, d.text)
        assertEquals("utf8", d.kind)
    }

    @Test
    fun cleanWindows1254Turkish() {
        val d = SubtitleCharset.detect(bytes(turkish, "windows-1254"), null)
        assertEquals(turkish, d.text)
        assertEquals("windows-1254", d.kind)
    }

    @Test
    fun utf8WithOneWindows1254Line() {
        // Gerçekçi oran: uzun UTF-8 gövde (≈63 çok baytlı dizi) + tek windows-1254 satırı (5 Türkçe bayt).
        val body = List(3) { turkish }.joinToString("\n\n")
        val line = "Şişe kırıldı."
        val file = body.toByteArray(Charsets.UTF_8) + "\n\n3\n00:00:07,000 --> 00:00:08,000\n".toByteArray() +
            bytes(line, "windows-1254") + "\n".toByteArray()
        val expected = "$body\n\n3\n00:00:07,000 --> 00:00:08,000\n$line\n"
        assertTrue(SubtitleTextRepair.utf8Census(file).mostlyUtf8)
        for (hint in listOf(null, "tur", "eng")) {
            val d = SubtitleCharset.detect(file, hint)
            assertEquals("ipucu=$hint", expected, d.text)
            assertEquals("utf8-karisik", d.kind)
        }
    }

    @Test
    fun fullyDoubleEncodedTurkishIsRepaired() {
        val original = "1\n00:00:01,000 --> 00:00:04,000\n" +
            "İhtiyaç sahibi çocuklara destek olmak için kilisemizde bir görevdeydi...\n\n" +
            "2\n00:00:05,000 --> 00:00:07,000\nŞu ağaç, Ölü Ürün, Çağ, ığ, Ğ, ş.\n"
        val file = doubleEncoded(original)
        assertTrue(String(file, Charsets.UTF_8).contains("Ä°htiyaÃ§ sahibi Ã§ocuklara destek olmak iÃ§in kilisemizde bir gÃ¶revdeydi..."))
        val d = SubtitleCharset.detect(file, "tur")
        assertEquals(original, d.text)
        assertEquals("onarildi", d.kind)
        assertTrue(d.text.contains("İhtiyaç sahibi çocuklara destek olmak için kilisemizde bir görevdeydi..."))
    }

    @Test
    fun doubleEncodingThroughLatin1ControlCharactersIsAlsoRepaired() {
        // ş = C5 9F; Latin-1 olarak okununca 9F denetim karakteri olur (windows-1252'de Ÿ).
        val original = "şişe şişe şişe şişe şişe çay"
        val file = String(original.toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1).toByteArray(Charsets.UTF_8)
        assertEquals(original, SubtitleCharset.detect(file, null).text)
    }

    @Test
    fun repairLeavesLinesThatCannotBeRepairedAndNeedsEnoughPatterns() {
        assertNull(SubtitleTextRepair.repairDoubleEncoding("AÃ§ Ã§ok")) // 2 örüntü < 5
        // Gerçek Türkçe harfler örüntülerden çoksa dokunulmaz.
        assertNull(SubtitleTextRepair.repairDoubleEncoding("Ã§ Ã§ Ã§ Ã§ Ã§ ve çok şey, ığdır, öğün, üç, çiçek, şişe"))
        val mixed = "Ã§Ã§Ã§Ã§Ã§\n€ ok ☺ Ã§\n"
        val repaired = SubtitleTextRepair.repairDoubleEncoding(mixed)!!
        assertEquals("ççççç\n€ ok ☺ Ã§\n", repaired) // ☺ windows-1252'de yok: satır olduğu gibi kalır
    }

    @Test
    fun frenchAndGermanAreNotTouched() {
        val french = "Où est le café? C'est déjà très tard, à bientôt, noël, être, ça va, garçon, français, leçon."
        val german = "Größe, Übung, schön, Mädchen, Fußball, Äpfel, Öl, über, für, Straße."
        for (text in listOf(french, german)) {
            val utf8 = SubtitleCharset.detect(text.toByteArray(Charsets.UTF_8), null)
            assertEquals(text, utf8.text)
            assertEquals("utf8", utf8.kind)
            assertEquals(text, SubtitleCharset.detect(bytes(text, "windows-1252"), null).text)
            assertEquals(text, SubtitleCharset.detect(bytes(text, "windows-1252"), "fre").text)
        }
        assertEquals("windows-1252", SubtitleCharset.detect(bytes(french, "windows-1252"), null).kind)
    }

    @Test
    fun cyrillicWindows1251() {
        val russian = "Привет, как дела? Это длинный русский текст для проверки кодировки, привет еще раз и еще раз."
        val d = SubtitleCharset.detect(bytes(russian, "windows-1251"), null)
        assertEquals(russian, d.text)
        assertEquals("windows-1251", d.kind)
        assertFalse(SubtitleTextRepair.utf8Census(bytes(russian, "windows-1251")).mostlyUtf8)
    }

    @Test
    fun bomUtf8AndUtf16le() {
        val withBom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + turkish.toByteArray(Charsets.UTF_8)
        val d = SubtitleCharset.detect(withBom, null)
        assertEquals(turkish, d.text)
        assertEquals("utf8", d.kind)
        val le = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + turkish.toByteArray(Charsets.UTF_16LE)
        assertEquals(turkish, SubtitleCharset.detect(le, null).text)
        assertEquals(turkish, SubtitleCharset.detect(turkish.toByteArray(Charsets.UTF_16LE), null).text)
    }

    @Test
    fun doubleEncodedWithBomIsRepaired() {
        val original = "çok güzel, şöyle, ığdır, İstanbul, çağ"
        val file = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + doubleEncoded(original)
        val d = SubtitleCharset.detect(file, null)
        assertEquals(original, d.text)
        assertEquals("onarildi", d.kind)
    }

    @Test
    fun censusCountsValidAndInvalidSequences() {
        val c = SubtitleTextRepair.utf8Census("çşğüöı".toByteArray(Charsets.UTF_8) + byteArrayOf(0xFD.toByte(), 0x41))
        assertEquals(6, c.valid)
        assertEquals(1, c.invalid)
        assertTrue(c.mostlyUtf8.not()) // 6 / 7 < %90
        // Bozuk/aşırı uzun diziler geçerli sayılmaz.
        assertEquals(0, SubtitleTextRepair.utf8Census(byteArrayOf(0xC0.toByte(), 0x80.toByte(), 0xED.toByte(), 0xA0.toByte(), 0x80.toByte())).valid)
    }
}
