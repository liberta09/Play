package com.kaan.play.data.subtitle

import kotlinx.coroutines.withTimeoutOrNull

/**
 * Otomatik eşitleme açık altyazıda güvenilir sonuç bulamazsa ([AutoSyncDecision.Verdict.Reject]), aynı dinlenen sesle aynı
 * dildeki diğer harici altyazılar denenir (Android'siz; birim testli). Videonun içindeki parçalar aday değildir (satırları
 * okunamaz); açık altyazı ve yüklenemeyenler atlanır. İlk güvenilir sonuç ([AutoSyncDecision.Verdict.Apply]) seçilir.
 */
object AutoSyncAlternatives {
    /** En çok bu kadar aday denenir. */
    const val MAX_CANDIDATES = 5

    /** İndirme + hesap için toplam süre (ms); dolunca kalan adaylar denenmez. */
    const val BUDGET_MS = 8_000L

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

    /** Sıradaki denemelerden ilk güvenilir olan; yoksa null. */
    fun <T> firstApplied(results: List<Pair<T, AutoSyncDecision>>): Pair<T, AutoSyncDecision>? =
        results.firstOrNull { it.second.verdict == AutoSyncDecision.Verdict.Apply && it.second.sync != null }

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
