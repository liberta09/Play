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
