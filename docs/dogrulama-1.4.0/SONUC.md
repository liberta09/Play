# 1.4.0 doğrulama (dal `ozellik/1.4.0`)

Cihaz: LDPlayer 9 (Android 9 / API 28, 1600×900, dokunmatik, `android.software.picture_in_picture` var), `127.0.0.1:5555`.
Tarih: 2026-12-12. APK: imzalı R8 release `Play-1.4.0.apk`, versionCode 52; `adb install -r` (kaldırma yok). Tüm cihaz testleri bu APK ile.
Son APK SHA-256: `faa8e6189f10db3fd95ec834ccaa93afebefb426991d47c41c586bc4ee8b23e7` (`app/build/outputs/apk/release/Play-1.4.0-SHA256.txt`).
Not: LDPlayer 4K HEVC görüntüyü siyah çiziyor (1.3.4'te de aynı); ses, altyazı ve süre işliyor. Loglarda sunucu adları "(sunucu)" olarak maskelendi.

| # | Madde | Sonuç | Kanıt |
|---|---|---|---|
| 1 | `testDebugUnitTest` | **Geçti**: 1615 test, 0 hata | yeni: `PlaybackEndRulesTest`, `SourceCoordinatorPrematureEndTest`, `PipRulesTest` |
| 1 | `lintDebug` | **Kaldı (bu işten değil)**: 62 hata, hepsi bu dalda dokunulmayan 14 dosyada (UnsafeOptInUsageError, LocalContextGetResourceValueCall, ByteOrderMark, ResourceType…). Bu işin eklediği tek hata (`PictureInPicture.kt` UnsafeOptIn) düzeltildi. | `app/build/reports/lint-results-debug.xml` |
| 2 | R8 release APK + kurulum | Geçti | SHA-256 yukarıda |
| 3 | Hata testi (Örümcek-Adam, 50. dk, Reanime elle) | **Kısmen**: kullanıcıya görünen sonuç beklenen gibi; sahte bitiş dalı cihazda tetiklenemedi (aşağıda) | `03*.png`, `03_logcat_PlayMatch_kaynak_degisimi.txt` |
| 4 | PiP | Geçti | `04*.png`, `04_dumpsys_activities_pip.txt` |
| 5 | Regresyon (60 sn + Geri) | Geçti: FATAL / VerifyError / ANR = 0 | `05*.png`, `05_logcat_*.txt` |

## 3. Kaynak değişimi hatası
- Örümcek-Adam bir kaynakla (4KHDHub 10,8 GB) 50:26'ya sarıldı, Geri ile çıkıldı (`03a`), "devam et"ten açılınca 50:46'dan sürdü (`03b`).
- Kaynak panelinde Reanime (1080p · 1,6 GB) seçildi (`03c`, `03j`). Reanime bugün **hiç açılmadı**: yoklama HTTP hatası verdi, 10 sn
  ilk kare gelmedi; dört denemede de (biri uygulama yeniden başlatıldıktan sonra) "Bu kaynak açılamadı, önceki kaynağa dönüldü"
  bildirimiyle önceki kaynağa aynı saniyeden dönüldü (`03k_reanime_12s.png`, `03e`). Oynatıcı kapanmadı.
- Talimata göre süresi kısa başka kaynak denendi: DesiFlix "4K · 560 MB" de açılmadı, aynı dönüş (`03l`, `03m_kisa_kaynak_12s.png`).
  "Biraz kısa kesim" senaryosu için kesim süreleri ölçüldü: 2:25:02 / 2:25:00 / 145,0 dk; 3 sn'lik ayrım için yeterince kısa kesim yok.
- Sonuç: 54:42'de çıkıldı (`03n`), "devam et"te film duruyor (`03o`), yeniden açınca 54:4x'ten sürdü (`03p`) — izlendi sayılmadı.
- **Sınır:** bu oturumda hiçbir kısa kaynak süresini bildirecek kadar açılmadığı için `sahte bitiş` log satırı ve `STATE_ENDED` dalı
  cihazda gözlenemedi. Bu dal birim testleriyle doğrulandı: 50 dk başlangıç / 23 dk kaynak, sona yakın kısa kesim, normal film sonu,
  elle sona sarma, otomatik jenerik atlamayla bitiş, süre bilinmiyor (`PlaybackEndRulesTest`); elle seçimde önceki kaynağa aynı
  saniyeden dönüş (ilk kare gelmiş olsa da), otomatikte sıradakine geçiş, eşzamanlı süre reddi, eski olayın yok sayılması, aday
  kalmayınca "kaynak bulunamadı" (`SourceCoordinatorPrematureEndTest`).

## 4. Resim içinde resim
- Oynarken `input keyevent 3`: `Stack #26: type=standard mode=pinned`, pencere 494×207 (2.39:1'e kırpılmış oran)
  (`04_dumpsys_activities_pip.txt`, `04a`). PiP penceresinde kontroller yok, altyazı görünüyor ("Ağ. Dur.", `04b`).
- Uzak eylem: menüde "Duraklat" (`04c`); basınca duraklıyor ve ikon Oynat'a dönüyor (`04d`), tekrar basınca oynuyor, ikon Duraklat (`04e`).
- Büyüt: oynatma kesilmeden tam ekran, kontroller görünür, "kaldığın yerden" bildirimi tekrar çıkmadı (`04g`, 56:50).
- Pencereyi kapat: PlayerActivity bitti (yığında yok); kapatmadan önce 57:14 (`04h`), yeniden açınca 57:1x'ten sürdü (`04k`) — konum kaydedildi.
- Anahtar (Ayarlar > Oynatıcı, açıklama satırıyla, `04l`) kapalıyken Ana ekran: `mode=pinned` yok, oynatma 58:06'da durdu, dönüşte
  58:07'de duraklatılmış (`04m`, `04p`, `04n`, `04o`). Testten sonra anahtar yeniden açıldı (`04r`).
- PiP açıkken uygulamadan Joker açıldı: eski PiP kapandı (`mode=pinned` 0, tek PlayerActivity) (`04s`, `04t`).
- İlk denemede kapatılan PiP'ten son uygulamalarda boş bir "Play" görevi kalıyordu (PiP oynatıcıyı ayrı göreve taşıyor); düzeltildi
  (`finishAndRemoveTask`), yeni APK'da tek kayıt (`04u`).
- Canlı yayında PiP: BBC News HD küçük pencerede görüntüyle oynadı, kapatınca `pinned` 0 (`04v`).
- Android 12+ kendiliğinden giriş (`setAutoEnterEnabled`) bu cihazda (Android 9) denenemedi; burada `onUserLeaveHint` yolu çalıştı.

## 5. Regresyon (release, her biri ilk kareden 60 sn, sonra Geri)
| İçerik | Kaynak | Sonuç | Kanıt |
|---|---|---|---|
| Örümcek-Adam | 4KHDHub (ilk kare 6 sn) | 0 FATAL/VerifyError/ANR | `05_orumcek_60s.png`, `05_logcat_orumcek.txt` |
| Joker | Castle (4KHDHub denemeleri elendi) | 0 | `05_joker_60s.png`, `05_logcat_joker.txt` |
| Criminal Minds S1 B15 | Movix VF (ilk kare 19 sn) | 0 | `05_criminal_minds_60s.png`, `05_logcat_criminal_minds.txt` |
| BBC News HD (canlı) | Anthology — Canlı TV | 0 | `05_canli_BBC_News_60s.png`, `05_logcat_bbc.txt` |

`05_logcat_joker.txt` içindeki 17:34:29 "app died" satırı son APK'nın `adb install -r` ile kurulmasından (süreç sonlandırıldı).

## Bilinen sınırlar
- Sahte bitiş kuralı başlangıcı sonun son 3 sn'inde olan yüklemeyi sahte sayar: film bitmeden 3 sn içinde kaynak değiştirilirse çalışan
  kaynak da bu kurala takılabilir (kayıt yazılmaz, oynatıcı kapanmaz; sıradaki kaynağa geçilir ya da "kaynak bulunamadı").
- İndirilmiş kopyada sahte bitişte başka kaynak olmadığından oynatıcı eskisi gibi kapanır, ama kayıt yazılmaz.

## Ek doğrulama (2. tur, 2026-12-12)
Release APK `Play-1.4.0.apk`, SHA-256 `6637aecd3b8d9e482ea5cc9db3c7d6c93ac13d9e7ca07445ac3eff59d90b686a`, `adb install -r` (kaldırma yok).
İŞ 4 debug APK ile yapıldı, sonra release geri kuruldu. Birim testleri: 1617 test, 0 hata (2 atlanan).
Not: bir kurulum denemesi `adb install` zaman aşımında "Success" vermeden bitti (cihazda eski debug APK kaldı); her kurulumdan sonra
`dumpsys package` ile DEBUGGABLE bayrağı kontrol edildi, release testleri bayraksız (release) pakette yapıldı.

| İş | Sonuç | Kanıt |
|---|---|---|
| 1. "Neler yeni" metni (4 madde) | Geçti: Türkçe pencerede taşma yok | `ek-1_neler_yeni_tr.png` |
| 2. PiP'te ekran kapanınca duraklat | Geçti | `ek-2*.png`, `ek-2_logcat_ekran_kapandi.txt` |
| 3. PiP → büyüt → Geri | Geçti: uygulamanın ana sayfasına dönüldü, son uygulamalarda tek "Play" | `ek-3a/3b/3c` |
| 4. Sahte bitiş (debug, başlangıç 200 dk) | Geçti (3. turda): "kaynak bulunamadı", oynatıcı açık, kayıt değişmedi | `ek-4*.png`, `ek-4_logcat_sahte_bitis.txt`, `ek-4_db_once/sonra.txt` |
| 5a. Joker gerçek bitiş | Geçti | `ek-5a*` |
| 5b. Criminal Minds gerçek bitiş | Geçti | `ek-5b*` |
| 5c. Örümcek-Adam elle kaynak (20+ dk) | Geçti (Dragon ile) | `ek-5c*` |
| Regresyon (60 sn + Geri) | Geçti: FATAL / VerifyError / ANR = 0 | `ek-reg_*` |

### İŞ 2 — PiP'te ekran kapanınca
Örümcek-Adam PiP'te oynarken `input keyevent 26` (ekran kapandı, `mWakefulness=Asleep`): `PlayPip: ekran kapandı: PiP'te duraklatıldı`
iki kez (ACTION_SCREEN_OFF alıcısı + ekran kapalıyken onStop; ikincisi zararsız). Ekran açıldıktan 10 sn sonra pencere hâlâ açık
(`mode=pinned`) ve menü "Oynat" gösteriyor: kendiliğinden oynamadı. Kural `PipRules.pauseOnScreenOff` (birim testli).

### İŞ 3 — PiP'ten dönüş
PiP → menüden büyüt → Geri: `mResumedActivity` = Play `MainActivity` (oynatıcıyı açan ana sayfa), launcher değil (`ek-3b`).
Son uygulamalarda tek "Play" kaydı (`ek-3c`). Düzeltme: PiP'e girmiş ve kendi görevinin kökü olan oynatıcı Geri ile kapanırken
uygulamanın ana görevi öne getirilir, kendi görevi kaldırılır; pencere X ile kapatılınca ya da yeni oynatıcı onu kapatınca öne getirilmez;
bu görevden başka etkinlik (sonraki bölüm) açılıyorsa görev kaldırılmaz.

### İŞ 4 — Sahte bitiş (debug `play_test_start_ms`)
Ekstra yalnızca `BuildConfig.DEBUG` içinde okunur (`PlayerActivity.onCreate`; `MainActivity` yalnızca debug bloğunda iletir).
Komut: `am start -n com.kaan.play/.MainActivity --ei play_tmdb_id 969681 --es play_type movie --es play_title 'Spider-Man: Brand New Day' --el play_test_start_ms 12000000`.
- **1. tur:** her kaynak 200 dk'dan denendi; Jinbe/4KHDHub `sahte bitiş … yol=onDuration` ile reddedildi. Bu turda bir **açık bulundu**: MoviesDrive'ın
  sarılamayan (yalnız sesli, süresi bilinmeyen) bir akışı istenen konumu yok sayıp 0'dan oynadı, ağ hatasındaki kurtarma bu küçük konumu
  "kaldığı yer" saydı ve sonraki kaynak (Dragon) oradan oynayıp "devam et" kaydını 59:31 → 9:22 yaptı. Düzeltme (6b7d47f): kullanıcı
  bu yüklemede sarmadıysa başlangıcın 5 sn'den fazla gerisindeki konum kaydedilmez ve kaldığı yer sayılmaz (`PlaybackEndRules.startIgnored`,
  birim testli). Bozulan kayıt testten sonra debug `run-as` ile eski değerine (59:31, Türkçe başlık) geri yüklendi.
- **2. tur:** kayıt yine değişti (14:02); o turdan önceki `adb install` "Success" vermeden zaman aşımına girmişti, yani tur düzeltmesiz
  eski debug APK ile koştu. Kayıt yeniden geri yüklendi.
- **3. tur (düzeltmeli, kurulum "Success"):** 27 deneme, 12 `sahte bitiş … yol=onDuration`, 2 `STATE_ENDED sahte … kayıt yok, kapanış yok`
  (eski öğenin bitişi; kaynak reddi zaten onDuration'dan gelmişti, koordinatör adres uyuşmadığı için tekrar reddetmedi), diğerleri
  normal açılmama hatasıyla sıradakine geçti; sonunda "Hiçbir kaynak açılamadı." + "Başka kaynak seç" (`ek-4b_kaynak_bulunamadi.png`).
  Oynatıcı kendiliğinden kapanmadı (`mResumedActivity` PlayerActivity). `watch_history` satırı birebir aynı (`ek-4_db_once.txt` = `ek-4_db_sonra.txt`).
  FATAL 0. Bu turda sarılamayan akış zinciri tekrar oluşmadı; düzeltme cihazda yalnızca "kayıt değişmedi" sonucuyla doğrulandı, ayrıca birim testli.

### İŞ 5 — Gerçek bitiş bozulmadı (release)
- **5a Joker** (Jinbe, 121,8 dk): son ~20 sn'ye sarıldı, jenerik sonuna kadar oynadı; ~57 sn sonra oynatıcı kapandı, Joker "devam et"ten
  çıktı (`ek-5a_once_devam_et.png` → `ek-5a_joker_bitti_ana_sayfa.png`). Logda "sahte bitiş" / "STATE_ENDED sahte" yok.
- **5b Criminal Minds S1 B15** (DiziBOX TV): sona sarıldı, "Sonraki bölüm: S1 B16 · 1 sn" kartı çıktı (`ek-5b_cm_kart_2.png`), bitişte
  S1 B16 açıldı (`ek-5b_cm_sonraki_bolum.png`); Bölümler panelinde 15. bölüm ✓ (izlendi) (`ek-5b_cm_bolumler_paneli.png`).
- **5c Örümcek-Adam:** Movix VF ile 24:17'de oynarken (`ek-5c_20dk_once.png`) Kaynak panelinden Dragon seçildi: `kaynak başlatılıyor: Dragon
  başlangıç=26.4 dk` → ilk kare → `süre kontrolü … -> Ok`, oynatma 26:41'de sürüyor (`ek-5c_secim_sonrasi_20sn.png`); sahte bitiş sanılmadı.
  Bundan önce MoviesDrive kayıtları (bugün desteklenmeyen biçim, 3003) ve 4KHDHub 21,7 GB (10 sn ilk kare yok) denendi; hepsinde önceki
  kaynağa aynı saniyeden dönüldü (`ek-5c_logcat_elle_kaynak.txt`).

### Regresyon (release, ilk kareden 60 sn, Geri)
| İçerik | Kaynak | Sonuç | Kanıt |
|---|---|---|---|
| Örümcek-Adam | Movix VF | 0 FATAL/VerifyError/ANR | `ek-reg_orumcek_60s.png`, `ek-reg_logcat_orumcek.txt` |
| Joker (Ara'dan) | Castle | 0 | `ek-reg_joker_60s.png`, `ek-reg_logcat_joker.txt` |
| Criminal Minds S1 B16 | DiziBOX TV | 0 | `ek-reg_criminal_minds_60s.png`, `ek-reg_logcat_criminal_minds.txt` |
| BBC News HD (canlı) | Anthology — Canlı TV | 0 | `ek-reg_canli_BBC_News_60s.png`, `ek-reg_logcat_bbc.txt` |

### Bu turda görülen, kapsam dışı bırakılan
- `PlayMatch: oynatirken kurtarma karari: …` satırı (1.4.0 öncesinden) `PlayableStream` nesnesini olduğu gibi yazdığı için **tam akış
  adresini** loga düşürüyor; CLAUDE.md'deki "adres loglanmaz" kuralına aykırı. Bu işin kapsamında değildi, değiştirilmedi; kanıt loglarında maskelendi.
- Örümcek-Adam'ın bugünkü MoviesDrive kayıtlarının çoğu "application/x-zip" türünde ve oynatılamıyor (3003); otomatik akış bunları atlıyor.

## Play Özeti (1.4.0, 3. adım; 2026-12-12)
Release APK `Play-1.4.0.apk` (imzalı, R8), SHA-256 `dc386c5268c70756b3adddad84d68cf405757d3d6ad1b22c9eb32428771b26e4`, `adb install -r` → "Success" (kaldırma yok);
`dumpsys package`: versionName 1.4.0, versionCode 52, pkgFlags'ta DEBUGGABLE yok (`ozet-00_kurulum_paket.txt`). Tüm cihaz testleri bu APK ile
(LDPlayer, Android 9, 1600×900). Birim testleri: 1627 test, 0 hata, 2 atlanan; `PlaySummaryRulesTest` 10/10 (`ozet-testler.txt`).

| # | Madde | Sonuç | Kanıt |
|---|---|---|---|
| 1 | `./gradlew testDebugUnitTest` | Geçti | `ozet-testler.txt` |
| 2 | R8 release APK + `adb install -r` "Success", paket release | Geçti | `ozet-00_kurulum_paket.txt` |
| 3a | Profil → Play Özeti (Türkçe) | Geçti | `ozet-01`, `ozet-03`, `ozet-05`, `ozet-06` |
| 3b | İngilizce | Geçti | `ozet-15`, `ozet-16`, `ozet-17` |
| 3c | Büyük yazı (font_scale 2.0) Türkçe, taşma yok | Geçti | `ozet-11` … `ozet-14` |
| 3d | D-pad: giriş satırı → Tamam → bölüm bölüm Aşağı → Paylaş → Yukarı → Geri profil ekranına döner | Geçti | `ozet-02`, `ozet-03`, `ozet-04`, `ozet-05`, `ozet-06`, `ozet-09`, `ozet-10` |
| 3e | Paylaş → sistem paylaşım ekranı; 1080×1920 PNG `cacheDir/summary` altında; `adb pull` | Geçti | `ozet-07`, `ozet-18`, `ozet-08_kart_tr.png`, `ozet-19_kart_en.png`, `ozet-08_kart_dosyasi_cache.txt` |
| 3f | Ekrandaki sayılar = SQLite'tan elle hesaplanan | Geçti | `ozet-sql_sorgu.sql`, `ozet-sql_sonuc.txt` |
| 3g | Afiş yüklenemezse kart afişsiz üretilir, çökmez | Geçti (FATAL 0) | `ozet-21`, `ozet-21b`, `ozet-22`, `ozet-23_kart_afissiz.png` |
| 4 | Geçmişi olmayan profil → "Bu yıl için özet henüz yok" | Geçti | `ozet-20_bos_profil_henuz_yok.png` |
| 5 | Regresyon (release, 60 sn + Geri) | Geçti: FATAL / VerifyError / ANR = 0 | `ozet-reg_*` |

### Sayı karşılaştırması (Varsayılan profil, 2026; ekran ↔ SQLite)
Sorgu cihazda `sqlite3 play.db` ile (`ozet-sql_sorgu.sql`): `watch_history`, `userId='legacy-user'`, `profileId='default'`,
`strftime('%Y', lastWatchedAt/1000, 'unixepoch', 'localtime')='2026'` (cihaz saat dilimi Europe/Istanbul), canlı satır yok sayılır;
izleme = izlendiyse (%90 üstü) `durationMs`, değilse `positionMs`.

| Kalem | SQLite | Ekran / kart |
|---|---|---|
| Toplam izleme | 40 668 843 ms = 11,3 saat → 11 | 11 saat |
| Bitirilen film | 1 (Odyssey) | 1 |
| Dizi / bölüm | 3 / 19 | 3 / 19 |
| En çok bölümü izlenen dizi | Criminal Minds, 14 | Criminal Minds · 14 bölüm |
| En çok vakit (ilk 3) | Criminal Minds 6,83 sa · Odyssey 2,88 sa · VisionQuest 0,81 sa | aynı sıra |
| En çok ay | Kasım 5,68 sa (Aralık 5,61 sa) | Kasım |

### Boş durum ve afişsiz kart
Geçici profil ("O"; adb ile ad alanına yalnızca ilk harf girilebildi) açıldı: `watch_history`'de satırı yok → "Bu yıl için özet henüz yok"
(`ozet-20`). Ardından afişsiz kart yolu için bu profile, var olmayan TMDB afiş yollu iki deneme satırı (`tmdbId` 990000001/2) SQL ile eklendi;
ekranda yer tutucular, kart afiş kutuları boş çizildi, FATAL 0 (`ozet-21`…`ozet-23`). Sonra deneme satırları silindi (kalan 0), profil
Profilleri Yönet → Profili Sil ile kaldırıldı, Varsayılan profil yeniden seçildi (DataStore `sync_local_profile_id` = default).

### Regresyon (release; "İzlemeye devam et" kartından, kaldığı yerden; ilk kareden 60 sn, Geri)
Geçmişi bozmamak için `play_tmdb_id` (0'dan başlatır) yerine devam et kartları kullanıldı.

| İçerik | Kaynak | Sonuç | Kanıt |
|---|---|---|---|
| Örümcek-Adam (31,4 dk'dan) | 4KHDHub (ilki 3003 ile elendi) | 0 FATAL/VerifyError/ANR; "takılma sayı=0 oynama=1 dk" | `ozet-reg_orumcek_60s.png`, `ozet-reg_logcat_orumcek.txt` |
| Joker (1,0 dk'dan) | Castle | 0 | `ozet-reg_joker_60s.png`, `ozet-reg_logcat_joker.txt` |
| Criminal Minds S1 B16 (1,8 dk'dan) | DiziBOX TV | 0 | `ozet-reg_criminal_minds_60s.png`, `ozet-reg_logcat_criminal_minds.txt` |
| BBC News HD (canlı) | Anthology — Canlı TV | 0; "takılma sayı=0 oynama=2 dk" | `ozet-reg_canli_BBC_News_60s.png`, `ozet-reg_logcat_canli_BBC_News.txt` |

Notlar: Örümcek-Adam'ın görüntüsü siyah çıktı: bu kaynak donanım HEVC çözücüsüyle oynuyor ve LDPlayer'da `screencap` o yüzeyi yakalamıyor;
oynatmanın sürdüğü logdan (`ilk kare`, 60 sn sonra `mResumedActivity` PlayerActivity, takılma 0) görülüyor. Sonraki denemelerde 60. sn'de
ekrana dokunulup kontroller de görüntüye alındı. BBC'de logcat dokunuştan sonra temizlendiği için "ilk kare" satırı kayıtta yok. Loglarda adresler
`<adres>` olarak maskelendi.

### Doğrulama sırasında bulunan ve düzeltilenler
- Planlanan giriş `ProfileScreen` ("Profil Yönetimi") hiçbir yerden açılmıyor (ölü ekran); kullanıcının "Profil" dediği ekran üst menüdeki avatarla
  açılan profil seçici (`ProfileChooserScreen`). Giriş satırı oraya kondu; Geri özetten profil ekranına döner.
- D-pad ile Paylaş odaklanınca (1,1 büyüme) alt kenarda kırpılıyordu; odaklanan bölüm artık üstünde/altında pay bırakılarak görünür yapılıyor (`ozet-06`).

### Bilinen sınırlar
- İzleme süresi yaklaşıktır: `watch_history` içerik (film/bölüm) başına tek satır tutar; tekrar izleme ve tür bilgisi yoktur, özet bunları göstermez.
- "En çok izlediğin ay" her satırın son izlenme tarihine göre hesaplanır (bir dizinin eski bölümleri o bölümün son izlendiği aya yazılır).
- Paylaş düğmesi TV'de (leanback ya da dokunmatiksiz) ve paylaşım hedefi yoksa gizlidir; TV'de cihazda denenmedi.

## Düzeltmeler (1.4.0; 2026-12-12)
Release APK `Play-1.4.0.apk` (imzalı, R8), SHA-256 `14392cca69a349f3d8b6c182307947dd463a5906ed90c06b36714b1a33cbbf6a`, `adb install -r` → "Success"
(kaldırma yok); `dumpsys package`: versionName 1.4.0, versionCode 52, pkgFlags'ta DEBUGGABLE yok (`duzeltme-00_kurulum_paket.txt`).
Cihaz: LDPlayer (Android 9, 1600×900). Birim testleri: 1633 test, 0 hata, 2 atlanan (`duzeltme-testler.txt`).

- **A — Play Özeti gizlilik açığı:** satır açılıştaki profil kapısında da görünüyordu (profil seçilmeden son etkin profilin geçmişi, PIN atlanarak).
  Artık yalnızca uygulama içinden açılan profil ekranında ve etkin profil varken görünür (`showSummaryEntry`, `ProfileGateOrigin`); satır ve
  özet ekranı başlığı "Varsayılan · 2026 Play Özeti" biçiminde profil adını içerir; paylaşım kartı değişmedi (profil adı yok).
- **B — Adres sızdıran log:** `PlayMatch: oynatirken kurtarma karari` satırı karar nesnesini (tam akış adresiyle) yazıyordu; artık
  `MidPlaybackRecoveryRules.logSummary`: karar türü + eklenti adı + `StreamLog.hostOf` (birim testli).

| # | Madde | Sonuç | Kanıt |
|---|---|---|---|
| 1 | `./gradlew testDebugUnitTest` | Geçti (1633/0 hata) | `duzeltme-testler.txt` |
| 2 | R8 release APK + `adb install -r` "Success", paket release | Geçti | `duzeltme-00_kurulum_paket.txt` |
| 3a | "Son profili hatırla" kapalı → açılış kapısında Özet satırı YOK | Geçti | `duzeltme-01`, `duzeltme-02_acilis_kapisi_ozet_yok.png` |
| 3b | Profil seç → avatar → satır VAR, profil adıyla | Geçti | `duzeltme-03_avatar_profil_ekrani_ozet_var.png` |
| 3c | Özet ekranı başlığı profil adıyla | Geçti | `duzeltme-04_ozet_ekrani_profil_adiyla.png` |
| 3d | Büyük yazı (font_scale 2.0), Türkçe: açılış kapısında satır yok; avatar ekranı ve özet başlığı taşmıyor | Geçti | `duzeltme-05`, `duzeltme-06`, `duzeltme-07` |
| 3e | Ayar eski hâline döndü ("Uygulama açılışında son profil otomatik seçilir"), yazı ölçeği 1.0 | Geçti | `duzeltme-08_ayar_eski_haline_dondu.png` |
| 4 | Oynarken kurtarma kararı: yeni satırda adres yok, yalnızca ana makine | Geçti | `duzeltme-10_logcat_orumcek_kurtarma.txt` |
| 5 | Regresyon (release, "Devam et"ten, 60 sn + Geri): FATAL / VerifyError / ANR = 0 | Geçti | `duzeltme-reg_*`, `duzeltme-10_*`, `duzeltme-09`/`duzeltme-12` |

### B'nin cihazda tetiklenmesi
Ağı tümden kesmek oynatıcıyı "internet bekleniyor" moduna sokar (kurtarma kararı verilmez). Bu yüzden Örümcek-Adam (4KHDHub, 32,5 dk'dan)
oynarken cihaz çevrimiçi kalarak yalnızca Play'in uid'sinin TCP trafiği `iptables … --uid-owner 10211 -j REJECT --reject-with tcp-reset` ile
49 sn reddedildi (cihazda 120 sn'lik kendini kaldıran yedekle; satır düşünce kural hemen silindi). Tampon bitince 2001 hatası →
`oynatirken kurtarma karari: RetrySame eklenti=4KHDHub host=dlhubcloud.….workers.dev (gecis=0)`; ham logda tam adresli kurtarma satırı 0.
Aynı kaynağın yeniden denemesi 10 sn'de ilk kare vermedi, otomatik akış Movix VF'ye aynı saniyeden (33,2 dk) geçti; oynatma sürdü.
(Örümcek-Adam'ın bundan sonraki açılışında kaynak hafızası Movix VF'yi öne alabilir; testin yan etkisi.)

### Regresyon
| İçerik | Kaynak | Sonuç | Kanıt |
|---|---|---|---|
| Örümcek-Adam (32,5 dk'dan) | 4KHDHub → (test) Movix VF | 0 FATAL/VerifyError/ANR | `duzeltme-10_logcat_orumcek_kurtarma.txt`, `duzeltme-11` |
| Joker (2,1 dk'dan) | Castle (öncekiler açılmadı, otomatik geçildi) | 0; takılma 0 | `duzeltme-reg_joker_60s.png`, `duzeltme-reg_logcat_joker.txt` |
| Criminal Minds S1 B16 (2,8 dk'dan) | DiziBOX TV | 0; takılma 0 | `duzeltme-reg_criminal_minds_60s.png`, `duzeltme-reg_logcat_criminal_minds.txt` |
| BBC News HD (canlı) | Anthology — Canlı TV | 0; takılma 0 | `duzeltme-reg_canli_BBC_News_60s.png`, `duzeltme-reg_logcat_canli_BBC_News.txt` |

"Devam et" kalan süreleri önce/sonra: Criminal Minds 42→41, Joker 120→119, Örümcek-Adam 113→112 dk (yalnızca izlenen kadar; `duzeltme-09`, `duzeltme-12`).

### Görülen, düzeltilmeyen (aynı türde olası adres sızıntıları; yalnızca rapor)
- `data/cloudstream/CsStreamProvider.kt:61` — `request.dataUrl` (canlı kanal adresi) `Log.w` ile yazılıyor.
- `data/cloudstream/cloudflare/CloudflareSolver.kt:241` — `url=$finishedUrl` tam sayfa adresi.
- `com/lagradost/cloudstream3/network/CloudflareKiller.kt:66` — `request.url` tam adres.
- `data/cloudstream/extractors/JapierdoleExtractor.kt:46` — `embedUrl` tam adres.
- `data/diag/PlayDiagRunner.kt:156,160` — depo adresi (teşhis aracı).

## Altyazı otomatik senkronu (1.4.0, 5. adım; 2026-12-12/13)
Kullanıcı kararı 2026-12-12: otomatik altyazı senkronu yapılır, yalnızca kullanıcı "Otomatik eşitle"ye basınca. Kurallar CLAUDE.md Faz 4 / A "Otomatik eşitleme". Cihaz: LDPlayer (Android 9), imzalı R8 release APK.

**APK:** `Play-1.4.0.apk` 68.068.076 bayt, SHA-256 `786bcb84efdb1f4463fe56b12920549340ab9d87436241b5b49da0fd03f15585`. Özellik öncesi (597bc31) 68.053.012 bayt → **+15.064 bayt**. `adb install -r` → Success; cihazdaki `base.apk` özeti aynı; versionName 1.4.0, versionCode 52, DEBUGGABLE yok (`senkron-00_kurulum_paket.txt`). DB `user_version` 9, `subtitle_offset.rate REAL DEFAULT 1.0`, mevcut 37 izleme kaydı korundu.

| # | Test | Sonuç | Kanıt |
|---|------|-------|-------|
| 1 | `./gradlew testDebugUnitTest` | Geçti: 1661 test, 0 hata, 2 atlanan (SubtitleAutoSyncTest 17, SubtitleAutoSyncControllerTest 8, v9 göç testi) | `senkron-10_birim_testleri.txt` |
| 2 | Release APK + `install -r` | Geçti | yukarıda, `senkron-00_kurulum_paket.txt` |
| 3a | Joker, harici TR "iT WEB", elle +4,0 → Otomatik eşitle | Uygulandı: **ofset +0,79 sn, hız 1** (skor 0,253, z 5,1, oran 1,88; 2 dk). ±0,3 hedefinin dışında, bkz. not 1 | `senkron-04…06`, `senkron-04_09_joker_itweb_log.txt` |
| 3b | Aynısı elle −6,0 | 1. deneme en iyi kayma yine **+0,77 sn**, ama oran 1,23 < 1,4 → **uygulanmadı** (−6,0 kaldı); 2. deneme zayıf pencere (skor 0,138) → uygulanmadı | `senkron-08…09b`, aynı log |
| 3c | Joker, TR "MEGOGO WEB" (önceki APK), elle +4,0 | Uygulandı: **ofset +2,04 sn, hız 25/24** (skor 0,475, z 5,2, oran 1,90). Doğru: bkz. not 2 | `senkron-03_*` |
| 3d | Gömülü altyazı referansı | Joker'de 1, CM'de 2 gömülü parça var; log "ekranda gösterilmeden okunamadığı için kullanılmadı", referans = konuşma | loglar |
| 4a | "Geri al" | Geçti: +0,79 → +4,0 (log "geri alındı ofset=4000"; MEGOGO'da da 4000'e döndü) | `senkron-07_joker_geri_al_arti4.png` |
| 4b | Kapatıp açınca kalıcı | Geçti: CM'de uygulanan −1,9 sn yeniden açılışta panelde −1,9, DB `-1850 / 1.0` | `senkron-12_*` |
| 5 | Criminal Minds S1 B16, TR (AltyazıDB 1), elle +4,0 | Uygulandı, **erken bitti (50 sn)**: **ofset −1,85 sn, hız 1** (skor 0,448, z 5,5, oran 1,76) | `senkron-11_*` |
| 6 | Güvensiz: −50 sn, eşitleme 12 sn sonra İptal | Geçti: −50,0 sn ve hız 1 kaldı, log "iptal edildi" | `senkron-13…15`, `senkron-13_15_guvensiz_iptal_log.txt` |
| 7 | İŞ 1 / İŞ 2 | Geçti (aşağıda) | `senkron-is1_*`, `senkron-is2_adres_sizintisi_grep.txt` |
| 8 | Regresyon, "Devam et"ten, 60 sn + Geri: Örümcek-Adam, Joker, Joker + gece modu, BBC News HD, Criminal Minds | Geçti: hepsi oynadı; gece modunda ses çalıştı, AudioSink/ExoPlayer hatası yok; **FATAL 0, VerifyError 0, ANR 0** | `senkron-16…22` |

**Not 1 (Joker iT WEB, ≈0 beklentisi):** iki bağımsız 2 dk'lık pencere aynı kaymayı buldu (+0,79 / +0,77 sn, 0,02 sn fark). Bu yüzden bu altyazının Castle kaynağına göre gerçek eşlemesi büyük olasılıkla ≈+0,8 sn, 0 değil. Emülatörde sesle elle doğrulanamadı; ±0,3 sn ölçütü bu yüzden "karşılanmadı" yazıldı. Hatalı kayma uygulanmadı: güven eşiği tutmayan deneme hiçbir şeyi değiştirmedi.
**Not 2 (MEGOGO = 25 kare/sn altyazı):** seçilen altyazının (1206 satır) son satırı 1:50:54; ×25/24 = 1:55:28, bu da diğer Türkçe altyazının son satırıyla (1:55:10) uyuşuyor. Yani hız düzeltmesi gerçek veride doğru seçildi. (Yalnızca zaman damgaları okundu, metin okunmadı.) Bu durum `SubtitleAutoSyncTest` "filmin başlarında 25 - 24 oranı…" testi olarak eklendi; log artık 1 hızının en iyisini de yazar (`hız1_ofset`, `hız1_skor`).

**Referans 1 (gömülü metin altyazı) kullanılmadı:** Media3 gömülü satırları yalnızca `PlayerView`'in kendi `onCues`'ı ile ekrana çizerken verir; gizli okumak için ikinci bir metin çıkışı gerekir, bu da oynatıcıya ek mantık demek. `cueReference` hesabı hazır ve testli; bağlantı sonraya bırakıldı.

**İŞ 1:** Örümcek-Adam'ın film başına öğrenilmiş kaynağı (`source_memory`, `Movie:969681`) **Dragon** idi, Movix VF değil. Yalnızca bu kayıt silindi, diğer 13 DataStore girdisi bayt bayt aynı. Önce: DesiFlix → Reanime → Dragon. Sonra: DesiFlix → Reanime → MoviesDrive; ilk denenen Movix VF değil. Movix VF yalnızca genel `source_health_state`'te (film başına değil), dokunulmadı.
**İŞ 2:** commit 212a357, 6 satır (5 dosya) yalnızca ana makine yazar; satırların başka anlamı değişmedi.
**Konumlar:** testlerden sonra Joker 186217, Örümcek-Adam 2030831, CM S1 B16 240049 ms'ye geri yüklendi; test ofsetleri silindi, gece modu kapalı (`senkron-23_*`).
**Arayüz düzeltmesi (cihazda görüldü):** dinleme başlayınca odak −0,5'e kaçıyordu; artık durum değişince bölüm düğmesine (İptal / Geri al / Otomatik eşitle) gider.

## Yayın adayı (2026-12-13)

**APK:** `release/Play-1.4.0.apk` (`.\gradlew assembleRelease`, R8, `build.gradle.kts` görevi; `release/` git'e girmez). 68 068 076 bayt. SHA-256 `206f94a13f494be11260df62d50fc5ae89e93901067cc5dba8d89c6bfed10313`; `Play-1.4.0-SHA256.txt` ile `sha256sum -c` → OK. `aapt2 dump badging`: `com.kaan.play`, versionCode 52, versionName 1.4.0; manifestte `debuggable` yok. `apksigner verify`: v2 imzalı, sertifika `CN=Play, O=Play, C=TR` (yayın anahtarı). Kod 2f1586b'den beri değişmedi (yalnızca CHANGELOG + bu belge).

**Kurulum:** LDPlayer'a `adb install -r` (kaldırma yok, veri korundu). "Neler yeni" penceresini göstermek için yalnızca DataStore `last_whats_new_version` değeri aynı uzunlukta `1.4.0` → `1.3.4` yapıldı (başka bayt değişmedi); "Anladım" sonrası değer yeniden `1.4.0`.

| # | Test | Sonuç | Kanıt |
|---|---|---|---|
| 1 | "Neler yeni" 6 madde (Sürüm 1.4.0) | Geçti: 6 madde, taşma yok | `yayin-01_neler_yeni.png` |
| 2 | Örümcek-Adam, "Devam et"ten, 60 sn + Geri | Geçti: 34:48'den devam (önce "112 dk kaldı"), Türkçe altyazılı oynadı; sonra "109 dk kaldı", DB 2197 sn | `yayin-03a/03b/03c_*`, `yayin-03_watch_history.txt` |
| 3 | Joker, "Devam et"ten, 60 sn + Geri | Geçti: 3:19 / 2:01:49'da oynuyordu; DB 200 sn (kart yukarı yuvarlayarak yine "119 dk kaldı") | `yayin-03e_joker_60s.png`, `yayin-03_watch_history.txt` |
| 4 | Criminal Minds S1 B16, "Devam et"ten, 60 sn + Geri | Geçti: 4:51 / 44:53, Bölümler/Sonraki bölüm düğmeleri var; DB 292 sn | `yayin-03g_criminal_60s.png`, `yayin-03h_devam_et_sonra.png` |
| 5 | Canlı: BBC News HD, 60 sn + Geri | Geçti: yayın 60. sn'de akıyor, Geri ana ekrana döndü | `yayin-03j_bbc_60s.png` |
| 6 | Parçalar: Gece modu + Uyku zamanlayıcısı | Geçti: Ses altında Gece modu anahtarı, Hız altında Uyku zamanlayıcısı (Kapalı/15/30…); İptal ile çıkıldı | `yayin-04_parcalar_gece_uyku.png` |
| 7 | Altyazı > Senkron: "Otomatik eşitle" | Geçti: düğme var; Tamam ile çıkıldı (değer 0,0 sn, değişmedi) | `yayin-05_altyazi_senkron_otomatik_esitle.png` |
| 8 | PiP gir/çık | Geçti: oynarken Ana ekran → `mode=pinned`; pencereye dokunup büyütünce kesintisiz tam ekran (36:28); Geri sonrası son uygulamalarda yalnızca Play + başlatıcı (boş oynatıcı görevi yok) | `yayin-06a/06c_*`, `yayin-06_dumpsys_pip.txt`, `yayin-06_recents_pip_sonrasi.txt` |
| 9 | Avatar → Play Özeti | Geçti: "Varsayılan · 2026 Play Özeti" satırı, özet açıldı (11 saat, 1 film / 3 dizi / 19 bölüm) | `yayin-07b_play_ozeti.png` |
| 10 | logcat (tüm oturum 09:42:53–09:51:41): FATAL / VerifyError / ANR | Geçti: 0 / 0 / 0 | `yayin-logcat_ozet.txt` |
| 11 | logcat: tam akış adresi yok | **Kaldı (önceden var olan):** `PlayPluginNet`, `PlayMatch`, `PlayCs`, `PlayAddon`, `PlayProbe`, `PlaybackController` satırlarında adres 0. Ama `PlayPlugin` "‹eklenti›: akış ‹parmak izi›" satırı (`PluginStreamProvider.kt:156`, `Log.d`, release'te ayıklanmıyor) `StreamLog.fingerprint` ile yazılıyor; bu yalnızca 12 karakterden uzun yol parçalarını ve sorgu değerlerini maskeliyor. 76 benzersiz satırın **10'unda** yol kısa ve sorgusuz olduğu için akış adresi **tam** düşüyor (ör. Movix VF / Purstream `…/master.m3u8`). Satır 95d2bbc'den (2026-10-22) beri var, v1.3.3'te de aynı. Eklentilerin kendi `console.log` çıktısında (192 adresli satır) imzalı/medya akış adresi 0, TMDB anahtarı `api_key=***`. Bu turda kod değişmediği için düzeltilmedi | `yayin-logcat_ozet.txt` |

**Konumlar:** üç içerik 60'ar sn oynatıldığı için kayıtlı konumlar doğal olarak ilerledi (bozulma yok, sahte bitiş yok); geri yüklenmedi.
**Ham logcat repoda yok:** eklenti console satırları üçüncü taraf site adresleri içerdiği için yalnızca maskeli özet eklendi.

## Yayın (2026-12-13)

**Birleştirme:** PR #9 GitHub arayüzünden birleştirme commit'iyle birleştirildi: `dcb32fb02daac6cc28641f552d315c60c28f47f9` (ebeveynler `0387731` + `9172f74`), dal `ozellik/1.4.0` silinmedi. `git diff 9172f74 dcb32fb` boş (0 bayt); iki ağaç da `af62386c000e16dd11791b386b75ac0fa0fad9fd`.
**Etiket:** `v1.4.0` (açıklamalı, nesne `aea0472…`, `dcb32fb`'yi gösterir). Push sırasında GitHub "Bypassed rule violations … creations being restricted" uyarısı verdi: depoda etiket oluşturmayı kısıtlayan bir kural var ve sahibin atlama yetkisi kendiliğinden kullanıldı (atlama seçeneği verilmedi). Önceki sürüm etiketleri de aynı kuraldan geçmiş olmalı; kural gözden geçirilebilir.
**Release:** https://github.com/liberta09/Play/releases/tag/v1.4.0 ("Play 1.4.0", taslak ve ön sürüm değil, notlar CHANGELOG [1.4.0] TR + EN). Varlıklar `Play-1.4.0.apk` (68 068 076 bayt) ve `Play-1.4.0-SHA256.txt`; APK 9172f74'ten önceki turda üretilen dosyadır, yeniden derlenmedi.

| # | Denetim | Sonuç | Kanıt |
|---|---|---|---|
| 1 | Release adresinden yeniden indirilen APK'nın SHA-256'sı | Geçti: `206f94a13f494be11260df62d50fc5ae89e93901067cc5dba8d89c6bfed10313`, `sha256sum -c Play-1.4.0-SHA256.txt` → OK | — |
| 2 | `api.github.com/repos/liberta09/Play/releases/latest` | Geçti: `tag_name` `v1.4.0`, `draft` false, `prerelease` false | — |

### Güncelleme yolu: 1.3.3 → 1.4.0 (gerçek kullanıcı gibi)

**Cihaz:** veri kaybı riskine karşı asıl LDPlayer (index 0) ve eski klonlara (PlayNeon, PlayNeon-130) dokunulmadı; bu test için **yeni, boş bir LDPlayer örneği** açıldı (`PlayUpdate140`, index 3, `emulator-5560`, Android 9, root açık, ADB hata ayıklama yapılandırmadan açıldı). Root yedeği gerekmedi.
**1.3.3:** GitHub v1.3.3 release'inden `Play-1.3.3.apk` indirildi; SHA-256 `6340ae088048700ce2bd6b14c7be43881a042baa0659ae72a57b28f3038c1973`, `Play-1.3.3-SHA256.txt` ile eşleşti; `adb install` ile kuruldu (versionCode 50).
**1.3.3'te veri:** arayüzden bir profil (ad "G": profil adı alanı ilk harften sonra odağı kaybetti, bilinen otomasyon tuzağı; profil geçerli, kimlik `8f9b6e89-…`) ve favori Joker (2019, TMDB 475557; Detay > Daha fazla > Favorilere ekle). Bu temiz örnekte video kaynağı veren eklenti olmadığından izleme geçmişi arayüzden oluşturulamadı; uygulama durdurulup aynı profile tek bir `watch_history` satırı (Joker, 50 / 122 dk) sqlite ile eklendi, dosya sahipliği ve SELinux etiketi uygulamaya geri verildi. 1.3.3 bu satırı "İzlemeye devam et" kartı olarak gösterdi (`guncelleme-00-veri-133-devam-et.png`). DB `user_version` 8 (`guncelleme-veri-once-133.txt`).

| # | Adım | Sonuç | Kanıt |
|---|---|---|---|
| 1 | 1.3.3 açılınca güncelleme penceresi | Geçti: "Güncelleme mevcut — v1.4.0 sürümü çıktı" (gerçek GitHub yanıtı) | `guncelleme-01-pencere.png` |
| 2 | Güncelle → uygulama içi indirme | Geçti: "Güncelleme indiriliyor %25" + İptal | `guncelleme-02-indiriliyor.png` |
| 3 | SHA-256 doğrulaması → sistem kurulum ekranı | Geçti: kurulum `content://com.kaan.play.updates/updates/Play-1.4.0.apk` ile açıldı; cihazdaki dosya `cache/updates/Play-1.4.0.apk` SHA-256 `206f94a1…0313` | `guncelleme-03-kurulum-ekrani.png`, `guncelleme-logcat-ozet.txt`, `guncelleme-veri-sonra-140.txt` |
| 4 | Yükle (dokunarak) → "Uygulama yüklendi" → Aç | Geçti: versionName 1.4.0, versionCode 52, `firstInstallTime` değişmedi (güncelleme, yeniden kurulum değil) | `guncelleme-04-yukleniyor.png`, `guncelleme-05-kuruldu.png` |
| 5 | "Neler yeni" penceresi | Geçti: "Sürüm 1.4.0", 6 madde (Play Özeti, Resim içinde resim, Gece modu, Uyku zamanlayıcısı, Altyazıyı otomatik eşitleme, Düzeltmeler) | `guncelleme-06-neler-yeni.png` |
| 6 | DB göçü | Geçti: `user_version` 9; `subtitle_offset` içinde `rate REAL NOT NULL DEFAULT 1.0` | `guncelleme-veri-sonra-140.txt` |
| 7 | Veriler korundu | Geçti: profil "G" (aynı kimlik), favori Joker, geçmiş satırı (id 1, 3 000 000 / 7 320 000 ms) birebir aynı; arayüzde "İzlemeye devam et" Joker, Kütüphane > Favoriler Joker + Geçmiş "72 dk kaldı", profil ekranında "G · 2026 Play Özeti" | `guncelleme-07-ana-sayfa.png`, `guncelleme-08-kutuphane.png`, `guncelleme-09-profil.png` |
| 8 | logcat (10:58:46'dan itibaren, 1.3.3 açılışı → kurulum → 1.4.0): FATAL / VerifyError / ANR / `E AndroidRuntime` | Geçti: 0 / 0 / 0 / 0 | `guncelleme-veri-sonra-140.txt` |

**Not:** Android 9'un kurulum ekranındaki "Mevcut verileriniz kaybolacaktır" cümlesi sistemin standart güncelleme metnidir; veriler korundu (7. satır). Test örneği `PlayUpdate140` yerinde bırakıldı (kullanıcı silebilir: `ldconsole remove --index 3`).
