package com.kaan.play.data.sync

import com.kaan.play.data.sync.local.CloudBaseline
import com.kaan.play.data.sync.local.LocalSyncMerge
import com.kaan.play.data.sync.local.LocalSyncPlan

/** Buluttaki tek kayıt. */
interface CloudStateStore {
    /** Kayıt yoksa null. */
    suspend fun read(): RemoteCloudSnapshot?

    /**
     * Koşullu yazma: kayıt hâlâ [expected] ise (null = kayıt hiç yoksa) yazar ve sunucunun yeni `updated_at`'ini döner.
     * Arada başka cihaz yazdıysa hiçbir şey değiştirmez ve null döner.
     */
    suspend fun write(payload: String, expected: RemoteCloudSnapshot?): String?
}

/** Eşitlemenin bu cihazdaki veri tarafı. */
interface SyncDevice {
    suspend fun activeProfileId(): String

    /** Birleştirme için yerel durum: PIN'ler dahil, cihazdan çıkmaz. */
    suspend fun exportForMerge(): LocalProfileTransfer

    /** Buluta gidecek yerel durum: PIN'siz. */
    suspend fun export(): LocalProfileTransfer
    suspend fun apply(plan: LocalSyncPlan, before: LocalProfileTransfer)
}

/** Bu cihazın bulutta en son gördüğü/yazdığı kayıt. */
interface SyncMemory {
    val stamp: String?
    val baseline: CloudBaseline?
    suspend fun save(stamp: String, baseline: CloudBaseline)
}

/**
 * Oku → birleştir → koşullu yaz (Android'siz, birim testli). Yazma sırasında bulut değişmişse yeniden okunup
 * birleştirilir; hiçbir cihaz diğerinin yazdığını ezmez.
 */
class CloudSyncEngine(
    private val device: SyncDevice,
    private val cloud: CloudStateStore,
    private val memory: SyncMemory,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /**
     * @return Bulutta olup bu cihazda olmayan kaynaklar (onay bekler, buluttan silinmez).
     * @throws CloudWriteConflict [MAX_ATTEMPTS] denemede de araya başka yazma girdiyse.
     * @throws IllegalArgumentException buluttaki yük çözülemiyorsa; üstüne yazılmaz.
     */
    suspend fun run(): List<SourceTransferItem> {
        repeat(MAX_ATTEMPTS) {
            val remote = cloud.read()
            val remoteTransfer = remote?.let { decode(it.transferJson) }
            val missing = if (remote != null && remoteTransfer != null) merge(remote, remoteTransfer) else emptyList()
            val upload = LocalSyncMerge.forUpload(device.export(), missing, now())
            val stamp = if (remote != null && remoteTransfer != null && LocalSyncMerge.sameContent(upload, remoteTransfer)) {
                remote.updatedAt
            } else {
                cloud.write(LocalSyncMerge.encode(upload), expected = remote)
            }
            if (stamp != null) {
                memory.save(stamp, CloudBaseline.of(upload))
                return missing
            }
        }
        throw CloudWriteConflict()
    }

    private suspend fun merge(remote: RemoteCloudSnapshot, transfer: LocalProfileTransfer): List<SourceTransferItem> {
        val before = device.exportForMerge()
        val plan = LocalSyncMerge.plan(
            local = before,
            remote = transfer,
            remoteIsAuthority = LocalSyncMerge.remoteIsNewer(remote.updatedAt, memory.stamp),
            localActiveProfileId = device.activeProfileId(),
            nowMs = now(),
            baseline = memory.baseline,
        )
        device.apply(plan, before)
        // Yazma çakışırsa sonraki tur bu görülen duruma göre karşılaştırır (buluttan gelen değer "yerel değişiklik" sayılmaz).
        memory.save(remote.updatedAt, CloudBaseline.of(transfer))
        return plan.missingSources
    }

    private fun decode(raw: String): LocalProfileTransfer =
        if (raw.isBlank() || raw == "null") LocalProfileTransfer() else LocalSyncMerge.decodeTransfer(raw)

    companion object {
        const val MAX_ATTEMPTS = 4
    }
}
