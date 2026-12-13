package com.kaan.play.data.player

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * "Gece modu" ses işleme çekirdeği (Android'den bağımsız; birim testli).
 *
 * Kanal düzeni değişmez: girdi kaç kanalsa çıktı da o kadar kanaldır (araya serpiştirilmiş örnekler, yerinde işlenir).
 * - 5.1 / 7.1'de (Android sırası: FL, FR, FC, LFE, …) merkez (diyalog) kanalı +4 dB, LFE −10 dB.
 * - Tüm kanallarda bağlı (linked) yumuşak dizli sıkıştırıcı: eşik −20 dBFS, oran 4:1, atak ~10 ms, bırakma ~250 ms,
 *   ardından makeup kazancı.
 * - Kesme olmasın diye anlık ataklı sınırlayıcı (tavan −1 dBFS) ve son güvenlik kırpması.
 *
 * Kapalıyken ([enabled] false ve geçiş bitmişse) örneklere dokunulmaz: çıktı girdinin birebir aynısıdır. Açma/kapama oynarken
 * değişebilir: [enabled] her blokta okunur, kuru/işlenmiş arasında ~50 ms yumuşak geçiş yapılır (tık sesi olmasın).
 */
class NightModeDsp(sampleRate: Int, val channelCount: Int) {

    @Volatile var enabled: Boolean = false

    private val channelGains = FloatArray(channelCount) { 1f }.also { gains ->
        if (channelCount == 6 || channelCount == 8) {
            gains[CENTER_INDEX] = dbToLinear(CENTER_BOOST_DB)
            gains[LFE_INDEX] = dbToLinear(LFE_CUT_DB)
        }
    }

    private val sr = sampleRate.coerceAtLeast(1).toFloat()
    private val attackCoef = exp(-1.0 / (ATTACK_S * sr)).toFloat()
    private val releaseCoef = exp(-1.0 / (RELEASE_S * sr)).toFloat()
    private val limiterReleaseCoef = exp(-1.0 / (LIMITER_RELEASE_S * sr)).toFloat()
    private val mixStep = 1f / (CROSSFADE_S * sr)
    private val ceiling = dbToLinear(CEILING_DB)
    private val makeup = MAKEUP_DB

    private var envelope = 0f
    private var limiterGain = 1f
    private var mix = 0f
    private var started = false
    private val frame = FloatArray(channelCount)

    /** Kapalı ve geçiş bitmiş: çağıran tarafı baytları olduğu gibi kopyalayabilir. */
    fun isPassthrough(): Boolean = started && !enabled && mix == 0f

    /** Geçiş/sıkıştırıcı durumunu sıfırlar (ör. sarma sonrası). Açık/kapalı seçimi korunur. */
    fun reset() {
        envelope = 0f
        limiterGain = 1f
        started = false
        mix = 0f
    }

    /** [samples] içindeki ilk [frames] kare (kare = [channelCount] örnek, −1…1) yerinde işlenir. */
    fun process(samples: FloatArray, frames: Int) {
        val target = if (enabled) 1f else 0f
        if (!started) {
            // İlk blokta geçiş yapılmaz: oynatma zaten bu seçimle başlıyor.
            mix = target
            started = true
        }
        if (mix == 0f && target == 0f) return
        val ch = channelCount
        for (f in 0 until frames) {
            if (mix < target) mix = (mix + mixStep).coerceAtMost(1f) else if (mix > target) mix = (mix - mixStep).coerceAtLeast(0f)
            val base = f * ch
            var peak = 0f
            for (c in 0 until ch) {
                val w = samples[base + c] * channelGains[c]
                frame[c] = w
                val a = abs(w)
                if (a > peak) peak = a
            }
            // Algılayıcı (bağlı): tüm kanalların tepe değeri, atak/bırakma ile yumuşatılır.
            envelope = if (peak > envelope) {
                attackCoef * envelope + (1f - attackCoef) * peak
            } else {
                releaseCoef * envelope + (1f - releaseCoef) * peak
            }
            val gain = dbToLinear(makeup - gainReductionDb(linearToDb(envelope)))
            // Sınırlayıcı: anlık atak (tavan asla aşılmaz), yavaş bırakma.
            val boosted = peak * gain
            val needed = if (boosted > ceiling) ceiling / boosted else 1f
            limiterGain = if (needed < limiterGain) needed else (1f - (1f - limiterGain) * limiterReleaseCoef).coerceAtMost(needed)
            val total = gain * limiterGain
            val dry = 1f - mix
            for (c in 0 until ch) {
                val wet = (frame[c] * total).coerceIn(-ceiling, ceiling)
                samples[base + c] = if (mix >= 1f) wet else samples[base + c] * dry + wet * mix
            }
        }
        if (mix == 0f) {
            envelope = 0f
            limiterGain = 1f
        }
    }

    /** 16 bit PCM yolu: aynı işlem, örnekler −1…1'e çevrilip geri yuvarlanır. */
    fun process16(samples: ShortArray, frames: Int, scratch: FloatArray) {
        val n = frames * channelCount
        for (i in 0 until n) scratch[i] = samples[i] / 32768f
        process(scratch, frames)
        for (i in 0 until n) samples[i] = (scratch[i] * 32768f).roundToInt().coerceIn(-32768, 32767).toShort()
    }

    companion object {
        const val CENTER_INDEX = 2
        const val LFE_INDEX = 3
        const val CENTER_BOOST_DB = 4f
        const val LFE_CUT_DB = -10f
        const val THRESHOLD_DB = -20f
        const val RATIO = 4f
        const val KNEE_DB = 6f
        const val MAKEUP_DB = 6f
        const val CEILING_DB = -1f
        const val ATTACK_S = 0.010
        const val RELEASE_S = 0.250
        const val LIMITER_RELEASE_S = 0.100
        const val CROSSFADE_S = 0.050f

        fun dbToLinear(db: Float): Float = 10f.pow(db / 20f)
        fun linearToDb(v: Float): Float = 20f * log10(v.coerceAtLeast(1e-9f))

        /** Yumuşak dizli sıkıştırıcının kazanç düşümü (dB, ≥ 0). */
        fun gainReductionDb(levelDb: Float): Float {
            val over = levelDb - THRESHOLD_DB
            val slope = 1f - 1f / RATIO
            val half = KNEE_DB / 2f
            return when {
                over <= -half -> 0f
                over >= half -> over * slope
                else -> slope * (over + half) * (over + half) / (2f * KNEE_DB)
            }
        }
    }
}
