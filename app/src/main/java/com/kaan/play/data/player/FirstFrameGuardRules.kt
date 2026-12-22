package com.kaan.play.data.player

/**
 * Kaynak değişiminden hemen sonra gelen "ilk kare" olayı için koruma kuralları (1.4.2; Android'den bağımsız, birim testli).
 *
 * Kaynak değişince eski kaynaktan kalan ilk kare olayı birkaç ms sonra yeni kaynağa yazılabilir; bu yüzden değişimden sonraki
 * kısa pencerede gelen olay yok sayılır. Ama yeni kaynak çok hızlı açılırsa (yerel/önbellekli kaynak, ~200 ms) gerçek ilk kare de
 * bu pencereye düşer; eskiden olay kaybolur, faz "başlıyor"da kalır, 10 sn'lik ilk kare zaman aşımı yeni kaynağı (ör. Türkçe
 * dublajı) açılmadı sayıp önceki kaynağa dönerdi. Artık yok sayılan olaydan sonra pencere bitince yeniden bakılır.
 */
object FirstFrameGuardRules {

    /** Pencere bittikten sonra yeniden bakmadan önce tanınan ek süre. */
    const val RECHECK_SLACK_MS = 150L

    sealed interface Decision {
        data object Accept : Decision

        /** Olay yok sayılır; [delayMs] sonra [recheck] ile yeniden bakılır. */
        data class IgnoreAndRecheck(val delayMs: Long) : Decision
    }

    fun onFirstFrame(nowMs: Long, notBeforeMs: Long): Decision =
        if (nowMs < notBeforeMs) Decision.IgnoreAndRecheck(notBeforeMs - nowMs + RECHECK_SLACK_MS) else Decision.Accept

    /**
     * Yeniden bakış: hâlâ aynı kaynak başlıyorsa ([stillStartingSameStream]) ve oynatıcı bu yüklemede kare çizip oynatıyorsa
     * ([renderingCurrentLoad]) ilk kare kabul edilir.
     */
    fun recheck(stillStartingSameStream: Boolean, renderingCurrentLoad: Boolean): Boolean =
        stillStartingSameStream && renderingCurrentLoad
}
