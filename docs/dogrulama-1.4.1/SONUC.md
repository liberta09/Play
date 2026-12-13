# 1.4.1 doğrulama sonucu (dal `ozellik/1.4.1`)

Sürüm 1.4.1 (versionCode 53). main'e birleştirme, etiket ve yayın yok.

## Kurulum (release)

- İmzalı R8 release APK: `app/build/outputs/apk/release/Play-1.4.1.apk`, 68 070 460 bayt
- SHA-256: `9065bef8c2ed30c817dd5b9689e87dce42e25441bf6c6cb992ccfc933c84ea1b`
- Ana LDPlayer'a (`127.0.0.1:5555`) `adb install -r` ile kuruldu, kaldırma yapılmadı. Çıktı `Success`, `versionCode=53`, `versionName=1.4.1`, `pkgFlags` içinde `DEBUGGABLE` yok (`kurulum.txt`).
- Regresyon öncesinde (LDPlayer yeniden açıldıktan sonra) cihazdaki `base.apk` özeti yeniden alındı ve aynı çıktı: `9065bef8…ea1b`.
- APK, HEAD'deki kodla aynı kaynaktan derlendi. Son commit'ler (`2a75a8f`, `144fc15`) derlemeden önce çalışma ağacındaydı ve aynı içerikle commit edildi.

## Test tablosu

| # | Test | Sonuç | Kanıt |
|---|------|-------|-------|
| 1 | `./gradlew testDebugUnitTest` (HEAD) | GEÇTİ: 1680 test, 0 hata, 0 başarısız, 2 atlanan (HEAD `144fc15` + belgeler; 225 test sınıfı) | `app/build/test-results/testDebugUnitTest` (17:12 koşusu, BUILD SUCCESSFUL) |
| 2 | Release APK + SHA-256 + `install -r` | GEÇTİ | `kurulum.txt` |
| 3a | İŞ 1: geniş ekran, yazı ölçeği 1.0 ve 1.3, önce/sonra | GEÇTİ: başlık bölgesinde (y 140–230) 0 piksel fark; yükleniyor halinde de 0 | `once_genis_f10*.png`, `sonra_genis_f10*.png`, `once_genis_f13.png`, `sonra_genis_f13*.png` |
| 3b | İŞ 1: telefon dikey (720×1600 @320 = 360×800 dp), 1.0 ve 1.3 | GEÇTİ. Önce "Canlı/TV" iki satıra kırılıyordu, yüklenirken harfler alt alta diziliyordu. Sonra başlık tek satır, düğmeler altta sağa yaslı ve yükleme göstergesi düğmeleri kaydırmıyor | `once_telefon_f10*.png`, `once_telefon_f13*.png`, `sonra_telefon_f10*.png`, `sonra_telefon_f13*.png` |
| 3c | İŞ 1: D-pad sırası | GEÇTİ: menü → Aşağı → Sırala/Yenile → arama kutusu → kutular; başlıktaki odak kodu değişmedi | `dpad_telefon_seridi.png` |
| 3d | İŞ 2: içerik değişimi, önce | HATA YENİDEN ÜRETİLDİ: debug ekstrası ile Joker (movie:475557) oynarken Örümcek-Adam (movie:557) gönderildi; altyazı katmanı Joker'de kaldı, yeni arama yapılmadı | `is2_once_logcat.txt`, `is2_once_B.png` |
| 3e | İŞ 2: içerik değişimi, sonra | GEÇTİ: "içerik değişti … oynatıcı yeniden kuruluyor", altyazı içerik=movie:557, OpenSubtitles tmdb 557 ile arandı, başlık Spider-Man. Yığında tek oynatıcı var, Geri ana ekrana dönüyor | `is2_sonra_logcat.txt`, `is2_sonra_B.png` |
| 3f | İŞ 2: "Devam et" seçilen altyazıyı geri getirir (release) | GEÇTİ: Joker'de varsayılan dışı "Türkçe · AltyazıDB (HMAX)" seçildi, senkron +0,6 sn yapıldı, Geri. "Devam et"ten açılınca Senkron +0,6 sn ve HMAX seçili geldi; video kaynağı farklı olsa da | `joker_3_hmax_secildi.png`, `joker_4_senkron_06.png`, `joker_7_devam_senkron.png`, `joker_8_devam_altyazi.png` |
| 3g | İŞ 3a: release logcat'te akış parmak izi | GEÇTİ: 36 eklenti çalışması akış döndürdü, `PlayPlugin '<ad>: akış …'` satırı 0 | `regresyon_ozet.txt` |
| 3h | İŞ 3b: otomatik eşitleme, yakın oranlar | GEÇTİ: yeni test önce kırmızıydı ("karar=Apply ofset=-1830 hız=1.04271"), düzeltmeden sonra yeşil; mevcut testler yeşil | `SubtitleAutoSyncTest` |
| 3i | İŞ 3c: yol haritası maddesi | YAPILDI: "yaş sınıfının yalnızca TR/US için okunması" 1.4.1 listesinden çıkarıldı; yaş sınıfı koduna dokunulmadı | `docs/yol-haritasi.md` |
| 4a | Regresyon: Joker ("Devam et", 60 sn + Geri, iki kez) | GEÇTİ: ~3:41'den, sonra ~5:50'den sürdü; kart 119 → 116 dk | `joker_1_acilis.png`, `joker_5_60sn.png`, `devam_et_joker_sonrasi.png` |
| 4b | Regresyon: Örümcek-Adam ("Devam et", 60 sn + Geri) | GEÇTİ: 36:48'den sürdü, Türkçe altyazı açık; kart 109 → 108 dk | `r_devam_once.png`, `r_orumcek_kontrol.png`, `r_orumcek_60s.png`, `r_devam_orumcek_sonra.png` |
| 4c | Regresyon: Criminal Minds S1 B16 ("Devam et", 60 sn + Geri) | GEÇTİ: başlangıç 4,9 dk. İlk eklenti siteleri açılmadı (403 / 3003), mevcut yedek akışı sıradakine geçti (siyah ekran yok), 5:15'ten oynadı; kart 41 → 39 dk | `r_cm_50s.png`, `r_cm_oynuyor.png`, `r_cm_60s.png`, `r_devam_cm_sonra.png` |
| 4d | Regresyon: BBC News HD (Canlı TV, 60 sn + Geri) | GEÇTİ: yayın oynadı, Geri ile Canlı TV'ye dönüldü; geniş ekran başlığı release'te de değişmedi | `r_tv.png`, `r_bbc_20s.png`, `r_bbc_60s.png`, `r_bbc_geri.png` |
| 4e | logcat FATAL / VerifyError / ANR | GEÇTİ: 0 / 0 / 0 (`E AndroidRuntime` de 0) | `regresyon_ozet.txt` |

Notlar:

- 4e logcat'i 4b, 4c ve 4d'yi kapsar (17:03–17:10, `logcat -c` sonrası, tampon 16M). 4a, LDPlayer kapanmadan önceki oturumda yapıldı ve o oturumun logcat'i saklanmadı. 4a'da oynatma ve Geri ile dönüş ekranda görüldü; çökme belirtisi yoktu.
- Ham logcat depoya konmadı, çünkü eklentilerin kendi `console` çıktıları site adresleri içeriyor. Bu durum 1.4.1'den önce de vardı ve aşağıda ayrıca not edildi. `regresyon_ozet.txt` süzülmüş bir dosya; adres yok, PlayMatch satırlarında yalnızca sunucu adı var.
- Ekran görüntüsünde video yüzeyi bazen siyah çıkıyor (LDPlayer'da bilinen bir durum). Konum, kontroller açılarak doğrulandı.

## İŞ 2: bulunan yollar

| Yol | Durum | Sonuç |
|-----|-------|-------|
| `onNewIntent` ile içerik değişimi (Watch Party misafiri vb.) | Bugün pratikte erişilemiyor: `PlayerActivity` `standard` başlatma kipinde ve hiçbir yerde `SINGLE_TOP` yok. Debug ekstrasıyla erişilir hale getirilince hata görüldü (3d) | Düzeltildi: içerik farklıysa (`ContentIdentity.isDifferent`) eski oturum kaydedilip oynatıcı yeni intent ile baştan kurulur (3e). Aynı içerikte eski davranış sürer |
| Canlı TV kanal geçişi (zap), rota değişimi, geri alma | Erişilebilir: hedef aynı etkinlikte değişiyordu, `SubtitleController` eski isteğe bağlı kalıyordu | Düzeltildi: `subtitles.retarget(yeniİstek)`. Eski aramalar iptal edilir (nesil koruması), bekleyen dil/ofset kayıtları eski içeriğe yazılır, yeni içeriğe karışmaz. Not: aynı kanalda rota değişince istek değiştiği için altyazı da sıfırlanır |
| TMDB'siz içerik (eklentinin kendi içeriği, canlı) | Hepsi altyazı hafızasında `movie:0` anahtarını paylaşıyordu | Düzeltildi: `ContentIdentity`, TMDB yoksa eklenti + adres/kimlik/başlık özetinden anahtar üretir. TMDB anahtarları değişmedi, eski kayıtlar geçerli |
| "Devam et" ile açılış | Ofset altyazı adresine göre saklanıyor, ama otomatik seçim varsayılan altyazıyı seçiyordu; bu yüzden seçilen altyazı ve senkronu kayboluyordu (birim testte de yeniden üretildi) | Düzeltildi: bu içerikte senkron kaydı olan altyazı, aynı dilde önceliklidir (`SubtitleSelection.pickSynced`, `SubtitleDao.syncedSubtitles`; şema değişmedi). Cihazda doğrulandı (3f) |
| Sonraki bölüm (AutoNext), Bölümler paneli, Watch Party misafiri | Her biri yeni bir `PlayerActivity` açıp eskisini kapatıyor; altyazı sıfırdan kuruluyor | Sorun yok, değişiklik yapılmadı |
| Kaynak değişimi | Aynı içerik; `retarget` boşa çalışmaz, altyazı korunur | Sorun yok |
| PiP'te yeni içerik | Yeni oynatıcı açılır, eskisi `closePreviousPlayer` ile kaydedilip kapanır | Sorun yok |

## İŞ 3b yorumu

Kural: 1'den farklı oranlar arasında skoru en iyiden en çok 0,02 düşük olan ve pencere ortasında aynı eşlemeyi (±`DISTINCT_MS`) veren adaylar karşılaştırılır. Kayması sıfıra en yakın aday seçilir. Ancak kazanç en az 1 sn olmalıdır (`RATE_TIE_MIN_GAIN_MS`). Bu eşik olmadan, filmin başındaki 25/24 testi 25/23,976'yı seçiyordu, çünkü 6. dakikada iki oranın kayma farkı yalnızca ~0,4 sn'dir. 30. dakikada fark 1,8 sn'dir ve doğru oran (25/24, ofset 0) seçilir.

## Önceden var olan, kapsam dışı gözlemler

- Release'te eklentilerin kendi `console.log` çıktıları (`PlayPlugin [log]/[warn]`) site adresleri içerebiliyor. TMDB anahtarı maskeleniyor, ama siteler adres yazdırabiliyor. İŞ 3a yalnızca parmak izi satırını kapsıyordu, bu davranış değiştirilmedi. Sonraki sürüm için öneri: `console` çıktısını release'te yazmamak ya da yalnızca sunucu adına indirmek.
- Yazı ölçeği 1.3'te telefonda "Kanal ara" arama kutusu iki satıra sarıyor. Başlık satırıyla ilgisi yok.

## İzleme ilerlemesi (1.4.1'in son işi; Kullanıcı kararı 2026-12-13)

Kural `data/library/WatchProgressRules.kt` (birim testli: `WatchProgressRulesTest`, `EpisodePanelRulesTest.mapTmdbEpisodes_carriesProgress`). Görünüm `ui/detail/WatchProgressViews.kt`. Veri yalnızca etkin profilin yerel `watch_history`'si; DB şeması ve ağ değişmedi.

### Kurulum (release)

- İmzalı R8 release APK: `app/build/outputs/apk/release/Play-1.4.1.apk`, 68 079 976 bayt
- SHA-256: `ad5e332f275dfd88ecbccd956c28a88f0557f5d3c68ec348cd614f595b831555`
- Ana LDPlayer'a (`127.0.0.1:5555`) `adb install -r` ile kuruldu, kaldırma yapılmadı. Çıktı `Success`, `versionCode=53`, `versionName=1.4.1`, `pkgFlags` içinde `DEBUGGABLE` yok (`ilerleme-kurulum.txt`). Mevcut geçmiş korundu.

### Test tablosu

| # | Test | Sonuç | Kanıt |
|---|------|-------|-------|
| 1 | `./gradlew testDebugUnitTest` | GEÇTİ: 1696 test (226 sınıf), 0 hata, 0 başarısız, 2 atlanan. Sınırlar: 0, eşiğin (30 sn) altı ve tam eşik (%0,5 → %1'e sıkışır), %1, %89, tam %90 (yarım), %90'ın üstü ve %100 (Tamamlandı), süre 0/−1, kayıt yok, aynı bölümde birden çok satır (en yenisi), kalan dakikanın yuvarlanması | `app/build/test-results/testDebugUnitTest` |
| 2 | Release APK + SHA-256 + `install -r` | GEÇTİ | `ilerleme-kurulum.txt` |
| 3a | Criminal Minds S1 listesi: aynı ekranda tamamlanan, yarım ve izlenmeyen bölüm (TR) | GEÇTİ: B10 ve B13 "Tamamlandı" (dolu çubuk), B11 "%1" (kısmi), B12 "İzlenmedi" (boş iz) | `ilerleme-cm-s1-tr.png` |
| 3b | Bölümü oynatıp Geri ile dönünce yüzde yenilenir | GEÇTİ: B12 oynatıldı, oynatıcıdan Geri ile dönünce elle yenilemeden "İzlenmedi" → "%6". Regresyondaki ikinci oynatmadan sonra "%6" → "%8" (EN) | `ilerleme-cm-geri-sonrasi-tr.png`, `ilerleme-r-cm-sonrasi-en.png` |
| 3c | Joker film detayı (yarım) | GEÇTİ: Oynat'ın altında çubuk + "%6 · 116 dk kaldı" (TR), "6% · 116 min left" (EN). Kalan dakika Devam et kartıyla aynı | `ilerleme-joker-tr.png`, `ilerleme-joker-en.png` |
| 3d | Oynatıcıdaki Bölümler paneli | GEÇTİ: tamamlananlarda mevcut ✓ işareti, yarım B16'da "%14" + ince çubuk, oynayan bölümde "Şimdi oynuyor" (TR ve EN). D-pad Aşağı ile odak halkası satırlarda iniyor | `ilerleme-panel-tr.png`, `ilerleme-panel-dpad-tr.png`, `ilerleme-panel-en.png` |
| 3e | Eklenti (CloudStream) dizisinin detayı | **YAPILAMADI**: asıl LDPlayer'da CloudStream deposu/eklentisi yok ("Henüz CloudStream deposu eklenmedi", seçicide CloudStream sekmesi boş). Bölümler doğrulamasında da aynı durum kayıtlı. Cihaza depo eklenmedi. Kod yolu TMDB Detay'la aynı `DetailContent`, yalnızca `watchRows` kaynağı farklı (`ProviderDetailScreen`, aynı `tmdbId` + tür süzgeci, kayıt yoksa her bölüm "İzlenmedi" + boş iz) | kod: `ProviderDetailScreen.kt` |
| 3f | İngilizce | GEÇTİ: "Watched" / "17%" / "2%" / "Not watched" aynı ekranda | `ilerleme-cm-s1-en.png`, `ilerleme-joker-en.png`, `ilerleme-panel-en.png` |
| 3g | 1.3 yazı ölçeği, TR | GEÇTİ, taşma yok: geniş ekranda (1600×900) ve telefonda (900×1600 @350 = 411 dp) üç durum aynı ekranda; "Tamamlandı" tek satır, çubuk kalan genişliği alıyor; film satırı "%6 · 116 dk kaldı" tek satır | `ilerleme-cm-s1-tr-f13.png`, `ilerleme-cm-s1-tr-f13-ust.png`, `ilerleme-cm-s1-tr-f13-telefon.png`, `ilerleme-joker-tr-f13.png`, `ilerleme-joker-tr-f13-telefon.png` |
| 3h | D-pad ile bölüm listesi | GEÇTİ: Detay açılışında Aşağı ile odak bölüm kartlarına iniyor (halka kartın tamamında, çubuk kartın içinde). Sağ ile indir düğmesine geçiliyor, sıra değişmedi | `ilerleme-dpad-bolumler-tr.png`, `ilerleme-dpad-indir-tr.png` |
| 4a | Regresyon: Criminal Minds S1 B12 ("Devam et", ilk kareden 60 sn + Geri) | GEÇTİ: kaldığı yerden sürdü (Türkçe altyazı açık); kart "42 dk kaldı" → "41 dk kaldı" | `ilerleme-r-devam-once.png`, `ilerleme-r-cm-60s.png`, `ilerleme-r-devam-sonra.png` |
| 4b | Regresyon: Joker ("Devam et", 60 sn + Geri) | GEÇTİ: kart 116 → 115 → 114 dk (iki oynatma; ilki kaynak açılışı yüzünden ~46 sn kaldığı için ilk kareden 60 sn ile yinelendi) | `ilerleme-r-joker-60s.png`, `ilerleme-r-devam-sonra.png` |
| 4c | Regresyon: Örümcek-Adam ("Devam et", 60 sn + Geri) | GEÇTİ: 37,4. dakikadan sürdü (logcat `başlangıç=37.4 dk`, `ilk kare`, süre kontrolü Ok); kart 108 → 107 dk. Ekran görüntüsü siyah: 4K HEVC donanım çözücüsünün karesini LDPlayer `screencap` yakalamıyor | `ilerleme-r-orumcek-60s.png`, `ilerleme-regresyon-logcat.txt` |
| 4d | Regresyon: BBC News HD (Canlı TV, 60 sn + Geri) | GEÇTİ: 2 sn'de ilk kare, 60 sn oynadı, Geri ile kanal listesine döndü | `ilerleme-r-bbc-60s.png`, `ilerleme-r-bbc-geri.png` |
| 4e | logcat: FATAL / VerifyError / ANR | GEÇTİ: 0 / 0 / 0 (tur boyunca aynı uygulama süreci, PID 5733). `AndroidRuntime` satırları yalnızca test için çalıştırılan `input`/`uiautomator` komutlarından | `ilerleme-regresyon-logcat.txt` |

Notlar:
- `ilerleme-regresyon-logcat.txt` süzülmüş kopyadır (Play etiketleri, ExoPlayer, ActivityManager, AndroidRuntime; adres içeren satırlar ve eklentilerin kendi `[log]` çıktısı çıkarıldı). Sayımlar ham kayıttan alındı, ham kayıt depoya konmadı (eklenti logları üçüncü taraf adresleri içeriyor; yol haritasında 1.4.2 maddesi).
- "Devam et'ten kaldır" ve "İzlendi olarak işaretle" cihazda denenmedi (kayıtlı konumlar bozulmasın diye). İkisi de aynı Room akışına yazıyor; detay bu akışı izliyor (3b'deki yenilenme aynı yol).
- Uygulama dili test sonunda yeniden "Sistem"e, yazı ölçeği 1.0'a, ekran boyutu/yoğunluk varsayılana alındı.

### Gözlem (kapsam dışı, değişiklik yapılmadı)

- Oynatıcıdan Geri ile Detay'a dönünce ilk D-pad tuşu odağı sol üstteki Geri düğmesine veriyor. Oradan Aşağı tuşu listeye inmiyor. Detay ilk açıldığında Aşağı ile listede sorunsuz geziliyor (3h). Bu değişiklik odak koduna dokunmadı; önceden var olduğu düşünülüyor, ayrıca bakılmalı.
- Oynatıcıda kontroller açıkken D-pad Aşağı, Kaynak panelini açıyor (mevcut kısayol).
