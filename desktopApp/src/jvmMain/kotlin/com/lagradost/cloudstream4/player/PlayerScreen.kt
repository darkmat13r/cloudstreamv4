package com.lagradost.cloudstream4.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.geometry.Offset
import com.lagradost.cloudstream4.core.designsystem.primitive.ProgressRule
import com.lagradost.cloudstream4.core.designsystem.state.StateAction
import com.lagradost.cloudstream4.core.designsystem.state.StatePrompt
import com.lagradost.cloudstream4.core.designsystem.state.StateView
import com.lagradost.cloudstream4.core.designsystem.desktop.DesktopButtonTone
import com.lagradost.cloudstream4.core.designsystem.desktop.DesktopDimens
import com.lagradost.cloudstream4.core.designsystem.desktop.DesktopIconButton
import com.lagradost.cloudstream4.core.designsystem.desktop.DesktopMotion
import com.lagradost.cloudstream4.core.designsystem.desktop.DesktopButton
import com.lagradost.cloudstream4.core.designsystem.icon.CloudStreamIcons
import com.lagradost.cloudstream4.core.designsystem.icon.CloudStreamIconSize
import com.lagradost.cloudstream4.core.strings.generated.resources.Res
import com.lagradost.cloudstream4.core.strings.generated.resources.audio_tracks
import com.lagradost.cloudstream4.core.strings.generated.resources.error_loading_links_toast
import com.lagradost.cloudstream4.core.strings.generated.resources.go_back
import com.lagradost.cloudstream4.core.strings.generated.resources.loading
import com.lagradost.cloudstream4.core.strings.generated.resources.no_subtitles
import com.lagradost.cloudstream4.core.strings.generated.resources.pause
import com.lagradost.cloudstream4.core.strings.generated.resources.player_enter_fullscreen
import com.lagradost.cloudstream4.core.strings.generated.resources.player_exit_fullscreen
import com.lagradost.cloudstream4.core.strings.generated.resources.player_fit_title
import com.lagradost.cloudstream4.core.strings.generated.resources.player_mute
import com.lagradost.cloudstream4.core.strings.generated.resources.player_subtitles_settings
import com.lagradost.cloudstream4.core.strings.generated.resources.player_unmute
import com.lagradost.cloudstream4.core.strings.generated.resources.resume
import com.lagradost.cloudstream4.core.strings.generated.resources.player_hud_seek_back
import com.lagradost.cloudstream4.core.strings.generated.resources.player_hud_seek_forward
import com.lagradost.cloudstream4.core.strings.generated.resources.source_error
import com.lagradost.cloudstream4.core.strings.generated.resources.video_source
import com.lagradost.cloudstream4.core.theme.CloudStreamTheme
import com.lagradost.cloudstream4.feature.detail.StreamLink
import com.lagradost.cloudstream4.media.model.SubtitleCue
import com.lagradost.cloudstream4.media.model.SubtitleTrack
import com.lagradost.cloudstream4.feature.player.HudSkip
import kotlin.concurrent.thread
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/**
 * The desktop player (`docs/plans/desktop-design.md`): full-bleed video, one seek track, transport, and
 * volume and subtitles. Space pauses, left and right skip, up and down change the volume, M mutes, C opens
 * the subtitle list, A the audio tracks when there is more than one, S the list of sources, R how the picture fits the
 * window, F or Cmd+F toggles full screen; Escape is the window's.
 *
 * Lives in `:desktopApp` rather than a shared module because
 * it is bound to [VlcPlayer].
 *
 * @param player started and released by this screen, so leaving it stops the audio. Choosing another source replaces
 *   it, because a host plays one stream, and the screen and its subtitles stay.
 * @param onBack leaves the screen, which is also what the end of the stream does.
 * @param setEscape told what Escape should do now, as `HomeHost` is.
 * @param startAtMillis where to start, from the library (`KMP-26`). Zero plays from the beginning.
 *   See [ResumeSeek].
 * @param onProgress told the position as the player reports it. Storage is the host's: this screen
 *   writes nothing, and the host decides which of these reports is worth keeping.
 * @param clock,session,switcher passed in so a check can read what this screen is showing.
 * @param arrivingSubtitles the tracks the search behind [link] has found so far, each time it finds more.
 * @param fullscreen the window's full screen, left when this screen closes. Null with no window to fill, as
 *   in a check, and then there is no control for it.
 * @param links the streams the search behind [link] has found so far, each time it finds more.
 * @param openPlayer a new player for a source someone chose. Null where sources cannot be switched, and then there
 *   is no selector for it, and nothing moves on by itself either.
 * @param seekMillis how far the arrow keys and the skip buttons move: Settings' Seek amount (`KMP-96`).
 * @param start how a player starts its stream: [VlcPlayer.play] with the link's address, or, for a downloaded file,
 *   [VlcPlayer.playFile], which has no address to send (`KMP-74`).
 * @param skipStamps the episode's skip stamps, asked for once the stream's length is known (`KMP-86`). Null asks nothing.
 *   While the playhead is in one, Skip shows; it seeks past the stamp, or plays the next episode when the stamp runs to
 *   the end and there is one, as Android's does.
 *
 * ## When a stream fails
 *
 * It fails when its host cannot start it, libVLC gives up on it, or it ends without a single frame. The screen then
 * moves to the best link it has not yet tried ([SourceSwitcher]), at the same position, without asking, and says
 * `Source error` with the name of the one that failed, as the Android player's toast does before it moves on. Each
 * link is tried by itself once; when there is none left the failure stays on screen, the state it always had, and a
 * link that arrives after that is tried in turn. The subtitle session is the screen's, so it carries over, and so does
 * an audio track someone chose, matched by name or language ([AudioChoice]).
 */
@Composable
internal fun PlayerScreen(
    player: VlcPlayer,
    title: String,
    link: StreamLink,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    meta: String? = null,
    setEscape: (() -> Unit) -> Unit = {},
    startAtMillis: Long = 0L,
    onProgress: (positionMillis: Long, durationMillis: Long) -> Unit = { _, _ -> },
    clock: PlaybackClock = remember { PlaybackClock() },
    session: SubtitleSession? = null,
    arrivingSubtitles: Flow<List<SubtitleTrack>> = emptyFlow(),
    fullscreen: PlayerFullscreen? = null,
    links: Flow<List<StreamLink>> = emptyFlow(),
    openPlayer: (() -> VlcPlayer?)? = null,
    switcher: SourceSwitcher = remember(player, link) { SourceSwitcher(link) },
    seekMillis: Long = PlayerScreenDefaults.SkipMillis,
    upNext: UpNext? = null,
    autoplayNext: Boolean = true,
    onPlayNext: () -> Unit = {},
    artwork: @Composable (String) -> Unit = {},
    keepFullscreen: () -> Boolean = { false },
    start: (VlcPlayer, StreamLink) -> Boolean = ::playLink,
    skipStamps: SkipStampSource? = null,
) {
    var playback by remember(player, link) { mutableStateOf(Playback(player, link, startAtMillis)) }
    val audioChoice = remember(player, link) { AudioChoice() }
    // Keyed so a new player starts from its own values. Otherwise the first frame drawn would be the released player's.
    val frame = key(playback) { playback.player.frame.collectAsState().value }
    val pictureSize = key(playback) { playback.player.pictureSize.collectAsState().value }
    val status = key(playback) { playback.player.status.collectAsState().value }
    val audio = key(playback) { playback.player.audio.collectAsState().value }
    // Per stream: a new one has not failed to start just because the last one did.
    var started by remember(playback) { mutableStateOf(true) }
    // Whether this stream has shown anything. One that ends without a frame never played, so it failed.
    var framed by remember(playback) { mutableStateOf(false) }
    LaunchedEffect(playback, frame != null) { if (frame != null) framed = true }
    LaunchedEffect(playback) {
        val current = playback
        // Off the UI thread: play() looks the stream's name up again (BUG-90), which can take seconds.
        started = withContext(Dispatchers.IO) { start(current.player, current.link) }
    }
    DisposableEffect(playback) {
        val current = playback
        // Off the UI thread: stopping libVLC blocks, and can take seconds on a stalled stream.
        onDispose { thread(isDaemon = true, name = "vlc-release") { current.player.release() } }
    }
    KeepDisplayAwake(status.playing)
    // Kept when the next episode takes this one's place (`KMP-94`): the window stays as the viewer had it.
    DisposableEffect(fullscreen) { onDispose { if (!keepFullscreen()) fullscreen?.leave() } }
    // With an episode after this one, its card decides what the end does (`KMP-94`).
    LaunchedEffect(status.finished, framed) { if (status.finished && framed && upNext == null) onBack() }
    LaunchedEffect(playback, clock) { playback.player.status.collect(clock::onStatus) }
    val progress by rememberUpdatedState(onProgress)
    LaunchedEffect(playback) {
        val current = playback
        current.player.status.collect { reported ->
            if (current.resume.onStatus(reported, current.player::seekTo)) {
                progress(reported.positionMillis, reported.lengthMillis)
            }
        }
    }
    val scope = rememberCoroutineScope()
    val subtitles = session ?: remember(link) {
        SubtitleSession(link.subtitles, HttpSubtitleLoader(), scope, desktopSubtitlePreference)
    }
    LaunchedEffect(subtitles, arrivingSubtitles) { arrivingSubtitles.collect(subtitles::offer) }
    LaunchedEffect(subtitles, playback) { subtitles.offer(playback.link.subtitles) }
    LaunchedEffect(playback) {
        val current = playback
        val listed = current.player.audio.first { it.tracks.isNotEmpty() }
        audioChoice.match(listed)?.let(current.player::selectAudioTrack)
    }
    val failed = streamFailed(started, status, framed)
    LaunchedEffect(playback, failed) { if (failed) switcher.onFailed(playback.link) }
    val found by produceState(emptyList<StreamLink>(), links) { links.collect { value = it } }
    // Keyed on what has been found, so a link arriving after everything else failed is still tried.
    LaunchedEffect(playback, failed, found) {
        val open = openPlayer ?: return@LaunchedEffect
        if (!failed) return@LaunchedEffect
        val (next, opened) = switcher.fallThrough(playback.link, found, open) ?: return@LaunchedEffect
        playback = Playback(opened, next, playback.resume.resumePoint(status.positionMillis))
    }
    val sources = openPlayer?.let { open ->
        PlayerSources(found, playback.link, switcher.failed, playback.resume.resumePoint(status.positionMillis)) { chosen ->
            switcher.choose(chosen, open)?.let { opened ->
                playback = Playback(opened, chosen, playback.resume.resumePoint(status.positionMillis))
            }
        }
    }
    val skip = rememberSkip(skipStamps, status, hasNext = upNext != null, playback.player, onPlayNext)
    PlayerContent(
        frame = frame,
        pictureSize = pictureSize,
        status = status.copy(failed = failed),
        // `DS-23` M1: the title and the episode. The source and its quality are the Source selector's value.
        caption = title,
        meta = hudMeta(meta, playback.link.sourceName(), hasSourceSelector = sources != null),
        controls = playback.player,
        subtitles = subtitles,
        clock = clock,
        onBack = onBack,
        setEscape = setEscape,
        modifier = modifier,
        fullscreen = fullscreen,
        volume = desktopPlayerVolume,
        audio = audio,
        fit = desktopPictureFit,
        sources = sources,
        fellThrough = switcher.fellThrough,
        onAudioChosen = audioChoice::chosen,
        seekMillis = seekMillis,
        upNext = upNext,
        autoplayNext = autoplayNext,
        onPlayNext = onPlayNext,
        artwork = artwork,
        skip = skip.hud,
        onSkip = skip.onSkip,
    )
}

/** One stream in one host. */
private class Playback(val player: VlcPlayer, val link: StreamLink, startAtMillis: Long) {
    val resume = ResumeSeek(startAtMillis)
}

/** The screen itself, over whatever supplies frames and status, so a test can press its keys. */
/** A stream's start: its address, and what the provider said to send with it. */
internal fun playLink(player: VlcPlayer, link: StreamLink): Boolean =
    player.play(link.url, link.referer, link.userAgent, link.audioUrl)

@OptIn(ExperimentalComposeUiApi::class) // onPointerEvent: the only way to see a mouse move, for the HUD.
@Composable
internal fun PlayerContent(
    frame: ImageBitmap?,
    status: PlayerStatus,
    caption: String,
    controls: PlayerControls,
    subtitles: SubtitleSession,
    clock: PlaybackClock,
    onBack: () -> Unit,
    setEscape: (() -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    pictureSize: IntSize? = null,
    fullscreen: PlayerFullscreen? = null,
    volume: PlayerVolume = remember { PlayerVolume() },
    audio: AudioTracks = AudioTracks(),
    fit: PictureFitChoice = remember { PictureFitChoice() },
    sources: PlayerSources? = null,
    fellThrough: FallThrough? = null,
    onAudioChosen: (AudioTrack) -> Unit = {},
    meta: String? = null,
    skip: HudSkip? = null,
    onSkip: () -> Unit = {},
    hudIdle: HudIdle = HudIdle.Real,
    seekMillis: Long = PlayerScreenDefaults.SkipMillis,
    upNext: UpNext? = null,
    autoplayNext: Boolean = true,
    onPlayNext: () -> Unit = {},
    upNextTick: UpNextTick = UpNextTick.Real,
    artwork: @Composable (String) -> Unit = {},
) {
    LaunchedEffect(controls, volume.audible) { controls.setVolume(volume.audible) }
    val tracks by subtitles.tracks.collectAsState()
    val selection by subtitles.selection.collectAsState()
    val failures by subtitles.failures.collectAsState()
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    // Counts pointer moves and keys: each one restarts the wait before the HUD leaves.
    var lastActivity by remember { mutableLongStateOf(0L) }
    // Where the pointer last really was. Compose re-sends hover when something moves under a still pointer, as Skip does
    // when the HUD leaves; counting that as a move would bring the HUD straight back, so only a new position counts.
    var pointerAt by remember { mutableStateOf<Offset?>(null) }
    val pointerMoved: (PointerEvent) -> Unit = { event ->
        val at = event.changes.first().position
        if (at != pointerAt) {
            pointerAt = at
            lastActivity++
        }
    }
    var hudVisible by remember { mutableStateOf(true) }
    var pickerOpen by remember { mutableStateOf(false) }
    var fitOpen by remember { mutableStateOf(false) }
    var audioWanted by remember { mutableStateOf(false) }
    val audioOpen = audioWanted && audio.choosable && !status.failed
    var sourcesOpen by remember { mutableStateOf(false) }
    val listOpen = pickerOpen || fitOpen || audioOpen || sourcesOpen
    val failed = status.failed
    val fullscreenOn = fullscreen?.on == true
    // `KMP-94`, `DS-23` M13 and M16: one count per time the card comes, so seeking back out of the credits starts it over.
    val cardDue = upNext != null && !failed && upNextDue(status)
    val countdown = remember(upNext, cardDue) { if (cardDue) UpNextCountdown(autoplayNext) else null }
    LaunchedEffect(countdown, autoplayNext) { countdown?.autoplayChanged(autoplayNext) }
    var pointerOnCard by remember(countdown) { mutableStateOf(false) }
    val counting = upNextCounts(status)
    val playNext by rememberUpdatedState(onPlayNext)
    // A second at a time, only in the episode's last ten (`upNextCounts`), and only while nothing holds it: a panel open,
    // or the pointer on the card. A hold cancels the second under way, so the count goes on from the same number.
    LaunchedEffect(countdown, countdown?.left, counting, listOpen, pointerOnCard) {
        val count = countdown ?: return@LaunchedEffect
        if (!counting || count.left == null || count.starting || listOpen || pointerOnCard) return@LaunchedEffect
        upNextTick.second()
        if (count.tick()) playNext()
    }
    // × puts the card away; at the end of the stream that leaves nothing to stay for.
    LaunchedEffect(countdown?.dismissed, status.finished) {
        if (countdown?.dismissed == true && status.finished) onBack()
    }
    SideEffect {
        setEscape {
            when {
                pickerOpen -> pickerOpen = false
                fitOpen -> fitOpen = false
                audioOpen -> audioWanted = false
                sourcesOpen -> sourcesOpen = false
                // As Cancel: the card stays, without counting.
                countdown?.left != null && countdown.starting.not() -> countdown.cancel()
                fullscreenOn -> fullscreen?.toggle()
                else -> onBack()
            }
        }
    }
    // Focus goes back to the root before a focused button leaves the composition, including the pause
    // button a failure removes. Otherwise it is cleared rather than moved, and the root's key handler
    // stops seeing any key, so Space and the arrows go dead. The list takes focus while it is open.
    LaunchedEffect(focus, failed, listOpen) { if (!listOpen) runCatching { focus.requestFocus() } }
    LaunchedEffect(lastActivity, status.playing, listOpen) {
        hudVisible = true
        if (status.playing && !listOpen) {
            hudIdle.await()
            runCatching { focus.requestFocus() }
            hudVisible = false
        }
    }
    val hudShown = hudVisible || failed || listOpen
    // Held while the list is open. It grows upward from its foot, so a track arriving would slide the row under the
    // pointer just as it is clicked. An empty list has no rows to slide, so the first tracks do appear in it.
    val listed = remember(pickerOpen, tracks.isEmpty()) { tracks }
    val audioListed = remember(audioOpen) { audio.tracks }
    // Likewise, and it is never empty, because the source playing is on it.
    val listedSources = remember(sourcesOpen) { sources?.links.orEmpty() }
    val seekBy: (Long) -> Unit = { delta ->
        clock.onSeekBy(delta)
        controls.seekBy(delta)
    }
    val seekTo: (Float) -> Unit = { fraction ->
        clock.onSeekTo(fraction)
        controls.seekTo(fraction)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CloudStreamTheme.colors.bg)
            .focusRequester(focus)
            .focusable()
            // `DS-23` M2: the pointer goes with the HUD, and any move brings both back.
            .pointerHoverIcon(playerPointer(hudShown))
            // A pointer coming into the window counts too: it arrives as Enter, before any Move.
            .onPointerEvent(PointerEventType.Enter) { pointerMoved(it) }
            .onPointerEvent(PointerEventType.Move) { pointerMoved(it) }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                lastActivity++
                if (listOpen) {
                    // The list has the keys now. Space and Enter are its rows', the arrows move between them.
                    return@onPreviewKeyEvent when (event.key) {
                        Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
                        Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
                        Key.C -> {
                            pickerOpen = false
                            true
                        }
                        Key.A -> {
                            audioWanted = false
                            true
                        }
                        Key.R -> {
                            fitOpen = false
                            true
                        }
                        Key.S -> {
                            sourcesOpen = false
                            true
                        }
                        else -> false
                    }
                }
                when (event.key) {
                    Key.Spacebar -> controls.togglePause()
                    Key.DirectionLeft -> seekBy(-seekMillis)
                    Key.DirectionRight -> seekBy(seekMillis)
                    Key.DirectionUp -> volume.step(PlayerVolume.STEP)
                    Key.DirectionDown -> volume.step(-PlayerVolume.STEP)
                    Key.M -> volume.toggleMute()
                    Key.C -> if (!failed) pickerOpen = true
                    Key.A -> if (audio.choosable && !failed) audioWanted = true
                    Key.R -> fitOpen = true
                    Key.S -> if (sources != null) sourcesOpen = true else return@onPreviewKeyEvent false
                    // F alone or with Cmd: the modifier is not read, so both come here.
                    Key.F -> fullscreen?.toggle() ?: return@onPreviewKeyEvent false
                    else -> return@onPreviewKeyEvent false
                }
                true
            },
    ) {
        frame?.let { image ->
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = fit.current.contentScale(pictureSize),
                filterQuality = FilterQuality.Low,
                modifier = Modifier.fillMaxSize(),
            )
        }
        val timeline = (selection as? SubtitleSelection.Showing)?.timeline
        val cues by produceState(emptyList<SubtitleCue>(), timeline, clock) {
            value = emptyList()
            if (timeline != null) {
                while (true) {
                    value = timeline.activeAt(clock.positionMillis())
                    delay(PlayerScreenDefaults.CueTickMillis)
                }
            }
        }
        val topInset by animateDpAsState(if (hudShown) PlayerScreenDefaults.HudTopInset else 0.dp, DesktopMotion.spec())
        val bottomInset by animateDpAsState(if (hudShown) PlayerScreenDefaults.HudBottomInset else 0.dp, DesktopMotion.spec())
        SubtitleOverlay(
            cues = cues,
            pictureSize = pictureSize ?: frame?.let { IntSize(it.width, it.height) },
            topInset = topInset,
            bottomInset = bottomInset,
            fit = fit.current,
        )
        // `KMP-135`, the owner's ask: a click where there is no control hides the controls, and another brings them
        // back, as a tap does on the iPad. Under the HUD, so its controls take their own clicks; the pointer still
        // brings the HUD back when it moves. A failure or an open list keeps it up.
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        if (hudVisible) {
                            hudVisible = false
                        } else {
                            hudVisible = true
                            lastActivity++
                        }
                    },
                )
            },
        )
        // Not over the list: the row it came from is saying the same thing.
        if (!listOpen) SubtitleNotice(selection, bottomInset)
        // Nor this: the list's failed row says it too.
        if (!listOpen) SourceNotice(fellThrough, bottomInset)
        AnimatedVisibility(
            visible = hudShown,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Hud(
                caption = caption,
                meta = meta,
                // `DS-23` M4: a panel takes the right of the window, and the controls centre in the room left of it.
                endInset = if (listOpen) DesktopDimens.SidePanelWidth else 0.dp,
                status = status,
                onTogglePause = controls::togglePause,
                onSeekTo = seekTo,
                onSeekBy = seekBy,
                seekMillis = seekMillis,
                onBack = onBack,
                volumeControl = { withRule -> VolumeControl(volume, withRule) },
                selectors = {
                    // First, and there through loading and failure: it is what artboard 7d's error banner points at.
                    if (sources != null) {
                        PlayerSelector(
                            label = stringResource(Res.string.video_source),
                            value = sources.current.sourceName(),
                            onClick = {
                                pickerOpen = false
                                fitOpen = false
                                audioWanted = false
                                sourcesOpen = !sourcesOpen
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (!failed) {
                        PlayerSelector(
                            label = stringResource(Res.string.player_subtitles_settings),
                            value = selection.track()?.label ?: stringResource(Res.string.no_subtitles),
                            onClick = {
                                fitOpen = false
                                audioWanted = false
                                sourcesOpen = false
                                pickerOpen = !pickerOpen
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (audio.choosable && !failed) {
                        PlayerSelector(
                            label = stringResource(Res.string.audio_tracks),
                            value = audio.playing?.readout ?: stringResource(Res.string.loading),
                            onClick = {
                                pickerOpen = false
                                fitOpen = false
                                sourcesOpen = false
                                audioWanted = !audioWanted
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    PlayerSelector(
                        label = stringResource(Res.string.player_fit_title),
                        value = stringResource(fit.current.words()),
                        onClick = {
                            pickerOpen = false
                            audioWanted = false
                            sourcesOpen = false
                            fitOpen = !fitOpen
                        },
                        modifier = Modifier.weight(1f),
                    )
                },
                fullscreenControl = {
                    if (fullscreen != null) {
                        DesktopIconButton(
                            icon = if (fullscreenOn) CloudStreamIcons.ExitFullscreen else CloudStreamIcons.EnterFullscreen,
                            contentDescription = stringResource(
                                if (fullscreenOn) Res.string.player_exit_fullscreen else Res.string.player_enter_fullscreen,
                            ),
                            onClick = fullscreen::toggle,
                            tone = DesktopButtonTone.Quiet,
                        )
                    }
                },
            )
        }
        // `DS-23` M3: not part of the HUD, so it stays while the HUD is hidden; it is what the moment is for. Only while
        // the stream says there is something to skip (`KMP-86` gives the Mac that data), so it is never a dead control.
        val showCard = countdown != null && upNext != null && !countdown.dismissed && !listOpen
        if (showCard && countdown != null && upNext != null) {
            UpNextCard(
                upNext = upNext,
                countdown = countdown,
                counting = counting,
                onPlayNow = { if (countdown.playNow()) playNext() },
                onPointerOnCard = { pointerOnCard = it },
                artwork = artwork,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = DesktopDimens.WindowMargin,
                        bottom = maxOf(bottomInset + DesktopDimens.RelatedGap, DesktopDimens.WindowMargin),
                    ),
            )
        }
        // The card is the credits' one control; Skip has nothing to skip past it.
        if (skip != null && !listOpen && !showCard) {
            DesktopButton(
                label = skip.label,
                onClick = onSkip,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    // Never below the window's margin, even while the HUD's inset is still growing back from 0.
                    .padding(end = DesktopDimens.WindowMargin, bottom = maxOf(bottomInset, DesktopDimens.WindowMargin)),
            )
        }
        if (audioOpen) {
            AudioTrackPicker(
                audio = audio.copy(tracks = audioListed),
                onSelect = { track ->
                    controls.selectAudioTrack(track.id)
                    onAudioChosen(track)
                    audioWanted = false
                },
                onDismiss = { audioWanted = false },
            )
        }
        if (fitOpen) {
            PictureFitPicker(
                current = fit.current,
                onSelect = { chosen ->
                    fit.choose(chosen)
                    fitOpen = false
                },
                onDismiss = { fitOpen = false },
            )
        }
        if (sourcesOpen && sources != null) {
            SourcePicker(
                links = listedSources,
                sources = sources,
                onSelect = { link ->
                    sourcesOpen = false
                    sources.select(link)
                },
                onDismiss = { sourcesOpen = false },
            )
        }
        if (pickerOpen) {
            SubtitlePicker(
                tracks = listed,
                selection = selection,
                failures = failures,
                onSelect = { track ->
                    subtitles.select(track)
                    pickerOpen = false
                },
                onDismiss = { pickerOpen = false },
            )
        }
    }
}

/**
 * Says what became of a track, then gets out of the way. It lasts a few seconds because the video goes on
 * underneath, and the track's row keeps saying it for as long as anyone looks.
 */
@Composable
private fun BoxScope.SubtitleNotice(selection: SubtitleSelection, bottomInset: Dp) {
    val failure = selection as? SubtitleSelection.Failed
    var shown by remember { mutableStateOf<SubtitleFailure?>(null) }
    LaunchedEffect(failure) {
        shown = failure?.reason
        if (failure != null) {
            delay(PlayerScreenDefaults.NoticeMillis)
            shown = null
        }
    }
    val reason = shown ?: return
    BasicText(
        text = stringResource(failureWords(reason)),
        style = CloudStreamTheme.typography.body.copy(color = CloudStreamTheme.colors.ink),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = bottomInset + DesktopDimens.WindowMargin)
            .background(
                CloudStreamTheme.colors.surface.copy(alpha = PlayerScreenDefaults.ControlsAlpha),
                CloudStreamTheme.shapes.medium,
            )
            .padding(horizontal = DesktopDimens.GroupGap, vertical = DesktopDimens.RelatedGap),
    )
}

/**
 * Says that a source failed and the next is being tried, for as long as [SubtitleNotice] says its piece. What is
 * trying is on screen already: the transport says `Loading…`, and the Source selector names it.
 */
@Composable
private fun BoxScope.SourceNotice(fellThrough: FallThrough?, bottomInset: Dp) {
    var shown by remember { mutableStateOf<FallThrough?>(null) }
    LaunchedEffect(fellThrough) {
        shown = fellThrough
        if (fellThrough != null) {
            delay(PlayerScreenDefaults.NoticeMillis)
            shown = null
        }
    }
    val from = shown?.from ?: return
    BasicText(
        text = listOf(stringResource(Res.string.source_error), from.sourceName()).joinToString(SEPARATOR),
        style = CloudStreamTheme.typography.body.copy(color = CloudStreamTheme.colors.ink),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = bottomInset + DesktopDimens.WindowMargin)
            .widthIn(max = PlayerScreenDefaults.ControlsMaxWidth)
            .background(
                CloudStreamTheme.colors.surface.copy(alpha = PlayerScreenDefaults.ControlsAlpha),
                CloudStreamTheme.shapes.medium,
            )
            .padding(horizontal = DesktopDimens.GroupGap, vertical = DesktopDimens.RelatedGap),
    )
}

/**
 * Back and the title at the top, transport floating at the bottom, the picture between them. Under the transport,
 * the selectors say what is playing (artboard 7d). They stay through loading and failure, when they are what is left to do.
 *
 * The controls float on their own surface, so they read over any frame without a heavy scrim across the
 * picture, and they stop growing at [PlayerScreenDefaults.ControlsMaxWidth] so a wide window keeps the
 * play button near the timeline it belongs to.
 */
@Composable
internal fun Hud(
    caption: String,
    status: PlayerStatus,
    meta: String? = null,
    onTogglePause: () -> Unit,
    onSeekTo: (Float) -> Unit,
    onSeekBy: (Long) -> Unit,
    onBack: () -> Unit,
    seekMillis: Long = PlayerScreenDefaults.SkipMillis,
    volumeControl: @Composable (withRule: Boolean) -> Unit = {},
    selectors: @Composable RowScope.() -> Unit = {},
    fullscreenControl: @Composable () -> Unit = {},
    endInset: Dp = 0.dp,
) {
    val colors = CloudStreamTheme.colors
    BoxWithConstraints(Modifier.fillMaxSize().padding(end = endInset)) {
        // `KMP-135`, the owner's ask: seek back, play or pause, and seek forward in the picture's middle, as the Android
        // and iPad players have them. They come and go with the rest of the HUD; nothing to play, none of them.
        if (!status.failed && !(status.buffering && status.lengthMillis == 0L)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PlayerScreenDefaults.CentreGap),
                modifier = Modifier.align(Alignment.Center),
            ) {
                // Bare glyphs, as the owner's reference has them; a soft dark glow behind each keeps it readable over a
                // bright picture, where the centre has no scrim of its own.
                val glow = Modifier.drawBehind {
                    val radius = size.minDimension * PlayerScreenDefaults.CentreGlowReach
                    drawCircle(
                        Brush.radialGradient(
                            listOf(colors.bg.copy(alpha = PlayerScreenDefaults.CentreGlowAlpha), Color.Transparent),
                            center = center,
                            radius = radius,
                        ),
                        radius = radius,
                    )
                }
                DesktopIconButton(
                    icon = CloudStreamIcons.SeekBackward,
                    // No number in the name, so it is true at every Seek amount (`KMP-96`).
                    contentDescription = stringResource(Res.string.player_hud_seek_back),
                    onClick = { onSeekBy(-seekMillis) },
                    tone = DesktopButtonTone.Quiet,
                    size = PlayerScreenDefaults.CentreSkipSize,
                    modifier = glow,
                    iconSize = CloudStreamIconSize.Large,
                )
                DesktopIconButton(
                    icon = if (status.playing) CloudStreamIcons.Pause else CloudStreamIcons.Play,
                    contentDescription = stringResource(if (status.playing) Res.string.pause else Res.string.resume),
                    onClick = onTogglePause,
                    tone = DesktopButtonTone.Quiet,
                    size = PlayerScreenDefaults.CentrePlaySize,
                    modifier = glow,
                    iconSize = CloudStreamIconSize.ExtraLarge,
                )
                DesktopIconButton(
                    icon = CloudStreamIcons.SeekForward,
                    contentDescription = stringResource(Res.string.player_hud_seek_forward),
                    onClick = { onSeekBy(seekMillis) },
                    tone = DesktopButtonTone.Quiet,
                    size = PlayerScreenDefaults.CentreSkipSize,
                    modifier = glow,
                    iconSize = CloudStreamIconSize.Large,
                )
            }
        }
        // `KMP-91`: beside a panel at the smallest window the controls are 392 wide, and a fixed volume rule would
        // leave the seek rule none. Below this the rule gives way; the speaker still mutes and the arrow keys still set it.
        val controlsWidth = minOf(maxWidth - DesktopDimens.WindowMargin * 2, PlayerScreenDefaults.ControlsMaxWidth)
        val volumeRule = controlsWidth >= PlayerScreenDefaults.VolumeRuleMinControlsWidth
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesktopDimens.GroupGap),
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(0f to colors.bg, 1f to Color.Transparent))
                .padding(DesktopDimens.WindowMargin),
        ) {
            DesktopIconButton(CloudStreamIcons.Back, stringResource(Res.string.go_back), onBack)
            // `DS-23` M1: the title, then what is playing of it, quieter. The title keeps its room; the line gives way.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesktopDimens.RelatedGap),
            ) {
                BasicText(
                    text = caption,
                    style = CloudStreamTheme.typography.label.copy(color = colors.ink),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                meta?.let {
                    BasicText(
                        text = it,
                        style = CloudStreamTheme.typography.body.copy(color = colors.ink2),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(DesktopDimens.RelatedGap),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(DesktopDimens.WindowMargin)
                .widthIn(max = PlayerScreenDefaults.ControlsMaxWidth)
                .fillMaxWidth()
                .background(
                    colors.surface.copy(alpha = PlayerScreenDefaults.ControlsAlpha),
                    CloudStreamTheme.shapes.extraLarge,
                )
                .padding(horizontal = DesktopDimens.GroupGap, vertical = DesktopDimens.RelatedGap),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesktopDimens.GroupGap),
                modifier = Modifier.fillMaxWidth().heightIn(min = PlayerScreenDefaults.TransportHeight),
            ) {
                when {
                    status.failed -> BasicText(
                        text = stringResource(Res.string.source_error),
                        style = CloudStreamTheme.typography.body.copy(color = colors.ink),
                    )
                    status.buffering && status.lengthMillis == 0L -> BasicText(
                        text = stringResource(Res.string.loading),
                        style = CloudStreamTheme.typography.body.copy(color = colors.ink2),
                    )
                    else -> {
                        SeekTrack(status, onSeekTo, Modifier.weight(1f))
                        volumeControl(volumeRule)
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesktopDimens.RelatedGap),
                modifier = Modifier.fillMaxWidth(),
            ) {
                selectors()
                fullscreenControl()
            }
        }
    }
}

/** The speaker mutes and the rule beside it sets the level, following the pointer 1:1 because nothing here waits on a network. */
@Composable
private fun VolumeControl(volume: PlayerVolume, withRule: Boolean = true) {
    var width by remember { mutableStateOf(0) }
    val silent = volume.audible == 0
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DesktopDimens.RelatedGap),
    ) {
        DesktopIconButton(
            icon = if (silent) CloudStreamIcons.Muted else CloudStreamIcons.Volume,
            contentDescription = stringResource(if (volume.muted) Res.string.player_unmute else Res.string.player_mute),
            onClick = volume::toggleMute,
            tone = DesktopButtonTone.Quiet,
        )
        if (withRule) Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(PlayerScreenDefaults.VolumeTrackWidth)
                .height(PlayerScreenDefaults.SeekTargetHeight)
                .onSizeChanged { width = it.width }
                .pointerInput(Unit) {
                    fun levelAt(x: Float) = (x / width * PlayerVolume.MAX).roundToInt()
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (width <= 0) return@awaitEachGesture
                        volume.set(levelAt(down.position.x))
                        down.consume()
                        while (true) {
                            val change = awaitPointerEvent().changes.first()
                            if (!change.pressed) break
                            volume.set(levelAt(change.position.x))
                            change.consume()
                        }
                    }
                },
        ) {
            // Ink and not the default: `live` is playback state only, and a level is not playback.
            ProgressRule(
                progress = volume.audible.toFloat() / PlayerVolume.MAX,
                color = CloudStreamTheme.colors.ink,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * The picture follows the pointer only on release, because a seek is a network request, but the track
 * and the time follow it 1:1 from the moment it goes down, wherever it wanders while held.
 */
@Composable
@OptIn(ExperimentalComposeUiApi::class) // onPointerEvent: the hover that shows the time under the pointer.
internal fun SeekTrack(status: PlayerStatus, onSeekTo: (Float) -> Unit, modifier: Modifier = Modifier) {
    var width by remember { mutableStateOf(0) }
    var scrub by remember { mutableStateOf<Float?>(null) }
    // `DS-23` M3: where the pointer rests on the rule, for the time it would seek to. Not while dragging: then the
    // time at the start of the row already follows the pointer.
    var hover by remember { mutableStateOf<Float?>(null) }
    val length = status.lengthMillis
    val progress = scrub ?: if (length > 0) status.positionMillis.toFloat() / length else 0f
    val shownPosition = scrub?.let { (it * length).toLong() } ?: status.positionMillis
    val time = CloudStreamTheme.typography.captionMono.copy(color = CloudStreamTheme.colors.ink)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DesktopDimens.RowPadding),
    ) {
        BasicText(text = clock(shownPosition), style = time, maxLines = 1)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .height(PlayerScreenDefaults.SeekTargetHeight)
                .onSizeChanged { width = it.width }
                // Enter as well as Move: a pointer that arrives on the rule and rests there has not moved over it yet.
                .onPointerEvent(PointerEventType.Enter) { event ->
                    hover = if (width > 0) (event.changes.first().position.x / width).coerceIn(0f, 1f) else null
                }
                .onPointerEvent(PointerEventType.Move) { event ->
                    hover = if (width > 0) (event.changes.first().position.x / width).coerceIn(0f, 1f) else null
                }
                .onPointerEvent(PointerEventType.Exit) { hover = null }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (width <= 0) return@awaitEachGesture
                        scrub = (down.position.x / width).coerceIn(0f, 1f)
                        down.consume()
                        while (true) {
                            val change = awaitPointerEvent().changes.first()
                            if (!change.pressed) break
                            scrub = (change.position.x / width).coerceIn(0f, 1f)
                            change.consume()
                        }
                        scrub?.let(onSeekTo)
                        scrub = null
                    }
                },
        ) {
            ProgressRule(progress = progress, modifier = Modifier.fillMaxWidth())
            val at = hover
            if (at != null && scrub == null && length > 0) {
                val gap = PlayerScreenDefaults.HoverTimeGap
                BasicText(
                    text = hoverTime(at, length),
                    style = time,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        // Takes no room in the row: placed centred over the pointer, above the rule's target.
                        .layout { measurable, _ ->
                            val tip = measurable.measure(Constraints())
                            layout(0, 0) { tip.place((at * width).roundToInt() - tip.width / 2, -tip.height - gap.roundToPx()) }
                        }
                        .background(CloudStreamTheme.colors.raised, CloudStreamTheme.shapes.small)
                        .padding(horizontal = DesktopDimens.RelatedGap, vertical = PlayerScreenDefaults.HoverTimePadding),
                )
            }
        }
        BasicText(text = clock(length), style = time, maxLines = 1)
    }
}

/** `1:02:03`, or `2:03` under an hour. Digits and colons are not translated copy here. */
internal fun clock(millis: Long): String {
    val total = (millis / MILLIS_PER_SECOND).coerceAtLeast(0)
    val hours = total / SECONDS_PER_HOUR
    val minutes = (total % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
    val seconds = (total % SECONDS_PER_MINUTE).toString().padStart(CLOCK_DIGITS, '0')
    return if (hours > 0) "$hours:${minutes.toString().padStart(CLOCK_DIGITS, '0')}:$seconds" else "$minutes:$seconds"
}

private const val SEPARATOR = " · "
private const val MILLIS_PER_SECOND = 1000L
private const val SECONDS_PER_HOUR = 3600L
private const val SECONDS_PER_MINUTE = 60L
private const val CLOCK_DIGITS = 2

internal object PlayerScreenDefaults {
    val ControlsMaxWidth: Dp = 720.dp
    const val ControlsAlpha = 0.88f
    /** Far taller than the rule it holds, so a pointer does not have to aim at 4dp. */
    val SeekTargetHeight: Dp = 32.dp
    val VolumeTrackWidth: Dp = 80.dp
    /** Narrower controls than this drop the volume rule, so the seek rule keeps at least 88 (`KMP-91`). */
    val VolumeRuleMinControlsWidth: Dp = 480.dp
    /** The arrow keys' and the skip buttons' step where no Seek amount is passed. Settings' default (`KMP-96`). */
    const val SkipMillis = 10_000L
    const val HudTimeoutMillis = 3_000L
    /** What the top row covers: its 36 button and a 24 margin on each side. Mirrors `DesktopDimens`. */
    val HudTopInset: Dp = 84.dp
    /** The controls' 8 + 36 + 8 + 40 + 8, their 24 margin, and 8 clear of them. */
    val HudBottomInset: Dp = 132.dp
    val TransportHeight: Dp = 36.dp
    /** `KMP-135`: the centre's play target, its seek targets, and the room between them. */
    val CentrePlaySize: Dp = 88.dp
    val CentreSkipSize: Dp = 64.dp
    val CentreGap: Dp = 96.dp
    /** The glow behind each: how far it reaches, as a share of the button's side, and how dark it starts. */
    const val CentreGlowReach = 0.75f
    const val CentreGlowAlpha = 0.6f
    /** Two lines, on the 4dp step. */
    val SelectorHeight: Dp = 40.dp
    /** `DS-23` M4 to M7's 4×24 marker, at a chosen row's left edge. Its width is a stroke on its own axis. */
    val PanelMarkerWidth: Dp = 4.dp
    val PanelMarkerHeight: Dp = 24.dp
    /** `FocusRingStroke`, the ring's width, and what it needs clear around a row. */
    val PickerRingRoom: Dp = 4.dp
    /** M4 to M7: a row is 8 + a 24 name + a 16 mono line + 8, and the next starts 4 below it. */
    val PanelRowHeight: Dp = 56.dp
    val PanelRowGap: Dp = 4.dp
    /** A row's words start 16 in from its edge, and its verb ends 24 before the other. */
    val PanelRowTextStart: Dp = 16.dp
    val PanelRowVerbEnd: Dp = 24.dp
    /**
     * The list's edge, from the panel's: rows sit 12 in (the boards' 932 in a panel at 920), less the ring's
     * [PickerRingRoom], which the list keeps clear inside it.
     */
    val PanelListEdge: Dp = 8.dp
    /** The heading, Done and any line between rows sit at the window's 24 margin: this much past [PanelListEdge]. */
    val PanelWordsInset: Dp = 16.dp
    const val PickerAlpha = 0.96f
    /**
     * How often the shown cue is checked against the clock: the most a cue can be late by, on top of one
     * frame. 25 times a second, far under the 100 ms that `KMP-25` asks of it, and a check is a binary search.
     */
    const val CueTickMillis = 40L
    const val NoticeMillis = 5_000L
    /** Between the hover time and the top of the rule's target. */
    val HoverTimeGap: Dp = DesktopDimens.RelatedGap
    /** Above and below the hover time's line: 16 + 4 + 4 is a 24 tip. */
    val HoverTimePadding: Dp = 4.dp
    /** Line height to font size, from the Manrope line boxes measured in `design/`. */
    const val CaptionLineRatio = 1.375f
    /** A caption is about this share of the picture's height: 32 on 1280 x 720, 20 on 800 x 450. */
    const val CaptionHeightShare = 0.044f
    const val CaptionMinSize = 16f
    const val CaptionMaxSize = 48f
}

/** No VLC where vlcj can find it. The app is otherwise fine, so this is a state and not a crash. */
@Composable
internal fun PlayerUnavailable(onBack: () -> Unit) {
    StateView(
        prompt = StatePrompt(
            headline = stringResource(Res.string.source_error),
            body = stringResource(Res.string.error_loading_links_toast),
            action = StateAction(stringResource(Res.string.go_back), onBack),
        ),
        detail = VLC_MISSING_DETAIL,
        modifier = Modifier.fillMaxSize(),
    )
}

/** Machine-readable, like `NO_SOURCES · 0 INSTALLED`. A sentence would be a new string to translate. */
private const val VLC_MISSING_DETAIL = "VLC · NOT INSTALLED"
