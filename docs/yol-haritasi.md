# Play — Yol haritası ve çalışma sistemi

> Bu dosya Play'in **uzun vadeli planının tek doğru kaynağıdır.** Her görev (Claude, Antigravity, masaüstü Claude) başlamadan önce bunu okur. Bir karar değişirse aynı işte bu dosya güncellenir.
> Son güncelleme: 2026-12-13. Durum: **1.4.0 yayınlandı (2026-12-13, etiket `v1.4.0`; sahte bitiş, Resim içinde resim, Play Özeti, altyazı otomatik senkronu). 1.4.1 `ozellik/1.4.1` dalında hazır (6. bölümdeki 2026-12-13 "1.4.1 hazırlandı" maddesi); birleştirme/etiket/yayın kullanıcı onayı bekler.** Kod yazılmadan önce ilgili aşamanın şartnamesi yazılır ve kullanıcı onaylar.

## 1. Hedef
- Play'in pürüzsüz, kusursuza yakın çalışması. Hiçbir uygulama tamamen hatasız olmaz (eklentiler üçüncü taraf sitelere bağlı); hedef **hatalar kullanıcıya ulaşmadan yakalansın, ulaşırsa hemen görülüp çabuk düzeltilsin.**
- Play'den ek gelir (geliştirmenin kullanıcıyı finansal olarak zorlamaması).
- Acele yok: bir özellik bir ya da iki gün sürebilir. Önce altyapı, sonra özellik.

## 2. Çalışma sistemi (her özellik bu 7 adımdan geçer)
1. **Konuşma** (kullanıcı + Claude): ne, neden, "bu olmadan uygulama çalışır mı?"
2. **Şartname** (Claude yazar): ekranlar, düğmeler, her durum (internet yok, eklenti cevap vermiyor, TV kumandası, uzun Türkçe metin, iki dil) ve **kabul maddeleri** ("şu yapılınca şu görünmeli", tek tek kontrol edilebilir).
3. **Onay** (kullanıcı): onay olmadan yapım başlamaz.
4. **Yapım** (Antigravity ya da masaüstü Claude): küçük parçalar, ≤45 dk, tahmin yok, şartnameye göre. Tek kopyalanabilir blok prompt + model önerisi.
5. **Doğrulama** (Claude): GitHub'daki kodu, testleri ve duman testini inceler; kabul maddelerini tek tek işaretler. Bir madde tutmazsa geri döner.
6. **Beta:** Telegram'dan 3–5 gönüllü dener. Kullanıcı tester olmaz.
7. **Yayın ve duyuru:** yalnızca betada sorun yoksa ve kullanıcı açıkça onaylarsa. Release sonrası README "APK İNDİR" bağlantısı güncellenir.

Değişmez kurallar: main'e birleştirme ve release yalnızca kullanıcı onayıyla; force push yok; silme komutları yok; `local.properties`, keystore, API anahtarları asla commit/log; URL/çerez/token loglanmaz; video kaynağı/eklentisi gömülmez (istisnalar: 2 altyazı addon'u + kullanıcının kendi katalog addon'u); Google Play'e konmaz.

## 3. Aşamalar (önerilen sıra)

### Aşama 0 — Temel sağlamlaştırma (yeni özellikten önce)
- Otomatik hata raporu (kullanıcı izniyle; adres ve kişisel veri yok).
- "Sorun bildir" düğmesi (teşhis bilgisi Telegram/e-posta).
- GitHub'da her gönderimde otomatik derleme + test (bozuk kod ana dala girmesin).
- Beta kanalı (Telegram gönüllüleri; ileride destekçilere "erken erişim").
- Web görünümünde TV/kumanda desteği (şartname: docs/sartname-web-kumanda.md): Parça 1 (sanal imleç, ok tuşları, tıklama, kaydırma), Parça 2 (ekran klavyesi, Geri sırası) ve Parça 3 (tam ekranda imleç, otomatik tam ekran betiği) tamamlandı; TV kutusunda test edildi/edilecek.
- Açık hatalar: (a) TV kutusunda "Eklenti API'si bulunamadı" (CsDexLoader.loadApis boş; hata metni koda Türkçe gömülü, string resource olmalı); (b) arkadaşın sağlayıcı seçimi sorunu, 1.1.4'te yeniden denenecek; (c) bir sonraki duyuruya Telegram adresi: https://t.me/+o-RFlV4U3UY5NGU8

### Aşama 1 — Yeni bölüm bilgisi (ücretsiz)
- "İzlemeye devam et" kartında turkuaz **"Yeni bölüm"** rozeti; karta basınca o bölüm oynar.
- Detay ekranında "Son bölüm: S3 B5 · 2 gün önce" ve "Sonraki bölüm: 28 Ekim".
- Veri: TMDB (günde bir kontrol); yalnızca CloudStream'den açılan dizilerde eklentinin bölüm listesi (en iyi çaba, `CsNextEpisodeFinder`).
- Dikkat: bölüm TMDB'de yayınlansa da altyazılı/dublajlı kaynaklar günler sonra düşebilir; rozet birkaç saat gecikmeli gösterilebilir.
- **Karar (2026-10-21):** hem rozet hem ayrı **"Yeni bölümler" rafı** olacak. Raf yalnızca en az bir yeni bölüm varsa görünür (boş raf gösterilmez); şartnamede raf konumu ve sıralama netleştirilir.

### Aşama 2 — Gelir altyapısı
- "Geliştiriciyi destekle" düğmesi (Patreon / Shopier / Papara; **kullanıcı araştırıyor, acil değil**, şartname yazılmadan önce seçilir).
- **Destekçi kodu:** kod = ad + bitiş tarihi, geliştiricideki gizli anahtarla imzalı; uygulama yalnızca açık anahtarla cihazda doğrular (sunucu yok). Girişi Ayarlar > Hakkında içinde (Ayarlar'a yeni ana kalem yok).
- Destekçi özellikleri herkese **görünür ama kilitli** ("Destekçilere özel" + Destekle düğmesi). Süre bitince sessizce kilitlenir.
- Destekçilere özel: yeni bölüm **bildirimi** ve **"Bu hafta çıkacaklar" takvimi** (günlük arka plan kontrolü, cihazda), özel temalar/ikonlar, "Destekçi" rozeti, erken erişim, özel Telegram kanalı.
- Dürüst sınır: GPL-3.0 ve açık kod nedeniyle uygulama içi kilit kırılabilir; bu aşama için yeterli kabul edildi. Gerçek koruma yalnızca sunucu tarafı hizmetle mümkün (Aşama 4).
- Ücretli modele geçmeden önce **avukat görüşü** alınması önerildi (içerik değil yazılım/hizmet için ücret; telif riski).

### Aşama 3 — Bağlantılar (Trakt, Simkl)
- Trakt ve Simkl (ücretsiz kalır).
- **Watch List ayrı kalır:** kullanıcı kararı (2026-10-21), Watch List ile Play karıştırılmaz; kendi başına bir uygulama olarak ilerler. İleride ihtiyaç doğarsa ayrıca konuşulur.
- Misafir modu: giriş yapmadan her şey bugünkü gibi çalışır.
- Not: CLAUDE.md "Kapsam dışı" listesinde "tracker" ve "profil/kilit" var; bu aşamaya başlarken kural güncellenir.

### Aşama 4 — Hesap ve bulut (kullanıcı sayısı artınca)
- Kullanıcı adı + şifre girişi, bulut eşitleme (eklentiler, ayarlar, geçmiş), çoklu profil/çocuk profili, telefondan TV'ye Cast, bulutta altyazı çevirisi, kişisel öneri rafları.
- Sunucu tarafı destekçi kontrolü (cihaz sınırı 2–3). Sunucu maliyeti ve bakımı gerektirir.

## 4. Açık sorular (kullanıcıdan beklenen)
1. Ödeme sitesi: kullanıcı araştırıyor (Aşama 2 şartnamesinden önce gerekli).

## 5. Günlük ritim
- Her gün tek konu, 20–30 dk konuşma. Konuşulanlar bu dosyaya işlenir.
- Bir aşamanın şartnamesi bitip onaylanınca yapım başlar; yapım sürerken sıradaki aşama konuşulur.

## 6. Karar günlüğü
- 2026-10-21: Yeni bölüm için hem rozet hem "Yeni bölümler" rafı. Ödeme sitesi kullanıcı araştırınca seçilecek.
- 2026-10-21: Watch List, Play'e karıştırılmaz; ayrı bir oluşum olarak kalır.
- 2026-10-21: Gelir için bağış/destekçi modeli ile başlanır; hesap + bulut sonraya. Çalışma sistemi (yukarıdaki 7 adım) ve bu dosya oluşturuldu.
- 2026-10-23: Kullanıcı kararı 2026-10-23: addon sayfası (Nuvio addon ayrıntı sayfası, katalog aç/kapat ve içerik sayısı) ve altyazı listesi tekrar düzeltmesi (mükerrer altyazıları tekilleştirme, kaynak yanına ayırt edici ekleme) 1.1.7 için onaylandı.
- 2026-10-25: Çok sağlayıcı ve torrent kaynaklarında donma/ANR sorunu giderildi (SourceRanking decorate-sort, StreamLog.hostOf koruması, SourceCoordinator önbellek & conflate); 1.1.10 normal sürümü yayınlandı.
- 2026-10-25: Kullanıcı kararı 2026-10-25: oynatma hızı (Parçalar paneli, oturumluk, 0.75×–2×, üst çubuk rozeti) ve zaman çizelgesinde odak çerçevesi yok, odakta tutamaç büyür (1.4 kat) kuralları uygulandı (1.1.11).
- 2026-10-25: Kullanıcı kararı 2026-10-25: yan menü kapalıyken simge şeridi, odakla açılır, içeriğin üstüne biner.
- 2026-10-28: Kullanıcı kararı 2026-10-28 (eksikler-4, dal `ozellik/eksikler-4`, yayınlanmadı): Detay'da film/bölüm indir düğmesi (indirme modunda kaynak listesi), hız testinin sade istemci + yedek sunucu ile düzeltilmesi ve Wi-Fi senkronizasyonu (aynı ağdaki iki cihaz; kurallar CLAUDE.md "Wi-Fi senkronizasyonu"). Cihaz testi kullanıcıda; sonuç `docs/dogrulama-eksikler-4/SONUC.md`.
- 2026-10-28: Kullanıcı kararı 2026-10-28: bulut hesabı senkronizasyonu kaynakları da taşır (aynı hesaptaki cihazlar eklentilerini paylaşır; eksik kaynak onayla kurulur, ortak kaynakta `updated_at`'e göre yeni olan kazanır); Wi-Fi senkronizasyonu internetsiz/hesapsız durum için kalır. Kurallar CLAUDE.md "Bulut hesabı senkronizasyonu"; sonuç `docs/dogrulama-bulut-kaynak/SONUC.md`. (Aşama 4'teki "bulut eşitleme (eklentiler)" maddesinin hesaplı kısmı böylece başladı.)
- 2026-10-28: Kullanıcı kararı 2026-10-28 (dal `ozellik/eksikler-4`, yayınlanmadı): ortak geliştiricinin 1.1.47 sürümündeki TheIntroDB v4 intro/özet/jenerik/önizleme atlama özelliği tam sürüm olarak alındı (düğmeler, isteğe bağlı otomatik atlama, dört tür anahtarı); OCR jenerik algısı alınmadı. Kural 5 istisnası olarak kayda geçti. Kurallar CLAUDE.md "İntro/özet/jenerik atlama"; sonuç `docs/dogrulama-atla/SONUC.md`.
- 2026-10-29: Kullanıcı kararı 2026-10-29 (dal `ozellik/neon-dpad-1.2.1`, yayınlanmadı): tüm ekran boyutlarında yüzen hap üst menü (Ana sayfa, Ara, Canlı TV, Kütüphane, Ayarlar, profil avatarı); alt menü ve yan menü kaldırıldı (2026-10-25 simge şeridi kararının yerini alır). Kumanda köprüleri `contentFocusRequester` / `topBarFocusRequester`, odak motoru `tvFocusableScaleGlow`. Kanıt: `docs/dogrulama-neon/SONUC.md`.
- 2026-11-03: Kullanıcı kararı 2026-11-03 (dal `feat/devam-et-sil`): Ana sayfadaki "İzlemeye devam et" kartını basılı tutarak (dokunmatikte uzun basma, kumandada Tamam tuşunu ~0.5 sn basılı tutma veya kumandada Menü tuşu) onay penceresiyle listeden kaldırma özelliği onaylandı. Dizide kart silinince o dizinin tüm bölüm kayıtları silinir; onay penceresinde odak varsayılan olarak "Vazgeç"te başlar. Geri = Vazgeç.
- 2026-11-03: Kullanıcı kararı 2026-11-03 (dal feat/devam-et-sil-senkron): "İzlemeye devam et"ten silinen içeriğin Wi-Fi veya bulut senkronunda diğer cihazdan geri gelmesini engelleyen mezar taşı (tombstone) senkronizasyonu onaylandı. Room şeması ve veritabanı sürümü değiştirilmeden, DataStore üzerinde profil başına silme kaydı {userId, profileId, tmdbId, type, deletedAt} tutulur (en çok 500 kayıt, 90 gün saklama). Senkron yüküne (LocalProfileTransfer) varsayılanı boş liste olan deletedHistory alanı eklenir; LocalSyncMerge kuralıyla deletedAt >= lastWatchedAt olan geçmiş kayıtları birleşik sonuçtan elenir ve yerel veritabanından silinir; silindikten sonra tekrar izlenen içerik (lastWatchedAt > deletedAt) geri gelir.
- 2026-11-04: Kullanıcı kararı 2026-11-04 (dal `feat/torrent-yukleme-ekrani`): Yalnızca torrent kaynağı (magnet/infoHash, TorrentEngine yolu) açılırken ilk görüntü gelene kadar çalışan özel yükleme ekranı. Zemin filmin TMDB yatay sahnesi + ~%50 #07111A perde (sahne yoksa düz #07111A); ortada filmin logosu kendi renklerinde, iki katman (soluk/nefes alan + gerçek ilerlemeyle soldan sağa tam opak); logo yoksa #00E5FF büyük kalın film adı aynı dolumla; BAŞKA HİÇBİR YAZI/DÜĞME/HIZ YOK; ilk karede dolum %100 ve ~300 ms solma; seek/tamponlama/aynı akış yeniden hazırlama/doğrudan kaynakta çıkmaz; hata olursa sessizce eski yükleyici.
- 2026-11-09: 1.2.8 sürümü: Depo kataloglarından Nuvio eklenti deposu yükleme düzeltmesi, torrent açılışındaki nadir hata giderimi, açılış hatasını daha iyi tespit edebilmek için tanı bilgisi ve MegaWio eklenti depo ekleme isteği (onay penceresi ve güvenlik kuralları). Sıradaki: modçu katkıları (kod gelince incelenecek).
- 2026-11-10: 1.2.9 Paket 1 (Canlı TV, Devam et, Veri yönetimi) yapıldı; Paket 2 sırada.
- 2026-11-11: 1.3.0 sürümü tamamlandı (Paket 1..8, Watch Party, sessiz fragman karuseli, Türkçe ses/dublaj iyileştirmeleri, kaynak sağlığı, yeni bölüm bildirimleri, 6 tema, gruplu Ayarlar, DNS ve hız testi). Durum: tamam, yayın onayı bekliyor.
- 2026-11-13: Kullanıcı kararı 2026-11-13 (dal `feature/bolumler-paneli`, yayınlanmadı): oynatıcıda dizi için sağdan açılan **Bölümler paneli** (kumanda: Yukarı/Aşağı gezer, Tamam açar, Sol/Sağ sezon, Geri kapatır; dokunmatikte satır, sezon okları ve videoya dokunarak kapatma); panelden bölüm geçişinde eski bölüm izlendi sayılmaz; liste kaynağı eklentinin kendi listesi, TMDB, çevrimdışında indirilenler. Emülatörde doğrulandı; tek hata (panel kapanınca odak kaybı) düzeltildi. Kurallar CLAUDE.md "Oynatıcı: Bölümler paneli"; kanıt `docs/dogrulama-bolumler/SONUC.md`.
- 2026-11-13: Kullanıcı kararı 2026-11-13: **Canlı TV kompakt kanal ızgarası + kategori alt menüsü** (1.3.2). Kanal seçenekleri kartta ⋯ düğmesinde/uzun basışta; sütun sayısı yazı ölçüsüne göre azalır. Yayın APK'siyle emülatörde doğrulandı; iki hata (kesilen etiket, 2.0 yazıda kesilme) düzeltildi. Kural CLAUDE.md "Canlı TV"; kanıt `docs/dogrulama-canli-grid/SONUC.md`.

- 2026-12-12: Kullanıcı kararı 2026-12-12 (1.3.4, dal `ozellik/1.3.4`, yayınlanmadı): **Gece modu** (Parçalar > Ses; diyalog netleştirme, kalıcı, varsayılan kapalı) ve **Uyku zamanlayıcısı** (Parçalar; 15/30/60 dk, Bölüm/Film sonunda; oturumluk) kural 5 istisnası olarak onaylandı; yaş sınıfı etiketinin kaynak değişiminde ekranda kalması düzeltildi. Kurallar CLAUDE.md "Oynatıcı: Gece modu ve uyku zamanlayıcısı"; kanıt `docs/dogrulama-1.3.4/SONUC.md`.
- 2026-12-12: Kullanıcı kararı 2026-12-12 (1.4.0, dal `ozellik/1.4.0`, yayınlanmadı): kaynak değişince oynatıcının kendiliğinden kapanıp filmin "izlendi" sayılması düzeltildi (**sahte bitiş** kuralı: oynamadan biten yükleme kayıt yazmaz, kapanmaz; kaynak reddedilir, önceki/sıradaki kaynağa aynı saniyeden geçilir) ve **Resim içinde resim** (yalnızca dokunmatik, Ayarlar > Oynatıcı anahtarı, varsayılan açık) kural 5 istisnası olarak eklendi. Kurallar CLAUDE.md "Oynatıcı: sahte bitiş" ve "Oynatıcı: Resim içinde resim"; kanıt `docs/dogrulama-1.4.0/SONUC.md` (sahte bitiş dalı cihazda tetiklenemedi: kısa kaynaklar o gün açılmadı; birim testli).
- 2026-12-12: 1.4.0 ek tur (dal `ozellik/1.4.0`, yayınlanmadı): "neler yeni" metni 1.3.4 maddeleriyle tamamlandı; PiP'te ekran kapanınca duraklatma; PiP'ten büyütüp Geri ile uygulamaya dönüş; başlangıç konumunu yok sayan (sarılamayan) kaynağın "devam et" kaydını bozması düzeltildi; sahte bitiş yolu debug `play_test_start_ms` ile cihazda kanıtlandı. Kanıt `docs/dogrulama-1.4.0/SONUC.md` "Ek doğrulama".
- 2026-11-07: Katkı önerisi (Arcana Drama geliştiricisi banadabi): dokunmatik oynatıcıda dikey/yatay tam ekran seçimi, oturum/sonraki bölüm boyunca yön koruma ve yatay ayardan ayrı dikey sığdırma. Varsayılan/TV yatay davranışı ve kaynak motorları korunur; birleştirme/yayın bakımcı incelemesine aittir.
- 2026-12-12: Kullanıcı kararı 2026-12-12 (1.4.0 3. adım, dal `ozellik/1.4.0`, yayınlanmadı): **Play Özeti** (yıllık izleme özeti; yalnızca yerel `watch_history`, profil ekranından tek satır, paylaşılabilir 1080×1920 kart, profil adı yok) kural 5 istisnası olarak eklendi. Kurallar CLAUDE.md "Play Özeti"; kanıt `docs/dogrulama-1.4.0/SONUC.md` "Play Özeti".
- 2026-12-12: İndirileni dışarı aktarma 1.4.0'dan çıkarıldı (Kullanıcı kararı 2026-12-12: indirilenler yalnızca Play içinde çevrimdışı izlenir).
- 2026-12-12: 1.4.0 düzeltmeleri (dal `ozellik/1.4.0`): Play Özeti satırı açılıştaki profil kapısında gizlendi, yalnızca uygulama içi profil ekranında ve profil adıyla görünür; "oynatirken kurtarma karari" günlüğü tam akış adresi yerine karar türü + eklenti + ana makine yazar. Kanıt `docs/dogrulama-1.4.0/SONUC.md` "Düzeltmeler".
- 2026-12-13: Kullanıcı kararı 2026-12-12 (1.4.0 5. adım, dal `ozellik/1.4.0`, yayınlanmadı): **altyazı otomatik senkronu** yapılır (önceki "yapılmaz, ertelendi" kararı değişti); yalnızca kullanıcı Altyazı > Senkron > "Otomatik eşitle"ye basınca, yalnızca harici altyazıda; konuşma etkinliğiyle kayma (±60 sn) + kare hızı oranı, güvenilmezse hiçbir şey değişmez; `subtitle_offset.rate` (DB v9). Kural 5 istisnası. Aynı adımda: Örümcek-Adam'ın öğrenilmiş kaynak kaydı temizlendi, kalan 6 log satırı yalnızca ana makine yazar. Kurallar CLAUDE.md Faz 4 / A "Otomatik eşitleme"; kanıt `docs/dogrulama-1.4.0/SONUC.md` "Altyazı otomatik senkronu".
- 2026-12-13: **1.4.0 yayınlandı** (PR #9 birleştirme commit'i `dcb32fb`, ağacı 9172f74 ile aynı; etiket `v1.4.0`; release varlıkları `Play-1.4.0.apk` + `Play-1.4.0-SHA256.txt`, SHA-256 `206f94a1…0313`). 1.3.3 → 1.4.0 uygulama içi güncelleme yolu temiz bir LDPlayer örneğinde denendi (DB 8 → 9, profil/favori/geçmiş korundu); kanıt `docs/dogrulama-1.4.0/SONUC.md` "Yayın". **Sonraki sürüme (1.4.1) kalanlar:** (1) Watch List bağlantısı (kapsamı ayrıca konuşulur; 2026-10-21 "ayrı kalır" kararı şimdilik geçerli); (2) altyazı otomatik eşitlemede yakın kare hızı oranları benzer skor verdiğinde kayması sıfıra en yakın olanın seçilmesi; (3) gömülü altyazının referans olarak kullanılması (Media3 gömülü satırları gizli okunamıyor; `cueReference` hazır ve testli); (4) `PluginStreamProvider.kt:156` log satırının release derlemesinde kapatılması (kullanıcı kararı: 1.4.0'da kaldı); (5) bekleyenler: eski altyazı devam / yanlış film yaması, Canlı TV dar ekranda "Yenile" çökmesi.
- 2026-12-13: **1.4.1 hazırlandı** (dal `ozellik/1.4.1`, versionCode 53; birleştirme/etiket/yayın yok, kullanıcı onayı beklenir). Yapılanlar: Canlı TV başlığı dar ekranda çökmüyor (düğmeler gerekirse alta iner); oynatıcı açıkken içerik değişince altyazı yeni içeriğe geçer (onNewIntent'te yeniden kurulum, Canlı TV zap'ta `retarget`, TMDB'siz içerik için `ContentIdentity`); "Devam et" seçilen altyazıyı ve senkronu geri getirir; otomatik eşitlemede yakın oranlarda sıfıra en yakın kayma (yukarıdaki (2) maddesi); `PluginStreamProvider` parmak izi satırı yalnızca debug'da (yukarıdaki (4) maddesi); (5) maddesindeki bekleyenler kapandı. Kalanlar: (1) Watch List, (3) gömülü altyazı referansı. Kanıt `docs/dogrulama-1.4.1/SONUC.md`.
- 2026-12-13: Kullanıcı kararı 2026-12-13 (1.4.1'in son işi, dal `ozellik/1.4.1`; birleştirme/etiket/yayın yok): **bölüm ve film izleme ilerlemesi** (Detay'daki bölüm kartlarında çubuk + "Tamamlandı" / "%45" / "İzlenmedi", filmde Oynat'ın altında, oynatıcıdaki Bölümler panelinde yarım bölüm yüzdesi) kural 5 istisnası olarak yapıldı; yalnızca yerel `watch_history`, şema/ağ değişmedi. Kanıt `docs/dogrulama-1.4.1/SONUC.md` "İzleme ilerlemesi". **Sonraki sürüm (1.4.2) listesi:** (1) eklentilerin kendi log çıktılarının (`PlayPlugin [log]/[warn]`) release'te kapatılması; (2) telefonda 1.3 yazı ölçeğinde Canlı TV "Kanal ara" kutusunun iki satıra sarması; (3) Watch List bağlantısı (kapsamı ayrıca konuşulur); (4) gömülü altyazının otomatik eşitlemede referans olarak kullanılması.
- 2026-12-13: **1.4.1: oynatıcıdan dönüşte Detay odağı düzeltildi** (dal `ozellik/1.4.1`; birleştirme/etiket/yayın yok). Oynatıcıdan Geri ile Detay'a dönünce odak üstteki Geri düğmesine düşüyor, Aşağı ile bölüm listesine inilemiyordu; **1.4.0 release APK'sında da aynı** (gerileme değil, eski sorun). Artık odak oynatılan bölümün satırına (dizi) ya da Oynat'a (film) dönüyor; TMDB ve CloudStream eklenti Detay'ında doğrulandı. Eklenti dizisinde izleme ilerlemesi de cihazda kanıtlandı (Manitux CloudStream deposu → WebDramaTurkey; test deposu ve test izleme kaydı kaldırıldı). Kanıt `docs/dogrulama-1.4.1/SONUC.md` "Oynatıcıdan dönüşte odak" ve "Eklenti dizisinde izleme ilerlemesi".
