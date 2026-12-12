package com.kaan.play.ui.player

/**
 * Bir yüklemenin bitişi gerçek mi (Android'den bağımsız, birim testli).
 *
 * Kaldığı yerden (ör. 50. dk) devam ederken süresi kısa bir kaynak (ör. 23 dk) ya da aynı filmin biraz kısa bir kesimi açılınca
 * başlangıç konumu süreyi aşar ve oynatıcı hiç oynamadan "bitti" der. Bu **sahte bitiş**tir: izleme kaydı yazılmaz, oynatıcı kapanmaz,
 * sonraki bölüme geçilmez, uyku zamanlayıcısı tetiklenmez; kaynak bu içerik için hatalı sayılır.
 *
 * Girdiler yalnızca bu yüklemeye aittir: başlangıç konumu, süre, gerçekten oynanan süre (oynarken geçen zaman; sarma/atlama sayılmaz)
 * ve yüklemeden sonra elle (ya da atlama düğmesiyle) sona sarılıp sarılmadığı.
 */
object PlaybackEndRules {
    /** Gerçek bitiş için bu yüklemede en az bu kadar oynamış olmak gerekir. */
    const val MIN_PLAYED_MS = 3_000L

    /** Başlangıç konumu sona bu kadar yakınsa (ya da ötesindeyse) bitiş sahtedir; sona sarma da bu payla anlaşılır. */
    const val NEAR_END_MS = 3_000L

    /**
     * Kullanıcı sarmadığı hâlde konum başlangıcın bu kadar gerisindeyse kaynak başlangıç konumunu yok saymıştır (sarılamayan akış 0'dan
     * oynar): o konum kaydedilmez ve kaldığı yer sayılmaz.
     */
    const val IGNORED_START_MS = 5_000L

    /** Kaynak başlangıç konumunu yok saydı mı (kullanıcı sarmadan konum başlangıcın [IGNORED_START_MS] gerisinde). */
    fun startIgnored(startPositionMs: Long, positionMs: Long, userSought: Boolean): Boolean =
        !userSought && positionMs < startPositionMs - IGNORED_START_MS

    /** Başlangıç konumu sonun [NEAR_END_MS] yakınında ya da ötesinde mi. */
    fun startsAtEnd(startPositionMs: Long, durationMs: Long): Boolean =
        durationMs > 0L && startPositionMs >= durationMs - NEAR_END_MS

    /** [targetMs] konumuna sarmak sona sarmak mı. */
    fun isSeekToEnd(targetMs: Long, durationMs: Long): Boolean =
        durationMs > 0L && targetMs >= durationMs - NEAR_END_MS

    /**
     * Gerçek bitiş = süre biliniyor VE (en az [MIN_PLAYED_MS] gerçekten oynadı YA DA elle sona sarıldı). Oynamadan biten ya da sona
     * yakın/ötesinde başlayan yükleme sahtedir. Süre bilinmiyorsa gerçek bitiş sayılmaz.
     */
    fun isRealEnd(startPositionMs: Long, durationMs: Long, playedMs: Long, soughtToEnd: Boolean): Boolean {
        if (durationMs <= 0L) return false
        if (soughtToEnd) return true
        if (startsAtEnd(startPositionMs, durationMs)) return false
        return playedMs >= MIN_PLAYED_MS
    }

    /**
     * İzleme kaydı yazılabilir mi (tüm kayıt yolları için tek koruma). Yazılmaz: süre bilinmiyor; konum süreyi aşıyor; başlangıç konumu
     * süreye eşit ya da ötesinde; bitmişse ama bitiş sahteyse; sona yakın başlayıp henüz oynamamışsa; kaynak başlangıç konumunu yok
     * saymışsa ([startIgnored]; ör. kaldığı yer 59. dk, sarılamayan kaynak 0'dan oynuyor).
     */
    fun mayRecord(
        startPositionMs: Long,
        durationMs: Long,
        positionMs: Long,
        playedMs: Long,
        soughtToEnd: Boolean,
        ended: Boolean,
        userSought: Boolean = false,
    ): Boolean {
        if (durationMs <= 0L) return false
        if (startIgnored(startPositionMs, positionMs, userSought)) return false
        if (positionMs > durationMs) return false
        if (startPositionMs >= durationMs) return false
        if (ended && !isRealEnd(startPositionMs, durationMs, playedMs, soughtToEnd)) return false
        if (startsAtEnd(startPositionMs, durationMs) && playedMs < MIN_PLAYED_MS && !soughtToEnd) return false
        return true
    }

    /**
     * Kaynak değiştirirken/kurtarırken kaldığı yer. Bu yükleme oynamadan sona varmışsa (sahte bitiş ya da sona yakın başlangıç) oynatıcının
     * konumu yeni kaynağın süresidir, yanlıştır: yüklemenin başlangıç konumu kullanılır. Kaynak başlangıç konumunu yok saymışsa da
     * ([startIgnored]) başlangıç konumu kullanılır. Diğer her durumda oynatıcının konumu.
     */
    fun resumePosition(
        startPositionMs: Long,
        durationMs: Long,
        positionMs: Long,
        playedMs: Long,
        soughtToEnd: Boolean,
        ended: Boolean,
        userSought: Boolean = false,
    ): Long {
        if (startIgnored(startPositionMs, positionMs, userSought)) return startPositionMs
        if (durationMs <= 0L || soughtToEnd || playedMs >= MIN_PLAYED_MS) return positionMs
        return if (ended || startsAtEnd(startPositionMs, durationMs)) startPositionMs else positionMs
    }
}

/**
 * Tek bir yüklemenin sayaçları ([PlaybackEndRules] girdileri): başlangıç konumu, gerçekten oynanan süre (yalnızca oynarken geçen
 * zaman; sarma/atlama sayılmaz) ve sona sarılıp sarılmadığı. Her yeni yüklemede [reset] edilir. [clock] tekdüze saattir (ms).
 */
class PlaybackLoadTracker(private val clock: () -> Long) {
    var startPositionMs = 0L
        private set
    var soughtToEnd = false
        private set

    /** Bu yüklemede elle (ya da atlama düğmesiyle) herhangi bir yere sarıldı mı. */
    var userSought = false
        private set
    private var accumulatedMs = 0L
    private var playingSince = -1L

    /** [playingNow]: oynatıcı yükleme anında hâlâ "oynuyor" diyorsa sayaç hemen işler (durma olayı gelmeyebilir). */
    fun reset(startMs: Long, playingNow: Boolean = false) {
        startPositionMs = startMs.coerceAtLeast(0L)
        soughtToEnd = false
        userSought = false
        accumulatedMs = 0L
        playingSince = if (playingNow) clock() else -1L
    }

    fun onIsPlayingChanged(playing: Boolean) {
        val now = clock()
        if (playing) {
            if (playingSince < 0L) playingSince = now
        } else if (playingSince >= 0L) {
            accumulatedMs += (now - playingSince).coerceAtLeast(0L)
            playingSince = -1L
        }
    }

    /** Elle (ya da atlama düğmesiyle) sarma; son sarma geçerlidir. */
    fun onSeek(targetMs: Long, durationMs: Long) {
        soughtToEnd = PlaybackEndRules.isSeekToEnd(targetMs, durationMs)
        userSought = true
    }

    fun playedMs(): Long = accumulatedMs + if (playingSince >= 0L) (clock() - playingSince).coerceAtLeast(0L) else 0L

    fun isRealEnd(durationMs: Long): Boolean =
        PlaybackEndRules.isRealEnd(startPositionMs, durationMs, playedMs(), soughtToEnd)

    fun mayRecord(durationMs: Long, positionMs: Long, ended: Boolean): Boolean =
        PlaybackEndRules.mayRecord(startPositionMs, durationMs, positionMs, playedMs(), soughtToEnd, ended, userSought)

    fun resumePosition(durationMs: Long, positionMs: Long, ended: Boolean): Long =
        PlaybackEndRules.resumePosition(startPositionMs, durationMs, positionMs, playedMs(), soughtToEnd, ended, userSought)
}
