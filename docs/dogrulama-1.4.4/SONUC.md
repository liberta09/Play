# 1.4.4 hazırlık doğrulaması (2026-12-30)

Dal `ozellik/simge-1-4-4`. Sürüm **yayınlanmadı**. Bütün cihaz denemeleri aynı imzalı yayın APK'sıyla yapıldı:
`Play-1.4.4.apk`, versionCode 56, SHA-256 `afaffb3e108e15ae8df46ef7eb6fcd2211cb1dae9af26288a261d9978d4223a5`.

## Derleme ve testler
- Birim testleri: 1969 test, 0 başarısız, 0 hata, 2 atlandı.
- `:app:assembleRelease` (R8) başarılı; imza sertifikası yayınlanmış 1.4.3 ile aynı.

## Simge
- Daire, yuvarlatılmış kare ve kare maskelerin önizlemesinde logo kırpılmıyor.
- Android 15 sanal cihaz: uygulama listesindeki yuvarlak simge ve sistem açılış simgesi kırpılmıyor (`01-acilis-ve-yuvarlak-simge.jpg`). LDPlayer ana ekranında yeni simge görünüyor.
- Denenmedi: TV ana ekranında banner, API 24-25 cihazda eski mipmap'ler, Android 13+ temalı (tek renk) simge.

## Oynatma (LDPlayer, geçici profil; deneme sonunda silindi)
| İçerik | Sonuç | Ayrıntı |
|---|---|---|
| Örümcek-Adam (2002) | Geçti | 66 sn'de 0:09 → 1:05; ilk görüntü ~19 sn (ilk denemede yanıt vermeyen kaynaklar yüzünden ~41 sn) |
| Joker (2019) | Geçti | 67 sn'de 1:07; ilk görüntü ~31 sn |
| Criminal Minds S1 B1 | Kararsız | 4 denemenin 2'si geçti (Castle 60 sn, bir kez 2 sn takılma; DiziBOX 70 sn takılmasız). 1 denemede dublaj diye etiketli kaynağın sesi İngilizce çıktı, geri dönülen ve sıradaki kaynaklar açılmadı; 1 denemede kaynak sunucusu yavaş kaldı (67 sn'de 37 sn ilerleme) |
| BBC News HD | Geçti | İlk görüntü 3 sn, 67 sn takılmasız |

Geri tuşu hepsinde çalıştı. Logcat (7 kayıt, 25.200 satır): FATAL 0, VerifyError 0, ANR 0. Criminal Minds aynı kaynaklarla 1.4.3'te karşılaştırılmadı; 1.4.3'ten beri oynatıcıda yalnızca eşitleme tetikleyicisi değişti.

## Güncelleme: yayınlanmış 1.4.3 → 1.4.4
Android 15 sanal cihaz (`Medium_Phone`), 1.4.3 GitHub'dan indirildi (SHA-256 tuttu), üstüne 1.4.4 kuruldu.
- versionCode 55 → 56, `firstInstallTime` değişmedi.
- Simgeden açılışta animasyon sonuna kadar oynadı (ilk kare 2,7 sn, 6,8 sn'de kapandı), ardından "Neler yeni" 1.4.4 çıktı.
- Profil, favori (The Matrix) ve PIN yerinde; profil düzenleme eski PIN'i sordu ve kabul etti (`02-guncelleme-sonrasi.jpg`).
- FATAL 0, VerifyError 0, ANR 0.
- Denenmedi: izleme geçmişinin korunması (sanal cihazda video kaynağı yoktu).
