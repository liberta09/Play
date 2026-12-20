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
