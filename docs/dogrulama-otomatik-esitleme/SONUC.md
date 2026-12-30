# Otomatik hesap eşitleme ve kaynak silme kaydı: doğrulama (2026-12-30)

Dal `ozellik/otomatik-esitleme`. Kurallar CLAUDE.md "Otomatik hesap eşitleme ve kaynak silme kaydı".

## Ortam
İki temiz LDPlayer örneği (Android 9, 1600×900; A = TV, B = telefon), debug derleme. Bu bölümde gerçek Supabase kullanılmadı (aşağıda "Gerçek sunucu"): iki cihaz aynı sahte sunucuya bağlandı (`sahte-sunucu.js`; sunucu damgalı `updated_at`, koşullu PATCH, çakışmada boş yanıt). Sunucu günlüğü `sahte-sunucu.log` (saatler UTC).

## Cihazda denenenler
| Senaryo | Sonuç |
|---|---|
| A üç kaynak ekledi | İlki hemen, sonraki ikisi tam 60 sn sonra tek yazmada gitti (17:11:49, 17:12:49) |
| B öne geldi | "Şunlar eklensin mi?" açıldı (`02`), kaynak başına Ekle / Şimdi değil / Sil |
| B'de bekleyen kaynak silindi (`03`) | Bulutta silme kaydı, A'nın veritabanından kalktı |
| "Şimdi değil" | Buluttan silinmedi; soğuk açılışta yeniden sorulmadı |
| B silinen kaynağı yeniden ekledi | Silme kaydı kalktı, kaynak buluta döndü (17:14:55) |
| A'da film duraklatıldı | Konum (51 sn) buluta gitti; oynatıcıda pencere açılmadı. B öne gelince geçmişinde 51 sn |
| İki cihaz aynı anda farklı kaynak ekledi (sunucu yanıtı 6 sn geciktirildi) | İkinci yazma reddedildi, yeniden okuyup birleştirdi; iki ekleme de duruyor (17:18:14–21) |
| 1.4.3 biçiminde, silme kaydı olmadan yazma | B kendi kaydını yeniden uyguladı, silinen kaynak geri gelmedi (17:19:15 → 17:20:09) |
| A'da yüklenmemiş "kapalı" + silme varken bulut daha yeni | Buluttaki değişiklik geldi, A'nın değişikliği korundu, silme yüklendi (17:23:19–24) |
| Sunucu erişilemez, sonra boş kayıtla geri geldi | Pencere/ileti yok; yedek görev sonra eşitledi, boş bulut hiçbir şey silmedi |
| Kumanda | Pencerede odak halkası, Tamam ile "Ekle" (`04`) |
| Son başarılı eşitleme | Profil seçme ekranında (`01`) ve Bulut Hesabı panelinde |

Logcat (iki cihaz): FATAL 0, VerifyError 0, ANR 0.

Denemede bulunup düzeltilen: oynatıcıdan art arda Geri ile çıkınca pencere görünmeden "Şimdi değil" sayılabiliyordu; pencere artık oynatıcı kapandıktan 3 sn sonra açılır. Kod okurken bulunan: eski eşitleme profil PIN'lerini bu cihazdan siliyordu; artık korunuyor (birim testli).

## Gerçek sunucu: profil, geçmiş ve kaynak silme (2026-12-30)
Kullanıcının LDPlayer'ı, gerçek Supabase hesabı, R8'li yayın derlemesi (1.4.3 üzerine, veriler korunarak). Yalnızca denemenin eklediği veriler silindi.

| Adım | Sonuç |
|---|---|
| Deneme profili, o profilde bir dizinin iki bölümü ve bir altyazı addon'u eklendi | Eşitlendi (21:26, 21:27; elle eşitleme de başarılı) |
| 1. bölümün kaydı silindi, uygulama kapatılıp açıldı | Eşitlemeden (21:29) sonra 1. bölüm gelmedi, 2. bölüm duruyor |
| 2. bölüm ve addon silindi | 21:30 eşitleme tamam |
| Deneme profili silindi, uygulama iki kez kapatılıp açıldı | Profil ve addon gelmedi (21:31, 21:32) |
| Baş / son karşılaştırma | Profil listesi (6), kaynak listesi (11, 658 eklenti), web siteleri ve etkin profilin favorileri/geçmişi birebir aynı |

`PlayCloud` satırlarının hepsi "tamam"; CloudWriteConflict, FATAL, VerifyError, ANR 0.

## Profil silme onayı, PIN ve "Yeni Profil" odağı (2026-12-30)
LDPlayer, gerçek hesap, R8'li yayın derlemesi; yalnızca denemenin oluşturduğu PIN'li profille. Tuşlar `adb input` ile değil, LDPlayer'ın klavye aygıtına (`/dev/input`) yazılarak verildi.

| Senaryo | Sonuç |
|---|---|
| PIN'li profilde "Profili Düzenle" | Önce mevcut PIN sorulur; yanlış PIN reddedildi, doğru PIN pencereyi açtı |
| Yeni PIN kaydedildi | Sonraki düzenlemede eski PIN reddedildi, yenisi kabul edildi |
| Kumanda | Düzenleme penceresinde ad → çocuk ayarı → PIN → "Profili Sil" → "Kaydet" gezildi (eskiden ad alanı Aşağı tuşunu yutuyordu) |
| Silme penceresi | İlk odak "Vazgeç" (kumandayla açınca ve dokunarak açıp tuşa basınca); Vazgeç profili bıraktı; eski PIN reddedildi; doğru PIN sildi |
| Eşitleme + iki kez kapatıp açma | `PlayCloud` "tamam" (22:27, 22:28); profil gelmedi, profil listesi ve etkin profilin kütüphanesi baştakiyle aynı; CloudWriteConflict/FATAL/VerifyError/ANR 0 |
| "Yeni Profil", fiziksel klavye | Düzeltmeden önce yalnızca ilk harf girip odak Geri'ye kayıyordu (ilk tuş giriş kipini değiştirince başlangıç odağı yeniden isteniyordu); sonra ad ve PIN eksiksiz |
| "Yeni Profil", ekran klavyesi (Gboard, Android 15 sanal cihaz) | Düzeltmeden önce de sonra da sorunsuz; LDPlayer'ın kendi ekran klavyesi tuş çizmiyor |
| İngilizce, 1,3 yazı ölçeği, telefon | PIN ve silme pencereleri taşmıyor |

## Derleme ve birim testler
Tüm birim testler: 1961 test, 0 hata, 2 atlanan (profil ve geçmiş silme: `ProfileAndHistoryDeletionTest`; PIN kuralı: `ProfilePinRulesTest`). R8'li yayın derlemesi başarılı; temiz örnekte açılış, Bulut Hesabı paneli ve arka plan/öne gelme denendi (hesap girişi olmadan), FATAL/VerifyError/ANR 0.

## Denenmeyenler
- Gerçek sunucuda ikinci cihaza yayılma, etkin profilin başka cihazda silinmesi ve silinen bölümün yeniden izlenmesi (hesap tek cihazda açıktı); birim testli (`ProfileAndHistoryDeletionTest`).
- İki cihaz arasında Wi-Fi eşitlemesi (LDPlayer örnekleri ayrı NAT ağlarında); aynı silme kuralları 127.0.0.1 üzerinde gerçek soketle test edildi (`LocalSyncIntegrationTest`).
- Cihazda tam internetsiz kip (LDPlayer'da Wi-Fi kapanınca adb kopuyor); birim testli (`CloudAutoSyncTest`).
- Katalog anahtarı ve eklenti ayarının korunması cihazda ayrıca denenmedi; birim testli (`CloudSyncEngineTest`).

## Bilinen sınırlar
- 1.4.3 yeni silme kayıtlarını tanımaz: o cihaz silinen profili ya da bölümü güncellenene dek kendi ekranında gösterir.
- 1.4.3'ten ilk geçişte son görülen durum olmadığından ilk eşitlemede eski "yeni olan bulut kazanır" kuralı bir kez uygulanır.
