package com.kaan.play.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kaan.play.R
import com.kaan.play.data.player.SleepTimerOption
import com.kaan.play.data.player.SleepTimerRules
import com.kaan.play.ui.nav.PlayIcons

/** Uyku zamanlayıcısının bir tick sonucu: uygulanacak ses çarpanı ve süre doldu mu. */
data class SleepTick(val volume: Float, val expired: Boolean)

/**
 * Oynatıcı oturumundaki uyku zamanlayıcısı (Compose durumu; kalıcı değil). Kurallar [SleepTimerRules]'tadır.
 * Etkinlik yarım saniyede bir [tick] verir; panel [select] ile seçer, üst çubuk [remainingMs]'ten rozet çizer.
 */
class SleepTimer {
    var state by mutableStateOf(SleepTimerRules.State())
        private set

    /** Rozetin okuduğu kalan süre (ms); kapalıyken null. */
    var remainingMs by mutableStateOf<Long?>(null)
        private set

    /** İçerik türü: "Bölüm sonunda" / "Film sonunda" metni ve canlıda seçeneğin gizlenmesi için. */
    var isSeries by mutableStateOf(false)
    var isLive by mutableStateOf(false)

    /** Seçim değişince (ör. "sonunda" seçildi) etkinliğin yapacakları. */
    var onSelected: ((SleepTimerOption) -> Unit)? = null

    private var lastTickMs = 0L

    val option: SleepTimerOption get() = state.option

    fun select(option: SleepTimerOption, overrideMs: Long? = null) {
        state = SleepTimerRules.start(option, overrideMs)
        remainingMs = state.remainingMs
        lastTickMs = 0L
        onSelected?.invoke(option)
    }

    /** Debug testi: [seconds] sn'lik süreli zamanlayıcı. */
    fun startTestSeconds(seconds: Int) {
        state = SleepTimerRules.startSeconds(seconds)
        remainingMs = state.remainingMs
        lastTickMs = 0L
    }

    /** Sonraki bölüme geçen yeni oynatıcıya kalan süreli zamanlayıcıyı devretmek için. */
    fun restore(from: SleepTimerRules.State) {
        if (from.option == SleepTimerOption.EndOfItem) return
        state = from
        remainingMs = from.remainingMs
        lastTickMs = 0L
    }

    fun clear() {
        state = SleepTimerRules.State()
        remainingMs = null
        lastTickMs = 0L
    }

    fun tick(nowMs: Long, positionMs: Long, durationMs: Long, playing: Boolean): SleepTick {
        val elapsed = if (lastTickMs == 0L) 0L else nowMs - lastTickMs
        lastTickMs = nowMs
        if (!state.active) {
            if (remainingMs != null) remainingMs = null
            return SleepTick(1f, false)
        }
        state = SleepTimerRules.tick(state, elapsed, playing)
        val remaining = SleepTimerRules.remainingMs(state, positionMs, durationMs)
        remainingMs = remaining
        return SleepTick(SleepTimerRules.volumeFactor(remaining), SleepTimerRules.isExpired(state))
    }
}

/** Sonraki bölüme geçişte süreli zamanlayıcının yeni oynatıcı etkinliğine aktarımı (yalnızca bellek; kısa ömürlü). */
object SleepTimerHandoff {
    private var pending: SleepTimerRules.State? = null
    private var stashedAtMs = 0L

    fun stash(state: SleepTimerRules.State, nowMs: Long) {
        pending = state.takeIf { it.active && it.option != SleepTimerOption.EndOfItem }
        stashedAtMs = nowMs
    }

    /** 30 sn içinde alınmazsa geçersizdir (kullanıcı çıkıp sonra yeni bir şey açtıysa taşınmasın). */
    fun take(nowMs: Long): SleepTimerRules.State? {
        val state = pending
        pending = null
        return state?.takeIf { nowMs - stashedAtMs in 0..30_000L }
    }
}

/** Panelde ve rozette kullanılan seçenek adı. */
@Composable
internal fun sleepOptionLabel(option: SleepTimerOption, isSeries: Boolean): String = when (option) {
    SleepTimerOption.Off -> stringResource(R.string.sleep_timer_off)
    SleepTimerOption.EndOfItem -> stringResource(if (isSeries) R.string.sleep_timer_end_of_episode else R.string.sleep_timer_end_of_movie)
    else -> stringResource(R.string.sleep_timer_minutes, option.minutes)
}

/** Üst çubuk rozetinin metni ("28 dk"); zamanlayıcı kapalıysa null. */
@Composable
internal fun sleepTimerBadgeText(timer: SleepTimer): String? {
    if (!timer.state.active) return null
    val minutes = SleepTimerRules.badgeMinutes(timer.remainingMs)
        ?: return stringResource(R.string.sleep_timer_badge_end)
    return stringResource(R.string.sleep_timer_badge_minutes, minutes)
}

/** Üst çubuktaki küçük kalan süre rozeti (kendi hilal ikonumuzla). */
@Composable
internal fun SleepTimerBadge(text: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Icon(
                PlayIcons.Sleep,
                contentDescription = stringResource(R.string.sleep_timer_title),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}
