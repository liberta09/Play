package com.kaan.play.data.plugin

/**
 * Eklenti güncellemesinin ortak kuralları (Android'siz; birim testli). Nuvio depoları ([PluginRepository]) ve CloudStream
 * depoları ([com.kaan.play.data.cloudstream.CsRepository]) aynı kuralı kullanır (Kullanıcı kararı 2026-12-21).
 *
 * Değişiklik = sürüm arttı VEYA depo dosya özeti (SHA-256) verdi ve yereldekinden farklı. Sürüm geriye gittiyse güncellenmez.
 * Özet yoksa ve sürüm aynıysa: [diff]'e `checkFileWhenNoHash` verilirse eklenti "dosyası indirilip bakılacak" listesine girer
 * (Nuvio: kazıyıcılar küçük); verilmezse değişmemiş sayılır (CloudStream: `.cs3` büyük olabilir). Depoda olmayan yerel eklenti
 * kalkar; yerelde olmayan depo eklentisi eklenir.
 */
object PluginUpdateRules {

    enum class Change {
        /** Aynı sürüm, özet aynı ya da (dosya denetimi istenmediğinde) özet yok. */
        Unchanged,

        /** Depodaki sürüm daha yeni. */
        VersionUp,

        /** Sürüm aynı, depo özeti yereldekinden farklı. */
        HashChanged,

        /** Depodaki sürüm daha eski: güncellenmez. */
        VersionDown,

        /** Sürüm aynı, depo özet vermiyor: dosya indirilip yerel özetle karşılaştırılmalı ([differsAfterDownload]). */
        NeedsFileCheck,
    }

    /** Yerel kurulu eklenti. [sha256]: kurulu dosyanın özeti (bilinmiyorsa boş). */
    data class Local(val key: String, val version: String?, val sha256: String)

    /** Depodaki eklenti. [sha256]: depo manifest'indeki özet (`sha256-<hex>` ya da hex; yoksa null). */
    data class Remote(val key: String, val version: String, val sha256: String?)

    /** Anahtar listeleri; [changed] sürüm/özet farkı, [needsFileCheck] indirilip bakılacaklar. */
    data class Diff(
        val changed: List<String>,
        val added: List<String>,
        val removed: List<String>,
        val needsFileCheck: List<String>,
    )

    fun change(local: Local, remote: Remote, checkFileWhenNoHash: Boolean): Change {
        val v = VersionCompare.compare(local.version ?: "0", remote.version)
        if (v > 0) return Change.VersionUp
        if (v < 0) return Change.VersionDown
        val expected = normalizeSha256(remote.sha256)
        if (expected != null) {
            return if (local.sha256.isBlank() || !local.sha256.equals(expected, ignoreCase = true)) Change.HashChanged else Change.Unchanged
        }
        return if (checkFileWhenNoHash) Change.NeedsFileCheck else Change.Unchanged
    }

    fun diff(locals: List<Local>, remotes: List<Remote>, checkFileWhenNoHash: Boolean): Diff {
        val byKey = locals.associateBy { it.key }
        val changed = ArrayList<String>()
        val added = ArrayList<String>()
        val check = ArrayList<String>()
        val remoteKeys = HashSet<String>()
        for (r in remotes) {
            if (!remoteKeys.add(r.key)) continue // yinelenen giriş: ilki geçerli
            val l = byKey[r.key]
            if (l == null) {
                added += r.key
                continue
            }
            when (change(l, r, checkFileWhenNoHash)) {
                Change.VersionUp, Change.HashChanged -> changed += r.key
                Change.NeedsFileCheck -> check += r.key
                Change.Unchanged, Change.VersionDown -> Unit
            }
        }
        val removed = locals.map { it.key }.filter { it !in remoteKeys }
        return Diff(changed, added, removed, check)
    }

    /** İndirilen dosyanın özeti yereldekinden farklı mı (dosya denetimi)? Yerel özet bilinmiyorsa farklı sayılır. */
    fun differsAfterDownload(localSha256: String, downloadedSha256: String): Boolean =
        localSha256.isBlank() || !localSha256.equals(downloadedSha256, ignoreCase = true)

    /** İndirilen dosya depo özetine uyuyor mu? Depo özet vermiyorsa (ya da biçimi tanınmıyorsa) denetlenemez, uyar sayılır. */
    fun matchesExpected(expected: String?, actualSha256: String): Boolean {
        val e = normalizeSha256(expected) ?: return true
        return e.equals(actualSha256, ignoreCase = true)
    }

    /** Kurulu bir eklentinin güncelleme sonrası hâli (kayıt). */
    data class Installed(val enabled: Boolean, val version: String?, val sha256: String)

    /**
     * Güncellemenin bir eklentiye etkisi: indirme başarısızsa ([downloadedSha256] null) eski kayıt ve kod kalır; başarılıysa sürüm
     * ve özet yenilenir. Açık/kapalı durumu her durumda korunur.
     */
    fun afterUpdate(existing: Installed, newVersion: String, downloadedSha256: String?): Installed =
        if (downloadedSha256 == null) existing else existing.copy(version = newVersion, sha256 = downloadedSha256)

    /** Pencerede gösterilecek adlar: en çok [max] ad (sırası korunur, yinelenen tek), kalanların sayısı [more]. */
    data class NameList(val shown: List<String>, val more: Int)

    fun capNames(names: List<String>, max: Int = 5): NameList {
        val unique = names.distinct()
        val n = max.coerceAtLeast(1)
        return NameList(unique.take(n), (unique.size - n).coerceAtLeast(0))
    }

    private val SHA256_HEX = Regex("^[0-9a-fA-F]{64}$")

    /** `sha256-<hex>` ya da 64 haneli hex → küçük harf hex; başka biçimde null. */
    fun normalizeSha256(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val stripped = if (trimmed.startsWith("sha256-", ignoreCase = true)) trimmed.substring(7) else trimmed
        return stripped.takeIf { SHA256_HEX.matches(it) }?.lowercase()
    }
}
