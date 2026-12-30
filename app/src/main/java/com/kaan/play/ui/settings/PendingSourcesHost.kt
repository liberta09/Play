package com.kaan.play.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaan.play.R
import com.kaan.play.ui.components.TextButton
import com.kaan.play.ui.player.PlayerActivity
import com.kaan.play.ui.rememberContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SETTLE_SECONDS = 3

/**
 * Otomatik eşitlemenin "Şunlar eklensin mi?" penceresi. Oynatıcı açıkken (PiP dahil) açılmaz. Geri ya da "Hiçbiri şimdi
 * değil" kalanların hepsine "Şimdi değil" demektir; aynı kaynak bu cihazda bir daha kendiliğinden sorulmaz.
 */
@Composable
fun PendingSourcesHost() {
    val container = rememberContainer()
    val context = LocalContext.current
    val sync = container.cloudSync
    val pending by sync.promptSources.collectAsStateWithLifecycle()
    val installing by sync.installingSources.collectAsStateWithLifecycle()
    var allowed by remember { mutableStateOf(false) }

    LaunchedEffect(pending.isEmpty()) {
        var closedChecks = 0
        while (pending.isNotEmpty()) {
            closedChecks = if (PlayerActivity.isOpen()) 0 else closedChecks + 1
            // Oynatıcıdan art arda Geri ile çıkan kullanıcı pencereyi görmeden kapatmasın: kısa bir süre beklenir.
            allowed = closedChecks > SETTLE_SECONDS
            delay(1_000)
        }
        allowed = false
    }
    if (pending.isEmpty() || !allowed) return

    val snoozeAll: () -> Unit = {
        if (!installing) container.appScope.launch { sync.snoozeSources(pending) }
    }
    AlertDialog(
        onDismissRequest = snoozeAll,
        title = { Text(stringResource(R.string.wifi_sync_add_title)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(4.dp)) {
                PendingSourcesList(
                    pending = pending,
                    installing = installing,
                    showTitle = false,
                    onAdd = { items ->
                        container.appScope.launch {
                            val failed = sync.addSources(items)
                            if (failed > 0) {
                                launch(kotlinx.coroutines.Dispatchers.Main) {
                                    val text = context.resources.getQuantityString(R.plurals.wifi_sync_install_failed, failed, failed)
                                    Toast.makeText(context.applicationContext, text, Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    },
                    onNotNow = { item -> container.appScope.launch { sync.snoozeSources(listOf(item)) } },
                    onDelete = { item -> container.appScope.launch { sync.deleteSource(item) } },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = snoozeAll, enabled = !installing) { Text(stringResource(R.string.pending_sources_none_now)) }
        },
    )
}
