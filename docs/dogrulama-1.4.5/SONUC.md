# 1.4.5 düzeltmeleri: doğrulama (2027-01-01)

Dal `ozellik/duzeltme-1-4-5`. Sürüm değişmedi, yayın yok. Cihazlar: LDPlayer (Android 9), API 24 sanal cihazı (Android 7.0, x86_64).

## 1. Ses dili yüzünden art arda kaynak değişimi
- **Yeniden üretildi** (Criminal Minds S1 B1, eski kod): Newgate → DiziMom (`en` ses) → Newgate; ikinci denemede DiziMom → DiziMom → Newgate.
- **Kök neden:** (1) geç gelen dublaja geçiş (en çok 3) ile "sesi Türkçe değil" geçişi ayrı sayılıyordu; (2) denenmiş kaynak adresle tanınıyordu, DiziMom iki depodan kurulu olduğu için ikinci adres yeni kaynak sanılıyordu.
- **Sonra:** aynı durumda Newgate → DiziMom, `sesi Türkçe değil, bu oynatmada yeniden seçilmeyecek`, ikinci DiziMom gelmesine rağmen geçiş yok, Türkçe altyazı açıldı. Joker'de tek dublaj denemesi açılmayınca çalışan kaynağa dönüldü, bir daha denenmedi.
- "2-3 kez değişen film"in adı bilinmediği için o film ayrıca üretilmedi.

## 2. Açılış animasyonu ayarı
- Kumandayla (yalnızca yön tuşları + Tamam) ulaşıldı ve değiştirildi. Açık: `ilk kare 1045 ms`, `video bitti`. Kapalı: 3 soğuk açılışta `PlaySplash` satırı yok; ekran kaydında hiçbir karenin ortalama parlaklığı 40/255'i geçmedi (beyaz parlama yok).

## 3. "Neler yeni" yeniden çıkıyor
- **Yeniden üretildi:** 5 kapatmanın 2'sinde kayıt yazılmadı. **Kök neden:** yazma pencerenin `rememberCoroutineScope`'unda başlıyor, pencere kapanınca iptal oluyordu. **Sonra:** 6/6 yazıldı.

## 4. Altyazı çevirisi (Dallas, Blue Bloods)
- **Altyazı listeleri:** Dallas'ta denenen 42 bölümün hiçbirinde Türkçe yok, hepsinde harici İngilizce var. Blue Bloods'ta ilk sezonlarda Türkçe var, sonrakilerin çoğunda yok. Taranan bölümlerde bozuk Türkçe dosya bulunmadı.
- **Kodda bulunan ve testle üretilen üç engel (düzeltildi):** (a) açılamayan ya da neredeyse boş Türkçe altyazı "Türkçe var" sayılıp çeviriyi engelliyordu; (b) dublajlıdan altyazılı kaynağa geçince çeviri tetiklenmiyordu; (c) Türkçe gelince bırakılan çeviri, o Türkçe açılamazsa yeniden başlamıyordu.
- **Canlı:** sahte sunucudan bozuk + tek satırlık Türkçe (Dallas S12 B2): ikisi de atlandı, `çeviri başlıyor`. Blue Bloods S7 B2 (önbelleksiz): 943 satır 23 sn'de çevrildi ve seçildi. Dublajdan altyazılıya geçiş canlıda denenmedi, yalnızca birim testli.
- **Yapılamayan:** gömülü İngilizce çevrilemez; Media3 gömülü satırları yalnızca ekrana çizerken verir, dosyanın tamamı okunamaz. Harici İngilizce gelmezse (OpenSubtitles yanıt vermediğinde görüldü) çeviri olmaz.
- **Gecikme:** AltyaziTR denenen bütün sorgularda 15 sn'de yanıt vermedi; çeviri aramalar bitince başladığı için en az 15 sn gecikir (kural değiştirilmedi).
- Kullanıcının cihazındaki başarısız an birebir üretilemedi; düzeltilen üç durum kodda kesin, o andaki nedenin hangisi olduğu bilinmiyor.

## 5. Android 7.0: "Addon Network"
- **Yeniden üretildi** (API 24): Depo Kataloğu "Addon Network"; günlük `SSLHandshakeException <- CertificateException <- CertPathValidatorException`. Sistem deposunda ISRG Root X1/X2 yok; `raw.githubusercontent.com`, `github.com`, `altyazidb.online` zincirleri ISRG Root X1'e bağlanıyor.
- **Düzeltme:** `network_security_config.xml`, sistem sertifikalarına ek yalnızca ISRG Root X1/X2 (letsencrypt.org/certs). SHA-256: X1 `96bcec06…df08c6`, X2 `69729b8e…cb1470`; Mozilla kök paketiyle (X1 ayrıca Windows kök deposuyla) aynı. Denetim gevşetilmedi.
- **Sonra (API 24):** katalog açıldı; Nuvio deposu ve 13 eklentisi kuruldu; CloudStream deposu eklendi, 13 `.dex` indi; Joker ve Örümcek-Adam oynadı (Türkçe ses, 80 sn). İmzalı yayın derlemesi de kataloğu açtı.
- **Denenmeyen:** iki cihazla Wi-Fi eşitleme (kurulum aynı `SourceInstaller` yolundan geçer) ve gerçek Bravia.
- **Ayrı ve sürüyor:** AltyaziTR sunucusu TLS 1.2'de yalnızca P-384 kabul ediyor, Android 7.0 yalnızca P-256 biliyor (`SSLProtocolException`); kök sertifikayla çözülmez.

## Testler ve regresyon (ilk tur)
- Birim testleri: 1986 test, 2 atlanan, **1 başarısız**: `AnnouncementRulesTest` "link https degilse…". Bu dalda değişmedi; örnek duyurunun bitiş tarihi 2026-12-31 olarak sabit, 2027'de hep başarısız olur.
- İmzalı yayın derlemesi başarılı (imza 1.4.4 ile aynı).
- **Regresyon (LDPlayer, imzalı yayın derlemesi; her biri 60 sn, sonunda Geri):**

| İçerik | Sonuç | FATAL / VerifyError / ANR |
|---|---|---|
| Örümcek-Adam, 1. deneme | uygulama dondu (QuickJS, aşağıda) | **1 ANR** (ikinci turda düzeltildi) |
| Örümcek-Adam, 2. deneme | oynadı, Geri çalıştı | 0 |
| Joker | ilk kare ~50-60 sn'de (kaynak sunucuları zaman aşımına uğradı), sonra oynadı; ekran görüntüsü siyah (donanım HEVC, LDPlayer'ın bilinen sınırı), oynama günlükten doğrulandı | 0 |
| Criminal Minds S1 B1 | ilk kare ~5 sn, kaynak değişmedi | 0 |
| BBC News HD (canlı) | ilk kare ~2 sn, görüntü aktı | 0 |

## İkinci tur: QuickJS donması, "kaynak bulunamadı", duyuru testi

### QuickJS: eklentiler aynı anda başlarken donma
- **Yeniden üretildi** (quickjs-kt 1.0.15; API 24 sanal cihazı, 6 eşzamanlı eklenti): 2 denemenin 2'sinde süreç çöktü. Günlük: `JNI ERROR (app bug): attempt to remove stale global reference` ve `use of deleted global reference … libquickjs.so (set_cls_unit+33) ← QuickJs.initGlobals`. LDPlayer'daki donmanın ANR dökümü aynı yığını gösteriyor. JVM'de aynı yarış eklenti sonucunu kaybettirdi (birim testi kırmızı).
- **Kök neden:** kütüphane her `QuickJs.create`'te ortak JNI başvurusunu kilitsiz silip yeniden yazıyor; `close()` da atomik olmayan sayaç sıfır görünce hepsini siliyor. Bu yüzden ilk öneri (yalnızca `create`'i sıraya almak) yetmezdi.
- **Düzeltme:** quickjs-kt 1.1.5 (yarış 1.1.1'de giderilmiş). Aynı deneme ikinci bir çökme gösterdi: sonsuz özyineleme yapan eklenti süreci SIGSEGV ile düşürüyordu; 1.0.15 ve 1.1.1'de sürüyor, 1.1.5'te betik hatası olarak bitiyor. 1.1.5: 3 turda iki deneme de başarılı.
- **Hız** (LDPlayer, aynı 3 içerik, ikişer tur, dönüşümlü): 10 sn'de biten eklenti toplam 229 (eski) / 247 (yeni); ilk kaynak 3,3-3,9 sn / 3,4-4,3 sn; 20 sn'de 350 / 344. Belirgin fark yok. Eklenti sayısı değişmedi.
- **Soğuk deneme** (LDPlayer, imzalı derleme, 14 farklı arama + oynatma): çökme, ANR, JNI hatası 0; süreç hiç yeniden başlamadı. 7'sinde ilk kare 30 sn içinde geldi; diğer 7'sinde o sürede gelmedi, incelenen günlüklerde neden 403 dönen ya da yanıt vermeyen kaynak sunucuları (kaynak başına ~10 sn bekleme).

### Film oynarken "kaynak bulunamadı"
- **Kök neden:** (1) uzantısız HLS listesinin HEAD boyutu (553 bayt) dosya boyutu sanılıp kaynak açılırken eleniyordu; (2) 10 sn'de açılmayan son kaynak biraz sonra oynamaya başlarsa yazı üstünde kalıyordu; (3) elenen sahte kaynak yazının arkasında oynamaya devam ediyordu.
- **Düzeltme:** 20 MB altındaki yanıtta ilk 1 KB okunur; `#EXTM3U` / `<MPD` ise boyut yok sayılır (`Content-Type`'a güvenilmez). Küçük düz dosya eskisi gibi elenir ve artık duraklatılır. Geç gelen kare yalnızca süresi dolan kaynakta kabul edilir, elenen kaynakta edilmez.
- **Kanıt:** 9 yeni test; 6'sı eski kodda kırmızıydı, 3'ü eski doğru davranışı korur. Canlıda 824.720 baytlık düz dosya yine `sahte kaynak` diye elendi. 553 baytlık liste canlıda yeniden denk gelmedi; yalnızca birim testli.

### AnnouncementRulesTest
- Testler gerçek takvim yerine testin verdiği tarihi kullanır; uygulama kodu değişmedi.

### Son testler
- Birim testleri: 1996 test, 0 hata, 2 atlanan (önceden de atlanıyordu). Son kodda tüm testler çalıştırıldı.
- İmzalı yayın derlemesi başarılı. Regresyon (60 sn, Geri, FATAL/VerifyError/ANR 0): Örümcek-Adam (ilk kare ~55 sn), Joker (~39 sn), Criminal Minds S1 B1 (~5 sn), BBC News HD (~2 sn).
- Denemeler geçici profilde yapıldı ve profil silindi. Öncesi/sonrası karşılaştırması: geçmiş, favoriler, kaynaklar aynı.

## Üçüncü tur: eksik dosya ve sürüm hazırlığı

- **Eksik dosya:** `.gitignore`daki `*.xml` kuralı `app/src/main/res/xml/network_security_config.xml`i yutuyordu; Android 7.0 düzeltmesi daha önce eksik gönderilmişti. Dosya eklendi, `app/src` altındaki xml'ler istisna oldu. `git status --ignored` denetiminde yok sayılan başka kaynak dosyası çıkmadı.
- **Temiz klon:** dal GitHub'dan boş klasöre klonlandı (`local.properties` yok), derleme önbelleği kapalı: birim testleri ve debug derleme geçti; 1996 test, 0 hata, 5 atlanan. Fazladan atlanan 3 test (`AutoSyncCrossEvaluationTest`, `AutoSyncRealDataTest`, `GroundTruthTest`) depoda tutulmayan gerçek altyazı verisini ister. Klon silindi.
- **Yayın derlemesi:** `Play-1.4.5.apk` (versionCode 57, 69.999.525 bayt), imza sertifikası yayındaki 1.4.4 ile aynı, SHA-256 `a11f165c460697a11042196729110077c27a4808477f3ff85c3f5f5ec151d19c`. Yayınlanmadı.
- **1.4.4 üzerine güncelleme** (Medium_Phone, Android 15): yayındaki 1.4.4'te profil, favori (Joker), açık tema ve kapalı otomatik eklenti güncellemesi oluşturuldu. 1.4.5 üzerine kuruldu (ilk kurulum zamanı değişmedi), açıldı; hepsi ve 3 addon yerinde. "Neler yeni" bir kez çıktı, kapatılıp uygulama yeniden başlatılınca çıkmadı. FATAL/VerifyError/ANR 0. İzleme geçmişi bu cihazda yoktu, geçmişin korunması bu turda denenmedi. Görüntü: `guncelleme-1.4.4-1.4.5.png` (soldaki ilk kare 1.4.4).
- **Denenmedi:** gerçek Android 7 televizyon.

## Bilinen, dokunulmayan
- `androidTest` kaynak kümesi derlenmiyor: `DaoTest.kt:122` eksik parametre (bu daldan önce de böyle). Cihaz denemesi için dosya geçici olarak kenara alındı.
