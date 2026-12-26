package com.kaan.play.data.addon

import com.kaan.play.data.addon.AddonManifestUpdateRules.Decision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AddonManifestUpdateRulesTest {

    private val catalogV1 = AddonManifestParser.parseCatalogOnly(
        """{"id":"org.cat","name":"Katalog","version":"1.0.0","types":["movie"],"resources":["catalog"],"catalogs":[{"type":"movie","id":"top"}]}""",
    )

    @Test
    fun newCatalogIsAccepted() {
        val d = AddonManifestUpdateRules.decide(
            catalogV1,
            """{"id":"org.cat","name":"Katalog","version":"1.1.0","types":["movie"],"resources":["catalog"],
               "catalogs":[{"type":"movie","id":"top"},{"type":"movie","id":"new"}]}""",
        )
        assertTrue(d is Decision.Update)
        assertEquals(2, (d as Decision.Update).manifest.catalogs.size)
    }

    @Test
    fun catalogOnlyStaysCatalogOnly() {
        val d = AddonManifestUpdateRules.decide(
            catalogV1,
            """{"id":"org.cat","name":"Katalog","version":"1.1.0","types":["movie"],"resources":["catalog","stream"],
               "catalogs":[{"type":"movie","id":"top"}]}""",
        ) as Decision.Update
        assertEquals(false, d.manifest.providesStreams)
    }

    @Test
    fun sameManifestIsUnchanged() {
        val d = AddonManifestUpdateRules.decide(
            catalogV1,
            """{"id":"org.cat","name":"Katalog","version":"1.0.0","types":["movie"],"resources":["catalog"],"catalogs":[{"type":"movie","id":"top"}]}""",
        )
        assertEquals(Decision.Unchanged, d)
    }

    @Test
    fun brokenOrForeignManifestIsRejected() {
        val cases = mapOf(
            "not json" to "<html></html>",
            "missing fields" to """{"id":"org.cat"}""",
            "other id" to """{"id":"evil","name":"K","types":["movie"],"resources":["catalog"],"catalogs":[{"type":"movie","id":"top"}]}""",
            "lost catalogs" to """{"id":"org.cat","name":"K","types":["movie"],"resources":["catalog"],"catalogs":[]}""",
        )
        for ((name, raw) in cases) {
            assertTrue(name, AddonManifestUpdateRules.decide(catalogV1, raw) is Decision.Rejected)
        }
    }

    @Test
    fun olderVersionIsNotInstalled() {
        val d = AddonManifestUpdateRules.decide(
            catalogV1,
            """{"id":"org.cat","name":"K","version":"0.9.0","types":["movie"],"resources":["catalog"],"catalogs":[{"type":"movie","id":"b"}]}""",
        )
        assertEquals(Decision.Unchanged, d)
    }

    @Test
    fun subtitleAddonMustKeepSubtitles() {
        val subs = AddonManifestParser.parse(
            """{"id":"org.s","name":"S","version":"1","types":["movie"],"resources":["subtitles"]}""",
        )
        val d = AddonManifestUpdateRules.decide(
            subs,
            """{"id":"org.s","name":"S","version":"2","types":["movie"],"resources":["catalog"],"catalogs":[{"type":"movie","id":"a"}]}""",
        )
        assertEquals(Decision.Rejected("lost-subtitles"), d)
    }
}
