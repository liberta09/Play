package com.kaan.play.ui.addons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaan.play.AppContainer
import com.kaan.play.R
import com.kaan.play.data.cloudstream.CsRepo
import com.kaan.play.data.cloudstream.InstalledCsPlugin
import com.kaan.play.ui.components.IconButton
import com.kaan.play.ui.components.ScreenHeader
import com.kaan.play.ui.nav.PlayIcons
import com.kaan.play.ui.tv.focusRing

import kotlinx.coroutines.launch

/** CloudStream .cs3 depoları listesi ekranı. */
@Composable
fun CsReposScreen(
    onBack: () -> Unit,
    container: AppContainer,
) {
    val vm = remember { CsReposViewModel(container.csRepos, container.sourceRemover) }
    val repos by vm.repos.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(title = stringResource(R.string.cs_repos_title), onBack = onBack)

        when {
            repos == null -> Unit // yükleniyor
            repos!!.isEmpty() -> {
                Text(
                    text = stringResource(R.string.cs_repos_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            }
            else -> {
                Text(
                    text = stringResource(R.string.plugins_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                )
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(repos!!, key = { it.id }) { repo ->
                        CsRepoRow(
                            repo = repo,
                            removableSubCount = { vm.removableSubRepoCount(it) },
                            onRemove = { cascade -> vm.remove(repo, cascadeSubRepos = cascade) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CsRepoRow(
    repo: CsRepo,
    removableSubCount: suspend (CsRepo) -> Int = { 0 },
    onRemove: (cascadeSubRepos: Boolean) -> Unit,
    /** Güncelleme denetimi; null ise düğme gösterilmez. */
    onCheck: (() -> Unit)? = null,
    checking: Boolean = false,
    checkEnabled: Boolean = true,
) {
    var pendingSubCount by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()

    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = repo.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = pluralStringResource(R.plurals.cs_plugins_count, repo.pluginCount, repo.pluginCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!repo.description.isNullOrBlank()) {
                    Text(
                        text = repo.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (checking) {
                androidx.compose.material3.CircularProgressIndicator(
                    modifier = Modifier.padding(12.dp).size(24.dp),
                    strokeWidth = 2.dp,
                )
            } else if (onCheck != null) {
                IconButton(onClick = onCheck, enabled = checkEnabled, modifier = Modifier.focusRing()) {
                    Icon(
                        PlayIcons.Refresh,
                        contentDescription = stringResource(R.string.repos_check),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(
                onClick = {
                    scope.launch {
                        pendingSubCount = removableSubCount(repo)
                    }
                },
                modifier = Modifier.focusRing(),
            ) {
                Icon(
                    PlayIcons.Trash,
                    contentDescription = stringResource(R.string.repos_remove),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    val subCount = pendingSubCount
    if (subCount != null) {
        AlertDialog(
            onDismissRequest = { pendingSubCount = null },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.cs_repo_remove_title), style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (subCount > 0) {
                            pluralStringResource(R.plurals.cs_repo_remove_with_subs_body, subCount, repo.name, subCount)
                        } else {
                            stringResource(R.string.cs_repo_remove_body, repo.name)
                        },
                    )
                    if (subCount > 0) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            com.kaan.play.ui.components.OutlinedButton(
                                onClick = { pendingSubCount = null; onRemove(true) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.cs_repo_remove_yes), color = MaterialTheme.colorScheme.error)
                            }
                            com.kaan.play.ui.components.OutlinedButton(
                                onClick = { pendingSubCount = null; onRemove(false) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.cs_repo_remove_only_this))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (subCount == 0) {
                    com.kaan.play.ui.components.TextButton(onClick = { pendingSubCount = null; onRemove(false) }) {
                        Text(stringResource(R.string.addons_remove), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            dismissButton = {
                com.kaan.play.ui.components.TextButton(onClick = { pendingSubCount = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

/**
 * CS eklentileri satırı — [InstalledAddonsScreen] içinde CS depo grubu olarak kullanılır.
 * [onToggle]: eklentiyi aç/kapat.
 */
@Composable
fun CsPluginRow(plugin: InstalledCsPlugin, onToggle: (Boolean) -> Unit) {
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = plugin.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!plugin.description.isNullOrBlank()) {
                    Text(
                        text = plugin.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Switch(
                checked = plugin.enabled,
                onCheckedChange = onToggle,
                colors = androidx.compose.material3.SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.focusRing(),
            )
        }
    }
}
