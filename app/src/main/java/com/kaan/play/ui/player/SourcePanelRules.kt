package com.kaan.play.ui.player

/**
 * Kaynak panelinin (Kaynak ve altyazı) kaynak seçimi kuralları (Android'den bağımsız).
 *
 * Panel açıkken çalan kaynak arka planda değişebilir (ör. otomatik dublaj geçişi). Panel, açıldığı andaki kaynağı "seçili" diye
 * saklarsa Uygula o eski kaynağı geri getirir ve kullanıcı hiçbir satıra dokunmadan dublajlı kaynaktan altyazılıya dönülür (1.4.2,
 * gerçek kaynakla kanıt: `docs/dogrulama-1.4.2/SONUC.md` "Gerçek kaynak"). Bu yüzden kullanıcının seçimi ayrı tutulur:
 * dokunulmadıysa panel çalanı gösterir ve Uygula kaynağa dokunmaz.
 */
object SourcePanelRules {

    /** Panelde işaretli görünen kaynak: kullanıcı bir satıra dokunduysa o, dokunmadıysa şu an çalan (canlı). */
    fun <T> shown(userPick: T?, current: T?): T? = userPick ?: current

    /** Uygula'da kaynak değişir mi: yalnızca kullanıcı panelde bir satıra dokunduysa ve o satır çalan kaynaktan farklıysa. */
    fun shouldSwitch(userPickUrl: String?, currentUrl: String?): Boolean = userPickUrl != null && userPickUrl != currentUrl
}
