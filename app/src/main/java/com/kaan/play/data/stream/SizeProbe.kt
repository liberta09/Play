package com.kaan.play.data.stream
import com.kaan.play.ui.player.PlaybackController

import com.kaan.play.data.net.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Doğrudan HTTP kaynağın dosya boyutunu HEAD isteğinin `Content-Length`'inden bulur (akışın `proxyHeaders`'ı da gönderilir).
 * Hata, zaman aşımı, HTML cevap, 0 ya da bilinmeyen boyut sessizce null döner: oynatmayı hiçbir zaman geciktirmez ve hata göstermez.
 *
 * Video olamayacak kadar küçük yanıtta ([SourceMediaRules.MIN_MOVIE_BYTES] altı) ilk baytlara bakılır: uzantısız bir HLS/DASH
 * listesinin boyutu (birkaç yüz bayt) dosya boyutu değildir, null döner (1.4.5). Karar içeriğe göredir, `Content-Type`'a değil.
 */
class SizeProbe(client: OkHttpClient, timeoutMs: Long = 5_000L) {

    private val http = client.newBuilder().callTimeout(timeoutMs, TimeUnit.MILLISECONDS).build()
    private val peekHttp = client.newBuilder().callTimeout(PEEK_TIMEOUT_MS, TimeUnit.MILLISECONDS).build()

    suspend fun size(stream: PlayableStream): Long? {
        val url = stream.url.toHttpUrlOrNull() ?: return null
        return try {
            val request = Request.Builder().url(url).head().apply {
                header("User-Agent", stream.headers["User-Agent"] ?: PlaybackController.DEFAULT_USER_AGENT)
                stream.headers.forEach { (k, v) -> header(k, v) }
            }.build()
            val length = http.newCall(request).await().use { response ->
                if (!response.isSuccessful) return null
                if (response.header("Content-Type")?.startsWith("text/", ignoreCase = true) == true) return null
                response.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0 }
            } ?: return null
            if (length >= SourceMediaRules.MIN_MOVIE_BYTES || isPlainFile(request)) length else null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /** Küçük yanıtın içeriği okunabildi ve oynatma listesi değil. */
    private suspend fun isPlainFile(head: Request): Boolean = withContext(Dispatchers.IO) {
        val request = head.newBuilder().get().apply {
            if (head.header("Range") == null) header("Range", "bytes=0-${PEEK_BYTES - 1}")
        }.build()
        peekHttp.newCall(request).await().use { response ->
            if (!response.isSuccessful) return@use false
            val source = response.body.source()
            source.request(PEEK_BYTES)
            !SourceMediaRules.isManifestBody(source.buffer.snapshot(minOf(source.buffer.size, PEEK_BYTES).toInt()).utf8())
        }
    }

    private companion object {
        const val PEEK_TIMEOUT_MS = 2_500L
        const val PEEK_BYTES = 1_024L
    }
}
