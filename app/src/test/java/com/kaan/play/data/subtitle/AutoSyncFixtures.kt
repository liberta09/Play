package com.kaan.play.data.subtitle

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Otomatik eşitleme testlerinin sentetik verisi (diyalog satırları + sahte konuşma dilimleri). */
object AutoSyncFixtures {

    /** Diyalog benzeri satırlar: 1–5 sn süre, 0,3–6 sn boşluk; arada uzun (müzikli) sessiz bölümler. */
    fun dialogue(seed: Int, lengthMs: Long): List<SubtitleCue> {
        val r = Random(seed)
        val out = ArrayList<SubtitleCue>()
        var t = 5_000L
        while (t < lengthMs) {
            val d = 1_000L + r.nextLong(4_000L)
            out += SubtitleCue(t, t + d, "x")
            t += d + 300L + r.nextLong(5_700L)
            if (r.nextInt(25) == 0) t += 20_000L + r.nextLong(40_000L)
        }
        return out
    }

    /**
     * [cues]'un videoda [truth] eşlemesiyle konuşulduğu [fromMs]'den [lengthMs] boyunca dinlenen sahte konuşma dilimleri:
     * konuşma -22 dB (satır içinde kısa duraklar), arka plan yavaşça değişen -40…-30 dB gürültü + rastgele müzik/efekt patlamaları.
     */
    fun speech(
        cues: List<SubtitleCue>,
        truth: SubtitleSync,
        fromMs: Long,
        lengthMs: Long,
        seed: Int = 7,
        noiseBursts: Int = 12,
    ): List<SpeechBin> {
        val r = Random(seed)
        val first = (fromMs / 100).toInt()
        val count = (lengthMs / 100).toInt()
        val speaking = BooleanArray(count)
        for (cue in cues) {
            // Konuşma satırdan biraz geç başlar, biraz erken biter.
            val a = truth.videoTimeOf(cue.startMs.toDouble()) + 150
            val b = truth.videoTimeOf(cue.endMs.toDouble()) - 250
            var t = a
            while (t < b) {
                val i = (t / 100).toInt() - first
                if (i in 0 until count && r.nextInt(8) != 0) speaking[i] = true
                t += 100
            }
        }
        val burst = BooleanArray(count)
        repeat(noiseBursts) {
            val s = r.nextInt(count)
            for (i in s until minOf(count, s + 5 + r.nextInt(20))) burst[i] = true
        }
        return (0 until count).map { i ->
            val bgDb = -35.0 + 5 * sin(2 * PI * i / 300.0) + r.nextDouble(-3.0, 3.0)
            val db = when {
                speaking[i] -> -22.0 + r.nextDouble(-4.0, 4.0)
                burst[i] -> -24.0 + r.nextDouble(-4.0, 4.0)
                else -> bgDb
            }
            val p = 10.0.pow(db / 10).toFloat()
            SpeechBin(first + i, p, p * 2)
        }
    }
}
