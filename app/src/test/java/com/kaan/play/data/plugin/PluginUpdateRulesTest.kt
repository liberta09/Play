package com.kaan.play.data.plugin

import com.kaan.play.data.plugin.PluginUpdateRules.Change
import com.kaan.play.data.plugin.PluginUpdateRules.Installed
import com.kaan.play.data.plugin.PluginUpdateRules.Local
import com.kaan.play.data.plugin.PluginUpdateRules.Remote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginUpdateRulesTest {

    private val a = "a".repeat(64)
    private val b = "b".repeat(64)

    @Test
    fun versionIncreased() {
        assertEquals(Change.VersionUp, PluginUpdateRules.change(Local("x", "1.0.0", a), Remote("x", "1.0.1", null), true))
        assertEquals(Change.VersionUp, PluginUpdateRules.change(Local("x", "3", a), Remote("x", "4", "sha256-$a"), false))
        // Sürüm artınca özet aynı olsa da güncellenir.
        assertEquals(Change.VersionUp, PluginUpdateRules.change(Local("x", "1", a), Remote("x", "2", a), false))
    }

    @Test
    fun sameVersionDifferentHash() {
        assertEquals(Change.HashChanged, PluginUpdateRules.change(Local("x", "1.0", a), Remote("x", "1.0", b), true))
        assertEquals(Change.HashChanged, PluginUpdateRules.change(Local("x", "7", a), Remote("x", "7", "sha256-$b"), false))
        // Büyük harfli özet ve "sha256-" öneki normalleştirilir.
        assertEquals(Change.HashChanged, PluginUpdateRules.change(Local("x", "7", ""), Remote("x", "7", "SHA256-${b.uppercase()}"), false))
    }

    @Test
    fun sameVersionSameHash() {
        assertEquals(Change.Unchanged, PluginUpdateRules.change(Local("x", "1.0", a), Remote("x", "1.0", a.uppercase()), true))
        assertEquals(Change.Unchanged, PluginUpdateRules.change(Local("x", "5", a), Remote("x", "5", "sha256-$a"), false))
    }

    @Test
    fun versionDecreasedIsNeverAnUpdate() {
        assertEquals(Change.VersionDown, PluginUpdateRules.change(Local("x", "2.0", a), Remote("x", "1.9", b), true))
        val d = PluginUpdateRules.diff(listOf(Local("x", "5", a)), listOf(Remote("x", "4", b)), checkFileWhenNoHash = true)
        assertTrue(d.changed.isEmpty() && d.needsFileCheck.isEmpty() && d.added.isEmpty() && d.removed.isEmpty())
    }

    @Test
    fun noHashSameVersion() {
        // Nuvio: dosya indirilip bakılır; CloudStream: değişmemiş sayılır.
        assertEquals(Change.NeedsFileCheck, PluginUpdateRules.change(Local("x", "1.0", a), Remote("x", "1.0", null), true))
        assertEquals(Change.Unchanged, PluginUpdateRules.change(Local("x", "1", a), Remote("x", "1", ""), false))
        // Tanınmayan özet biçimi özet yok sayılır.
        assertEquals(Change.NeedsFileCheck, PluginUpdateRules.change(Local("x", "1", a), Remote("x", "1", "md5-1234"), true))
        // Dosya denetimi: indirilenin özeti farklıysa güncellenir, aynıysa değil.
        assertTrue(PluginUpdateRules.differsAfterDownload(a, b))
        assertFalse(PluginUpdateRules.differsAfterDownload(a, a.uppercase()))
        assertTrue(PluginUpdateRules.differsAfterDownload("", a))
    }

    @Test
    fun addedAndRemoved() {
        val d = PluginUpdateRules.diff(
            locals = listOf(Local("eski", "1", a), Local("kalan", "1", a)),
            remotes = listOf(Remote("kalan", "1", a), Remote("yeni", "1", b), Remote("yeni", "2", b)),
            checkFileWhenNoHash = true,
        )
        assertEquals(listOf("yeni"), d.added)
        assertEquals(listOf("eski"), d.removed)
        assertTrue(d.changed.isEmpty())
        assertTrue(d.needsFileCheck.isEmpty())
    }

    @Test
    fun diffSortsEachPlugin() {
        val d = PluginUpdateRules.diff(
            locals = listOf(Local("up", "1", a), Local("hash", "1", a), Local("same", "1", a), Local("file", "1", a), Local("down", "2", a)),
            remotes = listOf(Remote("up", "2", null), Remote("hash", "1", b), Remote("same", "1", a), Remote("file", "1", null), Remote("down", "1", b)),
            checkFileWhenNoHash = true,
        )
        assertEquals(listOf("up", "hash"), d.changed)
        assertEquals(listOf("file"), d.needsFileCheck)
    }

    @Test
    fun enabledStateIsKept() {
        val off = Installed(enabled = false, version = "1", sha256 = a)
        assertEquals(Installed(false, "2", b), PluginUpdateRules.afterUpdate(off, "2", b))
        val on = Installed(enabled = true, version = "1", sha256 = a)
        assertEquals(Installed(true, "2", b), PluginUpdateRules.afterUpdate(on, "2", b))
    }

    @Test
    fun failedDownloadKeepsOldCode() {
        val existing = Installed(enabled = true, version = "1", sha256 = a)
        assertEquals(existing, PluginUpdateRules.afterUpdate(existing, "2", null))
        // Depo özetine uymayan dosya (bozuk) başarısız sayılır.
        assertFalse(PluginUpdateRules.matchesExpected("sha256-$a", b))
        assertTrue(PluginUpdateRules.matchesExpected(a, a))
        assertTrue(PluginUpdateRules.matchesExpected(null, b))
    }

    @Test
    fun dialogNamesAreCapped() {
        assertEquals(PluginUpdateRules.NameList(listOf("a", "b"), 0), PluginUpdateRules.capNames(listOf("a", "b", "a")))
        assertEquals(
            PluginUpdateRules.NameList(listOf("1", "2", "3"), 2),
            PluginUpdateRules.capNames(listOf("1", "2", "3", "4", "5"), max = 3),
        )
        assertEquals(PluginUpdateRules.NameList(emptyList(), 0), PluginUpdateRules.capNames(emptyList()))
    }
}
