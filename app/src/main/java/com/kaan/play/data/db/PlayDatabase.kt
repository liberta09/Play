package com.kaan.play.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AddonEntity::class, PluginEntity::class, WatchHistoryEntity::class, FavoriteEntity::class,
        SubtitleLanguageEntity::class, SubtitleOffsetEntity::class, DownloadEntity::class,
        LiveChannelActivityEntity::class, LiveChannelOrderEntity::class,
        LiveCatalogEntity::class, LiveCatalogChannelEntity::class,
    ],
    version = 9,
    exportSchema = true,
)
abstract class PlayDatabase : RoomDatabase() {
    abstract fun addonDao(): AddonDao
    abstract fun pluginDao(): PluginDao
    abstract fun watchHistoryDao(): WatchHistoryDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun subtitleDao(): SubtitleDao
    abstract fun downloadDao(): DownloadDao
    abstract fun liveChannelDao(): LiveChannelDao
    abstract fun liveCatalogDao(): LiveCatalogDao

    companion object {
        /**
         * 8 -> 9: `subtitle_offset` tablosuna otomatik altyazı eşitlemesinin hız oranı (`rate`, varsayılan 1.0) eklendi.
         * Mevcut kaydırmalar aynen korunur (hız 1 = eski davranış).
         */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `subtitle_offset` ADD COLUMN `rate` REAL NOT NULL DEFAULT 1.0")
            }
        }

        /**
         * 7 -> 8: Canlı TV kullanıcı kanal listeleri (`live_catalog` ve `live_catalog_channel`) eklendi.
         * Mevcut tüm tablolar ve kullanıcı verileri korunur.
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `live_catalog` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `live_catalog_channel` (`catalogId` INTEGER NOT NULL, " +
                        "`channelKey` TEXT NOT NULL, `sortIndex` INTEGER NOT NULL, `title` TEXT NOT NULL, " +
                        "`logoUrl` TEXT, `routesJson` TEXT NOT NULL, PRIMARY KEY(`catalogId`, `channelKey`), " +
                        "FOREIGN KEY(`catalogId`) REFERENCES `live_catalog`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_live_catalog_channel_catalogId` ON `live_catalog_channel` (`catalogId`)",
                )
            }
        }
        /**
         * 6 -> 7: Canlı TV kanal etkinliği (son izlenme, favori) ve manuel sıralama tabloları eklendi.
         * Mevcut tüm tablolar ve kullanıcı verileri korunur.
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `live_channel_activity` (`channelKey` TEXT NOT NULL, " +
                        "`lastWatchedAt` INTEGER NOT NULL, `isFavorite` INTEGER NOT NULL, PRIMARY KEY(`channelKey`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `live_channel_order` (`channelKey` TEXT NOT NULL, " +
                        "`sortIndex` INTEGER NOT NULL, PRIMARY KEY(`channelKey`))",
                )
            }
        }
        /**
         * 5 -> 6: Profil ve senkronizasyon desteği: watch_history ve favorites tablolarına `userId` ve `profileId`
         * alanları eklendi. Mevcut kayıtlar 'legacy-user' / 'legacy-profile' olarak taşınır.
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `watch_history_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`tmdbId` INTEGER NOT NULL, `type` TEXT NOT NULL, `userId` TEXT NOT NULL DEFAULT 'legacy-user', " +
                        "`profileId` TEXT NOT NULL DEFAULT 'legacy-profile', `season` INTEGER NOT NULL, `episode` INTEGER NOT NULL, " +
                        "`positionMs` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL, `lastWatchedAt` INTEGER NOT NULL, " +
                        "`title` TEXT NOT NULL, `posterPath` TEXT, `pluginId` TEXT, `dataUrl` TEXT, `contentUrl` TEXT)"
                )
                db.execSQL(
                    "INSERT INTO `watch_history_new` (`id`,`tmdbId`,`type`,`season`,`episode`,`positionMs`,`durationMs`,`lastWatchedAt`,`title`,`posterPath`,`pluginId`,`dataUrl`,`contentUrl`) " +
                        "SELECT `id`,`tmdbId`,`type`,`season`,`episode`,`positionMs`,`durationMs`,`lastWatchedAt`,`title`,`posterPath`,`pluginId`,`dataUrl`,`contentUrl` FROM `watch_history`"
                )
                db.execSQL("DROP TABLE `watch_history`")
                db.execSQL("ALTER TABLE `watch_history_new` RENAME TO `watch_history`")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_watch_history_userId_profileId_tmdbId_type_season_episode` " +
                        "ON `watch_history` (`userId`,`profileId`,`tmdbId`,`type`,`season`,`episode`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_watch_history_userId_profileId_lastWatchedAt` " +
                        "ON `watch_history` (`userId`,`profileId`,`lastWatchedAt`)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `favorites_new` (`tmdbId` INTEGER NOT NULL, `type` TEXT NOT NULL, " +
                        "`userId` TEXT NOT NULL DEFAULT 'legacy-user', `profileId` TEXT NOT NULL DEFAULT 'legacy-profile', " +
                        "`title` TEXT NOT NULL, `posterPath` TEXT, `addedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`userId`,`profileId`,`tmdbId`,`type`))"
                )
                db.execSQL(
                    "INSERT INTO `favorites_new` (`tmdbId`,`type`,`title`,`posterPath`,`addedAt`) " +
                        "SELECT `tmdbId`,`type`,`title`,`posterPath`,`addedAt` FROM `favorites`"
                )
                db.execSQL("DROP TABLE `favorites`")
                db.execSQL("ALTER TABLE `favorites_new` RENAME TO `favorites`")
            }
        }

        /**
         * 4 -> 5 (Faz D / Aşama 2): watch_history tablosuna eklenti doğrudan izleme alanları
         * (`pluginId`, `dataUrl`, `contentUrl`). Mevcut kayıtlarda null kalır.
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `watch_history` ADD COLUMN `pluginId` TEXT")
                db.execSQL("ALTER TABLE `watch_history` ADD COLUMN `dataUrl` TEXT")
                db.execSQL("ALTER TABLE `watch_history` ADD COLUMN `contentUrl` TEXT")
            }
        }

        /**
         * 3 -> 4 (Faz 4/B): indirilenler tablosu. Mevcut tablolara dokunulmaz. SQL, Room'un dışa aktardığı `schemas/4.json`
         * ile birebir aynıdır.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `downloads` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`tmdbId` INTEGER NOT NULL, `imdbId` TEXT, `type` TEXT NOT NULL, `season` INTEGER NOT NULL, " +
                        "`episode` INTEGER NOT NULL, `title` TEXT NOT NULL, `posterPath` TEXT, `sourceName` TEXT NOT NULL, " +
                        "`sourceUrl` TEXT NOT NULL, `headersJson` TEXT NOT NULL, `status` TEXT NOT NULL, " +
                        "`downloadedBytes` INTEGER NOT NULL, `totalBytes` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "`subtitlesJson` TEXT NOT NULL)",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_downloads_tmdbId_type_season_episode` " +
                        "ON `downloads` (`tmdbId`, `type`, `season`, `episode`)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_downloads_createdAt` ON `downloads` (`createdAt`)")
            }
        }

        /**
         * 2 -> 3 (Faz 4/A): altyazı dili ve senkron kaydırması için iki yeni tablo. Mevcut tablolara dokunulmaz.
         * SQL, Room'un dışa aktardığı `schemas/3.json` ile birebir aynıdır.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `subtitle_language` (`contentKey` TEXT NOT NULL, `language` TEXT NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`contentKey`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `subtitle_offset` (`contentKey` TEXT NOT NULL, `subtitleKey` TEXT NOT NULL, " +
                        "`offsetMs` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`contentKey`, `subtitleKey`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_subtitle_offset_updatedAt` ON `subtitle_offset` (`updatedAt`)")
            }
        }

        /**
         * 1 -> 2 (Faz 2): `plugins` tablosu genişledi. Tablo Faz 1'de hiç kullanılmadığı için boştur; veri taşımaya gerek
         * yok, tablo yeniden kurulur. Diğer tablolara dokunulmaz (geçmiş, favoriler, addon'lar korunur).
         * SQL, Room'un dışa aktardığı `schemas/2.json` ile birebir aynıdır.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `plugins`")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `plugins` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`repoId` INTEGER NOT NULL, `pluginId` TEXT NOT NULL, `name` TEXT NOT NULL, `version` TEXT, " +
                        "`description` TEXT, `filename` TEXT NOT NULL, `scriptUrl` TEXT NOT NULL, " +
                        "`supportedTypes` TEXT NOT NULL, `contentLanguage` TEXT NOT NULL, `hasSettings` INTEGER NOT NULL, " +
                        "`sha256` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, " +
                        "`installedAt` INTEGER NOT NULL, FOREIGN KEY(`repoId`) REFERENCES `addons`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_plugins_repoId` ON `plugins` (`repoId`)")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_plugins_repoId_pluginId` ON `plugins` (`repoId`, `pluginId`)",
                )
            }
        }
    }
}
