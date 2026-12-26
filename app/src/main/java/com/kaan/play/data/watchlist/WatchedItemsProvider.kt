package com.kaan.play.data.watchlist

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.SystemClock
import android.util.Log
import com.kaan.play.AppContainer
import com.kaan.play.PlayApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Salt okunur: `content://com.kaan.play.watched/items` (izlenenler), `/progress` (yarım kalanlar), `/favorites`. Yalnızca Watch List (paket adı + imza sertifikası) okuyabilir;
 * başka her çağıran [SecurityException] alır. Seçili profilin izlendi kayıtlarını verir (başlık/adres/kaynak yok).
 * Kurallar [WatchedShareRules]; sözleşme `docs/watchlist-izlenenler.md`.
 */
class WatchedItemsProvider : ContentProvider() {

    private val matcher = UriMatcher(UriMatcher.NO_MATCH).apply {
        addURI(WatchedShareRules.AUTHORITY, WatchedShareRules.PATH_ITEMS, ITEMS)
        addURI(WatchedShareRules.AUTHORITY, WatchedShareRules.PATH_PROGRESS, PROGRESS)
        addURI(WatchedShareRules.AUTHORITY, WatchedShareRules.PATH_FAVORITES, FAVORITES)
    }

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        enforceCaller()
        val code = matcher.match(uri)
        val allColumns = when (code) {
            ITEMS -> WatchedShareRules.COLUMNS
            PROGRESS -> WatchedShareRules.PROGRESS_COLUMNS
            FAVORITES -> WatchedShareRules.FAVORITE_COLUMNS
            else -> throw IllegalArgumentException("Unknown uri")
        }
        val columns = projection?.toList()?.takeIf { it.isNotEmpty() } ?: allColumns
        require(columns.all { it in allColumns }) { "Unknown column" }

        val container = awaitContainer() ?: throw IllegalStateException("Play is starting")
        val rows: List<Map<String, Any?>> = runBlocking {
            val profiles = container.localProfile
            val profileId = profiles.watchListProfileId.first() ?: return@runBlocking emptyList()
            val userId = profiles.userId.first().ifEmpty { "legacy-user" }
            when (code) {
                ITEMS -> WatchedShareRules.items(container.database.watchHistoryDao().all(userId, profileId)).map {
                    mapOf(
                        WatchedShareRules.COL_TYPE to it.type,
                        WatchedShareRules.COL_TMDB_ID to it.tmdbId,
                        WatchedShareRules.COL_SEASON to it.season,
                        WatchedShareRules.COL_EPISODE to it.episode,
                        WatchedShareRules.COL_WATCHED_AT to it.watchedAt,
                    )
                }
                PROGRESS -> WatchedShareRules.progress(container.database.watchHistoryDao().all(userId, profileId)).map {
                    mapOf(
                        WatchedShareRules.COL_TYPE to it.type,
                        WatchedShareRules.COL_TMDB_ID to it.tmdbId,
                        WatchedShareRules.COL_SEASON to it.season,
                        WatchedShareRules.COL_EPISODE to it.episode,
                        WatchedShareRules.COL_POSITION_MS to it.positionMs,
                        WatchedShareRules.COL_DURATION_MS to it.durationMs,
                        WatchedShareRules.COL_UPDATED_AT to it.updatedAt,
                        WatchedShareRules.COL_TITLE to it.title,
                        WatchedShareRules.COL_POSTER_PATH to it.posterPath,
                    )
                }
                else -> WatchedShareRules.favorites(container.database.favoriteDao().all(userId, profileId)).map {
                    mapOf(
                        WatchedShareRules.COL_TYPE to it.type,
                        WatchedShareRules.COL_TMDB_ID to it.tmdbId,
                        WatchedShareRules.COL_ADDED_AT to it.addedAt,
                        WatchedShareRules.COL_TITLE to it.title,
                        WatchedShareRules.COL_POSTER_PATH to it.posterPath,
                    )
                }
            }
        }
        val cursor = MatrixCursor(columns.toTypedArray(), rows.size)
        for (row in rows) cursor.addRow(columns.map { row[it] })
        Log.i(TAG, "Watch List okudu: ${uri.lastPathSegment} ${rows.size} kayıt")
        return cursor
    }

    override fun getType(uri: Uri): String? = when (matcher.match(uri)) {
        ITEMS -> "vnd.android.cursor.dir/vnd.${WatchedShareRules.AUTHORITY}.item"
        PROGRESS -> "vnd.android.cursor.dir/vnd.${WatchedShareRules.AUTHORITY}.progress"
        FAVORITES -> "vnd.android.cursor.dir/vnd.${WatchedShareRules.AUTHORITY}.favorite"
        else -> null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException("Read-only")

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Read-only")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Read-only")

    private fun enforceCaller() {
        val pm = context?.packageManager ?: throw SecurityException("Not allowed")
        val uid = Binder.getCallingUid()
        val packages = pm.getPackagesForUid(uid)?.toList().orEmpty()
        if (!WatchedShareRules.isAuthorized(packages) { PackageSigners.digests(pm, it) }) {
            Log.w(TAG, "İzlenenler isteği reddedildi (uid=$uid)")
            throw SecurityException("Not allowed")
        }
    }

    /** Sağlayıcı Application.onCreate'ten önce kurulur; ilk istek açılışa denk gelirse kısa süre beklenir. */
    private fun awaitContainer(): AppContainer? {
        val app = context?.applicationContext as? PlayApp ?: return null
        val deadline = SystemClock.uptimeMillis() + CONTAINER_WAIT_MS
        while (true) {
            app.containerOrNull?.let { return it }
            if (SystemClock.uptimeMillis() > deadline) return null
            SystemClock.sleep(50)
        }
    }

    private companion object {
        const val TAG = "PlayWatchList"
        const val ITEMS = 1
        const val PROGRESS = 2
        const val FAVORITES = 3
        const val CONTAINER_WAIT_MS = 5_000L
    }
}
