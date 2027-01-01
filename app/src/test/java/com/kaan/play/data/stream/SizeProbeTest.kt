package com.kaan.play.data.stream

import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** Uzantısız HLS/DASH listesinin boyutu dosya boyutu sanılmaz; küçük düz dosyanın boyutu eskisi gibi bildirilir (1.4.5). */
class SizeProbeTest {

    private val server = MockWebServer()
    private val seen = CopyOnWriteArrayList<RecordedRequest>()

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.close()

    private fun serve(length: Long, type: String, body: String?, getCode: Int = 200) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                seen += request
                if (request.method == "HEAD") {
                    return MockResponse.Builder().code(200).setHeader("Content-Type", type).setHeader("Content-Length", length).build()
                }
                return MockResponse.Builder().code(getCode).setHeader("Content-Type", type).body(body.orEmpty()).build()
            }
        }
    }

    private fun size(): Long? = runBlocking {
        val url = server.url("/play/abc").toString()
        SizeProbe(OkHttpClient()).size(
            PlayableStream(StreamSource(1, "Sahte"), url, 1080, null, mapOf("Referer" to "https://site.example/"), emptyList()),
        )
    }

    @Test
    fun `uzantisiz kucuk HLS listesinin boyutu dosya boyutu sayilmaz`() {
        serve(553, "application/octet-stream", "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nv.m3u8\n")
        assertNull(size())
        assertEquals("başlıklar içerik isteğine de gider", "https://site.example/", seen.last().headers["Referer"])
    }

    @Test
    fun `uzantisiz kucuk DASH listesinin boyutu dosya boyutu sayilmaz`() {
        serve(900, "application/octet-stream", "﻿<?xml version=\"1.0\"?>\n<MPD type=\"static\"></MPD>")
        assertNull(size())
    }

    @Test
    fun `kucuk sahte video boyutuyla bildirilir`() {
        serve(1_000_000, "video/mp4", "\u0000\u0000\u0000\u0018ftypmp42")
        assertEquals(1_000_000L, size())
    }

    @Test
    fun `liste oldugunu soyleyen ama video olan kucuk dosya boyutuyla bildirilir`() {
        serve(1_000_000, "application/vnd.apple.mpegurl", "\u0000\u0000\u0000\u0018ftypmp42")
        assertEquals(1_000_000L, size())
    }

    @Test
    fun `buyuk dosyada icerik istenmez`() {
        serve(900_000_000, "video/mp4", null)
        assertEquals(900_000_000L, size())
        assertEquals(listOf("HEAD"), seen.map { it.method })
    }

    @Test
    fun `icerigi okunamayan kucuk yanitin boyutu bilinmiyor sayilir`() {
        serve(553, "application/octet-stream", "", getCode = 403)
        assertNull(size())
    }
}
