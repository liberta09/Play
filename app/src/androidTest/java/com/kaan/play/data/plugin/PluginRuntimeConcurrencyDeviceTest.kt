package com.kaan.play.data.plugin

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kaan.play.data.plugin.runtime.PluginOutcome
import com.kaan.play.data.plugin.runtime.PluginRequest
import com.kaan.play.data.plugin.runtime.PluginRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Kaynak aramada olduğu gibi birçok eklenti aynı anda başlar, çalışır ve kapanır. quickjs-kt 1.0.15'te ortak JNI başvuruları
 * iki kez siliniyor ve ART süreci durduruyordu (1.4.5). Çökme testte hata değil, sürecin ölmesi olarak görünür.
 *
 * `connectedAndroidTest` uygulamayı verisiyle kaldırır: yalnızca boş sanal cihazda çalıştırılır.
 */
@RunWith(AndroidJUnit4::class)
class PluginRuntimeConcurrencyDeviceTest {

    private val plugin = """
        module.exports = { getStreams: async function (tmdbId) {
          const list = [];
          for (let i = 0; i < 20; i++) { const u = new URL('https://cdn.example/' + tmdbId + '/' + i); list.push(u.href); }
          await new Promise(r => setTimeout(r, Number(tmdbId) % 7));
          return list.map(u => ({ name: 'Deneme', url: u, quality: '720p' }));
        } };
    """.trimIndent()

    @Test
    fun manyPluginsStartRunAndCloseTogether() = runBlocking {
        val rt = PluginRuntime(OkHttpClient(), "REAL_KEY", maxConcurrent = PARALLEL)
        repeat(ROUNDS) { round ->
            val outcomes = (0 until PARALLEL * 2).map { i ->
                async(Dispatchers.Default) { rt.run(plugin, PluginRequest("${round * 100 + i}", "movie"), "p$i", 20_000) }
            }.awaitAll()
            outcomes.forEach { assertEquals("tur $round: $it", 20, (it as? PluginOutcome.Success)?.streams?.size) }
        }
    }

    /** Sonsuz özyineleme betik hatasıdır; süreci düşürmez. */
    @Test
    fun endlessRecursionIsAScriptError() = runBlocking {
        val rt = PluginRuntime(OkHttpClient(), "REAL_KEY", maxConcurrent = PARALLEL)
        val out = rt.run("module.exports = { getStreams: async () => { const f = (n) => f(n + 1) + 1; return f(0); } };", PluginRequest("1", "movie"), "r", 20_000)
        assertTrue("$out", out is PluginOutcome.Failure && out.reason == PluginOutcome.Reason.Script)
    }

    private companion object {
        const val PARALLEL = 6
        const val ROUNDS = 60
    }
}
