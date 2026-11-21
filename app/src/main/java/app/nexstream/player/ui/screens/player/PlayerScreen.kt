package app.nexstream.player.ui.screens.player

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.focusable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.upstream.DefaultAllocator
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.nexstream.player.cast.CastDeviceSheet
import app.nexstream.player.cast.CastManager
import app.nexstream.player.cast.CastState
import app.nexstream.player.data.local.entity.EpisodeEntity
import app.nexstream.player.license.AppAccessState
import app.nexstream.player.service.NexStreamPlaybackService
import app.nexstream.player.subtitle.SubtitleLanguage
import app.nexstream.player.subtitle.SubtitleResult
import app.nexstream.player.ui.screens.series.SeriesViewModel
import app.nexstream.player.ui.screens.trial.TrialExpiredScreen
import app.nexstream.player.ui.theme.AspectRatio
import app.nexstream.player.ui.theme.AspectRatioType
import app.nexstream.player.ui.theme.getAspectRatioFlow
import app.nexstream.player.ui.theme.getAutoFrameRateFlow
import app.nexstream.player.ui.theme.getSmartBufferFlow
import app.nexstream.player.ui.theme.saveAspectRatio
import app.nexstream.player.ui.theme.LocalNexStreamTheme
import app.nexstream.player.ui.theme.LocalUiStyle
import app.nexstream.player.ui.theme.UiStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// D-pad zones: CONTROLS = bottom playback row, OPTIONS = options panel row, ICONS = cast row, SLIDER = progress bar
private enum class DpadZone { CONTROLS, OPTIONS, ICONS, SLIDER }
private enum class ErrorButton { GO_BACK, RETRY }

// ICONS zone sub-positions
private const val ICON_BACK = 0

private fun rebuildTimeshiftUrl(url: String, offsetMs: Long): String? {
    val re = Regex("""^(https?://.+?/timeshift/[^/]+/[^/]+/)(\d+)/(\d{4}-\d{2}-\d{2}):(\d{2})-(\d{2})/(.+)$""")
    val m = re.matchEntire(url) ?: return null
    val (base, durStr, date, hh, mm, rest) = m.destructured
    val origDur = durStr.toLong()
    val offsetMins = offsetMs / 60_000L
    val newDur = origDur - offsetMins
    if (newDur <= 0) return null
    val cal = java.util.Calendar.getInstance().apply {
        set(date.substring(0,4).toInt(), date.substring(5,7).toInt()-1, date.substring(8,10).toInt(), hh.toInt(), mm.toInt(), 0)
        add(java.util.Calendar.MINUTE, offsetMins.toInt())
    }
    val ny  = cal.get(java.util.Calendar.YEAR)
    val nmo = "%02d".format(cal.get(java.util.Calendar.MONTH) + 1)
    val nd  = "%02d".format(cal.get(java.util.Calendar.DAY_OF_MONTH))
    val nh  = "%02d".format(cal.get(java.util.Calendar.HOUR_OF_DAY))
    val nm  = "%02d".format(cal.get(java.util.Calendar.MINUTE))
    return "$base$newDur/$ny-$nmo-$nd:$nh-$nm/$rest"
}

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(UnstableApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    channelUrl: String,
    onBack: () -> Unit,
    movieId: String? = null,
    episodeId: String? = null,
    seriesId: String? = null,
    startPosition: Long = 0,
    onPlayNextEpisode: ((episode: EpisodeEntity) -> Unit)? = null,
    nowPlayingTitle: String? = null,
    nowPlayingSubtitle: String? = null,
    nowPlayingDescription: String? = null,
    catchupDuration: Long = 0L,
    handleBackInternally: Boolean = true,
    onPreviousChannel: (() -> Unit)? = null,
    onNextChannel: (() -> Unit)? = null,
    onOpenMultiScreen: (() -> Unit)? = null,
    profileId: String = "default",
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val scope   = rememberCoroutineScope()
    val context = LocalContext.current
    val isTv    = remember { context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK) }
    val nsTheme = LocalNexStreamTheme.current

    // ── PiP lifecycle ─────────────────────────────────────────────────────────
    val isInPipMode by app.nexstream.player.MainActivity.isInPipMode
    DisposableEffect(Unit) {
        app.nexstream.player.MainActivity.isPlayerActive.value = true
        onDispose { app.nexstream.player.MainActivity.isPlayerActive.value = false }
    }
    // Collected here; LaunchedEffect is below stopPlayback declaration
    val pipStopSignal by app.nexstream.player.MainActivity.stopPipSignal.collectAsState()

    // ── Player prefs ──────────────────────────────────────────────────────────
    val autoFrameRate    by context.getAutoFrameRateFlow().collectAsState(initial = true)
    val smartBuffer      by context.getSmartBufferFlow().collectAsState(initial = true)
    val licenceKey = remember {
        context.getSharedPreferences("nexstream_licence", android.content.Context.MODE_PRIVATE)
            .getString("licence_key", null)
    }
    val deviceId = remember {
        context.getSharedPreferences("nexstream_licence", android.content.Context.MODE_PRIVATE)
            .getString("stable_device_id", "unknown") ?: "unknown"
    }

    // ── ExoPlayer subtitle cues → sidebar ─────────────────────────────────────
    var subtitleCueLines by remember { mutableStateOf<List<String>>(emptyList()) }

    // ── Sleep timer ───────────────────────────────────────────────────────────
    var sleepTimerEndsAt      by remember { mutableLongStateOf(0L) }
    var sleepTimerDurationMs  by remember { mutableLongStateOf(0L) }
    var showSleepTimerDialog  by remember { mutableStateOf(false) }

    // ── Playback speed ────────────────────────────────────────────────────────
    var playbackSpeed         by remember { mutableStateOf(1.0f) }
    var showSpeedDialog       by remember { mutableStateOf(false) }

    // ── Subtitle delay ────────────────────────────────────────────────────────
    var subtitleDelayMs          by remember { mutableIntStateOf(0) }
    var showSubtitleDelayDialog  by remember { mutableStateOf(false) }

    // ── Stats overlay ─────────────────────────────────────────────────────────
    var showStats         by remember { mutableStateOf(false) }
    var videoCodecName    by remember { mutableStateOf<String?>(null) }

    var channelVariants    by remember { mutableStateOf<List<Triple<String, String, String>>>(emptyList()) }
    val activeTitleState   = remember { mutableStateOf(nowPlayingTitle) }
    val activeTitle        = activeTitleState.value
    var activeQualityIndex by remember { mutableStateOf(0) }
    val catchupSeekTarget  = remember { mutableStateOf(0L) }
    val catchupBaseOffset  = remember { mutableStateOf(0L) }  // ms offset from original URL start after last rebuild
    val catchupSeekJobRef  = remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var audioCodecName    by remember { mutableStateOf<String?>(null) }
    var bufferHealthMs    by remember { mutableLongStateOf(0L) }

    // ── Series: "Still Watching?" after 3 consecutive episodes ────────────────
    var episodesWatchedInRow    by remember(seriesId) { mutableIntStateOf(0) }
    var showStillWatchingDialog by remember { mutableStateOf(false) }

    var showMediaSheet  by remember { mutableStateOf(false) }
    var showControls             by remember { mutableStateOf(true) }
    var controlsInteractionTick by remember { mutableStateOf(0) }
    var isTrialExpired  by remember { mutableStateOf(false) }
    var subtitleAtTop   by remember { mutableStateOf(false) }

    // D-pad: CONTROLS row, OPTIONS panel, ICONS row, SLIDER
    var dpadZone         by remember { mutableStateOf(DpadZone.CONTROLS) }
    var iconIndex        by remember { mutableStateOf(ICON_BACK) }
    var centreIndex      by remember { mutableStateOf(0) }
    var showOptionsPanel by remember { mutableStateOf(false) }
    var optionsIndex     by remember { mutableIntStateOf(0) }

    val isAndroidTV  = remember { context.packageManager.hasSystemFeature("android.software.leanback") }
    val showAspectRatioButton = true

    // ── Casting (mobile only) ─────────────────────────────────────────────────
    val castManager = remember { CastManager(context) }
    DisposableEffect(Unit) { onDispose { castManager.destroy() } }
    val castState by castManager.castState.collectAsState()
    val isCasting by remember { derivedStateOf { castState is CastState.Active } }
    var showCastSheet       by remember { mutableStateOf(false) }
    var castIsPlaying       by remember { mutableStateOf(true) }
    var castPositionMs      by remember { mutableStateOf(0L) }
    var castEverConnected   by remember { mutableStateOf(false) }

    LaunchedEffect(showCastSheet) {
        if (showCastSheet) castManager.startDiscovery()
        else castManager.stopDiscovery()
    }

    val aspectRatioType = when {
        episodeId != null -> AspectRatioType.SERIES
        movieId != null   -> AspectRatioType.MOVIE
        else              -> AspectRatioType.TV
    }
    val savedAspectRatio by context.getAspectRatioFlow(aspectRatioType)
        .collectAsState(initial = when (aspectRatioType) {
            AspectRatioType.TV -> AspectRatio.FILL
            else               -> AspectRatio.FIT
        })

    var resizeMode              by remember { mutableStateOf(savedAspectRatio.exoPlayerValue) }
    var aspectRatioInitialised  by remember { mutableStateOf(false) }
    LaunchedEffect(savedAspectRatio) {
        if (!aspectRatioInitialised) { resizeMode = savedAspectRatio.exoPlayerValue; aspectRatioInitialised = true }
    }

    // Extra movie details for player overlay
    var moviePlot      by remember { mutableStateOf<String?>(null) }
    var movieCast      by remember { mutableStateOf<String?>(null) }
    var movieGenre     by remember { mutableStateOf<String?>(null) }
    var movieDirector  by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(movieId, episodeId) {
        moviePlot = null; movieCast = null; movieGenre = null; movieDirector = null
        if (movieId != null && movieId != "catchup") {
            val movieBase = viewModel.getMovieById(movieId)
            if (movieBase != null) {
                val movie = if (movieBase.plot.isNullOrBlank()) {
                    val rawId = movieId.removePrefix("${movieBase.playlistId}-")
                    runCatching { viewModel.getMovieDetails(movieBase.playlistId, rawId) }.getOrNull()
                        ?: movieBase
                } else movieBase
                moviePlot     = movie.plot
                movieCast     = movie.cast
                movieGenre    = movie.genre
                movieDirector = movie.director
            }
        }
    }

    var currentProgramme            by remember { mutableStateOf<String?>(null) }
    var currentProgrammeTime        by remember { mutableStateOf<String?>(null) }
    var currentProgrammeDescription by remember { mutableStateOf<String?>(null) }
    var nextProgramme               by remember { mutableStateOf<String?>(null) }
    // Incrementing this re-runs the EPG LaunchedEffects with a fresh currentTimeMillis() so
    // the Room query finds the next programme after the current one ends.
    var epgRefreshTick              by remember { mutableStateOf(0) }

    LaunchedEffect(channelUrl, epgRefreshTick) {
        if (movieId == null && episodeId == null) {
            viewModel.getCurrentProgrammeForUrl(channelUrl).collectLatest { programme ->
                if (programme != null) {
                    currentProgramme = programme.title
                    currentProgrammeDescription = programme.description
                    val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
                    currentProgrammeTime = "${timeFormat.format(Date(programme.startTime))} – ${timeFormat.format(Date(programme.endTime))}"
                    // Wait until this programme ends then re-query with current time
                    val remaining = programme.endTime - System.currentTimeMillis()
                    if (remaining > 0) delay(remaining + 2_000L)
                } else {
                    currentProgramme = null; currentProgrammeTime = null; currentProgrammeDescription = null
                    delay(60_000L) // no programme found — retry in a minute
                }
                epgRefreshTick++
            }
        }
    }

    LaunchedEffect(channelUrl, epgRefreshTick) {
        if (movieId == null && episodeId == null) {
            viewModel.getNextProgrammeForUrl(channelUrl).collectLatest { programme ->
                nextProgramme = programme?.title
            }
        }
    }

    DisposableEffect(Unit) {
        val window     = (context as? android.app.Activity)?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, it.decorView) }
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        onDispose { }
    }

    DisposableEffect(Unit) {
        val window = (context as? android.app.Activity)?.window
        window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    var player by remember { mutableStateOf<Player?>(null) }
    val stopPlayback = {
        if (isCasting) castManager.disconnect()
        player?.stop()
        if (!isAndroidTV) context.stopService(Intent(context, NexStreamPlaybackService::class.java))
    }

    BackHandler(enabled = handleBackInternally) {
        if (showControls) showControls = false
        else { stopPlayback(); onBack() }
    }

    // Stop playback when PiP stop action fires (X button on API 31+ or Stop button on older)
    LaunchedEffect(pipStopSignal) {
        if (pipStopSignal > 0) { stopPlayback(); onBack() }
    }

    // ── Content type flags ────────────────────────────────────────────────────
    val isCatchup = movieId == "catchup" || catchupDuration > 0L
    val isVod     = movieId != null && movieId != "catchup"

    // Restore last-watched position for catchup once the player is ready
    LaunchedEffect(player, channelUrl, isCatchup) {
        if (!isCatchup || player == null) return@LaunchedEffect
        val pos = viewModel.getCatchupResumePosition(channelUrl, profileId)
        if (pos > 0) player?.seekTo(pos)
    }

    // Resume movie/episode from last saved position when launched without an explicit start position.
    // Handles the case where a theme sync restarts the player with startPosition = 0.
    LaunchedEffect(player, movieId, episodeId) {
        if (player == null || startPosition > 0L) return@LaunchedEffect
        val resumePos = when {
            movieId != null && movieId != "catchup" -> viewModel.getMovieResumePosition(movieId, profileId)
            episodeId != null -> viewModel.getEpisodeResumePosition(episodeId, profileId)
            else -> return@LaunchedEffect
        }
        if (resumePos > 0L) player?.seekTo(resumePos)
    }

    // ── LoadControl builder ───────────────────────────────────────────────────
    fun buildLoadControl(): DefaultLoadControl {
        // Devices with ≤128 MB heap (e.g. Allwinner box) OOM on the default 64 KB chunk size.
        // Use 16 KB chunks so each allocation fits in the small free-heap gaps, and cap total
        // buffered bytes so ExoPlayer can't grow unchecked on constrained hardware.
        val constrained = Runtime.getRuntime().maxMemory() < 192L * 1024 * 1024
        val allocator   = DefaultAllocator(true, if (constrained) 16 * 1024 else 64 * 1024)
        return if (smartBuffer && (isCatchup || isVod)) {
            DefaultLoadControl.Builder()
                .setAllocator(allocator)
                .setTargetBufferBytes(if (constrained) 16 * 1024 * 1024 else DefaultLoadControl.DEFAULT_TARGET_BUFFER_BYTES)
                .setBufferDurationsMs(
                    30_000,  // minBuffer
                    60_000,  // maxBuffer — reduced from 120s; 2 min was causing memory pressure on low-RAM Fire Sticks
                    1_500,   // bufferForPlayback — start fast
                    5_000    // bufferAfterRebuffer
                )
                .setPrioritizeTimeOverSizeThresholds(true)
                .setBackBuffer(30_000, true)
                .build()
        } else {
            DefaultLoadControl.Builder()
                .setAllocator(allocator)
                .setTargetBufferBytes(if (constrained) 16 * 1024 * 1024 else DefaultLoadControl.DEFAULT_TARGET_BUFFER_BYTES)
                .setBufferDurationsMs(
                    15_000,  // minBuffer
                    60_000,  // maxBuffer
                    2_500,   // bufferForPlayback
                    5_000    // bufferAfterRebuffer
                )
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()
        }
    }

    // ── Android TV: build ExoPlayer directly ──────────────────────────────────
    if (isAndroidTV) {
        DisposableEffect(channelUrl, smartBuffer) {
            val renderersFactory = object : androidx.media3.exoplayer.DefaultRenderersFactory(context) {
                override fun buildVideoRenderers(
                    context: android.content.Context,
                    extensionRendererMode: Int,
                    mediaCodecSelector: androidx.media3.exoplayer.mediacodec.MediaCodecSelector,
                    enableDecoderFallback: Boolean,
                    eventHandler: android.os.Handler,
                    eventListener: androidx.media3.exoplayer.video.VideoRendererEventListener,
                    allowedJoiningTimeMs: Long,
                    out: ArrayList<androidx.media3.exoplayer.Renderer>
                ) {
                    out.add(androidx.media3.decoder.ffmpeg.ExperimentalFfmpegVideoRenderer(allowedJoiningTimeMs, eventHandler, eventListener, 50))
                    super.buildVideoRenderers(context, extensionRendererMode, mediaCodecSelector,
                        enableDecoderFallback, eventHandler, eventListener, allowedJoiningTimeMs, out)
                }

                override fun buildAudioSink(
                    context: android.content.Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean
                ): androidx.media3.exoplayer.audio.AudioSink {
                    // Downmix multichannel PCM to stereo so devices that lack 5.1/7.1
                    // AudioTrack support (e.g. Nokia Streaming Box) don't crash.
                    val downMixer = androidx.media3.common.audio.ChannelMixingAudioProcessor().apply {
                        // ChannelMixingAudioProcessor requires a matrix for EVERY channel count it
                        // encounters — including stereo. Missing matrices throw UnhandledAudioFormatException.
                        // Mono passthrough
                        putChannelMixingMatrix(androidx.media3.common.audio.ChannelMixingMatrix(
                            1, 1, floatArrayOf(1.000f)
                        ))
                        // Stereo passthrough
                        putChannelMixingMatrix(androidx.media3.common.audio.ChannelMixingMatrix(
                            2, 2, floatArrayOf(1.000f, 0.000f, 0.000f, 1.000f)
                        ))
                        // 3ch (L R C) → stereo
                        putChannelMixingMatrix(androidx.media3.common.audio.ChannelMixingMatrix(
                            3, 2, floatArrayOf(1.000f, 0.000f, 0.000f, 1.000f, 0.707f, 0.707f)
                        ))
                        // 4ch (L R Ls Rs) → stereo
                        putChannelMixingMatrix(androidx.media3.common.audio.ChannelMixingMatrix(
                            4, 2, floatArrayOf(1.000f, 0.000f, 0.000f, 1.000f, 0.707f, 0.000f, 0.000f, 0.707f)
                        ))
                        // 5ch (L R C Ls Rs) → stereo
                        putChannelMixingMatrix(androidx.media3.common.audio.ChannelMixingMatrix(
                            5, 2, floatArrayOf(1.000f, 0.000f, 0.000f, 1.000f, 0.707f, 0.707f, 0.707f, 0.000f, 0.000f, 0.707f)
                        ))
                        // 5.1 (FL FR FC LFE BL BR) → stereo using ITU-R BS.775 coefficients
                        putChannelMixingMatrix(androidx.media3.common.audio.ChannelMixingMatrix(
                            6, 2,
                            floatArrayOf(
                                1.000f, 0.000f,  // FL  → L, R
                                0.000f, 1.000f,  // FR  → L, R
                                0.707f, 0.707f,  // FC  → L, R
                                0.000f, 0.000f,  // LFE → L, R
                                0.707f, 0.000f,  // BL  → L, R
                                0.000f, 0.707f   // BR  → L, R
                            )
                        ))
                        // 7ch (L R C LFE Ls Rs Cs) → stereo
                        putChannelMixingMatrix(androidx.media3.common.audio.ChannelMixingMatrix(
                            7, 2,
                            floatArrayOf(1.000f, 0.000f, 0.000f, 1.000f, 0.707f, 0.707f, 0.000f, 0.000f, 0.707f, 0.000f, 0.000f, 0.707f, 0.354f, 0.354f)
                        ))
                        // 7.1 (FL FR FC LFE BL BR SL SR) → stereo
                        putChannelMixingMatrix(androidx.media3.common.audio.ChannelMixingMatrix(
                            8, 2,
                            floatArrayOf(
                                1.000f, 0.000f,  // FL  → L, R
                                0.000f, 1.000f,  // FR  → L, R
                                0.707f, 0.707f,  // FC  → L, R
                                0.000f, 0.000f,  // LFE → L, R
                                0.707f, 0.000f,  // BL  → L, R
                                0.000f, 0.707f,  // BR  → L, R
                                0.707f, 0.000f,  // SL  → L, R
                                0.000f, 0.707f   // SR  → L, R
                            )
                        ))
                    }
                    return androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                        .setAudioProcessors(arrayOf(downMixer))
                        .setEnableFloatOutput(enableFloatOutput)
                        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                        .build()
                }
            }
                .setExtensionRendererMode(androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
                .setEnableDecoderFallback(true)
            val trustAllCerts = arrayOf<javax.net.ssl.TrustManager>(
                object : javax.net.ssl.X509TrustManager {
                    override fun checkClientTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {}
                    override fun checkServerTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {}
                    override fun getAcceptedIssuers() = emptyArray<java.security.cert.X509Certificate>()
                }
            )
            val sslContext = javax.net.ssl.SSLContext.getInstance("TLS").also {
                it.init(null, trustAllCerts, java.security.SecureRandom())
            }
            val trustAllOkHttp = okhttp3.OkHttpClient.Builder()
                .sslSocketFactory(sslContext.socketFactory, trustAllCerts[0] as javax.net.ssl.X509TrustManager)
                .hostnameVerifier { _, _ -> true }
                .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
                .proxy(java.net.Proxy.NO_PROXY)
                .build()
            val httpDataSourceFactory = androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(trustAllOkHttp)
            val dataSourceFactory = androidx.media3.datasource.DefaultDataSource.Factory(context, httpDataSourceFactory)
            val mediaSourceFactory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(dataSourceFactory)

            val exoPlayer = ExoPlayer.Builder(context, renderersFactory)
                .setMediaSourceFactory(mediaSourceFactory)
                .setLoadControl(buildLoadControl())
                .setAudioAttributes(
                    androidx.media3.common.AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                        .setAllowedCapturePolicy(C.ALLOW_CAPTURE_BY_NONE)
                        .build(),
                    true
                )
                .setHandleAudioBecomingNoisy(true)
                .setWakeMode(C.WAKE_MODE_LOCAL)
                .setSeekBackIncrementMs(10_000L)
                .setSeekForwardIncrementMs(10_000L)
                .setTrackSelector(
                    androidx.media3.exoplayer.trackselection.DefaultTrackSelector(context).apply {
                        setParameters(
                            buildUponParameters()
                                .setPreferredAudioLanguage("en")
                                .setTunnelingEnabled(false)
                                .setMaxAudioChannelCount(2)
                                .build()
                        )
                    }
                )
                .build()

            // ── Auto frame rate (Android 11+, compatible displays) ────────────
            if (autoFrameRate && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                exoPlayer.setVideoFrameMetadataListener { _, _, _, _ -> }
            }

            // Disable subtitles by default
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()

            // Auto-select first supported audio track on STATE_READY
            exoPlayer.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    android.util.Log.d("nexPlayer", "ExoPlayer direct listener state: $playbackState")
                    if (playbackState == Player.STATE_READY) {
                        val tracks = exoPlayer.currentTracks
                        for (i in 0 until tracks.groups.size) {
                            val group = tracks.groups[i]
                            when (group.type) {
                                C.TRACK_TYPE_VIDEO -> {
                                    for (j in 0 until group.length) {
                                        val format = group.getTrackFormat(j)
                                        android.util.Log.d("nexTrack",
                                            "Video $i/$j: mime=${format.sampleMimeType} " +
                                                    "${format.width}x${format.height} " +
                                                    "supported=${group.isTrackSupported(j)} " +
                                                    "selected=${group.isTrackSelected(j)}")
                                    }
                                }
                                C.TRACK_TYPE_AUDIO -> {
                                    for (j in 0 until group.length) {
                                        val format = group.getTrackFormat(j)
                                        android.util.Log.d("nexTrack",
                                            "Audio $i/$j: mime=${format.sampleMimeType} " +
                                                    "ch=${format.channelCount} sr=${format.sampleRate} " +
                                                    "supported=${group.isTrackSupported(j)} " +
                                                    "selected=${group.isTrackSelected(j)}")
                                    }
                                }
                            }
                        }
                        val anyAudioSelected = (0 until tracks.groups.size).any { i ->
                            val g = tracks.groups[i]
                            g.type == C.TRACK_TYPE_AUDIO && (0 until g.length).any { j -> g.isTrackSelected(j) }
                        }
                        if (!anyAudioSelected) {
                            for (i in 0 until tracks.groups.size) {
                                val group = tracks.groups[i]
                                if (group.type == C.TRACK_TYPE_AUDIO) {
                                    for (j in 0 until group.length) {
                                        if (group.isTrackSupported(j)) {
                                            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                                .buildUpon()
                                                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, j))
                                                .build()
                                            android.util.Log.d("nexTrack", "Auto-selected track $j in group $i")
                                            return
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            })

            // Reconnect on audio PTS discontinuity — IPTV streams occasionally reset timestamps
            // by hours. Media3 handles UnexpectedDiscontinuityException non-fatally (logs only),
            // so onPlayerError never fires, the video renderer tries to catch up, and the picture
            // freezes. We intercept via AnalyticsListener and force a clean reconnect.
            if (!isCatchup && !isVod) {
                exoPlayer.addAnalyticsListener(object : AnalyticsListener {
                    override fun onAudioSinkError(
                        eventTime: AnalyticsListener.EventTime,
                        audioSinkError: Exception
                    ) {
                        if (audioSinkError is androidx.media3.exoplayer.audio.AudioSink.UnexpectedDiscontinuityException) {
                            android.util.Log.d("nexPlayer", "PTS discontinuity on live stream — reconnecting")
                            scope.launch {
                                delay(500L)
                                exoPlayer.seekToDefaultPosition()
                                exoPlayer.prepare()
                                exoPlayer.play()
                            }
                        }
                    }
                })
            }

            val mediaItem = MediaItem.Builder().setUri(channelUrl)
                .setMediaMetadata(
                    androidx.media3.common.MediaMetadata.Builder()
                        .setTitle(nowPlayingTitle)
                        .setSubtitle(nowPlayingSubtitle)
                        .build()
                ).build()
            exoPlayer.setMediaItem(mediaItem)
            exoPlayer.prepare()
            if (startPosition > 0) exoPlayer.seekTo(startPosition)
            exoPlayer.playWhenReady = true
            player = exoPlayer

            onDispose {
                if (movieId != null && movieId != "catchup") {
                    val pos = exoPlayer.currentPosition; val dur = exoPlayer.duration
                    if (dur > 0 && pos < dur - 120_000) viewModel.savePlaybackPositionSync(movieId, pos, dur, profileId)
                }
                if (episodeId != null) {
                    val pos = exoPlayer.currentPosition; val dur = exoPlayer.duration
                    if (dur > 0 && pos < dur - 120_000) viewModel.saveEpisodePositionSync(episodeId, pos, dur, seriesId, profileId)
                }
                if (isCatchup) {
                    val pos = exoPlayer.currentPosition; val dur = exoPlayer.duration
                    if (dur > 0 && pos < dur - 30_000) viewModel.saveCatchupPositionSync(channelUrl, pos, dur, profileId)
                }
                exoPlayer.release(); player = null
            }
        }
    } else {
        // ── Mobile: MediaController via NexStreamPlaybackService ─────────────
        DisposableEffect(channelUrl) {
            val intent = Intent(context, NexStreamPlaybackService::class.java).apply {
                putExtra(NexStreamPlaybackService.EXTRA_URL, channelUrl)
                putExtra(NexStreamPlaybackService.EXTRA_TITLE, nowPlayingTitle)
                putExtra(NexStreamPlaybackService.EXTRA_SUBTITLE, nowPlayingSubtitle)
                putExtra(NexStreamPlaybackService.EXTRA_POSITION, startPosition)
                putExtra("EXTRA_AUTO_FRAME_RATE", autoFrameRate)
                putExtra("EXTRA_SMART_BUFFER", smartBuffer)
                putExtra("EXTRA_IS_CATCHUP", isCatchup)
                putExtra("EXTRA_IS_VOD", isVod)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
            else context.startService(intent)
            val sessionToken     = SessionToken(context, android.content.ComponentName(context, NexStreamPlaybackService::class.java))
            val controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()
            controllerFuture.addListener({
                try { player = controllerFuture.get() }
                catch (e: Exception) { android.util.Log.e("PlayerScreen", "Controller connection failed", e) }
            }, com.google.common.util.concurrent.MoreExecutors.directExecutor())
            onDispose {
                val ctrl = player
                if (ctrl != null) {
                    if (movieId != null && movieId != "catchup") { val pos = ctrl.currentPosition; val dur = ctrl.duration; if (dur > 0 && pos < dur - 120_000) viewModel.savePlaybackPositionSync(movieId, pos, dur, profileId) }
                    if (episodeId != null) { val pos = ctrl.currentPosition; val dur = ctrl.duration; if (dur > 0 && pos < dur - 120_000) viewModel.saveEpisodePositionSync(episodeId, pos, dur, seriesId, profileId) }
                    if (isCatchup) { val pos = ctrl.currentPosition; val dur = ctrl.duration; if (dur > 0 && pos < dur - 30_000) viewModel.saveCatchupPositionSync(channelUrl, pos, dur, profileId) }
                }
                MediaController.releaseFuture(controllerFuture); player = null
                context.stopService(Intent(context, NexStreamPlaybackService::class.java))
            }
        }
    }

    // Stable ref so onCues (inside DisposableEffect) always reads the latest delay value
    val subtitleDelayRef = rememberUpdatedState(subtitleDelayMs)

    // ── Playback state ────────────────────────────────────────────────────────
    var isPlaying          by remember { mutableStateOf(true) }
    var isBuffering        by remember { mutableStateOf(false) }
    var videoWidth         by remember { mutableIntStateOf(0) }
    var videoHeight        by remember { mutableIntStateOf(0) }
    var videoBitrateKbps   by remember { mutableIntStateOf(0) }
    var hasError           by remember { mutableStateOf(false) }
    var errorMessage       by remember { mutableStateOf("") }
    var errorFocusedButton by remember { mutableStateOf(ErrorButton.RETRY) }
    var autoRetryCount     by remember { mutableStateOf(0) }
    val maxAutoRetries = if (isCatchup || isVod) 3 else 8
    var errorPosition      by remember { mutableStateOf(0L) }
    var showNextEpisodePrompt    by remember { mutableStateOf(false) }
    var nextEpisodeDismissed     by remember { mutableStateOf(false) }
    var nextEpisodeAvailable     by remember { mutableStateOf<EpisodeEntity?>(null) }
    var previousEpisodeAvailable by remember { mutableStateOf<EpisodeEntity?>(null) }
    var shouldAutoPlayNext       by remember { mutableStateOf(false) }

    val videoQualityLabel: String? = remember(videoWidth, videoHeight, videoBitrateKbps) {
        if (videoWidth <= 0) return@remember null
        val res = when {
            videoHeight >= 2160 -> "4K"
            videoHeight >= 1080 -> "1080p"
            videoHeight >= 720  -> "720p"
            videoHeight >= 576  -> "576p"
            videoHeight >= 480  -> "480p"
            else -> "${videoHeight}p"
        }
        if (videoBitrateKbps > 0) {
            val mb = videoBitrateKbps / 1000f
            "$res • ${"%.1f".format(mb)} Mbps"
        } else res
    }

    DisposableEffect(player) {
        val p = player ?: return@DisposableEffect onDispose { }
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) { hasError = false }
                if (playbackState == Player.STATE_ENDED) {
                    if (movieId != null && movieId != "catchup") {
                        viewModel.clearPlaybackPosition(movieId, profileId)
                        scope.launch { delay(800L); onBack() }
                    }
                    if (episodeId != null) {
                        viewModel.clearEpisodePosition(episodeId, profileId)
                        if (nextEpisodeAvailable != null) shouldAutoPlayNext = true
                        else scope.launch { delay(800L); onBack() }
                    }
                    if (isCatchup) {
                        val effectivePos = catchupBaseOffset.value + p.currentPosition
                        val effectiveDur = catchupDuration.takeIf { it > 0L } ?: Long.MAX_VALUE
                        val newUrl = if (effectivePos < effectiveDur - 30_000L)
                            rebuildTimeshiftUrl(channelUrl, effectivePos) else null
                        if (newUrl != null) {
                            catchupBaseOffset.value = effectivePos
                            catchupSeekTarget.value = effectivePos
                            scope.launch { delay(800L); p.setMediaItem(MediaItem.Builder().setUri(newUrl).setMediaMetadata(p.currentMediaItem?.mediaMetadata ?: androidx.media3.common.MediaMetadata.EMPTY).build()); p.prepare(); p.play() }
                        } else {
                            viewModel.clearCatchupPosition(channelUrl, profileId)
                        }
                    }
                    // IPTV server closed the connection — reconnect automatically
                    if (!isCatchup && !isVod) {
                        android.util.Log.d("nexPlayer", "Live stream ended (server EOF) — reconnecting in 2s")
                        scope.launch {
                            delay(2_000L)
                            p.seekToDefaultPosition()
                            p.prepare()
                            p.play()
                        }
                    }
                }
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                android.util.Log.e("nexPlayer", "Player error: ${error.message} cause=${error.cause?.message}")

                // BehindLiveWindowException: re-prepare from current position
                if (error.cause?.javaClass?.simpleName == "BehindLiveWindowException") {
                    android.util.Log.d("nexPlayer", "BehindLiveWindowException — re-preparing")
                    val position = p.currentPosition
                    p.prepare()
                    p.seekTo(position)
                    return
                }

                if (autoRetryCount < maxAutoRetries) {
                    autoRetryCount++
                    val catchupEffectivePos = if (isCatchup) catchupBaseOffset.value + (p.currentPosition.takeIf { it > 0L } ?: 0L) else null
                    val savedPos = when {
                        isCatchup -> (catchupEffectivePos ?: 0L).takeIf { it > 0L } ?: catchupSeekTarget.value.takeIf { it > 0L }
                        isVod -> p.currentPosition.takeIf { it > 0L }
                        else -> null
                    }
                    android.util.Log.d("PlayerScreen", "Auto-retry $autoRetryCount/$maxAutoRetries after error: ${error.message}")
                    scope.launch {
                        val delay = if (autoRetryCount <= 3) 1500L * autoRetryCount else 10_000L
                        kotlinx.coroutines.delay(delay)
                        val newUrl = if (isCatchup && savedPos != null) rebuildTimeshiftUrl(channelUrl, savedPos) else null
                        if (newUrl != null) {
                            catchupBaseOffset.value = savedPos!!
                            p.setMediaItem(MediaItem.Builder().setUri(newUrl).setMediaMetadata(p.currentMediaItem?.mediaMetadata ?: androidx.media3.common.MediaMetadata.EMPTY).build())
                        } else if (!isCatchup && !isVod) {
                            p.seekToDefaultPosition()
                        }
                        p.prepare()
                        if (savedPos != null && newUrl == null) p.seekTo(savedPos)
                        p.play()
                    }
                } else {
                    if (isCatchup || isVod) errorPosition = p.currentPosition.takeIf { it > 0L } ?: 0L
                    hasError = true; errorFocusedButton = ErrorButton.RETRY
                    errorMessage = error.message ?: "Playback error occurred"
                }
            }
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing; if (playing) autoRetryCount = 0 }
            @androidx.annotation.OptIn(UnstableApi::class)
            override fun onCues(cueGroup: CueGroup) {
                val lines = cueGroup.cues.mapNotNull { it.text?.toString() }.filter { it.isNotBlank() }
                val delayMs = subtitleDelayRef.value.toLong()
                if (delayMs <= 0L) {
                    subtitleCueLines = lines
                } else {
                    scope.launch { delay(delayMs); subtitleCueLines = lines }
                }
            }
            override fun onVideoSizeChanged(size: androidx.media3.common.VideoSize) {
                if (size.width > 0) {
                    videoWidth = size.width
                    videoHeight = size.height
                    val br = (p as? ExoPlayer)?.videoFormat?.bitrate ?: -1
                    if (br > 0) videoBitrateKbps = br / 1000
                }
            }
        }
        p.addListener(listener)
        onDispose { p.removeListener(listener) }
    }

    // Poll video format for adaptive bitrate changes (every 4s while playing)
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            val br = (player as? ExoPlayer)?.videoFormat?.bitrate ?: -1
            if (br > 0) videoBitrateKbps = br / 1000
            kotlinx.coroutines.delay(4_000L)
        }
    }

    // Buffering watchdog: reconnect if stuck — 30s for live TV, 60s for VOD, 5s for catchup-after-seek
    LaunchedEffect(isBuffering) {
        if (!isBuffering || hasError) return@LaunchedEffect
        val timeout = when {
            isCatchup && catchupSeekTarget.value > 0L -> 5_000L
            isCatchup || isVod -> 60_000L
            else -> 30_000L
        }
        kotlinx.coroutines.delay(timeout)
        android.util.Log.d("nexPlayer", "Buffering watchdog: reconnecting after ${timeout / 1000}s stall (live=${!isCatchup && !isVod})")
        player?.let { p ->
            val catchupEffectivePos = if (isCatchup) catchupBaseOffset.value + (p.currentPosition.takeIf { it >= 0L } ?: 0L) else null
            val savedPos = when {
                isCatchup -> (catchupEffectivePos ?: 0L).takeIf { it > 0L } ?: catchupSeekTarget.value.takeIf { it > 0L }
                isVod -> p.currentPosition.takeIf { it > 0L }
                else -> null
            }
            val newUrl = if (isCatchup && savedPos != null) rebuildTimeshiftUrl(channelUrl, savedPos) else null
            if (newUrl != null) {
                catchupBaseOffset.value = savedPos!!
                p.setMediaItem(MediaItem.Builder().setUri(newUrl).setMediaMetadata(p.currentMediaItem?.mediaMetadata ?: androidx.media3.common.MediaMetadata.EMPTY).build())
            } else if (!isCatchup && !isVod) {
                p.seekToDefaultPosition()
            }
            p.prepare()
            if (savedPos != null && newUrl == null) p.seekTo(savedPos)
            p.play()
        }
    }

    // ── Series / next episode ─────────────────────────────────────────────────
    val seriesViewModel: SeriesViewModel = hiltViewModel()
    val nextEpisodeRef  = remember { mutableStateOf<EpisodeEntity?>(null) }
    val onPlayNextRef   = remember { mutableStateOf<((EpisodeEntity) -> Unit)?>(null) }
    LaunchedEffect(nextEpisodeAvailable) { nextEpisodeRef.value = nextEpisodeAvailable }
    LaunchedEffect(onPlayNextEpisode) { onPlayNextRef.value = onPlayNextEpisode }

    val forwardingPlayer = remember(player) {
        val p = player ?: return@remember null
        object : androidx.media3.common.ForwardingPlayer(p) {
            override fun hasNextMediaItem() = nextEpisodeRef.value != null
            override fun seekToNextMediaItem() { nextEpisodeRef.value?.let { onPlayNextRef.value?.invoke(it) } }
            override fun seekToNext() { nextEpisodeRef.value?.let { onPlayNextRef.value?.invoke(it) } }
        }
    }

    // Track video aspect ratio so Compose can size the player view directly for FIT mode.
    // AspectRatioFrameLayout doesn't reliably resize the hardware video surface on Android TV.
    var videoAspectRatio by remember { mutableStateOf(16f / 9f) }
    DisposableEffect(forwardingPlayer) {
        val fp = forwardingPlayer ?: return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                val w = videoSize.width; val h = videoSize.height
                if (w > 0 && h > 0) videoAspectRatio = w.toFloat() * videoSize.pixelWidthHeightRatio / h
            }
        }
        fp.addListener(listener)
        fp.videoSize.also { vs ->
            if (vs.width > 0 && vs.height > 0)
                videoAspectRatio = vs.width.toFloat() * vs.pixelWidthHeightRatio / vs.height
        }
        onDispose { fp.removeListener(listener) }
    }

    // ── Auto-save position ────────────────────────────────────────────────────
    LaunchedEffect(movieId, player) {
        if (movieId != null && movieId != "catchup" && player != null) {
            while (true) {
                kotlinx.coroutines.delay(5000)
                if (!hasError) { val pos = player?.currentPosition ?: 0L; val dur = player?.duration ?: 0L; if (dur > 0 && pos > 0 && pos < dur - 120_000) viewModel.savePlaybackPosition(movieId, pos, profileId, dur) }
            }
        }
    }
    LaunchedEffect(episodeId, player) {
        if (episodeId != null && player != null) {
            while (true) {
                kotlinx.coroutines.delay(5000)
                if (!hasError) { val pos = player?.currentPosition ?: 0L; val dur = player?.duration ?: 0L; if (dur > 0 && pos > 0 && pos < dur - 120_000) viewModel.saveEpisodePosition(episodeId, pos, profileId, seriesId, dur) }
            }
        }
    }
    LaunchedEffect(episodeId) { nextEpisodeDismissed = false; showNextEpisodePrompt = false }
    LaunchedEffect(shouldAutoPlayNext) {
        if (shouldAutoPlayNext && nextEpisodeAvailable != null) { shouldAutoPlayNext = false; showNextEpisodePrompt = false; onPlayNextEpisode?.invoke(nextEpisodeAvailable!!) }
    }
    LaunchedEffect(episodeId, seriesId, player) {
        if (episodeId != null && seriesId != null && player != null) {
            val allEpisodes    = seriesViewModel.repository.getEpisodesForSeries(seriesId).first().sortedWith(compareBy({ it.seasonNum }, { it.episodeNum }))
            val currentIndex   = allEpisodes.indexOfFirst { it.id == episodeId }
            nextEpisodeAvailable     = if (currentIndex >= 0 && currentIndex < allEpisodes.size - 1) allEpisodes[currentIndex + 1] else null
            previousEpisodeAvailable = if (currentIndex > 0) allEpisodes[currentIndex - 1] else null
            while (true) {
                kotlinx.coroutines.delay(5000)
                val dur = player?.duration ?: 0L; val pos = player?.currentPosition ?: 0L
                if (dur > 0 && (dur - pos) <= 30_000 && !showNextEpisodePrompt && !nextEpisodeDismissed && nextEpisodeAvailable != null) showNextEpisodePrompt = true
            }
        }
    }

    LaunchedEffect(Unit) {
        val state = viewModel.trialManager.checkAccessState(viewModel.trialManager.getDeviceId())
        if (state == AppAccessState.TRIAL_EXPIRED) { player?.pause(); isTrialExpired = true }
    }

    // ── Sleep timer countdown ─────────────────────────────────────────────────
    LaunchedEffect(sleepTimerEndsAt) {
        if (sleepTimerEndsAt <= 0L) return@LaunchedEffect
        while (true) {
            delay(5_000L)
            if (System.currentTimeMillis() >= sleepTimerEndsAt) {
                stopPlayback(); onBack(); break
            }
        }
    }

    // ── Playback speed apply ──────────────────────────────────────────────────
    LaunchedEffect(playbackSpeed, player) {
        player?.setPlaybackParameters(PlaybackParameters(playbackSpeed))
    }

    // ── Series "Still Watching?" after 3 consecutive episodes ─────────────────
    LaunchedEffect(episodeId, seriesId) {
        if (episodeId != null && seriesId != null) {
            episodesWatchedInRow++
            if (episodesWatchedInRow > 3) {
                player?.pause()
                showStillWatchingDialog = true
                episodesWatchedInRow = 0
            }
        }
    }

    // ── Stats overlay polling ─────────────────────────────────────────────────
    LaunchedEffect(showStats) {
        while (showStats) {
            val exo = player as? ExoPlayer
            exo?.videoFormat?.sampleMimeType?.substringAfterLast('/')?.uppercase()?.let { videoCodecName = it }
            exo?.audioFormat?.sampleMimeType?.substringAfterLast('/')?.uppercase()?.let { audioCodecName = it }
            bufferHealthMs = ((player?.bufferedPosition ?: 0L) - (player?.currentPosition ?: 0L)).coerceAtLeast(0L)
            delay(1_000L)
        }
    }

    // ── Cast connect/disconnect side-effects ──────────────────────────────────
    LaunchedEffect(isCasting) {
        if (isCasting) {
            castEverConnected = true
            castPositionMs = player?.currentPosition ?: 0L
            castIsPlaying = true
            player?.pause()
        } else if (castEverConnected) {
            player?.play()
        }
    }
    // Poll Chromecast position when casting
    LaunchedEffect(isCasting) {
        if (!isCasting) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(1000)
            val remote = castManager.getApproximatePositionMs()
            if (remote > 0L) castPositionMs = remote
            else if (castIsPlaying) castPositionMs += 1000L
        }
    }

    // Effective playing state: uses cast state when casting, local player state otherwise
    val effectiveIsPlaying by remember { derivedStateOf { if (isCasting) castIsPlaying else isPlaying } }

    // ── D-pad & controls state ────────────────────────────────────────────────
    LaunchedEffect(showControls) {
        if (showControls) { dpadZone = DpadZone.CONTROLS }
        if (!showControls) showOptionsPanel = false
    }
    LaunchedEffect(showControls, effectiveIsPlaying, controlsInteractionTick) {
        if (showControls && effectiveIsPlaying) { kotlinx.coroutines.delay(5000); showControls = false }
    }

    val hasScrubbing = (movieId != null) || episodeId != null
    val hasNext by remember { derivedStateOf { episodeId != null && nextEpisodeAvailable != null } }
    val hasPrev by remember { derivedStateOf { episodeId != null && previousEpisodeAvailable != null } }
    val isLiveTV = movieId == null && episodeId == null
    val hasChannelPrev = isLiveTV && onPreviousChannel != null

    LaunchedEffect(channelUrl) {
        if (isLiveTV) {
            channelVariants = viewModel.getChannelVariants(channelUrl)
            activeQualityIndex = channelVariants.indexOfFirst { it.second == channelUrl }.coerceAtLeast(0)
        }
    }
    val hasChannelNext = isLiveTV && onNextChannel != null

    fun cycleQuality() {
        if (channelVariants.isEmpty()) return
        val newIdx = (activeQualityIndex + 1) % channelVariants.size
        activeQualityIndex = newIdx
        val (_, newUrl, fullName) = channelVariants[newIdx]
        activeTitleState.value = fullName
        val newItem = MediaItem.Builder().setUri(newUrl)
            .setMediaMetadata(
                androidx.media3.common.MediaMetadata.Builder()
                    .setTitle(fullName)
                    .setSubtitle(nowPlayingSubtitle)
                    .build()
            ).build()
        player?.setMediaItem(newItem)
        player?.prepare()
        player?.play()
    }

    // Rebuild timeshift URL at the given offset and restart — avoids HTTP byte-range seek hang
    fun performCatchupSeek(offsetMs: Long) {
        catchupSeekJobRef.value?.cancel()
        catchupSeekJobRef.value = null
        val clamped = offsetMs.coerceIn(0L, catchupDuration.takeIf { it > 0L } ?: Long.MAX_VALUE)
        catchupSeekTarget.value = clamped
        val newUrl = rebuildTimeshiftUrl(channelUrl, clamped)
        if (newUrl != null) {
            catchupBaseOffset.value = clamped
            player?.setMediaItem(
                MediaItem.Builder().setUri(newUrl)
                    .setMediaMetadata(
                        androidx.media3.common.MediaMetadata.Builder()
                            .setTitle(nowPlayingTitle).setSubtitle(nowPlayingSubtitle).build()
                    ).build()
            )
            player?.prepare(); player?.play()
        } else {
            player?.seekTo((clamped - catchupBaseOffset.value).coerceAtLeast(0L))
        }
    }

    // Debounced seek: updates the visual position immediately but waits 1s before rebuilding URL
    fun scheduleCatchupSeek(offsetMs: Long) {
        catchupSeekTarget.value = offsetMs
        catchupSeekJobRef.value?.cancel()
        catchupSeekJobRef.value = scope.launch {
            kotlinx.coroutines.delay(1_000L)
            performCatchupSeek(offsetMs)
        }
    }

    // Options panel button list — secondary controls accessed via the ↑ options button
    val optionsButtons by remember { derivedStateOf {
        buildList {
            if (!(isLiveTV || movieId == "catchup")) add("subtitles")
            if (hasScrubbing) add("speed")
            if (hasScrubbing) add("resync_av")
            if (showAspectRatioButton) add("aspect")
            if (subtitleCueLines.isNotEmpty()) add("sub_pos")
            if (subtitleCueLines.isNotEmpty()) add("sub_delay")
        }
    }}

    // Centre control button list — order matches visual render order (left → right)
    val centreButtons by remember { derivedStateOf {
        buildList {
            add("back")
            if (episodeId != null) add("prev")
            if (hasScrubbing) add("rewind")
            if (hasChannelPrev) add("ch_prev")
            add("playpause")
            if (hasChannelNext) add("ch_next")
            if (hasScrubbing) add("forward")
            if (episodeId != null) add("next")
            if (isLiveTV || isCatchup) add("sleep")
            if (isLiveTV && channelVariants.size > 1) add("quality")
            if (onOpenMultiScreen != null) add("multi_screen")
            if (optionsButtons.isNotEmpty()) add("options")
        }
    }}
    LaunchedEffect(showControls) {
        if (showControls) centreIndex = centreButtons.indexOf("playpause").coerceAtLeast(0)
    }
    LaunchedEffect(centreButtons) {
        centreIndex = centreIndex.coerceIn(0, (centreButtons.size - 1).coerceAtLeast(0))
    }
    LaunchedEffect(optionsButtons) {
        if (optionsButtons.isEmpty()) showOptionsPanel = false
        optionsIndex = optionsIndex.coerceIn(0, (optionsButtons.size - 1).coerceAtLeast(0))
    }

    // Icon row: cast (phone-only)
    val iconButtons by remember(isAndroidTV) {
        derivedStateOf {
            buildList {
                if (!isAndroidTV) add("cast")
            }
        }
    }
    val iconMax by remember { derivedStateOf { (iconButtons.size - 1).coerceAtLeast(0) } }
    LaunchedEffect(iconButtons) { iconIndex = iconIndex.coerceIn(0, iconMax) }

    // Slider
    var sliderPosition    by remember { mutableStateOf(0f) }
    var isDragging        by remember { mutableStateOf(false) }
    val sliderFocusRequester = remember { FocusRequester() }

    // Stable refs for key handler
    val currentDpadZone        by rememberUpdatedState(dpadZone)
    val currentIconIndex       by rememberUpdatedState(iconIndex)
    val currentCentreIndex     by rememberUpdatedState(centreIndex)
    val currentCentreButtons   by rememberUpdatedState(centreButtons)
    val currentIconButtons     by rememberUpdatedState(iconButtons)
    val currentOptionsButtons  by rememberUpdatedState(optionsButtons)
    val currentOptionsIndex    by rememberUpdatedState(optionsIndex)
    val currentNextEpisode     by rememberUpdatedState(nextEpisodeAvailable)
    val currentResizeMode      by rememberUpdatedState(resizeMode)

    // ── Activate focused control ──────────────────────────────────────────────
    val activateFocusedButtonRef = remember { mutableStateOf<() -> Unit>({}) }
    activateFocusedButtonRef.value = {
        when (currentDpadZone) {
            DpadZone.OPTIONS -> when (currentOptionsButtons.getOrNull(currentOptionsIndex)) {
                "subtitles" -> showMediaSheet = true
                "speed"     -> showSpeedDialog = true
                "resync_av" -> { val p = player; p?.seekTo(p.currentPosition) }
                "aspect"    -> {
                    val newResizeMode = when (currentResizeMode) {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        AspectRatioFrameLayout.RESIZE_MODE_FIT  -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        else                                    -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    }
                    resizeMode = newResizeMode
                    val newAspectRatio = when (newResizeMode) {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT  -> AspectRatio.FIT
                        AspectRatioFrameLayout.RESIZE_MODE_FILL -> AspectRatio.FILL
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatio.ZOOM
                        else                                    -> AspectRatio.FIT
                    }
                    scope.launch { context.saveAspectRatio(aspectRatioType, newAspectRatio) }
                }
                "sub_pos"   -> subtitleAtTop = !subtitleAtTop
                "sub_delay" -> showSubtitleDelayDialog = true
                else -> Unit
            }
            DpadZone.ICONS -> when (currentIconButtons.getOrNull(currentIconIndex)) {
                "cast"      -> showCastSheet = true
                else -> Unit
            }
            DpadZone.CONTROLS -> when (currentCentreButtons.getOrNull(currentCentreIndex)) {
                "back"      -> { stopPlayback(); onBack() }
                "ch_prev"   -> { onPreviousChannel?.invoke() }
                "prev"      -> { previousEpisodeAvailable?.let { onPlayNextEpisode?.invoke(it) } }
                "rewind"    -> if (isCasting) {
                    val np = (castPositionMs - 60_000L).coerceAtLeast(0L)
                    castPositionMs = np; castManager.seekTo(np)
                } else if (isCatchup) {
                    val ep = catchupBaseOffset.value + (player?.currentPosition ?: 0L)
                    performCatchupSeek((ep - 60_000L).coerceAtLeast(0L))
                } else player?.seekBack()
                "playpause" -> if (isCasting) {
                    if (castIsPlaying) { castManager.pause(); castIsPlaying = false }
                    else { castManager.play(); castIsPlaying = true }
                } else {
                    if (player?.isPlaying == true) player?.pause() else player?.play()
                }
                "forward"   -> if (isCasting) {
                    val dur = player?.duration ?: Long.MAX_VALUE
                    val np = (castPositionMs + 60_000L).coerceAtMost(dur)
                    castPositionMs = np; castManager.seekTo(np)
                } else if (isCatchup) {
                    val ep = catchupBaseOffset.value + (player?.currentPosition ?: 0L)
                    val cap = catchupDuration.takeIf { it > 0L } ?: (player?.duration ?: Long.MAX_VALUE)
                    performCatchupSeek((ep + 60_000L).coerceAtMost(cap))
                } else player?.seekForward()
                "next"      -> { showNextEpisodePrompt = false; currentNextEpisode?.let { onPlayNextEpisode?.invoke(it) } }
                "ch_next"   -> { onNextChannel?.invoke() }
                "subtitles" -> showMediaSheet = true
                "sub_pos"   -> subtitleAtTop = !subtitleAtTop
                "sub_delay" -> showSubtitleDelayDialog = true
                "sleep"     -> showSleepTimerDialog = true
                "speed"     -> showSpeedDialog = true
                "resync_av" -> { val p = player; p?.seekTo(p.currentPosition) }
                "aspect"    -> {
                    val newResizeMode = when (currentResizeMode) {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        AspectRatioFrameLayout.RESIZE_MODE_FIT  -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        else                                    -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    }
                    resizeMode = newResizeMode
                    val newAspectRatio = when (newResizeMode) {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT  -> AspectRatio.FIT
                        AspectRatioFrameLayout.RESIZE_MODE_FILL -> AspectRatio.FILL
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatio.ZOOM
                        else                                    -> AspectRatio.FIT
                    }
                    scope.launch { context.saveAspectRatio(aspectRatioType, newAspectRatio) }
                }
                "quality"      -> cycleQuality()
                "multi_screen" -> onOpenMultiScreen?.invoke()
                "options"      -> {
                    showOptionsPanel = !showOptionsPanel
                    if (showOptionsPanel) { dpadZone = DpadZone.OPTIONS; optionsIndex = 0 }
                }
                else           -> Unit
            }
            DpadZone.SLIDER -> { /* seek already applied on L/R */ }
        }
    }

    // ── D-pad key handler ─────────────────────────────────────────────────────
    val keyHandlerRef = remember { mutableStateOf<(Int, android.view.KeyEvent) -> Boolean>({ _, _ -> false }) }
    keyHandlerRef.value = { keyCode, event ->
        if (event.action == android.view.KeyEvent.ACTION_DOWN) {
            when {
                hasError -> when (keyCode) {
                    android.view.KeyEvent.KEYCODE_DPAD_LEFT  -> { errorFocusedButton = ErrorButton.GO_BACK; true }
                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> { errorFocusedButton = ErrorButton.RETRY; true }
                    android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER -> {
                        when (errorFocusedButton) {
                            ErrorButton.GO_BACK -> { stopPlayback(); onBack() }
                            ErrorButton.RETRY   -> { val pos = errorPosition; hasError = false; autoRetryCount = 0; if (!isCatchup && !isVod) player?.seekToDefaultPosition(); player?.prepare(); if ((isCatchup || isVod) && pos > 0L) player?.seekTo(pos); player?.play() }
                        }; true
                    }
                    else -> false
                }
                !showControls -> when (keyCode) {
                    android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                    android.view.KeyEvent.KEYCODE_ENTER,
                    android.view.KeyEvent.KEYCODE_DPAD_UP,
                    android.view.KeyEvent.KEYCODE_DPAD_DOWN,
                    android.view.KeyEvent.KEYCODE_DPAD_LEFT,
                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> { showControls = true; true }
                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { if (player?.isPlaying == true) player?.pause() else player?.play(); true }
                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY  -> { player?.play(); true }
                    android.view.KeyEvent.KEYCODE_MEDIA_PAUSE -> { player?.pause(); true }
                    android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        if (hasScrubbing) {
                            showControls = true
                            if (isCasting) { val dur = player?.duration ?: Long.MAX_VALUE; val np = (castPositionMs + 10_000L).coerceAtMost(dur); castPositionMs = np; castManager.seekTo(np) }
                            else if (isCatchup) { val ep = catchupBaseOffset.value + (player?.currentPosition ?: 0L); val cap = catchupDuration.takeIf { it > 0L } ?: Long.MAX_VALUE; performCatchupSeek((ep + 60_000L).coerceAtMost(cap)) }
                            else player?.seekForward()
                        }; true
                    }
                    android.view.KeyEvent.KEYCODE_MEDIA_REWIND -> {
                        if (hasScrubbing) {
                            showControls = true
                            if (isCasting) { val np = (castPositionMs - 10_000L).coerceAtLeast(0L); castPositionMs = np; castManager.seekTo(np) }
                            else if (isCatchup) { val ep = catchupBaseOffset.value + (player?.currentPosition ?: 0L); performCatchupSeek((ep - 60_000L).coerceAtLeast(0L)) }
                            else player?.seekBack()
                        }; true
                    }
                    else -> false
                }
                else -> when (keyCode) {
                    android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER ->
                    { activateFocusedButtonRef.value(); controlsInteractionTick++; true }

                    android.view.KeyEvent.KEYCODE_DPAD_UP -> when (currentDpadZone) {
                        DpadZone.CONTROLS -> {
                            val opts = currentOptionsButtons
                            if (showOptionsPanel && opts.isNotEmpty()) {
                                dpadZone = DpadZone.OPTIONS
                                optionsIndex = optionsIndex.coerceIn(0, (opts.size - 1).coerceAtLeast(0))
                            } else if (hasScrubbing) dpadZone = DpadZone.SLIDER
                            else if (currentIconButtons.isNotEmpty()) dpadZone = DpadZone.ICONS
                            controlsInteractionTick++; true
                        }
                        DpadZone.SLIDER -> {
                            val opts = currentOptionsButtons
                            if (showOptionsPanel && opts.isNotEmpty()) {
                                dpadZone = DpadZone.OPTIONS
                                optionsIndex = optionsIndex.coerceIn(0, (opts.size - 1).coerceAtLeast(0))
                            } else if (currentIconButtons.isNotEmpty()) dpadZone = DpadZone.ICONS
                            controlsInteractionTick++; true
                        }
                        DpadZone.OPTIONS -> { controlsInteractionTick++; true }
                        DpadZone.ICONS   -> { controlsInteractionTick++; true }
                    }
                    android.view.KeyEvent.KEYCODE_DPAD_DOWN -> when (currentDpadZone) {
                        DpadZone.ICONS    -> { if (hasScrubbing) dpadZone = DpadZone.SLIDER else dpadZone = DpadZone.CONTROLS; controlsInteractionTick++; true }
                        DpadZone.OPTIONS  -> { if (hasScrubbing) dpadZone = DpadZone.SLIDER else dpadZone = DpadZone.CONTROLS; controlsInteractionTick++; true }
                        DpadZone.SLIDER   -> { dpadZone = DpadZone.CONTROLS; controlsInteractionTick++; true }
                        DpadZone.CONTROLS -> { showControls = false; true }
                    }
                    android.view.KeyEvent.KEYCODE_DPAD_LEFT -> when (currentDpadZone) {
                        DpadZone.ICONS    -> { if (currentIconIndex > 0) iconIndex--; controlsInteractionTick++; true }
                        DpadZone.OPTIONS  -> { if (currentOptionsIndex > 0) optionsIndex--; controlsInteractionTick++; true }
                        DpadZone.CONTROLS -> { if (currentCentreIndex > 0) centreIndex--; controlsInteractionTick++; true }
                        DpadZone.SLIDER   -> {
                            val duration = if (isCatchup && catchupDuration > 0L) catchupDuration else player?.duration ?: 0L
                            sliderPosition = (sliderPosition - 0.01f).coerceAtLeast(0f)
                            val seekPos = (sliderPosition * duration).toLong()
                            if (isCasting) { castPositionMs = seekPos; castManager.seekTo(seekPos) }
                            else if (isCatchup) scheduleCatchupSeek(seekPos)
                            else player?.seekTo(seekPos)
                            controlsInteractionTick++; true
                        }
                    }
                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> when (currentDpadZone) {
                        DpadZone.ICONS    -> { if (currentIconIndex < iconMax) iconIndex++; controlsInteractionTick++; true }
                        DpadZone.OPTIONS  -> { if (currentOptionsIndex < currentOptionsButtons.size - 1) optionsIndex++; controlsInteractionTick++; true }
                        DpadZone.CONTROLS -> { if (currentCentreIndex < currentCentreButtons.size - 1) centreIndex++; controlsInteractionTick++; true }
                        DpadZone.SLIDER   -> {
                            val duration = if (isCatchup && catchupDuration > 0L) catchupDuration else player?.duration ?: 0L
                            sliderPosition = (sliderPosition + 0.01f).coerceAtMost(1f)
                            val seekPos = (sliderPosition * duration).toLong()
                            if (isCasting) { castPositionMs = seekPos; castManager.seekTo(seekPos) }
                            else if (isCatchup) scheduleCatchupSeek(seekPos)
                            else player?.seekTo(seekPos)
                            controlsInteractionTick++; true
                        }
                    }
                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ->
                    { if (player?.isPlaying == true) player?.pause() else player?.play(); true }
                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY  -> { player?.play(); true }
                    android.view.KeyEvent.KEYCODE_MEDIA_PAUSE -> { player?.pause(); true }
                    android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        if (hasScrubbing) {
                            if (isCasting) { val dur = player?.duration ?: Long.MAX_VALUE; val np = (castPositionMs + 10_000L).coerceAtMost(dur); castPositionMs = np; castManager.seekTo(np) }
                            else if (isCatchup) { val ep = catchupBaseOffset.value + (player?.currentPosition ?: 0L); val cap = catchupDuration.takeIf { it > 0L } ?: Long.MAX_VALUE; performCatchupSeek((ep + 60_000L).coerceAtMost(cap)) }
                            else player?.seekForward()
                        }; true
                    }
                    android.view.KeyEvent.KEYCODE_MEDIA_REWIND -> {
                        if (hasScrubbing) {
                            if (isCasting) { val np = (castPositionMs - 10_000L).coerceAtLeast(0L); castPositionMs = np; castManager.seekTo(np) }
                            else if (isCatchup) { val ep = catchupBaseOffset.value + (player?.currentPosition ?: 0L); performCatchupSeek((ep - 60_000L).coerceAtLeast(0L)) }
                            else player?.seekBack()
                        }; true
                    }
                    else -> false
                }
            }
        } else false
    }

    // ── Shared button style helpers ───────────────────────────────────────────
    val controlText  = if (nsTheme.isDark) nsTheme.player.textPrimary else Color(0xFF1A1A1A)
    val controlBg    = if (nsTheme.isDark) Color.Black.copy(alpha = 0.50f) else Color.White.copy(alpha = 0.60f)
    val focusBorder  = controlText
    val focusBgTint  = controlText.copy(alpha = 0.18f)
    val panelBgStart = if (nsTheme.isDark) Color.Black.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.30f)
    val panelBgEnd   = if (nsTheme.isDark) Color.Black.copy(alpha = 0.95f) else Color.White.copy(alpha = 0.95f)

    // ── Root layout ───────────────────────────────────────────────────────────
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {

        if (player == null) CircularProgressIndicator(modifier = Modifier.align(Alignment.Center), color = controlText)

        val fp = forwardingPlayer
        if (fp != null) {
            if (isCasting) {
                // ── Cast active: show poster/title overlay ────────────────────
                val castDevice = (castState as? CastState.Active)?.device
                Box(
                    modifier = Modifier.fillMaxSize().background(Color.Black)
                        .clickable { showControls = !showControls },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(32.dp)
                    ) {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.Default.Cast,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(56.dp)
                        )
                        if (castDevice != null) {
                            Text(
                                text = "Casting to ${castDevice.name}",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                        }
                        if (activeTitle != null) {
                            Text(
                                text = activeTitle ?: "",
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color.White.copy(alpha = 0.65f),
                                maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            // Attach the raw underlying player for video surface setup.
                            // ForwardingPlayer does not reliably forward setVideoSurfaceView
                            // on all TV hardware; the Compose controls use fp directly.
                            this.player = player
                            useController = false
                            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                            isFocusable = true; isFocusableInTouchMode = true; requestFocus()
                            this.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                            setOnKeyListener { _, keyCode, event -> keyHandlerRef.value(keyCode, event) }
                            subtitleView?.visibility = android.view.View.GONE
                        }
                    },
                    update = { pv ->
                        if (pv.player != player) pv.player = player
                        pv.resizeMode = when (resizeMode) {
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            else -> resizeMode
                        }
                    },
                    modifier = if (resizeMode == AspectRatioFrameLayout.RESIZE_MODE_FIT) {
                        Modifier.align(Alignment.Center).aspectRatio(videoAspectRatio).clickable { showControls = !showControls }
                    } else {
                        Modifier.fillMaxSize().clickable { showControls = !showControls }
                    }
                )
            }

            // ── Controls overlay (hidden in PiP mode) ─────────────────────────
            AnimatedVisibility(
                visible = !isInPipMode && (showControls || !effectiveIsPlaying),
                enter   = fadeIn(animationSpec = tween(300)),
                exit    = fadeOut(animationSpec = tween(300)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {

                    // Full-screen scrim: 20% black at top graduating to full black at bottom
                    Box(modifier = Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to Color.Black.copy(alpha = 0.20f),
                                1f to Color.Black.copy(alpha = 1f)
                            )
                        )
                    ))

                    // Live clock — top-left corner
                    run {
                        var playerClockTime by remember { mutableStateOf("") }
                        val playerClockFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
                        LaunchedEffect(Unit) {
                            while (true) {
                                playerClockTime = playerClockFmt.format(Date())
                                delay(1000)
                            }
                        }
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(16.dp),
                            shape = RoundedCornerShape(4.dp),
                            color = Color.Black.copy(alpha = 0.55f)
                        ) {
                            Text(
                                text     = playerClockTime,
                                style    = MaterialTheme.typography.labelSmall,
                                color    = Color.White.copy(alpha = 0.75f),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Quality badge — top-right corner, always visible when controls are shown
                    if (videoQualityLabel != null && !isCasting) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(16.dp),
                            shape = RoundedCornerShape(4.dp),
                            color = Color.Black.copy(alpha = 0.55f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.Hd,
                                    contentDescription = null,
                                    tint = controlText.copy(alpha = 0.75f),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text  = videoQualityLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = controlText.copy(alpha = 0.75f)
                                )
                            }
                        }
                    }

                    // ── Close button (PIP mode only on mobile/tablet) ─────────
                    if (!isTv && isInPipMode) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(16.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f))
                                .clickable {
                                    stopPlayback()
                                    onBack()
                                }
                                .size(44.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // ── Bottom control panel ──────────────────────────────────
                    val playerBarUiStyle = LocalUiStyle.current
                    if (playerBarUiStyle == UiStyle.GLASS) {
                        GlassPlayerBar(
                            isPlaying         = effectiveIsPlaying,
                            sliderPosition    = sliderPosition,
                            duration          = player?.duration ?: 0L,
                            hasScrubbing      = hasScrubbing,
                            title             = activeTitle,
                            subtitle          = nowPlayingSubtitle ?: currentProgramme,
                            nextProgramme     = nextProgramme,
                            nextEpisode       = nextEpisodeAvailable,
                            centreButtons     = centreButtons,
                            centreIndex       = centreIndex,
                            focusedZone       = dpadZone.name,
                            showOptionsPanel  = showOptionsPanel,
                            optionsButtons    = optionsButtons,
                            optionsIndex      = optionsIndex,
                            videoQualityLabel = videoQualityLabel,
                            onPlayPause       = { if (player?.isPlaying == true) player?.pause() else player?.play() },
                            onSeek            = { f -> player?.seekTo((f * (player?.duration ?: 0L)).toLong()) },
                            onBack            = { stopPlayback(); onBack() },
                            onSubtitles       = { showMediaSheet = true },
                            onSpeed           = { showSpeedDialog = true },
                            onNextEpisode     = { nextEpisodeAvailable?.let { onPlayNextEpisode?.invoke(it) } },
                            onAspect          = {
                                val newResizeMode = when (resizeMode) {
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    AspectRatioFrameLayout.RESIZE_MODE_FIT  -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                    else                                    -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                }
                                resizeMode = newResizeMode
                                val newAspectRatio = when (newResizeMode) {
                                    AspectRatioFrameLayout.RESIZE_MODE_FIT  -> AspectRatio.FIT
                                    AspectRatioFrameLayout.RESIZE_MODE_FILL -> AspectRatio.FILL
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatio.ZOOM
                                    else                                    -> AspectRatio.FIT
                                }
                                scope.launch { context.saveAspectRatio(aspectRatioType, newAspectRatio) }
                            },
                            modifier          = Modifier.align(Alignment.BottomCenter),
                        )
                    } else Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(Brush.verticalGradient(colors = listOf(panelBgStart, panelBgEnd), startY = 0f))
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 20.dp, top = 60.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {

                        // ── Programme info ────────────────────────────────────
                        if (activeTitle != null) {
                            Text(
                                text       = activeTitle ?: "",
                                style      = MaterialTheme.typography.headlineMedium,
                                color      = controlText,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines   = 1,
                                overflow   = TextOverflow.Ellipsis
                            )
                        }
                        val subtitle = nowPlayingSubtitle ?: currentProgramme
                        if (subtitle != null) {
                            Text(
                                text       = subtitle,
                                style      = MaterialTheme.typography.titleLarge,
                                color      = controlText.copy(alpha = 0.9f),
                                fontWeight = FontWeight.Medium,
                                maxLines   = 1,
                                overflow   = TextOverflow.Ellipsis,
                                modifier   = Modifier.padding(top = 2.dp)
                            )
                        }
                        if (nowPlayingSubtitle == null && currentProgrammeTime != null) {
                            Text(
                                text     = currentProgrammeTime!!,
                                style    = MaterialTheme.typography.titleSmall,
                                color    = controlText.copy(alpha = 0.6f),
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        if (nowPlayingSubtitle == null && nextProgramme != null) {
                            Row(
                                modifier          = Modifier.padding(top = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = controlText.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text     = "Up Next",
                                        style    = MaterialTheme.typography.labelSmall,
                                        color    = controlText.copy(alpha = 0.75f),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text     = nextProgramme!!,
                                    style    = MaterialTheme.typography.bodyMedium,
                                    color    = controlText.copy(alpha = 0.65f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        // Genre pill row (movies)
                        if (movieId != null && movieId != "catchup" && !movieGenre.isNullOrBlank()) {
                            Row(
                                modifier = Modifier.padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        text     = movieGenre!!,
                                        style    = MaterialTheme.typography.labelMedium,
                                        color    = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        // Description / Plot
                        val description = nowPlayingDescription ?: currentProgrammeDescription
                        val plotText = if (movieId != null && movieId != "catchup") moviePlot else description
                        if (!plotText.isNullOrBlank()) {
                            Text(
                                text     = plotText,
                                style    = MaterialTheme.typography.bodyLarge,
                                color    = controlText.copy(alpha = 0.85f),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        } else if (!description.isNullOrBlank()) {
                            Text(
                                text     = description,
                                style    = MaterialTheme.typography.bodyLarge,
                                color    = controlText.copy(alpha = 0.85f),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }

                        // Cast row (movies only)
                        if (movieId != null && movieId != "catchup" && !movieDirector.isNullOrBlank()) {
                            Column(modifier = Modifier.padding(top = 6.dp)) {
                                Text(
                                    text  = "Director",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text     = movieDirector!!,
                                    style    = MaterialTheme.typography.bodyMedium,
                                    color    = controlText.copy(alpha = 0.75f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (movieId != null && movieId != "catchup" && !movieCast.isNullOrBlank()) {
                            Column(modifier = Modifier.padding(top = 6.dp)) {
                                Text(
                                    text  = "Cast",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text     = movieCast!!,
                                    style    = MaterialTheme.typography.bodyMedium,
                                    color    = controlText.copy(alpha = 0.75f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }


                        // ── ICONS ROW: aspect ratio + cast (phone-only, hidden on TV) ────
                        if (iconButtons.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                // Cast button (mobile only)
                                if (!isAndroidTV) {
                                    val castFocused = showControls && currentDpadZone == DpadZone.ICONS &&
                                            currentIconButtons.getOrNull(currentIconIndex) == "cast"
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(
                                                if (isCasting) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                                else controlBg
                                            )
                                            .then(
                                                if (castFocused)
                                                    Modifier.border(2.dp, focusBorder, CircleShape).background(focusBgTint)
                                                else Modifier
                                            )
                                    ) {
                                        IconButton(onClick = { showCastSheet = true }) {
                                            Icon(
                                                imageVector = Icons.Default.Cast,
                                                contentDescription = "Cast",
                                                tint = if (isCasting) MaterialTheme.colorScheme.primary else controlText,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    }
                                }

                            }
                        }
                        } // end if (iconButtons.isNotEmpty())

                        Spacer(modifier = Modifier.height(8.dp))

                        // ── SLIDER + timestamps ──────────────────────────────
                        val isLocalFile = channelUrl.startsWith("/") || channelUrl.startsWith("file://")
                        if (movieId != null || episodeId != null || catchupDuration > 0L || isLocalFile) {
                            LaunchedEffect(effectiveIsPlaying, isDragging, isCasting) {
                                while (!isDragging) {
                                    val duration = if (isCatchup && catchupDuration > 0L) catchupDuration else player?.duration ?: 0L
                                    if (duration > 0) {
                                        val pos = when {
                                            isCasting -> castPositionMs
                                            isCatchup -> catchupBaseOffset.value + (player?.currentPosition ?: 0L)
                                            else -> player?.currentPosition ?: 0L
                                        }
                                        sliderPosition = pos.toFloat() / duration.toFloat()
                                    }
                                    kotlinx.coroutines.delay(500)
                                }
                            }
                            val sliderFocused = currentDpadZone == DpadZone.SLIDER && showControls
                            val bufferPulse by rememberInfiniteTransition(label = "bufferPulse").animateFloat(
                                initialValue = 1f, targetValue = 0.35f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(700, easing = FastOutSlowInEasing),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "bufferPulseAlpha"
                            )
                            val activeTrackAlpha = if (isBuffering) bufferPulse else 1f
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Slider(
                                    value               = sliderPosition,
                                    onValueChange       = { isDragging = true; sliderPosition = it },
                                    onValueChangeFinished = {
                                        isDragging = false
                                        val dur = if (isCatchup && catchupDuration > 0L) catchupDuration else player?.duration ?: 0L
                                        val seekPos = (sliderPosition * dur).toLong()
                                        if (isCasting) { castPositionMs = seekPos; castManager.seekTo(seekPos) }
                                        else if (isCatchup) performCatchupSeek(seekPos)
                                        else player?.seekTo(seekPos)
                                    },
                                    colors = SliderDefaults.colors(
                                        thumbColor         = if (sliderFocused) MaterialTheme.colorScheme.primary else controlText.copy(alpha = 0.8f * activeTrackAlpha),
                                        activeTrackColor   = MaterialTheme.colorScheme.primary.copy(alpha = activeTrackAlpha),
                                        inactiveTrackColor = controlText.copy(alpha = 0.3f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(sliderFocusRequester)
                                        .focusable()
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text  = formatDuration(if (isCasting) castPositionMs else player?.currentPosition ?: 0L),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = controlText.copy(alpha = 0.7f)
                                )
                                Text(
                                    text  = formatDuration((player?.duration ?: 0L).coerceAtLeast(0)),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = controlText.copy(alpha = 0.7f)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                        }

                        // ── OPTIONS PANEL (slides in above main controls) ──────
                        AnimatedVisibility(
                            visible = showOptionsPanel,
                            enter   = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
                            exit    = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!isLiveTV && movieId != "catchup") {
                                        val focused = showControls && currentDpadZone == DpadZone.OPTIONS &&
                                                currentOptionsButtons.getOrNull(currentOptionsIndex) == "subtitles"
                                        Box(modifier = Modifier.clip(CircleShape).background(controlBg)
                                            .then(if (focused) Modifier.border(2.dp, focusBorder, CircleShape).background(focusBgTint) else Modifier)) {
                                            IconButton(onClick = { showMediaSheet = true }, modifier = Modifier.size(52.dp)) {
                                                Icon(Icons.Default.Subtitles, contentDescription = "Audio & Subtitles", tint = controlText, modifier = Modifier.size(28.dp))
                                            }
                                        }
                                    }
                                    if (hasScrubbing) {
                                        val focused = showControls && currentDpadZone == DpadZone.OPTIONS &&
                                                currentOptionsButtons.getOrNull(currentOptionsIndex) == "speed"
                                        Box(modifier = Modifier.clip(CircleShape)
                                            .background(if (playbackSpeed != 1.0f) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else controlBg)
                                            .then(if (focused) Modifier.border(2.dp, focusBorder, CircleShape).background(focusBgTint) else Modifier)) {
                                            IconButton(onClick = { showSpeedDialog = true }, modifier = Modifier.size(52.dp)) {
                                                Icon(Icons.Default.Speed, contentDescription = "Playback Speed", tint = if (playbackSpeed != 1.0f) MaterialTheme.colorScheme.primary else controlText, modifier = Modifier.size(28.dp))
                                            }
                                        }
                                    }
                                    if (hasScrubbing) {
                                        val focused = showControls && currentDpadZone == DpadZone.OPTIONS &&
                                                currentOptionsButtons.getOrNull(currentOptionsIndex) == "resync_av"
                                        Box(modifier = Modifier.clip(CircleShape).background(controlBg)
                                            .then(if (focused) Modifier.border(2.dp, focusBorder, CircleShape).background(focusBgTint) else Modifier)) {
                                            IconButton(onClick = { val p = player; p?.seekTo(p.currentPosition) }, modifier = Modifier.size(52.dp)) {
                                                Icon(Icons.Default.SyncAlt, contentDescription = "Resync A/V", tint = controlText, modifier = Modifier.size(28.dp))
                                            }
                                        }
                                    }
                                    if (showAspectRatioButton) {
                                        val focused = showControls && currentDpadZone == DpadZone.OPTIONS &&
                                                currentOptionsButtons.getOrNull(currentOptionsIndex) == "aspect"
                                        Box(modifier = Modifier.clip(CircleShape).background(controlBg)
                                            .then(if (focused) Modifier.border(2.dp, focusBorder, CircleShape).background(focusBgTint) else Modifier)) {
                                            IconButton(
                                                onClick = {
                                                    val newResizeMode = when (resizeMode) {
                                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                                        AspectRatioFrameLayout.RESIZE_MODE_FIT  -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                                        else -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                                    }
                                                    resizeMode = newResizeMode
                                                    val newAspectRatio = when (newResizeMode) {
                                                        AspectRatioFrameLayout.RESIZE_MODE_FIT  -> AspectRatio.FIT
                                                        AspectRatioFrameLayout.RESIZE_MODE_FILL -> AspectRatio.FILL
                                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatio.ZOOM
                                                        else -> AspectRatio.FIT
                                                    }
                                                    scope.launch { context.saveAspectRatio(aspectRatioType, newAspectRatio) }
                                                },
                                                modifier = Modifier.size(52.dp)
                                            ) {
                                                Icon(
                                                    imageVector = when (resizeMode) {
                                                        AspectRatioFrameLayout.RESIZE_MODE_FIT  -> Icons.Default.FitScreen
                                                        AspectRatioFrameLayout.RESIZE_MODE_FILL -> Icons.Default.Fullscreen
                                                        else -> Icons.Default.ZoomOutMap
                                                    },
                                                    contentDescription = "Aspect Ratio", tint = controlText, modifier = Modifier.size(28.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (subtitleCueLines.isNotEmpty()) {
                                        val focused = showControls && currentDpadZone == DpadZone.OPTIONS &&
                                                currentOptionsButtons.getOrNull(currentOptionsIndex) == "sub_pos"
                                        Box(modifier = Modifier.clip(CircleShape).background(controlBg)
                                            .then(if (focused) Modifier.border(2.dp, focusBorder, CircleShape).background(focusBgTint) else Modifier)) {
                                            IconButton(onClick = { subtitleAtTop = !subtitleAtTop }, modifier = Modifier.size(52.dp)) {
                                                Icon(
                                                    imageVector = if (subtitleAtTop) Icons.Default.VerticalAlignBottom else Icons.Default.VerticalAlignTop,
                                                    contentDescription = if (subtitleAtTop) "Move subtitles to bottom" else "Move subtitles to top",
                                                    tint = controlText, modifier = Modifier.size(28.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (subtitleCueLines.isNotEmpty()) {
                                        val focused = showControls && currentDpadZone == DpadZone.OPTIONS &&
                                                currentOptionsButtons.getOrNull(currentOptionsIndex) == "sub_delay"
                                        Box(modifier = Modifier.clip(CircleShape)
                                            .background(if (subtitleDelayMs > 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else controlBg)
                                            .then(if (focused) Modifier.border(2.dp, focusBorder, CircleShape).background(focusBgTint) else Modifier)) {
                                            IconButton(onClick = { showSubtitleDelayDialog = true }, modifier = Modifier.size(52.dp)) {
                                                Icon(Icons.Default.Timer, contentDescription = "Subtitle Delay", tint = if (subtitleDelayMs > 0) MaterialTheme.colorScheme.primary else controlText, modifier = Modifier.size(28.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // ── CONTROLS ROW: 3-column layout — left | centre | right ─
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            // Left: exit + prev episode + prev channel
                            Row(
                                modifier = Modifier.align(Alignment.CenterStart),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val backCtrlFocused = showControls && currentDpadZone == DpadZone.CONTROLS &&
                                        currentCentreButtons.getOrNull(currentCentreIndex) == "back"
                                Box(modifier = Modifier.clip(CircleShape).background(controlBg)
                                    .then(if (backCtrlFocused) Modifier.border(2.dp, focusBorder, CircleShape).background(focusBgTint) else Modifier)) {
                                    IconButton(onClick = { stopPlayback(); onBack() }, modifier = Modifier.size(52.dp)) {
                                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = controlText, modifier = Modifier.size(28.dp))
                                    }
                                }
                                if (episodeId != null) {
                                    val focused = showControls && currentDpadZone == DpadZone.CONTROLS &&
                                            currentCentreButtons.getOrNull(currentCentreIndex) == "prev"
                                    Box(modifier = Modifier.clip(CircleShape).background(controlBg)
                                        .then(if (focused) Modifier.border(2.dp, focusBorder, CircleShape).background(focusBgTint) else Modifier)) {
                                        IconButton(onClick = { previousEpisodeAvailable?.let { onPlayNextEpisode?.invoke(it) } }, enabled = hasPrev, modifier = Modifier.size(52.dp)) {
                                            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous Episode", tint = if (hasPrev) controlText else controlText.copy(alpha = 0.35f), modifier = Modifier.size(32.dp))
                                        }
                                    }
                                }
                            }

                            // Centre: rewind + ch_prev + play/pause + ch_next + forward (truly centred)
                            Row(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (hasScrubbing) {
                                    val focused = showControls && currentDpadZone == DpadZone.CONTROLS &&
                                            currentCentreButtons.getOrNull(currentCentreIndex) == "rewind"
                                    Box(modifier = Modifier.clip(CircleShape).background(controlBg)
                                        .then(if (focused) Modifier.border(2.dp, focusBorder, CircleShape).background(focusBgTint) else Modifier)) {
                                        IconButton(
                                            onClick = {
                                                if (isCasting) { val np = (castPositionMs - 60_000L).coerceAtLeast(0L); castPositionMs = np; castManager.seekTo(np) }
                                                else if (isCatchup) { val ep = catchupBaseOffset.value + (player?.currentPosition ?: 0L); performCatchupSeek((ep - 60_000L).coerceAtLeast(0L)) }
                                                else player?.seekBack()
                                            },
                                            modifier = Modifier.size(52.dp)
                                        ) { Icon(Icons.Default.FastRewind, contentDescription = "Rewind 10s", tint = controlText, modifier = Modifier.size(32.dp)) }
                                    }
                                }
                                if (hasChannelPrev) {
                                    val focused = showControls && currentDpadZone == DpadZone.CONTROLS &&
                                            currentCentreButtons.getOrNull(currentCentreIndex) == "ch_prev"
                                    Box(modifier = Modifier.clip(CircleShape).background(controlBg)
                                        .then(if (focused) Modifier.border(2.dp, focusBorder, CircleShape).background(focusBgTint) else Modifier)) {
                                        IconButton(onClick = { onPreviousChannel?.invoke() }, modifier = Modifier.size(52.dp)) {
                                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous Channel", tint = controlText, modifier = Modifier.size(32.dp))
                                        }
                                    }
                                }
                                val playFocused = showControls && currentDpadZone == DpadZone.CONTROLS &&
                                        currentCentreButtons.getOrNull(currentCentreIndex) == "playpause"
                                Box(modifier = Modifier.clip(CircleShape).background(controlBg)
                                    .then(if (playFocused) Modifier.border(2.dp, focusBorder, CircleShape).background(focusBgTint) else Modifier)) {
                                    IconButton(
                                        onClick = {
                                            if (isCasting) {
                                                if (castIsPlaying) { castManager.pause(); castIsPlaying = false }
                                                else { castManager.play(); castIsPlaying = true }
                                            } else {
                                                if (player?.isPlaying == true) player?.pause() else player?.play()
                                            }
                                        },
                                        modifier = Modifier.size(64.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (effectiveIsPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = if (effectiveIsPlaying) "Pause" else "Play",
                                            tint = controlText, modifier = Modifier.size(40.dp)
                                        )
                                    }
                                }
                                if (hasChannelNext) {
                                    val focused = showControls && currentDpadZone == DpadZone.CONTROLS &&
                                            currentCentreButtons.getOrNull(currentCentreIndex) == "ch_next"
                                    Box(modifier = Modifier.clip(CircleShape).background(controlBg)
                                        .then(if (focused) Modifier.border(2.dp, focusBorder, CircleShape).background(focusBgTint) else Modifier)) {
                                        IconButton(onClick = { onNextChannel?.invoke() }, modifier = Modifier.size(52.dp)) {
                                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next Channel", tint = controlText, modifier = Modifier.size(32.dp))
                                        }
                                    }
                                }
                                if (hasScrubbing) {
                                    val focused = showControls && currentDpadZone == DpadZone.CONTROLS &&
                                            currentCentreButtons.getOrNull(currentCentreIndex) == "forward"
                                    Box(modifier = Modifier.clip(CircleShape).background(controlBg)
                                        .then(if (focused) Modifier.border(2.dp, focusBorder, CircleShape).background(focusBgTint) else Modifier)) {
                                        IconButton(
                                            onClick = {
                                                if (isCasting) { val dur = player?.duration ?: Long.MAX_VALUE; val np = (castPositionMs + 60_000L).coerceAtMost(dur); castPositionMs = np; castManager.seekTo(np) }
                                                else if (isCatchup) { val ep = catchupBaseOffset.value + (player?.currentPosition ?: 0L); val cap = catchupDuration.takeIf { it > 0L } ?: (player?.duration ?: Long.MAX_VALUE); performCatchupSeek((ep + 60_000L).coerceAtMost(cap)) }
                                                else player?.seekForward()
                                            },
                                            modifier = Modifier.size(52.dp)
                                        ) { Icon(Icons.Default.FastForward, contentDescription = "Forward 10s", tint = controlText, modifier = Modifier.size(32.dp)) }
                                    }
                                }
                            }

                            // Right: next episode + next channel + sleep + multi_screen + stats + options↑
                            Row(
                                modifier = Modifier.align(Alignment.CenterEnd),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (episodeId != null) {
                                    val focused = showControls && currentDpadZone == DpadZone.CONTROLS &&
                                            currentCentreButtons.getOrNull(currentCentreIndex) == "next"
                                    Box(modifier = Modifier.clip(CircleShape).background(controlBg)
                                        .then(if (focused) Modifier.border(2.dp, focusBorder, CircleShape).background(focusBgTint) else Modifier)) {
                                        IconButton(onClick = { if (hasNext) { showNextEpisodePrompt = false; onPlayNextEpisode?.invoke(nextEpisodeAvailable!!) } }, enabled = hasNext, modifier = Modifier.size(52.dp)) {
                                            Icon(Icons.Default.SkipNext, contentDescription = "Next Episode", tint = if (hasNext) controlText else controlText.copy(alpha = 0.35f), modifier = Modifier.size(32.dp))
                                        }
                                    }
                                }
                                if (isLiveTV || isCatchup) {
                                    val focused = showControls && currentDpadZone == DpadZone.CONTROLS &&
                                            currentCentreButtons.getOrNull(currentCentreIndex) == "sleep"
                                    Box(modifier = Modifier.clip(CircleShape)
                                        .background(if (sleepTimerEndsAt > 0L) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else controlBg)
                                        .then(if (focused) Modifier.border(2.dp, focusBorder, CircleShape).background(focusBgTint) else Modifier)) {
                                        IconButton(onClick = { showSleepTimerDialog = true }, modifier = Modifier.size(52.dp)) {
                                            Icon(Icons.Default.Snooze, contentDescription = "Sleep Timer", tint = if (sleepTimerEndsAt > 0L) MaterialTheme.colorScheme.primary else controlText, modifier = Modifier.size(28.dp))
                                        }
                                    }
                                }
                                if (isLiveTV && channelVariants.size > 1) {
                                    val focused = showControls && currentDpadZone == DpadZone.CONTROLS &&
                                            currentCentreButtons.getOrNull(currentCentreIndex) == "quality"
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(CircleShape)
                                            .background(controlBg)
                                            .then(if (focused) Modifier.border(2.dp, focusBorder, CircleShape).background(focusBgTint) else Modifier)
                                            .clickable { cycleQuality() },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = channelVariants.getOrNull(activeQualityIndex)?.first ?: "",
                                            color = controlText,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                                if (onOpenMultiScreen != null) {
                                    val focused = showControls && currentDpadZone == DpadZone.CONTROLS &&
                                            currentCentreButtons.getOrNull(currentCentreIndex) == "multi_screen"
                                    Box(modifier = Modifier.clip(CircleShape).background(controlBg)
                                        .then(if (focused) Modifier.border(2.dp, focusBorder, CircleShape).background(focusBgTint) else Modifier)) {
                                        IconButton(onClick = { onOpenMultiScreen.invoke() }, modifier = Modifier.size(52.dp)) {
                                            Icon(Icons.Default.GridView, contentDescription = "Multi-view", tint = controlText, modifier = Modifier.size(28.dp))
                                        }
                                    }
                                }
                                if (optionsButtons.isNotEmpty()) {
                                    val optFocused = showControls && currentDpadZone == DpadZone.CONTROLS &&
                                            currentCentreButtons.getOrNull(currentCentreIndex) == "options"
                                    Box(modifier = Modifier.clip(CircleShape)
                                        .background(if (showOptionsPanel) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else controlBg)
                                        .then(if (optFocused) Modifier.border(2.dp, focusBorder, CircleShape).background(focusBgTint) else Modifier)) {
                                        IconButton(
                                            onClick = {
                                                showOptionsPanel = !showOptionsPanel
                                                if (showOptionsPanel) { dpadZone = DpadZone.OPTIONS; optionsIndex = 0 }
                                            },
                                            modifier = Modifier.size(52.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (showOptionsPanel) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                                                contentDescription = "Options",
                                                tint = if (showOptionsPanel) MaterialTheme.colorScheme.primary else controlText,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } // end Column (bottom panel)
                } // end Box (controls overlay)
            } // end AnimatedVisibility
        } // end if fp != null

        // ── Subtitle sidebar ──────────────────────────────────────────────────
        SubtitleSideBar(
            lines    = subtitleCueLines,
            modifier = if (subtitleAtTop)
                Modifier.align(Alignment.TopCenter).padding(top = 16.dp)
            else
                Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)
        )

        // ── Cast device sheet ─────────────────────────────────────────────────
        if (showCastSheet) {
            CastDeviceSheet(
                castManager      = castManager,
                currentUrl       = channelUrl,
                title            = activeTitle,
                isLive           = movieId == null && episodeId == null && !isCatchup,
                currentPositionMs = if (isCasting) castPositionMs else player?.currentPosition ?: 0L,
                onDismiss        = { showCastSheet = false }
            )
        }

        // ── Media sheet ───────────────────────────────────────────────────────
        val currentPlayer = player
        if (showMediaSheet && currentPlayer != null) {
            val isMovieOrEpisode   = (movieId != null && movieId != "catchup") || episodeId != null
            MediaSheet(
                player           = currentPlayer,
                isMovieOrEpisode = isMovieOrEpisode,
                movieId          = movieId,
                episodeId        = episodeId,
                seriesId         = seriesId,
                channelUrl       = channelUrl,
                viewModel        = viewModel,
                scope            = scope,
                onDismiss        = { showMediaSheet = false }
            )
        }

        // ── Error card ────────────────────────────────────────────────────────
        if (hasError) {
            Box(
                modifier        = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.75f)),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier.padding(32.dp).widthIn(max = 480.dp),
                    colors   = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                ) {
                    Column(
                        modifier              = Modifier.padding(28.dp),
                        horizontalAlignment   = Alignment.CenterHorizontally,
                        verticalArrangement   = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Playback Error", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        Text(errorMessage, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (errorFocusedButton == ErrorButton.GO_BACK)
                                Button(onClick = { stopPlayback(); onBack() }) { Text("Go Back") }
                            else
                                OutlinedButton(onClick = { stopPlayback(); onBack() }) { Text("Go Back") }
                            if (errorFocusedButton == ErrorButton.RETRY)
                                Button(onClick = { val pos = errorPosition; hasError = false; autoRetryCount = 0; if (!isCatchup && !isVod) player?.seekToDefaultPosition(); player?.prepare(); if ((isCatchup || isVod) && pos > 0L) player?.seekTo(pos); player?.play() }) { Text("Retry") }
                            else
                                OutlinedButton(onClick = { val pos = errorPosition; hasError = false; autoRetryCount = 0; if (!isCatchup && !isVod) player?.seekToDefaultPosition(); player?.prepare(); if ((isCatchup || isVod) && pos > 0L) player?.seekTo(pos); player?.play() }) { Text("Retry") }
                        }
                        Text("← → to switch   OK to confirm", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                    }
                }
            }
        }

        // ── Next episode prompt ───────────────────────────────────────────────
        if (showNextEpisodePrompt && nextEpisodeAvailable != null) {
            UpNextOverlay(
                episode    = nextEpisodeAvailable!!,
                seriesName = nowPlayingTitle,
                onPlayNow  = { showNextEpisodePrompt = false; onPlayNextEpisode?.invoke(nextEpisodeAvailable!!) },
                onDismiss  = { showNextEpisodePrompt = false; nextEpisodeDismissed = true }
            )
        }

        // ── Trial expired ─────────────────────────────────────────────────────
        if (isTrialExpired) TrialExpiredScreen(onLicenceActivated = { isTrialExpired = false; player?.play() })

        // ── Stats overlay (top-left, always on top) ───────────────────────────
        AnimatedVisibility(
            visible  = showStats,
            enter    = fadeIn(animationSpec = tween(300)),
            exit     = fadeOut(animationSpec = tween(300)),
            modifier = Modifier.align(Alignment.TopStart).padding(top = 64.dp, start = 20.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.85f))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    @Composable fun StatsRow(label: String, value: String) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            androidx.compose.material3.Text(
                                text  = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.6f),
                                modifier = Modifier.width(72.dp)
                            )
                            androidx.compose.material3.Text(
                                text  = value,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                    StatsRow("Video", videoCodecName ?: "—")
                    StatsRow("Resolution", if (videoWidth > 0) "${videoWidth}×${videoHeight}" else "—")
                    StatsRow("Bitrate", if (videoBitrateKbps > 0) "${videoBitrateKbps} kbps" else "—")
                    StatsRow("Audio", audioCodecName ?: "—")
                    StatsRow("Buffer", if (bufferHealthMs > 0L) "${bufferHealthMs / 1000}s" else "—")
                }
            }
        }

        // ── Sleep timer dialog ────────────────────────────────────────────────
        if (showSleepTimerDialog) {
            Dialog(onDismissRequest = { showSleepTimerDialog = false }) {
                Card(
                    modifier = Modifier.widthIn(max = 320.dp),
                    shape    = RoundedCornerShape(16.dp),
                    colors   = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Sleep Timer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        listOf(
                            0L            to "Off",
                            30 * 60_000L  to "30 minutes",
                            60 * 60_000L  to "60 minutes",
                            90 * 60_000L  to "90 minutes"
                        ).forEach { (ms, label) ->
                            val isSelected = sleepTimerDurationMs == ms
                            Surface(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable {
                                    sleepTimerDurationMs = ms
                                    sleepTimerEndsAt     = if (ms > 0L) System.currentTimeMillis() + ms else 0L
                                    showSleepTimerDialog = false
                                },
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(label, style = MaterialTheme.typography.bodyMedium,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                                    if (isSelected) Icon(Icons.Default.Check, null,
                                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // ── Playback speed dialog ─────────────────────────────────────────────
        if (showSpeedDialog) {
            val speedOptions = remember { listOf(0.5f to "0.5×", 0.75f to "0.75×", 1.0f to "1× (Normal)", 1.25f to "1.25×", 1.5f to "1.5×", 2.0f to "2×") }
            val speedFRs = remember { List(speedOptions.size) { FocusRequester() } }
            LaunchedEffect(Unit) {
                val idx = speedOptions.indexOfFirst { it.first == playbackSpeed }.coerceAtLeast(0)
                kotlinx.coroutines.delay(100)
                try { speedFRs[idx].requestFocus() } catch (_: Exception) {}
            }
            Dialog(onDismissRequest = { showSpeedDialog = false }) {
                Card(
                    modifier = Modifier.widthIn(max = 320.dp),
                    shape    = RoundedCornerShape(16.dp),
                    colors   = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Playback Speed", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        speedOptions.forEachIndexed { idx, (speed, label) ->
                            val isSelected = playbackSpeed == speed
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(speedFRs[idx])
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { playbackSpeed = speed; showSpeedDialog = false },
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(label, style = MaterialTheme.typography.bodyMedium,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                                    if (isSelected) Icon(Icons.Default.Check, null,
                                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // ── Subtitle delay dialog ─────────────────────────────────────────────
        if (showSubtitleDelayDialog) {
            Dialog(onDismissRequest = { showSubtitleDelayDialog = false }) {
                Card(
                    modifier = Modifier.widthIn(max = 320.dp),
                    shape    = RoundedCornerShape(16.dp),
                    colors   = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Subtitle Delay", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Delay subtitle display to fix sync. Increase if subtitles appear too early.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            IconButton(onClick = { subtitleDelayMs = (subtitleDelayMs - 100).coerceAtLeast(0) }) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease")
                            }
                            Text(
                                text  = if (subtitleDelayMs == 0) "Off" else "+${subtitleDelayMs}ms",
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier.width(90.dp),
                                textAlign = TextAlign.Center
                            )
                            IconButton(onClick = { subtitleDelayMs = (subtitleDelayMs + 100).coerceAtMost(5000) }) {
                                Icon(Icons.Default.Add, contentDescription = "Increase")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextButton(onClick = { subtitleDelayMs = 0 }) { Text("Reset") }
                            Button(onClick = { showSubtitleDelayDialog = false }) { Text("Done") }
                        }
                    }
                }
            }
        }

        // ── Still watching? (series: after 3 consecutive episodes) ────────────
        if (showStillWatchingDialog) {
            Dialog(
                onDismissRequest = {},
                properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
            ) {
                Card(
                    modifier = Modifier.widthIn(max = 360.dp),
                    shape    = RoundedCornerShape(16.dp),
                    colors   = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.LiveTv, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
                        Text("Still watching?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Text("You've watched 3 episodes in a row.", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(onClick = { showStillWatchingDialog = false; stopPlayback(); onBack() }) {
                                Text("Stop")
                            }
                            Button(onClick = { showStillWatchingDialog = false; player?.play() }) {
                                Text("Keep Watching")
                            }
                        }
                    }
                }
            }
        }

    } // end root Box
}

// ── SubtitleSideBar ───────────────────────────────────────────────────────────

@Composable
private fun SubtitleSideBar(
    lines: List<String>,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible  = lines.isNotEmpty(),
        enter    = fadeIn(tween(300)),
        exit     = fadeOut(tween(300)),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 40.dp)
        ) {
            lines.forEach { line ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.70f))
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(
                        text       = line,
                        color      = Color.White,
                        fontSize   = 22.sp,
                        fontStyle  = FontStyle.Normal,
                        textAlign  = TextAlign.Center,
                        lineHeight = 28.sp,
                    )
                }
            }
        }
    }
}

// ── UpNextOverlay ─────────────────────────────────────────────────────────────

@Composable
private fun UpNextOverlay(
    episode: EpisodeEntity,
    seriesName: String?,
    onPlayNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val autoPlaySeconds = 15
    var secondsLeft by remember { mutableStateOf(autoPlaySeconds) }
    val playFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        while (secondsLeft > 0) {
            kotlinx.coroutines.delay(1000L)
            secondsLeft--
        }
        onPlayNow()
    }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(100L)
        try { playFocus.requestFocus() } catch (_: Exception) {}
    }

    val progress = secondsLeft.toFloat() / autoPlaySeconds.toFloat()
    val episodeLabel = "S${episode.seasonNum}E${episode.episodeNum} · ${episode.name}"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.75f)),
        contentAlignment = Alignment.BottomEnd
    ) {
        Card(
            modifier  = Modifier.padding(32.dp).width(420.dp),
            shape     = RoundedCornerShape(16.dp),
            colors    = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 16.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header badge
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text     = "UP NEXT",
                        style    = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color    = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                // Episode info
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text       = episodeLabel,
                        style      = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color      = MaterialTheme.colorScheme.onSurface,
                        maxLines   = 2,
                        overflow   = TextOverflow.Ellipsis
                    )
                    if (!seriesName.isNullOrEmpty()) {
                        Text(
                            text  = seriesName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Countdown bar
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        progress    = { progress },
                        modifier    = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                        color       = MaterialTheme.colorScheme.primary,
                        trackColor  = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Text(
                        text  = "Auto-playing in ${secondsLeft}s",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick  = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape    = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Dismiss", fontSize = 12.sp)
                    }
                    Button(
                        onClick  = onPlayNow,
                        modifier = Modifier.weight(1f).focusRequester(playFocus),
                        shape    = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Play Now", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

// ── TrackItem ─────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackItem(track: Track, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    var isFocused by remember { mutableStateOf(false) }
    Surface(
        onClick      = onClick,
        modifier     = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown &&
                    (e.key == Key.Enter || e.key == Key.DirectionCenter || e.key == Key.NumPadEnter)
                ) { onClick(); true } else false
            }
            .border(
                width = if (isFocused) 2.dp else 0.dp,
                color = if (isFocused) accent else Color.Transparent,
                shape = RoundedCornerShape(4.dp)
            ),
        color        = when {
            isFocused        -> accent.copy(alpha = 0.45f)
            track.isSelected -> accent.copy(alpha = 0.25f)
            else             -> Color.Transparent
        },
        contentColor = Color.White
    ) {
        Row(
            modifier              = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment     = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text       = track.label,
                    style      = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (track.isSelected || isFocused) FontWeight.Bold else FontWeight.Normal,
                    color      = if (track.isSelected || isFocused) accent else Color.White
                )
                if (track.language != track.label && track.language != "Off") {
                    Text(
                        text  = track.language,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.55f)
                    )
                }
            }
            if (track.isSelected) Icon(Icons.Default.Check, contentDescription = "Selected", tint = accent)
            else if (isFocused) Icon(Icons.Default.ChevronRight, contentDescription = null, tint = accent)
        }
    }
}

// ── OnlineSearchState ─────────────────────────────────────────────────────────

private sealed interface OnlineSearchState {
    object Idle        : OnlineSearchState
    object Loading     : OnlineSearchState
    object Downloading : OnlineSearchState
    object NoResults   : OnlineSearchState
    data class Results(val results: List<SubtitleLanguage>) : OnlineSearchState
    data class Error(val message: String) : OnlineSearchState
}

// ── SubtitleResultRow ─────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubtitleResultRow(subtitle: SubtitleLanguage, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    var isFocused by remember { mutableStateOf(false) }
    Surface(
        onClick      = onClick,
        modifier     = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .border(
                width = if (isFocused) 2.dp else 0.dp,
                color = if (isFocused) accent else Color.Transparent,
                shape = RoundedCornerShape(4.dp)
            ),
        color        = if (isFocused) accent.copy(alpha = 0.45f) else Color.Transparent,
        contentColor = Color.White
    ) {
        Row(
            modifier              = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment     = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text  = "${subtitle.code.uppercase()} — ${subtitle.name}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White
                )
                if (!subtitle.releaseName.isNullOrBlank()) {
                    Text(
                        text     = subtitle.releaseName!!,
                        style    = MaterialTheme.typography.bodySmall,
                        color    = Color.White.copy(alpha = 0.55f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(Icons.Default.Download, contentDescription = null, tint = accent)
        }
    }
}

// ── MediaSheet ────────────────────────────────────────────────────────────────

@OptIn(UnstableApi::class)
@Composable
private fun MediaSheet(
    player: Player, isMovieOrEpisode: Boolean, movieId: String?, episodeId: String?, seriesId: String?,
    channelUrl: String, viewModel: PlayerViewModel,
    scope: kotlinx.coroutines.CoroutineScope, onDismiss: () -> Unit,
) {
    val panelFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(100)
        try { panelFocus.requestFocus() } catch (_: Exception) {}
    }
    var searchState by remember { mutableStateOf<OnlineSearchState>(OnlineSearchState.Idle) }
    var searchJob   by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // Re-request panel focus when search state changes — prevents D-pad focus trap on TV
    LaunchedEffect(searchState) {
        if (searchState !is OnlineSearchState.Idle) {
            delay(100)
            try { panelFocus.requestFocus() } catch (_: Exception) {}
        }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true)
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(onClick = onDismiss)
            )
        val scrollState = rememberScrollState()
        Surface(
            modifier     = Modifier
                .fillMaxHeight()
                .width(360.dp),
            color        = Color(0x80141414),
            contentColor = Color.White
        ) {
        val tracks                   = player.currentTracks
        val trackSelectionParameters = player.trackSelectionParameters
        val textDisabled             = trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)

        val audioTracks = remember(tracks) {
            buildList {
                for (i in 0 until tracks.groups.size) {
                    val group = tracks.groups[i]
                    if (group.type == C.TRACK_TYPE_AUDIO) for (j in 0 until group.length) {
                        val format = group.getTrackFormat(j)
                        add(Track(TrackType.AUDIO, i, j, format.language ?: "Unknown", format.label ?: format.language ?: "Audio ${j + 1}", group.isTrackSelected(j)))
                    }
                }
            }
        }
        val subtitleTracks = remember(tracks) {
            buildList {
                for (i in 0 until tracks.groups.size) {
                    val group = tracks.groups[i]
                    if (group.type == C.TRACK_TYPE_TEXT) for (j in 0 until group.length) {
                        val format = group.getTrackFormat(j)
                        add(Track(TrackType.SUBTITLE, i, j, format.language ?: "Unknown", format.label ?: format.language ?: "Subtitle ${j + 1}", group.isTrackSelected(j)))
                    }
                }
            }
        }

        val availableLanguages = remember { listOf("en" to "English", "fr" to "French", "de" to "German", "es" to "Spanish", "it" to "Italian", "ar" to "Arabic", "nl" to "Dutch", "pt" to "Portuguese", "pl" to "Polish", "sv" to "Swedish") }
        val savedLanguage     by viewModel.subtitlePreferences.preferredLanguage.collectAsState(initial = "en")
        var selectedLanguage  by remember(savedLanguage) { mutableStateOf(savedLanguage) }
        var searchExpanded    by remember { mutableStateOf(false) }
        var contentOriginalLanguage by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(movieId, episodeId, seriesId) {
            contentOriginalLanguage = when {
                movieId != null && movieId != "catchup" -> viewModel.getMovieById(movieId)?.originalLanguage
                episodeId != null -> seriesId?.let { viewModel.getSeriesById(it)?.originalLanguage }
                else -> null
            }
        }

        Column(modifier = Modifier.fillMaxWidth().verticalScroll(scrollState)) {
            Box(modifier = Modifier.size(1.dp).focusRequester(panelFocus).focusable())
            Text(
                text       = "Audio & Subtitles",
                style      = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier   = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            // ── AUDIO ──────────────────────────────────────────────────────────
            Text(
                text     = "AUDIO",
                style    = MaterialTheme.typography.labelSmall,
                color    = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            if (audioTracks.isEmpty()) {
                Text(
                    text     = "No audio tracks available",
                    style    = MaterialTheme.typography.bodyMedium,
                    color    = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.padding(16.dp)
                )
            } else {
                audioTracks.forEach { track ->
                    TrackItem(track = track, onClick = {
                        player.trackSelectionParameters = trackSelectionParameters.buildUpon()
                            .setOverrideForType(TrackSelectionOverride(tracks.groups[track.groupIndex].mediaTrackGroup, track.trackIndex))
                            .build()
                        onDismiss()
                    })
                }
            }

            // ── SUBTITLES ─────────────────────────────────────────────────────
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text(
                text     = "SUBTITLES",
                style    = MaterialTheme.typography.labelSmall,
                color    = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            TrackItem(
                track   = Track(TrackType.SUBTITLE, -1, -1, "Off", "Off", textDisabled || subtitleTracks.none { it.isSelected }),
                onClick = {
                    player.trackSelectionParameters = trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
                    onDismiss()
                }
            )
            subtitleTracks.forEach { track ->
                TrackItem(track = track, onClick = {
                    player.trackSelectionParameters = trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setOverrideForType(TrackSelectionOverride(tracks.groups[track.groupIndex].mediaTrackGroup, track.trackIndex))
                        .build()
                    onDismiss()
                })
            }

            // ── SEARCH ONLINE (VOD / series only) ────────────────────────────
            if (isMovieOrEpisode) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            searchExpanded = !searchExpanded
                            if (!searchExpanded) searchState = OnlineSearchState.Idle
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment     = Alignment.CenterVertically
                ) {
                    Text("Search online subtitles", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Icon(
                        imageVector        = if (searchExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null
                    )
                }
                if (searchExpanded) {
                    Text(
                        text     = "Language",
                        style    = MaterialTheme.typography.labelSmall,
                        color    = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                    Row(
                        modifier              = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        availableLanguages.forEach { (code, name) ->
                            FilterChip(
                                selected = code == selectedLanguage,
                                onClick  = { selectedLanguage = code },
                                label    = { Text(name) }
                            )
                        }
                    }
                    Button(
                        onClick  = {
                            if (searchState is OnlineSearchState.Loading) {
                                // Cancel in-flight search
                                searchJob?.cancel(); searchJob = null
                                searchState = OnlineSearchState.Idle
                                return@Button
                            }
                            searchJob = scope.launch {
                                viewModel.subtitlePreferences.savePreferredLanguage(selectedLanguage)
                                searchState = OnlineSearchState.Loading
                                try {
                                    val results: List<SubtitleLanguage> = kotlinx.coroutines.withTimeout(15_000L) {
                                        when {
                                            movieId != null   -> {
                                                val movie = viewModel.getMovieById(movieId)
                                                viewModel.subtitleManager.searchMovieSubtitles(movie?.name ?: "", movie?.releaseDate?.take(4), selectedLanguage)
                                            }
                                            episodeId != null -> {
                                                val episode = viewModel.getEpisodeById(episodeId)
                                                val series  = seriesId?.let { viewModel.getSeriesById(it) }
                                                if (episode != null && series != null)
                                                    viewModel.subtitleManager.searchEpisodeSubtitles(series.name, episode.seasonNum, episode.episodeNum, selectedLanguage)
                                                else emptyList()
                                            }
                                            else -> emptyList()
                                        }
                                    }
                                    searchState = if (results.isEmpty()) OnlineSearchState.NoResults else OnlineSearchState.Results(results)
                                } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                                    searchState = OnlineSearchState.Error("Search timed out")
                                } catch (e: Exception) {
                                    if (e !is kotlinx.coroutines.CancellationException) {
                                        searchState = OnlineSearchState.Error(e.message ?: "Search failed")
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
                        enabled  = searchState !is OnlineSearchState.Downloading
                    ) { Text(if (searchState is OnlineSearchState.Loading) "Cancel" else "Search") }

                    when (val state = searchState) {
                        is OnlineSearchState.Idle       -> {}
                        is OnlineSearchState.Loading    -> Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        is OnlineSearchState.Downloading -> Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Downloading…")
                        }
                        is OnlineSearchState.NoResults  -> Text("No subtitles found", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.55f), modifier = Modifier.padding(16.dp))
                        is OnlineSearchState.Error      -> Text(state.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
                        is OnlineSearchState.Results    -> state.results.forEach { sub ->
                            SubtitleResultRow(subtitle = sub, onClick = {
                                searchState = OnlineSearchState.Downloading
                                scope.launch {
                                    val cacheKey = movieId ?: episodeId ?: "unknown"
                                    when (val result = viewModel.subtitleManager.downloadSubtitle(sub, cacheKey)) {
                                        is SubtitleResult.Success -> {
                                            val subtitleConfig = MediaItem.SubtitleConfiguration.Builder(android.net.Uri.fromFile(result.file))
                                                .setMimeType(androidx.media3.common.MimeTypes.APPLICATION_SUBRIP)
                                                .setLanguage(sub.code)
                                                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                                                .build()
                                            val currentPosition = player.currentPosition
                                            val newMediaItem    = MediaItem.Builder().setUri(channelUrl).setSubtitleConfigurations(listOf(subtitleConfig)).build()
                                            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
                                            player.setMediaItem(newMediaItem, currentPosition)
                                            player.prepare()
                                            player.play()
                                            onDismiss()
                                        }
                                        is SubtitleResult.Error -> searchState = OnlineSearchState.Error(result.message)
                                    }
                                }
                            })
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
        } // end Surface
        } // end Row
    } // end Dialog
}


// ── Helpers ───────────────────────────────────────────────────────────────────

private fun formatDuration(ms: Long): String {
    val totalSeconds = ms / 1000
    val hours        = totalSeconds / 3600
    val minutes      = (totalSeconds % 3600) / 60
    val seconds      = totalSeconds % 60
    return if (hours > 0) String.format("%d:%02d:%02d", hours, minutes, seconds)
    else String.format("%d:%02d", minutes, seconds)
}

private data class Track(val type: TrackType, val groupIndex: Int, val trackIndex: Int, val language: String, val label: String, val isSelected: Boolean)
private enum class TrackType { AUDIO, SUBTITLE }

