# Açılış animasyonu (2026-12-30)
Dal `ozellik/acilis-animasyonu`. Sürüm numarası değişmedi, yayın yok.

## LDPlayer (Android 9, 1600×900, R8'li yayın derlemesi)
Süreler etkinliğin kuruluşundan itibaren, `PlaySplash` günlüğünden.

| Senaryo | Sonuç |
|---|---|
| Simgeye dokunarak soğuk açılış (`01-acilis.jpg`) | İlk kare 0,30 sn; video bitti, 4,07 sn'de uygulama |
| Başlangıç penceresi ve zemin | Siyah; ekran kaydında kare başına en yüksek ortalama parlaklık 47/255 (beyaz parlama yok) |
| Ses odağı | Animasyon sürerken odak yığınında Play yok |
| Dokunma / Geri ile atlama | Kapandı, uygulama önde kaldı |
| Tamam ile atlama (dokunarak ve kumandayla açılmış) | Kapandı; tuş alttaki düğmeye geçmedi |
| Yön tuşu | Atlamaz, alttaki ekrana geçmez |
| `play://open?type=movie&tmdb=603` ile soğuk açılış (`02-baglanti-detay.jpg`) | Animasyon yok, doğrudan Detay |
| Yeni bölüm bildiriminin niyetiyle soğuk açılış | Animasyon yok, doğrudan dizinin Detay'ı |
| Sıcak açılış | Animasyon yok |
| Günlük | Play için FATAL/VerifyError/ANR 0, çökme tamponu 0 |

## Oynatılamayan video (Android 15 sanal cihaz, debug derleme, `play_test_splash`)
Cihaz ağır yük altındaydı; süreler gerçek cihazdan uzundur.

| Senaryo | Sonuç |
|---|---|
| Dosya yok | Oynatma hatası gelir gelmez kapandı |
| İlk kare hiç gelmiyor | "ilk kare gelmedi" ile kapandı: 4,9–5,5 sn (ana iş parçacığı açılışta doluyken 4 sn denetimi gecikti) |
| Oynarken takılma | İlk kareden 1,4 sn sonra kapandı |
| Normal / Geri | Sonuna kadar oynadı / atlandı |

## Denemede bulunup düzeltilenler
- Dokunma kipindeyken ilk Tamam basışını Android tüketiyor, animasyon atlanmıyordu. Artık kipten çıkış atlama sayılır; bu durumda yön tuşu da atlatır.
- Bazı açılışlarda gezinme çubuğunun yerinde tam siyah olmayan bir şerit kalıyordu; pencere zemini animasyon süresince siyahtır.

## Bilinen sınırlar
- Android 12+ sistem açılış penceresi animasyondan önce uygulama simgesini siyah zeminde kısaca gösterir.
- Gerçek TV kutusunda ve gerçek bildirime dokunarak denenmedi (bildirimin niyeti komutla gönderildi).

## Birim testler
Tüm birim testler: 1969 test, 0 hata, 2 atlanan (`SplashRulesTest` 8).
