package com.kaan.play.data.library

import com.kaan.play.data.db.FavoriteDao
import com.kaan.play.data.db.FavoriteEntity
import com.kaan.play.data.db.WatchHistoryDao
import com.kaan.play.data.db.WatchHistoryEntity
import com.kaan.play.data.model.MediaSummary
import com.kaan.play.data.model.MediaType
import com.kaan.play.data.stream.PlayTarget
import com.kaan.play.data.sync.DeletedEpisodeItem
import com.kaan.play.data.sync.LocalProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/** Yerel kütüphane: izleme geçmişi ve favoriler. */
class LibraryRepository(
    private val history: WatchHistoryDao,
    private val favorites: FavoriteDao,
    private val profile: LocalProfileRepository? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val userFlow: Flow<String> = profile?.userId?.map { it.ifEmpty { "legacy-user" } } ?: kotlinx.coroutines.flow.flowOf("legacy-user")
    private val profileFlow: Flow<String> = profile?.id?.map { it.ifEmpty { "legacy-profile" } } ?: kotlinx.coroutines.flow.flowOf("legacy-profile")

    private suspend fun scope(): Pair<String, String> {
        val u = profile?.userId?.first()?.ifEmpty { "legacy-user" } ?: "legacy-user"
        val p = profile?.id?.first()?.ifEmpty { "legacy-profile" } ?: "legacy-profile"
        return Pair(u, p)
    }

    /** Her içeriğin (film/dizi) en son kaydı, yeniden eskiye. */
    val latestPerContent: Flow<List<WatchHistoryEntity>> = profile?.activeProfile?.flatMapLatest { p ->
        val u = p?.id?.let { profile?.userId?.first()?.ifEmpty { "legacy-user" } } ?: "legacy-user"
        val profId = p?.id ?: "legacy-profile"
        history.observeLatestPerContent(u, profId)
    } ?: history.observeLatestPerContent("legacy-user", "legacy-profile")

    /** Geçmiş ekranı: her kayıt ayrı (film, dizide her bölüm), son izlenen üstte. */
    val watchHistory: Flow<List<WatchHistoryEntity>> = profile?.activeProfile?.flatMapLatest { p ->
        val u = p?.id?.let { profile?.userId?.first()?.ifEmpty { "legacy-user" } } ?: "legacy-user"
        val profId = p?.id ?: "legacy-profile"
        history.observeHistory(u, profId)
    } ?: history.observeHistory("legacy-user", "legacy-profile")

    val allFavorites: Flow<List<FavoriteEntity>> = profile?.activeProfile?.flatMapLatest { p ->
        val u = p?.id?.let { profile?.userId?.first()?.ifEmpty { "legacy-user" } } ?: "legacy-user"
        val profId = p?.id ?: "legacy-profile"
        favorites.observeAll(u, profId)
    } ?: favorites.observeAll("legacy-user", "legacy-profile")

    suspend fun removeFavorite(type: MediaType, tmdbId: Int) {
        val (u, p) = scope()
        favorites.remove(u, p, tmdbId, type)
        profile?.recordDeletedFavorite(u, p, tmdbId, type.name.lowercase(), clock())
    }

    /** Tek kaydı siler (silme kaydıyla): dizide yalnızca o bölüm, diğer bölümler kalır. */
    suspend fun removeHistory(id: Long) {
        val (u, p) = scope()
        val row = history.all(u, p).firstOrNull { it.id == id } ?: return
        // Kayıt satırdan önce: arada eşitleme olursa satır geri gelmesin. Saati ileri cihazda izlendiyse de silme geçerli.
        val at = maxOf(clock(), row.lastWatchedAt)
        if (row.type == MediaType.Tv) {
            profile?.saveDeletedEpisodes(listOf(DeletedEpisodeItem(p, row.tmdbId, row.season, row.episode, at)))
        } else {
            profile?.recordDeletedHistory(u, p, row.tmdbId, row.type.name.lowercase(), at)
        }
        history.delete(u, p, id)
    }

    suspend fun removeContinueWatching(type: MediaType, tmdbId: Int) {
        val (u, p) = scope()
        history.deleteForMedia(u, p, tmdbId, type.name)
        profile?.recordDeletedHistory(u, p, tmdbId, type.name.lowercase(), clock())
    }

    suspend fun removeContinueWatching(item: ContinueItem) {
        removeContinueWatching(item.entry.type, item.entry.tmdbId)
    }

    /** "İzlemeye devam et" kartını izlendi olarak işaretler (konum = süre). */
    suspend fun markAsWatched(item: ContinueItem) {
        val (u, p) = scope()
        val now = clock()
        when (item) {
            is ContinueItem.Resume -> {
                val entry = item.entry
                if (entry.durationMs > 0L) {
                    history.markFinished(u, p, entry.id, now)
                } else {
                    val dur = entry.positionMs.coerceAtLeast(1L)
                    history.upsert(
                        entry.copy(
                            userId = u,
                            profileId = p,
                            positionMs = dur,
                            durationMs = dur,
                            lastWatchedAt = now,
                        ),
                    )
                }
            }
            is ContinueItem.Next -> {
                val entry = item.entry
                val existing = history.find(u, p, entry.tmdbId, entry.type, item.season, item.episode)
                val dur = (existing?.durationMs ?: entry.durationMs).coerceAtLeast(1L)
                history.upsert(
                    WatchHistoryEntity(
                        id = existing?.id ?: 0L,
                        tmdbId = entry.tmdbId,
                        type = entry.type,
                        userId = u,
                        profileId = p,
                        season = item.season,
                        episode = item.episode,
                        positionMs = dur,
                        durationMs = dur,
                        lastWatchedAt = now,
                        title = entry.title,
                        posterPath = entry.posterPath,
                        pluginId = entry.pluginId,
                        dataUrl = entry.dataUrl,
                        contentUrl = entry.contentUrl,
                    ),
                )
            }
        }
    }

    /** Play Özeti: etkin kullanıcı + profilin tüm izleme kayıtları (yalnızca yerel okuma). */
    suspend fun summaryRows(): List<WatchHistoryEntity> {
        val (u, p) = scope()
        return history.all(u, p)
    }

    suspend fun clearHistory() {
        val (u, p) = scope()
        val entries = history.all(u, p)
            .map { it.tmdbId to it.type.name.lowercase() }
            .distinct()
        if (entries.isNotEmpty()) {
            profile?.recordDeletedHistory(u, p, entries, clock())
        }
        history.clear(u, p)
    }

    suspend fun clearFavorites() {
        val (u, p) = scope()
        val entries = favorites.all(u, p)
            .map { it.tmdbId to it.type.name.lowercase() }
            .distinct()
        if (entries.isNotEmpty()) {
            profile?.recordDeletedFavorites(u, p, entries, clock())
        }
        favorites.clear(u, p)
    }

    /** Tüm profillerdeki benzersiz favori dizileri (en son eklenen üstte, üst sınır [limit]). */
    suspend fun distinctFavoriteSeries(
        limit: Int = com.kaan.play.data.notify.NewEpisodeRules.MAX_SERIES_PER_CHECK,
    ): List<com.kaan.play.data.db.SeriesFavoriteRef> = favorites.distinctByType(MediaType.Tv, limit)

    fun isFavorite(type: MediaType, tmdbId: Int): Flow<Boolean> =
        profile?.activeProfile?.flatMapLatest { p ->
            val u = p?.id?.let { profile?.userId?.first()?.ifEmpty { "legacy-user" } } ?: "legacy-user"
            val profId = p?.id ?: "legacy-profile"
            favorites.observeIsFavorite(u, profId, tmdbId, type)
        } ?: favorites.observeIsFavorite("legacy-user", "legacy-profile", tmdbId, type)

    suspend fun setFavorite(media: MediaSummary, favorite: Boolean) {
        val (u, p) = scope()
        if (favorite) {
            favorites.add(
                FavoriteEntity(
                    tmdbId = media.id,
                    type = media.type,
                    userId = u,
                    profileId = p,
                    title = media.title,
                    posterPath = media.posterPath,
                    addedAt = clock(),
                ),
            )
            profile?.removeDeletedFavorite(p, media.id, media.type.name)
        } else {
            favorites.remove(u, p, media.id, media.type)
            profile?.recordDeletedFavorite(u, p, media.id, media.type.name.lowercase(), clock())
        }
    }

    suspend fun addHistoryToFavorites(entry: WatchHistoryEntity) {
        val (u, p) = scope()
        favorites.add(
            FavoriteEntity(
                tmdbId = entry.tmdbId,
                type = entry.type,
                userId = u,
                profileId = p,
                title = entry.title,
                posterPath = entry.posterPath,
                addedAt = clock(),
            )
        )
        profile?.removeDeletedFavorite(p, entry.tmdbId, entry.type.name)
    }

    suspend fun progress(target: PlayTarget): WatchHistoryEntity? {
        val (u, p) = scope()
        val r = target.request
        return history.find(u, p, r.tmdbId, r.type, r.season ?: 0, r.episode ?: 0)
    }

    suspend fun saveProgress(target: PlayTarget, positionMs: Long, durationMs: Long): Boolean {
        if (target.request.addonType in listOf("tv", "channel")) return false
        if (!WatchRules.shouldRecord(positionMs, durationMs)) return false
        val (u, p) = scope()
        val r = target.request
        val season = r.season ?: 0
        val episode = r.episode ?: 0
        val existing = history.find(u, p, r.tmdbId, r.type, season, episode)
        history.upsert(
            WatchHistoryEntity(
                id = existing?.id ?: 0,
                tmdbId = r.tmdbId,
                type = r.type,
                userId = u,
                profileId = p,
                season = season,
                episode = episode,
                positionMs = positionMs.coerceAtMost(durationMs),
                durationMs = durationMs,
                lastWatchedAt = clock(),
                title = target.title,
                posterPath = target.posterPath,
                pluginId = r.pluginId,
                dataUrl = r.dataUrl,
                contentUrl = r.contentUrl,
            ),
        )

        return true
    }
}
