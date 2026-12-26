package com.kaan.play.data.cloudstream

import com.kaan.play.data.addon.AddonException
import com.kaan.play.data.addon.ManifestFetcher
import com.kaan.play.data.db.AddonDao
import com.kaan.play.data.db.AddonEntity
import com.kaan.play.data.db.AddonType
import com.kaan.play.data.db.PluginDao
import com.kaan.play.data.db.PluginEntity
import com.kaan.play.data.addon.AddonRepository
import com.kaan.play.data.plugin.PluginCodeFetcher
import com.kaan.play.data.plugin.PluginCodeStore
import com.kaan.play.data.plugin.PluginRepository
import com.kaan.play.data.plugin.PluginUpdater
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** CloudStream depo güncellemesi: gerçek `.cs3` indirme/özet doğrulama ve güvenli değiştirme ile (sahte sunucu). */
class CsRepositoryUpdateTest {

    private class Db {
        val addonRows = MutableStateFlow<List<AddonEntity>>(emptyList())
        val pluginRows = MutableStateFlow<List<PluginEntity>>(emptyList())
        private var nextId = 1L

        val addons = object : AddonDao {
            override fun observeOfType(type: AddonType): Flow<List<AddonEntity>> = addonRows.map { r -> r.filter { it.type == type } }
            override suspend fun enabledOfType(type: AddonType) = addonRows.value.filter { it.type == type && it.enabled }
            override suspend fun countBySourceUrl(url: String) = addonRows.value.count { it.sourceUrl == url }
            override suspend fun countOfType(type: AddonType) = addonRows.value.count { it.type == type }
            override suspend fun insert(entity: AddonEntity): Long {
                val id = nextId++
                addonRows.value += entity.copy(id = id)
                return id
            }
            override suspend fun setEnabled(id: Long, enabled: Boolean) {}
            override suspend fun setAllEnabledOfType(type: AddonType, enabled: Boolean) {}
            override suspend fun delete(id: Long) { addonRows.value = addonRows.value.filterNot { it.id == id } }
            override suspend fun updateInfo(id: Long, name: String, version: String?, description: String?, manifestJson: String) {}
            override suspend fun byId(id: Long) = addonRows.value.firstOrNull { it.id == id }
        }

        val plugins = object : PluginDao {
            override fun observeAll(): Flow<List<PluginEntity>> = pluginRows
            override suspend fun ofRepo(repoId: Long) = pluginRows.value.filter { it.repoId == repoId }
            override suspend fun byId(id: Long) = pluginRows.value.firstOrNull { it.id == id }
            override suspend fun enabled() = pluginRows.value.filter { it.enabled }
            override fun observeOfType(type: AddonType): Flow<List<PluginEntity>> = pluginRows
            override suspend fun enabledOfType(type: AddonType) = pluginRows.value.filter { it.enabled }
            override suspend fun insert(entity: PluginEntity): Long = synchronized(this@Db) {
                if (pluginRows.value.any { it.repoId == entity.repoId && it.pluginId == entity.pluginId }) return -1L
                val id = nextId++
                pluginRows.value += entity.copy(id = id)
                id
            }
            override suspend fun updateInfo(
                id: Long, name: String, version: String?, description: String?,
                filename: String, scriptUrl: String, supportedTypes: String,
                contentLanguage: String, hasSettings: Boolean, sha256: String, sizeBytes: Long,
            ) = synchronized(this@Db) {
                pluginRows.value = pluginRows.value.map {
                    if (it.id == id) it.copy(name = name, version = version, sha256 = sha256, sizeBytes = sizeBytes, scriptUrl = scriptUrl) else it
                }
            }
            override suspend fun setEnabled(id: Long, enabled: Boolean) {
                pluginRows.value = pluginRows.value.map { if (it.id == id) it.copy(enabled = enabled) else it }
            }
            override suspend fun setEnabledForRepo(repoId: Long, enabled: Boolean) {}
            override suspend fun setAllEnabledOfType(type: AddonType, enabled: Boolean) {}
            override suspend fun setAllEnabled(enabled: Boolean) {}
            override suspend fun delete(id: Long) { pluginRows.value = pluginRows.value.filterNot { it.id == id } }
        }
    }

    private val server = MockWebServer()
    private val files = HashMap<String, ByteArray>()
    private val lists = HashMap<String, String>()
    private val dir = File.createTempFile("csupd", "").also { it.delete(); it.mkdirs() }
    private val store = CsDexStore(dir)
    private val db = Db()
    private val repoUrl = "https://repo.test/repo.json"
    private val listUrl = "https://repo.test/plugins.json"
    private val discovered = ArrayList<List<PluginRepoItem>>()

    private val repos: CsRepository

    init {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val bytes = files[request.url.encodedPath] ?: return MockResponse.Builder().code(404).build()
                return MockResponse.Builder().body(Buffer().write(bytes)).build()
            }
        }
        server.start()
        lists[repoUrl] = """{"name":"Deneme CS","pluginLists":["$listUrl"]}"""
        repos = CsRepository(
            addonDao = db.addons,
            pluginDao = db.plugins,
            fetcher = ManifestFetcher { url -> lists[url] ?: throw AddonException(AddonException.Kind.Http, "404") },
            httpClient = OkHttpClient(),
            store = store,
            loader = object : PluginDexLoader {
                override suspend fun loadPlugin(dexFile: File, className: String, pluginId: String) = CsApiResult.NoApiRegistered(pluginId)
            },
            onSubReposDiscovered = { _, subs -> discovered += subs },
        )
    }

    @After
    fun tearDown() {
        server.close()
        dir.walkBottomUp().forEach { it.setWritable(true); it.delete() }
    }

    private fun cs3(dex: String): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("classes.dex")); z.write(dex.toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("manifest.json")); z.write("""{"pluginClassName":"x.$dex","version":1}""".toByteArray()); z.closeEntry()
        }
        return out.toByteArray()
    }

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    /** Sunucuya `.cs3` koyar; [hashOf] verilirse listede o baytların özeti yazılır (bozuk dosya senaryosu). */
    private fun serve(id: String, dex: String, version: Int, hashOf: ByteArray? = null): String {
        val bytes = cs3(dex)
        files["/$id.cs3"] = bytes
        val h = sha(hashOf ?: bytes)
        return """{"name":"Eklenti $id","internalName":"$id","url":"${server.url("/$id.cs3")}","version":$version,"status":1,"fileHash":"sha256-$h"}"""
    }

    private fun publish(vararg entries: String) { lists[listUrl] = "[${entries.joinToString(",")}]" }

    private fun row(id: String) = db.pluginRows.value.single { it.pluginId == id }
    private fun dexText(id: String) = store.dexFile(row(id).id).readText()

    @Test
    fun changedAddedRemovedAndEnabledStateKept() = runTest {
        publish(serve("a", "a-v1", 1), serve("b", "b-v1", 1))
        repos.addFetched(repoUrl, lists.getValue(repoUrl))
        val repoId = db.addonRows.value.single().id
        repos.setEnabled(row("a").id, false)
        assertTrue(repos.checkForUpdates(repoId).isEmpty)

        // a: aynı sürüm, farklı dosya; b: kalktı; c: yeni.
        publish(serve("a", "a-v1-fix", 1), serve("c", "c-v1", 1))
        val plan = repos.checkForUpdates(repoId)
        assertEquals(listOf("Eklenti a"), plan.changed)
        assertEquals(listOf("Eklenti c"), plan.added)
        assertEquals(listOf("Eklenti b"), plan.removed)

        val bId = row("b").id
        val result = repos.applyUpdate(plan)
        assertEquals(CsUpdateResult(updated = 3, skipped = 0, codeReplaced = true), result)
        assertEquals("a-v1-fix", dexText("a"))
        assertFalse("kapalı eklenti kapalı kalmalı", row("a").enabled)
        assertTrue("yeni eklenti açık gelir (RepoInstallPolicy)", row("c").enabled)
        assertFalse(store.dexFile(bId).exists())
        assertEquals(setOf("a", "c"), db.pluginRows.value.map { it.pluginId }.toSet())
        assertTrue(repos.checkForUpdates(repoId).isEmpty)

        // Sürüm arttı.
        publish(serve("a", "a-v2", 2), serve("c", "c-v1", 1))
        val p2 = repos.checkForUpdates(repoId)
        assertEquals(listOf("Eklenti a"), p2.changed)
        repos.applyUpdate(p2)
        assertEquals("2", row("a").version)
        assertEquals("a-v2", dexText("a"))

        // Sürüm geriye gitti: güncelleme değil.
        publish(serve("a", "a-v0", 1), serve("c", "c-v1", 1))
        assertTrue(repos.checkForUpdates(repoId).isEmpty)
    }

    /** Otomatik güncelleme CloudStream eklentisini silmez; elle güncellemede onayla silinir. */
    @Test
    fun automaticUpdateNeverRemovesButManualUpdateDoes() = runTest {
        publish(serve("a", "a-v1", 1), serve("b", "b-v1", 1))
        repos.addFetched(repoUrl, lists.getValue(repoUrl))
        val repo = repos.repos.first().single()
        val updater = PluginUpdater(
            PluginRepository(db.addons, db.plugins, ManifestFetcher { "{}" }, PluginCodeFetcher { _, _ -> "" }, object : PluginCodeStore {
                override fun write(pluginId: Long, code: String) {}
                override fun read(pluginId: Long): String? = null
                override fun delete(pluginId: Long) {}
            }),
            repos,
            AddonRepository(db.addons, ManifestFetcher { "{}" }),
        )
        val bId = row("b").id

        publish(serve("a", "a-v2", 2), serve("c", "c-v1", 1))
        val auto = updater.checkOne(updater.cs(repo, removeMissing = false))!!
        assertEquals(listOf("Eklenti a"), auto.changed)
        assertEquals(listOf("Eklenti c"), auto.added)
        assertTrue(auto.removed.isEmpty())
        assertEquals(2, updater.applyAll(listOf(auto)).updated)
        assertEquals("a-v2", dexText("a"))
        assertEquals(setOf("a", "b", "c"), db.pluginRows.value.map { it.pluginId }.toSet())
        assertTrue(store.dexFile(bId).exists())

        // Yalnızca silme: otomatikte güncelleme yok.
        assertNull(updater.checkOne(updater.cs(repo, removeMissing = false)))

        val manual = updater.checkOne(updater.cs(repo))!!
        assertEquals(listOf("Eklenti b"), manual.removed)
        updater.applyAll(listOf(manual))
        assertEquals(setOf("a", "c"), db.pluginRows.value.map { it.pluginId }.toSet())
        assertFalse(store.dexFile(bId).exists())
    }

    @Test
    fun brokenDownloadKeepsOldFileAndRecord() = runTest {
        publish(serve("a", "a-v1", 1))
        repos.addFetched(repoUrl, lists.getValue(repoUrl))
        val repoId = db.addonRows.value.single().id
        val before = row("a")

        // Listede v2'nin özeti var ama sunucudaki dosya başka (yarım/bozuk).
        publish(serve("a", "a-bozuk", 2, hashOf = cs3("a-v2")))
        val plan = repos.checkForUpdates(repoId)
        assertEquals(listOf("Eklenti a"), plan.changed)
        val r = repos.applyUpdate(plan)
        assertEquals(CsUpdateResult(updated = 0, skipped = 1, codeReplaced = false), r)
        assertEquals("a-v1", dexText("a"))
        assertEquals(before, row("a"))
        assertEquals("geçici dosya kalmamalı", setOf("${before.id}.dex", "${before.id}.manifest"), dir.list()!!.toSet())

        // Sunucu dosyası bulunamıyor: yine eski kod kalır.
        files.remove("/a.cs3")
        assertEquals(1, repos.applyUpdate(plan).skipped)
        assertEquals("a-v1", dexText("a"))
    }

    @Test
    fun failedListDoesNotRemoveAndAllFailedIsAnError() = runTest {
        val list2 = "https://repo.test/plugins2.json"
        lists[repoUrl] = """{"name":"Deneme CS","pluginLists":["$listUrl","$list2"]}"""
        publish(serve("a", "a-v1", 1))
        lists[list2] = "[${serve("b", "b-v1", 1)}]"
        repos.addFetched(repoUrl, lists.getValue(repoUrl))
        val repoId = db.addonRows.value.single().id

        lists.remove(list2) // ikinci liste geçici olarak yok
        assertTrue("indirilemeyen listedeki eklenti kaldırılmış sayılmaz", repos.checkForUpdates(repoId).removed.isEmpty())

        lists.remove(listUrl)
        try { repos.checkForUpdates(repoId); fail() } catch (_: AddonException) {}

        lists.remove(repoUrl)
        try { repos.checkForUpdates(repoId); fail() } catch (_: AddonException) {}
        assertEquals(2, db.pluginRows.value.size)
    }

    @Test
    fun newSubReposGoToConsentOnApply() = runTest {
        publish(serve("a", "a-v1", 1))
        repos.addFetched(repoUrl, lists.getValue(repoUrl))
        val repoId = db.addonRows.value.single().id
        lists[repoUrl] = """{"name":"Deneme CS","pluginLists":["$listUrl"],"repositories":["https://other.test/repo.json"]}"""
        publish(serve("a", "a-v2", 2))
        val plan = repos.checkForUpdates(repoId)
        assertTrue(discovered.isEmpty()) // denetim onaya bir şey göndermez
        repos.applyUpdate(plan)
        assertEquals(listOf("https://other.test/repo.json"), discovered.single().map { it.url })
    }

    @Test
    fun directCs3RepoIsComparedByFileHash() = runTest {
        files["/tek.cs3"] = cs3("tek-v1")
        val url = server.url("/tek.cs3").toString()
        repos.addDirectCs3(url)
        val repoId = db.addonRows.value.single().id
        assertTrue(repos.checkForUpdates(repoId).isEmpty)
        assertEquals(1, dir.list()!!.count { it.endsWith(".dex") }) // denetimin geçici dosyası silindi

        files["/tek.cs3"] = cs3("tek-v1-fix")
        val plan = repos.checkForUpdates(repoId)
        assertEquals(1, plan.changed.size)
        assertTrue(repos.applyUpdate(plan).codeReplaced)
        assertEquals("tek-v1-fix", store.dexFile(db.pluginRows.value.single().id).readText())
    }
}
