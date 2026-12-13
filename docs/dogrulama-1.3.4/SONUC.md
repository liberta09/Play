# 1.3.4 doğrulama (dal `ozellik/1.3.4`)

Cihaz: LDPlayer 9 (Android 9, 1600×900), `127.0.0.1:5555`. Tarih: 2026-12-12.
APK: imzalı R8 release `Play-1.3.4.apk`, versionCode 51; adb install -r (kaldırma yok). Gece modu logu ve 30 sn uyku testi için
aynı anahtarla imzalı debug derlemesi geçici olarak kuruldu, sonra release yeniden kuruldu.

| # | Madde | Sonuç |
|---|---|---|
| 1 | `testDebugUnitTest` | 1594 test, 0 hata, 2 atlanan (UpdateFlowTest bu çalıştırmada geçti) |
| 3 | Oynatıcı açılınca `VerifyError` | Yok (release, Joker açılışından sonra logcat'te 0 satır) |
| 4 | Yaş sınıfı etiketi | Tamam (aşağıda) |
| 5 | Gece modu | Tamam; Jinbe 4K DTS kaynağı bugün listede yoktu, FFmpeg yolu E-AC3 7.1 ile denendi |
| 6 | Uyku zamanlayıcısı | Tamam |
| 7 | Kumanda | Tamam |
| 8 | Taşma (TR, 1,3 yazı) | Tamam |
| 9 | Regresyon | Tamam (işlemci düzeltmesinden sonra yeniden çalıştırıldı; canlı: BBC News HD) |

## 4. Yaş sınıfı etiketi
- **Joker** (otomatik kaynak): Reanime ilk karesi 11:59:48.660, süre kontrolü 22 ms sonra elendi (23,6 dk ≠ 122 dk) → PersianStremio → Castle.
  Etiket kaynak değişince gizlendi; Castle'da yeniden gösterilmedi ve ekranda kalmadı: `04_joker_reanime_elendi_sonrasi.png`,
  `04_joker_castle_0s/3s/10s.png`, `04_joker_castle_30s_plus.png` (Castle ilk karesinden ~34 sn sonra).
- **Örümcek-Adam**: iki denemede de ilk kareden kısa süre sonra kaynak değişti (DesiFlix → Reanime; Reanime süre kontrolü → MoviesDrive).
  0 sn'de etiket görünür, 3/10/30 sn'de yok: `04_orumcek_0s/3s/10s/30s.png`, `04_orumcek_ilk_deneme_0s.png`.
- **Criminal Minds S1 B13** (kaynak değişmeyen durum): etiket 0–4 sn görünür, 5 sn'de kalkmış: `04_criminal_minds_0s/3s/4s/5s/10s/30s.png`.

## 5. Gece modu (debug, `PlayAudio` 5 sn'de bir)
- The Odyssey, 4KHDHub, AAC 5.1 (6 kanal, 48 kHz, cihaz çözücüsü):
  - kapalı: giriş = çıkış (ör. tepe −0,5 / rms −19,1 dBFS → aynı).
  - açık, kısık bölüm: rms −39,8 → −37,9; −34,5 → −28,3 dBFS (yükseldi).
  - açık, yüksek bölüm: tepe −0,5 → −1,7; rms −23,3 → −24,8 dBFS (düştü).
- Örümcek-Adam, 4KHDHub 10,8 GB, **E-AC3 7.1 (8 kanal), çözücü `ffmpegLavc…-eac3`**: `05_logcat_PlayAudio_eac3_7.1_ac_kapat.txt`
  - açık: rms −35,6 → −29,2, −33,6 → −28,0 … (+5…+7 dB); çıkış tepesi hiçbir pencerede −1,0 dBFS'i aşmadı.
  - oynarken kapatıldı: geçiş penceresinden sonra giriş = çıkış birebir. Oynatma kesilmedi, hata yok.
- Anahtar oynarken açılıp kapandı; yeniden hazırlama/kesinti yok (`05_gece_modu_acik_panel.png`).
- Kalıcılık: açıkken uygulama `force-stop` edilip yeniden açıldı → yeni süreçte "gece modu=açık" ve anahtar açık
  (`05_gece_modu_yeniden_acilista_acik.png`, `05_logcat_PlayAudio_yeniden_acilis.txt`).
- Çevrimdışı kopya ve canlı yayında ayrıca denenmedi (aynı ses çıkışı kullanılır; canlı sağlayıcı bugün akış vermedi).

## 6. Uyku zamanlayıcısı
- Debug, `--ei play_sleep_test_seconds 30` (Joker): sayaç yalnızca oynarken işledi (kaynak aranırken rozet "1 dk" sabit,
  `06_debug_uyku30sn_rozet_kaynak_aranirken.png`); Castle ilk karesinden 30 sn sonra (0:28) duraklatıldı, oynatıcı açık kaldı
  (`06_debug_uyku30sn_duraklatildi.png`), ileti "Uyku zamanlayıcısı oynatmayı durdurdu" logda 12:34:59. Son saniyelerde oynatıcının
  ses izi audio_flinger'da −17 dB (kısılıyor), duraklatmadan sonra 0 dB (geri geldi). Log: `06_logcat_debug_uyku30sn.txt`.
- Release, 15 dk: rozet "☾ 15 dk" → ~70 sn sonra "☾ 14 dk" (`06_uyku_15dk_rozet_ilk.png`, `06_uyku_15dk_rozet_70sn_sonra.png`).
- "Bölüm sonunda" (Criminal Minds S1 B13, sonuna ~50 sn kala): rozet "1 dk", son 10 sn'de sonraki bölüm kartı çıkmadı (`06_bolum_sonunda_e_46.png`),
  bitişte ileti çıktı (`06_bolum_sonunda_e_53.png`), oynatıcı son karede kaldı, ~20 sn sonra hâlâ S1 B13 (`06_bolum_sonunda_e_60.png`).
- Zamanlayıcı kapalıyken S1 B14 sonuna sarıldı: "Sonraki bölüm: S1 B15" kartı çıktı ve S1 B15 açıldı
  (`06_zamanlayici_kapali_sonraki_bolum_karti.png`, `06_zamanlayici_kapali_S1B15_acildi.png`).

## 7. Kumanda
Parçalar paneli D-pad ile açıldı; Sağ → Ses sütunu, Aşağı → "Gece modu" satırında odak halkası; Sağ → Hız sütunu, Aşağı ile
uyku satırları, "Bölüm sonunda" Tamam ile seçildi, Aşağı/Sağ → "Uygula" odaklı, Tamam uyguladı:
`07_dpad_gece_modu_odak.png`, `07_dpad_bolum_sonunda_odak.png`, `07_dpad_uygula_odak.png`.

## 8. Taşma (Türkçe, yazı ölçeği 1,3)
Panel taşmıyor, Hız sütunu kaydırılarak tüm uyku seçenekleri görünüyor; rozet "☾ 60 dk" üst çubukta kesilmiyor:
`08_tasma_1.3_parcalar_ust.png`, `08_tasma_1.3_parcalar_uyku.png`, `08_tasma_1.3_rozet_60dk.png`. Ölçek sonra 1,0'a döndürüldü.

## 9. Regresyon (release)
- Örümcek-Adam: 4KHDHub 10,8 GB, E-AC3 7.1 İngilizce FFmpeg ile **sesli** (ses izi aktif), zaman ilerliyor; emülatörde 4K HEVC görüntü siyah
  (`09_regresyon_orumcek_4K_eac3_oynuyor.png`, `09_regresyon_orumcek_60s_4K_HEVC_goruntu_siyah.png`).
- Joker: ilk denemede 4KHDHub 60 sn'de açılmadı (0:00/0:00); ikinci denemede Jinbe ile 6:31'e kadar sesli (`09_regresyon_joker_60s.png`).
- Criminal Minds: sesli, Geri ana sayfaya döndü (`09_regresyon_criminal_minds_60s.png`).
- Canlı TV: A Spor HD / ATV HD / 24 TV HD açılmadı — 1.3.3 ile birebir aynı (bkz. 10. bölüm). **BBC News HD** 60+ sn sesli, Geri ana sayfaya döndü (`09_regresyon_canli_BBC_News_60s.png`).
- Tüm oturumda logcat (`-b all`) FATAL / VerifyError / UnsatisfiedLinkError: 0.
- 4K ses (Jinbe 4K) bugün listede yoktu; yerine 4KHDHub E-AC3 7.1 İngilizce sesli doğrulandı.

## Gözlem (yeni koda bağlı görünmüyor)
Kaynak değişiminden hemen sonra iki kez oynatıcı kendiliğinden kapandı ve içerik "izlendi" sayılıp "devam et"ten düştü
(release: Örümcek-Adam DesiFlix → Reanime, 11:59–12:01; debug: The Odyssey, sona yakın sarılmış 4KHDHub takıldı → PersianStremio,
süre bilgisinden ~35 ms sonra kapanış). Bu, değiştirilmeyen `STATE_ENDED → saveProgress → finish()` yoluyla uyumlu; ilk örnekte
gece modu kapalı ve uyku zamanlayıcısı yoktu. İkinci denemelerde tekrar etmedi. Ayrıca incelenmeli (1.3.3'te de olup olmadığı denenmedi).

## 10. Canlı kanal: 1.3.3 ile karşılaştırma (gerileme değil)
Aynı cihazda GitHub v1.3.3 release APK'sı (SHA-256 `6340ae08…1973`, release'teki SHA dosyasıyla eşleşti) `pm install -r -d` ile kuruldu,
aynı kanallar aynı adımlarla (Canlı TV → kanal → "Anthology — Canlı TV" kaynağı) açıldı, sonra 1.3.4 geri kuruldu (kaldırma yok).

| Kanal (Anthology) | 1.3.3 | 1.3.4 |
|---|---|---|
| ATV HD | açılmıyor: `InvalidResponseCodeException: Response code: 410` | aynı, 410 |
| A Spor HD | açılmıyor: `Response code: 403` (×4) | aynı, 403 (×4) |
| 360 TV HD | — | 404 |
| BBC News HD | — | açılıyor, sesli (ilk kare + aktif ses izi), 60+ sn |

Loglar (adres/IP temizlendi): `10_v133_ATV_logcat.txt`, `10_v133_ASpor_logcat.txt`, `10_v134_ATV_logcat.txt`, `10_v134_ASpor_logcat.txt`,
`10_v134_360TV_logcat.txt`, `10_v134_BBC*_logcat.txt`. Hata akış isteğinde (HTTP) oluşuyor; bu kanallarda ses çözücü hiç başlamıyor,
yani ses hattına ulaşılmıyor. Oturum boyunca `logcat -b all`: `UnhandledAudioFormatException` 0, AudioSink istisnası 0, FATAL/VerifyError 0.
Görülen `ExoPlaybackException` satırlarının hepsi yukarıdaki HTTP 403/404/410 `Source error` satırlarıdır (1.3.3'te de aynı).

### NightModeAudioProcessor denetimi ve sertleştirme
- `onConfigure` zaten istisna fırlatmıyordu (PCM 16/float dışı → `AudioFormat.NOT_SET`, işlemci devre dışı); sıkıştırılmış geçişte
  DefaultAudioSink işlemcileri hiç çağırmaz.
- Eklendi: 8'den fazla kanal → `NOT_SET`; işleme sırasında herhangi bir RuntimeException olursa o blok olduğu gibi geçirilir ve
  işlemci o biçim için kapanır (oynatma bozulmaz). Kapalıyken baytlar birebir kopyalanır.
- Birim testi `NightModeAudioProcessorTest` (4 test): PCM 8/24/32 bit, AC3, E-AC3, DTS, TrueHD, 10/12 kanal ve NOT_SET →
  istisna yok, `NOT_SET`, `isActive = false` (gece modu açıkken de kapalıyken de); 16 bit/float 1/2/6/8 kanal etkin ve çıkış biçimi aynı;
  kapalıyken bayt bayt aynı; açıkken çıktı boyu = girdi boyu, tavan aşılmıyor. Tüm testler: 1598, 0 hata, 2 atlanan.
- Canlı BBC News'te gece modu açıkken 30 sn sesli, hata yok (`10_canli_BBC_gece_modu_*.png`); ayar sonra kapatıldı.
- Yeni release ile regresyon yeniden: Örümcek-Adam / Joker / Criminal Minds 60 sn, aktif ses izi 1, Geri ana sayfaya; hata satırı 0
  (`09_regresyon_*_v2_*.png`; Örümcek-Adam 4K HEVC görüntüsü emülatörde yine siyah, ses var).
