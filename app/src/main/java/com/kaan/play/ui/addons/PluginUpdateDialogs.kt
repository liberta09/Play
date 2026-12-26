package com.kaan.play.ui.addons

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kaan.play.R
import com.kaan.play.data.plugin.PendingRepoUpdate
import com.kaan.play.data.plugin.PluginUpdateRules
import com.kaan.play.data.plugin.RepoKind
import com.kaan.play.ui.components.TextButton
import com.kaan.play.ui.tv.focusRing

/** Başlık çubuğundaki "Tümünü denetle"; denetlerken "Denetleniyor 2/5…" yazar. */
@Composable
internal fun CheckAllButton(progress: Pair<Int, Int>?, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled) {
        Text(
            text = progress?.let { (done, total) -> stringResource(R.string.repos_checking_progress, done + 1, total) }
                ?: stringResource(R.string.repos_check_all),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * "Güncelleme var" penceresi (Nuvio ve CloudStream ortak): depo başına güncellenecek / yeni / kaldırılacak eklentiler,
 * "Güncelle / Vazgeç". Depo blokları kumandayla odaklanır (uzun liste odakla kayar).
 */
@Composable
internal fun PluginUpdateDialog(found: List<PendingRepoUpdate>, onUpdate: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(R.string.repos_update_title), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.repos_update_found), style = MaterialTheme.typography.bodyMedium)
                found.forEach { RepoUpdateBlock(it) }
            }
        },
        confirmButton = { TextButton(onClick = onUpdate) { Text(stringResource(R.string.repos_update)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.repos_update_dismiss)) } },
    )
}

@Composable
private fun RepoUpdateBlock(update: PendingRepoUpdate) {
    Column(
        modifier = Modifier.fillMaxWidth().focusRing().focusable().padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val kind = stringResource(
            if (update.kind == RepoKind.CloudStream) R.string.repos_section_cloudstream else R.string.repos_section_nuvio,
        )
        Text(
            stringResource(R.string.repos_update_repo_title, update.repoName, kind),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        if (update.changed.isNotEmpty()) NameLine(R.string.repos_update_changed, update.changed)
        if (update.added.isNotEmpty()) NameLine(R.string.repos_update_added, update.added)
        if (update.removed.isNotEmpty()) NameLine(R.string.repos_update_removed, update.removed)
    }
}

@Composable
private fun NameLine(label: Int, names: List<String>) {
    val capped = PluginUpdateRules.capNames(names)
    val joined = capped.shown.joinToString(", ")
    val text = if (capped.more > 0) {
        pluralStringResource(R.plurals.repos_update_more_names, capped.more, joined, capped.more)
    } else {
        joined
    }
    Text(
        text = stringResource(label, text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** CloudStream kodu değiştikten sonra: "Şimdi yeniden başlat / Sonra". */
@Composable
internal fun PluginRestartDialog(onRestart: () -> Unit, onLater: () -> Unit) {
    AlertDialog(
        onDismissRequest = onLater,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        text = { Text(stringResource(R.string.plugins_restart_message), style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton(onClick = onRestart) { Text(stringResource(R.string.plugins_restart_now)) } },
        dismissButton = { TextButton(onClick = onLater) { Text(stringResource(R.string.plugins_restart_later)) } },
    )
}
