package com.kaan.play.data.sync.local

import com.kaan.play.data.db.PluginDao
import com.kaan.play.data.library.LibraryRepository
import com.kaan.play.data.model.MediaSummary
import com.kaan.play.data.model.MediaType
import com.kaan.play.data.plugin.PluginSettingsRepository
import com.kaan.play.data.plugin.SourceInstaller
import com.kaan.play.data.settings.SettingsRepository
import com.kaan.play.data.stream.PlayTarget
import com.kaan.play.data.stream.StreamRequest
import com.kaan.play.data.sync.CloudStateStore
import com.kaan.play.data.sync.CloudSyncEngine
import com.kaan.play.data.sync.DeletedProfileItem
import com.kaan.play.data.sync.LocalProfileRepository
import com.kaan.play.data.sync.LocalProfileSummary
import com.kaan.play.data.sync.LocalProfileTransfer
import com.kaan.play.data.sync.LocalSyncBackup
import com.kaan.play.data.sync.RemoteCloudSnapshot
import com.kaan.play.data.sync.SyncMemory
import com.kaan.play.data.sync.TestPreferencesStore
import com.kaan.play.data.web.WebSiteRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

/**
 * Silinen profil ve tek tek silinen geçmiş kaydı: iki cihaz gerçek [LocalProfileRepository] + [LibraryRepository] +
 * [LocalSyncData] + [CloudSyncEngine] ile, sahte bulut ve bellek içi veritabanıyla uçtan uca.
 */
class ProfileAndHistoryDeletionTest {

    private var clock = 1_800_000_000_000L

    private class Cloud : CloudStateStore {
        var row: RemoteCloudSnapshot? = null
        private var tick = 0
        override suspend fun read() = row
        override suspend fun write(payload: String, expected: RemoteCloudSnapshot?): String? =
            if (row?.updatedAt != expected?.updatedAt) null else force(payload)

        fun force(payload: String): String {
            tick++
            return "2026-12-30T10:%02d:%02d.000001+00:00".format(tick / 60, tick % 60).also { row = RemoteCloudSnapshot(payload, it) }
        }

        val transfer get() = LocalSyncMerge.decodeTransfer(row!!.transferJson)
    }

    private inner class Device(private val cloud: Cloud) : SyncMemory {
        var playing = false
        override var stamp: String? = null
        override var baseline: CloudBaseline? = null
        private val store = TestPreferencesStore()
        val profiles = LocalProfileRepository(store) { clock }
        val history = TestHistoryDao()
        val favorites = TestFavoritesDao()
        val library = LibraryRepository(history, favorites, profiles) { ++clock }
        val records = SourceSyncRecords(store) { clock }
        val data = LocalSyncData(
            profiles = profiles,
            backups = LocalSyncBackup(history, favorites, profiles),
            history = history,
            favorites = favorites,
            addonDao = emptyDao<com.kaan.play.data.db.AddonDao>(),
            pluginDao = emptyDao<PluginDao>(),
            pluginSettings = PluginSettingsRepository(TestPreferencesStore()),
            settings = SettingsRepository(TestPreferencesStore()),
            installer = unused<SourceInstaller>(),
            webSites = unused<WebSiteRepository>(),
            deviceName = "cihaz",
            records = records,
            remover = unused<SourceRemover>(),
            seededUrls = emptyList(),
            canRemove = { !playing },
        )

        override suspend fun save(stamp: String, baseline: CloudBaseline) {
            this.stamp = stamp
            this.baseline = baseline
        }

        suspend fun sync() {
            clock++
            CloudSyncEngine(data, cloud, this) { clock }.run()
        }

        suspend fun create(name: String): LocalProfileSummary {
            clock++
            return profiles.createProfile(name)
        }

        suspend fun delete(p: LocalProfileSummary) {
            clock++
            data.deleteProfile(p.id)
        }

        suspend fun names() = profiles.allProfiles().map { it.name }.toSet()
        suspend fun episodes() = library.watchHistory.first().map { it.season to it.episode }.toSet()
        suspend fun deleteEpisode(episode: Int) = library.removeHistory(library.watchHistory.first().first { it.episode == episode }.id)
    }

    private inline fun <reified T : Any> emptyDao(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            if (method.name == "observeOfType") flowOf(emptyList<Any>()) else error("beklenmeyen çağrı: ${method.name}")
        } as T

    /** Bu testlerde hiç kullanılmayan (kaynak kurma/silme) bağımlılık. */
    @Suppress("DiscouragedPrivateApi")
    private inline fun <reified T : Any> unused(): T {
        val field = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe").apply { isAccessible = true }
        return field.type.getMethod("allocateInstance", Class::class.java).invoke(field.get(null), T::class.java) as T
    }

    private fun episode(n: Int) = PlayTarget(StreamRequest(tmdbId = 7, imdbId = null, type = MediaType.Tv, season = 1, episode = n), "Dizi", null)
    private fun movie(id: Int) = PlayTarget(StreamRequest(tmdbId = id, imdbId = null, type = MediaType.Movie), "Film", null)
    private suspend fun Device.watch(target: PlayTarget) = assertTrue(library.saveProgress(target, 60_000, 600_000))

    /** 1.4.3'ün yazdığı yük: yeni alanların hiçbiri yok. */
    private fun asOld(t: LocalProfileTransfer): String {
        val root = Json.parseToJsonElement(LocalSyncMerge.encode(t)).jsonObject
        val profiles = Json.parseToJsonElement(root["profiles"].toString()).let { it as kotlinx.serialization.json.JsonArray }
            .map { JsonObject(it.jsonObject - "createdAt") }
        return JsonObject(
            root - "deletedProfiles" - "deletedEpisodes" - "deletedSources" + ("profiles" to kotlinx.serialization.json.JsonArray(profiles)),
        ).toString()
    }

    private suspend fun family(): Triple<Cloud, Device, Device> {
        val cloud = Cloud()
        val tv = Device(cloud)
        val phone = Device(cloud)
        tv.create("Anne"); tv.create("Baba")
        tv.sync(); phone.sync(); tv.sync()
        assertEquals(setOf("Anne", "Baba"), phone.names() - LocalProfileRepository.DEFAULT_NAME)
        return Triple(cloud, tv, phone)
    }

    private suspend fun Device.byName(name: String) = profiles.allProfiles().first { it.name == name }

    // --- Profil ---

    @Test
    fun deletedProfileLeavesEveryDeviceWithItsLibrary() = runTest {
        val (cloud, tv, phone) = family()
        val baba = tv.byName("Baba")
        phone.profiles.selectProfile(baba.id)
        phone.watch(movie(1))
        phone.library.setFavorite(MediaSummary(id = 2, type = MediaType.Movie, title = "F", overview = "", posterPath = null, backdropPath = null, year = null, rating = null), true)
        phone.profiles.selectProfile(phone.byName("Anne").id)
        phone.sync(); tv.sync()
        assertEquals(1, tv.history.rows.value.count { it.profileId == baba.id })

        tv.delete(baba)
        assertTrue(tv.history.rows.value.none { it.profileId == baba.id })
        tv.sync()
        assertFalse(baba.id in cloud.transfer.backups)
        phone.sync(); tv.sync(); phone.sync()
        for (d in listOf(tv, phone)) {
            assertFalse("Baba" in d.names())
            assertTrue(d.history.rows.value.none { it.profileId == baba.id })
            assertTrue(d.favorites.rows.value.none { it.profileId == baba.id })
        }
        assertFalse("etkin profil silinmedi", phone.profiles.selectionRequired.first())
    }

    @Test
    fun recreatedProfileWithTheSameNameStaysAndStartsEmpty() = runTest {
        val (_, tv, phone) = family()
        tv.profiles.selectProfile(tv.byName("Baba").id)
        tv.watch(movie(1))
        tv.profiles.selectProfile(tv.byName("Anne").id)
        tv.sync(); phone.sync()
        tv.delete(tv.byName("Baba"))
        val again = tv.create("Baba")
        tv.sync(); phone.sync(); tv.sync()
        for (d in listOf(tv, phone)) {
            assertEquals(again.id, d.byName("Baba").id)
            assertTrue(d.history.rows.value.none { it.profileId == again.id })
        }
    }

    @Test
    fun recreatedDefaultProfileDoesNotReuseTheDeletedId() = runTest {
        val repo = LocalProfileRepository(TestPreferencesStore()) { ++clock }
        val first = repo.createProfile(LocalProfileRepository.DEFAULT_NAME)
        assertEquals(LocalProfileRepository.DEFAULT_ID, first.id)
        repo.createProfile("Anne")
        assertTrue(repo.deleteProfile(first.id))
        assertFalse(repo.createProfile(LocalProfileRepository.DEFAULT_NAME).id == first.id)
    }

    @Test
    fun oldVersionPayloadDoesNotBringTheProfileBack() = runTest {
        val (cloud, tv, phone) = family()
        val before = cloud.transfer
        tv.delete(tv.byName("Baba")); tv.sync()
        cloud.force(asOld(before))
        tv.sync()
        assertFalse("Baba" in tv.names())
        assertFalse(cloud.transfer.profiles.any { it.name == "Baba" })
        assertEquals(1, cloud.transfer.deletedProfiles.size)
        phone.sync()
        assertFalse("Baba" in phone.names())
    }

    @Test
    fun missingOrEmptyDataAndConsolidationAreNotDeletions() = runTest {
        val (cloud, tv, phone) = family()
        cloud.force("{}")
        tv.sync()
        assertTrue(tv.names().containsAll(setOf("Anne", "Baba")))
        cloud.force(LocalSyncMerge.encode(cloud.transfer.copy(profiles = cloud.transfer.profiles.filter { it.name != "Baba" })))
        phone.sync()
        assertTrue("Baba" in phone.names())
        // "Varsayılan" tekilleştirmesi: atılan kimlik için kayıt doğmaz.
        val def = LocalProfileRepository.DEFAULT_NAME
        phone.profiles.replaceProfilesKeepingActive(phone.profiles.allProfiles() + LocalProfileSummary("zz", def) + LocalProfileSummary("yy", def))
        phone.sync()
        assertEquals(1, phone.profiles.allProfiles().count { it.name == def })
        assertTrue(phone.profiles.allDeletedProfiles().isEmpty())
        assertTrue(cloud.transfer.deletedProfiles.isEmpty())
    }

    @Test
    fun lastProfileIsNeverDeleted() = runTest {
        val cloud = Cloud()
        val tv = Device(cloud)
        val only = tv.create("Anne")
        assertFalse(tv.profiles.deleteProfile(only.id))
        assertEquals(setOf("Anne"), tv.names())
        assertTrue(tv.profiles.allDeletedProfiles().isEmpty())
    }

    @Test
    fun crossDeletionKeepsTheSameSingleProfileEverywhere() = runTest {
        val cloud = Cloud()
        val tv = Device(cloud)
        val phone = Device(cloud)
        tv.create("Anne"); tv.create("Baba")
        tv.sync()
        phone.profiles.replaceProfilesKeepingActive(tv.profiles.allProfiles())
        phone.sync()
        assertEquals(setOf("Anne", "Baba"), phone.names())
        tv.delete(tv.byName("Anne"))
        phone.delete(phone.byName("Baba"))
        repeat(2) { tv.sync(); phone.sync() }
        assertEquals(setOf("Baba"), tv.names())
        assertEquals(tv.names(), phone.names())
        // Korunan profil sonradan yeni profil eklenince de silinmez.
        phone.create("Dede")
        repeat(2) { phone.sync(); tv.sync() }
        assertEquals(setOf("Baba", "Dede"), tv.names())
        assertEquals(setOf("Baba", "Dede"), phone.names())
    }

    @Test
    fun deletedActiveProfileForcesAnExplicitChoice() = runTest {
        val (_, tv, phone) = family()
        // Telefonda Anne PIN'li, Baba (çocuk) etkin: silinince sessizce Anne'ye geçilmez, PIN durur.
        phone.profiles.selectProfile(phone.byName("Anne").id)
        phone.profiles.updateActiveProfile { it.copy(pinHash = "ozet") }
        phone.profiles.selectProfile(phone.byName("Baba").id)
        phone.profiles.updateActiveProfile { it.copy(isChild = true) }
        phone.profiles.setWatchListProfile(phone.byName("Baba").id)
        tv.delete(tv.byName("Baba")); tv.sync(); phone.sync()
        assertTrue(phone.profiles.selectionRequired.first())
        assertTrue(phone.byName("Anne").hasPin)
        assertNull("Watch List paylaşımı başka profile kaymaz", phone.profiles.watchListProfileId.first())
        phone.sync()
        assertTrue("eşitleme seçimi atlatmaz", phone.profiles.selectionRequired.first())
        phone.profiles.selectProfile(phone.byName("Anne").id)
        assertFalse(phone.profiles.selectionRequired.first())
    }

    @Test
    fun activeProfileIsNotRemovedDuringPlayback() = runTest {
        val (cloud, tv, phone) = family()
        val baba = phone.byName("Baba")
        phone.profiles.selectProfile(baba.id)
        phone.playing = true
        tv.delete(tv.byName("Baba")); tv.sync(); phone.sync()
        assertEquals(baba.id, phone.profiles.id.first())
        phone.watch(movie(3))
        phone.sync()
        assertFalse(cloud.transfer.profiles.any { it.id == baba.id })
        assertFalse(baba.id in cloud.transfer.backups)
        phone.playing = false
        phone.sync()
        assertFalse("Baba" in phone.names())
        assertTrue(phone.profiles.selectionRequired.first())
        assertTrue("başka profile yazılmadı", phone.history.rows.value.isEmpty())
    }

    @Test
    fun anotherAccountDoesNotInheritProfileDeletions() = runTest {
        val (_, tv, _) = family()
        tv.records.useAccount("u1")
        tv.delete(tv.byName("Baba"))
        tv.records.useAccount("u1")
        assertEquals(1, tv.profiles.allDeletedProfiles().size)
        tv.records.useAccount("u2")
        assertTrue(tv.profiles.allDeletedProfiles().isEmpty())
    }

    @Test
    fun wifiPlanRemovesTheProfileInBothRolesAndIgnoresCorruptRecords() {
        val a = LocalProfileSummary("a", "Anne")
        val b = LocalProfileSummary("b", "Baba")
        val holder = LocalProfileTransfer(profiles = listOf(a, b))
        val deleter = LocalProfileTransfer(profiles = listOf(a), deletedProfiles = listOf(DeletedProfileItem("b", clock)))
        for (authority in listOf(true, false)) {
            assertEquals(listOf("a"), LocalSyncMerge.plan(holder, deleter, authority, nowMs = clock).profiles.map { it.id })
            assertEquals(listOf("a"), LocalSyncMerge.plan(deleter, holder, authority, nowMs = clock).profiles.map { it.id })
        }
        val corrupt = holder.copy(deletedProfiles = listOf(DeletedProfileItem("", clock), DeletedProfileItem("a", 0)))
        assertEquals(2, LocalSyncMerge.plan(holder, corrupt, true, nowMs = clock).profiles.size)
    }

    // --- Tek geçmiş kaydı ---

    private suspend fun series(): Triple<Cloud, Device, Device> {
        val (cloud, tv, phone) = family()
        val anne = tv.byName("Anne").id
        tv.profiles.selectProfile(anne); phone.profiles.selectProfile(anne)
        for (n in 1..3) tv.watch(episode(n))
        tv.sync(); phone.sync()
        assertEquals(setOf(1 to 1, 1 to 2, 1 to 3), phone.episodes())
        return Triple(cloud, tv, phone)
    }

    @Test
    fun deletedEpisodeLeavesEveryDeviceButOtherEpisodesStay() = runTest {
        val (_, tv, phone) = series()
        tv.deleteEpisode(2)
        repeat(2) { tv.sync(); phone.sync() }
        assertEquals(setOf(1 to 1, 1 to 3), tv.episodes())
        assertEquals(setOf(1 to 1, 1 to 3), phone.episodes())
    }

    @Test
    fun rewatchedEpisodeComesBackEverywhere() = runTest {
        val (_, tv, phone) = series()
        tv.deleteEpisode(2); tv.sync(); phone.sync()
        phone.watch(episode(2))
        phone.sync(); tv.sync()
        assertEquals(3, tv.episodes().size)
        assertEquals(3, phone.episodes().size)
    }

    @Test
    fun deletedMovieRecordSpreadsAndRewatchWins() = runTest {
        val (_, tv, phone) = series()
        tv.watch(movie(9)); tv.watch(movie(10)); tv.sync(); phone.sync()
        tv.library.removeHistory(tv.library.watchHistory.first().first { it.tmdbId == 9 }.id)
        tv.sync(); phone.sync(); tv.sync()
        for (d in listOf(tv, phone)) assertEquals(setOf(7, 10), d.library.watchHistory.first().map { it.tmdbId }.toSet())
        phone.watch(movie(9)); phone.sync(); tv.sync()
        assertTrue(tv.library.watchHistory.first().any { it.tmdbId == 9 })
    }

    @Test
    fun oldVersionNeitherRestoresTheEpisodeNorReadsItAsAWholeSeriesDeletion() = runTest {
        val (cloud, tv, phone) = series()
        val before = cloud.transfer
        tv.deleteEpisode(2); tv.sync()
        assertTrue("1.4.3 bunu tüm dizi silindi diye okurdu", cloud.transfer.deletedHistory.isEmpty())
        cloud.force(asOld(before))
        tv.sync(); phone.sync()
        assertEquals(setOf(1 to 1, 1 to 3), tv.episodes())
        assertEquals(setOf(1 to 1, 1 to 3), phone.episodes())
    }

    @Test
    fun recordFromADeviceWithAFastClockCanBeDeleted() = runTest {
        val (_, tv, phone) = series()
        phone.library.let { clock += 3_600_000; phone.watch(episode(4)); clock -= 3_600_000 }
        phone.sync(); tv.sync()
        tv.deleteEpisode(4); tv.sync(); phone.sync(); tv.sync()
        assertFalse(1 to 4 in tv.episodes())
        assertFalse(1 to 4 in phone.episodes())
    }
}
