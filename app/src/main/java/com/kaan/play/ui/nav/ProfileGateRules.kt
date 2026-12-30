package com.kaan.play.ui.nav

/**
 * Açılışta profil seçim kapısı gösterilsin mi? Girdiler DataStore'dan gelen ilk GERÇEK değerlerdir
 * (başlangıç değeri değil); çağıran bunları bekledikten sonra tek seferde karar verir.
 *
 * - Profil yoksa kapı açık (kurulum/seçim ekranı gerekir).
 * - "Son profili hatırla" kapalıysa kapı açık.
 * - Hatırlanacak aktif profil yoksa kapı açık.
 * - Etkin profil başka cihazda silindiyse kapı açık (kullanıcı yeniden seçer).
 * - Aksi halde kapalı: doğrudan ana sayfa.
 */
fun shouldShowProfileGate(
    profileCount: Int,
    hasActive: Boolean,
    rememberLast: Boolean,
    selectionRequired: Boolean = false,
): Boolean = profileCount == 0 || !rememberLast || !hasActive || selectionRequired

/** Profil ekranı nereden açıldı: açılış kapısı (henüz profil seçilmedi) ya da uygulama içi (avatar/Ayarlar). */
enum class ProfileGateOrigin { Launch, InApp }

/**
 * Play Özeti satırı yalnızca uygulama içinden açılan profil ekranında ve etkin profil varken görünür.
 * Açılış kapısında görünmez: o anda profil seçilmemiştir; dokunan kişi PIN'i atlayıp son profilin
 * geçmişini görürdü.
 */
fun showSummaryEntry(origin: ProfileGateOrigin, hasActive: Boolean): Boolean =
    origin == ProfileGateOrigin.InApp && hasActive
