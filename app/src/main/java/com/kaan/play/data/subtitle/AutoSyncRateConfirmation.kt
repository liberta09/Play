package com.kaan.play.data.subtitle

import kotlin.math.abs

/**
 * 1 dışı hız teyidi (Android'siz). Hız düzeltmeli eşleme (25/23,976 vb.) aramada 1 hızının 6 katı hipotez demektir; gerçek
 * seste başka bir içeriğin altyazısı bir kez 25/24 hızında z 7,0 / oran 2,01 / uyum 2/3 ile "güvenilir" çıktı (Örümcek-Adam
 * sesi + Power altyazısı). O durumda tepe her önekte aynı yerdeydi ama alt pencere uyumu yalnızca son 100 dilimde eşiği aştı.
 *
 * Kural: 1 dışı hızlı bir "uygula" kararı, aynı verinin son [BACK_BINS] dilimi çıkarılmış hâli de aynı eşlemeyi (dinlenen
 * pencerenin ortasında en çok [SAME_MS] fark) son karar eşiklerinin hepsini geçerek veriyorsa kabul edilir; değilse ara
 * analizde "bekle", son kararda "eşitlenemedi" olur. 1 hızındaki kararlara dokunulmaz.
 */
object AutoSyncRateConfirmation {
    /** Teyit için çıkarılan son dilim sayısı (denetleyicinin ara analiz aralığı kadar: 10 sn). */
    const val BACK_BINS = 100

    /** İki eşlemenin aynı sayılması için pencere ortasındaki en büyük fark. */
    const val SAME_MS = 500.0

    /**
     * [decision]: tüm veriyle karar. [midVideoMs]: dinlenen pencerenin ortası (video zamanı). [previous]: son [BACK_BINS] dilim
     * çıkarılmış veriyle karar (veri yetmiyorsa null).
     */
    fun confirm(
        decision: AutoSyncDecision,
        final: Boolean,
        midVideoMs: Long,
        previous: () -> AutoSyncDecision?,
    ): AutoSyncDecision {
        val sync = decision.sync
        if (decision.verdict != AutoSyncDecision.Verdict.Apply || sync == null || sync.rate == 1.0) return decision
        val before = previous()
        if (before != null && meetsFinalThresholds(before) && sameMapping(sync, before.sync, midVideoMs)) return decision
        return decision.copy(
            verdict = if (final) AutoSyncDecision.Verdict.Reject else AutoSyncDecision.Verdict.Wait,
            rateUnconfirmed = true,
        )
    }

    /** Son karar eşikleri ([SubtitleAutoSync.analyze] ile aynı): yeterli satır, alt pencere uyumu, z ve oran. */
    fun meetsFinalThresholds(d: AutoSyncDecision): Boolean =
        d.sync != null && d.cues >= SubtitleAutoSync.MIN_CUES && d.partZ >= SubtitleAutoSync.MIN_PART_Z &&
            d.zScore >= SubtitleAutoSync.MIN_Z && d.ratio >= SubtitleAutoSync.MIN_RATIO

    /** İki eşleme, [midVideoMs] anındaki satırı en çok [SAME_MS] farkla aynı yere koyuyorsa aynıdır. */
    fun sameMapping(a: SubtitleSync, b: SubtitleSync?, midVideoMs: Long): Boolean {
        if (b == null) return false
        val cue = a.cueTimeOf(midVideoMs)
        return abs(b.videoTimeOf(cue) - a.videoTimeOf(cue)) <= SAME_MS
    }
}
