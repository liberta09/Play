# İzlenenler sağlayıcısı (Play → Watch List)

Watch List, Play'de **bitirilen** film ve dizi bölümlerini salt okunur bir `ContentProvider` üzerinden okuyabilir. Play'i açmaya gerek yoktur; Play kurulu olmalıdır. (Ters yön, Watch List'ten Play'de Detay açmak için `play-baglantilari.md`.)

## Adres

```
content://com.kaan.play.watched/items
```

Yalnızca `query` desteklenir. `insert` / `update` / `delete` `UnsupportedOperationException` verir. `selection`, `selectionArgs` ve `sortOrder` yok sayılır; satırlar `watched_at` azalan sırada gelir. `projection` verilirse yalnızca aşağıdaki sütunlardan oluşabilir (bilinmeyen sütun `IllegalArgumentException`); `null` ise hepsi gelir.

## Sütunlar

| Sütun | Tür | Anlamı |
|---|---|---|
| `type` | metin | `movie` ya da `tv` |
| `tmdb_id` | tam sayı | TMDB kimliği (her zaman > 0) |
| `season` | tam sayı | Dizide sezon; filmde `0` |
| `episode` | tam sayı | Dizide bölüm; filmde `0` |
| `watched_at` | tam sayı | Son izleme zamanı, epoch milisaniye |

Başka hiçbir alan (başlık, afiş, akış adresi, eklenti/kaynak, konum) verilmez.

## Hangi kayıtlar

- Yalnızca **izlendi** sayılanlar: konum sürenin %90'ından fazla (tam %90 sayılmaz; Play'deki `WatchRules.isWatched` ile aynı).
- Yalnızca TMDB kimliği olanlar (eklentinin kendi içeriği, Canlı TV gibi TMDB'siz kayıtlar gelmez).
- Yalnızca **Ayarlar > Profil ve senkronizasyon > "Watch List'e aktarılacak profil"** seçeneğindeki profilin geçmişi. O an Play'de açık olan profile göre değişmez.
  - Varsayılan: tek profil varsa o, birden fazlaysa ilk (ana) profil.
  - "Kapalı" seçiliyse ya da seçili profil silinmişse sorgu **boş** (sütunlu, satırsız) imleç döner.

## Kim okuyabilir

Yalnızca paket adı `com.kaan.watchlist` **ve** imza sertifikasının SHA-256'sı

```
97:7A:F7:7A:E6:04:9A:E4:1B:34:A2:57:1A:9A:C6:E2:43:6B:FF:AE:2E:05:37:71:E2:45:08:D0:81:F8:14:CE
```

olan uygulama. Play çağıranın UID'sinden paketlerini bulur, `com.kaan.watchlist`'in tüm imza sertifikalarını (API 28+ `GET_SIGNING_CERTIFICATES` / `apkContentsSigners`, API 24–27 `GET_SIGNATURES`) bu değerle karşılaştırır. Tutmazsa `SecurityException`. `adb shell content query` da reddedilir.

Watch List'in imza anahtarı değişirse Play'de `WatchedShareRules.WATCHLIST_CERT_SHA256` güncellenip yeni Play sürümü yayımlanmalıdır.

## Watch List tarafı (Kotlin)

Android 11+ için Watch List manifest'ine:

```xml
<queries>
    <provider android:authorities="com.kaan.play.watched" />
</queries>
```

```kotlin
data class PlayWatched(val type: String, val tmdbId: Int, val season: Int, val episode: Int, val watchedAt: Long)

fun readPlayWatched(context: Context): List<PlayWatched>? = try {
    context.contentResolver.query(
        Uri.parse("content://com.kaan.play.watched/items"), null, null, null, null,
    )?.use { c ->
        val type = c.getColumnIndexOrThrow("type")
        val id = c.getColumnIndexOrThrow("tmdb_id")
        val s = c.getColumnIndexOrThrow("season")
        val e = c.getColumnIndexOrThrow("episode")
        val at = c.getColumnIndexOrThrow("watched_at")
        buildList {
            while (c.moveToNext()) add(PlayWatched(c.getString(type), c.getInt(id), c.getInt(s), c.getInt(e), c.getLong(at)))
        }
    }
} catch (e: SecurityException) {
    null // imza/paket tutmadı
}
```

`query` `null` dönerse Play kurulu değildir (ya da eski sürümdür). Play açılırken ilk istek gelirse en çok 5 sn beklenir; hazır olmazsa `IllegalStateException` gelir, sonra tekrar denenebilir. Sorgu ana iş parçacığında yapılmamalıdır.
