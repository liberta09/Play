package com.kaan.play.data.watchlist

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.kaan.play.AppContainer
import com.kaan.play.PlayApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Salt okunur: `content://com.kaan.play.watched/items`. Yalnızca Watch List (paket adı + imza sertifikası) okuyabilir;
 * başka her çağıran [SecurityException] alır. Seçili profilin izlendi kayıtlarını verir (başlık/adres/kaynak yok).
 * Kurallar [WatchedShareRules]; sözleşme `docs/watchlist-izlenenler.md`.
 */
class WatchedItemsProvider : ContentProvider() {

    private val matcher = UriMatcher(UriMatcher.NO_MATCH).apply {
        addURI(WatchedShareRules.AUTHORITY, WatchedShareRules.PATH_ITEMS, ITEMS)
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
        require(matcher.match(uri) == ITEMS) { "Unknown uri" }
        val columns = projection?.toList()?.takeIf { it.isNotEmpty() } ?: WatchedShareRules.COLUMNS
        require(columns.all { it in WatchedShareRules.COLUMNS }) { "Unknown column" }

        val container = awaitContainer() ?: throw IllegalStateException("Play is starting")
        val items = runBlocking {
            val profiles = container.localProfile
            val profileId = profiles.watchListProfileId.first() ?: return@runBlocking emptyList()
            val userId = profiles.userId.first().ifEmpty { "legacy-user" }
            WatchedShareRules.items(container.database.watchHistoryDao().all(userId, profileId))
        }
        val cursor = MatrixCursor(columns.toTypedArray(), items.size)
        for (item in items) {
            cursor.addRow(
                columns.map { column ->
                    when (column) {
                        WatchedShareRules.COL_TYPE -> item.type
                        WatchedShareRules.COL_TMDB_ID -> item.tmdbId
                        WatchedShareRules.COL_SEASON -> item.season
                        WatchedShareRules.COL_EPISODE -> item.episode
                        else -> item.watchedAt
                    }
                },
            )
        }
        Log.i(TAG, "Watch List okudu: ${items.size} kayıt")
        return cursor
    }

    override fun getType(uri: Uri): String? =
        if (matcher.match(uri) == ITEMS) "vnd.android.cursor.dir/vnd.${WatchedShareRules.AUTHORITY}.item" else null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException("Read-only")

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Read-only")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Read-only")

    private fun enforceCaller() {
        val pm = context?.packageManager ?: throw SecurityException("Not allowed")
        val uid = Binder.getCallingUid()
        val packages = pm.getPackagesForUid(uid)?.toList().orEmpty()
        if (!WatchedShareRules.isAuthorized(packages) { signerDigests(pm, it) }) {
            Log.w(TAG, "İzlenenler isteği reddedildi (uid=$uid)")
            throw SecurityException("Not allowed")
        }
    }

    /** Paketin şu anki imza sertifikalarının SHA-256'ları; API 28 altında GET_SIGNATURES ile. */
    @Suppress("DEPRECATION")
    private fun signerDigests(pm: PackageManager, packageName: String): List<String>? {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo ?: return null
            info.apkContentsSigners
        } else {
            pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES).signatures
        } ?: return null
        return signatures.map { WatchedShareRules.sha256Hex(it.toByteArray()) }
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
        const val CONTAINER_WAIT_MS = 5_000L
    }
}
