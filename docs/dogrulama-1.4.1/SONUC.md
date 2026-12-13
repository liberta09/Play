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
