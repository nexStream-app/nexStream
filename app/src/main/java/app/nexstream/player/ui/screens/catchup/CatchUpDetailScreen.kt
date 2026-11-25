package app.nexstream.player.ui.screens.catchup

import android.os.Environment
import android.os.StatFs
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nexstream.player.data.local.entity.ChannelEntity
import app.nexstream.player.data.local.entity.ProgramEntity
import app.nexstream.player.ui.theme.LocalNexStreamTheme
import app.nexstream.player.ui.theme.LocalNsAccent
import app.nexstream.player.ui.theme.LocalNsBackground
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat

// ── Local InfoBarState ────────────────────────────────────────────────────────

private sealed class CdInfoBarState {
    object Idle         : CdInfoBarState()
    object PlayChoice   : CdInfoBarState()
    object CheckingSize : CdInfoBarState()
    data class StorageInfo(val size: Long, val available: Long, val notEnough: Boolean, val lowAfter: Boolean) : CdInfoBarState()
    object LowSpaceWarning : CdInfoBarState()
}

// ── Action pill ───────────────────────────────────────────────────────────────

@Composable
private fun CdPill(
    icon:       ImageVector?,
    label:      String,
    isSelected: Boolean,
    isPressed:  Boolean = false,
    accent:     Color,
    onClick:    () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50.dp))
            .background(if (isSelected) accent else Color.Black.copy(alpha = 0.55f))
            .border(
                width = if (isSelected) 0.dp else 1.dp,
                color = if (isSelected) Color.Transparent else Color.White.copy(alpha = 0.25f),
                shape = RoundedCornerShape(50.dp),
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector        = icon,
                contentDescription = null,
                modifier           = Modifier.size(14.dp),
                tint               = if (isSelected) Color.White else Color.White.copy(alpha = 0.85f),
            )
        }
        Text(
            text       = label,
            fontSize   = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color      = if (isSelected) Color.White else Color.White.copy(alpha = 0.85f),
        )
    }
}

// ── Overlay button ────────────────────────────────────────────────────────────

@Composable
private fun CdOverlayButton(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    if (selected) {
        Button(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(6.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
            Text(label, fontSize = 12.sp)
        }
    } else {
        OutlinedButton(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(6.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))) {
            Text(label, fontSize = 12.sp)
        }
    }
}

// ── Storage helpers ───────────────────────────────────────────────────────────

private const val LOW_SPACE_BUFFER_CD = 250L * 1024 * 1024

private fun getAvailableStorageBytesCd(): Long {
    val stat = StatFs(Environment.getExternalStorageDirectory().path)
    return stat.availableBlocksLong * stat.blockSizeLong
}

private suspend fun getCatchUpSizeBytesCd(streamUrl: String): Long = withContext(Dispatchers.IO) {
    try {
        val conn = URL(streamUrl).openConnection() as HttpURLConnection
        conn.requestMethod = "HEAD"
        conn.setRequestProperty("User-Agent", "VLC/3.0.0 LibVLC/3.0.0")
        conn.connectTimeout = 8_000; conn.readTimeout = 8_000
        conn.instanceFollowRedirects = true; conn.connect()
        val size = conn.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
        conn.disconnect()
        if (size > 0) return@withContext size
        val getConn = URL(streamUrl).openConnection() as HttpURLConnection
        getConn.requestMethod = "GET"
        getConn.setRequestProperty("User-Agent", "VLC/3.0.0 LibVLC/3.0.0")
        getConn.setRequestProperty("Range", "bytes=0-0")
        getConn.connectTimeout = 8_000; getConn.readTimeout = 8_000
        getConn.instanceFollowRedirects = true; getConn.connect()
        val contentRange = getConn.getHeaderField("Content-Range")
        getConn.disconnect()
        contentRange?.substringAfterLast("/")?.trim()?.toLongOrNull()?.takeIf { it > 0 } ?: -1L
    } catch (_: Exception) { -1L }
}

private fun formatBytesCd(bytes: Long): String {
    if (bytes < 0) return "Unknown"
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    val mb = bytes / (1024.0 * 1024.0)
    return when { gb >= 1.0 -> "%.2f GB".format(gb); mb >= 1.0 -> "%.0f MB".format(mb); else -> "%.0f KB".format(bytes / 1024.0) }
}

// ─────────────────────────────────────────────────────────────────────────────
// CatchUpDetailScreen — full-screen version of CatchUpDetailsDialog
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun CatchUpDetailScreen(
    programmeName:     String,
    posterUrl:         String?,
    episodes:          List<ProgramEntity>,
    channels:          List<ChannelEntity>,
    today:             Long,
    timeFormat:        SimpleDateFormat,
    isBookmarked:      Boolean,
    playlistName:      String? = null,
    onToggleWatchlist: () -> Unit,
    viewModel:         CatchUpViewModel,
    onDownloadEpisode: ((streamUrl: String, title: String) -> Unit)? = null,
    onBack:            () -> Unit,
    onPlay:            (streamUrl: String, programmeName: String, subtitle: String, description: String, durationMs: Long) -> Unit
) {
    BackHandler(onBack = onBack)

    val accent     = LocalNsAccent.current
    val background = LocalNsBackground.current
    val sevenDaysAgo = remember { System.currentTimeMillis() - 7 * 86_400_000L }
    val limitedEpisodes = remember(episodes) {
        episodes.filter { it.startTime >= sevenDaysAgo }
            .distinctBy { "${it.startTime}|${it.endTime}" }
            .sortedByDescending { it.startTime }
    }

    val barButtonCount   = 2  // 0 = Back, 1 = My List
    var selectedButton   by remember { mutableIntStateOf(0) }
    var pressedButton    by remember { mutableStateOf<Int?>(null) }
    var inGrid           by remember { mutableStateOf(false) }
    var focusedGridIndex by remember { mutableIntStateOf(0) }
    var infoBarState     by remember { mutableStateOf<CdInfoBarState>(CdInfoBarState.Idle) }
    var overlayButton    by remember { mutableIntStateOf(0) }

    val focusedEpisode = limitedEpisodes.getOrNull(focusedGridIndex)

    val screenFocus = remember { FocusRequester() }
    val gridFRs     = remember(limitedEpisodes.size) { mutableMapOf<Int, FocusRequester>() }
    val gridState   = rememberLazyListState()
    val scope       = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(150)
        if (limitedEpisodes.isNotEmpty()) {
            inGrid = true; focusedGridIndex = 0
            try { gridFRs[0]?.requestFocus() } catch (_: Exception) {
                try { screenFocus.requestFocus() } catch (_: Exception) {}
            }
        } else {
            try { screenFocus.requestFocus() } catch (_: Exception) {}
        }
    }

    fun buildUrl(ep: ProgramEntity): String? {
        val ch = channels.firstOrNull { it.epgChannelId == ep.channelId }
            ?: channels.firstOrNull { it.id == ep.channelId }
            ?: channels.firstOrNull()
            ?: return null
        return viewModel.buildTimeshiftUrl(ch, ep)
    }

    fun startDownloadFlow(ep: ProgramEntity) {
        infoBarState = CdInfoBarState.CheckingSize; overlayButton = 1
        scope.launch {
            val url       = buildUrl(ep) ?: run { infoBarState = CdInfoBarState.Idle; return@launch }
            val available = getAvailableStorageBytesCd()
            val size      = getCatchUpSizeBytesCd(url)
            val notEnough = size > 0 && available < size
            val lowAfter  = size > 0 && available >= size && (available - size) < LOW_SPACE_BUFFER_CD
            infoBarState  = CdInfoBarState.StorageInfo(size, available, notEnough, lowAfter)
            overlayButton = if (notEnough) 0 else 1
        }
    }

    fun playEp(ep: ProgramEntity) {
        val url      = buildUrl(ep) ?: return
        val dateLabel = catchUpDateLabel(startOfDay(ep.startTime), today)
        val timeFmt  = timeFormat.format(java.util.Date(ep.startTime))
        val durMins  = ((ep.endTime - ep.startTime) / 60_000L).toInt()
        onBack()
        onPlay(url, programmeName, "$dateLabel · $timeFmt · ${formatDurCd(durMins)}", ep.description ?: "", ep.endTime - ep.startTime)
    }

    val nsTheme = LocalNexStreamTheme.current
    val sTheme = nsTheme.sidebar
    val headerHeight = (56 * nsTheme.typography.scale.coerceIn(0.85f, 1.5f)).dp
    Column(modifier = Modifier.fillMaxSize().background(background)) {
        Box(
            modifier = Modifier.fillMaxWidth().height(headerHeight).padding(horizontal = 20.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = programmeName,
                style = MaterialTheme.typography.titleMedium,
                color = sTheme.categoryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HorizontalDivider(color = sTheme.divider)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        // ── Full-bleed backdrop ───────────────────────────────────────────
        if (posterUrl != null) {
            AsyncImage(
                model = posterUrl, contentDescription = null,
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter
            )
        }

        // ── Gradient overlay ──────────────────────────────────────────────
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f  to Color.Black.copy(alpha = 0.40f),
                        0.40f to Color.Black.copy(alpha = 0.55f),
                        0.72f to Color.Black.copy(alpha = 0.80f),
                        1.0f  to Color.Black.copy(alpha = 0.97f),
                    )
                )
            )
        )

        // ── Content column ────────────────────────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(screenFocus)
                .focusable()
                .onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false

                    val overlayActive = infoBarState !is CdInfoBarState.Idle &&
                            infoBarState !is CdInfoBarState.CheckingSize
                    if (overlayActive) {
                        val maxBtn = when (infoBarState) {
                            is CdInfoBarState.PlayChoice      -> if (onDownloadEpisode != null) 2 else 1
                            is CdInfoBarState.StorageInfo     -> 2
                            is CdInfoBarState.LowSpaceWarning -> 2
                            else -> 1
                        }
                        when (e.key) {
                            Key.DirectionLeft  -> { overlayButton = (overlayButton - 1 + maxBtn) % maxBtn; true }
                            Key.DirectionRight -> { overlayButton = (overlayButton + 1) % maxBtn; true }
                            Key.DirectionUp    -> { infoBarState = CdInfoBarState.Idle; true }
                            Key.Enter, Key.DirectionCenter, Key.NumPadEnter -> {
                                val ep = focusedEpisode
                                when (val st = infoBarState) {
                                    is CdInfoBarState.PlayChoice -> when (overlayButton) {
                                        0 -> { if (ep != null) playEp(ep) }
                                        1 -> { if (ep != null && onDownloadEpisode != null) startDownloadFlow(ep) }
                                    }
                                    is CdInfoBarState.StorageInfo -> when (overlayButton) {
                                        0 -> infoBarState = CdInfoBarState.Idle
                                        1 -> if (!st.notEnough && ep != null) {
                                            val url = buildUrl(ep) ?: return@onKeyEvent true
                                            val lbl = "$programmeName · ${catchUpDateLabel(startOfDay(ep.startTime), today)}"
                                            if (st.lowAfter) infoBarState = CdInfoBarState.LowSpaceWarning
                                            else { onDownloadEpisode?.invoke(url, lbl); infoBarState = CdInfoBarState.Idle }
                                        }
                                    }
                                    is CdInfoBarState.LowSpaceWarning -> when (overlayButton) {
                                        0 -> infoBarState = CdInfoBarState.Idle
                                        1 -> if (ep != null) {
                                            val url = buildUrl(ep) ?: return@onKeyEvent true
                                            val lbl = "$programmeName · ${catchUpDateLabel(startOfDay(ep.startTime), today)}"
                                            onDownloadEpisode?.invoke(url, lbl)
                                            infoBarState = CdInfoBarState.Idle
                                        }
                                    }
                                    else -> {}
                                }
                                true
                            }
                            Key.Back -> { infoBarState = CdInfoBarState.Idle; true }
                            else -> false
                        }
                    } else {
                        when (e.key) {
                            Key.DirectionLeft -> {
                                if (!inGrid) { selectedButton = (selectedButton - 1 + barButtonCount) % barButtonCount; true }
                                else {
                                    if (focusedGridIndex > 0) {
                                        focusedGridIndex--
                                        scope.launch { gridState.animateScrollToItem(focusedGridIndex); kotlinx.coroutines.delay(40); gridFRs[focusedGridIndex]?.requestFocus() }
                                        true
                                    } else false
                                }
                            }
                            Key.DirectionRight -> {
                                if (!inGrid) { selectedButton = (selectedButton + 1) % barButtonCount; true }
                                else {
                                    if (focusedGridIndex < limitedEpisodes.lastIndex) {
                                        focusedGridIndex++
                                        scope.launch { gridState.animateScrollToItem(focusedGridIndex); kotlinx.coroutines.delay(40); gridFRs[focusedGridIndex]?.requestFocus() }
                                        true
                                    } else false
                                }
                            }
                            Key.DirectionDown -> {
                                if (!inGrid && limitedEpisodes.isNotEmpty()) {
                                    inGrid = true
                                    val target = focusedGridIndex.coerceIn(0, limitedEpisodes.lastIndex)
                                    scope.launch { gridState.animateScrollToItem(target); kotlinx.coroutines.delay(60); gridFRs[target]?.requestFocus() }
                                    true
                                } else false
                            }
                            Key.DirectionUp -> {
                                if (inGrid) {
                                    inGrid = false
                                    try { screenFocus.requestFocus() } catch (_: Exception) {}
                                    true
                                } else if (!inGrid && limitedEpisodes.isNotEmpty()) {
                                    inGrid = true
                                    focusedGridIndex = focusedGridIndex.coerceIn(0, limitedEpisodes.lastIndex)
                                    scope.launch { gridState.animateScrollToItem(focusedGridIndex); kotlinx.coroutines.delay(60); gridFRs[focusedGridIndex]?.requestFocus() }
                                    true
                                } else false
                            }
                            Key.Enter, Key.DirectionCenter, Key.NumPadEnter -> {
                                if (!inGrid) {
                                    val btn = selectedButton
                                    pressedButton = btn
                                    scope.launch {
                                        kotlinx.coroutines.delay(120); pressedButton = null
                                        when (btn) { 0 -> onBack(); 1 -> onToggleWatchlist() }
                                    }
                                    true
                                } else {
                                    val ep = limitedEpisodes.getOrNull(focusedGridIndex)
                                    if (ep != null) { infoBarState = CdInfoBarState.PlayChoice; overlayButton = 0 }
                                    true
                                }
                            }
                            Key.Back -> { onBack(); true }
                            else -> false
                        }
                    }
                }
        ) {
            Spacer(Modifier.weight(1f))

            // ── Programme info ────────────────────────────────────────
            Column(
                modifier            = Modifier.padding(horizontal = 20.dp).padding(bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(programmeName, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "${limitedEpisodes.size} episode${if (limitedEpisodes.size != 1) "s" else ""} · last 7 days",
                    fontSize = 13.sp, color = Color.White.copy(alpha = 0.70f),
                )
                if (!playlistName.isNullOrEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.PlaylistPlay, null, modifier = Modifier.size(11.dp), tint = Color.White.copy(alpha = 0.45f))
                        Text(playlistName, fontSize = 11.sp, color = Color.White.copy(alpha = 0.45f), maxLines = 1)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment     = Alignment.CenterVertically,
                ) {
                    CdPill(
                        icon       = Icons.Default.ArrowBack,
                        label      = "Back",
                        isSelected = !inGrid && selectedButton == 0,
                        isPressed  = pressedButton == 0,
                        accent     = accent,
                        onClick    = onBack,
                    )
                    CdPill(
                        icon       = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        label      = if (isBookmarked) "Remove from My List" else "My List",
                        isSelected = !inGrid && selectedButton == 1,
                        isPressed  = pressedButton == 1,
                        accent     = accent,
                        onClick    = onToggleWatchlist,
                    )
                }
            }

            // ── Info bar ──────────────────────────────────────────────
            val infoBarHeight = when (infoBarState) {
                is CdInfoBarState.StorageInfo, is CdInfoBarState.LowSpaceWarning -> 72.dp
                else -> 52.dp
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(infoBarHeight)
                    .background(Color.Black.copy(alpha = 0.70f))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                when (val st = infoBarState) {
                    is CdInfoBarState.Idle -> {
                        if (focusedEpisode != null) {
                            val ep        = focusedEpisode
                            val dateLabel = catchUpDateLabel(startOfDay(ep.startTime), today)
                            val timeLabel = timeFormat.format(java.util.Date(ep.startTime))
                            val durMins   = ((ep.endTime - ep.startTime) / 60_000L).toInt()
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.align(Alignment.CenterStart)) {
                                Text("$dateLabel · $timeLabel · ${formatDurCd(durMins)}",
                                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                    color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (!ep.description.isNullOrEmpty())
                                    Text(ep.description!!, fontSize = 12.sp,
                                        color = Color.White.copy(alpha = 0.65f),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        } else {
                            Text("Select an episode to watch", fontSize = 13.sp,
                                color = Color.White.copy(alpha = 0.40f),
                                modifier = Modifier.align(Alignment.CenterStart))
                        }
                    }
                    is CdInfoBarState.PlayChoice -> {
                        Row(modifier = Modifier.align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            CdOverlayButton("▶  Play", overlayButton == 0) { focusedEpisode?.let { playEp(it) } }
                            if (onDownloadEpisode != null)
                                CdOverlayButton("⬇  Download", overlayButton == 1) { focusedEpisode?.let { startDownloadFlow(it) } }
                        }
                    }
                    is CdInfoBarState.CheckingSize -> {
                        Row(modifier = Modifier.align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                            Text("Checking size…", fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f))
                        }
                    }
                    is CdInfoBarState.StorageInfo -> {
                        Column(modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Episode: ${formatBytesCd(st.size)}  ·  Available: ${formatBytesCd(st.available)}",
                                fontSize = 12.sp,
                                color = when {
                                    st.notEnough -> MaterialTheme.colorScheme.error
                                    st.lowAfter  -> MaterialTheme.colorScheme.tertiary
                                    else         -> Color.White.copy(alpha = 0.75f)
                                },
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CdOverlayButton("Cancel",   overlayButton == 0) { infoBarState = CdInfoBarState.Idle }
                                CdOverlayButton("Download", overlayButton == 1, enabled = !st.notEnough) {}
                            }
                        }
                    }
                    is CdInfoBarState.LowSpaceWarning -> {
                        Column(modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Low storage — less than ${formatBytesCd(LOW_SPACE_BUFFER_CD)} will remain.",
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.tertiary,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CdOverlayButton("Cancel",          overlayButton == 0) { infoBarState = CdInfoBarState.Idle }
                                CdOverlayButton("Continue Anyway", overlayButton == 1) {}
                            }
                        }
                    }
                }
            }

            // ── Episode grid ──────────────────────────────────────────
            when {
                limitedEpisodes.isEmpty() -> Box(
                    Modifier.fillMaxWidth().height(200.dp).background(Color.Black.copy(alpha = 0.70f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("No episodes in the last 7 days", fontSize = 13.sp, color = Color.White.copy(alpha = 0.5f))
                }
                else -> LazyRow(
                    state                 = gridState,
                    modifier              = Modifier.fillMaxWidth().height(190.dp).background(Color.Black.copy(alpha = 0.70f)),
                    contentPadding        = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(limitedEpisodes, key = { idx, ep -> "${idx}_${ep.startTime}_${ep.endTime}" }) { index, episode ->
                        val fr      = remember { FocusRequester() }
                        LaunchedEffect(fr) { gridFRs[index] = fr }
                        val isFocused = inGrid && focusedGridIndex == index
                        val dateLabel = remember(episode.startTime) { catchUpDateLabel(startOfDay(episode.startTime), today) }
                        val timeLabel = remember(episode.startTime) { timeFormat.format(java.util.Date(episode.startTime)) }
                        val durMins   = ((episode.endTime - episode.startTime) / 60_000L).toInt()
                        val chName    = remember(episode.channelId) {
                            (channels.firstOrNull { it.epgChannelId == episode.channelId }
                                ?: channels.firstOrNull { it.id == episode.channelId })?.name?.take(12)
                        }

                        Box(
                            modifier = Modifier
                                .width(236.dp)
                                .fillParentMaxHeight()
                                .clip(RoundedCornerShape(8.dp))
                                .border(
                                    width = if (isFocused) 2.dp else 1.dp,
                                    color = if (isFocused) accent else Color.White.copy(alpha = 0.15f),
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .focusRequester(fr)
                                .focusable()
                                .onFocusChanged { fs ->
                                    if (fs.isFocused) {
                                        focusedGridIndex = index; inGrid = true
                                        infoBarState = CdInfoBarState.Idle
                                    }
                                }
                                .clickable {
                                    focusedGridIndex = index; inGrid = true
                                    infoBarState = CdInfoBarState.PlayChoice; overlayButton = 0
                                }
                        ) {
                            if (posterUrl != null) {
                                AsyncImage(model = posterUrl, contentDescription = null,
                                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                                    alignment = androidx.compose.ui.Alignment.TopCenter)
                            } else {
                                Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.08f)))
                            }
                            // Dark scrim — lighter on focus
                            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (isFocused) 0.10f else 0.38f)))
                            // Date badge — top start
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart).padding(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.Black.copy(alpha = 0.70f))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text(dateLabel, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            }
                            // Channel badge — top end
                            if (chName != null) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd).padding(6.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(accent.copy(alpha = 0.85f))
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    Text(chName, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                            // Time + duration — bottom start
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart).padding(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.Black.copy(alpha = 0.70f))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text("$timeLabel · ${formatDurCd(durMins)}", fontSize = 11.sp, color = Color.White)
                            }
                            // Play icon on focus
                            if (isFocused) {
                                Icon(Icons.Default.PlayArrow, null, tint = Color.White,
                                    modifier = Modifier.size(32.dp).align(Alignment.Center))
                            }
                        }
                    }
                }
            }
        }
        } // end Box(weight=1f)
    } // end Column
}

private fun formatDurCd(m: Int) = when {
    m / 60 > 0 && m % 60 > 0 -> "${m / 60}h ${m % 60}m"
    m / 60 > 0                -> "${m / 60}h"
    else                      -> "${m}m"
}
