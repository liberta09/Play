package com.kaan.play.data.sync

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.kaan.play.data.sync.local.CloudBaseline
import com.kaan.play.data.sync.local.LocalSyncMerge
import com.kaan.play.data.sync.local.LocalSyncPlan
import com.kaan.play.data.sync.local.SourceSyncRecords
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

internal class TestPreferencesStore : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())
    override val data: Flow<Preferences> = state
    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
        transform(state.value).also { state.value = it }
}

/** İki cihaz + tek bulut kaydı: oku → birleştir → koşullu yaz döngüsünün uçtan uca kuralları (ağ ve Android yok). */
class CloudSyncEngineTest {

    private var clock = 1_000_000L

    /** Sunucu: her yazmada `updated_at` ilerler; koşul tutmazsa yazmaz. */
    private inner class Cloud : CloudStateStore {
        var row: RemoteCloudSnapshot? = null
        var writes = 0
        private var tick = 0

        /** Bir sonraki koşullu yazmadan hemen önce araya giren başka cihaz. */
        var beforeWrite: (suspend () -> Unit)? = null

        override suspend fun read() = row

        override suspend fun write(payload: String, expected: RemoteCloudSnapshot?): String? {
            beforeWrite?.let { beforeWrite = null; it() }
            if (row?.updatedAt != expected?.updatedAt) return null
            return force(payload)
        }

        fun force(payload: String): String {
            writes++
            tick++
            val stamp = "2026-12-30T10:%02d:%02d.000001+00:00".format(tick / 60, tick % 60)
            row = RemoteCloudSnapshot(payload, stamp)
            return stamp
        }

        val transfer get() = LocalSyncMerge.decodeTransfer(row!!.transferJson)
        val urls get() = transfer.sources.map { it.sourceUrl }.toSet()
    }

    private inner class Device(private val cloud: Cloud) : SyncDevice, SyncMemory {
        val records = SourceSyncRecords(TestPreferencesStore()) { clock }
        val sources = LinkedHashMap<String, SourceTransferItem>()
        var profiles = listOf(LocalProfileSummary("p1", "Ev"))
        var library = LocalProfileBackup()
        var playing = false
        var missing: List<SourceTransferItem> = emptyList()
        override var stamp: String? = null
        override var baseline: CloudBaseline? = null

        suspend fun add(url: String, item: SourceTransferItem = SourceTransferItem("NUVIO_ADDON", url)) {
            sources[url] = item.copy(addedAt = ++clock)
            records.recordAdded(url)
        }

        suspend fun userDelete(url: String) {
            clock++
            records.recordDeleted(url, sources.remove(url)?.addedAt ?: 0L)
        }

        suspend fun sync() {
            clock++
            missing = CloudSyncEngine(this, cloud, this) { clock }.run()
        }

        override suspend fun activeProfileId() = "p1"
        override suspend fun exportForMerge() = export().copy(profiles = profiles)
        override suspend fun export(): LocalProfileTransfer {
            val added = records.addedAt()
            return LocalSyncMerge.snapshot(
                profiles, mapOf("p1" to library),
                sources.values.map { it.copy(addedAt = maxOf(it.addedAt, added[LocalSyncMerge.urlKey(it.sourceUrl)] ?: 0L)) },
                "cihaz", deletedSources = records.deleted.first(),
            )
        }

        override suspend fun apply(plan: LocalSyncPlan, before: LocalProfileTransfer) {
            profiles = LocalSyncMerge.reconcileProfiles(profiles, before.profiles, plan.profiles, plan.remappedProfileIds)
            library = plan.libraries["p1"] ?: library
            records.applyMerged(plan)
            if (!playing) plan.removedSources.forEach { sources.remove(it.sourceUrl) }
            plan.sourceStates.forEach { s -> sources[s.sourceUrl]?.let { sources[s.sourceUrl] = s.copy(addedAt = it.addedAt) } }
        }

        override suspend fun save(stamp: String, baseline: CloudBaseline) {
            this.stamp = stamp
            this.baseline = baseline
        }
    }

    private val a = "https://a.example/manifest.json"
    private val b = "https://b.example/repo.json"

    /** 1.4.3'ün yazdığı yük: silme kaydı ve eklenme anı alanları yok. */
    private fun oldPayload(transfer: LocalProfileTransfer): String =
        LocalSyncMerge.encode(transfer.copy(deletedSources = emptyList(), sources = transfer.sources.map { it.copy(addedAt = 0) }))
            .replace(",\"deletedSources\":[]", "").replace(",\"addedAt\":0", "")

    private suspend fun pair(): Triple<Cloud, Device, Device> {
        val cloud = Cloud()
        val tv = Device(cloud)
        val phone = Device(cloud)
        for (d in listOf(tv, phone)) { d.add(a); d.add(b, SourceTransferItem("CLOUDSTREAM_REPO", b, plugins = listOf(PluginStateTransfer("x", true), PluginStateTransfer("y", true)))) }
        tv.sync(); phone.sync(); tv.sync()
        return Triple(cloud, tv, phone)
    }

    @Test
    fun deletionSpreadsToEveryDeviceAndTheCloud() = runTest {
        val (cloud, tv, phone) = pair()
        phone.userDelete(a)
        phone.sync()
        assertEquals(setOf(b), cloud.urls)
        tv.sync()
        assertEquals(setOf(b), tv.sources.keys)
        assertTrue(tv.missing.isEmpty())
        phone.sync()
        assertTrue("silinen kaynak yeniden sorulmaz", phone.missing.isEmpty())
    }

    @Test
    fun reAddedSourceWinsOverTheDeletion() = runTest {
        val (cloud, tv, phone) = pair()
        phone.userDelete(a); phone.sync(); tv.sync()
        tv.add(a); tv.sync()
        assertEquals(setOf(a, b), cloud.urls)
        assertTrue(cloud.transfer.deletedSources.isEmpty())
        phone.sync()
        assertEquals("silen cihazda onaya düşer", listOf(a), phone.missing.map { it.sourceUrl })
        tv.sync()
        assertTrue("ekleyen cihazda kalır", a in tv.sources)
        assertTrue(phone.records.deleted.first().isEmpty())
    }

    @Test
    fun deleteFromPendingListRemovesItEverywhere() = runTest {
        val (cloud, tv, phone) = pair()
        val c = "https://c.example/manifest.json"
        tv.add(c); tv.sync(); phone.sync()
        val asked = phone.missing.single()
        clock++
        phone.records.recordDeleted(asked.sourceUrl, asked.addedAt)
        phone.sync(); tv.sync()
        assertFalse(c in cloud.urls)
        assertFalse(c in tv.sources)
    }

    @Test
    fun pendingMissingSignedOutOrEmptyDataIsNeverADeletion() = runTest {
        val (cloud, tv, phone) = pair()
        // Onaylanmamış kaynak buluttan silinmez.
        val c = "https://c.example/manifest.json"
        tv.add(c); tv.sync(); phone.sync(); phone.sync()
        assertTrue(c in cloud.urls)
        // Kaynağı kayıtsız kaybeden cihaz (yükleme hatası, sıfırlanmış uygulama) başkasından silmez.
        phone.sources.clear()
        phone.sync()
        assertEquals(setOf(a, b, c), cloud.urls)
        // Boş bulut yükü yereli silmez.
        cloud.force("{}")
        tv.sync()
        assertEquals(setOf(a, b, c), tv.sources.keys)
        assertEquals(setOf(a, b, c), cloud.urls)
    }

    @Test
    fun undecodablePayloadIsNotOverwrittenAndDeletesNothing() = runTest {
        val (cloud, tv, _) = pair()
        cloud.force("""{"sources":"bozuk"}""")
        val writes = cloud.writes
        try {
            tv.sync()
            fail("hata beklenirdi")
        } catch (_: IllegalArgumentException) {
        }
        assertEquals(writes, cloud.writes)
        assertEquals(setOf(a, b), tv.sources.keys)
    }

    @Test
    fun simultaneousWriteIsMergedNotOverwritten() = runTest {
        val (cloud, tv, phone) = pair()
        val c = "https://c.example/manifest.json"
        phone.library = LocalProfileBackup(history = listOf(HistoryBackup(1, "movie", 0, 0, 50, 100, 500, "F", null)))
        tv.add(c)
        cloud.beforeWrite = { phone.sync() }
        tv.sync()
        assertTrue(c in cloud.urls)
        val history = LocalSyncMerge.decodeBackup(cloud.transfer.backups["p1"])!!.history
        assertEquals("telefonun yazdığı korunur", listOf(50L), history.map { it.positionMs })
        assertEquals(50L, tv.library.history.single().positionMs)
    }

    @Test
    fun firstWriteRaceDoesNotLoseTheOtherDevice() = runTest {
        val cloud = Cloud()
        val tv = Device(cloud); val phone = Device(cloud)
        tv.add(a); phone.add(b)
        cloud.beforeWrite = { phone.sync() }
        tv.sync()
        assertEquals(setOf(a, b), cloud.urls)
    }

    @Test
    fun conflictForeverGivesUpWithoutWriting() = runTest {
        val cloud = Cloud()
        val stubborn = object : CloudStateStore {
            override suspend fun read() = cloud.read()
            override suspend fun write(payload: String, expected: RemoteCloudSnapshot?): String? = null
        }
        try {
            CloudSyncEngine(Device(cloud), stubborn, Device(cloud)).run()
            fail("çakışma beklenirdi")
        } catch (_: CloudWriteConflict) {
        }
    }

    @Test
    fun unsyncedLocalChangesSurviveANewerCloud() = runTest {
        val (cloud, tv, phone) = pair()
        // Telefon: katalog kapattı, x eklentisini kapattı, profili yeniden adlandırdı; henüz yüklemedi.
        phone.sources[a] = phone.sources[a]!!.copy(disabledCatalogs = listOf("movie:top"))
        phone.sources[b] = phone.sources[b]!!.let { s -> s.copy(plugins = s.plugins.map { if (it.pluginId == "x") it.copy(enabled = false) else it }) }
        phone.profiles = listOf(LocalProfileSummary("p1", "Salon"))
        // TV bu arada başka şeyler değiştirdi ve yükledi: bulut daha yeni.
        tv.sources[a] = tv.sources[a]!!.copy(disabledCatalogs = listOf("series:new"))
        tv.sources[b] = tv.sources[b]!!.let { s ->
            s.copy(plugins = s.plugins.map { if (it.pluginId == "y") it.copy(enabled = false, settings = mapOf("q" to JsonPrimitive("720p"))) else it })
        }
        tv.sync(); phone.sync(); tv.sync()
        for (d in listOf(phone, tv)) {
            assertEquals(listOf("movie:top", "series:new"), d.sources[a]!!.disabledCatalogs)
            assertEquals(mapOf("x" to false, "y" to false), d.sources[b]!!.plugins.associate { it.pluginId to it.enabled })
            assertEquals(JsonPrimitive("720p"), d.sources[b]!!.plugins.first { it.pluginId == "y" }.settings["q"])
            assertEquals("Salon", d.profiles.single().name)
        }
        assertEquals("Salon", cloud.transfer.profiles.single().name)
    }

    @Test
    fun changeFromTheOtherDeviceStillArrives() = runTest {
        val (_, tv, phone) = pair()
        tv.sources[a] = tv.sources[a]!!.copy(enabled = false)
        tv.sync(); phone.sync()
        assertFalse(phone.sources[a]!!.enabled)
        // Çakışma sırasında gelen ikinci değer, ilk görülen değere takılıp kalmaz.
        tv.sources[a] = tv.sources[a]!!.copy(enabled = true)
        tv.sync(); phone.sync()
        assertTrue(phone.sources[a]!!.enabled)
    }

    @Test
    fun remoteValueSeenDuringAConflictIsNotTreatedAsALocalChange() = runTest {
        val (cloud, tv, phone) = pair()
        tv.sources[a] = tv.sources[a]!!.copy(enabled = false)
        tv.sync()
        phone.add("https://c.example/manifest.json")
        cloud.beforeWrite = { tv.sources[a] = tv.sources[a]!!.copy(enabled = true); tv.sync() }
        phone.sync()
        assertTrue(phone.sources[a]!!.enabled)
        assertTrue(cloud.transfer.sources.first { it.sourceUrl == a }.enabled)
    }

    @Test
    fun oldVersionPayloadIsReadAndRecordsAreReapplied() = runTest {
        val (cloud, tv, phone) = pair()
        phone.userDelete(a); phone.sync()
        // 1.4.3 yüklü üçüncü cihaz kaydı silme kaydı olmadan, silinen kaynakla birlikte yazar.
        val old = oldPayload(cloud.transfer.copy(sources = cloud.transfer.sources + SourceTransferItem("NUVIO_ADDON", a)))
        assertFalse(old.contains("deletedSources") || old.contains("addedAt"))
        cloud.force(old)
        phone.sync()
        assertFalse(a in cloud.urls)
        assertTrue("sorulmaz", phone.missing.isEmpty())
        assertEquals(listOf(a), cloud.transfer.deletedSources.map { it.sourceUrl })
        tv.sync()
        assertFalse(a in tv.sources)
    }

    @Test
    fun removalWaitsWhilePlayingButTheCloudIsCleanAtOnce() = runTest {
        val (cloud, tv, phone) = pair()
        phone.userDelete(a); phone.sync()
        tv.playing = true; tv.sync()
        assertTrue(a in tv.sources)
        assertFalse(a in cloud.urls)
        tv.playing = false; tv.sync()
        assertFalse(a in tv.sources)
    }

    @Test
    fun progressMovesFromTvToPhone() = runTest {
        val (_, tv, phone) = pair()
        phone.library = LocalProfileBackup(history = listOf(HistoryBackup(9, "movie", 0, 0, 10, 100, 100, "F", null)))
        phone.sync()
        tv.library = LocalProfileBackup(history = listOf(HistoryBackup(9, "movie", 0, 0, 42, 100, 900, "F", null)))
        tv.sync(); phone.sync()
        assertEquals(42L, phone.library.history.single().positionMs)
    }

    @Test
    fun nothingChangedMeansNoWrite() = runTest {
        val (cloud, tv, phone) = pair()
        val writes = cloud.writes
        tv.sync(); phone.sync(); tv.sync()
        assertEquals(writes, cloud.writes)
    }

    @Test
    fun pinStaysOnTheDeviceAndNeverReachesTheCloud() = runTest {
        val (cloud, tv, phone) = pair()
        phone.profiles = listOf(LocalProfileSummary("p1", "Ev", pinHash = "gizli-ozet"))
        phone.sync(); tv.sync(); phone.sync()
        assertEquals("gizli-ozet", phone.profiles.single().pinHash)
        assertFalse(cloud.row!!.transferJson.contains("gizli-ozet"))
        assertFalse(tv.profiles.single().hasPin)
    }
}
