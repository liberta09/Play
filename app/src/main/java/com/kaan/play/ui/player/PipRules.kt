package com.kaan.play.ui.player

/**
 * Resim içinde resim (PiP) kuralları (Android'den bağımsız, birim testli). Yalnızca dokunmatik cihazda (TV/kumandada hiçbir şey
 * değişmez); Ayarlar > Oynatıcı'daki anahtar açıkken; oynarken girilir.
 */
object PipRules {
    /** PictureInPictureParams (en-boy oranı, kaynak dikdörtgeni, uzak eylem) Android 8.0'dan beri vardır. */
    const val MIN_SDK = 26

    /** Android 12+: Ana ekran hareketinde kendiliğinden giriş (setAutoEnterEnabled). */
    const val AUTO_ENTER_SDK = 31

    /** Sistemin kabul ettiği en geniş oran 2.39:1, en dar 1:2.39. */
    private const val MAX_NUM = 239
    private const val MAX_DEN = 100

    /** Cihaz PiP'i destekliyor ve dokunmatik (TV/leanback değil) mi. */
    fun isSupported(sdkInt: Int, hasPipFeature: Boolean, hasTouchscreen: Boolean, isTelevision: Boolean): Boolean =
        sdkInt >= MIN_SDK && hasPipFeature && hasTouchscreen && !isTelevision

    /**
     * Şu an PiP'e girilebilir mi. Girilmez: desteklenmiyor ya da anahtar kapalı; duraklatılmış/bitmiş; hata ekranı ya da kaynak
     * aranıyor/bulunamadı; kilit açık; uyku zamanlayıcısı oynatmayı durdurmuş; oynatıcı kapanıyor/sonraki bölüme geçiyor.
     */
    fun canEnter(
        supported: Boolean,
        enabled: Boolean,
        playing: Boolean,
        hasError: Boolean,
        sourceBusy: Boolean,
        locked: Boolean,
        sleepStopped: Boolean,
        leaving: Boolean,
    ): Boolean = supported && enabled && playing && !hasError && !sourceBusy && !locked && !sleepStopped && !leaving

    /**
     * PiP penceresinin en-boy oranı (pay, payda): videonun görüntü oranı 1:2.39 – 2.39:1 aralığına kırpılır; boyut bilinmiyorsa 16:9.
     * [pixelRatio]: piksel en-boy oranı (anamorfik videoda 1'den farklı).
     */
    fun aspectRatio(width: Int, height: Int, pixelRatio: Float = 1f): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 16 to 9
        val par = if (pixelRatio > 0f) pixelRatio else 1f
        val w = Math.round(width * par).coerceAtLeast(1)
        val ratio = w.toDouble() / height
        return when {
            ratio > MAX_NUM.toDouble() / MAX_DEN -> MAX_NUM to MAX_DEN
            ratio < MAX_DEN.toDouble() / MAX_NUM -> MAX_DEN to MAX_NUM
            else -> {
                val g = gcd(w, height)
                (w / g) to (height / g)
            }
        }
    }

    /**
     * PiP penceresindeyken ekran kapandı (ACTION_SCREEN_OFF ya da ekran kapalıyken onStop): oynatma duraklar ve konum kaydedilir, pencere
     * açık kalır. Ekran açılınca kendiliğinden oynamaz (yalnızca kullanıcı başlatır).
     */
    fun pauseOnScreenOff(inPip: Boolean, screenOn: Boolean): Boolean = inPip && !screenOn

    private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
}
