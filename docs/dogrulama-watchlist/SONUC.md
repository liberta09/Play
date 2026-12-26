# Doğrulama: izlenenleri Watch List ile paylaşma (dal `ozellik/watchlist-izlendi`, 2026-12-22)

Sözleşme: `docs/watchlist-izlenenler.md`. Sürüm numarası değişmedi (1.4.2 / 54).

## İmza parmak izi

`C:\Users\okay\Desktop\WatchList.apk` (com.kaan.watchlist 1.1.22, versionCode 20), `apksigner verify --print-certs`:

```
Verified using v2 scheme (APK Signature Scheme v2): true
Number of signers: 1
Signer #1 certificate DN: CN=WatchList, OU=Mobile, O=WatchList, L=City, ST=State, C=TR
Signer #1 certificate SHA-256 digest: 977af77ae6049ae41b34a2571a9ac6e2436bffae2e053771e24508d081f814ce
```

Bu değer `WatchedShareRules.WATCHLIST_CERT_SHA256`'dır.

## Birim testleri

`WatchedShareRulesTest`: 25 test, 0 hata. Kapsam: tam %90 verilmez / %90'ın üstü verilir / yarım ve süresiz verilmez / `tmdb_id <= 0` verilmez / bölümde sezon-bölüm korunur, filmde 0 / yeni önce / yalnızca sözleşme sütunları; profil: tek profil, birden çok profilde ilk, profil yok, açık seçim, Kapalı, olmayan profil = Kapalı, paylaşılan profil silinince Kapalı (varsayılan dahil), başka profil silinince seçim aynen, senkron yeniden eşlemesi; çağıran: doğru paket + imza kabul, `com.android.shell` ret, aynı imzalı başka paket ret, Play'in kendisi ret, paket yok ret, yanlış imza ret, fazladan bilinmeyen imza ret, okunamayan imza (null / boş / istisna) ret, SHA-256 test vektörü.

Tüm birim testleri (`testDebugUnitTest`): 1866 test, 0 hata, 2 atlandı.

## Release (R8) kurulumu

`assembleRelease` → `Play-1.4.2.apk` (68127076 bayt). Cihazdaki Play ile aynı imza (`5c7cd2bd…f44f`), LDPlayer (Android 9, API 28) üzerine `adb install -r`:

```
firstInstallTime=2026-11-12 18:59:50   (kurulumdan önce ve sonra aynı: veri silinmedi)
lastUpdateTime=2026-12-22 20:16:40
[com.kaan.play.watched]: Provider{… com.kaan.play/.data.watchlist.WatchedItemsProvider}
```

## adb reddi

```
$ adb shell content query --uri content://com.kaan.play.watched/items
Error while accessing provider:com.kaan.play.watched
java.lang.SecurityException: Not allowed
	at android.os.Parcel.createException(Parcel.java:1967)
	at android.os.Parcel.readException(Parcel.java:1935)
	at android.database.DatabaseUtils.readExceptionFromParcel(DatabaseUtils.java:183)
	at android.database.DatabaseUtils.readExceptionFromParcel(DatabaseUtils.java:135)
	at android.content.ContentProviderProxy.query(ContentProviderNative.java:418)
	...

$ adb shell content insert --uri content://com.kaan.play.watched/items --bind type:s:movie
Error while accessing provider:com.kaan.play.watched
java.lang.UnsupportedOperationException: Read-only

logcat: W PlayWatchList: İzlenenler isteği reddedildi (uid=2000)
```

Play kapalıyken gelen bu istek süreci sağlayıcı üzerinden başlattı (`am_proc_start … content provider … WatchedItemsProvider`); süreç oturum boyunca çökmeden kaldı.

## %90'ı geçen oynatma

- **Joker (film, 475557):** %2'den oynatıldı, kumandayla 1:56:19 / 2:01:55'e (%95,4) sarıldı, Geri. Detay: "Tamamlandı".
- **Criminal Minds S1 B2 (4057):** %26'dan oynatıldı, 42:03 / 44:16'ya (%95) sarıldı, Geri. Detay bölüm satırı: "Tamamlandı".

Bu iki kayıt sözleşmeye göre sağlayıcının döndüreceği satırlardır (`movie,475557,0,0,…` ve `tv,4057,1,2,…`). **Cihazda olumlu okuma denenmedi:** doğru imzalı Watch List'in sağlayıcıyı sorgulayan sürümü henüz yok; olumlu yol birim testleriyle doğrulandı.

## Ayarlar

Profil ve senkronizasyon > "Watch List'e aktarılacak profil", değer "Varsayılan" (cihazdaki iki profilden ilki). Pencere: Kapalı / Varsayılan (seçili) / P. Değiştirilmeden kapatıldı.

## Regresyon (release, LDPlayer)

| İçerik | 60 sn oynatma | Geri |
|---|---|---|
| Örümcek-Adam (557) | 3:02'ye kadar oynadı (Imu, dublajlı gömülü ses) | Aşağı ile açılan Kaynak paneli Geri ile kapandı, ikinci Geri Detay'a döndü |
| Joker (475557) | 3:02'ye kadar oynadı | Detay'a döndü |
| Criminal Minds S1 B2 | %26'dan başladı, 60 sn sonunda 12:17'de oynuyordu | bölüm listesine döndü |
| BBC News HD (Canlı TV) | 60 sn yayın | Canlı TV ızgarasına döndü |

Logcat: ana tampon taştığı için (20:24'ten önce silindi) kanıt olay tamponundan (açılış 19:37'den beri) ve dropbox'tan alındı:

```
FATAL: 0   VerifyError: 0   ANR: 0   (logcat -b all)
am_crash / am_anr com.kaan.play: yok
Play süreci 6291: 20:16:48'den testin sonuna kadar yeniden başlamadı
dropbox 20:16–20:26: yalnızca system_server_wtf (KernelWakelockReader, emülatörün kendisi)
```

# Köprü tamamlama (2026-12-26)

Play dalı `ozellik/watchlist-izlendi` (release imzalı, versionCode 54, veri silinmeden `adb install -r`), Watch List `v1.1.21-test` dalı 1.1.26 / code 24 (release imzalı, üzerine kuruldu). LDPlayer 1600×900, Android 9. Ekran görüntüleri ve günlük özeti `kopru/`.

**İmzalar (`apksigner verify --print-certs`):** Play release `5c7cd2bd…c4e9f44f` (kurulu 1.4.2 ile aynı), Watch List release `977af77a…d081f814ce` (istenen değer; kurulu 1.1.22 ile aynı).

**Watch List oturumu:** `FirebaseSync: AUTH STATE CHANGED: signedIn=true, anonymous=true, uid=null`. Gerçek hesaba giriş yok (anonim), `updateFirebase` her yazmada `WRITE SKIPPED: User is guest or anonymous` dedi, Trakt bağlı değil ("Trakt Hesabını Bağla"). Bu yüzden uçtan uca akışlar denendi; buluta ve Trakt'a hiçbir şey gitmedi.

**Hazırlık:** Play'de "Test" profili oluşturuldu, Ayarlar > "Watch List'e aktarılacak profil" = Test (`ayar_watchlist_profili_test.png`). Test bitince Play'de açık profil eskisi gibi "Varsayılan"a döndürüldü.

## adb reddi

`adb shell content query` dört adreste de `java.lang.SecurityException: Not allowed`: `com.kaan.play.watched/items`, `/progress`, `/favorites` ve `com.kaan.watchlist.list/items` (günlük: `PlayWatchList: İzlenenler isteği reddedildi (uid=2000)`, `WatchListShare: İzlenecekler isteği reddedildi (uid=2000)`). Gerçek uygulamalar arasında okuma geçti (`Watch List okudu: progress 3 kayıt`, `Play izlenecekleri okudu: 2 kayıt`).

## Uçtan uca

| Akış | Adım | Sonuç | Kanıt |
|---|---|---|---|
| İzlenecekler (WL → Play) | WL'de Odyssey ve Breaking Bad "İzlenecek" olarak eklendi | Play Kütüphane'de "Watch List: İzlenecekler": Breaking Bad, Odyssey (yeni önce) | `e2e_01_play_library_watchlist.png` |
| | Kumanda: Yukarı/Aşağı ile karta odak (turkuaz halka), Sol, Tamam | Breaking Bad Detay'ı açıldı | `e2e_02_dpad_focus.png`, `e2e_03_detail_from_watchlist.png` |
| | Joker WL'de izlendi olunca | Play sırası yine 2 kart (izlenen gelmez; sağlayıcı `2 kayıt`) | `e2e_10_play_library_after.png` |
| | Play'de açık profil "Varsayılan" (WL profili değil) | Sıra görünmez | `e2e_11_play_other_profile_hidden.png` |
| Favoriler (Play → WL) | Play Test profilinde Breaking Bad (WL listesinde var) ve Joker (yok) favoriye alındı, WL öne getirildi | "Play'den 2 favori eklendi"; WL Favoriler: Joker, Breaking Bad; Breaking Bad liste kaydı yeniden kullanıldı ("Favorilerde") | `e2e_04_wl_favorites_from_play.png` |
| | WL'de Joker favoriden elle çıkarıldı, WL yeniden öne getirildi (Play'de hâlâ 2 favori, `favorites 2 kayıt` okundu) | Joker **geri eklenmedi** (Toplam: 1, bildirim yok) | `e2e_05_wl_removed_not_readded.png` |
| Devam et (Play → WL) | Play Test profilinde Örümcek-Adam, Joker, Criminal Minds S1 B1 ~60 sn izlendi | WL Keşfet'in başında "Play'de devam et": Criminal Minds "S1 B1 · %2", Joker "%1", Örümcek Adam "%1" | `e2e_06_wl_continue_in_play.png` |
| | Kumanda: karta odak, Tamam | `PlayLink open type=tv tmdb=4057`; Play Criminal Minds Detay'ı, S1 B1 satırı odakta | `e2e_07_wl_dpad_focus.png`, `e2e_08_play_opened_from_wl.png` |
| | Yazılmıyor mu | WL Listem'de yalnızca elle eklenenler + izlendi senkronunun eklediği Joker (Toplam 3); devam et içerikleri listeye/favoriye girmedi | `e2e_09_wl_after_watched.png` |
| İzlendi (mevcut `/items`) | Play'de Joker "İzlendi olarak işaretle" | WL: "Play'den 1 içerik izlendi olarak işaretlendi", Joker listeye izlendi olarak girdi ve "Play'de devam et"ten düştü | `e2e_09_wl_after_watched.png` |

## Play regresyonu (release, Test profili)

| İçerik | 60 sn | Geri |
|---|---|---|
| Örümcek-Adam (557) | oynuyor (`reg_orumcek_60sn.png`) | Detay (`reg_orumcek_geri.png`) |
| Joker (475557) | oynuyor (`reg_joker_60sn.png`) | Detay |
| Criminal Minds S1 B1 | oynuyor (`reg_criminal_60sn.png`) | bölüm listesi, satırda "%2" (`reg_criminal_geri.png`) |
| BBC News HD (Canlı TV) | canlı yayın (`reg_bbc_60sn.png`) | Canlı TV (`reg_bbc_geri.png`) |

Her oynatmada 60 sn sonra `mResumedActivity` = `PlayerActivity`, Geri'den sonra `MainActivity`. Logcat (tampon 16 MB, 11:23'ten itibaren, 11 350 satır): **FATAL 0, VerifyError 0, ANR 0** (`kopru/regresyon-logcat-ozet.txt`).

## Birim testleri

- Play: `testDebugUnitTest` 1882 test, 0 hata (yeni: `WatchedShareProgressFavoritesTest` 9, `WatchListImportRulesTest` 7; mevcut `WatchedShareRulesTest` 25 aynen geçti).
- Watch List: `testDebugUnitTest` 40 test, 0 hata (yeni: `PlayBridgeTest` 16, `WatchListShareRulesTest` 4).

## Doğrulanamayanlar

- Watch List gerçek bir hesapla (Firebase) denenmedi; cihazdaki oturum anonimdi. Bulut yüklenmeden yazmama koruması kodda ve birim testinde (aynı `_isDataLoaded` kapısı), cihazda gerçek hesapta gözlenmedi.
- "Elle çıkarılan favori, Play'de sonradan yeniden favoriye alınırsa eklenir" yolu yalnızca birim testinde.
- Gerçek TV cihazı yok; kumanda LDPlayer'da tuş olaylarıyla.
