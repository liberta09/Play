package com.kaan.play.data.sync.local

import com.kaan.play.data.sync.DeletedProfileItem
import com.kaan.play.data.sync.LocalProfileSummary

/**
 * Profil silme kaydı kuralları (Android'siz, birim testli; bulut ve Wi-Fi ortak).
 *
 * Kayıt yalnızca kullanıcının açık profil silmesinden doğar; profilin bir listede bulunmaması, "Varsayılan"
 * tekilleştirmesi, hata ya da boş veri silme sayılmaz. Profil kimlikleri yeniden kullanılmaz; tek istisna sabit
 * "default" kimliğidir: başka bir cihazda kullanıcı onu silmeden sonra oluşturduysa ([LocalProfileSummary.createdAt]) kayıt düşer.
 * Bütün profiller silinmiş olacaksa en son silinen korunur: son kalan profil asla silinmez.
 */
object ProfileDeletionRules {

    const val MAX_RECORDS = 200
    const val RETENTION_MS = 365L * 24 * 60 * 60 * 1000L

    data class Resolution(
        val local: List<LocalProfileSummary>,
        val remote: List<LocalProfileSummary>,
        /** İki tarafın geçerli silme kayıtları. */
        val deleted: List<DeletedProfileItem>,
    ) {
        val deletedIds: Set<String> = deleted.mapTo(HashSet()) { it.profileId }
    }

    fun resolve(
        local: List<LocalProfileSummary>,
        remote: List<LocalProfileSummary>,
        deleted: List<DeletedProfileItem>,
        nowMs: Long,
    ): Resolution {
        val createdAt = HashMap<String, Long>()
        for (p in local + remote) createdAt[p.id] = maxOf(createdAt[p.id] ?: 0L, p.createdAt)
        var records = effective(deleted, createdAt, nowMs)
        val byId = records.associateBy { it.profileId }
        if (createdAt.isNotEmpty() && createdAt.keys.all { it in byId }) {
            // Her cihaz aynı profili seçer; yeni oluşturulma anı kaydı kalıcı olarak geçersiz kılar.
            val kept = createdAt.keys.map(byId::getValue).maxWith(compareBy({ it.deletedAt }, { it.profileId }))
            createdAt[kept.profileId] = kept.deletedAt + 1
            records = records - kept
        }
        val gone = records.mapTo(HashSet()) { it.profileId }
        fun alive(list: List<LocalProfileSummary>) =
            list.filter { it.id !in gone }.map { it.copy(createdAt = createdAt.getValue(it.id)) }
        return Resolution(alive(local), alive(remote), records)
    }

    /** Profil başına en yeni kayıt; bozuk (kimliksiz/zamansız), süresi dolmuş ve yeniden oluşturmayla geçersizleşen düşer. */
    fun effective(deleted: List<DeletedProfileItem>, createdAt: Map<String, Long>, nowMs: Long): List<DeletedProfileItem> =
        deleted
            .filter { it.profileId.isNotBlank() && it.deletedAt > 0 && it.deletedAt >= nowMs - RETENTION_MS }
            .groupBy { it.profileId }
            .map { (_, items) -> items.maxBy { it.deletedAt } }
            .filter { it.deletedAt >= (createdAt[it.profileId] ?: 0L) }
            .sortedByDescending { it.deletedAt }
            .take(MAX_RECORDS)
}
