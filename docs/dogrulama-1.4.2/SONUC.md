# 1.4.2 doğrulama sonuçları

Dal `ozellik/1.4.2`. Cihaz: LDPlayer (Android 9, 1600×900), debug derleme (release anahtarıyla imzalı). Sürüm numarası artırılmadı.

## Dublaj

**Sorun:** Türkçe dublajlı kaynak birkaç kelime sonra başka dile geçiyor (bildirilen örnek: Power S01E02).

### Gerçek kaynakla yeniden üretme denemesi

Power S01E02 bu cihazdaki kurulu eklentilerle 6 kez açıldı (varsayılan ayarlar: otomatik kaynak, dublaj önceliği, otomatik dublaj geçişi, "Türkçe ses izini bulana kadar dene" açık). **Hiçbir kaynak Türkçe dublajlı değildi**, sorun gerçek kaynakla yeniden üretilemedi:

- Noland açıklamasında "Ses: 🇹🇷 / 🇬🇧" yazıyor ama HLS ana listesinde yalnızca bir ses yorumu var (`dil=en ad=English`, 6 kanal); video varyantında ses yok. Oynatıcı 70 sn boyunca tek İngilizce parçayı çaldı, değişim yok.
- DiziBOX TV: tek etiketsiz (`und`) stereo parça, 80 sn değişim yok.
- Diğerleri "Ses: Orijinal" ya da İngilizce/İtalyanca.
- Yan bulgu (bu işte düzeltilmedi): ilk denemede otomatik başlangıç Power yerine bir anime bölümü döndüren Reanime eklentisini açtı (23,7 dk; dizi bölümü süre denetimi 3 kat toleranslı olduğu için elenmedi).

Kayıt: `dublaj/power-s01e02-gercek-kaynaklar-logcat.txt` (ana makine adları çıkarıldı).

### Sahte sunucuyla benzetim

Bilgisayarda yerel sahte sunucu (iki addon + Range destekli medya, `adb reverse` ile yalnızca 127.0.0.1), 20 dk'lık test dosyaları:

| Senaryo | Kaynaklar |
|---|---|
| s1 | Tek altyazılı adlı kaynak; dosyada `[und (varsayılan), eng]` |
| s2 | "Altyazılı" kaynak (yalnızca `en`) + "TR Dublaj" kaynak (iki `und` parça), dublajlı 10 sn gecikmeli (`play_test_delay_dubbed_ms`) |
| s3 | İki altyazılı + iki dublajlı kaynak; ilk dublajlı dosya 404 |

**Düzeltme öncesi (logcat ile kanıtlanan kök nedenler):**

1. **s1:** ExoPlayer'a dil sırası `tr, en` verildiği için etiketsiz (gerçekte Türkçe) parça yerine `eng` daha ilk anda seçildi. `dublaj/s1-oncesi-logcat.txt`
2. **s2:** Altyazılı başladı, dublajlı gelince otomatik geçiş oldu, dublaj etiketsiz sesle çaldı; **7,2 sn sonra** gerekçe logu olmadan altyazılıya (İngilizce) dönüldü. Neden: `TurkishAudioVerifier` tarama süresi dolunca etiketsiz parçaları "Türkçe yok" sayıp `revertIfUnverified` ile geri dönüyordu. `dublaj/s2-oncesi-logcat.txt`
3. **s2, ilk düzeltmeden sonra:** geçişte dublajlı kaynağın gerçek ilk karesi değişimden 203 ms sonra geldi ve 300 ms'lik "eski kaynaktan kalma" penceresine düştüğü için yok sayıldı (`ilk kare olayı yok sayıldı`); kaynak `Starting`te kaldı, 10 sn sonra "açılmadı" sayılıp altyazılıya geri dönüldü. Aynı satır düzeltme öncesi kayıtta da var. `dublaj/s2-ilk-duzeltme-ilk-kare-korumasi-logcat.txt`

**Düzeltme** (ilke: etiketsiz parça Türkçe olmadığının kanıtı değildir; otomatik değişim yalnızca açık kanıtla; tüm otomatik geçişlerde dublaj önce):

- `AudioLanguagePolicy`: dublaj önceliğinde ExoPlayer'a yalnızca `tr`; `chooseWithReason` Türkçe etiketliyi seçer, etiketsiz seçiliyse dokunmaz, dublajlı kaynakta `eng` seçildiyse etiketsize döner, kullanıcı elle seçtiyse hiçbir şey yapmaz; `pinIndex` seçili etiketsizi sabitler.
- `DubAudioRules` (yeni): "Türkçe olmadığı kanıtı" (tüm desteklenen parçalar Türkçe dışı dille etiketli), dublaj önce sıralama, dublaj önerisi adaylığı (yalnızca etiketle doğrulanamayan aday kalır, gerçekten açılmayan kalmaz), karar satırı.
- `TurkishAudioVerifier`: süre dolunca etiketsiz parça varsa `KeepUnlabeled` (kaynak ve ses korunur).
- `SourceCoordinator`: açılmayan kaynak, oynarken hata, takılma, ses çalınamıyor, sahte bitiş yollarında aday sırası dublaj önce; her karar `ses kararı: neden=…, eski=…, yeni=…` satırı.
- `FirstFrameGuardRules` (yeni): pencereye düşen ilk kare olayı atılmaz; pencere bitince aynı kaynak hâlâ `Starting`teyse ve oynatıcı kare çizip `READY` ise kabul edilir.

**Düzeltme sonrası (cihazda, logcat):**

- **s1:** `etiketsiz ses parçası sabitlendi: und/- (parça=2)`; çalan ses `dil=und` kaldı, 70 sn boyunca `en`e geçilmedi. `dublaj/s1-sonrasi-logcat.txt`, `dublaj/s1-sonrasi.png`
- **s2:** `ses kararı: neden=otomatik-dublaj-gecisi, eski=altyazılı/Test Altyazi, yeni=dublajlı/Test Dublaj` → `ilk kare olayı yok sayıldı` → 253 ms sonra `ilk kare koruma penceresinden sonra doğrulandı` → `Türkçe ses etiketle doğrulanamadı; etiketsiz parça var, kaynak ve ses korunuyor`. 85 sn boyunca başka kaynak/ses değişimi yok; ekran görüntüsünde 1:31'de "Test Dublaj · Dublajlı". `dublaj/s2-sonrasi-logcat.txt`, `dublaj/s2-sonrasi-85sn.png`
- **s3:** dublajlı ilk kaynak açılmayınca `ses kararı: neden=acilmadi-timeout, eski=dublajlı/Test Dublaj, yeni=dublajlı/Test Dublaj` — sıradaki aday iki altyazılıdan önce gelen ikinci dublajlı kaynak; 80 sn korundu. `dublaj/s3-sonrasi-logcat.txt`, `dublaj/s3-sonrasi.png`. (s3'ün düzeltme öncesi hâli ölçülmedi.)

**Birim testleri:** `AudioLanguagePolicyTest` (23), `DubAudioRulesTest` (9), `TurkishAudioTrackRulesTest` (8), `FirstFrameGuardRulesTest` (3). `AudioLanguagePolicyTest`te iki eski beklenti değişti ve raporlanır: dublaj önceliğinde ExoPlayer dil sırası artık `["tr"]` (eskiden `["tr","en"]`), `l` testi artık `null` bekliyor (eski beklenti `[und, eng]` dosyada İngilizceye geçmeyi, yani hatanın kendisini kodluyordu).

**Doğrulanamayanlar:** gerçek Türkçe dublajlı Power kaynağı bu cihazda bulunamadığı için düzeltme yalnızca sahte sunucuyla doğrulandı. Test dosyalarındaki "Türkçe" ses, etiketsiz bir sinüs parçasıdır; kulakla dil doğrulaması yapılmadı, doğrulama oynayan parçanın (`dil=und`, dublajlı kaynak) logcat'te değişmemesidir.

### Gerçek kaynak

Kullanıcı LDPlayer'a Power'ı Türkçe dublajlı açan depoları (BigBullApp: bir Nuvio eklenti deposu, bir CloudStream deposu) kurdu ve sorunun sürdüğünü bildirdi. Kayıtlar `dublaj-gercek/` altında (adresler ve ana makine adları `<adres>` / `<sunucu>` ile değiştirildi).

**Kurulu sürüm:** versionCode 53 / 1.4.1, release imzalı (DEBUGGABLE yok), 20.12 16:00'da güncellenmiş. Cihazdaki APK'nın SHA-256'sı yerelde 15:44'te derlenen `Play-1.4.1.apk` ile aynı (3b32d46'nın kodu; 0bbca40 yalnızca belge ve görsel ekler, kod olarak eşleşir). Üzerine `ozellik/1.4.2` debug derlemesi `adb install -r` ile kuruldu (aynı imza; eklentiler ve ayarlar duruyor).

**Yeniden üretme (düzeltme öncesi, Power S01E02, varsayılan ayarlar):**

- Varsayılan açılış (2 deneme, `once-1-…`, `once-2-…`): ilk gelen kaynak Ace (altyazılı, tek etiketsiz `und` parça, sabitlendi) ~5 sn'de başlıyor, Türkçe altyazı açılıyor. Dublajlı tek kaynak **DiziYou** (Nuvio eklentisi; iki akış döndürür, biri özgün, biri dublajlı) arama başladıktan ~18–20 sn sonra yanıt veriyor; kaynak araması ilk kareden 10 sn sonra durduğu için bu pencerede hiç gelmiyor. 90+ sn boyunca kaynak ya da ses değişimi yok; ses baştan İngilizce.
- Oynarken **Kaynak paneli** açılınca arama sürüyor, DiziYou gelince panel açıkken otomatik geçiş oluyor: `ses kararı: neden=otomatik-dublaj-gecisi, eski=altyazılı/Ace, yeni=dublajlı/DiziYou`, ardından `Türkçe ses etiketle doğrulanamadı; etiketsiz parça var, kaynak ve ses korunuyor`. Panel İptal ile kapatılınca dublaj 3 dk'dan uzun korundu (`once-1-…`).
- **Hata (3. deneme, `once-3-panel-uygula-HATA-logcat.txt`):** panelde hiçbir kaynağa dokunmadan **Uygula**'ya basıldı. DiziYou'nun ilk karesi 18:23:50.741, Uygula 18:23:53, `kaynak başlatılıyor: Ace … başlangıç=0.9 dk` 18:23:53.697 — dublaj **2,96 sn** çaldı, sonra İngilizceye (Ace) dönüldü; bu geçiş için **"ses kararı" satırı yok**. Uygula anındaki panelde Ace "Altyazılı" işaretliydi, arkada DiziYou Dublajlı çalıyordu (`once-3-uygula-aninda-panel-Ace-isaretli.png`; altyazı sütunu ise canlı güncellenip "Altyazı yok" olmuştu).

**Kesin neden:** (b) KAYNAK değişti, yol = Kaynak panelinin Uygula'sı (`SourceCoordinator.pick`). Ses doğrulama, oynarken hata, takılma, sahte bitiş, açılmadı, süre denetimi yollarının hiçbiri değil; aynı kaynakta parça değişimi ya da HLS varyantı değişimi de yok (DiziYou: tek varyant, tek `und` parça; dublaj listesinin 878 parçasının tamamı dublaj klasöründen, kesinti yok). `SourcePanel` açıldığı andaki çalan kaynağı (`staged = current`, Ace) "seçili" olarak saklıyordu; panel açıkken otomatik dublaj geçişi çalanı DiziYou yapınca Uygula `staged.url != current.url` gördü ve kullanıcı seçmediği Ace'i `pick` ile açtı. `pick` karar satırı yazmıyordu ve bu "seçimi" kaynak hafızasına da (sonraki açılışlarda öncelik) kaydediyordu.

**Düzeltme:**

- `ui/player/SourcePanelRules.kt` (yeni, Android'siz): panelde işaretli görünen kaynak = kullanıcı bir satıra dokunduysa o, dokunmadıysa **şu an çalan** (canlı); Uygula kaynağı yalnızca kullanıcı bir satıra dokunduysa ve o satır çalandan farklıysa değiştirir. `PlayerPanels.SourcePanel` bu kurala bağlandı (`userPick`); `PlayerScreen.kt` değişmedi.
- `SourceCoordinator.pick` (elle seçim) artık `ses kararı: neden=elle-secim, eski=…, yeni=…` yazar.
- Birim testi `SourcePanelRulesTest` (5): dokunulmamış panel çalanı izler; dokunmadan Uygula otomatik geçilen dublajı korur; başka satır seçilince uygulanır (hiçbir şey çalmıyorken de); çalan satır seçilince hiçbir şey olmaz.

**Düzeltme sonrası (aynı akış: aç → ~34 sn'de Kaynak paneli → DiziYou dublaj gelip geçince dokunmadan Uygula → 90 sn izle):**

| Deneme | Uygula | Sonuç |
|---|---|---|
| S01E02 #1 | 18:28:46 | DiziYou dublaj 18:28:43'ten kayıt sonuna (~95 sn) korundu, başka geçiş yok (`sonra-e2-fix-1-logcat.txt`, `sonra-e2-1-uygula-aninda-panel.png`: Ace işaretli değil, `sonra-e2-1-90sn.png`) |
| S01E02 #2 | 18:31:32 | ilk kaynak DiziBOX TV (altyazılı) → DiziYou dublaj; korundu (`sonra-e2-fix-2-logcat.txt`) |
| S01E02 #3 | 18:34:11 | Ace → DiziYou dublaj; korundu (`sonra-e2-fix-3-logcat.txt`) |
| S01E01 #1–#3 | 18:36:54 / 18:39:23 / 18:42:02 | Ace → DiziYou dublaj (süre 58,0 dk, Ok); üçünde de korundu (`sonra-e1-fix-*-logcat.txt`, `sonra-e1-1-90sn.png`) |

Altı denemenin hiçbirinde Uygula'dan sonra `kaynak başlatılıyor` ya da `ses kararı` satırı yok. Elle seçim: panelde başka bir satıra dokunup Uygula → `ses kararı: neden=elle-secim, eski=dublajlı/DiziYou, yeni=altyazılı/Ace` (Power S01E01, konsolda görüldü; bu kayıt sonraki denemenin `logcat -c`'si yüzünden tampondan silindi) ve Dallas'ta yeniden: `ses kararı: neden=elle-secim, eski=altyazılı/Ace, yeni=altyazılı/Enel` (`sonra-elle-secim-logcat.txt`, `sonra-elle-secim-panel.png`).

**Dallas:** Dallas (2012) S01E01 açıldı, Ace kaynağı 3 sn'de ilk kareyi verdi, 100 sn oynadı (`sonra-dallas2012-1-logcat.txt`, `dallas-2012-s01e01-100sn.png`). Altyazı eşitlemesine dokunulmadı.

**Birim testleri:** `testDebugUnitTest` 1756 test, 0 hata (2 atlandı).

**Release (R8) regresyonu, düzeltme sonrası (4cea097):** `assembleRelease` ile derlenen `Play-1.4.1.apk` (sürüm numarası artırılmadı) `install -r` ile kuruldu, içerikler arayüzden açıldı, her biri 60 sn, sonra Geri.

| İçerik | 60. saniye | Geri | Ekran |
|---|---|---|---|
| Örümcek-Adam (2002) | Imu 1920×1040, Dublajlı (gömülü ses), 1:31 | Ara | `dublaj-gercek/regresyon/orumcek-60sn.png`, `orumcek-geri.png` |
| Joker (2019) | Imu 1920×1040, kaldığı yerden, 7:05 | Ara | `joker-60sn.png`, `joker-geri.png` |
| Criminal Minds S1 B1 | Ace 1920×1080, 4:10 | Detay | `criminal-60sn.png`, `criminal-geri.png` |
| BBC News HD (Canlı TV) | canlı yayın görüntüsü | Canlı TV | `bbc-60sn.png`, `bbc-geri.png` |

Logcat (18:51:01–18:57:39, tam kayıt 10 785 satır): `FATAL EXCEPTION` 0, `VerifyError` 0, `ANR in` 0, crash tamponu boş; uygulama süreci (pid 3479) baştan sona aynı. Süzülmüş kayıt `dublaj-gercek/regresyon/logcat.txt`.

**Doğrulanamayanlar / açık kalanlar:**

- Denemeler kullanıcının verisinde iz bıraktı: Power S01E01/S01E02 ve Dallas (2012) S01E01 için izleme geçmişi; düzeltme öncesi hatalı Uygula ve elle seçim denemeleri kaynak hafızasına (Power için Ace, Dallas için Enel) yazıldı. Silinmedi.
- Ses dili kulakla doğrulanamadı; "Türkçe kaldı" = dublajlı DiziYou kaynağının ve tek `und` parçasının logcat'te 90 sn değişmemesi. DiziYou'nun dublaj akışının içeriğinin baştan sona Türkçe olduğu ayrıca doğrulanmadı.
- **Varsayılan açılışta ses Türkçe başlamıyor:** DiziYou ~18–20 sn'de yanıt verdiği için otomatik başlangıç altyazılıyla yapılıyor ve dublaj ancak Kaynak paneli açılıp arama sürünce geliyor. Bu turda değiştirilmedi. İlgili not: `StartPolicy.DUB_WAIT_MS` kodda 3,5 sn (v1.1.20'de 8 sn'den indirilmiş); CLAUDE.md'deki 2026-10-23 kararı 8 sn diyor. 8 sn de DiziYou için yetmezdi.
- Power S01E01 düzeltme öncesi denenmedi (yalnızca S01E02'de üretildi).
- Dallas (2012) S01E01'de kaynağın süresi 54,9 dk, TMDB 45 dk (3 kat toleransla Ok); bölümün doğru bölüm olduğu ayrıca doğrulanmadı.

### Geç gelen dublaj (İş 0)

**Sorun:** Power S01E02'de tek dublajlı kaynak DiziYou ~18–20 sn'de geliyor; Play 3,5 sn dublaj bekleyip altyazılı Ace ile başlıyor ve kaynak paneli açılmadıkça dublaja hiç geçmiyordu. Kullanıcı kararı: 3,5 sn'lik başlangıç beklemesi değişmez; film hemen başlar, arka planda yavaş eklentiler beklenir, dublaj gelince aynı saniyeden geçilir.

**Kesin neden (logcat, düzeltme öncesi, `dublaj-gec-gelen/once-power-s01e02-logcat.txt`):** DiziYou bir Nuvio eklentisi. Nuvio eklentileri 6'şar paralel, sırayla çalışır (`PluginStreamProvider.MAX_PARALLEL`; CloudStream eklentileri de ayrı bir 6'lık kapıyla). Arama 19:14:03'te başladı, Ace'in ilk karesi 19:14:08.634, `SourceCoordinator.stopSourceDiscoveryForPlayback` ilk kareden **10 sn** (`PLAYBACK_DISCOVERY_GRACE_MS`) sonra, 19:14:18.637'de aramayı iptal etti. O anda Nuvio sırası "DiziDad"a gelmişti; **DiziYou'nun isteği hiç başlamadı** (logda `DiziYou: istek` yok), CloudStream tarafında da sırası gelmemiş eklentiler `JobCancellationException` ile kesildi. Yani sonuç geliyor da kullanılmıyor değil; içerik/süre denetimi, SlowHostMemory, kara liste, isTooHeavy, MAX_AUTO_DUB_SWITCHES ya da ses parçası koşulu engel değil. Eklenti başına zaman aşımı (en az 25 sn) da değil: istek hiç açılmıyor. Kaynak paneli `ensureSources` ile aramayı yeniden başlattığı için panelde DiziYou geliyordu.

**Düzeltme:** `ui/player/DiscoveryWindowRules.kt` (yeni, Android'siz): ilk kareden sonra arama penceresi, dublaj önceliği ve otomatik dublaj geçişi mümkünken (ayar açık, elle kaynak/ses seçilmedi, canlı/çevrimdışı/Watch Party konuğu değil) ve dublaj ya da Türkçe ses çalmıyorken **30 sn**, aksi halde bugünkü gibi 10 sn. Pencere oturumun ilk karesinden sayılır; dublaj çalmaya başlayınca (10 sn geçtiyse hemen) ya da 30 sn dolunca arama kapanır. `SourceCoordinator.stopSourceDiscoveryForPlayback` kurala saniyede bir sorar. Yeni istek açılmaz; yalnızca zaten süren aramanın kuyruktaki eklentileri iptal edilmeden yanıt verir. Geç gelen dublaja geçiş mevcut `maybeSuggestDub` yolu, `ses kararı: neden=otomatik-dublaj-gecisi …` satırı yazılır. Kaynak paneli aramayı bugünkü gibi yeniden başlatır.

**Birim testleri:** `DiscoveryWindowRulesTest` (7: dublaj çalıyor → 10 sn'de kapat; geç dublaj başladı → hemen kapat; altyazılı + süre var → açık; 30 sn doldu → kapat; dublaj önceliği kapalı → bugünkü 10 sn; otomatik geçiş mümkün değil → 10 sn; pencere değerleri) ve `SourceCoordinatorTest`'e 2 senaryo (dublaj ilk kareden ~18 sn sonra gelir → aynı konumdan geçiş, dublajın ilk karesiyle arama kapanır; yalnızca altyazılı → arama 30. sn'de kapanır, panel yeniden başlatabilir). Eski `firstRenderedFrameCancelsBackgroundDiscoveryAndPanelCanRestartIt` (dublaj önceliği kapalı, 10 sn) değişmeden geçiyor.

**Cihaz (debug, kaynak paneline hiç dokunulmadan, varsayılan ayarlar, `play_tmdb_id` yolu, 90 sn):**

| Deneme | Ace ilk kare | DiziYou isteği | Dublaja geçiş | İlk kareden sonra | 90. sn |
|---|---|---|---|---|---|
| S01E02 #1 | 19:18:15.557 | 19:18:27.947 | 19:18:29.998 | 14,4 sn | DiziYou, değişim yok |
| S01E02 #2 | 19:20:01.668 | 19:20:11.989 | 19:20:13.999 | 12,3 sn | DiziYou, değişim yok |
| S01E02 #3 | 19:25:13.683 | 19:25:25.186 | 19:25:27.257 | 13,6 sn | DiziYou, değişim yok |
| S01E01 #1 | 19:23:12.457 | 19:23:23.410 | 19:23:25.359 | 12,9 sn | DiziYou, değişim yok |
| S01E01 #2 | 19:27:04.166 | 19:27:15.512 | 19:27:17.601 | 13,4 sn | DiziYou, değişim yok |
| S01E01 #3 | 19:28:54.421 | 19:29:06.683 | 19:29:08.656 | 14,2 sn | DiziYou, değişim yok |

Her denemede sıra aynı: `kaynak araması dublaj için açık tutuluyor (ilk kareden en çok 30000ms)` → `ses kararı: neden=otomatik-dublaj-gecisi, eski=altyazılı/Ace, yeni=dublajlı/DiziYou` → `kaynak başlatılıyor: DiziYou … başlangıç=0.2 dk` (Ace'in o anki konumu; aynı saniyeden) → DiziYou ilk kare → `kaynak araması … durduruluyor (… dublaj çalıyor)` → `Türkçe ses etiketle doğrulanamadı; etiketsiz parça var, kaynak ve ses korunuyor`. Sonrasında 90. saniyeye kadar `kaynak başlatılıyor` ya da `ses kararı` yok. Kayıtlar `dublaj-gec-gelen/power-s01e0{1,2}-{1,2,3}-logcat.txt`, ekranlar `…-25sn.png` / `…-90sn.png`.

**Dublajı hızlı gelen içerik (Örümcek-Adam, 2002):** Imu, gömülü Türkçe ses (`dil=tr`) seçili başladı, arama bugünkü gibi ilk kareden 10 000 ms sonra kapandı (`… durduruluyor (ilk kareden 10000ms sonra, dublaj çalıyor)`), kaynak değişimi yok (`orumcek-adam-logcat.txt`, `orumcek-adam-60sn.png`).

**Doğrulanamayanlar:** ses dili kulakla doğrulanmadı ("Türkçe" = dublajlı DiziYou kaynağının ve tek `und` parçasının 90 sn değişmemesi). Cihazın bilinen açılış sorunu yüzünden bazı denemelerde ilk `am start` boş ekranda kaldı (uygulama süreci başlamadı), betik yeniden açtı; sayılan denemeler başarılı açılışlardır. Denemeler Power S01E01/E02 için izleme geçmişi yazdı.

## Altyazı kodlaması

**Sorun:** bazı Türkçe altyazılarda harfler bozuk çıkıyor ("Ä°htiyaÃ§ sahibi Ã§ocuklara…").

**Kök neden (kod incelemesi + kayıttaki baytlarla benzetim):**

1. **Karışık dosya:** dosyanın çoğu UTF-8, birkaç satırı windows-1254. Katı UTF-8 tek bozuk satır yüzünden başarısız oluyor, dosyanın tamamı eski kod sayfasıyla çözülüyordu. Cihazdaki 3. test dosyasında eski kural (yüksek baytların ≥ ¼'ü Türkçeye özgü olmalı) 10 260 yüksek bayttan yalnızca 240'ını Türkçe bulduğu için **windows-1252** seçerdi; UTF-8 satırların hepsi "Ä°htiyaÃ§" çıkardı (eski kod Python'da aynı kuralla benzetildi, cihazda eski APK ile denenmedi).
2. **Çift kodlama:** UTF-8 metin bir kez windows-1252 sanılıp yeniden UTF-8 kaydedilmiş. Dosya geçerli UTF-8 olduğu için bozuk metin olduğu gibi gösteriliyordu.

**Düzeltme** (yalnızca `SubtitleCharset.kt` + yeni saf yardımcı `SubtitleTextRepair.kt`; `SubtitleLoader` çağrısı aynı):

- BOM/UTF-16 aynı. Katı UTF-8 tutmazsa: yüksek baytlı dizilerin ≥ %90'ı (en az 5) geçerli çok baytlı UTF-8 ise satır satır çözülür, bozuk satırlar mevcut eski kod sayfası kuralıyla (bozuk satırların birleşik baytları ve dil ipucuyla). Aksi halde eski davranış.
- UTF-8 çıkan metinde (BOM'lu, katı ya da karışık) çift kodlama örüntüleri (`Ã§ Ã¶ Ã¼ Ä± Ä° ÅŸ Åž ÄŸ Äž Ã‡ Ã– Ãœ`) en az 5 ve gerçek Türkçe harflerden sıksa her satır windows-1252'ye (Latin-1 denetim karakterleri dahil) geri çevrilip UTF-8 çözülür; çözülemeyen satır olduğu gibi kalır; örüntü sayısı azalmazsa hiçbir şey değişmez. Fransızca/Almanca dokunulmaz.
- Günlük: `PlayMatch altyazı kodlaması=utf8|utf8-karisik|onarildi|<kod sayfası>` (adres/metin yok).

**Cihazda (LDPlayer, sahte addon akışının dört Türkçe harici altyazısı, Kaynak ve altyazı panelinden tek tek seçildi):**

| Dosya | Günlük | Ekran |
|---|---|---|
| 1 temiz UTF-8 | `altyazı kodlaması=utf8` | `altyazi-kodlama/1-utf8.png` |
| 2 temiz windows-1254 | `altyazı kodlaması=windows-1254` | `altyazi-kodlama/2-windows-1254.png` |
| 3 UTF-8 + her 10. replik windows-1254 | `altyazı kodlaması=utf8-karisik` | `altyazi-kodlama/3-utf8-karisik-1254-satiri.png` (windows-1254 replik ekranda) |
| 4 tamamen çift kodlanmış | `altyazı kodlaması=onarildi` | `altyazi-kodlama/4-cift-kodlama-onarildi.png` |

Dördünde de "İhtiyaç sahibi çocuklara destek olmak için kilisemizde bir görevdeydi..." ve "Şu ağaç, Ölü Ürün: ığdır, ŞEKER, Çağ." doğru görünüyor. Kayıt `altyazi-kodlama/logcat.txt`.

**Birim testleri:** mevcut `SubtitleCharsetTest` (10) **değiştirilmeden** geçiyor; yeni `SubtitleCharsetRepairTest` (11): temiz UTF-8 TR, temiz windows-1254, tek windows-1254 satırlı UTF-8 (ipucusuz/tur/eng), tamamen çift kodlanmış (istenen cümle), Latin-1 üzerinden çift kodlama, onarım eşikleri ve onarılamayan satır, Fransızca + Almanca UTF-8/windows-1252, Kiril windows-1251, BOM'lu UTF-8, UTF-16LE (BOM'lu/BOM'suz), BOM'lu çift kodlama, geçerli/geçersiz dizi sayımı.

**Doğrulanamayanlar:** bildirilen gerçek bozuk dosya elimde yok; düzeltme ürettiğim test dosyalarıyla doğrulandı.

## Altyazı görünümü

**İstek:** boyut videonun yüksekliğine değil ekranın kısa kenarına göre; taşma olmasın; yeni "Çok büyük" boyutu; "Kalın" belirgin; "Tümü büyük harf" (Türkçe kurallarıyla).

**Neden (kod incelemesi):** `SubtitleView` boyutu kesir olarak verildiğinde Media3 kesri **altyazı alanının (video yüzeyinin) yüksekliğiyle** çarpar. Geniş (2.35:1) videoda yazı küçülüyor, dikey ekranda video şeridi kısa olduğu için minicik kalıyordu. "Kalın" yalnızca `Typeface.BOLD` idi; Roboto'da fark az görünüyordu.

**Değişiklikler:**

- `data/settings/SubtitleSizing.kt` (Android'siz): piksel boyutu = min(kesir × pencerenin kısa kenarı, alan yüksekliği × 0,12, alan genişliği / 14). Alan bilinmiyorsa 0 (Media3 varsayılanı), pencere bilinmiyorsa eski davranış (kesir × alan yüksekliği). `SubtitleLook`: kalın = ağırlık 900 (Android 9+) + kenar çizgisi; kalın kapalıyken eskisiyle aynı.
- `SubtitleSize` enum'una sona `Huge` (0,1125; ExtraLarge'dan %25 büyük) eklendi; kayıtlı eski adlar aynen okunur. Türkçede eski "Çok büyük" (ExtraLarge) **"Daha büyük"** oldu, "Çok büyük" yeni boyutun adı. İngilizce "Huge".
- `data/subtitle/SubtitleTextCase.kt` (Android'siz): Türkçe yerel ayarlı büyük harf, karakter başına (uzunluk korunur, böylece biçim aralıkları kaymaz). `SubtitleStyle.allCaps` (DataStore `subtitle_all_caps`, varsayılan kapalı).
- `ui/player/SubtitleStyling.kt`: düzen değiştikçe piksel boyutunu yeniden hesaplar (`setFixedTextSize`); harici satırlar `SubtitleStyling.show` ile, videonun içindeki satırlar `Player.Listener.onCues` kancasıyla büyük harfe çevrilir (aralıklar kopyalanır). Görünüm başına durum `WeakHashMap`'te. `PlayerScreen.kt`'de yalnızca bir satır (`setCues` → `SubtitleStyling.show`), mantık eklenmedi. PiP penceresi de aynı stili kullanır.
- Ayarlar > Oynatıcı > altyazı görünümü, oynatıcıdaki Görünüm penceresi ve önizleme: "Çok büyük" çipi + "Tümü büyük harf" anahtarı (TR + EN).

**Cihazda (LDPlayer 1600×900; ekran görüntüleri `altyazi-gorunum/`):**

| Durum | Sonuç | Ekran |
|---|---|---|
| Oynatıcı Görünüm penceresi | 5 boyut, Kalın, İtalik, Tümü büyük harf | `oynatici-gorunum-menusu.png`, `oynatici-gorunum-kalin-buyukharf-onizleme.png`, `oynatici-gorunum-kapali.png` |
| Videonun içindeki altyazı (sahte sunucu, gömülü `tur` SRT) | normal; Kalın + Tümü büyük harf: "[GÖMÜLÜ] İSTANBUL'A GİDİYORUM, ILIK BİR GÜN." | `gomulu-normal.png`, `gomulu-kalin-tumu-buyuk-harf.png` |
| Joker (harici TR altyazı), 5 boyut | boyutlar sırayla büyüyor, satırlar ekrana sığıyor | `joker-boyut-1-kucuk.png` … `joker-boyut-5-cok-buyuk.png` |
| Joker, Kalın + Tümü büyük harf | harici altyazıda da Türkçe büyük harf | `joker-yatay-kalin-tumu-buyuk.png` |
| Joker, dikey tam ekran | boyut kısa kenara göre, uzun satır kayıyor | `joker-dikey-normal.png`, `joker-dikey-normal-satir-kaydirma.png` |
| Criminal Minds, 1694×720 (2,35:1) kaynak | 16:9'la aynı yazı boyu, iki satır sığıyor | `criminal-minds-yatay-normal.png`, `criminal-minds-yatay-iki-satir.png` |
| PiP (487×207 px pencere) | altyazı pencereyle küçülüyor; büyütünce normal | `pip-normal-kirpilmis.png`, `pip-tam-ekran.png` |
| Ayarlar, yalnızca D-pad | Küçük → … → Kalın → İtalik → Tümü büyük harf; Tamam anahtarı değiştiriyor, Sağ ile "Çok büyük" seçiliyor; önizleme taşmıyor | `ayarlar-dpad-tumu-buyuk-harf-acik.png`, `ayarlar-dpad-cok-buyuk-onizleme.png`, `ayarlar-onizleme-cok-buyuk-tumu-buyuk.png` |

Görünüm başına durumun `WeakHashMap`'e taşınmasından sonra gömülü altyazıda Kalın + Tümü büyük harf yeniden denendi, aynı sonuç. Denemelerden sonra ayarlar varsayılana (Normal, kapalı) döndürüldü.

**Birim testleri:** `SubtitleSizingTest` (8: 16:9, sinemaskop, dikey, TV, PiP, bilinmeyen boyut, `Huge` sonda + eski adlar, kalın/çizgi), `SubtitleTextCaseTest` (3: "istanbul'a gidiyorum" → "İSTANBUL'A GİDİYORUM", "ılık" → "ILIK", uzunluk korunur), `SubtitleSettingsTest` (+2: eski boyut adı okunur ve büyük harf varsayılan kapalı; `Huge` + büyük harf kaydedilir).

**Doğrulanamayanlar:** Joker kaynağı (Castle) 2,39:1 değil 1328×720 (~1,84:1) idi; gerçek sinemaskop denemesi Criminal Minds'ın 2,35:1 kaynağıyla yapıldı. Gerçek TV cihazında denenmedi (D-pad LDPlayer'da tuş olaylarıyla). Ayrı bulgu (değiştirilmedi): videonun içindeki altyazılarda yarı saydam arka plan kutusu görünmüyor (önceden de böyleydi).

### Altyazı boyutu (İş 1)

**Sorun:** 1.4.2'nin ilk boyut düzeltmesinde tavan videonun kutusuna (alan yüksekliği × 0,12) bağlıydı. Dikey 1080×2400 telefonda 16:9 video kutusu 608 px olduğu için Büyük, Daha büyük ve Çok büyük aynı 73 px'te kalıyordu (üç boyut tek boyut). 2,39:1 videoda yatayda da Daha büyük ile Çok büyük aynıydı (80,3 px).

**Değişiklikler:**

- `data/settings/SubtitleSizing.kt` (Android'siz): taban = kesir × pencerenin kısa kenarı (eskisiyle aynı). Tavan artık boyuta göre kademeli: en büyük boyutun tavanı min(alan yüksekliği × 0,12, alan genişliği / (22 × 0,5)), her küçük boyutun tavanı bir öncekinin 1/1,125'i. Böylece tavana takılan boyutlar da en az %12,5 arayla büyür. Satır başına en az karakter 28 → 22 (satırlar sarılır, taşmaz).
- Yeni `SubtitleArea.bounds` (Android'siz): altyazı alanı videonun kutusudur; videonun altındaki siyah boşluk kontrol bandından (140 dp) büyükse alan ekranın altından 140 dp yukarıya kadar uzar (zaman çizelgesi ve düğmelerin üstünde kalır). Ekranın dışına taşmaz.
- Yeni `ui/player/SubtitleAreaLayout.kt`: `SubtitleView`'ı video çerçevesinden `PlayerView`'ın üst katmanına (`overlayFrameLayout`) taşır ve düzen değiştikçe alanı `SubtitleArea.bounds` ile yerleştirir. `SubtitleStyling` boyutu bu alana göre hesaplar; debug'da `PlaySubs` "boyut: … px=… pencere=… alan=…" yazar (adres/yol yok). `PlayerScreen.kt`'ye dokunulmadı.

**Boyut tablosu (px; Küçük / Normal / Büyük / Daha büyük / Çok büyük):**

| Düzen | Önce | Sonra |
|---|---|---|
| Yatay 16:9, 1920×1080 | 43,2 / 57,6 / 75,6 / 97,2 / 121,5 | aynı |
| Yatay 16:9, LDPlayer 1600×900 | 36 / 48 / 63 / 81 / 101,3 | aynı (cihazda ölçüldü) |
| TV 1080p | 43,2 / 57,6 / 75,6 / 97,2 / 121,5 | aynı |
| Yatay 2,39:1, 1600×900 (alan 1600×669, siyah bant kontrol bandından küçük) | 36 / 48 / 63 / 80,3 / 80,3 | 36 / 48 / 63 / **71,4** / 80,3 |
| Yatay 2,39:1, telefon 2400×1080 | — | 43,2 / 57,6 / 75,6 / 97,2 / 120,5 |
| Dikey 16:9, 1080×2400 | 43,2 / 57,6 / 73 / 73 / 73 | 43,2 / 57,6 / 75,6 / 87,3 / 98,2 |
| Dikey 2,39:1, 1080×2400 | 43,2 / 57,6 / 73 / 73 / 73 (alan daha da küçük) | 43,2 / 57,6 / 75,6 / 87,3 / 98,2 |
| Dikey LDPlayer 900×1600 | — | 36 / 48 / 63 / 72,7 / 81,8 (cihazda ölçüldü) |

Her düzende ardışık boyutlar en az %12 büyür (`fiveSizesGrowStrictlyByAtLeastTwelvePercentEverywhere`). Yatay 2,39:1'de "Daha büyük" 80,3 → 71,4 px küçüldü: eskiden "Çok büyük"le aynıydı; ikisinin farklı olması için tavanın altında kademelenmesi gerekiyordu.

**Değişen eski test beklentileri (`SubtitleSizingTest`):**

- `portraitPhoneUsesShortEdgeAndIsCapped`: "Çok büyük = 73 px (608 × 0,12)" ve "satıra en az 28 karakter" beklentisi kaldırıldı. Neden: alan artık siyah boşluğa uzuyor (1080×1137), tavan kademeli ve satır başına en az karakter 22. Yerine `portraitLargestSizesNoLongerCollapse` ve `widthCapKeepsAtLeast22CharactersPerLine`.
- `cinemascopeIsNoLongerSmallerThan169`: Normal'in 16:9'la aynı olması beklentisi korunarak tüm düzenleri kapsayan büyüme testine taşındı.
- `landscape169IsUnchangedFromOldBehaviour` ve `tv1080pIsUnchanged`: aynı değerlerle `landscape169AndTvAreUnchangedFromBefore` içinde, beş boyutun hepsi için.
- Yeni: alanın siyah bant küçükken video kalması, ekrana kırpılması, PiP, bilinmeyen ölçü. Toplam 11 test.

**Cihazda (LDPlayer 1600×900; `altyazi-gorunum/boyut-2/`, loglar `boyut-loglari.txt`):** Joker (Ace 1920×1080, harici TR altyazı) ve Criminal Minds S1 B1 (Ace 1920×1080, harici TR altyazı), yatay ve dikey (oynatıcının döndür düğmesi), beş boyut: `joker-yatay-*.png`, `joker-dikey-*.png`, `cm-yatay-*.png`, `cm-dikey-*.png`. Dikeyde altyazı videonun altındaki siyah boşlukta, zaman çizelgesinin üstünde; Çok büyük'te "FBI KUZEYBATI SAHA OFİSİ" iki satıra sarılıyor, taşma yok. `PlaySubs` değerleri tablodaki hesapla birebir.

**Doğrulanamayanlar / gözlemler:** gerçek 2,39:1 kaynakla cihazda bu turda denenmedi (iki içerik de 16:9 kaynak açtı; 2,39:1 değerleri birim testten). PiP bu turda cihazda denenmedi (birim testte küçük kalıyor). Yatay 16:9'da alan tüm ekran olduğu için büyük boyutlar kontroller açıkken zaman çizelgesine binebiliyor; istenen "yatay 16:9 değişmesin" kuralı gereği eskisiyle aynı bırakıldı. Gerçek TV cihazında denenmedi.

### Altyazı otomatik eşitleme (İş 2)

**Değişiklikler:**

- `SubtitleAutoSync.MAX_BINS` 1200 → 1800 (en çok 3 dk dinleme). `SpeechCollector` varsayılanı bu sabiti kullanır; `Coverage` penceresi `MAX_BINS`'ten hesaplandığı için kendiliğinden büyüdü. KDoc'lar (2 dk → 3 dk, ≈10 → ≈15 milyon işlem) ve `subtitle_auto_sync_hint` (TR/EN, yalnızca "2" → "3") güncellendi. Eşiklere (`MIN_SCORE`, `MIN_Z`, `MIN_RATIO`, `EARLY_*`, `RATE_*`) dokunulmadı.
- Yeni `data/subtitle/AutoSyncAlternatives.kt` (Android'siz): son karar `Reject` olunca aynı dinlenen sesle aynı dildeki diğer harici altyazılar denenir: menü sırasıyla en çok 5, açık olan ve aynı adres hariç, gömülü parçalar hariç, dili bilinmeyen altyazıda aday yok, yüklenemeyen atlanır, toplam 8 sn (indirme + hesap). İlk `Apply` seçilir.
- `SubtitleController`: ilk `Apply`'da altyazıya geçilir, eşleme `setSync` ile uygulanıp `subtitle_offset`'e yazılır, bildirim "Daha uyumlu altyazıya geçildi" / "Switched to a better-matching subtitle" (`AutoSyncState.Applied.switched`). "Geri al" önceki altyazıyı, satırlarını ve senkronunu geri getirir; geçilen altyazının kaydı önceki değerine döner. Elle altyazı değişimi, kaynak ve içerik değişimi aramayı iptal eder (mevcut `apply`/`setStream`/`retarget` yolları). Hiçbiri tutmazsa eskisi gibi "Eşitlenemedi, elle ayarlayabilirsin".
- Teşhis (`PlayMatch`, `SubtitlePickLog`): her otomatik/elle seçimde tek satır "altyazı seçimi: kaynak=gömülü|eklenti|internet|dosya|çeviri dil=… sıra=n/N neden=pickSynced|hatırlanan|pickDefault|elle|otomatik-eşitleme"; her aday için "aday n/N kaynak=… sıra=…: karar=… ofset=… skor=… z=… oran=… süre=…ms"; ana sonuç satırına `süre=`. Adres, yol, belirteç ve altyazı metni yazılmaz (birim testte denetlenir).

**Değişen eski test beklentileri:** `SubtitleAutoSyncControllerTest` sahte konuşma 130 sn → 190 sn ve bekleme 130 sn → 190 sn (1800 dilim dolmadan son karar verilmez; beklenen sonuçlar aynı); `SubtitleAutoSyncTest` "uzun filmde süre ve bellek sınırlı" sahte konuşma 150 sn → 200 sn (eski 1500 dilim yeni sınırı doldurmuyordu; `MAX_BINS` ve < 3 sn beklentisi aynı). İki test adındaki "2 dk" → "3 dk". Yeni: `AutoSyncAlternativesTest` (9), `SubtitlePickLogTest` (4), `SubtitleAutoSyncSwitchTest` (3: geçiş + Geri al, aday yoksa değişmez, aday denenirken elle değişim).

**Hesap süresi (LDPlayer, 1800 dilim):** 72, 75, 66, 73 ms (ana altyazı), adaylarda 58, 60 ms; 1500 ms sınırının çok altında.

**Cihazda (LDPlayer, debug; `altyazi-esitleme/`, loglarda sunucu adları `<sunucu>`):**

| Deneme | Sonuç |
|---|---|
| Dallas (2012) S1 B1, Enel, harici TR altyazı (0,0 sn, ekranda uyumlu), 5. dk diyalog | Seçim satırı: `kaynak=eklenti dil=tr sıra=1/8 neden=pickDefault`. 1800 dilim, `karar=Reject ofset=-230 skor=0.143 z=3.8 oran=1.10 satır=38`; aynı dilde 1 aday (internet, sıra 3) denendi: `Reject ofset=630 skor=0.132 z=3.6 oran=1.15`. Ekranda "Eşitlenemedi", hiçbir şey değişmedi (`dallas-1-*`). |
| Dallas, aynı altyazı +5,0 sn kaydırılmış | `Reject ofset=-200 skor=0.123 z=3.7 oran=1.12`: en iyi eşleme kaymayı 5,2 sn geri alıyor (doğru yere 0,2 sn), ama güven eşiklerin altında, **uygulanmadı**; aday yine `Reject` (`dallas-2-*`). Sonra Sıfırla ile 0'a dönüldü. |
| Örümcek-Adam, Dragon (Türkçe dublaj gömülü ses), kaynağın TR altyazısı elle seçildi (`neden=elle`), +5,0 sn | `Reject ofset=50110 hız=0.96 skor=0.171 z=3.7 oran=1.09 satır=7`; aynı dilde başka altyazı yok (0 aday). Dublaj sesi altyazı metninin zamanlarına uymuyor; anlamlı bir deneme değil (`orumcek-dublaj-*`). |
| Örümcek-Adam, SinemaCX (özgün ses, videoya gömülü TR yazı), aynı TR altyazı; 0,0 sn'de videodaki yazıyla birebir (`orumcek-orijinal-0sn-dogru.png`), +5,0 sn | `Reject ofset=-580 skor=0.183 z=3.4 oran=1.17 satır=50`: en iyi eşleme doğru yere 0,58 sn, ama güven eşiklerin altında, **uygulanmadı**; 0 aday (`orumcek-orijinal-*`). Sonra Sıfırla ile 0'a dönüldü. |

**Doğrulanamayanlar:** "+5 sn → ≈ −5 sn (±0,5 sn) uygulanır" beklentisi iki içerikte de **karşılanmadı**: en iyi eşleme doğru bölgede (Dallas −5,2 sn, Örümcek-Adam −5,58 sn) ama skor 0,12–0,18 (< 0,2), z 3,4–3,7 (< 4), oran 1,12–1,17 (< 1,4). Eşikler talimat gereği değiştirilmedi. "Daha uyumlu altyazıya geçildi" yolu cihazda tetiklenemedi (hiçbir aday `Apply` vermedi); yalnızca birim testle doğrulandı. Gerçek seslerde güvenin sentetik testlerdeki aralığın (skor 0,54–1,0) çok altında kalması ayrı bir inceleme konusu (konuşma bandı referansı müzik/efektle karışıyor olabilir; kanıtlanmadı).

### Play bağlantısı (İş 3)

**Değişiklikler:** `data/link/OpenLinkParser.kt` (Android'siz; `OpenLinkParserTest` 14 test: geçerli film/dizi/dizi s-e, s'siz e, e'siz s, filmde s/e yok sayılır, negatif/sıfır/harfli/boş/taşan kimlik, bilinmeyen tür, eksik tmdb, "MOVIE", ek parametre, tekrarlanan parametre, başka şema/host, günlük satırı, olmayan sezon). Manifest'e ayrı intent-filter (`play`/`open`; `add` ve `party` filtrelerine dokunulmadı). `MainActivity.handleLink` → `AppContainer.pendingOpenLink`; `PlayRoot` bildirimdeki Detay yolunun aynı koşuluyla (profil kapısı, PIN, profil kurulumu bitince) `openDetail`. Sezon/bölüm `pendingDetailEpisode` → `ui/detail/LinkTargetEffects.kt` (sezon dizide varsa seçilir; bölüm satırı bir üst satıra kaydırılarak görünür yapılır, kumanda kipinde odaklanır). Yeni gezinti altyapısı yok, `PlayerScreen.kt`'ye dokunulmadı. Belge: `docs/play-baglantilari.md`.

**Cihazda (LDPlayer, debug; `play-baglantisi/`; `am start -a VIEW -d …`):**

| Bağlantı | Uygulama kapalı | Uygulama açık |
|---|---|---|
| `type=movie&tmdb=475557` | Joker Detay'ı, oynatma yok (`joker-kapali.png`) | Joker Detay'ı (`joker-acik.png`) |
| `type=tv&tmdb=4057` | — | Criminal Minds Detay'ı, 1. Sezon (`cm-acik.png`) |
| `type=tv&tmdb=4057&s=3&e=5` | 3. Sezon seçili, 5. bölüm tam görünür (`cm-s3e5-kapali.png`, yukarı kaydırınca `-yukari`, `-sezon` "3. Sezon") | 5. bölüm görünür (`cm-s3e5-acik.png`) |
| `type=tv&tmdb=4057&s=99&e=1` | 1. Sezon (`cm-s99e1-kapali.png`) | 1. Sezon (`cm-s99e1-acik.png`) |
| `type=film&tmdb=abc` | Ana sayfa, normal açılış (`gecersiz-kapali.png`) | Bulunduğu ekranda kalır (`gecersiz-acik.png`) |

Günlük: geçerli bağlantılarda yalnızca `PlayLink open type=movie tmdb=475557` / `type=tv tmdb=4057`; geçersizde `PlayLink open geçersiz bağlantı`. FATAL yok.

**Profil kapısı:** "Son profili hatırla" geçici olarak kapatıldı (`kapi-ayar-kapali.png`), uygulama kapalıyken Joker bağlantısı açıldı: önce profil seçici geldi, Detay açılmadı (`kapi-1-secici.png`); profil seçilince Joker Detay'ı açıldı (`kapi-2-secimden-sonra.png`). Ayar yeniden açıldı (`kapi-ayar-geri-acik.png`).

**Mevcut bağlantılar:** `play://party?code=ABC123` katılma onay penceresi (`party-acik.png`), `play://add?repo=https://example.com/repo.json` ekleme onay penceresi (`add-acik.png`); ikisi de Geri ile kapatıldı, hiçbir şey eklenmedi/katılınmadı.

**Doğrulanamayanlar:** PIN'li profil cihazda denenmedi: geçici PIN'li profil oluşturmak istendi ama LDPlayer'da adb ile metin alanına yazı güvenilir girilmedi (karakterler düştü), profil oluşturulmadan iptal edildi. Bağlantı, seçici ve PIN ekranıyla aynı kapı koşulunu (`gateDecided && !profileGate && !showProfileSetup`) bekler; PIN seçicinin içinde sorulduğu için seçici aşılmadan Detay açılmaz (seçici adımı yukarıda cihazda görüldü). "Son profili hatırla" açıkken uygulama normal açılışta da seçici göstermez; bağlantı bunu değiştirmez. Çocuk profili için Detay'da ayrı bir içerik kısıtlaması yok; bağlantı aynı Detay yolunu kullanır. Kumandada bölüm satırına odak cihazda denenmedi (dokunmatik kipte yalnızca kaydırma yapılır).

## Release (R8) regresyonu

`assembleRelease` (R8 açık) ile derlenen `Play-1.4.1.apk` (sürüm numarası artırılmadı) LDPlayer'a kuruldu; debug extra'ları yayında okunmadığı için her içerik arayüzden açıldı (Ara → Detay → Oynat; Canlı TV → kanal). Her biri 60 sn oynatıldı, sonra Geri.

| İçerik | 60. saniye | Geri | Ekran |
|---|---|---|---|
| Örümcek-Adam (2002) | MoviesDrive 1920×1036, oynuyor (açılış ~25 sn sürdü, 0:35) | Detay | `regresyon/orumcek-60sn.png`, `regresyon/orumcek-geri.png` |
| Joker (2019) | Castle 1328×720, kaldığı yerden, 6:09 | Ara | `regresyon/joker-60sn.png`, `regresyon/joker-geri.png` |
| Criminal Minds S1 B1 | Castle 1694×720, 3:17 | Detay, bölüm satırı odakta | `regresyon/criminal-60sn.png`, `regresyon/criminal-geri.png` |
| BBC News HD (Canlı TV) | canlı yayın görüntüsü | Canlı TV | `regresyon/bbc-60sn.png`, `regresyon/bbc-geri.png` |

**Logcat** (16:00:48–16:10:05, tam kayıt 3223 satır): `FATAL EXCEPTION` 0, `VerifyError` 0, `ANR in` 0, crash tamponu boş; uygulama süreci (pid 18977) baştan sona aynı. Süzülmüş kayıt `regresyon/logcat.txt`.

**Birim testleri:** `testDebugUnitTest` 1751 test, 0 hata (2 atlandı).

**Not:** BBC News HD için ilk dokunuş kartın kenarına denk geldi ve oynatıcı açılmadı; ikinci denemede kanal adına dokunularak açıldı (uygulama hatası değil).

## Release (R8) regresyonu — tur sonu (İş 0–3 sonrası)

`assembleRelease` (R8 açık) ile bu turun son kodundan (`e1f38b5`) derlenen `Play-1.4.1.apk` (sürüm numarası artırılmadı, aynı imza, `install -r`; DEBUGGABLE yok) LDPlayer'a kuruldu. Filmler ve dizi yeni `play://open` bağlantısıyla Detay'a açılıp Oynat'a basıldı (bağlantı release'te de çalıştı); BBC News HD Canlı TV'den açıldı. Her biri 60 sn oynatıldı, sonra Geri.

| İçerik | 60. saniye | Geri | Ekran |
|---|---|---|---|
| Örümcek-Adam (2002) | Imu 1920×1040, Dublajlı (gömülü ses), kaldığı yerden 34:00 | Detay (%28) | `regresyon-son/orumcek-60sn.png`, `-geri.png` |
| Joker (2019) | Imu 1920×1040, Dublajlı (gömülü ses), 9:56 | Detay (%8) | `regresyon-son/joker-60sn.png`, `-geri.png` |
| Criminal Minds S1 B1 (`s=1&e=1`) | Enel 1920×1080, 8:55 | Detay, 1. bölüm görünür (%22) | `regresyon-son/criminal-detay.png`, `-60sn.png`, `-geri.png` |
| BBC News HD (Canlı TV) | canlı yayın görüntüsü | Canlı TV | `regresyon-son/bbc-60sn.png`, `-geri.png` |

**Logcat** (20:42:52–20:48:32, tam kayıt 11 373 satır): `FATAL EXCEPTION` 0, `VerifyError` 0, `ANR in` 0; uygulama süreci (pid 28361) baştan sona aynı. Crash tamponunda tek satır var: pid 28897 `cmd` (adb'nin `am start` için çalıştırdığı sistem aracı) SIGSEGV; Play süreci değil. Süzülmüş kayıt `regresyon-son/logcat.txt` (PlayLink satırları ve iki `ses kararı` satırı; adres yok).

**Not:** Criminal Minds'ta oynarken geç gelen dublaj kaynağına otomatik geçildi (20:46:10, `otomatik-dublaj-gecisi`), 9 sn sonra Türkçe ses olmadığı etiketle kanıtlanınca altyazılı kaynağa dönüldü (`turkce-ses-yok-kanitli-…`); İş 0 ve dublaj ilkesiyle uyumlu, oynatma kesilmedi.

**Birim testleri:** `testDebugUnitTest` 1798 test, 0 hata (2 atlandı).

## Gerçek seste eşitleme

Önceki turda (yukarıda "Altyazı otomatik eşitleme (İş 2)") gerçek seste en iyi tepe doğru yerdeyken güven eşikleri geçilemiyordu. Bu turda önce gerçek ses verisi toplandı, sonra algoritma bu veriyle ayarlandı ve ayrı bir doğrulama kümesinde ölçüldü.

### Veri (Aşama 1)

Debug derlemede `--ez play_autosync_full true` ile 1800 dilim (3 dk) dinlenip konuşma dilimleri (sayısal ölçüler) ve altyazı satır zamanları JSON'a döküldü (`AutoSyncDump`; altyazı metni, ham ses, adres, yol yok). 16 kayıt: `esitleme-gercek/veri/` (etiketler `etiketler.json`).

| Kayıt | Ses | Küme | Doğru eşleme | Nasıl bilindi |
|---|---|---|---|---|
| dallas-s1b1-ceviri-a / -b | özgün | ayar / doğrulama | −34,0 / −33,9 sn, hız 25/24 | beş bağımsız ölçü + üç alt pencere aynı yerde (`GroundTruthTest`, `esitleme-gercek/pencereler.txt`); ekran görüntüleri |
| dallas-s1b2-ceviri | özgün | doğrulama | −32,7 sn, 25/24 | aynı yöntem |
| cm-s1b1 / cm-s1b2 | özgün | ayar / doğrulama | −0,05 / −2,4 sn | aynı yöntem |
| power-s1b1 / -20dk / -22dk | özgün | ayar / doğr. / doğr. | −15,1 / −15,1 / −13,4 sn | aynı yöntem; altyazı dosyasında ≈22. dk'da 1,7 sn'lik sıçrama var (öncesi −15,1, sonrası −13,4) |
| power-s1b2 | özgün | doğrulama | −11,95 sn | aynı yöntem |
| orumcek-diyalog / -az-konusma / -aksiyon | özgün (İngilizce ses Parçalar'da görüldü) | ayar / doğr. / doğr. | −0,25 / −0,5 / −0,1 sn | aynı yöntem; aksiyon = Times Square saldırısı |
| joker-1 / joker-2 | özgün | ayar / doğrulama | −0,1 / +7,3 sn | aynı yöntem; joker-2 başka bir altyazı dosyası (Murray şovu sahnesi) |
| dub-1 (Örümcek-Adam, Türkçe ses) / dub-2 (Power, Türkçe dublaj) | dublaj | ayar / doğrulama | yok (uygulanmamalı) | dub-1: Türkçe ses Parçalar'da görüldü; dub-2: İngilizce (özgün zamanlı) altyazıyla; Türkçe altyazı seçilemedi |

**Doğruluk sınırı:** "doğru eşleme" ölçümle tahmindir: aynı kaymayı beş ayrı ses ölçüsü ve üç alt pencere ayrı ayrı veriyor; ekran görüntüleri yalnızca anlamca uyumu (satırın sahneye uyduğunu) gösterir, ±0,5 sn'yi kanıtlamaz.

### Değerlendirme aracı (Aşama 2)

`app/src/test/.../realdata/` (yalnızca `app/build/autosync-eval/calistir` dosyası varsa koşar; normal test koşusunu uzatmaz). Her doğru kayda bilinen bozulmalar uygulanır (0, +2, +5, −3, +20, −40 sn ve 25/23,976 hız); yanlış denemeler: aynı dizinin başka bölümünün altyazısı (0/+5/−3 sn), başka içeriğin altyazısı, dublajlı ses. Karar, denetleyicinin akışıyla verilir (500. dilimden başlayarak her 100 dilimde ara karar, erken bitiş dahil; sonda son karar). Temel çizgi = bu turdan önceki algoritmanın donmuş kopyası (`BaselineAutoSync`). Tam rapor: `esitleme-gercek/degerlendirme-raporu.md`.

**Önce (temel çizgi):**

| Ölçü | Ayarlama | Doğrulama |
|---|---|---|
| Doğru uygulama (±0,5 sn) | 7 / 35 (%20) | 28 / 63 (%44) |
| En iyi tepe doğru yerde (karardan bağımsız) | 28 / 35 (%80) | 54 / 63 (%86) |
| Doğru kayıtta "Eşitlenemedi" | 28 / 35 (%80) | 35 / 63 (%56) |
| Başka bölüm altyazısında yanlış uygulama | 0 / 9 | 0 / 30 |
| Başka içerik altyazısında yanlış uygulama | 0 / 64 | **3 / 111** |
| Dublajlı seste yanlış uygulama | 0 / 4 | 0 / 4 |

**Sonra:**

| Ölçü | Ayarlama | Doğrulama |
|---|---|---|
| Doğru uygulama (±0,5 sn) | 34 / 35 (%97) | **55 / 63 (%87)** |
| En iyi tepe doğru yerde | 35 / 35 (%100) | 63 / 63 (%100) |
| Doğru kayıtta yanlış uygulama | 0 | 0 |
| Doğru kayıtta "Eşitlenemedi" | 1 / 35 (%3) | 8 / 63 (%13) |
| Başka bölüm altyazısında yanlış uygulama | 0 / 9 | 0 / 30 |
| Başka içerik altyazısında yanlış uygulama | 0 / 64 | 0 / 111 |
| Dublajlı seste yanlış uygulama | 0 / 4 | 0 / 4 |

Doğrulamada eşitlenemeyenler: orumcek-az-konusma'nın 7 bozulması (az konuşmalı sahne; tepe doğru ama alt pencere uyumu 1,3–1,5) ve dallas-s1b2'nin 25/23,976 bozulması (hız teyidinden geçemedi). Ayarlamadaki 1: power-s1b1'in 25/23,976 bozulması (aynı neden).

**Dağılımlar (en küçük / ortanca / en büyük), sonra:**

| Küme · durum | z | oran | alt pencere z (2. büyük) |
|---|---|---|---|
| Ayarlama · doğru kayıt (35) | 4,64 / 5,83 / 7,08 | 1,26 / 1,78 / 2,20 | 2,90 / 3,88 / 4,50 |
| Ayarlama · başka içerik (64) | 2,64 / 3,19 / 7,02 | 0,62 / 0,94 / 2,01 | 0,93 / 1,82 / 4,69 |
| Doğrulama · doğru kayıt (63) | 4,56 / 6,25 / 8,54 | 1,27 / 1,78 / 2,38 | 1,27 / 3,92 / 4,94 |
| Doğrulama · başka bölüm (30) | 2,52 / 3,00 / 3,84 | 0,64 / 0,92 / 1,17 | 1,14 / 1,84 / 2,79 |
| Doğrulama · başka içerik (111) | 0 / 3,01 / 4,82 | 0,58 / 0,99 / — | 0 / 1,92 / 3,48 |
| Doğrulama · dublaj (4) | 3,96 / 3,98 / 4,00 | 0,97 / 1,00 / 1,02 | 2,22 / 2,25 / 2,31 |

Ayarlamadaki "başka içerik" en büyükleri (z 7,02, oran 2,01, alt z 4,69) tek bir denemeden: Örümcek-Adam sesi + Power altyazısı, hız 25/24. Bu deneme son kararda doğru kayıtlar kadar güçlü göründüğü için ayrı bir kuralla elendi (aşağıda "1 dışı hız teyidi").

### Değişenler

- **Referans** (`SubtitleAutoSync.speechReference`): tek "konuşma bandı" yerine birleşik ölçü: bant gücü (dB), bant − toplam, hece yayılımı (10 ms alt dilimler), akı; her biri ±20 dilimlik (eskiden ±50) yerel ortalamadan arındırılır, ±12 dB'de kırpılır, standartlaştırılıp ağırlıklanır (`ReferenceWeights` varsayılanı; ağırlık taraması belirgin kazanç göstermediği için eşit ağırlık kaldı). Gerekli ölçüler `SpeechBandMeter`a eklendi (alçak/yüksek bant, 10 ms alt dilimler).
- **Alt pencere uyumu:** dinlenen aralık üç parçaya bölünür; seçilen eşlemenin her parçadaki alt-z'si hesaplanır (`agree`, `partZ` = ikinci büyük).
- **Eşikler** (eski → yeni): `MIN_SCORE` 0,2 → kaldırıldı (gerçek seste doğru eşlemelerin skoru 0,12–0,35, yanlışlarla örtüşüyor); `MIN_Z` 4,0 → 4,5; `MIN_RATIO` 1,4 → 1,0; yeni `MIN_PART_Z` 2,5; erken bitiş: `EARLY_SCORE` 0,3 kaldırıldı, `EARLY_Z` 4,0 → 6,0, `EARLY_RATIO` 1,7 → 1,2, yeni `EARLY_PART_Z` 3,0 (üç parçanın en küçüğü), en az 450 dilim (değişmedi). KDoc'larda gerçek veri aralıkları yazılı.
- **1 dışı hız teyidi** (`AutoSyncRateConfirmation`, Android'siz, 6 birim testi; giriş `SubtitleAutoSync.decide`): 1 dışı hızlı bir "uygula" kararı, son 100 dilim çıkarılmış veriyle de aynı eşlemeyi (pencere ortasında ≤ 0,5 sn) son karar eşiklerinin hepsini geçerek vermeli; değilse ara kararda "bekle", son kararda "eşitlenemedi" (log: `hız_teyidi=yok`). 1 hızındaki kararlar değişmedi. Denetleyici ve aynı dildeki aday araması `decide` kullanır. Hesap süresi yalnızca bu durumda iki katına çıkar.
- **Değişen eski test beklentisi:** `SubtitleAutoSyncTest` "güçlü sonuçta 3 dk beklenmeden erken biter": sahte konuşma 30. dk'dan 90 sn'ye çıkarıldı (eskiden 60 sn). Neden: erken bitiş eşiği sertleşti; eski algoritma gerçek seste 50. sn'de z 8,6 ile yanlış erken uygulama yapmıştı; 60 sn'lik sentetik veri yeni eşiklerde z 4,5–5,9 veriyor ve doğru olarak bekliyor. `SubtitleAutoSyncControllerTest` "erken biter" testi değişmeden geçiyor. Yeni: `AutoSyncRateConfirmationTest` (6), `SubtitleAutoSyncTest` "hız düzeltmeli doğru eşleme teyitten geçer", `AutoSyncDumpTest`, `GroundTruthTest`, gerçek veri testi (`AutoSyncRealDataTest`: üretim algoritmasında yanlış uygulama 0 olmalı).

**Dürüstlük notları:** (1) Doğrulama kümesi tamamen kör kalmadı: `MIN_PART_Z` 3,0 → 2,5 kararı doğrulama sonuçları görüldükten sonra verildi (gerekçe: ayarlama kümesindeki en küçük doğru alt-z 2,9); 1 dışı hız teyidi, yeni eklenen bir doğrulama kaydının (dub-2) ayarlama kaydıyla (orumcek-diyalog) yaptığı yanlış eşleşme görülünce eklendi. Teyidin ilk, daha geniş biçimi (her hızda) doğruluğu ayarlamada %80, doğrulamada %81'e düşürdüğü için yalnızca 1 dışı hızla sınırlandı. (2) Kayıt sayısı az (16 kayıt, 6 içerik); sonuçlar bu içeriklerin dışına genellenmiş sayılmamalı. (3) Videonun gömülü metin altyazısı referans olarak hâlâ kullanılmıyor (Media3 yalnızca ekrana çizerken veriyor).

### Cihazda (Aşama 3; LDPlayer, debug)

Senkronu bilinen altyazı ±0,5/±0,1 düğmeleriyle kaydırıldı, "Otomatik eşitle"ye basıldı, oynatma sürdü (`esitleme-gercek/cihaz/<deneme>/karar.txt`, `bildirim1.jpg`, `sonra.jpg`). Her denemede logcat'te takılma/ANR/FATAL satırı 0.

| İçerik (konum) | Deneme | Karar | Bildirim | Hesap |
|---|---|---|---|---|
| Dallas S1B1 (9,5. dk; etiket −34,0 sn × 25/24) | Sıfırla → 0 | Apply −34,43 sn × 1,0427 (pencerede etiketten ≈0,2 sn) | — | 82 ms |
| | +5 (−29,43) | Apply −34,43 × 1,0427 | "Altyazı -5,0 sn kaydırıldı" | 75 ms |
| | −3 (−37,43) | Apply −34,43 × 1,0427 | "Altyazı +3,0 sn kaydırıldı" | 82 ms |
| | teyitli APK: +5 / −3 | Apply −34,43 × 1,0427 (ikisi de) | | 145 / 156 ms |
| Örümcek-Adam (15. dk, İngilizce ses; etiket ≈ −0,25 sn) | Sıfırla → 0 | Apply +0,01 sn | — | 84 ms |
| | +5 (5,01) | Apply +0,01 sn | "Altyazı -5,0 sn kaydırıldı" | 68 ms |
| | −3 (−2,99) | Apply +0,07 sn | "Altyazı +3,1 sn kaydırıldı" | 75 ms |
| Criminal Minds S1B1 (cihazdaki kaynak; kayma ölçülmüş değil) | Sıfırla → 0 | Apply −1,73 sn (ekranda anlamca uyum) | — | 58 ms |
| | +5 (3,27) | Apply −1,73 sn | | 53 ms |
| | −3 (−4,73) | Apply −1,74 sn | | 49 ms |
| Power S1B1 (20. dk; etiket −15,1 sn) | +5 (−10,1) | Apply −15,09 sn | "Altyazı -5,0 sn kaydırıldı" | 42 ms |
| Power S1B1 (10. dk) | 0 | **Reject** (tepe −15,07 doğru, z 4,3) | Eşitlenemedi | |
| | −3 (−18,09) | **Reject** (tepe −15,09 doğru, z 3,4) | Eşitlenemedi | |
| Power S1B1 (20,5. dk) | −3 (−18,09) | Apply −13,41 sn (z 6,8) | "Altyazı +4,7 sn kaydırıldı" | 79 ms |
| Dallas S1B1 + S1B2'nin satır zamanları (yanlış bölüm, dosyadan, dil `tr`) | 0 | Reject (z 3,5, uyum 0/3) → aynı dilde 1 aday: otomatik çeviri, Apply −34,43 × 1,0427 (uyum 3/3) | "Daha uyumlu altyazıya geçildi" | 87 + 149 ms |
| Aynı yanlış bölüm dosyası, dil bilinmiyor (aday yok) | 0 | Reject (z 3,0, uyum 0/3) | Eşitlenemedi | 83 ms |
| Power S1B1 Türkçe dublaj + özgün zamanlı altyazı | 0 | Reject (z 2,7) | Eşitlenemedi | 76 ms |

Power 20,5. dk sonucu: pencere altyazı dosyasındaki 1,7 sn'lik sıçramanın (≈22. dk) üstünde; bu konumda doğru değer −13,4 sn (kayıt `power-s1b1-22dk`), yani düzeltme doğru, ama "−3 sn'yi geri al" beklentisiyle bildirilen kayma +4,7 sn'dir.

**Karşılanmayan:** Power 10. dk'da 0 ve −3 sn denemeleri "Eşitlenemedi" verdi (tepe doğru yerde, güven eşiğin altında). Criminal Minds'ta cihazdaki kaynağın gerçek kayması ölçülmedi; üç denemenin aynı değere (±10 ms) dönmesi ve ekrandaki anlamca uyum dışında kanıt yok. 1800 dilimlik hesap süresi 42–156 ms (sınır 1500 ms).

## Altyazı ve kontroller (İş 2)

**Sorun:** "Çok büyük" altyazı yatay 16:9'da kontroller açıkken alt düğme ve ilerleme çubuğunun arkasında kalıyordu (`altyazi-gorunum/kontroller/once-yatay-kontroller-acik.jpg`).

**Değişiklik:** `SubtitleArea.liftPx(area, viewHeight, reserveBottomPx, controlsVisible)` (Android'siz; `SubtitleSizingTest`e 4 test: yatay 16:9'da bandın üstüne çıkar, yazı boyu değişmez, dikeyde zaten bandın üstündeyse kaydırılmaz, sınırlar/bilinmeyen boyutlar). `SubtitleAreaLayout` altyazı görünümünü yalnızca `translationY` ile kaydırır; `PlayerScreen.kt`'de mantık yok, tek satır kontrollerin görünürlüğünü iletir.

**Cihazda** (LDPlayer 1600×900, Criminal Minds 1920×1080, "Çok büyük"; altyazı alt kenarı ekran görüntüsünden ölçüldü):

| Durum | Altyazı alt kenarı (y) | Ekran |
|---|---|---|
| Yatay 16:9, kontroller kapalı | 806 | `yatay-16x9-kontroller-kapali.jpg` |
| Yatay 16:9, kontroller açık | 589 (ilerleme çubuğu y≈771, düğmeler y≈868) | `yatay-16x9-kontroller-acik.jpg` |
| Dikey, kontroller kapalı | 1299 | `dikey-kontroller-kapali.jpg` |
| Dikey, kontroller açık | 1299 (değişmedi; altyazı zaten bandın üstünde) | `dikey-kontroller-acik.jpg` |

Ayrıca Power (yatay) kontroller açık: `sonra-yatay-kontroller-acik-power.jpg`. Kontroller kapanınca altyazı yerine döner; yazı boyu her iki durumda aynı.

## Release (R8) regresyonu — eşitleme turu

Bu turun son kodundan (`6289f8b`) `assembleRelease` (R8 açık) ile `Play-1.4.1.apk` (sürüm artırılmadı, `pm install -r`, DEBUGGABLE yok). Filmler ve dizi `play://open` ile Detay'a açılıp Oynat'a (dizide 1. bölüm satırına) basıldı; BBC News HD Canlı TV'den açıldı. Her biri 60 sn, sonra Geri (`regresyon-esitleme/`).

| İçerik | 60. saniye | Geri |
|---|---|---|
| Örümcek-Adam (2002) | oynuyor, kaldığı yerden (%16 → %17) | Detay |
| Joker (2019) | oynuyor (%87) | Detay |
| Criminal Minds S1 B1 | oynuyor (%18 → %21) | Detay, bölüm listesi |
| BBC News HD (Canlı TV) | canlı yayın | Canlı TV |

**Logcat** (20:44:57–20:51:09, 2905 satır): `FATAL EXCEPTION` 0, `VerifyError` 0, `ANR in` 0, crash tamponu boş; Play süreci (pid 5223) baştan sona aynı. Süzülmüş kayıt `regresyon-esitleme/logcat.txt` (sunucu adları `<sunucu>`). Criminal Minds'ta önceki regresyondaki gibi geç gelen dublaja geçilip Türkçe ses olmadığı etiketle kanıtlanınca altyazılı kaynağa dönüldü; oynatma kesilmedi.

**Birim testleri:** `testDebugUnitTest` 1814 test, 0 hata (2 atlandı; gerçek veri değerlendirmesi dahil).

## Otomatik eşitleme: yanlış uygulama riski (İş 1, Kullanıcı kararı 2026-12-21)

**Sorun (bağımsız inceleme):** gerçek veride (`esitleme-gercek/veri/`) yanlış altyazının çapraz testinde 1760 denemenin 17'si (%1) "uygulandı"; bunların bir kısmı dublajlı sesle. Ana eşikler (z 4,5, alt-z 2,5, oran 1,0) değiştirilmedi.

**Değişiklikler:**
- **Dublajlı seste otomatik eşitleme yok** (`data/subtitle/AutoSyncAudioRules.kt`, Android'siz, `AutoSyncAudioRulesTest` 5 test): çalan kaynak dublajlı işaretliyse (`PlayableStream.dubbed`) ya da seçili ses parçası Türkçe ve TMDB özgün dili biliniyor ve Türkçe değilse "Otomatik eşitle" başlatılmaz; Senkron panelinde "Dublajlı seste otomatik eşitleme yapılamaz, elle ayarlayabilirsin" / "Auto sync isn't available for dubbed audio; you can adjust it manually". Özgün dil bilinmiyorsa yalnızca kaynağın dublaj işaretine bakılır; Türkçe yapımda (özgün dil `tr`) Türkçe ses eşitlenir. Özgün dil TMDB ayrıntısındaki `original_language` (`MediaDetail.originalLanguage`; DB değişmedi), oyuncu oturumunda zaten istenen ayrıntıdan okunur (2 sn'de gelmezse bilinmiyor). Günlük: `altyazı otomatik eşitleme başlatılmadı: dublajlı ses neden=DubbedSource|TurkishAudioForeignOriginal`.
- **"Başka altyazıya geç" için sıkı eşik** (`AutoSyncAlternatives.acceptsCandidate`; `AutoSyncAlternativesTest` 3 yeni test): aday altyazı ancak karar "uygula" (1 dışı hız teyidi dahil) VE z ≥ 6,0 VE alt-z ≥ 3,5 VE oran ≥ 1,5 ise seçilir. Açık altyazının kendi kararı aynı eşiklerle kalır. Aday günlük satırına `aday_eşiği=geçti|geçmedi` eklendi.

**Bağımsız yöntemle kalıcı değerlendirme** (`realdata/AutoSyncCrossEvaluation.kt`, `AutoSyncCrossEvaluationTest`; yalnızca `app/build/autosync-eval/calistir` varsa koşar, 69 sn). Karar cihazdaki gibi her 100 dilimde, son dilimde `final=true`. Tam rapor: `esitleme-gercek/capraz-degerlendirme.md`. Yöntem bağımsız incelemenin sayılarını birebir tekrarlıyor (a: 72/0/12; b: 1760 deneme, 17 yanlış; verilen dört örnek, ör. ses=dub-2 altyazı=joker-1 z=6.2 altz=4.3 oran=1.55 hız=1.0417, aynı değerlerle).

(a) Doğru altyazı, ham dosya ek kaymayla (Dallas'ta 25/24 hız korunur):

| Kayma | 0 | +2 | +5 | −3 | +20 | −40 | Toplam |
|---|---|---|---|---|---|---|---|
| Doğru (±0,5 sn) | 12/14 | 12/14 | 12/14 | 12/14 | 12/14 | 12/14 | **72/84 (%86)** |
| Yanlış | 0 | 0 | 0 | 0 | 0 | 0 | **0** |
| Eşitlenemedi | 2 | 2 | 2 | 2 | 2 | 2 | 12 (dallas-s1b2-ceviri 6, orumcek-az-konusma 6) |

(b) Yanlış altyazı çapraz testi, açık altyazı yolu (mevcut eşikler; altyazı dosyası farklı her kayıt × 8 bölge):

| Ses | Deneme | Yanlış uygulama |
|---|---|---|
| Özgün ses | 1544 | 10 (%0,65) |
| Dublajlı ses (dub-1, dub-2) | 216 | 7 (%3,24) |
| Toplam | 1760 | 17 (%0,97) |

Dublajlı sesler artık hiç başlatılmadığı için cihazda kalan risk özgün seste 10/1544 (%0,65). Not: bağımsız incelemede dublaj sayısı 8 yazıyordu; burada "sesi dublaj olan kayıt" sayıldığında 7 (dublaj kaydının altyazısıyla yapılan 2 deneme daha var: joker-1 + dub-2 altyazısı, dallas-s1b1-ceviri-a + dub-2 altyazısı; ikisi özgün ses satırında).

(c) Aynı çapraz deneme, "başka altyazıya geç" yolu (denetleyicideki gibi tüm sesle tek son karar):

| Ses | Deneme | Eski koşulla seçilen | Yeni eşiklerle seçilen |
|---|---|---|---|
| Özgün ses | 1544 | 10 | **0** |
| Dublajlı ses | 216 | 7 | 1 (dub-2 + joker-1, z 6,2 / alt-z 4,3 / oran 1,55; dublaj kapısı bunu zaten başlatmaz) |

Beklentiler tuttu: (a) ≥ %80 doğru ve 0 yanlış; (c) dublajlı ses hariç 0. Algoritmanın eşikleri değiştirilmedi.

**Cihazda (LDPlayer, debug; `esitleme-gercek/kanit-2/`):**

| İçerik | Ses / altyazı | "Otomatik eşitle" | Sonuç |
|---|---|---|---|
| Power S01E01 (TMDB 54650) | DiziYou dublajlı (otomatik dublaj geçişiyle), OpenSubtitles Türkçe (elle seçildi, `dil=tr neden=elle`) | `başlatılmadı: dublajlı ses neden=DubbedSource` | Panelde yeni ileti, senkron 0,0 sn kaldı, 8 sn sonra da değişmedi; "başladı" satırı 0 (`power-dublaj-*.png`, `power-dublaj-karar.txt`) |
| Dallas S01E01 (TMDB 40, özgün dil en), 9,5. dk | Urouge (özgün ses), Türkçe (otomatik çeviri; kayıtlı senkron Sıfırla ile 0'a alındı) | başladı → 3 dk sonra `karar=Apply ofset=-34440 hız=1.04271 z=6.8 oran=2.05 altz=4.2` | "Altyazı -0,4 sn kaydırıldı ve hızı ayarlandı" + Geri al; değer önceki turdaki cihaz sonucuyla (−34,43 × 1,0427) aynı (`dallas-*.png`, `dallas-karar.txt`) |

İki oturumda logcat'te FATAL/ANR/VerifyError 0.

**Doğrulanamayanlar:** "Türkçe ses + özgün dil yabancı" dalı (etiketli Türkçe ses parçası olan özgün kaynak) cihazda denenmedi; yalnızca birim testli (Power'daki dublaj kaynağının parçası etiketsiz, kapıyı kaynak işareti kapattı). Dallas'taki Türkçe altyazı gerçek bir Türkçe dosya değil, cihazdaki otomatik çeviriydi (önceki turdaki kayıtlarla aynı). Cihazda "başka altyazıya geç" yolu tetiklenmedi (yeni eşikler yalnızca birim test ve çapraz değerlendirmeyle ölçüldü). Kayıt sayısı az (16 kayıt, 6 içerik).

## Eklenti güncellemeleri (İş 2, 2026-12-21)

Kod: `data/plugin/PluginUpdateRules.kt` (ortak kural, Android'siz, birim testli), `PluginRepository.checkForUpdates/applyUpdate` (Nuvio), `CsRepository.checkForUpdates/applyUpdate` + `CsDexStore.replace` (CloudStream), `ui/addons/PluginUpdateViewModel.kt`, `PluginUpdateDialogs.kt`, `AppRestart.kt`. Kanıt `eklenti-guncelleme/`.

**Kural:** değişen = sürüm arttı **ya da** depo özeti (Nuvio `sha256`/`fileHash`/`hash`, CloudStream `fileHash`) yerel sha256'dan farklı; sürüm geriye gittiyse güncelleme yok; eklenen = yeni kimlik (CloudStream'de internalName), kalkan = artık listede yok (silinir). Nuvio'da özet yok ve sürüm aynıysa kazıyıcı dosyası **denetimde** indirilip özeti karşılaştırılır (indirilen kod uygulamada yeniden kullanılır); bu yüzden "Güncel" sonucu da dosyaları indirir. Açık/kapalı korunur; yeniler `RepoInstallPolicy`'ye uyar; yeni alt depolar onay kuyruğuna gider (`SubRepoOwnershipRules` aynen); TraktSync kara listesine dokunulmadı. CloudStream'de bir eklenti listesi indirilemezse o turda kaldırma hesaplanmaz; hepsi indirilemezse depo denetlenemedi sayılır.

**Güvenli değiştirme:** yeni `.cs3` geçici kimliğe indirilir, sha256 doğrulanır, sonra `CsDexStore.replace` eski dosyaları `.bak`'a çekip yenileri taşır; bir adım tutmazsa eskiler geri konur, geçici dosyalar silinir. Nuvio'da manifest özetine uymayan dosya yazılmaz. `APIHolder` çalışırken değiştirilmez; CloudStream kodu değiştiyse "Eklentiler güncellendi. Değişikliklerin geçerli olması için Play yeniden başlatılmalı." penceresi (Şimdi yeniden başlat / Sonra). Yalnızca eklenen/kaldırılan ya da Nuvio değişikliğinde pencere çıkmaz (yeni kod bir sonraki çalıştırmada zaten okunur).

**Birim testleri:** `PluginUpdateRulesTest` 10 (sürüm arttı; aynı sürüm farklı özet; aynı sürüm aynı özet; sürüm düştü; özet yok aynı sürüm; eklenen/kalkan; açık/kapalı korunur; başarısız indirmede eski kod; ad kısaltma), `PluginRepositoryTest` +3 (aynı sürüm değişen dosya, manifest özeti + bozuk dosya, denetlenemeyen dosya), `CsRepositoryUpdateTest` 5 (gerçek `.cs3` ZIP + sahte sunucu: değişen/eklenen/kalkan + açık/kapalı, bozuk indirmede eski dosya ve kayıt + geçici dosya kalmaz, liste indirilemezse kaldırma yok, alt depo onaya, tek dosyalı depo). Tüm takım: **1841 test, 0 hata, 5 atlanan**.

**Cihaz (LDPlayer, debug, yerel sahte depo sunucusu + `adb reverse`, `--ei play_test_repo_port 8765`):** test eklentileri d8 ile derlenmiş gerçek `.cs3` dosyaları (`BasePlugin` + `MainAPI`, yüklenince `PlayTestCs … kod=<sürüm> yüklendi` yazar; DEX özetleri `test-cs3-dex-ozetleri.txt`) ve gerçek JS kazıyıcılar. Cihazdaki dosyalar `run-as` ile sha256'larıyla okundu.

| Senaryo | Nuvio | CloudStream | Kanıt |
|---|---|---|---|
| (i) aynı sürüm, değişen dosya | denetim `değişen=1` (manifestte özet yok → dosya indirildi), uygulandı: `406.js` kod n1-v1 → n1-v1-fix; ikinci kazıyıcıya dokunulmadı | denetim `değişen=1` (fileHash farklı); kumandayla Güncelle; DEX 9b28585b36f0 → eb3f2f04e6c2 (a-v1fix), `-r--------`, `.bak` 0; yeniden başlatma penceresi → "Şimdi yeniden başlat": pid 9790 → 11192, açılış ekranı, "İzlemeye devam et" yerinde, logcat `PlayTestA kod=v1-fix yüklendi` | `i-*.png`, `logcat-i.txt` |
| (ii) sürüm arttı | 1.0.0 → 1.1.0, kod n1-v2 | 1 → 2, DEX fc7500cfc3f3 (a-v2); pencerede "Sonra": pid aynı (11467); uygulama yeniden açılınca `PlayTestA kod=v2 yüklendi` | `ii-*.png`, `logcat-ii.txt` |
| (iii) değişiklik yok | "Her şey güncel." | "Her şey güncel." | `iii-*.png`, `logcat-iii.txt` |
| (iv) eklendi/kaldırıldı | N3 yeni, N2 kalktı (dosyası silindi) | PlayTestC yeni (DEX 9504043e03ed), PlayTestB kalktı (404.dex silindi); DEX değişmediği için yeniden başlatma istenmedi | `iv-*.png`, `logcat-iv.txt` |
| (v) bozuk dosya (özet tutmuyor) | 1.2.0 listelendi, uygulamada atlandı; `406.js` n1-v2 kaldı | sürüm 3 listelendi, `sha-256 uyuşmazlığı` → `atlandı: PlayTestA … (eski kod kaldı)`; DEX fc7500cfc3f3 kaldı, `.bak`/geçici dosya yok; ileti "1 eklenti güncellenemedi (indirilemedi ya da doğrulanamadı), eski sürümü kaldı." | `v-*.png`, `logcat-v.txt` |
| Hata: manifest 404 / liste yok | "Eklentinin sunucusu hata verdi (HTTP 404)…", `denetlenemedi: … neden=Http` | `denetlenemedi: … neden=Network`, çökme yok | `hata-*.png`, `logcat-hata.txt` |

Kumanda: güncelleme penceresinde odak halkası depo bloğu → Vazgeç → Güncelle; Tamam uyguladı. Yeniden başlatma penceresinde Sağ + Tamam "Şimdi yeniden başlat". Başlıkta Sağ ile "Tümünü denetle"ye gidilip Tamam'la çalıştırıldı (`gercek-tumunu-denetle-odakta.png`). Günlük (`PlayUpdate`) yalnızca depo/eklenti adı ve sayı yazar; CloudStream indirme günlüklerinden sunucu adı ve hata metni çıkarıldı. Kanıt dosyalarında adres yok.

Sonunda test depoları arayüzden kaldırıldı (cihazda `PlayTest` içeren eklenti dosyası 0), sahte sunucu durduruldu, `adb reverse --remove-all`.

**Gerçek depolarda "Tümünü denetle" (Güncelle'ye basılmadı, pencere Geri ile kapatıldı):** 6 depo (Nuvio 5, CloudStream 1) ~15 sn'de denetlendi, denetlenemeyen 0. Güncelleme olan 4 depo, toplam 84 eklenti değişikliği: All-in-One-Nuvio · Nuvio yeni 1; izlelan · Nuvio değişen 32, yeni 12, kalkan 8; BigBullApp · Nuvio değişen 13; BigBullApp · CloudStream değişen 14, yeni 4. DiziBOX TV ve HDFilmCehennemi güncel. Pencerede aynı adlı depolar karışmasın diye ada tür eklendi (`gercek-tumunu-denetle-sonuc.png`, `logcat-gercek-tumunu-denetle.txt`); ikinci ve üçüncü çalıştırmada sonuç aynı, `güncelleme:` satırı 0.

**Release (R8) regresyonu:** `Play-1.4.1.apk` (sürüm artırılmadı) `pm install -r`; her içerik 60 sn, sonra Geri. Örümcek-Adam (2002) oynuyor (`orumcek-60sn.png`), Joker (2019) oynuyor, Criminal Minds S1 B1 oynuyor, BBC News HD (Canlı TV, arayüzden) canlı yayın. Logcat 23:04:52–23:11:10, 11 732 satır: `FATAL EXCEPTION` 0, `VerifyError` 0, `ANR in` 0, crash tamponu boş; süreç (pid 14922) baştan sona aynı (`eklenti-guncelleme/regresyon/`).

**Doğrulanamayanlar:** İngilizce arayüz cihazda görülmedi (bu Android sürümünde uygulama dili komutla değiştirilemedi; metinler yalnızca `StringResourcesTest` ile denetli). Gerçek depolarda Güncelle uygulanmadı (talimat gereği). Yeniden başlatma sırasında süren bir indirme (Faz 4/B) varsa süreç kapanınca kesilir ve açılışta kaldığı yerden sürer; bu durum denenmedi. Alt depo bulunan bir gerçek CloudStream deposunda güncelleme denenmedi (yalnızca birim test). Manifest özeti olan gerçek Nuvio deposu görülmedi; manifest özeti yolu yalnızca birim testli.


## Yayın (2026-12-22)

**Sürüm:** versionCode 54, versionName 1.4.2. PR #13 (`ozellik/1.4.2` → `main`) birleştirme commit'i `f14a751`; ağacı `ozellik/1.4.2`'nin son commit'i `110f0e6` ile aynı (`git diff` boş). Açıklamalı etiket `v1.4.2` → `f14a751`.

**Release:** https://github.com/liberta09/Play/releases/tag/v1.4.2 — başlık "Play 1.4.2", taslak değil, ön sürüm değil; notlar CHANGELOG'un 1.4.2 bölümü (TR+EN); varlıklar `Play-1.4.2.apk` (68 122 468 bayt) ve `Play-1.4.2-SHA256.txt`.

**SHA-256:** `47da1411f53bf9336e7f5539363cdc0531958388e2795aafe5ec95a84dba525a`. APK ve özet dosyası release adresinden yeniden indirildi; indirilen APK'nın özeti dosyadakiyle aynı (`sha256sum -c` OK). `releases/latest` → `tag_name` `v1.4.2`.

### Yayın öncesi regresyon (ana LDPlayer, release APK)

`Play-1.4.2.apk` `install -r` ile kuruldu: versionCode 54, versionName 1.4.2, DEBUGGABLE yok. Açılışta "Neler yeni" 1.4.2 maddeleriyle açıldı (`yayin/neler-yeni.png`). Filmler ve dizi `play://open` ile Detay'a açılıp Oynat'a basıldı; BBC News HD Canlı TV'den açıldı. Her biri ~60 sn, sonra Geri.

| İçerik | 60. saniye | Geri | Ekran |
|---|---|---|---|
| Örümcek-Adam (2002) | oynuyor | Detay (%2) | `yayin/orumcek-60sn.png`, `-geri.png` |
| Joker (2019) | Imu 1920×1040, Dublajlı (gömülü ses), 2:06 | Detay (%2) | `yayin/joker-60sn.png`, `-geri.png` |
| Criminal Minds S1 B1 | Enel 1920×1080, 1:51 | Detay, 1. bölüm %5 | `yayin/criminal-detay.png`, `-60sn.png`, `-geri.png` |
| BBC News HD (Canlı TV) | canlı yayın, 960×540 | Canlı TV | `yayin/bbc-60sn.png`, `-geri.png` |

**Logcat** (18:11:34–18:18:40, 2404 satır): `FATAL EXCEPTION` 0, `VerifyError` 0, `ANR in` 0; crash tamponu boş; uygulama süreci (pid 4233) baştan sona aynı. Süzülmüş kayıt `yayin/logcat.txt`. Criminal Minds'ta geç gelen dublaja otomatik geçildi, 9 sn sonra Türkçe ses olmadığı etiketle kanıtlanınca altyazılı kaynağa dönüldü (dublaj ilkesiyle uyumlu, oynatma kesilmedi). **Birim testleri:** 1841 test, 0 hata (2 atlandı).

### Uygulama içi güncelleme testi (PlayUpdate140, LDPlayer index 3)

Örnekte zaten yayındaki 1.4.1 kuruluydu: kurulu `base.apk`'nın SHA-256'sı release `Play-1.4.1.apk` ile aynı (`3b72e029…d40d`), `last_whats_new_version` = 1.4.1; bu yüzden yeniden kurulmadı. Ana LDPlayer örneğine bu testte dokunulmadı.

| Adım | Sonuç | Ekran |
|---|---|---|
| Uygulamayı aç | "Güncelleme mevcut — v1.4.2 sürümü çıktı" | `guncelleme/guncelleme-01-pencere.png` |
| Güncelle | uygulama içinde indirme ilerlemesi | `guncelleme/guncelleme-02-indirme.png` |
| İndirme + SHA-256 doğrulama | sistem kurulum ekranı açıldı | `guncelleme/guncelleme-03-sonra.png` |
| Yükle | "Uygulama yüklendi" | `guncelleme/guncelleme-04-yuklendi.png` |
| Aç | "Neler yeni" 1.4.2 maddeleriyle | `guncelleme/guncelleme-05-neler-yeni.png` |
| Anladım | ana sayfa, Joker "İzlemeye devam et"te | `guncelleme/guncelleme-06-anasayfa.png` |
| Sürüm | versionCode 54, versionName 1.4.2, DEBUGGABLE yok | — |
| firstInstallTime | 2026-12-13 10:55:32 (değişmedi); lastUpdateTime 2026-12-22 18:43:10 | — |
| Veriler | geçmiş (Joker 50:00/122:00), favori (Joker), profil "G", 3 addon, Room v9 — önce/sonra aynı | `guncelleme/veri-karsilastirma.txt` |
| Logcat | `FATAL EXCEPTION` 0, `VerifyError` 0, `ANR in` 0; crash tamponu boş | `guncelleme/logcat.txt` |

**Not:** Android 9'un Türkçe kurulum ekranı güncellemede de "Mevcut verileriniz kaybolacaktır" yazıyor (sistem çevirisi); veriler korundu.
