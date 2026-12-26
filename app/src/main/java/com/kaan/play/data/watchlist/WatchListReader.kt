package com.kaan.play.data.watchlist

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Watch List'in izlenecekler listesini (`content://com.kaan.watchlist.list/items`) canlı okur; Play'in veritabanına
 * kopyalanmaz. Watch List kurulu değilse, eski sürümse (sağlayıcı yok / sütun eksik), imzası tutmuyorsa ya da hata ya da
 * [SecurityException] verirse null döner (Kütüphane'de sıra görünmez). Okuma arka planda (IO).
 */
class WatchListReader(private val context: Context) {

    suspend fun read(): List<WatchListImportRules.Item>? = withContext(Dispatchers.IO) {
        try {
            val pm = context.packageManager
            val provider = pm.resolveContentProvider(WatchListImportRules.AUTHORITY, 0) ?: return@withContext null
            if (!WatchListImportRules.isTrustedProvider(provider.packageName) { PackageSigners.digests(pm, it) }) {
                Log.w(TAG, "İzlenecekler sağlayıcısı Watch List değil; okunmadı")
                return@withContext null
            }
            val uri = Uri.parse("content://${WatchListImportRules.AUTHORITY}/${WatchListImportRules.PATH_ITEMS}")
            val raw = context.contentResolver.query(uri, WatchListImportRules.COLUMNS.toTypedArray(), null, null, null)?.use { c ->
                val type = c.getColumnIndexOrThrow(WatchListImportRules.COL_TYPE)
                val id = c.getColumnIndexOrThrow(WatchListImportRules.COL_TMDB_ID)
                val title = c.getColumnIndexOrThrow(WatchListImportRules.COL_TITLE)
                val poster = c.getColumnIndexOrThrow(WatchListImportRules.COL_POSTER_PATH)
                val added = c.getColumnIndexOrThrow(WatchListImportRules.COL_ADDED_AT)
                buildList<WatchListImportRules.RawRow> {
                    while (c.moveToNext() && size < MAX_RAW_ROWS) {
                        add(
                            WatchListImportRules.RawRow(
                                type = c.getString(type),
                                tmdbId = c.getLong(id),
                                title = c.getString(title),
                                posterPath = c.getString(poster),
                                addedAt = c.getLong(added),
                            ),
                        )
                    }
                }
            } ?: return@withContext null
            WatchListImportRules.items(raw).also { Log.i(TAG, "İzlenecekler okundu: ${it.size} kayıt") }
        } catch (e: SecurityException) {
            Log.w(TAG, "İzlenecekler okunamadı: izin yok")
            null
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "İzlenecekler okunamadı: ${e.javaClass.simpleName}")
            null
        }
    }

    private companion object {
        const val TAG = "PlayWatchList"
        const val MAX_RAW_ROWS = 1_000
    }
}
