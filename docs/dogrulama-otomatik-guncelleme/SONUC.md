# Eklentileri otomatik güncelleme — doğrulama

Dal `ozellik/otomatik-guncelleme` (taban `ozellik/watchlist-izlendi`). Tarih 2026-12-26. Cihaz LDPlayer (127.0.0.1:5555), **release (R8) derlemesi** `Play-1.4.2.apk` (`assembleRelease`, sürüm numarası değişmedi), `pm install -r` ile üstüne kuruldu; uygulama verisi silinmedi.

## Ne yapıldı

Tek motor: elle "Tümünü denetle" ile otomatik güncelleme aynı kodu kullanır.

| Parça | Dosya | Görev |
|---|---|---|
| Hedefler | `data/plugin/PluginUpdater.kt` (`PluginUpdater`) | Adresle kurulan Nuvio addon'ları, Nuvio eklenti depoları, CloudStream depoları için denetim hedefi kurar (`addon:`, `nuvio:`, `cs:` anahtarları). |
| Motor | aynı dosya (`PluginUpdateEngine`) | Sırayla denetler, bir deponun hatası diğerlerini durdurmaz; ortak kilit; arada başka güncelleme uygulandıysa eski plan "eski-plan" nedeniyle atlanır. |
| Addon manifest kuralı | `data/addon/AddonManifestUpdateRules.kt` | Yeni manifest kurulumdaki ayrıştırıcıdan geçer, aynı `id`, akış/altyazı/katalog yeteneği kaybolmaz, sürüm geriye giderse değişmemiş sayılır; aksi halde eski kayıt kalır. |
| Addon uygulama | `data/addon/AddonRepository.kt` | `updatableAddons` (yalnızca http/https; `local-catalog:` girmez), `checkForUpdate`, `applyUpdate` (yalnızca ad/sürüm/açıklama/manifest; satır kimliği ve açık/kapalı değişmez). |
| Otomatik kural | `data/plugin/PluginAutoUpdateRules.kt` | 24 saat / başarısızlıktan sonra 1 saat / saat geri alındıysa hemen; başarılı = öğe yok ya da en az biri denetlendi. |
| Otomatik çalıştırıcı | `data/plugin/PluginAutoUpdater.kt` | Anahtar, zaman damgaları, oynatıcı açıkken bekleme, sessiz hata. |
| Bağlantı | `AppContainer.startPluginAutoUpdate()`, `MainActivity` | Süreç başına bir kez, 20 sn gecikmeyle `appScope`'ta; bir şey kurulduysa Toast `plugins_auto_updated`. |
| Oynatıcı durumu | `PlayerActivity.isOpen()` | Yalnızca okuma (companion'a eklendi). `PlayerScreen.kt`'ye dokunulmadı. |
| Ayar | `SettingsRepository`, `SettingsScreen` | "Eklentileri otomatik güncelle" (varsayılan açık) + son başarılı denetim zamanı; "Tüm ayarları sıfırla" anahtarı varsayılana döndürür. |
| Elle akış | `PluginUpdateViewModel`, `PluginRepos.kt`, `PluginUpdateDialogs.kt` | "Tümünü denetle" artık motoru kullanır; addon'lar da listeye girer. Elle akışta CloudStream yeniden başlatma penceresi aynen çıkar. |
| Metinler | `values/strings.xml`, `values-tr/strings.xml` | 3 string + 1 plurals, iki dilde. |

## Birim testleri

`./gradlew testDebugUnitTest`: ilk turda 1906 test; PR #16 düzeltmelerinden sonra **tam takım 1910 test, 0 hata, 2 atlanan, BUILD SUCCESSFUL.**

| Test | Sayı | Kapsadığı |
|---|---|---|
| `PluginAutoUpdateRulesTest` | 6 | 24 saat kuralı, ilk çalışma, saat geri alma, başarısızlıktan sonra 1 saat, anahtar kapalı, başarı tanımı |
| `PluginAutoUpdaterTest` | 7 | güncelleme kurulur + başarı kaydedilir + **açık/kapalı korunur**; 24 saat dolmadan çalışmaz; **anahtar kapalıyken hiçbir şey yapılmaz**; **hata sessiz, eski sürüm kalır, sonra yeniden denenir**; bozuk bir depo diğerlerini durdurmaz; inmeyen dosya eski sürümü bırakır ama başarıyı bozmaz; oynatıcı açıkken bekler |
| `AddonManifestUpdateRulesTest` | 6 | yeni katalog kabul; yalnızca-katalog addon yine yalnızca katalog; aynı manifest değişmedi; **bozuk/başka id'li manifest reddedilir**; eski sürüm kurulmaz; altyazı addon'u altyazıyı kaybedemez |
| `AddonRepositoryTest` (+5) | 14 | manifest değişir, kapalı durum korunur; değişmemişe güncelleme yok; **bozuk manifestte eskisi kalır**; ağ hatasında eskisi kalır; `local-catalog:` güncellenmez |

## Cihaz denemeleri (release, sahte depolar)

Release'te `PlayNetworkGuard` yerel/özel adresleri engellediği için sahte depolar geçici, gizli bir GitHub gist'ine konuldu (Nuvio deposu + JS, CloudStream deposu + iki `.cs3`, addon manifest'i). Test bitince gist silindi ve üç sahte kaynak uygulamadan arayüzle kaldırıldı (veritabanında 0 satır, diskte 0 dosya). Sahte CloudStream eklentisi (`PlayAutoTest`) yüklenince `PlayTestCs PlayAutoTest kod=vN yuklendi` yazar; böylece hangi kodun çalıştığı görülür. 24 saatin geçmesi cihaz saati ileri alınarak sağlandı (logcat tarihleri bu yüzden ileridedir); sonunda saat gerçek yerel saate ve otomatik saate döndürüldü.

Sahte Nuvio eklentisi ve sahte addon güncellemeden önce **kapatıldı**; güncellemeden sonra kapalı kaldıkları denetlendi.

| Tur | Ne denendi | Sonuç | Kanıt |
|---|---|---|---|
| İlk çalışma | Gerçek depolarla ilk açılış (anahtar açık, hiç denetim yok) | Otomatik çalıştı: 10 öğe; AltyazıDB 0.3.8→0.3.9, AltyazıTR ve Anthology addon'ları güncellendi; BigBullApp'te 429 nedeniyle 95 dosya atlandı (eski sürüm kaldı) | — (ekran görüntüsü alınmadı) |
| A — Nuvio | Depoda sürüm 1.0.0→1.1.0 + yeni JS | Dosya v2 (sha `cd4f1349…`), satır kapalı kaldı, Toast "89 eklenti güncellendi" (gerçek depolardaki değişikliklerle birlikte) | `A-nuvio-toast.png`, `logcat-A-nuvio.txt` |
| B — CloudStream | `.cs3` sürüm 1→2 | `475.dex` v2 (sha `bc69aa1c…`), salt okunur, `.bak`/yarım dosya yok, **yeniden başlatma penceresi çıkmadı**, Toast "1 eklenti güncellendi". İlk denemede gist önbelleği yüzünden değişiklik görülmedi, beklenip yinelendi. | `B-cloudstream-toast.png`, `B-cloudstream-pencere-yok.png`, `logcat-B-cloudstream.txt` |
| B2 | Saat değiştirmeden yeniden açılış | `PlayAutoTest kod=v2 yuklendi` (yeni kod sonraki açılışta yüklendi); denetim yok | `logcat-B2-yeniden-acilis.txt` |
| C — addon | Manifest 1.0.0→1.1.0, yeni katalog | Manifest yenilendi, satır kapalı kaldı | `C-addon-toast.png`, `logcat-C-addon.txt` |
| D — başarı | +25 saat, değişiklik yok | `başarılı=true`, güncellenen 0, Toast yok | `D-basarili-toast.png` (Toast yok), `logcat-D-basarili.txt` |
| E — 24 saat dolmadı | Saat değiştirmeden yeniden açılış | Otomatik satırı yok | `logcat-E-24saat-dolmadi.txt` |
| Ayar | Satır + son denetim zamanı; kumanda | "Son denetim: 31 Ara 2026 02:39"; DPAD ile odak halkası satırda, Tamam anahtarı çevirdi, Aşağı sonraki satıra (tek odak durağı) | `01`–`04b` png |
| F — anahtar kapalı | +25 saat, anahtar kapalı | Hiç denetim yok. Anahtar sonra arayüzden yeniden açıldı | `logcat-F-anahtar-kapali.txt` |
| G — elle | "Tümünü denetle" | Pencerede "PlayAutoTest Katalog · Nuvio" (addon) ve All-in-One-Nuvio'nun yeni eklentisi; Güncelle → addon 1.2.0, kapalı kaldı | `05`, `06` png, `logcat-G-elle-tumunu-denetle.txt` |
| H — bozuk manifest | Manifest yerine HTML, +25 saat | "denetlenemedi … neden=InvalidField"; addon 1.2.0 ve eski manifest korundu; ekranda ileti yok; diğer depolar denetlendi | `H-bozuk-manifest-toast.png`, `logcat-H-bozuk-manifest.txt` |

Tur C sırasında başarı kuralı eski hâlindeydi (`başarılı=false`, çünkü All-in-One-Nuvio'nun "VixSrc" dosyası her turda indirilemiyordu ve bu, her açılışta tüm depoların yeniden denetlenmesine yol açardı). Kural "en az biri denetlendiyse başarılı" olarak değiştirildi, testler ve `CLAUDE.md` güncellendi, release yeniden derlenip kuruldu; Tur D ve sonrası yeni kuralla.

Bulgu: gerçek izlelan deposu bir turda 49 değişiklik gösterdi (depodaki gerçek değişiklik; sonraki turda 0).

## PR #16 incelemesi düzeltmeleri (2026-12-26, ikinci tur)

İki sorun aynı dalda düzeltildi; release yeniden derlenip kuruldu (veri silinmedi), yeni sahte depolarla (yine geçici gizli gist; test sonunda silindi, iki depo arayüzden kaldırıldı, veritabanında ve diskte 0) denendi.

**1) Tek depo güncellemesi çalışmıyordu.** `PluginUpdateViewModel.checkOne` planı motorun dışında kuruyordu; denetim kuşağı -1 kaldığı için `PluginUpdateEngine.applyAll` onu "eski-plan" diye atlıyordu (pencere çıkıyor, "Güncelle" hiçbir şey yapmıyordu). Önce bunu yakalayan `PluginRepositoryTest.singleRepoCheckFromCardIsApplied` yazıldı ve eski kodda **başarısız oldu** (`expected:<1.[1].0> but was:<1.[0].0>`). Düzeltme: tek denetim de motordan geçer (`PluginUpdateEngine.checkOne`: ortak kilit + kuşak damgası); ağ ve `AddonException` iletileri eskisi gibi (hata çağırana atılır). Ek test `PluginAutoUpdaterTest.singleCheckThroughEngineIsApplied`.

**2) Otomatik güncelleme hiçbir eklentiyi silmez.** `PluginUpdater.autoTargets()` hedefleri `removeMissing = false` ile kurar: Nuvio planından ve CloudStream planından (`CsUpdatePlan.withoutRemovals`) kalkanlar çıkarılır; yalnızca silme içeren depo boş plan olur, otomatikte güncelleme sayılmaz, Toast'a girmez. Elle güncelleme (kart düğmesi ve "Tümünü denetle") değişmedi: kalkanlar "Kaldırılacak" diye listelenir, onaylanınca silinir. Günlükte otomatikte korunan sayısı `kalkan_korunur=N`. Testler: `PluginRepositoryTest.automaticUpdateNeverRemovesButManualUpdateDoes` (Nuvio), `CsRepositoryUpdateTest.automaticUpdateNeverRemovesButManualUpdateDoes` (CloudStream).

| Tur | Ne denendi | Sonuç | Kanıt |
|---|---|---|---|
| Nuvio tek denetim | Depoda N1 1.0.0→1.1.0; "Kurulu tüm depolar"da PlayTek Nuvio kartının denetle düğmesi → Güncelle | Pencere "Güncellenecek: PlayTek N1"; N1 1.1.0, dosya kod=v2, depo 1.1.0, "Güncellendi" | `tek-denetim/01`, `02`, `logcat-tek-denetim.txt` |
| CloudStream tek denetim | CS A sürüm 1→2 (yeni `.cs3`); kart düğmesi → Güncelle | A sürüm 2, `527.dex` özeti v2 dex'iyle aynı (`bc69aa1c…`), salt okunur; elle akışta yeniden başlatma penceresi çıktı ("Sonra" seçildi) | `tek-denetim/03`, `04`, `logcat-tek-denetim.txt` |
| I — otomatik silmez | Depodan N2 ve CS B kaldırıldı, saat ileri alındı | `kalkan_korunur=1` (PlayTek Nuvio, PlayTek CS; ayrıca gerçek BigBullApp CS'de 1); bu depolar "güncelleme_olan"a girmedi; N2 ve B kayıtlarıyla ve dosyalarıyla yerinde. Toast "50 eklenti güncellendi" gerçek depolardaki güncellemelerden (izlelan 49 + BigBullApp 1) | `I-otomatik-silmez-toast.png`, `logcat-I-otomatik-silmez.txt` |
| Elle silme | "Tümünü denetle" penceresi | "Kaldırılacak: PlayTek N2", "Kaldırılacak: PlayTek CS B" (ve gerçek BigBullApp'te "Cizgimax") listelendi; kullanıcı verisine dokunmamak için Vazgeç denildi | `tek-denetim/05` |
| Elle silme | PlayTek Nuvio ve PlayTek CS kart düğmeleri → Güncelle | N2 ve CS B kayıtları ve dosyaları (`529.js`, `526.dex`) silindi | `tek-denetim/06`, `07`, `08`, `logcat-elle-silme.txt` |

## Regresyon ("Test" profili, düzeltilmiş release; ikinci tur ilk turun dosyalarının yerine yazıldı)

| İçerik | 60 sn oynadı | Geri | Kanıt |
|---|---|---|---|
| Örümcek-Adam (2002) | evet | ana ekrana döndü | `regresyon/orumcek-adam-60sn.png` |
| Joker (2019) | evet | ana ekrana döndü | `regresyon/joker-60sn.png` |
| Criminal Minds S1 B1 | evet | ana ekrana döndü | `regresyon/criminal-minds-s1b1-60sn.png` |
| BBC News HD (Canlı TV) | evet | ana ekrana döndü | `regresyon/bbc-news-hd-60sn.png` |

Bu sürecin logcat'i: FATAL EXCEPTION 0, VerifyError 0, "ANR in" 0, crash tamponu boş (`regresyon/logcat-regresyon.txt`; tam logcat başka bileşenlerin adreslerini içerdiği için eklenmedi). Bu açılışta saat geri alındığı için otomatik güncelleme yeniden çalıştı: `öğe=10 denetlenen=10 güncellenen=0 atlanan=1 başarılı=true`. İlk turdaki regresyon (önceki derleme) da aynı sonuçla geçmişti.

## Günlük

`PlayUpdate` satırlarında yalnızca depo/eklenti adı, tür ve sayılar var; kanıt dosyalarında adres yok (`https?://` taraması 0).

## Denenmeyenler / sınırlar

- İngilizce arayüz cihazda açılmadı; İngilizce metinler yalnızca `StringResourcesTest` ile (anahtar eşitliği) denetlendi.
- "Oynatıcı açıkken başlamaz/bekler" yalnızca birim testiyle doğrulandı; cihazda oynatma sırasında 24 saatin dolduğu bir tur yapılmadı. PiP ile ayrıca denenmedi.
- Gerçek depolardaki ilk otomatik çalışmanın Toast'u ekrana yakalanmadı (yalnızca log ve veritabanı).
- Başarısız deneme sonrası "1 saat sonra yeniden" kuralı cihazda ağ kesilerek denenmedi; birim testli.
