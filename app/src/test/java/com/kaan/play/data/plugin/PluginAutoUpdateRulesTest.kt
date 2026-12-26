package com.kaan.play.data.plugin

import com.kaan.play.data.plugin.PluginAutoUpdateRules.INTERVAL_MS
import com.kaan.play.data.plugin.PluginAutoUpdateRules.RETRY_AFTER_FAILURE_MS
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginAutoUpdateRulesTest {

    private val now = 10L * INTERVAL_MS

    @Test
    fun neverCheckedRunsImmediately() {
        assertTrue(PluginAutoUpdateRules.shouldRun(true, now, lastSuccess = 0, lastAttempt = 0))
    }

    @Test
    fun runsOnlyAfter24HoursSinceLastSuccess() {
        assertFalse(PluginAutoUpdateRules.shouldRun(true, now, lastSuccess = now - INTERVAL_MS + 1, lastAttempt = now - INTERVAL_MS + 1))
        assertTrue(PluginAutoUpdateRules.shouldRun(true, now, lastSuccess = now - INTERVAL_MS, lastAttempt = now - INTERVAL_MS))
        assertFalse(PluginAutoUpdateRules.shouldRun(true, now, lastSuccess = now - 60_000, lastAttempt = now - 60_000))
    }

    @Test
    fun switchOffNeverRuns() {
        assertFalse(PluginAutoUpdateRules.shouldRun(false, now, lastSuccess = 0, lastAttempt = 0))
        assertFalse(PluginAutoUpdateRules.shouldRun(false, now, lastSuccess = now - 3 * INTERVAL_MS, lastAttempt = 0))
    }

    @Test
    fun clockMovedBackRuns() {
        assertTrue(PluginAutoUpdateRules.shouldRun(true, now, lastSuccess = now + INTERVAL_MS, lastAttempt = now + INTERVAL_MS))
    }

    @Test
    fun failedAttemptIsRetriedAfterBackoff() {
        val lastSuccess = now - 2 * INTERVAL_MS
        // Başarısız deneme 10 dk önce: henüz yeniden denenmez.
        assertFalse(PluginAutoUpdateRules.shouldRun(true, now, lastSuccess, lastAttempt = now - 10 * 60_000))
        // 1 saat geçti: yeniden denenir (başarısızlık son başarıyı ilerletmedi).
        assertTrue(PluginAutoUpdateRules.shouldRun(true, now, lastSuccess, lastAttempt = now - RETRY_AFTER_FAILURE_MS))
    }

    @Test
    fun successMeansSomethingCouldBeChecked() {
        assertTrue(PluginAutoUpdateRules.isSuccessful(targets = 0, checked = 0))
        assertTrue(PluginAutoUpdateRules.isSuccessful(targets = 3, checked = 2))
        assertFalse(PluginAutoUpdateRules.isSuccessful(targets = 3, checked = 0))
    }
}
