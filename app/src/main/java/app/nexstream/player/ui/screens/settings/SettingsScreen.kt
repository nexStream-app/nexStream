package app.nexstream.player.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.core.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.window.Dialog
import app.nexstream.player.ui.components.TvKeyboard
import app.nexstream.player.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.nexstream.player.data.local.entity.PlaylistEntity
import app.nexstream.player.data.repository.PlaylistRepository
import app.nexstream.player.license.TrialManager
import app.nexstream.player.ui.theme.LocalNexStreamTheme
import app.nexstream.player.ui.theme.UiStyle
import app.nexstream.player.ui.theme.getDeduplicateContentFlow
import app.nexstream.player.ui.theme.saveDeduplicateContent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject

data class XtreamAccountSummary(val expiry: String, val activeConnections: Int, val maxConnections: Int)

@Composable
fun SettingsScreen(
    onNavigateToAddPlaylist: () -> Unit,
    firstItemFocusRequester: FocusRequester? = null,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val playlists by viewModel.playlists.collectAsState()
    val playlistStatus by viewModel.playlistStatus.collectAsState()
    val isRefreshingTV by viewModel.isRefreshingTV.collectAsState()
    val isRefreshingMovies by viewModel.isRefreshingMovies.collectAsState()
    val isRefreshingSeries by viewModel.isRefreshingSeries.collectAsState()
    val isRefreshingAll by viewModel.isRefreshingAll.collectAsState()
    val isAnyRefreshing = isRefreshingTV || isRefreshingMovies || isRefreshingSeries || isRefreshingAll
    val xtreamAccountSummary by viewModel.xtreamAccountSummary.collectAsState()
    val nsTheme = LocalNexStreamTheme.current
    val sTheme = nsTheme.sidebar
    val headerHeight = (56 * nsTheme.typography.scale.coerceIn(0.85f, 1.5f)).dp
    val uiStyle = rememberUiStyle()

    val deduplicateContent by context.getDeduplicateContentFlow().collectAsState(initial = false)

    var showDeleteDialog by remember { mutableStateOf(false) }
    var playlistToDelete by remember { mutableStateOf<PlaylistEntity?>(null) }
    var playlistToEdit by remember { mutableStateOf<PlaylistEntity?>(null) }
    val isTv = remember { context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK) }

    val addButtonFocus = remember { FocusRequester() }
    val firstCardFocus = remember { FocusRequester() }

    Column(modifier = Modifier.fillMaxSize()) {
        if (uiStyle == UiStyle.CLASSIC) {
            Box(
                modifier = Modifier.fillMaxWidth().height(headerHeight).padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(stringResource(R.string.playlists_title), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, color = sTheme.categoryText)
            }
            HorizontalDivider(color = sTheme.divider)
        }

        if (playlists.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Icon(Icons.Default.PlaylistPlay, null,
                        modifier = Modifier.size(64.dp),
                        tint = sTheme.categoryText.copy(alpha = 0.3f))
                    Text(stringResource(R.string.playlists_empty),
                        style = MaterialTheme.typography.titleSmall,
                        color = sTheme.categoryText.copy(alpha = 0.6f))
                    Button(
                        onClick = onNavigateToAddPlaylist,
                        modifier = Modifier.focusRequester(addButtonFocus)
                    ) {
                        Icon(Icons.Default.Add, null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.playlists_add))
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (playlists.size > 1) {
                    item(key = "dedup_toggle") {
                        DeduplicateToggleRow(
                            enabled = deduplicateContent,
                            onToggle = { viewModel.setDeduplicateContent(context, it) }
                        )
                    }
                }
                itemsIndexed(playlists, key = { _, p -> p.id }) { index, playlist ->
                    PlaylistCard(
                        playlist = playlist,
                        playlistCount = playlists.size,
                        firstButtonFocus = if (index == 0) firstItemFocusRequester ?: firstCardFocus else null,
                        isRefreshingTV = isRefreshingTV,
                        isRefreshingMovies = isRefreshingMovies,
                        isRefreshingSeries = isRefreshingSeries,
                        isRefreshingAll = isRefreshingAll,
                        isAnyRefreshing = isAnyRefreshing,
                        connectivityStatus = playlistStatus[playlist.id],
                        accountSummary = xtreamAccountSummary[playlist.id],
                        onToggleEnabled = { viewModel.setPlaylistEnabled(playlist, !playlist.enabled) },
                        onRefreshAll = { viewModel.refreshAll(playlist) },
                        onRefreshTV = { viewModel.refreshTVAndEPG(playlist) },
                        onRefreshMovies = { viewModel.refreshMovies(playlist) },
                        onRefreshSeries = { viewModel.refreshSeries(playlist) },
                        onDelete = { playlistToDelete = playlist; showDeleteDialog = true },
                        onEdit = { playlistToEdit = playlist },
                        onMoveUp = if (index > 0) { { viewModel.movePriority(playlists, index, index - 1) } } else null,
                        onMoveDown = if (index < playlists.lastIndex) { { viewModel.movePriority(playlists, index, index + 1) } } else null,
                    )
                }
                item {
                    Spacer(Modifier.height(4.dp))
                    var addPlaylistFocused by remember { mutableStateOf(false) }
                    OutlinedButton(
                        onClick = onNavigateToAddPlaylist,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { addPlaylistFocused = it.isFocused }
                            .onKeyEvent { e ->
                                if (e.type == KeyEventType.KeyDown &&
                                    (e.key == Key.Enter || e.key == Key.DirectionCenter || e.key == Key.NumPadEnter)
                                ) { onNavigateToAddPlaylist(); true } else false
                            },
                        border = androidx.compose.foundation.BorderStroke(
                            width = if (addPlaylistFocused) 2.dp else 1.dp,
                            color = if (addPlaylistFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (addPlaylistFocused) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                            contentColor   = if (addPlaylistFocused) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.playlists_add_another))
                    }
                }
            }
        }
    }

    if (playlistToEdit != null) {
        EditPlaylistDialog(
            playlist = playlistToEdit!!,
            isTv = isTv,
            onDismiss = { playlistToEdit = null },
            onSave = { updated -> viewModel.updatePlaylist(updated); playlistToEdit = null }
        )
    }

    if (showDeleteDialog && playlistToDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.playlists_delete_title)) },
            text = { Text(stringResource(R.string.playlists_delete_message, playlistToDelete!!.name)) },
            confirmButton = {
                Button(
                    onClick = { viewModel.deletePlaylist(playlistToDelete!!); showDeleteDialog = false; playlistToDelete = null },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = {
                OutlinedButton(onClick = { showDeleteDialog = false; playlistToDelete = null }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
}

// ── Playlist card ─────────────────────────────────────────────────────────────

@Composable
private fun DeduplicateToggleRow(enabled: Boolean, onToggle: (Boolean) -> Unit) {
    val sTheme = LocalNexStreamTheme.current.sidebar
    var isFocused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .then(if (isFocused) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)) else Modifier)
            .clickable { onToggle(!enabled) }
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.playlists_deduplicate_label), style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold, color = sTheme.categoryText)
            Text(stringResource(R.string.playlists_deduplicate_description),
                style = MaterialTheme.typography.bodySmall,
                color = sTheme.categoryText.copy(alpha = 0.6f))
        }
        Switch(checked = enabled, onCheckedChange = null)
    }
}

@Composable
private fun PlaylistCard(
    playlist: PlaylistEntity,
    playlistCount: Int = 1,
    firstButtonFocus: FocusRequester? = null,
    isRefreshingTV: Boolean,
    isRefreshingMovies: Boolean,
    isRefreshingSeries: Boolean,
    isRefreshingAll: Boolean,
    isAnyRefreshing: Boolean,
    connectivityStatus: Boolean? = null,
    accountSummary: XtreamAccountSummary? = null,
    onToggleEnabled: () -> Unit,
    onEdit: () -> Unit,
    onRefreshAll: () -> Unit,
    onRefreshTV: () -> Unit,
    onRefreshMovies: () -> Unit,
    onRefreshSeries: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    val sTheme = LocalNexStreamTheme.current.sidebar
    val uiStyle = rememberUiStyle()

    val disabledAlpha = if (playlist.enabled) 1f else 0.45f
    val cardModifier = if (uiStyle == UiStyle.MODERN || uiStyle == UiStyle.GLASS)
        Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (playlist.enabled) 0.3f else 0.1f),
                RoundedCornerShape(12.dp)
            )
            .padding(4.dp)
            .graphicsLayer { alpha = disabledAlpha }
    else
        Modifier.fillMaxWidth().graphicsLayer { alpha = disabledAlpha }

    Column(modifier = cardModifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ConnectivityDot(status = connectivityStatus)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(playlist.name, style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold, color = sTheme.categoryText, maxLines = 1)
                val meta = buildList {
                    add(playlist.type)
                    if (!playlist.xtreamUsername.isNullOrEmpty()) add(playlist.xtreamUsername!!)
                }.joinToString(" · ")
                Text(meta, style = MaterialTheme.typography.bodySmall,
                    color = sTheme.categoryText.copy(alpha = 0.55f), maxLines = 1)
                if (playlist.type == "XTREAM" && accountSummary != null) {
                    Text(
                        text = "${accountSummary.activeConnections}/${accountSummary.maxConnections} connections · Expires ${accountSummary.expiry}",
                        style = MaterialTheme.typography.bodySmall,
                        color = sTheme.categoryText.copy(alpha = 0.55f),
                        maxLines = 1,
                    )
                }
            }
            if (playlistCount > 1) {
                SettingsFocusableIconButton(
                    onClick = { onMoveUp?.invoke() }, icon = Icons.Default.KeyboardArrowUp,
                    tint = if (onMoveUp != null) sTheme.categoryText else sTheme.categoryText.copy(alpha = 0.2f),
                    contentDescription = stringResource(R.string.playlists_priority_higher)
                )
                SettingsFocusableIconButton(
                    onClick = { onMoveDown?.invoke() }, icon = Icons.Default.KeyboardArrowDown,
                    tint = if (onMoveDown != null) sTheme.categoryText else sTheme.categoryText.copy(alpha = 0.2f),
                    contentDescription = stringResource(R.string.playlists_priority_lower)
                )
            }
            SettingsFocusableIconButton(
                onClick = onToggleEnabled,
                icon = if (playlist.enabled) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                tint = if (playlist.enabled) sTheme.categoryText else sTheme.categoryText.copy(alpha = 0.5f),
                contentDescription = if (playlist.enabled) "Disable playlist" else "Enable playlist"
            )
            SettingsFocusableIconButton(
                onClick = onEdit, icon = Icons.Default.Edit,
                tint = sTheme.categoryText, contentDescription = "Edit playlist"
            )
            SettingsFocusableIconButton(
                onClick = onDelete, icon = Icons.Default.Delete,
                tint = MaterialTheme.colorScheme.error, contentDescription = stringResource(R.string.playlists_delete_playlist)
            )
        }
        Column(
            modifier = Modifier.padding(horizontal = 4.dp).padding(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                stringResource(R.string.playlists_refresh_label),
                style = MaterialTheme.typography.labelSmall,
                color = sTheme.categoryText.copy(alpha = 0.55f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                when (playlist.type) {
                    "JELLYFIN" -> {
                        SettingsFocusableButton(
                            label = stringResource(R.string.playlists_btn_movies), icon = Icons.Default.Movie,
                            isLoading = isRefreshingMovies, enabled = !isAnyRefreshing,
                            focusRequester = firstButtonFocus, onClick = onRefreshMovies
                        )
                        SettingsFocusableButton(
                            label = stringResource(R.string.playlists_btn_series), icon = Icons.Default.VideoLibrary,
                            isLoading = isRefreshingSeries, enabled = !isAnyRefreshing,
                            onClick = onRefreshSeries
                        )
                        SettingsFocusableButton(
                            label = stringResource(R.string.playlists_btn_music), icon = Icons.Default.MusicNote,
                            isLoading = false, enabled = !isAnyRefreshing,
                            onClick = {}
                        )
                    }
                    "PLEX" -> {
                        SettingsFocusableButton(
                            label = stringResource(R.string.playlists_btn_movies), icon = Icons.Default.Movie,
                            isLoading = isRefreshingMovies, enabled = !isAnyRefreshing,
                            focusRequester = firstButtonFocus, onClick = onRefreshMovies
                        )
                        SettingsFocusableButton(
                            label = stringResource(R.string.playlists_btn_series), icon = Icons.Default.VideoLibrary,
                            isLoading = isRefreshingSeries, enabled = !isAnyRefreshing,
                            onClick = onRefreshSeries
                        )
                        SettingsFocusableButton(
                            label = stringResource(R.string.playlists_btn_music), icon = Icons.Default.MusicNote,
                            isLoading = false, enabled = !isAnyRefreshing,
                            onClick = {}
                        )
                    }
                    "M3U" -> {
                        SettingsFocusableButton(
                            label = stringResource(R.string.playlists_btn_tv), icon = Icons.Default.Tv,
                            isLoading = isRefreshingTV, enabled = !isAnyRefreshing,
                            focusRequester = firstButtonFocus, onClick = onRefreshTV
                        )
                    }
                    else -> { // XTREAM
                        SettingsFocusableButton(
                            label = stringResource(R.string.playlists_btn_all), icon = Icons.Default.Refresh,
                            isLoading = isRefreshingAll, enabled = !isAnyRefreshing,
                            focusRequester = firstButtonFocus, onClick = onRefreshAll
                        )
                        SettingsFocusableButton(
                            label = stringResource(R.string.playlists_btn_tv), icon = Icons.Default.Tv,
                            isLoading = isRefreshingTV, enabled = !isAnyRefreshing,
                            onClick = onRefreshTV
                        )
                        SettingsFocusableButton(
                            label = stringResource(R.string.playlists_btn_movies), icon = Icons.Default.Movie,
                            isLoading = isRefreshingMovies, enabled = !isAnyRefreshing,
                            onClick = onRefreshMovies
                        )
                        SettingsFocusableButton(
                            label = stringResource(R.string.playlists_btn_series), icon = Icons.Default.VideoLibrary,
                            isLoading = isRefreshingSeries, enabled = !isAnyRefreshing,
                            onClick = onRefreshSeries
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = LocalNexStreamTheme.current.sidebar.divider.copy(alpha = 0.4f))
    }
}

// ── Edit playlist dialog ──────────────────────────────────────────────────────

@Composable
private fun EditPlaylistDialog(
    playlist: PlaylistEntity,
    isTv: Boolean,
    onDismiss: () -> Unit,
    onSave: (PlaylistEntity) -> Unit
) {
    var name     by remember { mutableStateOf(playlist.name) }
    var url      by remember { mutableStateOf(playlist.url) }
    var host     by remember { mutableStateOf(playlist.xtreamHost ?: "") }
    var username by remember { mutableStateOf(playlist.xtreamUsername ?: "") }
    var password by remember { mutableStateOf(playlist.xtreamPassword ?: "") }

    var keyboardTarget by remember { mutableStateOf<String?>(null) }
    var keyboardValue  by remember { mutableStateOf("") }
    var showKeyboard   by remember { mutableStateOf(false) }

    fun openKeyboard(target: String, current: String) {
        keyboardTarget = target; keyboardValue = current; showKeyboard = true
    }
    fun commitKeyboard() {
        when (keyboardTarget) {
            "name"     -> name     = keyboardValue
            "url"      -> url      = keyboardValue
            "host"     -> host     = keyboardValue
            "username" -> username = keyboardValue
            "password" -> password = keyboardValue
        }
        showKeyboard = false
    }
    fun buildUpdated() = when (playlist.type) {
        "M3U"      -> playlist.copy(name = name.trim(), url = url.trim())
        "XTREAM"   -> playlist.copy(xtreamHost = host.trim(), xtreamUsername = username.trim(), xtreamPassword = password.trim())
        "JELLYFIN" -> playlist.copy(name = name.trim(), xtreamHost = host.trim(), xtreamUsername = username.trim(), xtreamPassword = password.trim())
        else       -> playlist.copy(name = name.trim())
    }

    Dialog(onDismissRequest = { if (showKeyboard) commitKeyboard() else onDismiss() }) {
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 8.dp) {
            if (isTv && showKeyboard) {
                // Keyboard mode — replaces the form inside the same dialog window
                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            keyboardTarget?.replaceFirstChar { it.uppercase() } ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = keyboardValue.ifEmpty { "…" },
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = FontFamily.Monospace,
                            color = if (keyboardValue.isEmpty()) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                                    else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f).padding(start = 12.dp),
                            maxLines = 1
                        )
                    }
                    TvKeyboard(
                        value = keyboardValue,
                        onValueChange = { keyboardValue = it },
                        onDone = { commitKeyboard() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                // Form mode
                Column(
                    modifier = Modifier.padding(24.dp).widthIn(max = 520.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Edit Playlist", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    when (playlist.type) {
                        "M3U" -> {
                            EditField(isTv, "Name", name, onValueChange = { name = it }, onFocusSelect = { openKeyboard("name", name) })
                            EditField(isTv, "M3U URL", url, onValueChange = { url = it }, onFocusSelect = { openKeyboard("url", url) })
                        }
                        "XTREAM" -> {
                            EditField(isTv, "Server URL", host, onValueChange = { host = it }, onFocusSelect = { openKeyboard("host", host) })
                            EditField(isTv, "Username", username, onValueChange = { username = it }, onFocusSelect = { openKeyboard("username", username) })
                            EditField(isTv, "Password", password, isPassword = true, onValueChange = { password = it }, onFocusSelect = { openKeyboard("password", password) })
                        }
                        "JELLYFIN" -> {
                            EditField(isTv, "Name", name, onValueChange = { name = it }, onFocusSelect = { openKeyboard("name", name) })
                            EditField(isTv, "Server URL", host, onValueChange = { host = it }, onFocusSelect = { openKeyboard("host", host) })
                            EditField(isTv, "Username", username, onValueChange = { username = it }, onFocusSelect = { openKeyboard("username", username) })
                            EditField(isTv, "Password", password, isPassword = true, onValueChange = { password = it }, onFocusSelect = { openKeyboard("password", password) })
                        }
                        else -> {
                            EditField(isTv, "Name", name, onValueChange = { name = it }, onFocusSelect = { openKeyboard("name", name) })
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        var cancelFocused by remember { mutableStateOf(false) }
                        var saveFocused   by remember { mutableStateOf(false) }
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f).onFocusChanged { cancelFocused = it.isFocused }
                                .onKeyEvent { e -> if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.DirectionCenter || e.key == Key.NumPadEnter)) { onDismiss(); true } else false },
                            border = BorderStroke(if (cancelFocused) 2.dp else 1.dp, if (cancelFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                        ) { Text("Cancel") }
                        Button(
                            onClick = { onSave(buildUpdated()) },
                            modifier = Modifier.weight(1f).onFocusChanged { saveFocused = it.isFocused }
                                .onKeyEvent { e -> if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.DirectionCenter || e.key == Key.NumPadEnter)) { onSave(buildUpdated()); true } else false }
                        ) { Text("Save") }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditField(
    isTv: Boolean,
    label: String,
    value: String,
    isPassword: Boolean = false,
    onValueChange: (String) -> Unit,
    onFocusSelect: () -> Unit
) {
    if (isTv) {
        var isFocused by remember { mutableStateOf(false) }
        Surface(
            modifier = Modifier.fillMaxWidth()
                .onFocusChanged { isFocused = it.isFocused }
                .onKeyEvent { e ->
                    if (e.type == KeyEventType.KeyDown &&
                        (e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.DirectionCenter)
                    ) { onFocusSelect(); true } else false
                },
            onClick = onFocusSelect,
            shape = RoundedCornerShape(6.dp),
            color = if (isFocused) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f) else MaterialTheme.colorScheme.surfaceVariant,
            border = if (isFocused) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
            tonalElevation = if (isFocused) 4.dp else 1.dp
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(label, style = MaterialTheme.typography.labelSmall,
                    color = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Spacer(Modifier.height(2.dp))
                val display = if (isPassword && value.isNotEmpty()) "•".repeat(value.length) else value
                Text(display.ifEmpty { "Tap to edit" },
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    color = if (value.isEmpty()) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                            else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1)
            }
        }
    } else {
        OutlinedTextField(
            value = value, onValueChange = onValueChange,
            label = { Text(label) },
            singleLine = true,
            visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
        )
    }
}

// ── Connectivity dot ──────────────────────────────────────────────────────────

@Composable
private fun ConnectivityDot(status: Boolean?) {
    val infiniteTransition = rememberInfiniteTransition(label = "connectivity")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dotPulse"
    )
    val dotColor = when (status) {
        true  -> Color(0xFF22C55E)
        false -> Color(0xFFEF4444)
        null  -> MaterialTheme.colorScheme.primary
    }
    Box(
        modifier = Modifier
            .size(8.dp)
            .background(
                dotColor.copy(alpha = if (status == null) pulseAlpha else 1f),
                CircleShape
            )
    )
}

// ── Focusable button helpers ──────────────────────────────────────────────────

@Composable
private fun SettingsFocusableButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val primary = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outline
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .height(40.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { isFocused = it.isFocused }
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown &&
                    (e.key == Key.Enter || e.key == Key.DirectionCenter || e.key == Key.NumPadEnter)) {
                    onClick(); true
                } else false
            },
        border = BorderStroke(if (isFocused) 2.dp else 1.dp, if (isFocused) primary else outline.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
    ) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
        } else {
            Icon(icon, null, modifier = Modifier.size(14.dp))
        }
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun SettingsFocusableIconButton(
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    contentDescription: String? = null,
    focusRequester: FocusRequester? = null
) {
    var isFocused by remember { mutableStateOf(false) }
    val primary = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .size(40.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { isFocused = it.isFocused }
            .then(if (isFocused) Modifier.border(2.dp, primary, RoundedCornerShape(8.dp)) else Modifier)
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown &&
                    (e.key == Key.Enter || e.key == Key.DirectionCenter || e.key == Key.NumPadEnter)) {
                    onClick(); true
                } else false
            }
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, tint = if (isFocused) primary else tint, modifier = Modifier.size(20.dp))
    }
}

// ── ViewModel ─────────────────────────────────────────────────────────────────

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: PlaylistRepository,
    val trialManager: TrialManager
) : ViewModel() {
    val playlists = repository.getAllPlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _playlistStatus = MutableStateFlow<Map<String, Boolean?>>(emptyMap())
    val playlistStatus: StateFlow<Map<String, Boolean?>> = _playlistStatus.asStateFlow()

    private val _xtreamAccountSummary = MutableStateFlow<Map<String, XtreamAccountSummary?>>(emptyMap())
    val xtreamAccountSummary: StateFlow<Map<String, XtreamAccountSummary?>> = _xtreamAccountSummary.asStateFlow()

    private val connectivityClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .build()

    init {
        viewModelScope.launch {
            val loaded = playlists.first { it.isNotEmpty() }
            checkPlaylistConnectivity(loaded)
            fetchXtreamAccountSummaries(loaded)
        }
    }

    private fun fetchXtreamAccountSummaries(playlists: List<PlaylistEntity>) {
        viewModelScope.launch {
            playlists.filter { it.type == "XTREAM" }.forEach { playlist ->
                launch(Dispatchers.IO) {
                    val host     = playlist.xtreamHost     ?: return@launch
                    val username = playlist.xtreamUsername ?: return@launch
                    val password = playlist.xtreamPassword ?: return@launch
                    val info = try { repository.getXtreamAccountInfo(host, username, password) } catch (_: Exception) { return@launch }
                    if (info == null) return@launch
                    val expiry = info.userInfo?.expDate?.let { ts ->
                        ts.toLongOrNull()?.let { epoch ->
                            SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(epoch * 1000L))
                        } ?: ts
                    } ?: "No expiry"
                    val summary = XtreamAccountSummary(
                        expiry            = expiry,
                        activeConnections = info.userInfo?.activeCons?.toIntOrNull() ?: 0,
                        maxConnections    = info.userInfo?.maxConnections?.toIntOrNull() ?: 0,
                    )
                    _xtreamAccountSummary.update { it + (playlist.id to summary) }
                }
            }
        }
    }

    fun checkPlaylistConnectivity(playlists: List<PlaylistEntity>) {
        viewModelScope.launch {
            playlists.forEach { playlist ->
                launch(Dispatchers.IO) {
                    val urlStr = when (playlist.type) {
                        "XTREAM" -> playlist.xtreamHost
                        else -> playlist.url.takeIf { it.isNotBlank() }
                    }
                    val reachable = if (urlStr.isNullOrBlank()) false else try {
                        val request = Request.Builder().url(urlStr).head().build()
                        val response = connectivityClient.newCall(request).execute()
                        val code = response.code
                        response.close()
                        code in 100..499
                    } catch (e: Exception) { false }
                    _playlistStatus.update { it + (playlist.id to reachable) }
                }
            }
        }
    }

    private val _isRefreshingTV = MutableStateFlow(false)
    val isRefreshingTV: StateFlow<Boolean> = _isRefreshingTV.asStateFlow()
    private val _isRefreshingMovies = MutableStateFlow(false)
    val isRefreshingMovies: StateFlow<Boolean> = _isRefreshingMovies.asStateFlow()
    private val _isRefreshingSeries = MutableStateFlow(false)
    val isRefreshingSeries: StateFlow<Boolean> = _isRefreshingSeries.asStateFlow()
    private val _isRefreshingAll = MutableStateFlow(false)
    val isRefreshingAll: StateFlow<Boolean> = _isRefreshingAll.asStateFlow()

    fun refreshAll(playlist: PlaylistEntity) {
        viewModelScope.launch {
            _isRefreshingAll.value = true
            try {
                _isRefreshingTV.value = true; repository.setLoadingEPG(true)
                try {
                    if (playlist.type == "XTREAM" && !playlist.xtreamHost.isNullOrEmpty()
                        && !playlist.xtreamUsername.isNullOrEmpty() && !playlist.xtreamPassword.isNullOrEmpty())
                        repository.refreshChannelsAndEPG(playlist.id, playlist.xtreamHost!!, playlist.xtreamUsername!!, playlist.xtreamPassword!!)
                } catch (e: Exception) { android.util.Log.e("SettingsViewModel", "All: TV/EPG failed", e) }
                finally { _isRefreshingTV.value = false; repository.setLoadingEPG(false) }

                _isRefreshingMovies.value = true; repository.setLoadingVOD(true)
                try {
                    if (playlist.type == "XTREAM" && !playlist.xtreamHost.isNullOrEmpty()
                        && !playlist.xtreamUsername.isNullOrEmpty() && !playlist.xtreamPassword.isNullOrEmpty())
                        repository.fetchAndStoreMovies(playlist.id, playlist.xtreamHost!!, playlist.xtreamUsername!!, playlist.xtreamPassword!!)
                } catch (e: Exception) { android.util.Log.e("SettingsViewModel", "All: Movies failed", e) }
                finally { _isRefreshingMovies.value = false; repository.setLoadingVOD(false) }
                launch { runCatching { repository.fetchCertificationsForMovies(playlist.id) } }

                _isRefreshingSeries.value = true; repository.setLoadingSeries(true)
                try {
                    if (playlist.type == "XTREAM" && !playlist.xtreamHost.isNullOrEmpty()
                        && !playlist.xtreamUsername.isNullOrEmpty() && !playlist.xtreamPassword.isNullOrEmpty())
                        repository.fetchAndStoreSeries(playlist.id, playlist.xtreamHost!!, playlist.xtreamUsername!!, playlist.xtreamPassword!!)
                } catch (e: Exception) { android.util.Log.e("SettingsViewModel", "All: Series failed", e) }
                finally { _isRefreshingSeries.value = false; repository.setLoadingSeries(false) }
                launch { runCatching { repository.fetchCertificationsForSeries(playlist.id) } }
            } finally {
                _isRefreshingAll.value = false
            }
        }
    }

    fun refreshTVAndEPG(playlist: PlaylistEntity) {
        viewModelScope.launch {
            _isRefreshingTV.value = true; repository.setLoadingEPG(true)
            try {
                if (playlist.type == "XTREAM" && !playlist.xtreamHost.isNullOrEmpty()
                    && !playlist.xtreamUsername.isNullOrEmpty() && !playlist.xtreamPassword.isNullOrEmpty())
                    repository.refreshChannelsAndEPG(playlist.id, playlist.xtreamHost!!, playlist.xtreamUsername!!, playlist.xtreamPassword!!)
            } catch (e: Exception) { android.util.Log.e("SettingsViewModel", "TV/EPG refresh failed", e) }
            finally { _isRefreshingTV.value = false; repository.setLoadingEPG(false) }
        }
    }

    fun refreshMovies(playlist: PlaylistEntity) {
        viewModelScope.launch {
            _isRefreshingMovies.value = true; repository.setLoadingVOD(true)
            try {
                when {
                    playlist.type == "XTREAM" && !playlist.xtreamHost.isNullOrEmpty()
                        && !playlist.xtreamUsername.isNullOrEmpty() && !playlist.xtreamPassword.isNullOrEmpty() ->
                        repository.fetchAndStoreMovies(playlist.id, playlist.xtreamHost!!, playlist.xtreamUsername!!, playlist.xtreamPassword!!)
                    playlist.type == "PLEX" ->
                        repository.syncPlexLibrary(playlist)
                }
            } catch (e: Exception) { android.util.Log.e("SettingsViewModel", "Movies refresh failed", e) }
            finally { _isRefreshingMovies.value = false; repository.setLoadingVOD(false) }
            // Fetch missing certifications in background after refresh
            launch { runCatching { repository.fetchCertificationsForMovies(playlist.id) } }
        }
    }

    fun refreshSeries(playlist: PlaylistEntity) {
        viewModelScope.launch {
            _isRefreshingSeries.value = true; repository.setLoadingSeries(true)
            try {
                when {
                    playlist.type == "XTREAM" && !playlist.xtreamHost.isNullOrEmpty()
                        && !playlist.xtreamUsername.isNullOrEmpty() && !playlist.xtreamPassword.isNullOrEmpty() ->
                        repository.fetchAndStoreSeries(playlist.id, playlist.xtreamHost!!, playlist.xtreamUsername!!, playlist.xtreamPassword!!)
                    playlist.type == "PLEX" ->
                        repository.syncPlexLibrary(playlist)
                }
            } catch (e: Exception) { android.util.Log.e("SettingsViewModel", "Series refresh failed", e) }
            finally { _isRefreshingSeries.value = false; repository.setLoadingSeries(false) }
            // Fetch missing certifications in background after refresh
            launch { runCatching { repository.fetchCertificationsForSeries(playlist.id) } }
        }
    }

    fun deletePlaylist(playlist: PlaylistEntity) {
        viewModelScope.launch { repository.deletePlaylist(playlist.id) }
    }

    fun updatePlaylist(updated: PlaylistEntity) {
        viewModelScope.launch {
            repository.updatePlaylistDetails(updated)
            _playlistStatus.update { it + (updated.id to null) }
            checkPlaylistConnectivity(listOf(updated))
        }
    }

    fun setPlaylistEnabled(playlist: PlaylistEntity, enabled: Boolean) {
        viewModelScope.launch { repository.setPlaylistEnabled(playlist.id, enabled) }
    }

    fun movePriority(playlists: List<PlaylistEntity>, fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            val reordered = playlists.toMutableList().also { list ->
                val item = list.removeAt(fromIndex)
                list.add(toIndex, item)
            }
            reordered.forEachIndexed { index, playlist ->
                repository.updatePlaylistSortIndex(playlist.id, index)
            }
        }
    }

    fun setDeduplicateContent(context: android.content.Context, enabled: Boolean) {
        viewModelScope.launch { context.saveDeduplicateContent(enabled) }
    }
}