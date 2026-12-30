package com.kaan.play.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kaan.play.R
import com.kaan.play.data.sync.SourceTransferItem
import com.kaan.play.ui.components.Button
import com.kaan.play.ui.components.TextButton

/*
 * Wi-Fi senkronizasyonu kartı, Bulut Hesabı paneli ve otomatik eşitlemenin penceresi ([PendingSourcesHost]) bu tek onay
 * bileşenini paylaşır: karşı cihazda/bulutta olup bu cihazda olmayan kaynaklar kendiliğinden kurulmaz.
 */

/** "Şunlar eklensin mi?": adres görünür; her kaynak için Ekle / Şimdi değil / Sil. Sil önce onay sorar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PendingSourcesList(
    pending: List<SourceTransferItem>,
    installing: Boolean,
    onAdd: (List<SourceTransferItem>) -> Unit,
    onNotNow: (SourceTransferItem) -> Unit,
    onDelete: (SourceTransferItem) -> Unit,
    showTitle: Boolean = true,
) {
    var toDelete by remember { mutableStateOf<SourceTransferItem?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (showTitle) {
            Text(stringResource(R.string.wifi_sync_add_title), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
        }
        if (installing) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.wifi_sync_installing), style = MaterialTheme.typography.bodyMedium)
        } else if (pending.size > 1) {
            Button(onClick = { onAdd(pending) }) { Text(stringResource(R.string.wifi_sync_add_all), maxLines = 1, softWrap = false) }
        }
        pending.forEach { item ->
            Column(Modifier.fillMaxWidth()) {
                if (item.name.isNotBlank()) {
                    Text(item.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    item.sourceUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { onAdd(listOf(item)) }, enabled = !installing) {
                        Text(stringResource(R.string.pending_sources_add), maxLines = 1, softWrap = false)
                    }
                    TextButton(onClick = { onNotNow(item) }, enabled = !installing) {
                        Text(stringResource(R.string.wifi_sync_add_skip), maxLines = 1, softWrap = false)
                    }
                    TextButton(onClick = { toDelete = item }, enabled = !installing) {
                        Text(stringResource(R.string.pending_sources_delete), color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }

    toDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(stringResource(R.string.pending_sources_delete_title)) },
            text = { Text(stringResource(R.string.pending_sources_delete_message, item.name.ifBlank { item.sourceUrl })) },
            confirmButton = {
                TextButton(onClick = { toDelete = null; onDelete(item) }) {
                    Text(stringResource(R.string.pending_sources_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}
