package com.kaan.play.data.sync.local

import com.kaan.play.data.sync.DeletedSourceItem
import com.kaan.play.data.sync.LocalProfileSummary
import com.kaan.play.data.sync.LocalProfileTransfer
import com.kaan.play.data.sync.SourceTransferItem
import com.kaan.play.data.sync.TestPreferencesStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceSyncRecordsTest {

    private var clock = 10_000L
    private val records = SourceSyncRecords(TestPreferencesStore()) { clock }
    private val url = "https://a.example/manifest.json"
    private val key = LocalSyncMerge.urlKey(url)

    private fun plan(local: LocalProfileTransfer, remote: LocalProfileTransfer, authority: Boolean = false) =
        LocalSyncMerge.plan(local, remote, remoteIsAuthority = authority, nowMs = clock)

    @Test
    fun deviceClocksThatDisagreeDoNotInvertTheUserAction() = runTest {
        // Ekleyen cihazın saati ileri: silme yine de eklemeden sonradır.
        records.recordDeleted(url, knownAddedAt = 50_000L)
        assertEquals(50_001L, records.deleted.first().single().deletedAt)
        // Silen cihazın saati ileri: yeniden ekleme yine de kazanır.
        records.recordAdded(url)
        assertEquals(50_002L, records.addedAt()[key])
        assertTrue(records.deleted.first().isEmpty())
    }

    @Test
    fun fileCatalogAndBlankAddressLeaveNoRecord() = runTest {
        records.recordDeleted("local-catalog:abc", 1)
        records.recordDeleted("", 1)
        assertTrue(records.deleted.first().isEmpty())
    }

    @Test
    fun deletionMadeWhileMergingIsKept() = runTest {
        val item = SourceTransferItem("NUVIO_ADDON", url, addedAt = 5)
        val plan = plan(LocalProfileTransfer(sources = listOf(item)), LocalProfileTransfer(sources = listOf(item)))
        records.recordDeleted(url, 5)
        records.applyMerged(plan)
        assertEquals(listOf(url), records.deleted.first().map { it.sourceUrl })
    }

    @Test
    fun anotherAccountDoesNotInheritDeletions() = runTest {
        records.recordDeleted(url, 0)
        records.useAccount("u1")
        assertEquals("ilk girişte korunur", 1, records.deleted.first().size)
        records.snooze(listOf(url))
        records.useAccount("u1")
        assertEquals("aynı hesaba dönüşte korunur", 1, records.deleted.first().size)
        records.useAccount("u2")
        assertTrue(records.deleted.first().isEmpty())
        assertTrue(records.snoozed().isEmpty())
    }

    @Test
    fun snoozeIsPerAddressAndSurvives() = runTest {
        records.snooze(listOf("$url/"))
        assertEquals(setOf(key), records.snoozed())
    }

    @Test
    fun corruptAndExpiredRecordsAreIgnored() {
        clock = SourceDeletionRules.RETENTION_MS + 100
        val r = SourceDeletionRules.effective(
            listOf(DeletedSourceItem("", 500), DeletedSourceItem(url, 0), DeletedSourceItem("https://old.example", 50)), emptyMap(), clock,
        )
        assertTrue(r.isEmpty())
    }

    @Test
    fun seededAddonCannotOverrideADeletion() {
        // Yeni kurulan cihazda kendiliğinden gelen addon'un eklenme anı bilinmiyor (0): silme geçerli kalır.
        val seeded = SourceTransferItem("NUVIO_ADDON", url, addedAt = 0)
        val plan = plan(LocalProfileTransfer(sources = listOf(seeded)), LocalProfileTransfer(deletedSources = listOf(DeletedSourceItem(url, 9_000))))
        assertEquals(listOf(seeded), plan.removedSources)
    }

    @Test
    fun wifiSyncUsesTheSameDeletionRulesOnBothSides() {
        val item = SourceTransferItem("CLOUDSTREAM_REPO", url, addedAt = 100)
        val deleter = LocalProfileTransfer(deletedSources = listOf(DeletedSourceItem(url, 200)))
        val holder = LocalProfileTransfer(sources = listOf(item))
        // Silen cihaz ister sunucu ister istemci olsun: karşıdan kalkar, silene sorulmaz.
        for (authority in listOf(true, false)) {
            assertEquals(listOf(item), plan(holder, deleter, authority).removedSources)
            assertTrue(plan(holder, deleter, authority).sourceStates.isEmpty())
            assertTrue(plan(deleter, holder, authority).missingSources.isEmpty())
        }
        // Sonradan yeniden eklendiyse ekleme kazanır.
        val readded = LocalProfileTransfer(sources = listOf(item.copy(addedAt = 300)))
        assertTrue(plan(readded, deleter).removedSources.isEmpty())
        assertEquals(1, plan(deleter, readded).missingSources.size)
        // Silme kaydı bilmeyen eski sürüm: yokluk silme değildir.
        assertTrue(plan(holder, LocalProfileTransfer()).removedSources.isEmpty())
    }

    @Test
    fun profileEditedDuringAMergeIsKept() {
        val before = listOf(LocalProfileSummary("1", "A", pinHash = "x"), LocalProfileSummary("2", "B"), LocalProfileSummary("3", "C"))
        val current = listOf(before[0], before[1].copy(name = "Yeni"), LocalProfileSummary("4", "D"))
        val merged = listOf(LocalProfileSummary("1", "A2"), before[1], before[2], LocalProfileSummary("5", "E"))
        val result = LocalSyncMerge.reconcileProfiles(current, before, merged).associateBy { it.id }
        assertEquals(setOf("1", "2", "4", "5"), result.keys)
        assertEquals("A2", result["1"]!!.name)
        assertEquals("x", result["1"]!!.pinHash)
        assertEquals("Yeni", result["2"]!!.name)
        assertNull(result["5"]!!.pinHash)
    }

    @Test
    fun pinnedDefaultProfileIsNotFoldedIntoAnother() {
        val pinned = LocalProfileSummary("x", LocalSyncMerge.DEFAULT_NAME, pinHash = "p")
        val local = LocalProfileTransfer(profiles = listOf(pinned))
        val remote = LocalProfileTransfer(profiles = listOf(pinned.copy(pinHash = null), LocalProfileSummary("default", LocalSyncMerge.DEFAULT_NAME)))
        val plan = plan(local, remote)
        assertTrue(plan.remappedProfileIds.isEmpty())
        assertFalse(plan.profiles.first { it.id == "x" }.pinHash.isNullOrBlank())
    }
}
