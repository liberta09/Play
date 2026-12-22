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
