package com.kaan.play.data.sync.local

import com.kaan.play.data.addon.AddonRepository
import com.kaan.play.data.cloudstream.CsRepository
import com.kaan.play.data.db.AddonDao
import com.kaan.play.data.db.AddonEntity
import com.kaan.play.data.db.AddonType
import com.kaan.play.data.plugin.PluginRepository
import com.kaan.play.data.web.WebSite
import com.kaan.play.data.web.WebSiteRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Kaynak kaldırmanın iki yolu:
 * - [removeByUser]: kullanıcının açık silme eylemi. Silme kaydı tutulur; kaynak eşitlenen her cihazdan kalkar.
 * - [removeSynced]: başka cihazdan gelen silme kaydının uygulanması. Kayıt tutmaz.
 *
 * Kurulum hatası, güncelleme ve benzeri iç temizlikler depoların kendi silme işlevlerini kullanır; kayıt doğurmaz.
 */
class SourceRemover(
    private val addonDao: AddonDao,
    private val addons: AddonRepository,
    private val plugins: PluginRepository,
    private val csRepos: CsRepository,
    private val webSites: WebSiteRepository,
    private val records: SourceSyncRecords,
) {
    /** [cascadeSubRepos]: CloudStream deposunda kullanıcı alt depoların da silinmesini onayladıysa. */
    suspend fun removeByUser(rowId: Long, cascadeSubRepos: Boolean = false) = withContext(NonCancellable) {
        val row = addonDao.byId(rowId) ?: return@withContext
        val children = if (cascadeSubRepos && row.type == AddonType.CLOUDSTREAM_REPO) csRepos.removableSubRepos(row.sourceUrl) else emptyList()
        // Önce kayıt: araya eşitleme girerse kaynak geri gelmez.
        for (r in children + row) records.recordDeleted(r.sourceUrl, r.addedAt)
        remove(row, cascadeSubRepos)
    }

    suspend fun removeSynced(row: AddonEntity) = remove(row, cascadeSubRepos = false)

    private suspend fun remove(row: AddonEntity, cascadeSubRepos: Boolean) {
        when (row.type) {
            AddonType.NUVIO_ADDON -> addons.remove(row.id)
            AddonType.NUVIO_PLUGIN_REPO -> plugins.remove(row.id)
            AddonType.CLOUDSTREAM_REPO -> csRepos.remove(row.id, cascadeSubRepos)
            AddonType.WEB_SITE -> webSites.remove(WebSite(row.id, row.name, row.sourceUrl, row.addedAt))
        }
    }
}
