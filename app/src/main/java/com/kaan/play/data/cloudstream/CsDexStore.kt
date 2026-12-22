package com.kaan.play.data.cloudstream

import android.os.Build
import android.util.Log
import com.kaan.play.data.addon.AddonException
import com.kaan.play.data.addon.AddonException.Kind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

private const val TAG = "PlayCs"

/**
 * CloudStream `.cs3` dosyalarının disk yönetimi.
 * Her eklenti için iki dosya saklanır:
 *   - `{id}.dex`: DEX bytecode (PathClassLoader ile yüklenir)
 *   - `{id}.manifest`: ZIP içindeki manifest.json içeriği (eklentinin kendi beyanı)
 *
 * Dizin: `filesDir/cloudstream/`
 */
class CsDexStore(private val dir: File) {

    init { dir.mkdirs() }

    fun dexFile(id: Long): File = File(dir, "$id.dex")
    fun manifestFile(id: Long): File = File(dir, "$id.manifest")

    fun exists(id: Long): Boolean = dexFile(id).exists()

    fun delete(id: Long) {
        dexFile(id).setWritable(true) // salt-okunur DEX bazı dosya sistemlerinde başka türlü silinmez
        dexFile(id).delete()
        manifestFile(id).delete()
    }

    fun readManifest(id: Long): String? = manifestFile(id).takeIf { it.exists() }?.readText()

    /**
     * Geçici kimlikle indirilmiş ve özeti doğrulanmış dosyaları [id]'nin yerine koyar. Önce eskiler `.bak` adına çekilir,
     * yenileri taşınır; herhangi bir adım tutmazsa eskiler geri konur ve geçici dosyalar silinir (yarım dosya kalmaz).
     * @return yeni dosyalar yerindeyse true; false ise eski dosyalar aynen yerindedir.
     */
    fun replace(tempId: Long, id: Long): Boolean {
        val newDex = dexFile(tempId)
        val newMf = manifestFile(tempId)
        if (!newDex.exists()) { delete(tempId); return false }
        val dex = dexFile(id)
        val mf = manifestFile(id)
        val bakDex = File(dir, "$id.dex.bak")
        val bakMf = File(dir, "$id.manifest.bak")
        bakDex.setWritable(true); bakDex.delete(); bakMf.delete()
        val hadDex = dex.exists()
        val hadMf = mf.exists()
        val ok = (!hadDex || dex.renameTo(bakDex)) &&
            (!hadMf || mf.renameTo(bakMf)) &&
            newDex.renameTo(dex) &&
            (!newMf.exists() || newMf.renameTo(mf))
        if (ok) {
            bakDex.setWritable(true); bakDex.delete(); bakMf.delete()
            setReadOnly(id)
            return true
        }
        // Geri al: yeni yarım taşıma silinir, eskiler yerine döner.
        if (hadDex && bakDex.exists()) { dex.delete(); bakDex.renameTo(dex) }
        if (hadMf && bakMf.exists()) { mf.delete(); bakMf.renameTo(mf) }
        delete(tempId)
        return false
    }

    /**
     * DEX dosyasını okunur-salt moda alır (Android 14+ zorunluluğu).
     * Hata olursa sessizce geçer — eski Android'lerde `setReadOnly()` yeterlidir.
     */
    fun setReadOnly(id: Long) {
        val f = dexFile(id)
        if (!f.exists()) return
        try { f.setReadOnly() } catch (_: Exception) {}
        if (Build.VERSION.SDK_INT >= 34) {
            // Android 14 (API 34): DEX'in read-only olması için OS-düzeyinde izin gerekliyse
            // PathClassLoader zaten hata verir; bu çağrı yeterlidir.
            try { f.setReadOnly() } catch (_: Exception) {}
        }
    }
}

// ---------------------------------------------------------------------------
// .cs3 indirme + açma
// ---------------------------------------------------------------------------

const val CS3_MAX_BYTES = 30 * 1024 * 1024L // 30 MB

/**
 * `.cs3` dosyasını indirir, SHA-256 özetini doğrular (boşsa atlanır), DEX ve manifest'i çıkarır.
 * @throws AddonException
 */
suspend fun downloadCs3(
    url: String,
    expectedHash: String,
    client: OkHttpClient,
    store: CsDexStore,
    pluginId: Long,
): Cs3Contents = withContext(Dispatchers.IO) {
    val request = Request.Builder().url(url).build()
    val bytes: ByteArray = try {
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                Log.d(TAG, "downloadCs3: http ${resp.code}")
                throw AddonException(Kind.Http, "${resp.code}")
            }
            val body = resp.body ?: run {
                Log.d(TAG, "downloadCs3: boş gövde")
                throw AddonException(Kind.InvalidField, "empty body")
            }
            val len = body.contentLength()
            if (len > CS3_MAX_BYTES) {
                Log.d(TAG, "downloadCs3: çok büyük (contentLength=$len)")
                throw AddonException(Kind.TooLarge)
            }
            body.bytes().also {
                if (it.size > CS3_MAX_BYTES) {
                    Log.d(TAG, "downloadCs3: çok büyük (gerçek boyut=${it.size})")
                    throw AddonException(Kind.TooLarge)
                }
            }
        }
    } catch (e: AddonException) { throw e }
    catch (e: Exception) {
        Log.d(TAG, "downloadCs3: ağ hatası ${e.javaClass.simpleName}")
        throw AddonException(Kind.Network, cause = e)
    }

    // SHA-256 doğrulama. Gerçek depolarda fileHash "sha256-<hex>" biçiminde gelir (ön ek atılır).
    if (expectedHash.isNotEmpty()) {
        val normalized = normalizeSha256(expectedHash)
        if (normalized == null) {
            Log.d(TAG, "downloadCs3: fileHash biçimi tanınmadı (64 haneli hex değil), doğrulama atlandı rawHash=$expectedHash")
        } else {
            val actual = sha256Hex(bytes)
            if (!actual.equals(normalized, ignoreCase = true)) {
                Log.d(TAG, "downloadCs3: sha-256 uyuşmazlığı beklenen=$normalized gerçek=$actual boyut=${bytes.size}")
                throw AddonException(Kind.InvalidField, "hash mismatch: expected=$normalized actual=$actual")
            }
        }
    }

    // ZIP'ten DEX ve manifest çıkar
    extractCs3(bytes, store, pluginId)
}

data class Cs3Contents(val sha256: String, val sizeBytes: Long, val pluginManifest: String)

private fun extractCs3(bytes: ByteArray, store: CsDexStore, id: Long): Cs3Contents {
    var dexBytes: ByteArray? = null
    var manifestText: String? = null
    val entryNames = mutableListOf<String>()

    try {
        ZipInputStream(bytes.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name
                entryNames += name
                when {
                    name == "classes.dex" || name.endsWith("/classes.dex") -> {
                        dexBytes = zip.readBytes().also { if (it.size > CS3_MAX_BYTES) throw AddonException(Kind.TooLarge) }
                    }
                    name == "manifest.json" || name.endsWith("/manifest.json") -> {
                        manifestText = zip.readBytes().toString(Charsets.UTF_8)
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
    } catch (e: AddonException) { throw e }
    catch (e: Exception) {
        val sniff = bytes.take(16).joinToString(" ") { "%02x".format(it) }
        Log.d(TAG, "extractCs3: zip açılamadı boyut=${bytes.size} ilkBaytlar=$sniff ${e.javaClass.simpleName}: ${e.message}")
        throw AddonException(Kind.InvalidField, "not a valid .cs3 zip", cause = e)
    }

    val dex = dexBytes ?: run {
        Log.d(TAG, "extractCs3: classes.dex yok zipBoyutu=${bytes.size} girişler=$entryNames")
        throw AddonException(Kind.MissingField, "classes.dex not found in .cs3")
    }
    val manifest = manifestText ?: "{}"

    // DEX dosyasına yaz
    val dexFile = store.dexFile(id)
    dexFile.parentFile?.mkdirs()
    FileOutputStream(dexFile).use { it.write(dex) }
    store.setReadOnly(id)
    store.manifestFile(id).writeText(manifest)

    return Cs3Contents(
        sha256 = sha256Hex(bytes),
        sizeBytes = bytes.size.toLong(),
        pluginManifest = manifest,
    )
}

private fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

private val SHA256_HEX = Regex("^[0-9a-fA-F]{64}$")

/** `fileHash` alanı gerçek depolarda "sha256-<64 haneli hex>" biçimindedir; öneki atar, biçimi doğrular. */
internal fun normalizeSha256(raw: String): String? {
    val trimmed = raw.trim()
    val stripped = if (trimmed.startsWith("sha256-", ignoreCase = true)) trimmed.substring(7) else trimmed
    return stripped.takeIf { SHA256_HEX.matches(it) }?.lowercase()
}
