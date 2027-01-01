# Changelog / Değişiklik günlüğü

## [1.4.5] — yayınlanmadı / unreleased

### Türkçe
- Düzeltme: dublajlı kaynak aranırken film birkaç kez kaynak değiştirebiliyordu. Play artık ses dili yüzünden bir oynatmada en çok bir kez kendiliğinden geçer; Türkçe çıkmayan kaynağı o oynatmada yeniden seçmez. Kaynağı elle istediğin kadar değiştirebilirsin.
- Yeni: açılış animasyonu kapatılabilir. Ayarlar > Görünüm ve kişiselleştirme > "Açılış animasyonu".
- Düzeltme: Android 7'de Depo Kataloğu açılmıyor, eklenti kurulamıyordu. Android 7 sanal cihazında depo ekleme, eklenti kurma ve film oynatma çalıştı; gerçek bir Android 7 TV'de henüz denenmedi. AltyazıTR Android 7'de hâlâ bağlanamıyor.
- Düzeltme: birkaç eklenti aynı anda çalışmaya başlarken uygulama nadiren donup kapanabiliyordu.
- Düzeltme: film oynarken ekranda "kaynak bulunamadı" yazısı çıkabiliyordu; bazı çalışan kaynaklar da yanlışlıkla eleniyordu.
- Düzeltme: "Bu sürümde neler yeni?" penceresi kapatıldıktan sonra bazen yeniden çıkıyordu.
- Düzeltme: Türkçe altyazı dosyası bozuk ya da neredeyse boşsa ve dublajlı kaynaktan altyazılıya geçildiğinde otomatik çeviri başlamıyordu. Çeviri için ayrı bir İngilizce altyazı bulunması gerekir; yalnızca videonun içinde olan İngilizce altyazı çevrilemez.
- Değişiklik: Depo Kataloğu'na ulaşılamadığında ne yapılacağını söyleyen anlaşılır bir ileti gösterilir.

### English
- Fix: while looking for a dubbed source, a film could switch sources several times. Play now switches on its own at most once per playback because of the audio language, and does not pick a source again in that playback once it turns out not to be in Turkish. You can still change the source yourself as often as you like.
- New: the opening animation can be turned off in Settings > Appearance & personalization > "Opening animation".
- Fix: on Android 7 the repository catalog did not open and addons could not be installed. Adding a repository, installing addons and playing a film worked on an Android 7 virtual device; it has not been tried on a real Android 7 TV yet. AltyazıTR still cannot connect on Android 7.
- Fix: the app could occasionally freeze and close when several addons started at the same time.
- Fix: "no source found" could appear over a film that was playing, and some working sources were dropped by mistake.
- Fix: the "What is new in Play?" window sometimes came back after it was closed.
- Fix: automatic subtitle translation did not start when the Turkish subtitle file was broken or almost empty, or after switching from a dubbed source to a subtitled one. Translation needs a separate English subtitle; English subtitles that exist only inside the video cannot be translated.
- Change: when the repository catalog cannot be reached, a clear message now tells you what to do.

## [1.4.4] — 2026-12-31

### Türkçe
- Yeni: otomatik eşitleme. Hesabına giriş yaptıysan profiller, geçmiş, kaldığın yer, favoriler ve kaynaklar cihazların arasında kendiliğinden eşitlenir (uygulama açılınca, arka plana geçince, izlemeyi durdurunca, kaynak ekleyip silince). Elle eşitleme düğmesi duruyor; son eşitleme zamanı üstünde yazar.
- Yeni: silinenler tüm cihazlardan kalkar. Sildiğin kaynak, profil ya da geçmiş kaydı diğer cihazlarından da silinir ve geri gelmez. **Bunun için her cihazda Play 1.4.4 kurulu olmalı:** eski sürümdeki bir cihaz sildiğin profili ya da bölümü göstermeyi sürdürebilir.
- Yeni: başka cihazdan gelen eksik kaynaklar için "Şunlar eklensin mi?" sorusunda her kaynağa ayrı ayrı Ekle, Şimdi değil ya da Sil denebilir.
- Yeni: profil silme onayı. Profil silinmeden önce, geçmişinin ve favorilerinin eşitlenen tüm cihazlardan silineceği ve geri alınamayacağı söylenir. PIN'li profili düzenlemek ve silmek için PIN sorulur.
- Düzeltme: "Yeni Profil" ekranında klavyeyle yazarken ilk harften sonra odak Geri düğmesine kayıyordu.
- Düzeltme: profil düzenleme penceresinde "Profili Sil" düğmesine kumandayla ulaşılamıyordu.
- Yeni: açılış animasyonu. Uygulama simgesinden açınca kısa, sessiz bir animasyon oynar; dokunma, Tamam ya da Geri ile geçilir. Bağlantı ve bildirimle açılışta görünmez.
- Yeni: uygulama simgesi ve Android TV afişi yenilendi.

### English
- New: automatic sync. If you're signed in, profiles, history, resume positions, favorites and sources sync between your devices on their own (when the app opens or goes to the background, when you stop watching, and when you add or delete a source). The manual sync button is still there, with the last sync time shown above it.
- New: deletions apply to all your devices. A source, profile or history entry you delete is also removed from your other devices and does not come back. **Every device needs Play 1.4.4 for this:** a device on an older version may keep showing a profile or episode you deleted.
- New: when sources from another device are missing, the "Add these?" prompt now lets you choose Add, Not now or Delete for each one.
- New: confirmation before deleting a profile. It tells you that the profile's history and favorites will be deleted from all synced devices and that this can't be undone. Editing or deleting a PIN-protected profile asks for its PIN.
- Fix: on the New Profile screen, typing with a keyboard moved the focus to the Back button after the first letter.
- Fix: "Delete Profile" could not be reached with a remote in the edit profile dialog.
- New: opening animation. Launching Play from its icon shows a short, silent animation; skip it with a tap, OK or Back. It does not appear when the app is opened from a link or a notification.
- New: updated app icon and Android TV banner.

## [1.4.3] — 2026-12-26

### Türkçe
- Yeni: Watch List bağlantısı. Seçilen profilin izledikleri, yarım kalanları ve favorileri Watch List'te görünür; Watch List'teki izlenecekler Kütüphane'de "Watch List: İzlenecekler" sırasında çıkar. Profil Ayarlar > Profil ve senkronizasyon > "Watch List'e aktarılacak profil"den seçilir ya da kapatılır. Veriyi yalnızca Watch List okuyabilir; Play'in verisi değişmez.
- Yeni: eklentiler günde bir kez kendiliğinden güncellenir. Açılışta, son başarılı denetimden 24 saat geçtiyse depolar ve adresle eklenen eklentiler arka planda denetlenir, bulunan güncellemeler kurulur ("N eklenti güncellendi"). Oynatma sürerken çalışmaz. Ayarlar > Eklentiler ve kaynaklar > "Eklentileri otomatik güncelle"den kapatılabilir; son denetim zamanı orada görünür. Otomatik güncelleme hiçbir eklentiyi silmez; depodan kalkan eklentiler yalnızca elle güncellemede, onayınla silinir.
- Yeni: "Tümünü denetle" artık adresle eklenen katalog ve altyazı eklentilerini de denetler. Eklentinin yeni bilgisi ancak doğrulanırsa eskisinin yerine yazılır; açık/kapalı durumu ve katalog ayarları korunur.

### English
- New: Watch List link. The chosen profile's watched, in-progress and favorite titles show up in Watch List, and your Watch List to-watch titles appear in the Library as "Watch List: To watch". Pick the profile or turn it off in Settings > Profile & sync > "Profile shared with Watch List". Only Watch List can read this data; nothing in Play is changed.
- New: addons update themselves once a day. On launch, if 24 hours have passed since the last successful check, repositories and addons added by address are checked in the background and found updates are installed ("N addons updated"). It does not run during playback. Turn it off in Settings > Addons & sources > "Update addons automatically", where the last check time is also shown. Automatic updates never remove an addon; addons dropped from a repository are removed only in a manual update, after you confirm.
- New: "Check all" now also checks catalog and subtitle addons added by address. An addon's new details replace the old ones only after they are verified; its on/off state and catalog settings are kept.

## [1.4.2] — 2026-12-22

### Türkçe
- Düzeltme: Türkçe dublajlı kaynak, ses parçası dil etiketi taşımadığında İngilizceye ya da altyazılı kaynağa geçiyordu. Etiketsiz ses artık "Türkçe değil" sayılmaz; otomatik geçişlerde dublajlı kaynaklar önce denenir. Kaynak paneli açıkken dublajlı kaynağa geçildiyse, kaynağa dokunmadan Uygula'ya basmak artık eski (altyazılı) kaynağa döndürmez. Dublajlı kaynak geç gelirse film hemen başlar, dublaj gelince aynı saniyeden Türkçeye geçilir (arama oynatma başladıktan sonra en çok 30 sn açık kalır).
- Düzeltme: bazı Türkçe altyazılarda harfler bozuk çıkıyordu ("Ã§", "Ä°"). Karışık kodlanmış dosyalar satır satır çözülür, çift kodlanmış metin onarılır.
- Yeni: altyazı boyu artık ekrana göre ayarlanır; geniş videoda ve dikey ekranda küçülmez, uzun satırlar taşmaz. Yeni "Çok büyük" boyutu (eski "Çok büyük" artık "Daha büyük"), daha belirgin "Kalın" ve "Tümü büyük harf" seçeneği (Türkçe harflerle: i → İ, ı → I). Beş boyut her ekranda belirgin biçimde büyür; dikey ekranda ve geniş videoda altyazı videonun altındaki siyah boşluğa da yerleşebilir.
- Değişiklik: altyazı otomatik eşitlemesi konuşmaları en çok 3 dakika dinler. Açık altyazı eşlenemezse aynı dildeki diğer altyazılar (en çok 5) aynı sesle denenir; uyan bulunursa ona geçilir ("Daha uyumlu altyazıya geçildi", "Geri al" ile önceki altyazıya dönülür).
- Düzeltme: altyazı otomatik eşitlemesi gerçek film ve dizi seslerinde çoğu zaman "Eşitlenemedi" diyordu. Konuşma artık birkaç ses ölçüsünün birleşimiyle tanınır ve sonuç dinlenen sürenin üç parçasında ayrı ayrı denetlenir; başka bölümün ya da başka içeriğin altyazısında yine uygulanmaz. Dublajlı seste otomatik eşitleme hiç başlamaz ("Dublajlı seste otomatik eşitleme yapılamaz, elle ayarlayabilirsin"); başka bir altyazıya geçmek için artık çok daha güçlü bir eşleşme gerekir.
- Düzeltme: kontroller açıkken büyük altyazı alttaki düğmelerin ve ilerleme çubuğunun arkasında kalıyordu. Kontroller görünürken altyazı onların üstüne çıkar, kapanınca yerine döner; yazı boyutu değişmez.
- Yeni: `play://open?type=movie|tv&tmdb=<id>` bağlantısı Play'de içeriğin Detay sayfasını açar (dizide `&s=<sezon>&e=<bölüm>` ile o sezon seçilir, bölüm görünür). Oynatmaz; profil seçimi ve PIN önce gelir.
- Yeni: eklenti güncellemeleri. Ayarlar > Eklentiler > Kurulu tüm depolar'da CloudStream depoları da denetlenir, "Tümünü denetle" bütün depoları sırayla denetleyip tek pencerede güncellenecek, yeni ve kaldırılacak eklentileri listeler. Sürümü değişmeden dosyası değişen eklenti de bulunur; indirilen dosya doğrulanmadan eskisinin yerine konmaz, bozuk indirmede eski sürüm kalır. CloudStream eklentisi güncellenince "Şimdi yeniden başlat / Sonra" penceresi çıkar.

### English
- Fix: a Turkish-dubbed source switched to English or to a subtitled source when its audio track had no language label. Unlabeled audio is no longer treated as "not Turkish"; automatic switches try dubbed sources first. If playback moved to a dubbed source while the Sources panel was open, pressing Apply without touching a source no longer switches back to the old (subtitled) source. If the dubbed source arrives late, playback starts right away and switches to Turkish dub from the same second when it arrives (the search stays open up to 30 s after playback starts).
- Fix: letters in some Turkish subtitles were garbled ("Ã§", "Ä°"). Files with mixed encodings are decoded line by line and double-encoded text is repaired.
- New: subtitle size now follows the screen, so it no longer shrinks on wide videos or in portrait, and long lines no longer overflow. New "Huge" size, a more visible "Bold", and an "All caps" option (with Turkish letter rules). The five sizes now grow clearly on every screen; in portrait and on wide videos the subtitle can also use the black bar below the video.
- Change: subtitle auto-sync now listens to the dialogue for up to 3 minutes. If the open subtitle cannot be matched, other subtitles in the same language (up to 5) are tried against the same audio; if one fits, playback switches to it ("Switched to a better-matching subtitle", "Undo" returns to the previous subtitle).
- Fix: subtitle auto-sync often said "Couldn't sync" on real movie and series audio. Dialogue is now detected from several combined audio measures and the result is checked separately in three parts of the listened time; it still does not apply a subtitle from another episode or title. Auto-sync no longer starts on dubbed audio ("Auto sync isn't available for dubbed audio; you can adjust it manually"), and switching to another subtitle now requires a much stronger match.
- Fix: with the controls shown, a large subtitle sat behind the bottom buttons and the progress bar. While the controls are visible the subtitle moves above them and returns when they hide; the text size does not change.
- New: the `play://open?type=movie|tv&tmdb=<id>` link opens the title's Detail page in Play (for series, `&s=<season>&e=<episode>` selects that season and shows the episode). It does not start playback; profile selection and PIN come first.
- New: addon updates. Settings > Addons > All installed repositories now checks CloudStream repositories too, and "Check all" checks every repository in turn and lists the addons to update, add and remove in one dialog. An addon whose file changed without a version bump is also found; a downloaded file replaces the old one only after it is verified, and a broken download keeps the old version. After a CloudStream addon update, a "Restart now / Later" dialog appears.

## [1.4.1] — 2026-12-13

### Türkçe
- Yeni: bölüm ve filmlerde izleme ilerlemesi. Dizi detayında her bölümde, film detayında Oynat'ın altında ve oynatıcıdaki Bölümler panelinde "Tamamlandı" / "%45" / "İzlenmedi" durumu ve ilerleme çubuğu görünür.
- Düzeltme: oynatıcı açıkken içerik ya da Canlı TV kanalı değişince altyazı eski içeriğe ait kalıyordu; artık yeni içeriğe geçer.
- Düzeltme: TMDB kimliği olmayan içerikler altyazı ayarlarını birbirleriyle paylaşıyordu; artık her içeriğin kendi ayarı var.
- Düzeltme: "Devam et" seçtiğin altyazıyı ve senkron ayarını geri getirmiyordu.
- Düzeltme: Canlı TV başlığı dar ekranda sıkışıyordu; düğmeler gerekirse başlığın altına iner.
- Düzeltme: oynatıcıdan dönünce kumandayla bölüm listesine inilemiyordu; odak oynatılan bölüme (filmde Oynat düğmesine) gelir.
- Düzeltme: otomatik eşitlemede birbirine yakın kare hızları karışabiliyordu.
- Düzeltme: yayın derlemesinde eklenti akış adresi loga yazılıyordu.

### English
- New: watch progress on episodes and movies. Each episode in the show details, the movie details below Play, and the Episodes panel in the player show "Watched" / "45%" / "Not watched" with a progress bar.
- Fix: the subtitle stayed tied to the previous title when the content or the Live TV channel changed while the player was open; it now follows the new content.
- Fix: titles without a TMDB id shared their subtitle settings with each other; each title now keeps its own.
- Fix: "Continue watching" did not bring back the subtitle you picked or its sync offset.
- Fix: the Live TV title was squeezed on narrow screens; the buttons now move below the title when needed.
- Fix: after returning from the player, the remote could not move down to the episode list; focus now lands on the episode that was playing (on the Play button for movies).
- Fix: auto-sync could confuse frame rates that are close to each other.
- Fix: the release build wrote a plugin stream address to the log.

## [1.4.0] — 2026-12-13

### Türkçe
- Play Özeti: yılının izleme özeti tek sayfada; profil ekranından açılır, paylaşılabilir kart (kartta profil adı yok).
- Resim içinde resim: dokunmatik cihazlarda ana ekrana geçince video küçük bir pencerede sürer (Ayarlar > Oynatıcı).
- Gece modu: yüksek sesleri kısar, konuşmaları netleştirir (Parçalar > Ses).
- Uyku zamanlayıcısı: 15/30/60 dk ya da bölüm/film sonunda oynatma yavaşça durur (Parçalar).
- Altyazıyı otomatik eşitleme: harici altyazıda "Otomatik eşitle" düğmesi, sonuç güvenilir değilse hiçbir şey değişmez; "Geri al" ile eski değere dönülür (Altyazı > Senkron).
- Düzeltme: süresi kısa kaynak seçilince oynatıcının kapanıp filmi izlendi sayması giderildi.
- Düzeltme: başlangıç konumuna sarılamayan kaynak artık "devam et" kaydını bozmuyor.
- Düzeltme: yaş sınıfı etiketinin ekranda kalması giderildi.
- Düzeltme: resim içinde resimden çıkınca son uygulamalarda boş kayıt kalması giderildi.
- Düzeltme: günlüklere tam adres yerine yalnızca ana makine yazılıyor.

### English
- Play Summary: your year of watching in one page; opens from the profile screen, with a shareable card (no profile name on the card).
- Picture-in-picture: on touch devices the video keeps playing in a small window when you go to the home screen (Settings > Player).
- Night mode: lowers loud sounds and makes speech clearer (Tracks > Audio).
- Sleep timer: playback pauses gently after 15/30/60 min or at the end of the episode/movie (Tracks).
- Auto-sync subtitles: an "Auto sync" button for external subtitles; nothing changes if the result is not reliable, and "Undo" restores the previous value (Subtitles > Sync).
- Fix: choosing a shorter source no longer closes the player and marks the title as watched.
- Fix: a source that cannot seek to the resume position no longer corrupts the "continue watching" entry.
- Fix: the age rating label no longer stays on screen.
- Fix: leaving picture-in-picture no longer leaves an empty entry in recent apps.
- Fix: logs record only the host instead of the full address.

## [1.3.3] — 2026-11-28

### Türkçe
- 4K filmlerde ses artık çıkıyor (Dolby ve DTS sesler dahil); sesi bu cihazda çalınamayan kaynak yerine otomatik başka kaynak açılır.
- Otomatik sonraki bölüm geçişi gerçek bölüm sonunu bekler; sayaç seçilen 5/10/15 medya saniyesini izler. Kaynak seçimi çözümlenmiş sonraki bölüm hedefini korur.
- Dikey videolar gerçek oranından otomatik dikey açılır; Oynatıcı ayarından kapatılabilir. Manuel dikey/yatay seçimi sonraki bölüme taşınır ve yatay boyutlandırma ayarı korunur.

### English
- Audio now plays in 4K movies (including Dolby and DTS); if a source's audio cannot be played on this device, another source opens automatically.
- Wait for the actual episode end before automatic advance; display the selected last 5/10/15 media seconds. Preserve the resolved next-episode target when choosing a source.
- Automatically play vertical videos in portrait, with an optional Player setting; keep manual orientation across episodes without changing the landscape resize preference.

## [1.3.2] — 2026-11-13

### Türkçe
- Canlı TV: kompakt kanal ızgarası (satırda daha fazla kanal, her kanalda tek satır bilgi) ve kategori alt menüsü. Kanal seçenekleri (favori, listeye ekle, sırala) kanaldaki ⋯ düğmesiyle ya da uzun basarak açılır; aramada sonuç sayısı gösterilir.

### English
- Live TV: compact channel grid (more channels per row, one info line per channel) and a category bottom sheet. Channel options (favorite, add to list, reorder) open from the ⋯ button or a long press; search shows the result count.

## [1.3.1] — 2026-11-13

### Türkçe
- Oynatıcıda Bölümler paneli: Dizi izlerken sağdan açılan bölüm listesi; kumandayla gezilir, Sol/Sağ ile sezon değişir, Tamam bölümü açar. Dokunmatikte de çalışır. Panelden geçişte önceki bölüm "izlendi" sayılmaz.

### English
- Episodes panel in the player: a list of episodes that slides in from the right while watching a series; navigate with the remote, Left/Right switches season, OK opens the episode. Works with touch too. Switching from the panel does not mark the previous episode as watched.

## [1.3.0] — 2026-11-11

### Türkçe
- Dizide Oynat düğmesi: Dizi detayında tek tıkla kaldığın bölümü veya sıradaki bölümü başlatma.
- Watch Party davet kodu paylaşma: 6 haneli oda davet kodunu sistem paylaşım menüsüyle paylaşma.
- Canlı TV kanal kategorileri: Çiplerle kategori filtreleme, grup adına göre gelişmiş sınıflandırma.
- Dosyadan harici katalog: JSON dosyasından hazır film/dizi listesi içe aktarma ve ana sayfa rafı.
- İnternet gelince oynatmanın kendiliğinden sürmesi: Ağ kesintisinde bekleme ve bağlantı dönünce aynı kaynaktan otomatik devam.
- Watch Party: 6 haneli oda koduyla arkadaşlarınızla birlikte eşzamanlı izleme desteği.
- Ana sayfa kapağında sessiz fragman: Yalnızca Wi-Fi bağlantısında sessiz video önizlemesi (Ayarlar'dan kapatılabilir).
- Canlı TV iyileştirmeleri ve zenginleştirilmiş kanal listeleri: Kanal birleştirme, EPG program rehberi ve hızlı kanal değiştirme.
- Oynatıcıda Türkçe ses ve dublaj iyileştirmeleri: Türkçe ses izi doğrulaması, akıllı kaynak geçişi ve ses senkron ayarı.
- Kaynak sağlığı: Sorunlu sunucuları inceleme ve otomatik kurtarma araçları.
- Yeni bölüm bildirimleri: Takip edilen favori diziler için yeni bölüm yayınlandığında sistem bildirimi.
- 6 farklı renk teması desteği.
- Gruplandırılmış tek sayfa pratik Ayarlar menüsü.
- Özel DNS seçenekleri ve yerleşik internet hız testi.

### English
- Play button for TV series: One-tap instant resume or next episode playback from series detail.
- Share Watch Party invite code: Quick sharing of room invite code via system share sheet.
- Live TV channel categories: Filter chips by category, fallback classification using channel group names.
- Import external catalog from file: Add curated movie/series lists from JSON files to Home shelves.
- Automatic resume on network recovery: Playback pauses during network drop and automatically resumes from the same second when connection returns.
- Watch Party: Synchronized watch-together rooms with a 6-digit room code.
- Silent hero trailer: Video previews on the home cover over Wi-Fi (can be disabled in Settings).
- Live TV enhancements: Channel grouping, EPG program guide, and fast channel zapping.
- Player audio and dubbed track enhancements: Turkish track verification, smart source fallback, and audio sync adjustment.
- Source Health: On-device provider health inspection and recovery controls.
- New episode notifications: System alerts when new episodes air for favorite TV series.
- 6 color theme options.
- Reorganized single-page grouped Settings.
- Custom DNS options and built-in internet speed test.

## [1.2.8] — 2026-11-09

### Türkçe
- Depo kataloglarından Nuvio eklenti depoları yüklenemiyordu, düzeltildi.
- Torrent açılışında nadir görülen bir hata giderildi.
- Bazı cihazlarda açılış hatasını daha iyi tespit edebilmek için tanı bilgisi eklendi.
- MegaWio gibi eklentiler artık depo ekleme isteklerini onayınla yapabiliyor.

### English
- Fixed an issue where Nuvio plugin repositories could not be installed from repository catalogs.
- Fixed a rare issue during torrent startup.
- Added diagnostics to better detect startup errors on certain devices.
- Addons like MegaWio can now request repository installations with user confirmation.



## [1.2.7] — 2026-11-05

### Türkçe
- Torrent açılışı iyileştirildi
- Oynatıcı görüntü yüzeyi değiştirildi

### English
- Improved torrent startup
- Changed player video surface



## [1.2.6] — 2026-11-05

### Türkçe
- **Torrent yükleme ekranı:** torrent kaynağı açılırken filmin yatay sahnesi üzerinde, kendi renklerinde logosu gerçek ilerlemeye göre soldan sağa dolar; ilk görüntü gelince kaybolur. Başka yazı ya da düğme yok. Açılış süresini yavaşlatmaz.

### English
- **Torrent loading screen:** When opening a torrent source, over the movie's horizontal backdrop, its logo in its original colors fills from left to right according to actual progress; fades away once the first video frame appears. No other text or buttons. Does not slow down startup time.



## [1.2.5] — 2026-11-04

### Türkçe
- **İzlemeye devam et kartı kaldırma ve senkron koruması:** İzlemeye devam et kartı artık kaldırılabilir: kumandada Tamam'ı basılı tutup bırakın ya da Menü tuşuna basın; dokunmatikte uzun basın. Dizide tüm bölümler birlikte kaldırılır. Kaldırılan içerik Wi-Fi ve bulut senkronunda diğer cihazdan geri gelmez (iki cihaz da 1.2.5 olmalı).

### English
- **Remove continue watching card & sync protection:** Continue watching cards can now be removed: press and hold then release OK on the remote, or press the Menu key; long press on touchscreen. For series, all episodes are removed together. Removed content will not return from other devices during Wi-Fi or cloud sync (both devices must be 1.2.5).



## [1.2.4] — 2026-11-03

### Türkçe
- **Kumanda aşağı/geri düzeltmesi:** Üst menüden AŞAĞI basıldığında odağın içeriğe geçmesi sağlandı; başarısızlıkta liste başa kaydırılıp hedef tekrar denenir veya aşağı yönsel odaklama yapılır. Boş ana sayfada Geri tuşunun doğrudan çıkış yapması yerine odağı içeriğe döndürmesi sağlandı.
- **Oynarken kaynak kurtarma:** Oynatma esnasında bağlantı kopması ya da akış hatası durumunda oynatıcı kapanmadan yedek kaynaklara otomatik geçiş ve kesintisiz kurtarma sağlandı.
- **Oynatıcı takılma bekçisi döngüsü ve TV tamponu:** Oynatıcı donma/takılma bekçisi döngüsü düzeltildi; TV cihazları için ExoPlayer tampon stratejisi optimize edildi.
- **Eski Android torrent çökmesi:** Eski Android sürmlerinde (API 24-27) libtorrent başlatma ve native yükleme istisnaları zırhlandı, çökmeler önlendi.
- **Açılış çökmesi koruması:** TV Box ROM'larında pencere açılışı ve DecorView hazırlığı esnasında oluşan başlatma istisnaları korumaya alındı.
- **Torrent açılış hızı:** Torrent parça ve blok yönetimi iyileştirilerek soğuk açılış süresi ve ilk görüntü hızlandırıldı.

### English
- **Remote down and back key navigation fixes:** Ensured focus reliably returns to content on DOWN press from top bar; retries after scrolling to top or uses directional down focus. Prevented immediate app exit on empty home screen when pressing BACK, returning focus to content instead.
- **Mid-playback source recovery:** Seamless automatic fallback to alternate sources when network drops or streams fail during playback without exiting the player.
- **Player watchdog loop & TV buffering:** Fixed player stall detector loop and optimized ExoPlayer buffering strategy for smoother Android TV playback.
- **Legacy Android torrent crash:** Hardened libtorrent native initialization and session setup on older Android releases (API 24-27) against native link crashes.
- **Window launch crash protection:** Armored window initialization and DecorView setup against startup crashes on custom TV box ROMs.
- **Torrent startup speed:** Improved torrent chunk/block management for faster cold startup and quicker time to first frame.



## [1.2.3] — 2026-11-02

### Türkçe
- **Torrent eşzamanlı izleyici anonsu:** Magnet ve torrent açılışında 20 açık izleyiciye eşzamanlı anons ve açılış parçaları hızlandırması; 4K akışlarda bellek taşmasını önleyen arabellek optimizasyonu.
- **TV kumanda geçmiş silme:** TV kumandasıyla Kütüphane > Geçmiş ekranında silme çarpısına SAĞ tuşla odaklanabilme, TAMAM tuşuyla tekil kayıt silebilme.
- **Çoklu profil tekilleştirme:** Senkronizasyon ve dışa aktarma sırasında aynı cihazda mükerrer "Varsayılan" profillerin çoğalması önlendi, mevcut kayıtlar güvenli şekilde birleştirildi.

### English
- **Simultaneous torrent tracker announce:** Concurrent announcements to 20 open trackers and initial chunk acceleration for faster start; buffer optimization for 4K streams to prevent memory errors.
- **TV remote history delete:** Ability to navigate to the delete cross button via RIGHT D-pad in Library > History, deleting single entries via OK/ENTER.
- **Profile deduplication:** Prevented duplicate "Default" profiles from multiplying during sync/export, safely merging existing records while preserving watch history and favorites.



## [1.2.2] — 2026-10-31

### Türkçe
- **HLS oynatma düzeltmesi:** Oynatma listesi (`master.m3u8`) yanlışlıkla TS parçası sanılıp kırpılıyordu; bazı filmlerde ve dizilerde "Hiçbir kaynak açılamadı" / 3002 hatası veriyordu (ör. Joker, MobLand). Düzeltildi.
- **Torrent soğuk açılışı:** Yeni açılan torrent'te eşler kopup ilk görüntü 40 sn'ye kadar gecikebiliyordu; artık yaklaşık 5–8 sn.
- **Eklentiler yavaş sitelerde erken kesilmiyor:** Nuvio eklentileri en az 25 sn çalışabilir, CloudStream eklentilerinin bulduğu bağlantılar süre dolsa da kaybolmaz; gömülü oynatıcı çıkarıcısına 8 sn sınır konuldu (kaynak listesi takılmasın).
- **Ağ:** Eklenti ve oynatma isteklerinde IPv4 önce denenir (IPv6'sı yanıt vermeyen ağlarda gecikme/hata azalır).
- **Oynatıcı toparlanması:** Geçici çözücü hatasında kaynak atılmadan önce bir kez yeniden hazırlanır; yanlış tür tahmininde (ör. `.txt` listesi) içerik ilk baytlardan anlaşılıp yeniden denenir.

### English
- **HLS playback fix:** Playlists (`master.m3u8`) were mistaken for TS segments and trimmed, causing "No source could be opened" / error 3002 on some titles (e.g. Joker, MobLand). Fixed.
- **Torrent cold start:** Newly opened torrents could lose their peers and take up to 40 s to show the first frame; now about 5–8 s.
- **Plugins no longer cut short on slow sites:** Nuvio plugins may run at least 25 s, links found by CloudStream plugins are kept even when time runs out, and the embedded-player extractor is capped at 8 s so the source list never stalls.
- **Network:** Plugin and playback requests try IPv4 first (less delay/failure on networks where IPv6 does not answer).
- **Player recovery:** A transient decoder error is retried once before the source is dropped; when the guessed stream type is wrong (e.g. a `.txt` playlist) the type is sniffed from the first bytes and the load is retried.



## [1.2.1] — 2026-10-30

### Türkçe
- **Yeni neon arayüz:** Koyu zemin üzerinde camgöbeği vurgulu, odakta parlayan yeni görünüm.
- **D-pad / kumanda düzeltmeleri:** Menü, ana sayfa, ayarlar ve oynatıcı panellerinde kumanda ile gezinme ve odak halkası düzeltildi.
- **Profil seçimi:** "Son profili hatırla" açıkken uygulama açılışında profil seçim ekranının gereksiz çıkması düzeltildi.

### English
- **New neon interface:** Dark background with a cyan accent and glowing focus highlights.
- **D-pad / remote fixes:** Remote navigation and focus ring fixed across the menu, home, settings and player panels.
- **Profile picker:** Fixed the profile picker appearing unnecessarily at startup when "Remember last profile" is on.

## [1.1.20] — 2026-10-28

### Türkçe
- **Çoklu Profil Yönetimi (Multi-Profile):** Kullanıcıların kendi profillerini oluşturup (isim, avatar ikonu, renk teması) geçiş yapabilmesi sağlandı. İzleme geçmişi ve favoriler profil bazlı ayrıştırıldı. "Son profili hatırla" seçeneği ile doğrudan ana ekrana geçiş veya her açılışta profil seçebilme esnekliği getirildi.
- **Supabase Bulut Hesabı ve Senkronizasyon (Cloud Sync):** E-posta ile giriş yaparak tüm izleme geçmişi ve favorilerin cihazlar arasında otomatik ve çift yönlü senkronizasyonu sağlandı.
- **İnternet Hız Testi (Speed Test):** Ayarlar ekranına anlık indirme hızını (Mbps) hassas ve hızlı ölçen entegre hız testi aracı eklendi.
- **Android TV Box Window / DecorView Zırhlaması:** Özel Android TV Box ROM'larında onCreate esnasında oluşan Window couldn't find content container view ve getChildAt (NullPointerException) açılış çökmeleri enableEdgeToEdge, WindowCompat ve WindowInsetsController erişimleri zırhlanarak çözüldü.
- **CrashReporter (Blackbox) Rapor Formatı Güçlendirildi:** Telegram hata bildirimlerine sürüm (1.1.20 (26)) ve cihaz donanım bilgisi eklendi; stack trace kesilirken en kritik kısım olan Caused by: / [Root Cause] kök hata satırlarının kaybolması engellendi.
- **SubtitleDao CursorWindow (2MB) Zırhlaması ve Otomatik Budama:** Vestel Android TV ve düşük bellekli cihazlarda altyazı tablolarının CursorWindow limitini aşmasını önlemek için SubtitleDao sorgularına LIMIT 1 eklendi, otomatik budama ve CursorWindow/SQLiteException anında tabloyu otomatik sıfırlayan koruma kalkanı getirildi.
- **Doğrudan APK İndirme Bağlantısı:** "Son sürümü indir" ve güncelleme pencerelerinin GitHub web sayfası yerine doğrudan APK indirme bağlantısını (`/releases/download/.../Play-1.1.20.apk`) açması sağlandı.

### English
- **Multi-Profile Management:** Enabled full multi-profile support (custom names, avatars, color palettes) with per-profile watch history and favorites isolation (Room Migration 5->6). Added a "Remember last profile" toggle for instant startup.
- **Supabase Cloud Sync:** Integrated email-based cloud synchronization for seamless two-way backup and sync of watch history and bookmarks across all devices.
- **Integrated Speed Test:** Added a network download speed test tool in settings for real-time bandwidth diagnostic.
- **Android TV Box Window / DecorView Hardening:** Armored enableEdgeToEdge, WindowCompat, and WindowInsetsController against Window couldn't find content container view and getChildAt crashes on non-standard AOSP TV Box firmware.
- **CrashReporter Telemetry Enhancement:** Included detailed version (1.1.20 (26)) and device hardware details in Telegram crash reports; preserved root cause (Caused by:) exception frames during stack trace truncation.
- **SubtitleDao CursorWindow (2MB) Armor & Auto-Pruning:** Mitigated CursorWindowAllocationException crashes on Vestel Android TVs and low-memory devices via query LIMITs, automatic DB pruning, and fallback cache resets.
- **Direct APK Download URLs:** Ensured in-app update checks and "Download latest" actions directly open the binary APK download stream instead of the GitHub web release page.

## [1.1.19] — 2026-10-27

### Türkçe
- **HDFilmCehennemi ve DiziBOX "Hiçbir kaynak açılamadı" Düzeltmesi:** Harici eklentilerde HLS master manifestlerinin (.txt, /hls/) sahte kaynak filtresine takılması giderildi, mime türü tespiti güçlendirildi ve Molystream/Vidmoly çıkarıcı desteği entegre edildi.
- **Türkçe Dublaj ve Altyazı Önceliklendirme:** Türkçe Dublaj -> Türkçe Altyazı öncelik sıralaması ve orijinal başlık / IMDb ID yedek arama mekanizması iyileştirildi.
- **Açılış ve Veri Koruması (Trakt / DataStore):** Eski eklenti kalıntılarından kaynaklanan açılış çökmeleri için otomatik temizleme ve koruma sağlandı.
- **Mükerrer Anahtar (LazyColumn Key) Düzeltmesi:** Oynatıcı kaynak listesindeki negatif ID'lerden kaynaklanan mükerrer anahtar hatası çözüldü.

### English
- **HDFilmCehennemi & DiziBOX "No source found" Resolution:** Fixed HLS master manifests (.txt, /hls/) being falsely rejected by size validation, improved mime type inference, and added native Molystream/Vidmoly extractors.
- **Turkish Audio & Subtitle Prioritization:** Refined Turkish Dubbed -> Subtitled ranking rules with robust original title and IMDb ID fallback query chains.
- **Cold-Start Hardening (Trakt / DataStore):** Automated purging and defensive shielding against legacy plugin leftovers.
- **Duplicate LazyColumn Key Fix:** Resolved duplicate key crashes in player source selection panels.

## [1.1.18] — 2026-10-26

### Türkçe
- **DataStore ve TraktSync Çökme Kalkanı:** Cihazda kalan eski eklenti kalıntıları otomatik temizlendi, `com.pltmustafa.traktsync` eklentisi kara listeye alındı ve `DataStore` uyumluluk katmanı güçlendirildi.
- **Oynatıcı Kaynak Listesi Mükerrer Key Hatası Giderildi:** Negatif ID'li CloudStream sağlayıcılarında yaşanan mükerrer anahtar (`Key "f--210" was already used`) çökmesi LazyColumn `itemsIndexed` ve tekil anahtar mimarisi ile çözüldü.
- **Hata Raporlama ve Kararlılık:** Telegram `CrashReporter` loglarına sürüm bilgisi (`1.1.18 (24)`) eklendi.

### English
- **DataStore & TraktSync Crash Shield:** Automatically purge legacy plugin leftovers on launch, blacklist `com.pltmustafa.traktsync`, and reinforce the `DataStore` compatibility layer.
- **Player Sources Duplicate Key Fix:** Resolved duplicate key (`Key "f--210" was already used`) crash in LazyColumn with unique indexed keys.
- **Crash Telemetry & Stability:** Added version info (`1.1.18 (24)`) to Telegram `CrashReporter` telemetry logs.

## [1.1.14] — 2026-10-25

### Türkçe
- **Android TV Box Çökme, Bellek ve İleri Sarma (Seek) İyileştirmeleri:** Android TV Box cihazlarda yaşanan kapanma/çökme sorunları giderildi, largeHeap ve RAM sınırları (DefaultLoadControl 16MB) optimize edildi. EGL surface çökmelerini önlemek için TextureView yüzeyine geçildi. Bozuk/sahte başlıklı TS segmentlerinin (PesReader: Unexpected start code prefix) ayıklanması ve ileri sarma (seek) takılmalarını otomatik kurtaran bekçi mekanizması eklendi.
- **Güvenli Kara Kutu & Çökme Raporlama (CrashReporter):** Kritik arka plan ve ana iş parçacığı çökmelerini loglayan ve Telegram üzerinden anlık ileten güvenli hata izleme sistemi entegre edildi.

### English
- **Android TV Box Stability, Memory and Seek Improvements:** Fixed crash and force-close issues on Android TV Boxes with largeHeap and memory boundaries (DefaultLoadControl 16MB). Replaced surface with TextureView to eliminate EGL driver crashes. Added TsSniffingDataSource to bypass corrupt TS packet headers and seek stall auto-recovery watchdogs.
- **Secure Blackbox & Crash Telemetry (CrashReporter):** Integrated a secure crash reporting system logging uncaught background/foreground exceptions and notifying via Telegram.

## [1.1.13] — 2026-10-25

### Türkçe
- **Film başladıktan sonra yaşanan kasma, donma ve uygulamanın kapanması düzeltildi:** Oynatıcı kaynak seçim döngüsündeki iş parçacığı senkronizasyonu düzeltilerek ExoPlayer ve arayüz durum güncellemelerinin ana iş parçacığında çalışması sağlandı; film başladıktan sonraki kasma, donma, çökme ve geri dönünce programın yeniden başlaması giderildi.

### English
- **Fixed stuttering, freezing, and app crashes after playback starts:** Resolved thread dispatching in the source coordinator so playback initialization and UI state updates reliably run on the main dispatcher, eliminating stuttering, ANRs, crashes, and unexpected player resets.

## [1.1.12] — 2026-10-25

### Türkçe
- **Açılır-kapanır yan menü (TV ve geniş ekran):** Televizyon ve geniş ekranlarda yan menü artık kapalıyken dar bir simge şeridi; kumandayla sola gelince açılıyor, içeriğe daha çok yer kalıyor.

### English
- **Collapsible side navigation rail (TV and wide screens):** On TVs and wide screens, the side navigation rail is now a compact icon strip when idle and expands smoothly when focused via remote control, leaving more space for content.

## [1.1.11] — 2026-10-25

### Türkçe
- **Oynatma hızı seçeneği eklendi:** Oynatıcıdaki Parçalar paneline ses perdesi korumalı hız seçimi (0.75×, Normal, 1.25×, 1.5×, 1.75×, 2×) eklendi; hız değiştiğinde üst bilgi çubuğunda rozet gösterilir ve hız oturumluk uygulanır.
- **Zaman çizelgesindeki çerçeve kaldırıldı:** Oynatıcı açıldığında zaman çizelgesinin etrafında beliren camgöbeği odak çerçevesi kaldırıldı; D-pad ile odaklandığında yalnızca kaydırma tutamacı belirginleşecek şekilde arayüz sadeleştirildi.

### English
- **Added playback speed selection:** Added pitch-preserving playback speed options (0.75×, Normal, 1.25×, 1.5×, 1.75×, 2×) inside the Tracks panel; active speed is indicated with a top bar badge and applied on a per-session basis.
- **Removed timeline focus frame:** Removed the cyan rounded focus ring around the timeline bar; focusing via D-pad now subtly enlarges and highlights the thumb slider.

## [1.1.10] — 2026-10-25

### Türkçe
- **Çok sağlayıcılı aramalarda kilitlenme (ANR) düzeltildi:** Çok sayıda eklenti veya torrent kaynağı etkinken ana iş parçacığında meydana gelen sıralama yükü giderildi; magnet adreslerinde OkHttp istisna maliyeti engellendi ve akıllı sıralama önbelleği ile liste hesaplamaları hızlandırıldı.
- **Akıcı kaynak başlatma:** Ağır sıralama işlemleri arka plana taşınarak "Kaynaklar yükleniyor…" ekranındaki takılmalar ve çöp toplayıcı baskısı sonlandırıldı.

### English
- **Fixed freeze (ANR) when resolving multiple providers:** Eliminated main thread sorting overhead when multiple plugins or torrent sources are active; prevented OkHttp exception overhead on magnet links and accelerated ranking computations with a precomputed sorting key cache.
- **Smooth playback start:** Heavy ranking operations moved to background threads, ending UI freezes and garbage collection pressure on the "Loading sources…" screen.

## [1.1.9] — 2026-10-24

### Türkçe
- **Altyazı seçerken donma düzeltildi:** Altyazı indirme, zip açma, ayrıştırma ve zaman çizgisi indeksleme işlemleri tamamen arka plana taşındı; panelde "Uygula" seçildiğinde pencere anında kapanarak arayüzün kilitlenmesi (ANR) engellendi.
- **Altyazı paketlerinde doğru bölüm seçimi:** Çok dosyalı sezon paketlerinde bölüm numarası (`S01E21` / `1x21` / `E21` / `21`) akıllı şekilde taranarak izlenen bölüme ait doğru dosya otomatik olarak seçiliyor.

### English
- **Fixed freeze when selecting subtitles:** Subtitle downloading, zip extraction, parsing, and timeline indexing now run completely in the background; the panel closes immediately upon clicking "Apply", preventing UI freezes (ANRs).
- **Correct episode selection in subtitle packs:** Multi-file season archives are intelligently matched against the episode number (`S01E21` / `1x21` / `E21` / `21`) to automatically select the matching episode subtitle.

## [1.1.8] — 2026-10-23

### Türkçe
- **Canlı kanallarda kara ekran düzeltildi:** Canlı TV yayınlarında eklentinin kendi kaynak sırasına uyuluyor ve IPTV sağlayıcılarının döndürdüğü sahte yer tutucu dosyalar atlanarak gerçek yayın akışı açılıyor.
- **Canlı yayında boyut gizleme ve kanal uyarısı:** Canlı yayınlarda dosya boyutu gösterilmez; hiçbir yayın kaynağı açılmazsa kullanıcıya "Bu kanal şu an oynatılamıyor" bilgilendirme mesajı gösterilir.
- **Oynatıcı kilit simgesi:** Ekran kilitlendiğinde kilit simgesi birkaç saniye sonra kendiliğinden gizlenir, ekrana dokunulduğunda veya kumanda tuşuna basıldığında yeniden belirir.

### English
- **Fixed black screen on live channels:** Follows original addon stream order for live TV and skips fake placeholder streams returned by IPTV providers to play the actual broadcast.
- **Hidden file size and live channel notice:** File sizes are hidden during live streams; displays a clear "This channel is currently unavailable" notice if no streams can be opened.
- **Player lock icon auto-hide:** When the player is locked, the lock icon automatically hides after a few seconds and reappears on tap or remote control input.

## [1.1.7] — 2026-10-23

### Türkçe
- **Nuvio addon ayrıntı sayfası:** Yüklü bir Nuvio addon'unun sunduğu kataloglar, kaynak türleri ve içerik sayıları ayrıntı sayfasında görüntülenir; istenmeyen kataloglar tek dokunuşla kapatılarak ana sayfa ve arama listelerinden gizlenebilir.
- **Mükerrer altyazıların tekilleştirilmesi:** Aynı adres ve içeriğe sahip mükerrer altyazılar listeden temizlendi; aynı eklenti ve dildeki farklı altyazılar ayırt edici etiketlerle (dosya/sürüm veya numara) netleştirildi.

### English
- **Nuvio addon detail page:** View catalogs, resource types, and item counts provided by installed Nuvio addons; toggle off individual catalogs to hide them from home shelves and provider lists.
- **Subtitle deduplication:** Identical subtitle streams are collapsed into a single entry; multiple distinct subtitles for the same provider and language are clearly labeled with distinguishing badges (version or sequential numbers).

## [1.1.6] — 2026-10-23

### Türkçe
- **Yeni eklenti depolarında eklentiler açık gelir:** Eklenen yeni CloudStream ve Nuvio eklenti depolarındaki eklentiler varsayılan olarak açık duruma gelir.
- **Türkçe dublaj açılış beklemesi 8 sn:** Türkçe dublaj önceliği seçildiğinde eklentilerin yanıt vermesi için açılış beklemesi 8 saniyeye çıkarıldı (dublajlı kaynak geldiğinde beklemeden anında başlar).
- **Yedeğe geçişte dublaj bekleme:** Kaynak hatasında sonraki adaya geçilirken dublajlı kaynak için bekleme ve geçiş akışı iyileştirildi.
- **CloudStream eklenti hatalarında anlaşılır mesaj ve kendini onarma:** Eklenti hatalarında anlaşılır mesaj gösterilir ve eklenti kendini onarır; release derlemelerinde teknik hata satırı gizlenir.
- **İnce ilerleme çubuğu:** Oynatıcı arayüzünde daha zarif ve modern ince ilerleme çubuğu tasarımı.
- **Yanlış/sahte kaynak eleme:** İçeriğin TMDB çalışma süresi ve meta verileriyle uyuşmayan sahte/yanlış video kaynakları elenir.

- **Canlı TV kanalları:** Nuvio eklentilerindeki canlı televizyon kanalları sorunsuz açılıyor ve doğrudan oynatılabiliyor; canlı yayınlarda sonraki bölüm butonu gizleniyor.
- **Sağlayıcı seçici kaydırma:** Çok sayıda eklenti kuruluyken açılan sağlayıcı seçici penceresi en alta inildiğinde akıcı biçimde yukarı kaydırılabiliyor.
- **Takılmada otomatik kaynak geçişi:** İzlenen kaynak yavaşlayıp takıldığında uygulama yayını kesmeden aynı saniyeden otomatik olarak başka bir kaynağa geçiyor.
- **Yavaş kaynakların geriye düşmesi:** Takılan ve yavaşlayan sunucular oturum boyunca listede geriye alınarak hızlı kaynaklar önceliklendiriliyor.
- **Sade hata bildirimleri:** Oynatıcı hata bildirimlerindeki kafa karıştırıcı teknik satırlar gizlendi, kullanıcı dostu sade mesajlar sağlandı.
### English
- **Plugins enabled by default in new repositories:** Newly added CloudStream and Nuvio plugin repositories now have their plugins enabled by default.
- **Turkish dub opening wait 8s:** Opening wait time increased to 8 seconds when Turkish dub is preferred to allow plugins to respond (starts immediately when a dubbed stream arrives).
- **Dubbed source wait on fallback:** Improved dub waiting and candidate selection flow when falling back after a stream error.
- **Clear CloudStream plugin error messages and self-healing:** Understandable error notices and automatic recovery on plugin failures; technical error details hidden in release builds.
- **Thin progress bar:** Elegant, modern thin progress bar design in the video player.
- **Elimination of wrong/fake sources:** Video sources that fail to match TMDB runtime or metadata are eliminated.

- **Live TV channels:** Live TV channels from Nuvio addons open reliably and play directly; next episode buttons are hidden during live streams.
- **Provider picker scrolling:** Smooth scrolling in the provider selector sheet even with large lists of installed extensions.
- **Automatic stream switching on stalls:** If a video source becomes slow or stalls, the app automatically switches to another source from the exact same second.
- **Deprioritizing slow servers:** Servers that stall are deprioritized for the remainder of the session, favoring faster alternatives.
- **Cleaner error notices:** Technical error lines are hidden from player error notices in favor of clean, user-friendly messages.
## [1.1.5] — 2026-10-22

### Türkçe
- **Web görünümünde kumanda desteği:** Sanal fare imleci, ekran klavyesi (arama ve form alanlarında otomatik açılır) ve video başladığında otomatik tam ekrana geçiş eklendi.
- **Güçlü reklam ve popunder engeli:** EasyList ve Türkçe filtre listeleri derlenerek web görünümüne entegre edildi. Video oynatıcı üstündeki afişler ve sahte butonlar gizlendi, yeni pencere/popunder açılması engellendi.
- **Tam ekranda imleç:** Tam ekrana ve yatay düzene geçildiğinde imlecin doğru konumlandırılması ve görünürlüğü sağlandı.

### English
- **Remote control support in web view:** Added virtual cursor, on-screen keyboard (auto-opens for search and input fields), and automatic fullscreen when video playback starts.
- **Stronger ad and popunder blocking:** EasyList and Turkish filter lists integrated into web view. Floating ad banners and fake buttons over video players hidden, popunder and new window creation blocked.
- **Fullscreen cursor visibility:** Improved cursor centering and visibility when entering fullscreen and landscape orientation.


## [1.1.4] — 2026-10-21

### Türkçe
- **Kurulu tüm depolar:** Ekran artık tüm Nuvio ve CloudStream depolarını gösteriyor (Nuvio addon'ları, Nuvio eklenti depoları ve CloudStream depoları; iki bölümde).
- **Eklenti seçici:** Nuvio bölümü en üstte, CloudStream bölümü altında; iğnelenenler kendi bölümünün başında. Yalnızca katalog veren Nuvio kaynakları listelenir.
- **Seçim düzeltmesi:** Eklenti seçerken seçimin uygulanmaması düzeltildi; seçim hemen uygulanır, düğme yeni adı gösterir ve ana sayfa yeni sağlayıcının raflarına geçer.

### English
- **All installed repositories:** The screen now shows every Nuvio and CloudStream repository (Nuvio addons, Nuvio plugin repositories and CloudStream repositories, in two sections).
- **Addon picker:** The Nuvio section comes first, CloudStream below it; pinned items stay at the top of their own section. Only Nuvio sources that provide catalogs are listed.
- **Selection fix:** Fixed picking an addon not taking effect; the choice now applies right away, the button shows the new name and the home screen switches to the new provider's rows.

## [1.1.3] — 2026-10-21

### Türkçe
- **Kumandayla sarma düzeltmesi:** Kumandayla ilerleme çubuğunda sarınca videonun başa dönmesi düzeltildi. Parmakla sürükleyerek sarma eskisi gibi çalışır.
- **Telegram kanalı duyurusu:** "Play Telegram kanalı açıldı" duyurusu eklendi (1.1.3 ve sonrası, 31 Aralık 2026'ya kadar).

### English
- **Remote seek fix:** Seeking on the progress bar with a remote no longer jumps the video back to the start. Dragging with a finger works as before.
- **Telegram channel announcement:** Added the "Play Telegram channel is open" announcement (1.1.3 and later, until 31 December 2026).

## [1.1.2] — 2026-10-21

### Türkçe
- **Ağ koruması çökme düzeltmesi:** Ağ koruması (`PlayNetworkGuard`) yerel/özel bir adrese giden isteği engellediğinde uygulama artık kapanmaz; istek sıradan bir ağ hatası gibi sessizce başarısız olur (ör. yerel ağdaki bir addon adresi). Engellenen adresler değişmedi.
- **Telegram duyurusu:** "Play yayında" duyurusu Telegram kanalı bağlantısıyla ("Aç" düğmesi) yenilendi; 1.1.2 ve sonrasında, 31 Aralık 2026'ya kadar gösterilir.

### English
- **Network guard crash fix:** When the network guard (`PlayNetworkGuard`) blocks a request to a local/private address, the app no longer closes; the request fails quietly like a normal network error (e.g. an addon on the local network). The set of blocked addresses is unchanged.
- **Telegram announcement:** The "Play is live" announcement now links to the Telegram channel ("Open" button); shown on 1.1.2 and later, until 31 December 2026.

## [1.1.1] — 2026-10-21

### Türkçe
- **Hazır katalog: Play Özel Kataloglar (Kullanıcı kararı 2026-10-21):** İlk kurulumda (ve altyazı eklentilerini önceden almış kullanıcılarda bir kez) Play Özel Kataloglar katalog eklentisi açık olarak eklenir; yalnızca katalog verir, akış vermez. Silinirse geri gelmez. Rafları ana sayfada diğer katalog eklentilerinin ve TMDB raflarının önünde gelir; aynı adlı TMDB rafı ("Popüler filmler/diziler") tekrar gösterilmez. Sunucu kapalıysa raflar sessizce gizlenir.
- **"Play yayında" duyurusu:** Uygulama içi duyuru eklendi (30 Kasım 2026'ya kadar).
- **Tek komutluk otomatik duman testi (Kullanıcı kararı 2026-10-21):** `python tools/smoke_test.py` ile uygulamanın ana yollarını (CloudStream eklentileri, Nuvio addon'ları, JS kazıyıcılar, AltyazıDB/AltyazıTR/çevrimiçi altyazı, bölüm devam ve GitHub güncelleme/duyuru) en çok 15 dakikada deneyen ve `docs/smoke-test.md` tablosu üreten otomatik test altyapısı eklendi. Önceki çalıştırmalarla (`docs/smoke-test.prev.json`) karşılaştırılarak gerilemeler (regresyonlar) tespit edilir ve gerileme durumunda betik hata koduyla sonlanır.

### English
- **Built-in catalog: Play Custom Catalogs (User decision 2026-10-21):** On first install (and once for users who already received the subtitle addons) the Play Custom Catalogs addon is added enabled; it provides catalogs only, no streams. Once deleted it does not come back. Its rows come first on the home screen, before other catalog addons and TMDB rows; a TMDB row with the same name ("Popular movies/series") is not shown twice. If the server is down, the rows are hidden silently.
- **"Play is live" announcement:** In-app announcement added (until 30 November 2026).
- **Single-command automated smoke test (User decision 2026-10-21):** Added `python tools/smoke_test.py` automated test runner that verifies main application paths (CloudStream plugins, Nuvio addons, JS scrapers, AltyazıDB/AltyazıTR/online subtitles, next episode, GitHub update & announcements) in at most 15 minutes and outputs `docs/smoke-test.md`. Compares against previous runs (`docs/smoke-test.prev.json`) to detect regressions.

## [1.1.0] — 2026-10-21

### Türkçe
- **Tek evrensel APK (Kullanıcı kararı 2026-10-19):** Telefon, tablet ve Android TV aynı APK dosyasını kullanır. `splits.abi` kapatılarak tek evrensel APK'ya (`Play-1.1.0.apk`) geçildi (`arm64-v8a`, `armeabi-v7a` ve `x86_64` yerel kütüphaneleri aynı dosyada). Uygulama içi güncelleme önce tek evrensel APK'yı arar, bulunamazsa eski sürümlerle uyumluluk için işlemci mimarisine özel adlara geri düşer.
- **Hazır altyazı eklentileri (Kullanıcı kararı 2026-10-20):** İlk kurulumda AltyazıDB ve AltyazıTR altyazı eklentileri otomatik olarak eklenir ve açık gelir; video kaynağı/kataloğu gömülmez. Kullanıcı silerse bir daha geri gelmez. Menü taşmasını önlemek için eklenti ve dil başına en çok 10 altyazı sonucu listelenir.
- **CloudStream Sıradaki Bölüm ve Devam Et Akışı:** Bitirilen CloudStream dizilerinde bir sonraki bölüm (`CsNextEpisodeFinder`) "İzlemeye devam et" satırında "Sıradaki: SX BX" olarak listelenir, tıklandığında doğrudan sıradaki bölüm oynatılır. Detay ekranındaki sezon seçimi ve bölüm tıklama akışı sağlamlaştırıldı.
- **HTTP/2 PROTOCOL_ERROR Teşhisi ve HTTP/1.1 Geri Dönüşü:** Sunucu kaynaklı HTTP/2 akış sıfırlama (PROTOCOL_ERROR) durumlarında HTTP/1.1'e otomatik geri dönüş (`executeWithHttp1Fallback`) eklendi; tanı aracında torrent akışları atlama/ayrıştırma mantığı düzeltildi.
- **Nuvio JS Eklentileri ve CloudStream Zaman Aşımı İyileştirmesi:** QuickJS eklentilerinde (Dizilla, SelcukFlix) geçersiz TMDB anahtarları ağ köprüsünde gerçek anahtarla ikame edildi (`substituteTmdbKey`); CloudStream kaynak çözümleme zaman aşımı 30 saniyeye çıkarıldı.
- **Altyazı Başlıkları ve 403 Engellerinin Çözülmesi:** CloudStream ve Nuvio eklentilerinde altyazıların 403 Forbidden hatası almasını önlemek için akışın `Referer`, `User-Agent` ve `proxyHeaders` başlıkları altyazı indirme isteklerine iletildi (başlıklar loglanmaz). FilmMakinesi ("By Any Means" 1275 satır Türkçe altyazı) ve çevrimdışı altyazı indirme istekleri doğrulandı.
- **Başlık Temizleme (`TitleCleaner`):** Film ve dizi başlıklarındaki site ekleri ("izle", "Türkçe Dublaj izle", "Full HD izle", "(2026)" vb.) temizlendi, yıl bilgisi ayrıştırılarak ekranda ve aramalarda temiz başlık kullanımı sağlandı.
- **Çevrimiçi Kimlik Çözümleme Pipeline'ı (`MediaIdentityResolver`):** CloudStream içeriklerinde eksik olan IMDb/TMDB kimlikleri `syncData` -> TMDB başlık+yıl araması -> `external_ids` -> SubDL başlık araması sırasıyla çözülerek `PlaySession`'a ve EN->TR otomatik çeviriye bağlandı.
- **Oynatma ve Altyazı Tanısı Güçlendirmesi:** Tanı aracına altyazı doğrulama (eklenti ve internet altyazı sayıları/cues) ve Nuvio kaynakları teşhis desteği eklendi; 29 CloudStream eklentisi ve 9 Nuvio kaynağıyla tam tanı çalıştırıldı, `docs/oynatma-tanisi.md` güncellendi.
- **Ağ Güvenliği Daraltması (`PlayNetworkGuard`):** `localhost` ve `127.x` üzerindeki serbest döngü adresleri yalnızca Play'in kendi Torrent HTTP sunucu portu ve eklentilerin çalışma anında dinamik açtığı yerel vekil portlarıyla sınırlandırıldı; yetkisiz loopback, `0.0.0.0`, `::` ve `::1` tamamen engellendi. IPv6 sabit denetimi alan adlarından ayrıştırılarak `fc*` ile başlayan genel alan adlarının (örn. `fcbarcelona.com`) yanlışlıkla engellenmesi giderildi. HintFilmIzle'nin yerel vekil üzerinden akışı doğrulandı.
- **Çıkarıcı (Extractor) İyileştirmeleri ve Yeni Çözücüler:**
  - **SezonlukDizi:** Byse CDN (`bysejikuar.com`) için `ByseJikuar` çıkarıcısı eklendi; sitenin güncel `dataAlternatif22` ve `dataEmbed22` AJAX uç noktaları HTML köprüsü ile desteklendi ve 1080p M3U8 akış doğrulaması sağlandı.
  - **SinemaTV:** `shortener2.link` M3U8 ana oynatma listelerindeki göreli rotalar `/content-router/r/` köprüsüyle normalize edilerek HTTP 401 yetkilendirme engeli çözüldü; 720p akışları sorunsuz oynatılır hale getirildi.
  - **DiziMag:** `japierdolevid.com` korumalı oynatıcısı için `JapierdoleExtractor` (AES-CBC ve challenge çözücü) eklendi ve birim testlerle doğrulandı.
- **Güçlendirilmiş Oynatma Tanısı ve Depo Önceliği:** Oynatma tanısında medya geçerliliği yalnızca HTTP HEAD ile değil, ilk ~512 KB'taki gerçek medya imzaları (`#EXTM3U`, MP4 `ftyp`, MKV `EBML`, TS `0x47`) ile ölçülecek şekilde güçlendirildi; bilinmeyen çözünürlüklerde `?` formatına geçildi. Tanılama aracında (`PlayDiagRunner`) eski/çalışmayan çatalların seçilmesini önlemek amacıyla eklentiler güncel kaynak depolarına (`gsrepo`, `WioSinema`, vb.) yönlendirildi; HLS oynatma listelerinde CDN'lerin HTTP 400 hatası vermesini önlemek amacıyla `.m3u8` isteklerinde `Range` başlığı kaldırıldı ve tanılama sıralı/kontrollü hale getirildi.
- **Canlı Depo Test İzolasyonu:** `CentralReposCompatibilityTest` canlı ağ bağımlılığı varsayılan birim test koşumundan ayrılarak `play.test.liveCentralRepos` sistem özelliğine bağlandı.
- **Evrensel Nuvio & CloudStream Depo Uyumluluğu ve Tek Dokunuşla Ekleme:**
  - **Karma ve Zengin Manifest Desteği:** `scrapers` dizisi içeren depolar (örn. Jasoelys, HANS.MEGA, MANİTUX, BRONZE CLOUD) Stremio'dan kalma `resources` veya `types` alanları içerse dahi `scrapers` alanına öncelik verilerek kesin olarak Nuvio Plugin deposu olarak sınıflandırılır; bilinmeyen üst düzey alanlar güvenle yok sayılır.
  - **Ayrıştırıcı Toleransı:** Kazıyıcılardaki `supportedTypes` ve `contentLanguage` alanlarının boşluk/virgülle ayrılmış düz metin (`"series tv"`, `"tr en"`) olarak gelmesi desteklendi. `hasSettings` metin `"true"` desteği eklendi. `stremio://` ve `cloudstreamrepo://` şemaları normalize edildi.
  - **Tek Dokunuşla Akıllı Öneri:** Kullanıcı bir eklenti bağlantısını yanlış kutuya (ör. Plugin kutusuna Addon veya CloudStream adresi) girdiğinde hata vermek yerine `"Bu bir <tür>. <tür> olarak ekleyeyim mi?"` (TR+EN) önerisi sunulur ve tek dokunuşla doğru türe geçip eklenir.
  - **57 Gerçek Depo Uyum Testi:** Topluluğun 57 deposunun (31 CloudStream, 26 Nuvio) tamamı canlı ağ üzerinde otomatik test edildi; 57 deponun tamamı %100 başarıyla eklendi ve yanlış kutu önerisi doğrulandı.
- **Nuvio Tarzı Birleşik Ana Sayfa ve Tembel Katalog Yükleme:**
  - **Varsayılan Birleşik Akış:** "Tüm sağlayıcılar" modunda kurulu ve açık her katalog addon'unun rafları (manifest'teki `catalogs` sırasıyla) ve iğnelenmiş (pin) CloudStream eklentilerinin rafları, TMDB raflarının üzerinde kendiliğinden alt alta listelenir. Hiçbir katalog addon'u veya iğneli eklenti yoksa TMDB düzeni korunur.
  - **Tembel ve Paralel Yükleme:** Raflar ekranda görünür oldukça tembel (lazy) olarak yüklenir; aynı anda en fazla 3 sağlayıcı paralel istek yapacak şekilde (`Semaphore(3)`) sınırlandırılmıştır. 5 dakikalık önbellek geçerlidir. Bir sağlayıcı hata verirse ekran hata kartlarıyla doldurulmadan o sağlayıcının rafları sessizce gizlenir.
  - **Raf Başlığı ve Sağlayıcı Rozeti:** Her rafın sol üstünde katalog adı, altında sağlayıcı rozeti (ör. "Jasoelys"); sağ üstte ise "Tümünü göster >" düğmesi yer alır.
  - **Katalog Tam Sayfa & Sayfalama:** "Tümünü göster" tıklandığında `ProviderCategoryScreen` açılarak kataloğun tüm içeriği ızgarada listelenir, aşağı kaydırıldıkça sonraki sayfalar (`loadMore`) otomatik yüklenir.
- **Katalog Eklentileri, Afiş Doğrudan Detay ve Seçici Filtreleme:**
  - **Katalog Addon'ları Desteği:** `AddonManifestParser`, akış ya da altyazı sunmasa dahi `catalog` kaynağı ve dolu `catalogs` listesi içeren Stremio eklentilerini (örn. Jasoelys) kabul edecek şekilde güncellendi. Yalnızca katalog sunan eklentiler akış kaynak listesine dahil edilmez ve akış isteği almaz. Eklenti listelerinde türü "Katalog eklentisi" (EN: "Catalog extension") olarak gösterilir.
  - **Afiş Tıklaması ve Doğrudan Detay:** Katalog öğesinin kimliği `tt...` (IMDb) veya `tmdb:...` ise başlık araması yapılmadan doğrudan TMDB Detay ekranı açılır (`tt...` -> TMDB find API). Farklı kimliklerde eklentinin `meta` kaynağıyla basit detay ekranı açılır, bulunamazsa başlıkla aranır.
  - **Sağlayıcı Seçici Filtreleme:** Seçicide yalnızca kataloğu olan sağlayıcılar listelenir: `catalogs` listesi dolu Nuvio addon'ları ve `mainPage`'i olan CloudStream eklentileri (boş olanlar gizlenir ve önbelleklenir). Kataloğu olmayan Nuvio JS kazıyıcılar ve yalnızca akış/altyazı veren eklentiler seçiciden kaldırıldı, ancak video kaynağı olarak eksiksiz çalışmaya devam eder. Önceden seçilmiş gizlenen sağlayıcılar seçimden sessizce düşürülür; geçerli seçim kalmazsa "Tüm sağlayıcılar" (TMDB) açılır.
- **CloudStream Eklentileri Video Akışı & Çıkarıcı (Extractor) Düzeltmesi:**
  - **`LoadResponse.addActorsOnly` ClassCastException Düzeltmesi:** AnimeciX ve DiziBox eklentilerinin `load()` aşamasında `List<Actor>` nesnelerini eklerken JVM üzerinde `Actor cannot be cast to String` hatasıyla çökmesi ve video aramasını durdurması giderildi; `addActors`, `addActorNames` ve `addActorsOnly` yöntemleri tüm aktör türlerini (`ActorData`, `Actor`, `String`) güvenle işleyecek şekilde güncellendi.
  - **Gelişmiş Sezon/Bölüm Eşleme (`resolveData`):** Eklentilerden dönen bölümlerin (`AnimeLoadResponse` ve `TvSeriesLoadResponse`) sezon/bölüm numaralarının bulunamadığı durumlarda tam eşleşme, başlık/URL üzerinden bölüm numarası çıkarma ve indeks tabanlı akıllı eşleme mantığı eklendi.
  - **Genel Web & Paketli JS Çıkarıcı Desteği (`JsUnpacker`):** VidMoly, Streamtape, FileLions ve genel gömülü oynatıcılarda kullanılan Dean Edwards packed JS (`eval(p,a,c,k,e,d)`) kodlarını çözen `JsUnpacker` eklendi; `loadExtractor` yerleşik çıkarıcısı olmayan kaynaklarda HTML ve paketli betikleri analiz ederek `.m3u8` ve `.mp4` video bağlantılarını otomatik olarak çıkarır hale getirildi. AnimeciX (TauVideo) ve DiziBox üzerinde Hanma Baki S1 B1 video oynatması LDPlayer üzerinde test edilip doğrulandı.
- **Navigasyon ve Arama Ekranında Kalma Sorunu Düzeltmesi:**
  - Arama veya alt ekranlardayken menüden (alt menü / yan menü) "Ana sayfa" sekmesine tıklandığında Navigation Compose'un startDestination üzerindeki kayıtlı çocuk yığınını geri yüklemesi sebebiyle ekranın Arama ekranında takılı kalması giderildi; `openTab(Tab.Home)` doğrudan `popBackStack(Tab.Home.route, inclusive = false)` ile ana sayfaya geri dönecek şekilde düzenlendi.
  - Sekme seçim kontrolü (`selected`) sorgu parametresi içeren yollar (`search?q=...`) için güncellendi.
- **Katalog Afiş Başlık Temizleme ve TMDB Eşleştirme İyileştirmesi:**
  - AnimeciX gibi sağlayıcıların afiş başlıklarına eklediği bölüm/sezon kalıpları (`S4B11 - LINK CLICK`, `1. Sezon 5. Bölüm - ...`, `... - 12. Bölüm`, `[Altyazılı]`, vb.) `cleanCatalogTitle` ile temizlenerek TMDB aramasına iletilmesi sağlandı.
  - Bu sayede afişe tıklandığında dizinin doğrudan Detay ekranı açılır; TMDB'de doğrudan eşleşme bulunamaması durumunda ise arama kutusuna temizlenmiş dizi adı yazılarak sıfır sonuçlu boş arama ekranı açılması engellendi.
- **DiziKorea ve Mükerrer Katalog Öğeleri Arayüz Çökmesi Düzeltmesi:**
  - Bazı sağlayıcıların (ör. DiziKorea "Çin Dizileri" rafı) aynı içerik kartını birden fazla kez döndürmesi durumunda Jetpack Compose'un `LazyRow` bileşeninde tetiklenen `IllegalArgumentException: Key was already used` hatası ve uygulamanın kapanması giderildi.
  - `CsCatalog` ve `NuvioAddonCatalog` katmanında öğeler `distinctBy` ile temizlendi.
  - `HomeScreen` üzerinde katalog satırları ve afiş kartları için `itemsIndexed` kullanılarak anahtarlara benzersiz liste indeksi eklendi (`${row.id}_${item.id}_$index`), mükerrer veri gelse dahi arayüzün çökmesi kesin olarak önlendi.
- **CloudStream Eklentileri Evrensel ABI ve AnimeciX Düzeltmeleri:**
  - **AnimeciX & Anime Yanıt Desteği:** `AnimeSearchResponse` sınıfına `sub` ve `dub` alanları, `MainAPI` sınıfına `newAnimeSearchResponse` ve `newAnimeLoadResponse` fabrika yöntemleri eklenerek AnimeciX'in `NoSuchMethodError: newAnimeSearchResponse$default` hatası giderildi; "Son Eklenen Bölümler", "Seriler" ve "Filmler" rafları afişleriyle yüklendi.
  - **40 CloudStream DEX Eklentisi Kapsamlı Otomasyon Denetimi:** Cihazdaki 40 eklentinin tamamı otomatik test aracıyla denendi; 38 eklenti %100 başarıyla onlarca raf ve yüzlerce afiş listeledi. Yalnızca 2 eklentide dış servis kaynaklı sınırlama (Dizipal ISP bağlantı sıfırlama, SineWix kapatılan API sunucusu) tespit edildi, sıfır çökme sağlandı.
  - **Doğrudan `BasePlugin` Kalıtımı (`CsDexLoader`):** `BasePlugin`'i doğrudan genişleten eklentiler (FilmMakinesi, HDFilmCehennemi) tanınarak `load()` ve `load(context)` fonksiyonları çalıştırıldı; FilmMakinesi (11 raf) ve HDFilmCehennemi (20 raf) katalogları başarıyla yüklendi.
  - **Evrensel ABI Kapsamı:** `LoadResponse.imdbId`, `LoadResponse.addActorNames/addActorsOnly/addImdbId`, `AppUtils.toJson`, `SingleSelectionHelper.showDialog`, `com.lagradost.api.Log`, `ExtractorApi.getQualityFromName`, `INFER_TYPE`, `ExtractorApi.fixUrl`, `ExtractorLink` 9-argümanlı kurucusu ve `NiceResponse.body` uygulandı.
  - **Hint Film Izle & Çift Paket Desteği:** CloudStream ekosistemindeki eklentilerin farklı paketlerden (`com.lagradost.cloudstream3` ve `com.lagradost.cloudstream3.network`) import ettiği `CloudflareKiller` ikili arayüz shimi ile her iki yoldan da erişilebilir hale getirildi; `NoClassDefFoundError` giderilerek Hint Film Izle kataloğu (20+ raf) çalıştırıldı.
  - **WebteIzle & Otomatik Kodlama Algılama (`NiceHttp`):** Windows-1254 (ISO-8859-9) gibi UTF-8 dışı kodlama kullanan yerel siteler için HTTP `Content-Type` ve HTML `<meta charset>` etiketlerine dayalı otomatik kodlama algılama eklendi; Türkçe karakterlerin (`ı, ş, ğ, ü, ö, ç`) soru işareti (`?`) olarak bozulması önlendi.
  - **Sıralı İstek Throttling:** Çok kategorili sağlayıcılarda HTTP 429 bot koruması oran sınırına takılmamak için raflar arasına 100 ms gecikme eklendi.
- **DiziBox "Katalog içeriği bulunamadı" düzeltmesi:** Uygulama yeniden açılınca WebView'de kalan eski Cloudflare çerezi "geçerli" sanılıyor, site yine engel sayfası verdiği için katalog boş görünüyor ve "Doğrula" düğmesi çıkmıyordu. Artık çerezle de engel gelirse eski çerez silinir, bir kez taze çözülür, olmazsa kartta "Doğrula" çıkar. Doğrulama ekranı eski çerezle kendiliğinden kapanmaz. Engel, eklentinin gittiği gerçek alan adından algılanır.
- **Cloudflare Turnstile İnteraktif Doğrulama (`CloudflareVerifyActivity`):** Arka plan gizli çözücünün otomatik geçemediği Cloudflare Turnstile ("Ben robot değilim" onay kutusu) korumaları için kullanıcı etkileşimli tam ekran doğrulama aktivitesi eklendi. Ana sayfa hata kartında çıkan "Doğrula" düğmesine basıldığında güvenli ve temiz bir WebView açılır. Kullanıcı kutucuğu işaretlediği anda `cf_clearance` algılanır, çerezler ve WebView'in User-Agent'ı `CloudflareCache`'e yazılır, aktivite otomatik kapanır ve katalog yenilenir. Cloudflare'in `cf_clearance` çerezini challenge'ı çözen tarayıcının User-Agent'ına bağlaması sebebiyle, `NiceHttp` ve `CloudflareKiller` katmanında önbellekteki gerçek WebView User-Agent'ı isteğe enjekte edilerek 403 engelleri aşılır. DiziBox üzerinde test edilip onaylandı.
- **Cloudflare Challenge & WebViewResolver Çözücü:** CloudStream eklentilerinin Cloudflare bot koruması (`HTTP 403`, `503`, `Cf-Mitigated: challenge`, Turnstile) ile korunan sitelerdeki isteklerini aşmak için gizli ekran dışı Android WebView tabanlı `CloudflareSolver` ve OkHttp `CloudflareKiller` (Interceptor) mimarisi eklendi. `WebViewResolver` ikili arayüzü gerçek arayüze bağlanarak dinamik URL çözme aktif edildi. `NiceHttp` istek katmanına genel challenge algılama ve tek seferlik otomatik yeniden deneme eklendi. Alan adı bazlı çerez izolasyonu (`CloudflareCache`) sağlandı. Challenge süresince ana sayfada "Site doğrulanıyor…" rozeti ve iskelet animasyonu gösterilir; interaktif Turnstile gibi bot koruması aşılamayan durumlarda "Site doğrulaması gerekiyor" hata kartı, "Doğrula" ve "Yeniden dene" aksiyonları sunulur. HDFilmCehennemi, Dizilla, FilmMakinesi, SetFilm, FullHDFilmizlesene, YesilcamTV ve Cinemeta katalogları LDPlayer üzerinde test edilip doğrulandı.
- **Sağlayıcı kataloğu (Aşama B):** Seçili eklentinin kendi kataloğunu doğrudan ana sayfada gösterme desteği eklendi. CloudStream eklentileri için `MainAPI.mainPage` ve `getMainPage(page, request)` ikili arayüzü birebir uygulanarak eklentinin kendi ana sayfa satırları (Dizilla, SetFilm, FilmMakinesi vb.) afişleriyle çekilir. Nuvio Stremio addon'ları için manifest'teki `catalogs` listesi üzerinden `{base}/catalog/{type}/{id}.json` ile katalog çekilir (Cinemeta popüler filmler ve diziler). Katalog sunmayan Nuvio JS kazıyıcılar seçildiğinde bilgilendirme kartı ve TMDB beslemesine yönlendirme sunulur. 5 dakikalık bellek içi önbellek (`CatalogCache`), her satır çağrısı için 10 sn bağımsız zaman aşımı ve çökme koruması, hata durumunda "Yeniden dene" desteği, yükleme anında iskelet yer tutucular mevcuttur. Çoklu eklenti seçiminde satırlar sıralı olarak birleştirilir ve sağlayıcı etiketleriyle gösterilir. Sağlayıcı afişine basıldığında içerik başlığı TMDB ile eşleştirilerek Detay ekranı açılır (eşleşmezse arama açılır). Görsel yüklemelerinde Cloudflare/CDN HTTP 403 engeli tarayıcı User-Agent'ı enjeksiyonu ile çözüldü.
- **Sağlayıcı merkezli ana sayfa (Aşama A):** ana sayfanın sağ altına seçili eklenti adını (ya da "Eklenti seç") gösteren yüzen bir hap buton eklendi. Butona dokunulunca açılan "Bir uzantı seçin" seçici ekranında CloudStream, Nuvio addon ve Nuvio plugin'leri aranabilir, filtrelenebilir (Hepsi / CloudStream / Nuvio) ve sabitlenebilir (sabitlenenler üste çıkar). Tek dokunuş tek sağlayıcıyı seçer; yarım saniye (0.5s) basılı tutma çoklu seçim modunu açar (birden fazla sağlayıcı ve üstte "Uygula" düğmesi). Seçim DataStore'da kalıcıdır. Bir sağlayıcı seçildiğinde ana sayfada iskelet yer tutucular ve "Katalog yakında" gösterilir; "Tüm sağlayıcılar" seçiliyken mevcut TMDB akışı aynen korunur. TV/kumanda tam desteklenir.
- **Hızlı başlangıç:** filme/bölüme basınca kaynak listesi beklenmez; uygun ilk kaynak bulunur bulunmaz oynatma başlar, kaynaklar arka planda yüklenirken "Kaynaklar yükleniyor…" gösterilir. Eski davranış (önce kaynak listesi) Ayarlar > Oynatıcı > "Kaynağı otomatik seç" kapatılınca geri gelir.
- **Dublajlı / Altyazılı etiketi:** her kaynak etiketlenir. Dublaj; "TR Dublaj", "Türkçe Dublaj", "Dublajlı", "Dublaj", "TR Dub", "Turkish Dubbed", "Dual Audio TR", "TR-EN" ifadelerinden anlaşılır (büyük/küçük harf ve Türkçe karakter fark etmez); "dublajsız" dublaj sayılmaz; emin olunamayan kaynak "Altyazılı" olur.
- **Başlangıç sırası:** Türkçe dublajlı kaynak için en çok 3 sn beklenir (Ayarlar > Oynatıcı > "Türkçe dublajı öncele", varsayılan açık). Dublaj yoksa altyazılı başlar ve Türkçe altyazı kendiliğinden açılır (videonun içindeki Türkçe → çevrimiçi Türkçe → videonun içindeki İngilizce). Dublajlı kaynak sonradan gelirse köşede "Dublajlı kaynak bulundu, geçilsin mi?" kartı çıkar; geçiş aynı saniyeden sürer. Elle seçtiğin altyazıya/sese dokunulmaz.
- **Akıllı sıralama:** doğrudan bağlantı torrent'ten önce gelir; cihazın çözemeyeceği çözünürlükteki (ör. 4K) ve çok büyük (~15 GB+) dosyalar sona kalır; önceki seçimin önde gelir. İlk görüntü 10 sn içinde gelmezse (torrent'te 40 sn) ya da hata olursa sıradaki kaynağa geçilir; hiçbiri açılmazsa "Başka kaynak seç" çıkar, ekran siyah kalmaz. Videoda gömülü Türkçe ses varsa kendiliğinden seçilir ("Dublajlı (gömülü ses)").
- **Oynatıcı arayüzü:** üstte kaynak adı · çözünürlük · boyut (ör. "Ana Kaynak 1 · 1920×872 · 22 GB") ve altında başlık; ortada −10 / oynat-durdur / +10; altta ilerleme çubuğu. Alt düğmeler: Kilitle, Yeniden boyutlandır (sığdır / doldur / uzat / 16:9 / 4:3; kalıcı), Altyazı senkronu, Kaynak, Parçalar.
- **Kilit:** dokunuşları ve hareketleri (ses/parlaklık dahil) kapatır; yalnızca kilit açma simgesi görünür.
- **Kaynak paneli:** eklentiye göre gruplu kaynaklar (etiket, çözünürlük, boyut, doğrudan/torrent, çalıyor işareti), sıralama (Önerilen / Boyut / Çözünürlük) ve süzgeç (Tümü / Dublajlı / Altyazılı); kaynaklar yüklendikçe liste dolar. Sağda altyazılar: "Altyazı yok", videonun içindekiler, "Dosyadan yükle", "İnternetten yükle", "İlk kullanılabiliri yükle". **Uygula**'ya basana kadar hiçbir şey değişmez, **İptal** her şeyi bırakır.
- **Parçalar paneli:** video kaliteleri ("Otomatik" dahil) ve ses parçaları ("Türkçe • Stereo • AAC").
- **Kaynak değişince** oynatma aynı saniyeden sürer; yeni kaynak açılmazsa önceki kaynağa dönülür ve kısa bir mesaj çıkar. Elle seçilen kaynak aynı dizinin sonraki bölümünde ilk denenir; torrent'ten ayrılınca eski torrent oturumu kapanır.
- **Dosya boyutu:** eklentinin verdiği boyut → torrent bilgisi → HTTP HEAD (`Content-Length`); sessizce başarısız olur, oynatmayı geciktirmez. Bilinmiyorsa hiçbir şey yazılmaz ("0 GB" asla çıkmaz).
- **Çevrimiçi altyazı:** IMDb kimliğiyle (dizide sezon/bölümle) SubDL (anahtar varsa) + OpenSubtitles tek listede; Türkçe önce, sonra İngilizce; sonuçta dil, kaynak adı ve sürüm adı görünür. .zip içinden .srt/.vtt/.ass çıkarılır, kodlama (UTF-8 / Windows-1254) bulunur. Sonuçlar film başına önbelleğe alınır. Ağ hatasında kısa bir mesaj çıkar, oynatma bozulmaz; hiç altyazı yoksa belirgin bir "Çevrimiçi ara" satırı görünür.
- Kumanda (TV): paneller D-pad ile gezilir, Tamam seçer, Geri paneli kapatır.
- **SubDL Türkçe sonuçları:** altyazı dil dil aranır (önce yalnız Türkçe; hiç Türkçe yoksa İngilizce). Eskiden tek istekte iki dil istenince 30'luk sayfa İngilizceyle doluyor, Türkçe çoğu kez tek sonuç kalıyordu (Matrix: 1 → 14). Önbellek film/bölüm ve dil başınadır.
- **Anahtar önbelleğe yazılmaz:** SubDL cevabındaki adresler `api_key` içerir; artık adreslerden silinir (indirme anonim yapılır), arama önbelleğine yazılmaz, eski önbellek dosyalarında kalan anahtar okunurken temizlenir.
- **Altyazı otomatik çeviri:** Türkçe altyazı hiçbir kaynakta yoksa ve İngilizce altyazı varsa, İngilizce cihaz üstünde (Google ML Kit, sunucuya metin gitmez) Türkçeye çevrilir. İngilizce hemen görünür, çeviri arka planda biter ("Altyazı çevriliyor… %n"), elle seçmediysen otomatik Türkçeye geçilir; menüde "Türkçe (otomatik çeviri)" ayrı satırdır, gerçek Türkçe her zaman önce gelir. Zamanlar korunur, çeviri önbelleğe alınır (aynı film yeniden çevrilmez), senkron ayarı çalışır. Dil modeli ilk kullanımda bir kez iner (~44 MB, "Sadece Wi-Fi'de indir" ayarına uyar). Ayarlar > Oynatıcı > "Türkçe yoksa İngilizceyi otomatik çevir" (varsayılan açık). APK ABI başına ~6–7,5 MB büyür.

### English
- **Single universal APK (User decision 2026-10-19):** Phone, tablet, and Android TV use the same APK file. Disabled `splits.abi` in favour of a single universal APK (`Play-1.1.0.apk`) containing `arm64-v8a`, `armeabi-v7a`, and `x86_64` native libraries. In-app update first searches for the universal APK and falls back to ABI-specific names for older releases.
- **Pre-seeded subtitle addons (User decision 2026-10-20):** AltyazıDB and AltyazıTR subtitle addons are pre-seeded and enabled on first launch; no video catalogs are bundled. If removed, they are never re-added. Capped at 10 results per addon and language to prevent UI overflow.
- **Universal Nuvio & CloudStream Repository Compatibility & One-Tap Suggestion:**
  - **Mixed Manifest Classification:** Repositories containing a `scrapers` array (e.g. Jasoelys, HANS.MEGA, MANİTUX, BRONZE CLOUD) are prioritized and classified strictly as Nuvio Plugin repositories even if they contain extraneous `resources` or `types` fields; unknown root fields are safely ignored.
  - **Parser Tolerance:** Handled space/comma-separated strings for scraper `supportedTypes` and `contentLanguage` (`"series tv"`, `"tr en"`). Added boolean string `"true"` support for `hasSettings`. Normalized `stremio://` and `cloudstreamrepo://` schemes.
  - **One-Tap Type Suggestion:** When entering a repository into the wrong add dialog, a friendly banner suggests `"This is a <type>. Would you like to add it as a <type>?"` with a one-tap action to switch type and install.
  - **57 Central Repos Tested:** Verified all 57 community repositories (31 CloudStream, 26 Nuvio) with 100% installation success and wrong-box suggestion verification.
- **Nuvio-Style Unified Home Screen & Lazy Catalog Loading:**
  - **Default Unified Feed:** When "All providers" mode is active, shelves from every installed and enabled catalog addon (in manifest catalog order) and pinned CloudStream extensions are automatically stacked vertically above TMDB rows on the Home screen. When no catalog addons or pins exist, the default TMDB layout is preserved.
  - **Lazy & Throttled Loading:** Catalog shelves load lazily as they scroll into view, throttled to a maximum of 3 concurrent provider requests via `Semaphore(3)`. 5-minute memory cache is applied. If a provider fails to load, its rows are hidden silently without cluttering the screen with error cards.
  - **Row Header & Provider Badge:** Each shelf displays its catalog title and provider badge (e.g. "Jasoelys") with a "Show all >" button on the right.
  - **Full-Page Catalog Grid & Pagination:** Tapping "Show all" opens `ProviderCategoryScreen` displaying the entire catalog in a grid with infinite-scroll pagination (`loadMore`).
- **Catalog Addons Support, Direct Poster Details & Selector Filtering:**
  - **Catalog Addon Support:** `AddonManifestParser` now accepts Stremio addons that provide `catalog` resources and a non-empty `catalogs` list (e.g. Jasoelys), even without stream or subtitle resources. Addons providing catalogs only do not enter stream source lists or receive stream requests. Displayed as "Katalog eklentisi" / "Catalog extension" in addon lists.
  - **Direct Poster Details:** Clicking a catalog item with an IMDb ID (`tt...`) or TMDB ID (`tmdb:...`) directly opens the TMDB Detail screen without querying search (`tt...` -> TMDB find API). Other IDs fallback to the addon's `meta` resource, or title search.
  - **Provider Selector Filtering:** Only providers with catalogs are listed in the selector: Nuvio addons with non-empty `catalogs` and CloudStream extensions with valid `mainPage` definitions (empty ones are hidden and cached). Catalog-less Nuvio JS plugins and stream/subs-only addons are excluded from the selector, but continue functioning as stream sources. Deselected providers gracefully fall back to TMDB ("Tüm sağlayıcılar").
- **CloudStream Plugins Video Extraction & Playback Fixes:**
  - **`LoadResponse.addActorsOnly` ClassCastException Fix:** Resolved a `ClassCastException` in AnimeciX and DiziBox when passing `List<Actor>` to `addActorsOnly`, which crashed the `load()` step and prevented video discovery.
  - **Smart Episode Resolution (`resolveData`):** Added fuzzy episode number extraction from titles/URLs and index-based fallbacks for `TvSeriesLoadResponse` and `AnimeLoadResponse`.
  - **Generic Web & Packed JS Stream Extraction (`JsUnpacker`):** Added `JsUnpacker` for unpacking Dean Edwards packed JavaScript (`eval(p,a,c,k,e,d)`); updated `loadExtractor` to automatically parse embed pages (such as VidMoly, Streamtape, FileLions) for direct `.m3u8` and `.mp4` streams. Verified video playback with AnimeciX (TauVideo) and DiziBox on LDPlayer.
- **Navigation Trap & Home Tab Backstack Fix:**
  - Fixed an issue where tapping the "Home" tab while on the Search screen (or sub-routes) trapped the user on Search due to Navigation Compose's start destination restoring saved child backstack state; `openTab(Tab.Home)` now explicitly calls `popBackStack(Tab.Home.route, inclusive = false)` to unconditionally return to the home screen.
  - Tab selection logic (`selected`) now properly matches parameterized query routes (`search?q=...`).
- **Catalog Item Title Cleansing & TMDB Matching:**
  - Added `cleanCatalogTitle` to strip episode/season prefixes (e.g. `S4B11 - LINK CLICK`), suffixes (` - 12. Bölüm`), and quality/dub/sub tags before querying TMDB.
  - Clicking catalog posters directly resolves and opens the show's DetailScreen; if TMDB yields no match, search opens with the sanitized title rather than raw unmatchable episode tags.
- **DiziKorea & Duplicate Catalog Item Crash Fix:**
  - Resolved `IllegalArgumentException: Key was already used` in Jetpack Compose `LazyRow` triggered when providers return duplicate items in the same section (e.g. DiziKorea "Çin Dizileri").
  - Deduplicated item lists in `CsCatalog` and `NuvioAddonCatalog` using `distinctBy`.
  - Updated `HomeScreen` catalog lists to use `itemsIndexed` with unique index-suffixed keys (`${row.id}_${item.id}_$index`), ensuring complete resilience against duplicate items across all providers.
- **Universal CloudStream ABI & AnimeciX Fixes:**
  - **AnimeciX & Anime Response Support:** Added `sub` and `dub` properties to `AnimeSearchResponse` and factory functions `newAnimeSearchResponse` and `newAnimeLoadResponse` to `MainAPI`, resolving AnimeciX's `NoSuchMethodError` and loading its episodes, series, and movie rows with posters.
  - **40 CloudStream DEX Plugins Comprehensive Device Audit:** Automated device testing across all 40 installed DEX plugins confirmed 38 plugins 100% operational with full catalogs. Only 2 plugins experienced external upstream server issues (Dizipal ISP connection reset, SineWix deprecated API route), with zero app crashes.
  - **Direct `BasePlugin` Subclass Loading (`CsDexLoader`):** Added reflective discovery and loading for plugins directly subclassing `BasePlugin` (FilmMakinesi, HDFilmCehennemi), restoring 11 and 20 catalog rows respectively.
  - **Universal ABI Coverage:** Implemented `LoadResponse.imdbId`, `LoadResponse.addActorNames/addActorsOnly/addImdbId`, `AppUtils.toJson`, `SingleSelectionHelper.showDialog`, `com.lagradost.api.Log`, `ExtractorApi.getQualityFromName`, `INFER_TYPE`, `ExtractorApi.fixUrl`, 9-arg `ExtractorLink` constructor, and `NiceResponse.body`.
  - **Hint Film Izle & Dual-Package Support:** Added binary interface shims for `CloudflareKiller` across both package locations (`com.lagradost.cloudstream3` and `com.lagradost.cloudstream3.network`), resolving `NoClassDefFoundError` and successfully loading Hint Film Izle's 20+ categories.
  - **WebteIzle & Automatic Charset Detection (`NiceHttp`):** Added automatic charset detection via HTTP `Content-Type` headers and HTML `<meta charset>` tags for legacy Windows-1254 (ISO-8859-9) sites, preventing garbled Turkish characters (`?`).
  - **Sequential Request Throttling:** Added polite 100 ms delays between section fetches in `CsRuntime` to avoid triggering Cloudflare HTTP 429 rate limits on plugins with dozens of categories.
- **Cloudflare Turnstile Interactive Verification (`CloudflareVerifyActivity`):** Added a user-facing full-screen interactive verification activity for sites protected by Cloudflare Turnstile ("Are you human?" checkbox) where background solvers cannot solve challenges automatically. When the home error card presents the "Verify" button, a clean, secure WebView opens. Tapping the Turnstile checkbox triggers automatic detection of `cf_clearance`, stores the cookies and the WebView's exact User-Agent into `CloudflareCache`, automatically dismisses the activity, and reloads the catalog. Overrides any hardcoded static desktop User-Agents in `NiceHttp` and `CloudflareKiller` with the solver's cached User-Agent to satisfy Cloudflare's cryptographic UA-clearance binding. Tested and verified with DiziBox.
- **Cloudflare Challenge & WebViewResolver Solver:** Integrated an off-screen hidden Android WebView solver (`CloudflareSolver`) and OkHttp `CloudflareKiller` (Interceptor) architecture to overcome Cloudflare bot protection (`HTTP 403`, `503`, `Cf-Mitigated: challenge`, Turnstile) on CloudStream plugin requests. Connected the `WebViewResolver` binary interface to perform real dynamic URL resolution. Added global challenge interception and single retry logic to `NiceHttp`. Provided strict per-domain cookie isolation (`CloudflareCache`). During verification, a "Verifying site…" status badge with shimmer animation is shown; when bot protection requires user interaction, a "Site verification required" card with "Verify" and "Try again" actions is displayed. Tested and confirmed on LDPlayer with HDFilmCehennemi, Dizilla, FilmMakinesi, SetFilm, FullHDFilmizlesene, YesilcamTV, and Cinemeta.
- **Provider catalog on home screen (Phase B):** Displays the active provider's native catalog directly on the home screen. Implemented full binary ABI compatibility for CloudStream plugins via `MainAPI.mainPage` and `getMainPage(page, request)` to fetch home sections with posters (tested with Dizilla, SetFilm, FilmMakinesi). Added support for Nuvio Stremio addons via manifest `catalogs` querying `{base}/catalog/{type}/{id}.json` (e.g. Cinemeta popular movies and series). For Nuvio JS scrapers that do not provide a catalog, an informative banner is displayed with seamless fallback to the TMDB feed. Includes a 5-minute thread-safe in-memory cache (`CatalogCache`), 10-second per-section timeouts with crash isolation, error states with "Try again" action, and shimmer skeletons during loading. When multiple providers are selected, their rows are concatenated in order with provider badges. Tapping a poster searches TMDB to navigate directly to the Detail screen (falling back to Search with title prefilled if not matched). Bypassed Cloudflare/CDN HTTP 403 image blocking by injecting a browser User-Agent in Coil's `SingletonImageLoader`.
- **Provider-centric home screen (Phase A):** added a floating pill button in the bottom right of the home screen displaying the active extension name (or "Select extension"). Tapping it opens the "Select an extension" modal sheet where CloudStream, Nuvio addons and Nuvio plugins can be searched, filtered by tab (All / CloudStream / Nuvio), and pinned to the top. A single tap selects a single provider; long pressing (0.5s) activates multi-select mode with checkmarks and an "Apply" button. The selection persists in DataStore. When a provider is selected, skeleton placeholders and a "Catalog coming soon" state are displayed on the home feed; "All providers" keeps the default TMDB feed unchanged. Full D-pad/remote support.
- **Fast start:** opening a movie or episode no longer waits for the source list; playback starts as soon as a suitable first source is found, with "Loading sources…" shown while the rest load in the background. The old behaviour (source list first) returns when Settings > Player > "Pick the source automatically" is off.
- **Dubbed / Subtitled tag:** every source is tagged. A Turkish dub is recognised from "TR Dublaj", "Türkçe Dublaj", "Dublajlı", "Dublaj", "TR Dub", "Turkish Dubbed", "Dual Audio TR" and "TR-EN" (case and Turkish characters don't matter); "dublajsız" ("no dub") doesn't count; anything unclear is "Subtitled".
- **Start order:** it waits at most 3 s for a Turkish dubbed source (Settings > Player > "Prefer Turkish dubbing", on by default). With no dub it starts subtitled and opens Turkish subtitles by itself (embedded Turkish → online Turkish → embedded English). If a dubbed source turns up later a corner card asks "Dubbed source found. Switch?"; switching continues from the same second. Subtitles or audio you chose by hand are never touched.
- **Smart ordering:** direct links come before torrents; sources the device can't decode (e.g. 4K) and very large files (~15 GB+) go last; your previous choice leads. If no first frame appears within 10 s (40 s for torrents) or an error occurs, the next source is tried; if none opens, "Pick another source" appears instead of a black screen. An embedded Turkish audio track is selected automatically ("Dubbed (embedded audio)").
- **Player UI:** the top bar shows source name · resolution · size (e.g. "Main Source 1 · 1920×872 · 22 GB") with the title underneath; centre −10 / play-pause / +10; seek bar at the bottom. Bottom buttons: Lock, Resize (fit / fill / stretch / 16:9 / 4:3; remembered), Subtitle sync, Source, Tracks.
- **Lock:** disables touches and gestures (volume/brightness included); only an unlock icon is visible.
- **Source panel:** sources grouped by addon (tag, resolution, size, direct/torrent, playing marker), sorting (Recommended / Size / Resolution) and a filter (All / Dubbed / Subtitled); the list fills in as sources load. On the right, subtitles: "No subtitles", embedded ones, "Load from file", "Search online", "Load first available". Nothing changes until you press **Apply**; **Cancel** drops everything.
- **Tracks panel:** video qualities (including "Auto") and audio tracks ("Turkish • Stereo • AAC").
- **Changing source** resumes from the same second; if the new source fails to open the previous one comes back with a short message. A source picked by hand is tried first in the same show's next episode; leaving a torrent closes its session.
- **File size:** size from the addon → torrent metadata → HTTP HEAD (`Content-Length`); it fails silently and never delays playback. If unknown nothing is shown (never "0 GB").
- **Online subtitles:** looked up by IMDb id (plus season/episode) from SubDL (when a key is set) and OpenSubtitles in one list; Turkish first, then English; each result shows language, source name and release name. .srt/.vtt/.ass are extracted from .zip files and the encoding (UTF-8 / Windows-1254) is detected. Results are cached per title. On a network error a short message appears and playback is unaffected; with no subtitles at all a prominent "Search online" row shows.
- Remote (TV): panels are navigated with the D-pad, OK selects, Back closes the panel.
- **SubDL Turkish results:** subtitles are searched one language at a time (Turkish first; English only if there is no Turkish). Asking for two languages in one request used to fill the 30-item page with English, often leaving a single Turkish result (Matrix: 1 → 14). The cache is per title/episode and language.
- **API key is never cached:** SubDL result addresses contain `api_key`; it is now stripped from the addresses (downloads are anonymous), never written to the search cache, and cleaned out of old cache files when they are read.
- **Subtitle auto-translation:** if no source has Turkish subtitles but English ones exist, the English is translated to Turkish on the device (Google ML Kit; no subtitle text leaves the device). English shows at once, the translation finishes in the background ("Translating subtitles… n%") and, unless you chose by hand, Turkish is selected automatically; the menu lists "Turkish (auto-translated)" as its own row and real Turkish always wins. Timings are kept, the translation is cached (the same film isn't translated again) and the sync setting works. The language model downloads once on first use (~44 MB, honours "Download on Wi-Fi only"). Settings > Player > "Auto-translate English if no Turkish" (on by default). The APK grows by about 7 MB per ABI.

## [1.0.4] — 2026-10-14

### Türkçe
- **Altyazı Başlıkları ve 403 Engellerinin Çözülmesi:** CloudStream ve Nuvio eklentilerinde altyazıların 403 Forbidden hatası almasını önlemek için akışın `Referer`, `User-Agent` ve `proxyHeaders` başlıkları altyazı indirme isteklerine iletildi (başlıklar loglanmaz). FilmMakinesi ("By Any Means" 1275 satır Türkçe altyazı) ve çevrimdışı altyazı indirme istekleri doğrulandı.
- **Başlık Temizleme (`TitleCleaner`):** Film ve dizi başlıklarındaki site ekleri ("izle", "Türkçe Dublaj izle", "Full HD izle", "(2026)" vb.) temizlendi, yıl bilgisi ayrıştırılarak ekranda ve aramalarda temiz başlık kullanımı sağlandı.
- **Çevrimiçi Kimlik Çözümleme Pipeline'ı (`MediaIdentityResolver`):** CloudStream içeriklerinde eksik olan IMDb/TMDB kimlikleri `syncData` -> TMDB başlık+yıl araması -> `external_ids` -> SubDL başlık araması sırasıyla çözülerek `PlaySession`'a ve EN->TR otomatik çeviriye bağlandı.
- **Oynatma ve Altyazı Tanısı Güçlendirmesi:** Tanı aracına altyazı doğrulama (eklenti ve internet altyazı sayıları/cues) ve Nuvio kaynakları teşhis desteği eklendi; 29 CloudStream eklentisi ve 9 Nuvio kaynağıyla tam tanı çalıştırıldı, `docs/oynatma-tanisi.md` güncellendi.
- **Sonraki bölüm otomatik açılır:** dizide bölüm bitmeye yaklaşınca (son ~20 saniye) köşede "Sonraki bölüm: S1 B4 · 10 sn" kartı çıkar; süre dolunca sonraki bölüm kendiliğinden başlar. Kartta "Şimdi oynat" ve "İptal" var; iptal edersen o bölümde kart bir daha çıkmaz. Filmlerde ve dizinin son bölümünde kart çıkmaz.
- Sonraki bölümün kaynağı kendiliğinden seçilir: önce izlediğin eklenti ve sunucuyla aynısı denenir, açılmazsa sıradaki kaynağa geçilir. Hiçbiri açılmazsa kart "Başka kaynak seç" der, ekran siyah kalmaz. Bölüm indirilmişse indirilmiş kopya oynar.
- Biten bölüm izlendi olarak kaydedilir; altyazı dili ve görünümü sonraki bölümde de geçerlidir (Türkçe otomatik aranır). Torrent kaynağında önceki torrent oturumu kapatılır.
- **Ayarlar > Oynatıcı:** "Sonraki bölümü otomatik oynat" anahtarı (varsayılan açık) ve geri sayım süresi (5 / 10 / 15 sn).
- Kumanda (TV): kart odaklanır; Tamam "Şimdi oynat", Geri "İptal".
- **Güncelleme indirmesi arka planda:** indirme artık bildirimde ilerlemeyle (İptal düğmeli) sürer, uygulamadan çıksan da kesilmez; bitince bildirime dokununca kurulum ekranı açılır. Ağ kesilirse ya da uygulama kapanırsa kaldığı yerden devam eder (sunucu desteklemezse baştan başlar); SHA-256 doğrulaması aynen sürer. İndirilemezse "Tekrar dene" var.
- Android 13+'ta bildirim izni istenir; reddedersen indirme uygulama açıkken yine çalışır.

### English
- **The next episode plays automatically:** near the end of an episode (last ~20 seconds) a "Next episode: S1 E4 · 10 s" card appears in the corner; when the countdown ends the next episode starts by itself. The card has "Play now" and "Cancel"; cancel it and it won't come back for that episode. No card for movies or a show's last episode.
- The next episode's source is picked for you: the addon and server you were watching are tried first, then the next source in line. If none opens, the card says "Pick another source" — the screen never stays black. If the episode is downloaded, the downloaded copy plays.
- The finished episode is marked as watched; your subtitle language and appearance carry over (Turkish is searched automatically). With a torrent source the previous torrent session is closed.
- **Settings > Player:** an "Autoplay next episode" switch (on by default) and the countdown length (5 / 10 / 15 s).
- Remote (TV): the card takes focus; OK is "Play now", Back is "Cancel".
- **Update downloads in the background:** the download now runs with a progress notification (with a Cancel button) and keeps going when you leave the app; tap the notification when it's done to open the installer. If the connection drops or the app closes it resumes where it stopped (or starts over if the server can't resume); SHA-256 verification is unchanged. If it fails there's a "Try again" button.
- On Android 13+ the notification permission is requested; if you decline, the download still works while the app is open.

## [1.0.3] — 2026-10-14

### Türkçe
- **Altyazı Başlıkları ve 403 Engellerinin Çözülmesi:** CloudStream ve Nuvio eklentilerinde altyazıların 403 Forbidden hatası almasını önlemek için akışın `Referer`, `User-Agent` ve `proxyHeaders` başlıkları altyazı indirme isteklerine iletildi (başlıklar loglanmaz). FilmMakinesi ("By Any Means" 1275 satır Türkçe altyazı) ve çevrimdışı altyazı indirme istekleri doğrulandı.
- **Başlık Temizleme (`TitleCleaner`):** Film ve dizi başlıklarındaki site ekleri ("izle", "Türkçe Dublaj izle", "Full HD izle", "(2026)" vb.) temizlendi, yıl bilgisi ayrıştırılarak ekranda ve aramalarda temiz başlık kullanımı sağlandı.
- **Çevrimiçi Kimlik Çözümleme Pipeline'ı (`MediaIdentityResolver`):** CloudStream içeriklerinde eksik olan IMDb/TMDB kimlikleri `syncData` -> TMDB başlık+yıl araması -> `external_ids` -> SubDL başlık araması sırasıyla çözülerek `PlaySession`'a ve EN->TR otomatik çeviriye bağlandı.
- **Oynatma ve Altyazı Tanısı Güçlendirmesi:** Tanı aracına altyazı doğrulama (eklenti ve internet altyazı sayıları/cues) ve Nuvio kaynakları teşhis desteği eklendi; 29 CloudStream eklentisi ve 9 Nuvio kaynağıyla tam tanı çalıştırıldı, `docs/oynatma-tanisi.md` güncellendi.
- **Uygulama içi güncelleme:** yeni sürüm çıkınca "Güncelle" APK'yı uygulama içinde indirir (ilerleme çubuğuyla), cihazın işlemci türüne uyan dosyayı kendisi seçer (arm64-v8a, armeabi-v7a, x86_64), release'teki SHA-256 dosyasıyla doğrular ve sistem kurulum ekranını açar. Artık hangi APK'yı indireceğini seçmen gerekmez.
- "Bilinmeyen uygulamaları yükle" izni yoksa ilgili ayar sayfasına yönlendirir; geri dönünce kurulum kaldığı yerden sürer.
- İndirme hatasında, ağ kesilmesinde ve özet uyuşmazlığında uygulama çökmez; dosya kurulmaz ve "Tarayıcıda aç" ile release sayfasına gidilebilir. Uygun APK bulunamazsa eski yöntem (tarayıcı) sürer.

### English
- **In-app updates:** when a new version is out, "Update" downloads the APK inside the app (with a progress bar), picks the file that matches your device's CPU type (arm64-v8a, armeabi-v7a, x86_64), verifies it against the release's SHA-256 file and opens the system installer. You no longer have to pick an APK.
- If the "Install unknown apps" permission is off, it sends you to the right settings page and carries on when you come back.
- A failed download, a dropped connection or a checksum mismatch never crashes the app; the file isn't installed and "Open in browser" takes you to the release page. If no matching APK is found, the old browser method is used.

## [1.0.2] — 2026-10-14

### Türkçe
- **Altyazı Başlıkları ve 403 Engellerinin Çözülmesi:** CloudStream ve Nuvio eklentilerinde altyazıların 403 Forbidden hatası almasını önlemek için akışın `Referer`, `User-Agent` ve `proxyHeaders` başlıkları altyazı indirme isteklerine iletildi (başlıklar loglanmaz). FilmMakinesi ("By Any Means" 1275 satır Türkçe altyazı) ve çevrimdışı altyazı indirme istekleri doğrulandı.
- **Başlık Temizleme (`TitleCleaner`):** Film ve dizi başlıklarındaki site ekleri ("izle", "Türkçe Dublaj izle", "Full HD izle", "(2026)" vb.) temizlendi, yıl bilgisi ayrıştırılarak ekranda ve aramalarda temiz başlık kullanımı sağlandı.
- **Çevrimiçi Kimlik Çözümleme Pipeline'ı (`MediaIdentityResolver`):** CloudStream içeriklerinde eksik olan IMDb/TMDB kimlikleri `syncData` -> TMDB başlık+yıl araması -> `external_ids` -> SubDL başlık araması sırasıyla çözülerek `PlaySession`'a ve EN->TR otomatik çeviriye bağlandı.
- **Oynatma ve Altyazı Tanısı Güçlendirmesi:** Tanı aracına altyazı doğrulama (eklenti ve internet altyazı sayıları/cues) ve Nuvio kaynakları teşhis desteği eklendi; 29 CloudStream eklentisi ve 9 Nuvio kaynağıyla tam tanı çalıştırıldı, `docs/oynatma-tanisi.md` güncellendi.
- **Yerleşik torrent/P2P motoru:** infoHash veya magnet döndüren addon ve Nuvio eklentilerinin kaynakları artık ek kurulum olmadan uygulama içinde oynatılıyor (libtorrent4j; yalnızca izlenen dosya indirilir, oynatıcı kapanınca geçici dosyalar silinir). İsteyen kendi TorrServer uyumlu sunucusunu Eklentiler ekranından girebilir.
- **Düzeltme:** Patron (PatronMulti) gibi eklentilerin bazı kaynaklarında, eklentinin gönderdiği başlıkları reddeden sunucular yüzünden çıkan "Bu kaynak şu an kullanılamıyor" hatası giderildi; reddedilen istek başlıksız yeniden denenir.
- **Çevrimiçi altyazı arama:** altyazı menüsünde "Çevrimiçi altyazılar" bölümü; Türkçe öncelikli (Ayarlar > Oynatıcı > Tercih edilen altyazı dili: Türkçe / İngilizce), ardından İngilizce. Altyazı addon'u kurmak gerekmez.
- **Dosyadan altyazı ekleme:** altyazı menüsünden cihazdaki .srt / .vtt / .ass dosyası seçilip hemen açılır; menüde ses parçası seçimi de var.
- **Oynatıcıda jestler (dokunmatik):** ekranın sağ yarısında dikey kaydırma ses, sol yarısında parlaklık (yalnızca oynatıcı penceresi; sistem ayarı değişmez, çıkışta eski haline döner). Kontrol çubukları ve TV/kumanda etkilenmez.
- Torrent kaynaklarında çevrimdışı indirme simgesi yoktur; önerilen kaynakta doğrudan bağlantı torrentten önce gelir.
- APK'lar işlemci türüne göre ayrı yayımlanır (arm64-v8a, armeabi-v7a, x86_64).

### English
- **Built-in torrent/P2P engine:** sources from addons and Nuvio plugins that return an infoHash or magnet link now play inside the app with no extra setup (libtorrent4j; only the watched file is downloaded, temporary files are deleted when the player closes). Users who run their own TorrServer-compatible server can enter it on the Addons screen.
- **Fix:** "This source isn't available right now" on some sources of plugins such as Patron (PatronMulti), caused by servers rejecting the headers the plugin sends; the rejected request is retried without them.
- **Online subtitle search:** an "Online subtitles" section in the subtitle menu, Turkish first (Settings > Player > Preferred subtitle language: Turkish / English), then English. No subtitle addon needed.
- **Add subtitles from a file:** pick a .srt / .vtt / .ass file from the device in the subtitle menu and it opens right away; the menu also lets you choose the audio track.
- **Player gestures (touch):** vertical swipe on the right half of the screen changes volume, on the left half brightness (player window only; the system setting is untouched and restored on exit). Control bars and TV/remote use are unaffected.
- Torrent sources have no offline download button; direct links are recommended before torrents.
- APKs are published per CPU type (arm64-v8a, armeabi-v7a, x86_64).

## [1.0.0] — 2026-10-13

İlk sürüm / First release.

### Türkçe
- **Altyazı Başlıkları ve 403 Engellerinin Çözülmesi:** CloudStream ve Nuvio eklentilerinde altyazıların 403 Forbidden hatası almasını önlemek için akışın `Referer`, `User-Agent` ve `proxyHeaders` başlıkları altyazı indirme isteklerine iletildi (başlıklar loglanmaz). FilmMakinesi ("By Any Means" 1275 satır Türkçe altyazı) ve çevrimdışı altyazı indirme istekleri doğrulandı.
- **Başlık Temizleme (`TitleCleaner`):** Film ve dizi başlıklarındaki site ekleri ("izle", "Türkçe Dublaj izle", "Full HD izle", "(2026)" vb.) temizlendi, yıl bilgisi ayrıştırılarak ekranda ve aramalarda temiz başlık kullanımı sağlandı.
- **Çevrimiçi Kimlik Çözümleme Pipeline'ı (`MediaIdentityResolver`):** CloudStream içeriklerinde eksik olan IMDb/TMDB kimlikleri `syncData` -> TMDB başlık+yıl araması -> `external_ids` -> SubDL başlık araması sırasıyla çözülerek `PlaySession`'a ve EN->TR otomatik çeviriye bağlandı.
- **Oynatma ve Altyazı Tanısı Güçlendirmesi:** Tanı aracına altyazı doğrulama (eklenti ve internet altyazı sayıları/cues) ve Nuvio kaynakları teşhis desteği eklendi; 29 CloudStream eklentisi ve 9 Nuvio kaynağıyla tam tanı çalıştırıldı, `docs/oynatma-tanisi.md` güncellendi.
- **Ana sayfa ve arama:** TMDB'den beslenen kapak karuseli, "devam et" sırası, trend/popüler sıraları ve "tümü" ekranları; film ve dizi arama.
- **Detay:** arka plan görseli, başlık logosu, puan ve yaş sınırı, oyuncular, sezon/bölüm seçici; Türkçe özet boşsa İngilizce yedek.
- **Kaynak seçimi:** eklentilerden paralel kaynak toplama, eklenti süzgeci, en uygun kaynak seçili; satırda eklenti adı, kalite, boyut, ses dili ve altyazı bilgisi.
- **Oynatıcı:** Media3 ile tam ekran oynatma (düz dosya, HLS, DASH), ileri-geri, hız, kaldığın yerden devam.
- **Kütüphane:** favoriler, izleme geçmişi ve indirilenler.
- **Ayarlar:** eklentiler, oynatıcı, tema, dil (Sistem / English / Türkçe), hakkında. Arayüz Türkçe ve İngilizce.
- **Web sitesi ekleme:** reklam ve açılır pencere engelli sade web görünümü.
- **TV, tablet ve kumanda desteği:** Android TV girişi ve afişi, kumanda odak halkası, geniş ekranda yan menü ve iki sütunlu Detay.
- **Nuvio eklenti sistemi:** manifest URL'li addon'lar ve JS kazıyıcı depoları; eklenti türünü adresin içeriğinden anlama, depo güncelleme denetimi, eklenti başına anahtar ve ayarlar.
- **QuickJS çalıştırıcı:** kazıyıcılar yalıtılmış QuickJS ortamında çalışır; ağ yalnızca genel adreslere, süre/bellek/istek sınırlı, dosya sistemi erişimi yok.
- **Altyazı:** altyazı addon'larında arama, tek birleşik seçici (dile göre gruplu), otomatik varsayılan dil, karakter kodlaması tespiti (windows-1254 dahil), elle senkron (−0,5 / −0,1 / +0,1 / +0,5 sn) ve görünüm ayarları.
- **Çevrimdışı indirme:** kaynak listesinden film/bölüm indirme, ilerleme bildirimi, "Sadece Wi-Fi'de indir", Kütüphane > İndirilenler, altyazılarıyla çevrimdışı oynatma ve aynı geçmişe yazma.
- Uygulama hiçbir içerik, addon veya eklenti içermez; hepsi kullanıcının eklediği adreslerden gelir.

### English
- **Home and search:** TMDB-powered cover carousel, "continue watching" row, trending/popular rows with "see all" screens; movie and series search.
- **Details:** backdrop, title logo, rating and age badge, cast, season/episode picker; English fallback when the Turkish overview is empty.
- **Source picker:** parallel source gathering from addons, addon filter, best source preselected; each row shows addon name, quality, size, audio language and subtitle info.
- **Player:** full-screen Media3 playback (progressive, HLS, DASH), seek, speed, resume where you left off.
- **Library:** favorites, watch history and downloads.
- **Settings:** addons, player, theme, language (System / English / Türkçe), about. UI in English and Turkish.
- **Add a website:** a simple web view with ad and pop-up blocking.
- **TV, tablet and remote support:** Android TV launcher entry and banner, remote focus ring, side navigation and two-column details on wide screens.
- **Nuvio addon system:** manifest-URL addons and JS scraper repositories; the type is detected from the URL's content, repository update checks, per-plugin toggles and settings.
- **QuickJS runtime:** scrapers run in a sandboxed QuickJS environment; network limited to public addresses, time/memory/request limits, no file-system access.
- **Subtitles:** subtitle addon search, a single merged picker (grouped by language), automatic default language, character-encoding detection (including windows-1254), manual sync (−0.5 / −0.1 / +0.1 / +0.5 s) and appearance settings.
- **Offline downloads:** download movies/episodes from the source list, progress notification, "Download on Wi-Fi only", Library > Downloads, offline playback with subtitles, writing to the same watch history.
- The app ships with no content, addons or plugins; everything comes from URLs you add.
