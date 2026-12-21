package com.kaan.play.data.subtitle.realdata

import com.kaan.play.data.subtitle.SpeechBin
import com.kaan.play.data.subtitle.SubtitleCue
import com.kaan.play.data.subtitle.SubtitleSync
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.io.File

/**
 * Cihazdan alınan gerçek otomatik eşitleme dökümleri (`docs/dogrulama-1.4.2/esitleme-gercek/veri/`) ve etiketleri
 * (`etiketler.json`). Döküm yalnızca sayıdır (bkz. `AutoSyncDump`).
 */
object AutoSyncRealData {

    enum class Audio { Original, Dubbed }

    enum class Split { Tune, Validate }

    /**
     * [truth]: altyazı dosyası zamanını videoya eşleyen doğru eşleme (kanıtlı); null: gerçek kayma bilinmiyor.
     * [series]/[episode]: yanlış altyazı eşleştirmesi için. [series] içerik anahtarıdır (dizi ya da film; aynı filmin iki kaydı
     * aynı anahtarı ve boş bölümü taşır, birbirinin altyazısı "başka içerik" sayılmaz); aynı dizinin başka bölümü "başka bölüm".
     */
    class Recording(
        val name: String,
        val audio: Audio,
        val split: Split,
        val truth: SubtitleSync?,
        val series: String?,
        val episode: String?,
        val bins: List<SpeechBin>,
        val cues: List<SubtitleCue>,
        val positionMs: Long,
        val recordedSync: SubtitleSync,
    ) {
        val firstBin: Int get() = bins.first().index
        val lastBin: Int get() = bins.last().index
    }

    /**
     * Gerçek veri testleri uzun sürer (≈ 6 dk); yalnızca istenince çalışır: `app/build/autosync-eval/calistir` dosyası varsa
     * (ör. `mkdir -p app/build/autosync-eval && touch app/build/autosync-eval/calistir`).
     */
    fun enabled(): Boolean = File("build/autosync-eval/calistir").isFile

    fun dataDir(): File? = listOf(
        File("../docs/dogrulama-1.4.2/esitleme-gercek/veri"),
        File("docs/dogrulama-1.4.2/esitleme-gercek/veri"),
    ).firstOrNull { File(it, "etiketler.json").isFile }

    fun load(dir: File): List<Recording> {
        val labels = Json.parseToJsonElement(File(dir, "etiketler.json").readText()).jsonArray
        return labels.map { el ->
            val o = el.jsonObject
            val file = o.str("dosya")!!
            val dump = Json.parseToJsonElement(File(dir, file).readText()).jsonObject
            val truth = o["dogru"]?.takeIf { it !is JsonNull }?.jsonObject?.let {
                SubtitleSync(it["ofsetMs"]!!.jsonPrimitive.long, it["hiz"]?.jsonPrimitive?.double ?: 1.0)
            }
            Recording(
                name = o.str("ad")!!,
                audio = if (o.str("ses") == "dublaj") Audio.Dubbed else Audio.Original,
                split = if (o.str("kume") == "dogrulama") Split.Validate else Split.Tune,
                truth = truth,
                series = o.str("dizi"),
                episode = o.str("bolum"),
                bins = parseBins(dump["bins"]!!.jsonArray),
                cues = dump["cues"]!!.jsonArray.map {
                    val a = it.jsonArray
                    SubtitleCue(a[0].jsonPrimitive.long, a[1].jsonPrimitive.long, "")
                },
                positionMs = dump["positionMs"]!!.jsonPrimitive.long,
                recordedSync = SubtitleSync(
                    dump["syncOffsetMs"]!!.jsonPrimitive.long,
                    dump["syncRate"]!!.jsonPrimitive.double,
                ),
            )
        }
    }

    private fun parseBins(a: JsonArray): List<SpeechBin> = a.map {
        val b = it.jsonArray
        SpeechBin(
            b[0].jsonPrimitive.int,
            b[1].jsonPrimitive.float,
            b[2].jsonPrimitive.float,
            b[3].jsonPrimitive.float,
            b[4].jsonPrimitive.float,
            b[5].jsonArray.map { v -> v.jsonPrimitive.float }.toFloatArray(),
        )
    }

    private fun JsonObject.str(key: String): String? = this[key]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
}
