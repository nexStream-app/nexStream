package app.nexstream.player.ui.screens.epg

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import app.nexstream.player.data.local.entity.ChannelEntity
import app.nexstream.player.data.local.entity.ProgramEntity
import androidx.compose.ui.platform.LocalContext
import app.nexstream.player.ui.components.GlasCategoryPills
import app.nexstream.player.ui.theme.getCondenseEpgChannelsFlow
import app.nexstream.player.ui.screens.main.MainScreenViewModel
import app.nexstream.player.ui.theme.GlassTokens
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import java.text.SimpleDateFormat
import java.util.*

// ── EPG warm colour palette ───────────────────────────────────────────────────
private val EpgBg          = Color(0xFF0D0B07)
private val EpgChannelBg   = Color(0xCC181209)
private val EpgCellBg      = Color(0xBB1C1710)
private val EpgCellBgPast  = Color(0xBB141009)
private val EpgCellNow     = Color(0xDDC8BC9E)   // muted warm beige — currently airing
private val EpgTimeHdrBg   = Color(0xDD0A0806)
private val EpgBorder      = Color(0xFF2E2618)
private val EpgTextPrimary = Color(0xFFF0E8D8)
private val EpgTextSecond  = Color(0xFF9E9080)
private val EpgTextOnLight = Color(0xFF2A2010)
private val EpgNowLine     = Color(0xFFD4C5A8)
private val EpgFocusBorder = Color(0xFFD4C5A8)

// ── Channel quality grouping ──────────────────────────────────────────────────

private val QUALITY_RANK = mapOf(
    "4K" to 6, "UHD" to 6, "2160P" to 6,
    "FHD" to 5, "1080P" to 5,
    "HD" to 4, "720P" to 4,
    "576P" to 3, "480P" to 2, "SD" to 1
)

// Handles suffix format:  "BBC One FHD"  "ITV.HD"  "Channel4-SD"
private val SUFFIX_QUALITY_RE = Regex(
    """[\s._\-(\[](4K|UHD|2160[Pp]?|FHD|1080[Pp]?|HD|720[Pp]?|576[Pp]?|480[Pp]?|SD)[\s.)_\]\-]*$""",
    setOf(RegexOption.IGNORE_CASE)
)

// Split on "|" and check whether the last non-empty segment is a quality label.
// This handles "BBC One | FHD |", "BBC One | FHD", "BBC One|HD|" etc. reliably
// without any regex anchoring issues.
private fun pipeQualityTag(name: String): String? {
    val parts = name.split("|").map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.size < 2) return null
    val last = parts.last().uppercase()
    return if (QUALITY_RANK.containsKey(last)) last else null
}

private fun channelQualityTag(name: String): String? =
    pipeQualityTag(name)
        ?: SUFFIX_QUALITY_RE.find(name)?.groupValues?.getOrNull(1)?.uppercase()

private fun channelBaseName(name: String): String {
    val pipeParts = name.split("|").map { it.trim() }.filter { it.isNotEmpty() }
    if (pipeParts.size >= 2 && QUALITY_RANK.containsKey(pipeParts.last().uppercase())) {
        return pipeParts.first()
    }
    return SUFFIX_QUALITY_RE.replace(name, "").trim()
}

private fun qualityRank(name: String) = QUALITY_RANK[channelQualityTag(name)] ?: 0

private data class EpgChannelGroup(
    val baseName: String,
    val variants: List<ChannelEntity>, // sorted best-quality first
)

// ── EPG constants ─────────────────────────────────────────────────────────────
private const val SLOT_MINS  = 30
private val SLOT_W     = 220.dp
private val CHAN_COL_W = 140.dp
private val ROW_H      = 56.dp
private val HDR_H      = 28.dp
private const val SLOT_COUNT = 10

private fun epgStartMs(): Long {
    val now = System.currentTimeMillis()
    return now - (now % (SLOT_MINS * 60_000L)) - SLOT_MINS * 60_000L
}

private fun formatHm(ms: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))

@Composable
fun GlassEpgGuide(
    selectedCategory: String?,
    guideCategories: List<String>,
    isContentFocused: Boolean,
    watchlistIds: Set<String> = emptySet(),
    firstItemFocusRequester: FocusRequester? = null,
    onFocusUp: () -> Unit = {},
    onChannelPlay: (streamUrl: String, channelName: String) -> Unit = { _, _ -> },
    onCategorySelect: (String?) -> Unit = {},
    onHeroUrlChange: (String?) -> Unit = {},
    mainViewModel: MainScreenViewModel = hiltViewModel(),
    viewModel: EPGViewModel = hiltViewModel(),
) {
    val context     = LocalContext.current
    val allChannels by mainViewModel.allChannels.collectAsState()
    val programsMap by viewModel.programsMap.collectAsState()
    val blockedCats by viewModel.profileManager.blockedTvCategories.collectAsState()
    val condense    by context.getCondenseEpgChannelsFlow().collectAsState(initial = true)
    val scope       = rememberCoroutineScope()
    val density     = LocalDensity.current

    // Filter channels by category
    val channels = remember(allChannels, selectedCategory, blockedCats, watchlistIds) {
        val blocked = blockedCats.map { it.trim() }.toSet()
        val base = if (blocked.isEmpty()) allChannels
                   else allChannels.filter { it.groupTitle == null || it.groupTitle.trim() !in blocked }
        when {
            selectedCategory == null             -> base
            selectedCategory == "__favourites__" -> base.filter { it.id in watchlistIds }
            else -> base.filter { it.groupTitle?.trim() == selectedCategory.trim() }
        }
    }

    // Group consecutive channels that share a base name and have quality tags
    val channelGroups = remember(channels, condense) {
        if (!condense) {
            channels.map { ch ->
                EpgChannelGroup(baseName = channelBaseName(ch.name).ifBlank { ch.name }, variants = listOf(ch))
            }
        } else {
            val result = mutableListOf<EpgChannelGroup>()
            var i = 0
            while (i < channels.size) {
                val current  = channels[i]
                val baseName = channelBaseName(current.name)
                val hasQual  = channelQualityTag(current.name) != null
                if (hasQual) {
                    val group = mutableListOf(current)
                    var j = i + 1
                    while (j < channels.size) {
                        val next = channels[j]
                        if (channelBaseName(next.name) == baseName && channelQualityTag(next.name) != null) {
                            group.add(next); j++
                        } else break
                    }
                    result.add(EpgChannelGroup(
                        baseName = baseName.ifBlank { current.name },
                        variants = group.sortedByDescending { qualityRank(it.name) },
                    ))
                    i = j
                } else {
                    result.add(EpgChannelGroup(
                        baseName = baseName.ifBlank { current.name },
                        variants = listOf(current),
                    ))
                    i++
                }
            }
            result
        }
    }

    // Selected quality variant per group (baseName → variantIndex)
    val selectedVariant  = remember { mutableStateMapOf<String, Int>() }
    var pendingPlayGroup by remember { mutableStateOf<EpgChannelGroup?>(null) }

    val startMs = remember { epgStartMs() }
    val endMs   = startMs + SLOT_COUNT * SLOT_MINS * 60_000L

    // Load EPG for best variant of each group
    LaunchedEffect(channelGroups) {
        val ids = channelGroups.take(80).map { group ->
            val ch = group.variants.first()
            ch.epgChannelId?.takeIf { it.isNotEmpty() } ?: ch.id
        }
        viewModel.loadProgramsForVisibleChannels(ids)
    }

    // Programmes keyed by best-variant channel id
    val channelProgs = remember(channelGroups, programsMap, startMs) {
        channelGroups.associateWith { group ->
            val ch = group.variants.first()
            val epgId = ch.epgChannelId?.takeIf { it.isNotEmpty() } ?: ch.id
            (programsMap[epgId] ?: emptyList())
                .filter { it.endTime > startMs && it.startTime < endMs }
                .sortedBy { it.startTime }
        }
    }

    var focusedGroup      by remember { mutableStateOf<EpgChannelGroup?>(null) }
    var focusedProgram    by remember { mutableStateOf<ProgramEntity?>(null) }
    var tmdbArtworkUrl    by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(channelGroups) {
        if (focusedGroup == null && channelGroups.isNotEmpty()) focusedGroup = channelGroups.first()
    }
    // Non-blocking TMDB/OMDb lookup whenever the focused programme changes
    LaunchedEffect(focusedProgram?.title) {
        tmdbArtworkUrl = null
        val title = focusedProgram?.title?.takeIf { it.isNotEmpty() } ?: return@LaunchedEffect
        try { tmdbArtworkUrl = viewModel.getProgramTmdbData(title, false).posterUrl } catch (_: Exception) {}
    }
    LaunchedEffect(focusedGroup, programsMap) {
        val ch = focusedGroup?.variants?.first() ?: return@LaunchedEffect
        val epgId = ch.epgChannelId?.takeIf { it.isNotEmpty() } ?: ch.id
        val now = System.currentTimeMillis()
        focusedProgram = programsMap[epgId]?.firstOrNull { it.startTime <= now && it.endTime > now }
    }

    val hScroll     = rememberScrollState()
    val listState   = rememberLazyListState()
    val slotWidthPx = with(density) { SLOT_W.toPx() }
    val chanColPx   = with(density) { CHAN_COL_W.toPx() }

    LaunchedEffect(Unit) {
        val off = ((System.currentTimeMillis() - startMs).toFloat() / (SLOT_MINS * 60_000f) * slotWidthPx - 80f)
            .toInt().coerceAtLeast(0)
        hScroll.scrollTo(off)
    }

    val nowLineX by remember {
        derivedStateOf {
            val nowPx = ((System.currentTimeMillis() - startMs).toFloat() / (SLOT_MINS * 60_000f) * slotWidthPx)
            chanColPx + nowPx - hScroll.value
        }
    }

    val channelLogoUrl = focusedGroup?.variants?.first()?.logoUrl?.takeIf { it.isNotEmpty() }
    val epgIconUrl     = focusedProgram?.icon?.takeIf { it.isNotEmpty() }
    val heroUrl        = tmdbArtworkUrl ?: channelLogoUrl ?: epgIconUrl

    LaunchedEffect(heroUrl) { onHeroUrlChange(heroUrl) }
    DisposableEffect(Unit) { onDispose { onHeroUrlChange(null) } }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize()) {

        // ── Programme info bar ────────────────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 32.dp, end = 32.dp, top = 14.dp, bottom = 10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier            = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                val prog = focusedProgram
                val ch   = focusedGroup?.variants?.first()
                Text(
                    text       = prog?.title ?: focusedGroup?.baseName ?: "Guide",
                    color      = EpgTextPrimary,
                    fontSize   = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines   = 1,
                    overflow   = TextOverflow.Ellipsis,
                )
                if (ch != null) {
                    Text(
                        text = buildString {
                            append(focusedGroup?.baseName ?: ch.name)
                            if (prog != null) {
                                append("  ·  ")
                                append(formatHm(prog.startTime))
                                append(" – ")
                                append(formatHm(prog.endTime))
                            }
                        },
                        color    = EpgTextSecond,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val desc = focusedProgram?.description?.takeIf { it.isNotEmpty() }
                if (desc != null) {
                    Text(
                        text     = desc,
                        color    = EpgTextSecond,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // Quality chips — focusable for remote, tappable for touch
                val qGroup = focusedGroup
                if (qGroup != null && qGroup.variants.size > 1) {
                    val currentQIdx = selectedVariant[qGroup.baseName] ?: 0
                    val chipTags    = qGroup.variants.mapIndexed { i, v -> i to (channelQualityTag(v.name) ?: "") }
                        .filter { it.second.isNotEmpty() }
                    val chipFRs = remember(qGroup.baseName) { chipTags.map { FocusRequester() } }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 6.dp),
                    ) {
                        chipTags.forEachIndexed { chipIdx, (variantIdx, tag) ->
                            val isSelected = variantIdx == currentQIdx
                            var isChipFocused by remember { mutableStateOf(false) }
                            Box(
                                modifier = Modifier
                                    .focusRequester(chipFRs[chipIdx])
                                    .onFocusChanged { isChipFocused = it.isFocused }
                                    .onKeyEvent { e ->
                                        if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                                        when (e.key) {
                                            Key.DirectionLeft -> {
                                                if (chipIdx > 0) try { chipFRs[chipIdx - 1].requestFocus() } catch (_: Exception) {}
                                                true
                                            }
                                            Key.DirectionRight -> {
                                                if (chipIdx < chipFRs.lastIndex) try { chipFRs[chipIdx + 1].requestFocus() } catch (_: Exception) {}
                                                true
                                            }
                                            Key.Enter, Key.NumPadEnter, Key.DirectionCenter -> {
                                                selectedVariant[qGroup.baseName] = variantIdx; true
                                            }
                                            else -> false
                                        }
                                    }
                                    .focusable()
                                    .clickable { selectedVariant[qGroup.baseName] = variantIdx }
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(
                                        when {
                                            isSelected    -> EpgTextSecond.copy(alpha = 0.4f)
                                            isChipFocused -> Color.White.copy(alpha = 0.15f)
                                            else          -> Color.White.copy(alpha = 0.06f)
                                        }
                                    )
                                    .then(
                                        if (isSelected || isChipFocused)
                                            Modifier.border(1.dp, EpgFocusBorder.copy(alpha = if (isChipFocused) 0.8f else 0.3f), RoundedCornerShape(4.dp))
                                        else Modifier
                                    )
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text       = tag,
                                    color      = if (isSelected || isChipFocused) EpgTextPrimary else EpgTextSecond,
                                    fontSize   = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }
            }

        }

        // ── Category filter strip ─────────────────────────────────────────────
        if (guideCategories.isNotEmpty()) {
            GlasCategoryPills(
                categories       = guideCategories,
                selectedCategory = selectedCategory,
                onSelect         = onCategorySelect,
                modifier         = Modifier.padding(start = 32.dp, bottom = 10.dp),
            )
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(EpgBorder))

        // ── Time header + EPG grid ─────────────────────────────────────────────
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxSize()) {

                // Time header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(HDR_H)
                        .background(EpgTimeHdrBg),
                ) {
                    Box(Modifier.width(CHAN_COL_W).fillMaxHeight())
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .horizontalScroll(hScroll),
                    ) {
                        repeat(SLOT_COUNT) { i ->
                            Box(
                                modifier         = Modifier.width(SLOT_W).fillMaxHeight(),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    text       = formatHm(startMs + i * SLOT_MINS * 60_000L),
                                    color      = EpgTextSecond,
                                    fontSize   = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier   = Modifier.padding(start = 10.dp),
                                )
                            }
                        }
                    }
                }

                Box(Modifier.fillMaxWidth().height(1.dp).background(EpgBorder))

                // Channel rows (one per group)
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(channelGroups, key = { _, g -> g.baseName }) { rowIdx, group ->
                        val programmes = channelProgs[group] ?: emptyList()
                        val isFirst    = rowIdx == 0
                        val selIdx     = selectedVariant[group.baseName] ?: 0
                        val playChannel = group.variants.getOrElse(selIdx) { group.variants.first() }

                        Column {
                            Row(
                                modifier          = Modifier.fillMaxWidth().height(ROW_H),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // Channel cell
                                EpgChannelCell(
                                    group       = group,
                                    selectedIdx = selIdx,
                                    onSelectVariant = { idx -> selectedVariant[group.baseName] = idx },
                                )

                                // Programme timeline
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .horizontalScroll(hScroll),
                                ) {
                                    EpgRowContent(
                                        programmes  = programmes,
                                        startMs     = startMs,
                                        endMs       = endMs,
                                        slotWidthPx = slotWidthPx,
                                        isFirstRow  = isFirst,
                                        firstItemFR = if (isFirst) firstItemFocusRequester else null,
                                        onFocused   = { prog ->
                                            focusedGroup   = group
                                            focusedProgram = prog
                                        },
                                        onScrollTo  = { px -> scope.launch { hScroll.animateScrollTo(px) } },
                                        onFocusUp   = if (isFirst) onFocusUp else null,
                                        onPlay      = {
                            pendingPlayGroup = group
                        },
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(EpgBorder),
                            )
                        }
                    }
                }
            }

            // "Now" line
            if (nowLineX > chanColPx) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(x = nowLineX.toInt(), y = 0) }
                        .width(1.5.dp)
                        .fillMaxHeight()
                        .background(EpgNowLine.copy(alpha = 0.85f))
                )
            }
        }
    }  // Column
    val ppg = pendingPlayGroup
    if (ppg != null) {
        GlassProgramActionBar(
            group     = ppg,
            program   = focusedProgram,
            onSelect  = { url -> pendingPlayGroup = null; onChannelPlay(url, ppg.baseName) },
            onDismiss = { pendingPlayGroup = null },
        )
    }
    }  // Box
}

@Composable
private fun EpgChannelCell(
    group: EpgChannelGroup,
    selectedIdx: Int,
    onSelectVariant: (Int) -> Unit,
) {
    val ch = group.variants.getOrElse(selectedIdx) { group.variants.first() }

    Column(
        modifier = Modifier
            .width(CHAN_COL_W)
            .fillMaxHeight()
            .background(EpgChannelBg)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment     = Alignment.CenterVertically,
        ) {
            if (!ch.logoUrl.isNullOrEmpty()) {
                AsyncImage(
                    model              = ch.logoUrl,
                    contentDescription = null,
                    contentScale       = ContentScale.Fit,
                    modifier           = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = 0.05f)),
                )
            }
            Text(
                text     = group.baseName,
                color    = EpgTextSecond,
                fontSize = 10.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        // Quality chips — only when there are multiple variants
        if (group.variants.size > 1) {
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                group.variants.forEachIndexed { idx, variant ->
                    val tag = channelQualityTag(variant.name) ?: return@forEachIndexed
                    val isSelected = idx == selectedIdx
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                if (isSelected) EpgTextSecond.copy(alpha = 0.35f)
                                else Color.Transparent
                            )
                            .clickable(
                                indication        = null,
                                interactionSource = remember { MutableInteractionSource() },
                            ) { onSelectVariant(idx) }
                            .padding(horizontal = 4.dp, vertical = 1.5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text       = tag,
                            color      = if (isSelected) EpgTextPrimary else EpgTextSecond.copy(alpha = 0.45f),
                            fontSize   = 9.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EpgRowContent(
    programmes:  List<ProgramEntity>,
    startMs:     Long,
    endMs:       Long,
    slotWidthPx: Float,
    isFirstRow:  Boolean,
    firstItemFR: FocusRequester?,
    onFocused:   (ProgramEntity?) -> Unit,
    onScrollTo:  (Int) -> Unit,
    onFocusUp:   (() -> Unit)?,
    onPlay:      () -> Unit,
) {
    val now         = System.currentTimeMillis()
    val totalWidth  = SLOT_W * SLOT_COUNT
    val slotMsFloat = (SLOT_MINS * 60_000).toFloat()

    fun msToX(ms: Long) = ((ms - startMs).toFloat() / slotMsFloat * SLOT_W.value).dp

    val focusProgramIdx = remember(programmes) {
        programmes.indexOfFirst { it.endTime > now }.coerceAtLeast(0)
    }

    if (programmes.isEmpty()) {
        EpgCell(
            title      = "",
            isPast     = false,
            isNow      = false,
            width      = totalWidth,
            focusReq   = firstItemFR,
            onFocused  = { onFocused(null) },
            onScrollTo = { onScrollTo(0) },
            onFocusUp  = onFocusUp,
            onPlay     = onPlay,
        )
        return
    }

    val firstVisible = programmes.first()
    val gridLeft     = maxOf(firstVisible.startTime, startMs)
    if (gridLeft > startMs) {
        Spacer(Modifier.width(msToX(gridLeft)).fillMaxHeight())
    }

    programmes.forEachIndexed { idx, prog ->
        val dispStart = maxOf(prog.startTime, startMs)
        val dispEnd   = minOf(prog.endTime, endMs)
        if (dispEnd <= dispStart) return@forEachIndexed

        if (idx > 0) {
            val prev    = programmes[idx - 1]
            val gapFrom = minOf(maxOf(prev.endTime, startMs), endMs)
            val gapTo   = dispStart
            if (gapTo > gapFrom) {
                Spacer(Modifier.width(msToX(gapTo) - msToX(gapFrom)).fillMaxHeight())
            }
        }

        val cellW    = msToX(dispEnd) - msToX(dispStart)
        val scrollPx = ((dispStart - startMs).toFloat() / slotMsFloat * slotWidthPx - 40f)
            .toInt().coerceAtLeast(0)

        EpgCell(
            title      = prog.title,
            isPast     = prog.endTime <= now,
            isNow      = prog.startTime <= now && prog.endTime > now,
            width      = cellW,
            focusReq   = if (isFirstRow && idx == focusProgramIdx) firstItemFR else null,
            onFocused  = { onFocused(prog) },
            onScrollTo = { onScrollTo(scrollPx) },
            onFocusUp  = if (isFirstRow) onFocusUp else null,
            onPlay     = onPlay,
        )
    }

    val lastEnd = minOf(programmes.last().endTime, endMs)
    if (lastEnd < endMs) {
        Spacer(Modifier.width(msToX(endMs) - msToX(lastEnd)).fillMaxHeight())
    }
}

@Composable
private fun EpgCell(
    title:     String,
    isPast:    Boolean,
    isNow:     Boolean,
    width:     Dp,
    focusReq:  FocusRequester?,
    onFocused: () -> Unit,
    onScrollTo: () -> Unit,
    onFocusUp: (() -> Unit)?,
    onPlay:    () -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }

    val cellBg = when {
        isFocused -> EpgFocusBorder.copy(alpha = 0.22f)
        isNow     -> EpgCellNow
        isPast    -> EpgCellBgPast
        else      -> EpgCellBg
    }
    val textColor = when {
        isNow && !isFocused -> EpgTextOnLight
        isFocused           -> EpgTextPrimary
        isPast              -> EpgTextSecond.copy(alpha = 0.45f)
        else                -> EpgTextPrimary.copy(alpha = 0.85f)
    }

    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .padding(horizontal = 2.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(cellBg)
            .then(
                if (isFocused)
                    Modifier.border(1.5.dp, EpgFocusBorder, RoundedCornerShape(5.dp))
                else if (!isNow)
                    Modifier.border(0.5.dp, EpgBorder, RoundedCornerShape(5.dp))
                else Modifier
            )
            .focusRequester(focusReq ?: fr)
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) { onFocused(); onScrollTo() }
            }
            .onKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (ev.key) {
                    Key.DirectionUp -> { onFocusUp?.invoke(); onFocusUp != null }
                    Key.Enter, Key.NumPadEnter, Key.DirectionCenter -> { onPlay(); true }
                    else -> false
                }
            }
            .focusable()
            .clickable(
                indication        = null,
                interactionSource = remember { MutableInteractionSource() },
            ) {
                if (isFocused) onPlay()
                else try { (focusReq ?: fr).requestFocus() } catch (_: Exception) {}
            }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (title.isNotEmpty()) {
            Text(
                text       = title,
                color      = textColor,
                fontSize   = 11.sp,
                fontWeight = if (isNow) FontWeight.SemiBold else FontWeight.Normal,
                maxLines   = 2,
                overflow   = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GlassProgramActionBar(
    group:     EpgChannelGroup,
    program:   ProgramEntity?,
    onSelect:  (streamUrl: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val hasMultiVariant  = group.variants.size > 1
    var qualityMenuIndex by remember { mutableIntStateOf(0) }
    val barFR            = remember { FocusRequester() }
    val qualityFRs       = remember(group.variants.size) { List(group.variants.size) { FocusRequester() } }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(80)
        try {
            if (hasMultiVariant) qualityFRs[0].requestFocus()
            else barFR.requestFocus()
        } catch (_: Exception) {}
    }

    BackHandler { onDismiss() }

    val now      = System.currentTimeMillis()
    val isNow    = program != null && now in program.startTime..program.endTime
    val timeLabel = program?.let { "${formatHm(it.startTime)} – ${formatHm(it.endTime)}" }

    Box(
        modifier         = Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        // Dim scrim — tap outside to dismiss
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                    onDismiss()
                }
        )
        // Action panel
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(EpgChannelBg)
                .focusRequester(barFR)
                .focusable()
                .onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (e.key) {
                        Key.DirectionLeft, Key.DirectionUp -> {
                            val newIdx = (qualityMenuIndex - 1 + group.variants.size) % group.variants.size
                            qualityMenuIndex = newIdx
                            try { qualityFRs.getOrNull(newIdx)?.requestFocus() } catch (_: Exception) {}
                            true
                        }
                        Key.DirectionRight, Key.DirectionDown -> {
                            val newIdx = (qualityMenuIndex + 1) % group.variants.size
                            qualityMenuIndex = newIdx
                            try { qualityFRs.getOrNull(newIdx)?.requestFocus() } catch (_: Exception) {}
                            true
                        }
                        Key.Enter, Key.NumPadEnter, Key.DirectionCenter -> {
                            onSelect(group.variants[qualityMenuIndex].streamUrl); true
                        }
                        Key.Back -> { onDismiss(); true }
                        else -> false
                    }
                }
                .padding(horizontal = 32.dp, vertical = 20.dp),
        ) {
            // Programme info
            Text(
                text       = program?.title?.takeIf { it.isNotBlank() && !it.startsWith("No Info") } ?: group.baseName,
                color      = EpgTextPrimary,
                fontSize   = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines   = 1,
                overflow   = TextOverflow.Ellipsis,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment     = Alignment.CenterVertically,
                modifier              = Modifier.padding(top = 3.dp),
            ) {
                if (isNow) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0xFFE53935))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) { Text("LIVE", fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, color = Color.White) }
                }
                if (timeLabel != null) {
                    Text(timeLabel, color = EpgTextSecond, fontSize = 12.sp)
                    Text("·", color = EpgTextSecond.copy(alpha = 0.4f), fontSize = 12.sp)
                }
                Text(group.baseName, color = EpgTextSecond, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(16.dp))
            // Quality buttons or single Watch Now
            if (hasMultiVariant) {
                Text(
                    text     = "Select quality",
                    color    = EpgTextSecond,
                    fontSize = 11.sp,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    group.variants.forEachIndexed { idx, variant ->
                        val tag       = channelQualityTag(variant.name) ?: variant.name
                        val isFocused = qualityMenuIndex == idx
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isFocused) EpgFocusBorder.copy(alpha = 0.25f) else EpgCellBg)
                                .border(1.5.dp, if (isFocused) EpgFocusBorder else EpgBorder, RoundedCornerShape(6.dp))
                                .focusRequester(qualityFRs[idx])
                                .onFocusChanged { if (it.isFocused) qualityMenuIndex = idx }
                                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                                    onSelect(variant.streamUrl)
                                }
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text       = tag,
                                color      = if (isFocused) EpgTextPrimary else EpgTextSecond,
                                fontSize   = 15.sp,
                                fontWeight = if (isFocused) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            } else {
                // Single variant — show Watch Now pill
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(EpgFocusBorder.copy(alpha = 0.25f))
                        .border(1.5.dp, EpgFocusBorder, RoundedCornerShape(6.dp))
                        .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                            onSelect(group.variants.first().streamUrl)
                        }
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text       = "Watch Now",
                        color      = EpgTextPrimary,
                        fontSize   = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
