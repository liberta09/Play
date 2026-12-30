package com.kaan.play.data.sync

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.kaan.play.data.subtitle.DebugEndpoints
import com.kaan.play.data.sync.local.CloudBaseline
import com.kaan.play.data.sync.local.LocalSyncData
import com.kaan.play.data.sync.local.LocalSyncMerge
import com.kaan.play.data.sync.local.SourceSyncRecords
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SupabaseCloudSync(
    private val appContext: Context,
    private val profiles: LocalProfileRepository,
    /** Wi-Fi senkronizasyonuyla ortak dışa aktarma/kurma (profiller, geçmiş, favoriler, kaynaklar ve durumları). */
    private val data: LocalSyncData,
    private val records: SourceSyncRecords,
    private val projectUrl: String = "",
    private val publishableKey: String = "",
    dns: okhttp3.Dns = okhttp3.Dns.SYSTEM,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val sessionStore = EncryptedCloudSessionStore(appContext)
    private val syncMetadata: SharedPreferences =
        appContext.getSharedPreferences("supabase_sync_metadata", Context.MODE_PRIVATE)
    private val syncMutex = Mutex()

    private val http = OkHttpClient.Builder()
        .dns(dns)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val _account = MutableStateFlow<CloudAccountState?>(sessionStore.load()?.let { toAccount(it) })
    val account: StateFlow<CloudAccountState?> = _account.asStateFlow()

    private val _pending = MutableStateFlow<List<SourceTransferItem>>(emptyList())

    /** Elle eşitlemede bulutta olup bu cihazda olmayan kaynaklar: Bulut Hesabı panelinde "Şunlar eklensin mi?". */
    val pendingSources: StateFlow<List<SourceTransferItem>> = _pending.asStateFlow()

    private val _prompt = MutableStateFlow<List<SourceTransferItem>>(emptyList())

    /** Otomatik eşitlemede sorulacak eksik kaynaklar ("Şimdi değil" denenler girmez); pencereyi arayüz açar. */
    val promptSources: StateFlow<List<SourceTransferItem>> = _prompt.asStateFlow()

    /** Bu oturumda karara bağlanan kaynaklar: o sırada süren eşitleme bunları yeniden sormaz. */
    private val decided: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private val _lastSuccess = MutableStateFlow(syncMetadata.getLong(KEY_LAST_SUCCESS, 0L).takeIf { it > 0L })

    /** Son başarılı eşitleme anı (elle ya da otomatik); yoksa null. */
    val lastSuccess: StateFlow<Long?> = _lastSuccess.asStateFlow()

    /** Son eşitlemenin başladığı an; otomatik eşitlemenin dakikada bir sınırı buna bakar. */
    val lastStart: Long get() = syncMetadata.getLong(KEY_LAST_START, 0L)

    private val _installing = MutableStateFlow(false)
    val installingSources: StateFlow<Boolean> = _installing.asStateFlow()

    private val baseUrl: String
        get() = (DebugEndpoints.supabaseBase ?: projectUrl).trimEnd('/')

    fun isConfigured(): Boolean = projectUrl.isNotBlank() && publishableKey.isNotBlank()

    fun getProjectUrl(): String = projectUrl
    fun getPublishableKey(): String = publishableKey

    suspend fun getValidAccessToken(): String? = withContext(Dispatchers.IO) {
        if (!isConfigured()) return@withContext null
        var session = sessionStore.load() ?: return@withContext null
        if (System.currentTimeMillis() >= session.expiresAtMillis - 60_000L) {
            session = refresh(session) ?: return@withContext null
        }
        session.accessToken
    }

    private fun toAccount(session: CloudSession): CloudAccountState =
        CloudAccountState(email = session.email, userId = session.userId)

    suspend fun createAccount(email: String, pass: String): Result<CloudRegistrationResult> =
        withContext(Dispatchers.IO) {
            if (!isConfigured()) return@withContext Result.failure(IllegalStateException("Supabase altyapısı yapılandırılmamış."))
            runCatching {
            val body = buildJsonObject {
                put("email", email.trim())
                put("password", pass)
            }.toString()

            val res = authPost("auth/v1/signup", body)
            val auth = decodeAuth(res)
            if (auth.accessToken != null && auth.user != null) {
                val session = toSession(auth, email.trim())
                sessionStore.save(session)
                _account.value = toAccount(session)
                CloudRegistrationResult.SIGNED_IN
            } else {
                CloudRegistrationResult.EMAIL_CONFIRMATION_REQUIRED
            }
        }
    }

    suspend fun signIn(email: String, pass: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (!isConfigured()) return@withContext Result.failure(IllegalStateException("Supabase altyapısı yapılandırılmamış."))
            runCatching {
                val body = buildJsonObject {
                    put("email", email.trim())
                    put("password", pass)
                }.toString()

                val res = authPost("auth/v1/token?grant_type=password", body)
                val auth = decodeAuth(res)
                if (auth.accessToken.isNullOrEmpty() || auth.user == null) {
                    val msg = auth.message ?: auth.msg ?: "Giriş yapılamadı"
                    throw IllegalStateException(friendlyError(msg, 400))
                }
                val session = toSession(auth, email.trim())
                sessionStore.save(session)
                _account.value = toAccount(session)
                // Giriş sonrası ilk senkron
                synchronize()
                Unit
            }
        }

    suspend fun signOut(): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val session = sessionStore.load()
                if (session != null && isConfigured()) {
                    runCatching {
                        val req = Request.Builder()
                            .url("$baseUrl/auth/v1/logout")
                            .header("apikey", publishableKey)
                            .header("Authorization", "Bearer ${session.accessToken}")
                            .post("{}".toRequestBody(JSON_MEDIA_TYPE))
                            .build()
                        http.newCall(req).execute().close()
                    }
                }
                sessionStore.clear()
                syncMetadata.edit().clear().apply()
                _pending.value = emptyList()
                _prompt.value = emptyList()
                decided.clear()
                _lastSuccess.value = null
                _account.value = null
            }
        }

    /**
     * Oku → birleştir → koşullu yaz ([CloudSyncEngine]). [auto]: otomatik eşitleme; eksik kaynaklardan "Şimdi değil"
     * denmemiş olanlar [promptSources]'a düşer. Elle eşitlemede hepsi Bulut Hesabı panelinde listelenir.
     */
    suspend fun synchronize(auto: Boolean = false): Result<Unit> = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            if (!isConfigured()) return@withContext Result.success(Unit)
            try {
                var session = sessionStore.load() ?: return@withContext Result.success(Unit)
                syncMetadata.edit().putLong(KEY_LAST_START, System.currentTimeMillis()).apply()
                if (System.currentTimeMillis() >= session.expiresAtMillis - 60_000L) {
                    session = refresh(session) ?: throw IllegalStateException("Oturum süresi doldu, lütfen tekrar giriş yapın.")
                }
                records.useAccount(session.userId)
                val missing = CloudSyncEngine(data, RestStateStore(session), PrefsSyncMemory(session)).run()
                requireSignedIn(session)
                profiles.completeProfileSetup()
                publishMissing(missing, auto)
                val finished = System.currentTimeMillis()
                syncMetadata.edit().putLong(KEY_LAST_SUCCESS, finished).apply()
                _lastSuccess.value = finished
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    /** Eşitleme sürerken çıkış yapıldıysa eski hesabın verisi yazılmaz. */
    private fun requireSignedIn(session: CloudSession) {
        check(sessionStore.load()?.userId == session.userId) { "signed out" }
    }

    private suspend fun publishMissing(missing: List<SourceTransferItem>, auto: Boolean) {
        val open = missing.filter { LocalSyncMerge.urlKey(it.sourceUrl) !in decided }
        if (!auto) {
            _pending.value = missing
            _prompt.value = emptyList()
            return
        }
        // Kullanıcı elle eşitleyip panelde listeye bakıyorsa liste yalnızca daralır.
        val keys = open.mapTo(HashSet()) { LocalSyncMerge.urlKey(it.sourceUrl) }
        _pending.update { shown -> shown.filter { LocalSyncMerge.urlKey(it.sourceUrl) in keys } }
        val hidden = records.snoozed() + _pending.value.map { LocalSyncMerge.urlKey(it.sourceUrl) }
        _prompt.value = open.filter { LocalSyncMerge.urlKey(it.sourceUrl) !in hidden }
    }

    /** PostgREST üzerinden tek satır; `updated_at`'i sunucudaki tetikleyici yazar. */
    private inner class RestStateStore(private val session: CloudSession) : CloudStateStore {

        override suspend fun read(): RemoteCloudSnapshot? {
            val url = table().addQueryParameter("select", "payload,updated_at")
                .addQueryParameter("user_id", "eq.${session.userId}")
                .build()
            return execute(request(url).get().build()) { body ->
                val row = json.parseToJsonElement(body).jsonArray.firstOrNull()?.jsonObject ?: return@execute null
                RemoteCloudSnapshot(
                    transferJson = row["payload"]?.toString() ?: "",
                    updatedAt = row["updated_at"]?.jsonPrimitive?.content ?: "",
                )
            }
        }

        override suspend fun write(payload: String, expected: RemoteCloudSnapshot?): String? {
            requireSignedIn(session)
            val body = buildJsonObject {
                if (expected == null) put("user_id", session.userId)
                put("payload", json.parseToJsonElement(payload))
                put("updated_at", nowUtc())
            }.toString().toRequestBody(JSON_MEDIA_TYPE)
            val req = if (expected == null) {
                // Kayıt yoksa ekle; başka cihaz aynı anda eklediyse dokunma (boş yanıt).
                request(table().build()).header("Prefer", "resolution=ignore-duplicates,return=representation").post(body)
            } else {
                // Yalnızca okuduğumuz kayıt hâlâ duruyorsa güncelle; değiştiyse hiçbir satır eşleşmez (boş yanıt).
                val url = table()
                    .addQueryParameter("user_id", "eq.${session.userId}")
                    .addQueryParameter("updated_at", "eq.${expected.updatedAt}")
                    .build()
                request(url).header("Prefer", "return=representation").patch(body)
            }
            return execute(req.build()) { text ->
                val row = json.parseToJsonElement(text).jsonArray.firstOrNull()?.jsonObject ?: return@execute null
                checkNotNull(row["updated_at"]?.jsonPrimitive?.content) { "updated_at missing" }
            }
        }

        private fun table() = "$baseUrl/rest/v1/play_cloud_state".toHttpUrl().newBuilder()

        private fun request(url: HttpUrl) = Request.Builder()
            .url(url)
            .header("apikey", publishableKey)
            .header("Authorization", "Bearer ${session.accessToken}")

        private fun nowUtc(): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
    }

    /** Son görülen bulut kaydının damgası ve durumu (çıkışta silinir). */
    private inner class PrefsSyncMemory(private val session: CloudSession) : SyncMemory {
        override val stamp: String?
            get() = syncMetadata.getString(KEY_LOCAL_STAMP, null)

        override val baseline: CloudBaseline?
            get() = syncMetadata.getString(KEY_BASELINE, null)?.let { raw ->
                runCatching { json.decodeFromString(CloudBaseline.serializer(), raw) }.getOrNull()
            }

        override suspend fun save(stamp: String, baseline: CloudBaseline) {
            requireSignedIn(session)
            syncMetadata.edit()
                .putString(KEY_LOCAL_STAMP, stamp)
                .putString(KEY_BASELINE, json.encodeToString(CloudBaseline.serializer(), baseline))
                .apply()
        }
    }

    /** "Ekle": kaynaklar bu cihazda [LocalSyncData.install] ile kurulur. Kurulamayan sayısı döner (yeniden kendiliğinden sorulmaz). */
    suspend fun addSources(items: List<SourceTransferItem>): Int {
        _installing.value = true
        val failed = ArrayList<SourceTransferItem>()
        try {
            for (item in items) if (!data.install(item)) failed += item
        } finally {
            _installing.value = false
            settle(items)
        }
        data.snooze(failed)
        return failed.size
    }

    /** "Şimdi değil": buluttan silinmez, bu cihazda bir daha kendiliğinden sorulmaz. */
    suspend fun snoozeSources(items: List<SourceTransferItem>) {
        settle(items)
        data.snooze(items)
    }

    /** "Sil" (onaylandı): buluttan ve eşitlenen tüm cihazlardan kalkar. */
    suspend fun deleteSource(item: SourceTransferItem) {
        settle(listOf(item))
        data.deleteEverywhere(item)
    }

    private fun settle(items: List<SourceTransferItem>) {
        val keys = items.mapTo(HashSet()) { LocalSyncMerge.urlKey(it.sourceUrl) }
        decided += keys
        val stillOpen = { list: List<SourceTransferItem> -> list.filter { LocalSyncMerge.urlKey(it.sourceUrl) !in keys } }
        _pending.update(stillOpen)
        _prompt.update(stillOpen)
    }

    private suspend fun refresh(session: CloudSession): CloudSession? {
        val body = buildJsonObject {
            put("refresh_token", session.refreshToken)
        }.toString()

        return runCatching {
            val res = authPost("auth/v1/token?grant_type=refresh_token", body)
            val auth = decodeAuth(res)
            val newSession = toSession(auth, session.email)
            sessionStore.save(newSession)
            _account.value = toAccount(newSession)
            newSession
        }.getOrNull()
    }

    private suspend fun authPost(path: String, bodyJson: String): String {
        val req = Request.Builder()
            .url("$baseUrl/$path")
            .header("apikey", publishableKey)
            .header("Content-Type", "application/json")
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return execute(req) { it }
    }

    private suspend fun <T> execute(req: Request, parser: (String) -> T): T =
        withContext(Dispatchers.IO) {
            http.newCall(req).execute().use { res ->
                val body = res.body?.string() ?: ""
                if (!res.isSuccessful) {
                    val msg = friendlyError(body, res.code)
                    throw IllegalStateException(msg)
                }
                parser(body)
            }
        }

    private fun decodeAuth(body: String): AuthResponse =
        json.decodeFromString(AuthResponse.serializer(), body)

    private fun toSession(auth: AuthResponse, email: String): CloudSession {
        val token = auth.accessToken ?: ""
        val refresh = auth.refreshToken ?: ""
        val expiresAt = System.currentTimeMillis() + ((auth.expiresIn ?: 3600L) * 1000L)
        val uid = auth.user?.id ?: ""
        return CloudSession(
            userId = uid,
            email = email,
            accessToken = token,
            refreshToken = refresh,
            expiresAtMillis = expiresAt,
        )
    }

    private fun friendlyError(raw: String, code: Int): String {
        val parsed = runCatching { json.decodeFromString(JsonObject.serializer(), raw) }.getOrNull()
        val errorDesc = parsed?.get("error_description")?.jsonPrimitive?.content
        val msg = parsed?.get("msg")?.jsonPrimitive?.content
            ?: parsed?.get("message")?.jsonPrimitive?.content
            ?: errorDesc
        return when {
            msg?.contains("Invalid login credentials", ignoreCase = true) == true -> "Geçersiz e-posta veya şifre."
            msg?.contains("User already registered", ignoreCase = true) == true -> "Bu e-posta adresi zaten kayıtlı."
            msg?.contains("Email not confirmed", ignoreCase = true) == true -> "E-posta henüz onaylanmamış. Lütfen gelen kutunuzu kontrol edin veya Supabase panelinden 'Confirm email' kapatın."
            msg?.contains("Password should be at least", ignoreCase = true) == true -> "Şifre en az 6 karakter olmalıdır."
            msg?.contains("rate limit", ignoreCase = true) == true || code == 429 -> "Çok fazla e-posta isteği yapıldı, lütfen biraz bekleyin."
            !msg.isNullOrBlank() -> msg
            else -> "Bağlantı hatası ($code)"
        }
    }

    private class EncryptedCloudSessionStore(context: Context) {
        private val prefs = context.getSharedPreferences("cloud_auth_secure", Context.MODE_PRIVATE)
        private val alias = "com.kaan.play.supabase.session.v1"
        private val json = Json { ignoreUnknownKeys = true }

        fun load(): CloudSession? {
            val encoded = prefs.getString(SESSION_KEY, null) ?: return null
            return runCatching {
                val full = Base64.decode(encoded, Base64.NO_WRAP)
                if (full.size <= IV_LENGTH) return null
                val iv = full.copyOfRange(0, IV_LENGTH)
                val cipherBytes = full.copyOfRange(IV_LENGTH, full.size)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                val key = getOrCreateSecretKey()
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                val plain = cipher.doFinal(cipherBytes).toString(Charsets.UTF_8)
                json.decodeFromString(CloudSession.serializer(), plain)
            }.getOrNull()
        }

        fun save(session: CloudSession) {
            runCatching {
                val plain = json.encodeToString(CloudSession.serializer(), session)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                val key = getOrCreateSecretKey()
                cipher.init(Cipher.ENCRYPT_MODE, key)
                val iv = cipher.iv
                val cipherBytes = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
                val full = ByteArray(iv.size + cipherBytes.size)
                System.arraycopy(iv, 0, full, 0, iv.size)
                System.arraycopy(cipherBytes, 0, full, iv.size, cipherBytes.size)
                val encoded = Base64.encodeToString(full, Base64.NO_WRAP)
                prefs.edit().putString(SESSION_KEY, encoded).apply()
            }
        }

        fun clear() {
            prefs.edit().remove(SESSION_KEY).apply()
        }

        private fun getOrCreateSecretKey(): SecretKey {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (keyStore.containsAlias(alias)) {
                return (keyStore.getEntry(alias, null) as KeyStore.SecretKeyEntry).secretKey
            }
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            generator.init(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            return generator.generateKey()
        }

        companion object {
            private const val SESSION_KEY = "session_ciphertext"
            private const val IV_LENGTH = 12
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /** Bu cihazın buluta son yazdığında sunucunun döndürdüğü `updated_at` (yerel durumun damgası). */
        private const val KEY_LOCAL_STAMP = "local_sources_stamp"
        private const val KEY_BASELINE = "last_seen_state"
        private const val KEY_LAST_START = "last_sync_start"
        private const val KEY_LAST_SUCCESS = "last_sync_success"
    }
}
