package com.kaan.play.data.sync.local

import com.kaan.play.data.sync.DeletedSourceItem
import com.kaan.play.data.sync.SourceTransferItem

/**
 * Kaynak silme kaydı kuralları (Android'siz, birim testli; bulut ve Wi-Fi ortak).
 *
 * Silme kaydı yalnızca kullanıcının açık silme eyleminden doğar. Bir kaynağın bir listede bulunmaması hiçbir zaman silme
 * sayılmaz. Kayıt, kaynağın bilinen en yeni eklenme anından eski değilse geçerlidir; kaynak sonradan yeniden eklendiyse
 * ekleme kazanır ve kayıt düşer. `addedAt = 0` "bilinmiyor" demektir (1.4.3 ve öncesinin yazdığı veri ya da ilk
 * kurulumda kendiliğinden eklenen addon): silme kaydını geçersiz kılamaz.
 */
object SourceDeletionRules {

    const val MAX_RECORDS = 300
    const val RETENTION_MS = 365L * 24 * 60 * 60 * 1000L

    data class Resolution(
        /** İki tarafın geçerli silme kayıtları. */
        val deleted: List<DeletedSourceItem>,
        /** Adres anahtarı -> bilinen en yeni eklenme anı (yalnızca bilinenler). */
        val addedAt: Map<String, Long>,
    ) {
        private val deletedKeys = deleted.mapTo(HashSet()) { LocalSyncMerge.urlKey(it.sourceUrl) }
        fun isDeleted(url: String): Boolean = LocalSyncMerge.urlKey(url) in deletedKeys
    }

    fun resolve(
        sources: List<SourceTransferItem>,
        deleted: List<DeletedSourceItem>,
        nowMs: Long,
    ): Resolution {
        val addedAt = HashMap<String, Long>()
        for (s in sources) {
            if (s.addedAt <= 0) continue
            val key = LocalSyncMerge.urlKey(s.sourceUrl)
            addedAt[key] = maxOf(addedAt[key] ?: 0L, s.addedAt)
        }
        return Resolution(effective(deleted, addedAt, nowMs), addedAt)
    }

    /** Adres başına en yeni kayıt; bozuk (adressiz/zamansız), süresi dolmuş ve yeniden eklemeyle geçersizleşenler düşer. */
    fun effective(deleted: List<DeletedSourceItem>, addedAt: Map<String, Long>, nowMs: Long): List<DeletedSourceItem> =
        deleted
            .filter { it.sourceUrl.isNotBlank() && it.deletedAt > 0 && it.deletedAt >= nowMs - RETENTION_MS }
            .groupBy { LocalSyncMerge.urlKey(it.sourceUrl) }
            .mapNotNull { (key, items) ->
                items.maxByOrNull { it.deletedAt }?.takeIf { it.deletedAt >= (addedAt[key] ?: 0L) }
            }
            .sortedByDescending { it.deletedAt }
            .take(MAX_RECORDS)

    /** Silme anı: cihaz saati geri kalmış olsa da bilinen eklenme anından sonradır. */
    fun deletionTime(nowMs: Long, knownAddedAt: Long): Long = maxOf(nowMs, knownAddedAt + 1)

    /** Ekleme anı: silen cihazın saati ileri olsa da bilinen silme kaydından sonradır. */
    fun additionTime(nowMs: Long, knownDeletedAt: Long): Long = maxOf(nowMs, knownDeletedAt + 1)
}
