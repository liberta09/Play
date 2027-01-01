package com.kaan.play.ui.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaan.play.R
import com.kaan.play.data.settings.SettingsRepository
import com.kaan.play.ui.components.PlayCardRow
import com.kaan.play.ui.nav.PlayIcons
import kotlinx.coroutines.launch

/** Ayarlar > Görünüm: "Açılış animasyonu" anahtarı (kumandada satırın kendisi çevirir). */
@Composable
internal fun SplashAnimationRow(settings: SettingsRepository, modifier: Modifier = Modifier) {
    val enabled by settings.splashAnimation.collectAsStateWithLifecycle(SettingsRepository.DEFAULT_SPLASH_ANIMATION)
    val scope = rememberCoroutineScope()
    PlayCardRow(
        title = stringResource(R.string.settings_splash_animation),
        subtitle = stringResource(R.string.settings_splash_animation_desc),
        icon = PlayIcons.PlayCircle,
        iconTint = MaterialTheme.colorScheme.primary,
        modifier = modifier,
        onClick = { scope.launch { settings.setSplashAnimation(!enabled) } },
        trailing = {
            Switch(checked = enabled, onCheckedChange = { scope.launch { settings.setSplashAnimation(it) } })
        },
    )
}
