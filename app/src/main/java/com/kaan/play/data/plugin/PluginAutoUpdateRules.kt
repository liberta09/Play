package com.kaan.play.data.plugin

/**
 * Eklentileri otomatik güncelleme kuralları (Android'siz; birim testli).
 *
 * - Anahtar kapalıysa hiç çalışmaz.
 * - Son **başarılı** denetimden [INTERVAL_MS] (24 saat) geçtiyse açılışta denetlenir; hiç denetlenmediyse hemen.
 *   Saat geri alındıysa (son başarı gelecekte görünüyorsa) da denetlenir.
 * - Başarısız denetim son başarıyı değiştirmez, yani sonraki açılışta yeniden denenir; ama aynı arızalı depo her açılışta
 *   ağı yormasın diye başarısız bir denemeden sonra en az [RETRY_AFTER_FAILURE_MS] (1 saat) beklenir.
 * - Başarılı = öğe yok ya da en az bir öğe denetlenebildi (ağ çalıştı). Tek tek denetlenemeyen depolar ve indirilemeyen ya da
 *   doğrulanamayan dosyalar başarıyı bozmaz: eski sürüm kalır, bir sonraki günlük denetimde yeniden denenir. (Kalıcı olarak
 *   indirilemeyen tek bir eklenti her açılışta tüm depoların yeniden denetlenmesine yol açmasın; cihazda görüldü.)
 */
object PluginAutoUpdateRules {
    const val INTERVAL_MS = 24L * 60 * 60 * 1000
    const val RETRY_AFTER_FAILURE_MS = 60L * 60 * 1000

    fun shouldRun(enabled: Boolean, now: Long, lastSuccess: Long, lastAttempt: Long): Boolean {
        if (!enabled) return false
        val due = lastSuccess <= 0L || now < lastSuccess || now - lastSuccess >= INTERVAL_MS
        if (!due) return false
        val failedSinceSuccess = lastAttempt > lastSuccess
        return !failedSinceSuccess || now < lastAttempt || now - lastAttempt >= RETRY_AFTER_FAILURE_MS
    }

    fun isSuccessful(targets: Int, checked: Int): Boolean = targets == 0 || checked > 0
}
