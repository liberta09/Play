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

## Testler ve regresyon
- Birim testleri: 1986 test, 2 atlanan, **1 başarısız**: `AnnouncementRulesTest` "link https degilse…". Bu dalda değişmedi; örnek duyurunun bitiş tarihi 2026-12-31 olarak sabit, 2027'de hep başarısız olur.
- İmzalı yayın derlemesi başarılı (imza 1.4.4 ile aynı).
- **Regresyon (LDPlayer, imzalı yayın derlemesi; her biri 60 sn, sonunda Geri):**

| İçerik | Sonuç | FATAL / VerifyError / ANR |
|---|---|---|
| Örümcek-Adam, 1. deneme | uygulama dondu (aşağıdaki 1. hata) | **1 ANR** |
| Örümcek-Adam, 2. deneme | oynadı, Geri çalıştı | 0 |
| Joker | ilk kare ~50-60 sn'de (kaynak sunucuları zaman aşımına uğradı), sonra oynadı; ekran görüntüsü siyah (donanım HEVC, LDPlayer'ın bilinen sınırı), oynama günlükten doğrulandı | 0 |
| Criminal Minds S1 B1 | ilk kare ~5 sn, kaynak değişmedi | 0 |
| BBC News HD (canlı) | ilk kare ~2 sn, görüntü aktı | 0 |

## Bu işin dışında bulunan, düzeltilmeyen hatalar
1. **Nadir donma:** `quickjs-kt` 1.0.15 aynı anda birkaç eklenti başlatılırken (`QuickJs.create` → `initGlobals`) aynı JNI referansını iki kez siliyor; ART `Runtime::Abort` çağırıyor ve uygulama donuyor (ANR dökümü incelendi). Örümcek-Adam'ın ilk denemesinde 1 kez oldu. Öneri: `QuickJs.create` çağrılarını kilitle sıraya almak.
2. **Oynayan filmin üstünde "kaynak bulunamadı":** uzantısız HLS listesinin boyutu (ör. 553 bayt) dosya boyutu sanılıp kaynak "sahte" diye eleniyor (`SourceCoordinator.reportSize`).
