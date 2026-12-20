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
