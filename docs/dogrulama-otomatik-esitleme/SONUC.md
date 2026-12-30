# Otomatik hesap eşitleme ve kaynak silme kaydı: doğrulama (2026-12-30)

Dal `ozellik/otomatik-esitleme`. Kurallar CLAUDE.md "Otomatik hesap eşitleme ve kaynak silme kaydı".

## Ortam
İki temiz LDPlayer örneği (Android 9, 1600×900; A = TV, B = telefon), debug derleme. **Gerçek Supabase kullanılmadı** (test hesabı bilgisi yoktu): iki cihaz aynı sahte sunucuya bağlandı (`sahte-sunucu.js`; sunucu damgalı `updated_at`, koşullu PATCH, çakışmada boş yanıt). Sunucu günlüğü `sahte-sunucu.log` (saatler UTC).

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

## Derleme ve birim testler
Tüm birim testler: 1942 test, 0 hata, 2 atlanan. R8'li yayın derlemesi başarılı; temiz örnekte açılış, Bulut Hesabı paneli ve arka plan/öne gelme denendi (hesap girişi olmadan), FATAL/VerifyError/ANR 0.

## Denenmeyenler
- Gerçek Supabase hesabı.
- İki cihaz arasında Wi-Fi eşitlemesi (LDPlayer örnekleri ayrı NAT ağlarında); aynı silme kuralları 127.0.0.1 üzerinde gerçek soketle test edildi (`LocalSyncIntegrationTest`).
- Cihazda tam internetsiz kip (LDPlayer'da Wi-Fi kapanınca adb kopuyor); birim testli (`CloudAutoSyncTest`).
- Katalog anahtarı ve eklenti ayarının korunması cihazda ayrıca denenmedi; birim testli (`CloudSyncEngineTest`).

## Bilinen sınırlar
- Profil silme ve tek tek geçmiş satırı silme için silme kaydı yok: hesap girişliyken eşitlemede geri gelebilir. Otomatik eşitleme bunu daha görünür kılar.
- 1.4.3'ten ilk geçişte son görülen durum olmadığından ilk eşitlemede eski "yeni olan bulut kazanır" kuralı bir kez uygulanır.
