package com.kaan.play.data.plugin

import com.kaan.play.data.addon.AddonException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginAutoUpdaterTest {

    private val day = PluginAutoUpdateRules.INTERVAL_MS
    private var now = 100L * day
    private var enabled = true
    private var lastSuccess = 0L
    private var lastAttempt = 0L
    private var playing = false
    private var targets: List<UpdateTarget> = emptyList()
    private val applied = mutableListOf<String>()

    /** Kurulu eklentinin durumu: sürüm ve açık/kapalı (güncelleme açık/kapalıya dokunmamalı). */
    private class Installed(var version: Int, val enabled: Boolean)

    private val installed = linkedMapOf("A" to Installed(1, enabled = true), "B" to Installed(1, enabled = false))

    private fun updater() = PluginAutoUpdater(
        enabled = { enabled },
        lastSuccess = { lastSuccess },
        saveSuccess = { lastSuccess = it },
        lastAttempt = { lastAttempt },
        saveAttempt = { lastAttempt = it },
        targets = { targets },
        isPlaying = { playing },
        clock = { now },
        idlePollMs = 1,
    )

    private fun upgrading(name: String, to: Int) = UpdateTarget(name, name) {
        val p = installed.getValue(name)
        if (p.version >= to) null else PendingRepoUpdate(name, RepoKind.Nuvio, listOf(name), emptyList(), emptyList()) {
            p.version = to
            applied += name
            UpdateOutcome(1, 0, codeReplaced = false)
        }
    }

    private fun failing(name: String) = UpdateTarget(name, name) { throw AddonException(AddonException.Kind.Network) }

    @Test
    fun installsUpdatesAndRecordsSuccess() = runTest {
        targets = listOf(upgrading("A", 2), upgrading("B", 3))
        val r = updater().runIfDue()
        assertEquals(PluginAutoUpdater.Result.Done(2, false), r)
        assertEquals(now, lastSuccess)
        assertEquals(2, installed.getValue("A").version)
        assertEquals(3, installed.getValue("B").version)
        // Açık/kapalı korunur.
        assertEquals(true, installed.getValue("A").enabled)
        assertEquals(false, installed.getValue("B").enabled)
    }

    /** Tek öğe denetimi de motordan geçer: planı eski sayılmaz, uygulanır; hata çağırana atılır. */
    @Test
    fun singleCheckThroughEngineIsApplied() = runTest {
        val plan = PluginUpdateEngine.checkOne(upgrading("A", 2))!!
        assertEquals(UpdateApplyResult(1, 0, false), PluginUpdateEngine.applyAll(listOf(plan)))
        assertEquals(2, installed.getValue("A").version)
        try {
            PluginUpdateEngine.checkOne(failing("B"))
            org.junit.Assert.fail("hata atılmalı")
        } catch (e: AddonException) {
            assertEquals(AddonException.Kind.Network, e.kind)
        }
    }

    @Test
    fun notRunWithin24Hours() = runTest {
        lastSuccess = now - day / 2
        lastAttempt = lastSuccess
        targets = listOf(upgrading("A", 2))
        assertEquals(PluginAutoUpdater.Result.NotDue, updater().runIfDue())
        assertTrue(applied.isEmpty())
        now += day / 2
        assertEquals(PluginAutoUpdater.Result.Done(1, false), updater().runIfDue())
    }

    @Test
    fun switchOffDoesNothing() = runTest {
        enabled = false
        var asked = false
        targets = listOf(UpdateTarget("A", "A") { asked = true; null })
        assertEquals(PluginAutoUpdater.Result.Disabled, updater().runIfDue())
        assertEquals(false, asked)
        assertEquals(0L, lastSuccess)
        assertEquals(0L, lastAttempt)
    }

    @Test
    fun failureIsSilentKeepsOldVersionAndIsRetried() = runTest {
        targets = listOf(failing("A"))
        assertEquals(PluginAutoUpdater.Result.Failed(0), updater().runIfDue())
        assertEquals(0L, lastSuccess) // başarı yazılmadı
        assertEquals(1, installed.getValue("A").version)

        // Hemen sonraki açılışta beklenir, bir saat sonra yeniden denenir ve bu kez başarılı olur.
        targets = listOf(upgrading("A", 2))
        assertEquals(PluginAutoUpdater.Result.NotDue, updater().runIfDue())
        now += PluginAutoUpdateRules.RETRY_AFTER_FAILURE_MS
        assertEquals(PluginAutoUpdater.Result.Done(1, false), updater().runIfDue())
        assertEquals(now, lastSuccess)
    }

    @Test
    fun oneBrokenRepoDoesNotStopOthers() = runTest {
        targets = listOf(failing("X"), upgrading("A", 2))
        val r = updater().runIfDue()
        assertEquals(PluginAutoUpdater.Result.Done(1, false), r)
        assertEquals(listOf("A"), applied)
    }

    @Test
    fun skippedFileKeepsOldVersionButDoesNotBlockSuccess() = runTest {
        targets = listOf(
            upgrading("A", 2),
            UpdateTarget("C", "C") {
                PendingRepoUpdate("C", RepoKind.CloudStream, listOf("C"), emptyList(), emptyList()) { UpdateOutcome(0, 1, false) }
            },
        )
        assertEquals(PluginAutoUpdater.Result.Done(1, false), updater().runIfDue())
        assertEquals(now, lastSuccess) // atlanan dosya ertesi günkü denetimde yeniden denenir
    }

    @Test
    fun waitsWhilePlaying() = runTest {
        playing = true
        var polls = 0
        val u = PluginAutoUpdater(
            enabled = { enabled }, lastSuccess = { lastSuccess }, saveSuccess = { lastSuccess = it },
            lastAttempt = { lastAttempt }, saveAttempt = { lastAttempt = it },
            targets = { targets },
            isPlaying = { (polls++ < 3).also { if (!it) playing = false } },
            clock = { now }, idlePollMs = 1,
        )
        var checkedWhilePlaying = false
        targets = listOf(UpdateTarget("A", "A") { if (playing) checkedWhilePlaying = true; null })
        assertEquals(PluginAutoUpdater.Result.Done(0, false), u.runIfDue())
        assertEquals(false, checkedWhilePlaying)
        assertTrue(polls >= 3)
    }
}
