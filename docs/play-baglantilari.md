# Play bağlantıları (`play://open`)

Başka bir uygulama (ör. Watch List) Play'de bir film ya da dizinin **Detay sayfasını** açabilir. Bağlantı yalnızca Detay'ı açar: oynatmaz, indirmez, eklenti eklemez, veri değiştirmez. Profil seçimi ve PIN her zamanki gibi önce gelir.

## Biçim

```
play://open?type=<movie|tv>&tmdb=<TMDB kimliği>[&s=<sezon>&e=<bölüm>]
```

| Parametre | Zorunlu | Kural |
|---|---|---|
| `type` | evet | `movie` ya da `tv` (büyük/küçük harf fark etmez) |
| `tmdb` | evet | TMDB kimliği, pozitif tam sayı |
| `s`, `e` | hayır | Yalnızca `tv` için; ikisi birlikte ve pozitif tam sayıysa o sezon seçilir, bölüm görünür yapılır. Sezon yoksa ilk sezon açılır. |

Bilinmeyen parametreler yok sayılır. Aynı parametre birden çok kez verilirse ilk değer geçerlidir. Geçersiz bağlantıda (eksik/yanlış `type` ya da `tmdb`) Play her zamanki gibi açılır.

## Örnekler

```
play://open?type=movie&tmdb=475557          Joker
play://open?type=tv&tmdb=4057               Criminal Minds
play://open?type=tv&tmdb=4057&s=3&e=5       Criminal Minds, 3. sezon 5. bölüm görünür
```

## Play kurulu değilse

Bağlantıyı açan uygulama `ActivityNotFoundException` alır. Kullanıcıya "Play kurulu değil" deyip indirme sayfasını önerin:
https://github.com/liberta09/Play/releases/latest

## Kotlin örneği

```kotlin
fun openInPlay(context: Context, type: String, tmdbId: Int, season: Int? = null, episode: Int? = null) {
    val query = buildString {
        append("type=").append(type).append("&tmdb=").append(tmdbId)
        if (type == "tv" && season != null && episode != null) append("&s=").append(season).append("&e=").append(episode)
    }
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("play://open?$query"))
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        // Play kurulu değil
        Toast.makeText(context, "Play kurulu değil", Toast.LENGTH_SHORT).show()
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/liberta09/Play/releases/latest")))
    }
}
```

Etkinlik dışından (`Application` bağlamı) çağırırken `intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)` ekleyin.

## Ters yön: izlenenler

Watch List, Play'de bitirilen film ve bölümleri salt okunur bir sağlayıcıdan okuyabilir: `watchlist-izlenenler.md`.
