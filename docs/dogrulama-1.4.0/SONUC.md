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
