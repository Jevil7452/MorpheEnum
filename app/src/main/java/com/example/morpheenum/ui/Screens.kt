package com.example.morpheenum.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Button
import androidx.compose.material.Card
import androidx.compose.material.Checkbox
import androidx.compose.material.Divider
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedButton
import androidx.compose.material.Surface
import androidx.compose.material.Switch
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.morpheenum.R
import com.example.morpheenum.data.queue.QueueItem
import com.example.morpheenum.data.queue.QueueStatus
import com.example.morpheenum.ui.theme.LocalExpressiveColors

// region Home

@Composable
fun HomeScreen(state: UiState, vm: MainViewModel, modifier: Modifier = Modifier) {
    val busy = state.phase == Phase.SCANNING || state.phase == Phase.FETCHING
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Card(elevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.home_title), style = MaterialTheme.typography.h6)
                Text(stringResource(R.string.home_body), style = MaterialTheme.typography.body2)
            }
        }

        Card(elevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 8.dp)) {
                SwitchRow(
                    text = stringResource(R.string.setting_include_system),
                    checked = state.includeSystem,
                    enabled = !busy,
                    onChange = vm::setIncludeSystem,
                )
                Divider()
                SwitchRow(
                    text = stringResource(R.string.setting_auto_continue),
                    checked = state.autoContinue,
                    onChange = vm::setAutoContinue,
                )
                Divider()
                SwitchRow(
                    text = stringResource(R.string.setting_use_root),
                    checked = state.useRoot,
                    enabled = !busy,
                    onChange = vm::setUseRoot,
                )
                Text(
                    stringResource(R.string.setting_use_root_hint),
                    style = MaterialTheme.typography.caption,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                )
                if (state.historyCount > 0) {
                    Divider()
                    Row(
                        Modifier.padding(start = 16.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            pluralStringResource(R.plurals.history_count, state.historyCount, state.historyCount),
                            style = MaterialTheme.typography.body2,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = vm::clearHistory, enabled = !busy) {
                            Text(stringResource(R.string.action_forget_history))
                        }
                    }
                }
            }
        }

        Button(onClick = vm::scan, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_scan))
        }

        if (busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(
                if (state.phase == Phase.SCANNING) stringResource(R.string.status_scanning)
                else pluralStringResource(R.plurals.status_fetching, state.installedCount, state.installedCount),
                style = MaterialTheme.typography.body2,
            )
        }

        val error = state.error
        if (error is UiError.CatalogFailed) {
            ErrorCard(
                text = stringResource(R.string.error_catalog, error.detail),
                actionLabel = stringResource(R.string.action_retry),
                onAction = vm::scan,
                onDismiss = vm::dismissError,
            )
        }
    }
}

@Composable
private fun SwitchRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.body1)
        Spacer(Modifier.width(16.dp))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun ErrorCard(text: String, actionLabel: String?, onAction: () -> Unit, onDismiss: () -> Unit) {
    val colors = LocalExpressiveColors.current
    Card(
        elevation = 0.dp,
        backgroundColor = colors.errorContainer,
        contentColor = colors.onErrorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 8.dp, bottom = 4.dp)) {
            Text(text, style = MaterialTheme.typography.body2, modifier = Modifier.padding(end = 8.dp))
            Row(Modifier.align(Alignment.End)) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_dismiss), color = colors.onErrorContainer) }
                if (actionLabel != null) {
                    TextButton(onClick = onAction) { Text(actionLabel, color = colors.onErrorContainer) }
                }
            }
        }
    }
}

// endregion

// region Review

@Composable
fun ReviewScreen(state: UiState, vm: MainViewModel, modifier: Modifier = Modifier) {
    val addedCount = state.sources.count { it.alreadyAdded }
    val visible = if (state.showAlreadyAdded) state.sources else state.sources.filterNot { it.alreadyAdded }
    val selectedCount = visible.count { it.source.deepLink in state.selected }
    val appCount = visible.flatMap { it.source.matchedPackages }.distinct().size
    Column(modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                pluralStringResource(R.plurals.review_summary_sources, visible.size, visible.size) +
                    " " + pluralStringResource(R.plurals.review_summary_apps, appCount, appCount),
                style = MaterialTheme.typography.subtitle1,
            )
            if (state.staleCatalog) {
                Text(
                    stringResource(R.string.review_stale),
                    style = MaterialTheme.typography.caption,
                    color = LocalExpressiveColors.current.tertiary,
                )
            }
            val rootProblem = state.rootProblem
            val knownNote = when {
                rootProblem == RootProblem.NO_ROOT -> stringResource(R.string.root_no_root)
                rootProblem == RootProblem.PERMISSION_DENIED -> stringResource(R.string.root_permission_denied)
                rootProblem == RootProblem.NO_DATABASE -> stringResource(R.string.root_no_database)
                rootProblem == RootProblem.FAILED -> stringResource(R.string.root_failed)
                addedCount == 0 -> null
                state.knownSource == KnownSource.MORPHE -> stringResource(R.string.known_from_morphe)
                else -> stringResource(R.string.known_from_history)
            }
            if (knownNote != null) {
                Text(
                    knownNote,
                    style = MaterialTheme.typography.caption,
                    color = if (rootProblem != null) LocalExpressiveColors.current.error
                    else MaterialTheme.colors.onSurface.copy(alpha = 0.7f),
                )
            }
            Row {
                if (visible.isNotEmpty()) {
                    TextButton(onClick = vm::selectAll) { Text(stringResource(R.string.action_select_all)) }
                    TextButton(onClick = vm::selectNone) { Text(stringResource(R.string.action_select_none)) }
                }
                if (addedCount > 0) {
                    TextButton(onClick = { vm.setShowAlreadyAdded(!state.showAlreadyAdded) }) {
                        Text(
                            if (state.showAlreadyAdded) stringResource(R.string.action_hide_added)
                            else pluralStringResource(R.plurals.action_show_added, addedCount, addedCount)
                        )
                    }
                }
            }
        }

        if (visible.isEmpty()) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    stringResource(if (addedCount > 0) R.string.review_all_added else R.string.review_empty),
                    style = MaterialTheme.typography.body1,
                )
                Spacer(Modifier.height(16.dp))
                OutlinedButton(onClick = vm::backToHome) { Text(stringResource(R.string.action_back)) }
            }
            return@Column
        }

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(visible, key = { it.source.deepLink }) { row ->
                SourceCard(row, checked = row.source.deepLink in state.selected, onToggle = { vm.toggle(row.source.deepLink) })
            }
        }

        Surface(elevation = 8.dp) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.trust_warning), style = MaterialTheme.typography.caption)
                Button(
                    onClick = vm::startAdding,
                    enabled = selectedCount > 0,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(pluralStringResource(R.plurals.action_add_sources, selectedCount, selectedCount))
                }
            }
        }
    }
}

@Composable
private fun SourceCard(row: SourceRow, checked: Boolean, onToggle: () -> Unit) {
    val bundle = row.source.bundle
    Card(elevation = 2.dp, modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle)) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.Top) {
            Checkbox(checked = checked, onCheckedChange = { onToggle() })
            Column(Modifier.weight(1f).padding(top = 12.dp, end = 8.dp, bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        bundle.repo,
                        style = MaterialTheme.typography.subtitle1,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(8.dp))
                    HostChip(bundle.source)
                    if (row.alreadyAdded) {
                        Spacer(Modifier.width(4.dp))
                        val colors = LocalExpressiveColors.current
                        Chip(stringResource(R.string.status_added), colors.primaryContainer, colors.onPrimaryContainer)
                    }
                }
                Text(
                    pluralStringResource(R.plurals.source_patches, bundle.patchCount, bundle.patchCount) +
                        " · " + pluralStringResource(R.plurals.source_stars, bundle.stars, bundle.stars),
                    style = MaterialTheme.typography.caption,
                )
                if (row.appLabels.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.source_for_apps, row.appLabels.joinToString(", ")),
                        style = MaterialTheme.typography.body2,
                    )
                }
            }
        }
    }
}

@Composable
private fun HostChip(source: String) {
    val label = when (source) {
        "github" -> stringResource(R.string.host_github)
        "gitlab" -> stringResource(R.string.host_gitlab)
        "codeberg" -> stringResource(R.string.host_codeberg)
        else -> source
    }
    val colors = LocalExpressiveColors.current
    Chip(label, colors.secondaryContainer, colors.onSecondaryContainer)
}

@Composable
private fun Chip(text: String, background: Color, content: Color) {
    Text(
        text,
        style = MaterialTheme.typography.overline,
        color = content,
        modifier = Modifier
            .background(background, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

// endregion

// region Queue

@Composable
fun QueueScreen(state: UiState, vm: MainViewModel, modifier: Modifier = Modifier) {
    val queue = state.queue ?: return
    val total = queue.items.size
    val next = queue.items.getOrNull(queue.nextIndex)

    Column(modifier.fillMaxSize()) {
        Card(elevation = 2.dp, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.queue_progress, queue.handledCount, total),
                    style = MaterialTheme.typography.h6,
                )
                LinearProgressIndicator(
                    progress = if (total == 0) 0f else queue.handledCount.toFloat() / total,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.awaitingReturn) {
                    Text(stringResource(R.string.queue_waiting), style = MaterialTheme.typography.body2)
                    Button(onClick = vm::continueWithoutReturn, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.action_continue))
                    }
                } else if (next != null) {
                    Text(
                        stringResource(R.string.queue_next, next.repo),
                        style = MaterialTheme.typography.subtitle1,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Button(onClick = vm::addNext, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.action_add_next))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = vm::skipNext, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.action_skip))
                        }
                        OutlinedButton(onClick = vm::stopQueue, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.action_stop))
                        }
                    }
                }
                SwitchRowCompact(
                    text = stringResource(R.string.setting_auto_continue),
                    checked = state.autoContinue,
                    onChange = vm::setAutoContinue,
                )
            }
        }

        val error = state.error
        if (error is UiError.LaunchFailed) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                ErrorCard(
                    text = stringResource(R.string.error_launch, error.repo),
                    actionLabel = null,
                    onAction = {},
                    onDismiss = vm::dismissError,
                )
            }
        }

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        ) {
            itemsIndexed(queue.items, key = { _, item -> item.deepLink }) { index, item ->
                QueueRow(item, isNext = index == queue.nextIndex)
                Divider()
            }
        }
    }
}

@Composable
private fun SwitchRowCompact(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.body2)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun QueueRow(item: QueueItem, isNext: Boolean) {
    val colors = LocalExpressiveColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            item.repo,
            style = if (isNext) MaterialTheme.typography.subtitle2 else MaterialTheme.typography.body2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        when (item.status) {
            QueueStatus.PENDING -> Chip(stringResource(R.string.status_pending), colors.surfaceContainerHighest, colors.onSurfaceVariant)
            QueueStatus.OPENED -> Chip(stringResource(R.string.status_opened), colors.primaryContainer, colors.onPrimaryContainer)
            QueueStatus.SKIPPED -> Chip(stringResource(R.string.status_skipped), colors.tertiaryContainer, colors.onTertiaryContainer)
        }
    }
}

// endregion

// region Done

@Composable
fun DoneScreen(state: UiState, vm: MainViewModel, modifier: Modifier = Modifier) {
    val items = state.queue?.items.orEmpty()
    val opened = items.count { it.status == QueueStatus.OPENED }
    val skipped = items.count { it.status == QueueStatus.SKIPPED }
    Column(
        modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        Card(elevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.done_title), style = MaterialTheme.typography.h6)
                Text(stringResource(R.string.done_summary, opened, skipped), style = MaterialTheme.typography.body1)
                Text(stringResource(R.string.done_note), style = MaterialTheme.typography.body2)
                Spacer(Modifier.height(4.dp))
                Button(onClick = vm::finish, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.action_done))
                }
            }
        }
    }
}

// endregion
