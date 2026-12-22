package com.kaan.play.data.subtitle

import kotlinx.coroutines.withTimeoutOrNull

/**
 * Otomatik eşitleme açık altyazıda güvenilir sonuç bulamazsa ([AutoSyncDecision.Verdict.Reject]), aynı dinlenen sesle aynı
 * dildeki diğer harici altyazılar denenir (Android'siz; birim testli). Videonun içindeki parçalar aday değildir (satırları
 * okunamaz); açık altyazı ve yüklenemeyenler atlanır. İlk güvenilir sonuç seçilir: [AutoSyncDecision.Verdict.Apply] (1 dışı hız
 * teyidi [AutoSyncRateConfirmation] dahil) VE daha sıkı aday eşikleri ([acceptsCandidate]; Kullanıcı kararı 2026-12-21).
 * Açık altyazının kendi kararı [SubtitleAutoSync] eşikleriyle kalır.
 */
object AutoSyncAlternatives {
    /** En çok bu kadar aday denenir. */
    const val MAX_CANDIDATES = 5

    /** İndirme + hesap için toplam süre (ms); dolunca kalan adaylar denenmez. */
    const val BUDGET_MS = 8_000L

    /**
     * Başka altyazıya geçmek için gereken en küçük z. Gerçek veride başka içeriğin altyazısı ana eşikleri (z 4,5, alt-z 2,5,
     * oran 1,0) z 4,6–6,2 / alt-z 2,9–4,3 / oran 1,10–1,55 ile geçebiliyordu (%1); aday yanlış içerik de olabileceği için daha sıkı.
     */
    const val MIN_Z = 6.0

    /** Başka altyazıya geçmek için ikinci alt-z ([AutoSyncDecision.partZ]) en az bu. */
    const val MIN_PART_Z = 3.5

    /** Başka altyazıya geçmek için ikinciye oran en az bu. */
    const val MIN_RATIO = 1.5

    /** Aday altyazının kararı geçişe yetiyor mu: uygulanır karar (hız teyidi dahil) + [MIN_Z], [MIN_PART_Z], [MIN_RATIO]. */
    fun acceptsCandidate(d: AutoSyncDecision): Boolean =
        d.verdict == AutoSyncDecision.Verdict.Apply && d.sync != null &&
            d.zScore >= MIN_Z && d.partZ >= MIN_PART_Z && d.ratio >= MIN_RATIO

    /**
     * Adaylar: [items] sırasıyla (menü sırası), [selected] ile aynı dilde, harici, açık olandan (ve aynı adresten) farklı,
     * [excludedUrls] (yüklenemeyenler) dışında; en çok [MAX_CANDIDATES]. Dili bilinmeyen altyazıda aday yoktur (dili aynı mı
     * bilinemez).
     */
    fun candidates(
        items: List<SubtitleItem>,
        selected: SubtitleItem.External,
        excludedUrls: Set<String> = emptySet(),
    ): List<SubtitleItem.External> {
        val language = selected.language ?: return emptyList()
        return items.asSequence()
            .filterIsInstance<SubtitleItem.External>()
            .filter { it.language == language }
            .filter { it != selected && it.track.url != selected.track.url }
            .filter { it.track.url !in excludedUrls }
            .distinctBy { it.track.url }
            .take(MAX_CANDIDATES)
            .toList()
    }

    /** Sıradaki denemelerden aday eşiklerini ([acceptsCandidate]) geçen ilki; yoksa null. */
    fun <T> firstApplied(results: List<Pair<T, AutoSyncDecision>>): Pair<T, AutoSyncDecision>? =
        results.firstOrNull { acceptsCandidate(it.second) }

    /** Bir adayın denemesinin sonucu (günlük için). */
    sealed interface Attempt {
        val order: Int

        /** İndirilemedi ya da satır yok: atlandı. */
        data class Skipped(override val order: Int) : Attempt

        data class Analyzed(override val order: Int, val decision: AutoSyncDecision, val elapsedMs: Long) : Attempt
    }

    /** Bulunan altyazı: [cues] ham satırlar (yeniden indirmeden açılır), [decision] uygulanacak eşleme. */
    data class Found(val item: SubtitleItem.External, val cues: List<SubtitleCue>, val decision: AutoSyncDecision)

    /**
     * Adayları sırayla dener: [load] satırları getirir (null: yüklenemedi), [analyze] aynı dinlenen sesle hesaplar. İlk
     * güvenilir sonuçta durur. Toplam süre [budgetMs]'i aşarsa kalanlar denenmez. Her deneme [onAttempt] ile bildirilir.
     * [clock]: hesap süresi ölçümü için.
     */
    suspend fun search(
        candidates: List<SubtitleItem.External>,
        load: suspend (SubtitleItem.External) -> List<SubtitleCue>?,
        analyze: suspend (List<SubtitleCue>) -> AutoSyncDecision,
        onAttempt: (Attempt) -> Unit = {},
        budgetMs: Long = BUDGET_MS,
        clock: () -> Long = System::currentTimeMillis,
    ): Found? = withTimeoutOrNull(budgetMs) {
        for ((i, candidate) in candidates.withIndex()) {
            val order = i + 1
            val cues = load(candidate)?.takeIf { it.isNotEmpty() }
            if (cues == null) {
                onAttempt(Attempt.Skipped(order))
                continue
            }
            val started = clock()
            val decision = analyze(cues)
            onAttempt(Attempt.Analyzed(order, decision, clock() - started))
            val hit = firstApplied(listOf(candidate to decision))
            if (hit != null) return@withTimeoutOrNull Found(candidate, cues, decision)
        }
        null
    }
}
