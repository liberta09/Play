# Play ↔ Watch List köprüsü

İki uygulama ayrı kalır; aralarındaki tek köprü salt okunur `ContentProvider`'lardır (ve Watch List'ten Play'de Detay açan `play://open` bağlantısı, `play-baglantilari.md`). Hiçbir taraf diğerinin verisini değiştiremez.

| Yön | Adres | Ne |
|---|---|---|
| Play → Watch List | `content://com.kaan.play.watched/items` | Bitirilen film ve bölümler |
| Play → Watch List | `content://com.kaan.play.watched/progress` | Yarım kalanlar (Watch List'te "Play'de devam et") |
| Play → Watch List | `content://com.kaan.play.watched/favorites` | Play favorileri (Watch List favorilerine yalnızca eklenir) |
| Watch List → Play | `content://com.kaan.watchlist.list/items` | İzlenecekler (Play Kütüphane'de "Watch List: İzlenecekler") |

Her iki yönde de okuyan, karşı tarafın **paket adı ve imza sertifikası SHA-256'sı** ile doğrulanır; tutmazsa `SecurityException` (`adb shell content query` dahil). Okuyan taraf da sağlayıcıyı sunan uygulamanın paket adını ve imzasını denetler (aynı adresi başka bir uygulama sahiplenmişse okunmaz).

# İzlenenler sağlayıcısı (Play → Watch List)

Watch List, Play'de **bitirilen** film ve dizi bölümlerini salt okunur bir `ContentProvider` üzerinden okuyabilir. Play'i açmaya gerek yoktur; Play kurulu olmalıdır.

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

## Yarım kalanlar: `/progress`

```
content://com.kaan.play.watched/progress
```

Aynı sağlayıcı, aynı imza denetimi, aynı seçili profil ("Kapalı" ise boş imleç), aynı `query` kuralları. Satırlar `updated_at` azalan.

| Sütun | Tür | Anlamı |
|---|---|---|
| `type` | metin | `movie` ya da `tv` |
| `tmdb_id` | tam sayı | TMDB kimliği (> 0) |
| `season` | tam sayı | Dizide sezon; filmde `0` |
| `episode` | tam sayı | Dizide bölüm; filmde `0` |
| `position_ms` | tam sayı | Kaldığı yer |
| `duration_ms` | tam sayı | Süre (> 0) |
| `updated_at` | tam sayı | Son izleme zamanı, epoch ms |
| `title` | metin | Film ya da dizi adı (Play'in kaydettiği) |
| `poster_path` | metin / null | Yalnızca TMDB görsel yolu (`/abc.jpg`); başka adres verilmez |

Seçim Play'in kendi "İzlemeye devam et" satırıyla aynıdır: her içeriğin (tür + TMDB kimliği) **en son izlenen** satırı alınır ve yalnızca o satır `WatchRules.isResumable` ise (≥ 30 sn izlendi, süre biliniyor, %90'ı geçmedi) verilir. Dizide son izlenen bölüm bitmişse dizi gelmez (eski yarım bölüm öne çıkmaz). Kural `WatchedShareRules.progress`.

Watch List bu satırları **yalnızca gösterir** (ana sayfada "Play'de devam et"; dokununca `play://open` ile Play'de, dizide o bölümle açılır). Listeye, yerel kayda, buluta ve Trakt'a yazılmaz; uygulama öne gelince yeniden okunur.

## Favoriler: `/favorites`

```
content://com.kaan.play.watched/favorites
```

| Sütun | Tür | Anlamı |
|---|---|---|
| `type` | metin | `movie` ya da `tv` |
| `tmdb_id` | tam sayı | TMDB kimliği (> 0) |
| `added_at` | tam sayı | Play'de favoriye eklenme zamanı, epoch ms |
| `title` | metin | Ad |
| `poster_path` | metin / null | Yalnızca TMDB görsel yolu |

Seçili profilin favorileri, tür + kimlik başına bir satır, `added_at` azalan. Kural `WatchedShareRules.favorites`.

Watch List bunları favorilerine **yalnızca ekler** (hiçbir favoriyi çıkarmaz), izlenenler senkronuyla aynı korumalarla: bulut verisi yüklenmeden yazmaz, ortak `Mutex`, ağ (TMDB) aşaması IO'da, uygulama Main'de en güncel liste üzerinde, eşleştirme id + tür (aynı id başka türle varsa dokunulmaz), "işlendi" kaydı (`fav_movie_<id>` / `fav_tv_<id>` → `added_at`) `saveLocalData()`'dan sonra. **Elle çıkarılan favori geri eklenmez:** Watch List'te favoriden çıkarma anı aynı anahtara yazılır; Play'deki favorinin `added_at`'i bundan yeni değilse atlanır (Play'de sonradan yeniden favoriye alınırsa eklenir).

# İzlenecekler sağlayıcısı (Watch List → Play)

```
content://com.kaan.watchlist.list/items
```

Watch List'in salt okunur sağlayıcısı (`WatchListItemsProvider`, exported). Yalnızca `query`; `insert` / `update` / `delete` `UnsupportedOperationException`. `selection`/`sortOrder` yok sayılır, `projection` yalnızca aşağıdaki sütunlardan oluşabilir.

| Sütun | Tür | Anlamı |
|---|---|---|
| `type` | metin | `movie` ya da `tv` |
| `tmdb_id` | tam sayı | TMDB kimliği (> 0) |
| `title` | metin | Ad |
| `poster_path` | metin / null | Yalnızca TMDB görsel yolu |
| `added_at` | tam sayı | Listeye eklenme zamanı, epoch ms (bilinmiyorsa 0) |

- Yalnızca izleme listesindeki **izlenmemiş film** ve **tamamlanmamış dizi** (izlendi değil ve bilinen bölüm sayısının hepsi izlenmemiş). `added_at` azalan. Kural `WatchListShareRules`.
- Veri Watch List'in yerel kaydından (izleme listesi JSON'u) okunur; uygulamanın deposu/ağı/Firebase başlatılmaz.
- **Kim okuyabilir:** yalnızca paket adı `com.kaan.play` ve imza sertifikası SHA-256'sı

```
5C:7C:D2:BD:91:94:65:86:D1:25:E5:9A:84:85:44:F7:DB:10:B4:2A:B0:C0:D3:D6:DD:30:C5:B8:C4:E9:F4:4F
```

olan uygulama (`PlayBridgeClient.PLAY_CERT_SHA256`). Play'in imza anahtarı değişirse Watch List güncellenmelidir.

**Play tarafı:** Kütüphane'de "Watch List: İzlenecekler" yatay afiş sırası (Favoriler'in altında). Canlı okunur, Play veritabanına kopyalanmaz; ekran öne gelince yeniden okunur; dokununca (Tamam) Detay açılır. Sıra yalnızca **açık profil "Watch List'e aktarılacak profil" ise** görünür; Watch List yoksa, eskiyse (sağlayıcı/sütun yok), imzası tutmuyorsa ya da hata/`SecurityException` verirse görünmez. Okuma arka planda (`WatchListReader`, kurallar `WatchListImportRules`, en çok 50 kart). Play manifest'inde `<queries><provider android:authorities="com.kaan.watchlist.list" /></queries>`.
