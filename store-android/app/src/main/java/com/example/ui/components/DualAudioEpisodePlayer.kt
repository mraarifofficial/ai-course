package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.MediaFormat
import android.media.MediaPlayer
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.theme.AppColors
import com.example.ui.theme.BrandPrimary
import kotlinx.coroutines.delay

private fun Context.findDualActivity(): Activity? {
    var cur = this
    while (cur is ContextWrapper) {
        if (cur is Activity) return cur
        cur = cur.baseContext
    }
    return null
}

/**
 * TEST: ek hi MP4 file me Hindi + English 2 audio tracks.
 * Native MediaPlayer track select karke audio switch hota hai —
 * video ek hi rehta hai, sync kabhi aage-pichhe nahi hota.
 * (WebView/Rumble player dusra audio track switch nahi kar sakta,
 * isliye dual-audio file ke liye native player zaroori hai.)
 *
 * Playback controls purane InAppCourseVideoPlayer wale hi hain:
 * tap = controls show/hide (3.5s auto-hide), double-tap left/right = -/+10s,
 * long-press = 2x boost, center prev/play-pause/next, top title + settings
 * (playback speed; quality ek hi file par fixed hai), bottom time badge +
 * aspect ratio + fullscreen + red seek slider.
 * Extra sirf upar hamesha dikhne wala हिंदी | English audio switch hai,
 * aur portrait me video ke neeche bada switch bar bhi.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DualAudioEpisodePlayer(
    videoUrl: String,
    episodeTitle: String = "",
    hasPrevEpisode: Boolean = false,
    hasNextEpisode: Boolean = false,
    onPrevEpisode: (() -> Unit)? = null,
    onNextEpisode: (() -> Unit)? = null,
    episodeIndexText: String = "",
    initialPositionSec: Long = 0L,
    onPlaybackPositionUpdate: ((Long) -> Unit)? = null,
    onIsPlayingChanged: ((Boolean) -> Unit)? = null,
    onEpisodeCompleted: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(false) }
    var positionSec by remember { mutableFloatStateOf(initialPositionSec.toFloat()) }
    var durationSec by remember { mutableFloatStateOf(0f) }
    var audioLang by remember { mutableStateOf("hin") }
    var hindiTrack by remember { mutableIntStateOf(-1) }
    var englishTrack by remember { mutableIntStateOf(-1) }
    var dragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableFloatStateOf(0f) }
    var errorText by remember { mutableStateOf("") }
    var prepared by remember { mutableStateOf(false) }

    // Purane player wale controls state
    var showControls by remember { mutableStateOf(true) }
    var userActivityKey by remember { mutableIntStateOf(0) }
    var isFullscreen by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var is2xBoosting by remember { mutableStateOf(false) }
    var doubleTapSide by remember { mutableStateOf<String?>(null) }
    var doubleTapSeconds by remember { mutableIntStateOf(10) }
    var doubleTapAnimKey by remember { mutableIntStateOf(0) }
    var lastDoubleTapTime by remember { mutableStateOf(0L) }
    var aspectMode by remember { mutableStateOf(VideoAspectMode.FIT) }
    var aspectToastText by remember { mutableStateOf("") }

    val player = remember {
        MediaPlayer().apply {
            try {
                setDataSource(videoUrl)
            } catch (e: Exception) {
                errorText = "Video load nahi hua"
            }
        }
    }

    fun applySpeed(speed: Float) {
        try {
            if (prepared && player.isPlaying) {
                player.playbackParams = player.playbackParams.setSpeed(speed)
            }
        } catch (_: Exception) {}
    }

    fun startPlayback() {
        try {
            player.start()
            isPlaying = true
            onIsPlayingChanged?.invoke(true)
            applySpeed(playbackSpeed)
        } catch (_: Exception) {}
    }

    fun pausePlayback() {
        try {
            player.pause()
            isPlaying = false
            onIsPlayingChanged?.invoke(false)
        } catch (_: Exception) {}
    }

    fun seekBySec(sec: Int) {
        try {
            val target = (player.currentPosition + sec * 1000)
                .coerceIn(0, if (durationSec > 0f) (durationSec * 1000).toInt() else Int.MAX_VALUE)
            player.seekTo(target)
            positionSec = target / 1000f
        } catch (_: Exception) {}
    }

    fun switchAudio(lang: String) {
        val track = if (lang == "eng") englishTrack else hindiTrack
        if (audioLang == lang) return
        if (track < 0) { audioLang = lang; return }
        try {
            val pos = player.currentPosition
            val wasPlaying = player.isPlaying
            player.selectTrack(track)
            // Track change turant sunai dene ke liye wahi position par seek (flush)
            player.seekTo(pos)
            if (wasPlaying && !player.isPlaying) startPlayback()
            audioLang = lang
        } catch (_: Exception) {}
    }

    fun toggleFullscreen() {
        val willBeFullscreen = !isFullscreen
        isFullscreen = willBeFullscreen
        showControls = true
        userActivityKey++
        val activity = context.findDualActivity()
        if (activity != null) {
            if (willBeFullscreen) {
                (activity as? com.example.MainActivity)?.hideSystemBars()
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                (activity as? com.example.MainActivity)?.showSystemBars()
            }
        }
    }

    DisposableEffect(player) {
        player.setOnPreparedListener { mp ->
            prepared = true
            isLoading = false
            durationSec = mp.duration / 1000f
            // Audio tracks pehchano language se; na mile to order se (1=Hindi, 2=English)
            val audioTracks = mp.trackInfo.withIndex()
                .filter { it.value.trackType == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO }
            for ((index, info) in audioTracks) {
                val lang = try {
                    info.format?.getString(MediaFormat.KEY_LANGUAGE)?.lowercase() ?: ""
                } catch (_: Exception) { "" }
                when {
                    lang.startsWith("hin") || lang == "hi" -> hindiTrack = index
                    lang.startsWith("eng") || lang == "en" -> englishTrack = index
                }
            }
            if (hindiTrack < 0 && audioTracks.isNotEmpty()) hindiTrack = audioTracks[0].index
            if (englishTrack < 0 && audioTracks.size > 1) englishTrack = audioTracks[1].index
            val startTrack = if (audioLang == "eng" && englishTrack >= 0) englishTrack else hindiTrack
            if (startTrack >= 0) {
                try { mp.selectTrack(startTrack) } catch (_: Exception) {}
            }
            if (initialPositionSec > 0) mp.seekTo((initialPositionSec * 1000).toInt())
            startPlayback()
        }
        player.setOnCompletionListener {
            isPlaying = false
            onIsPlayingChanged?.invoke(false)
            onEpisodeCompleted?.invoke()
        }
        player.setOnInfoListener { _, what, _ ->
            when (what) {
                MediaPlayer.MEDIA_INFO_BUFFERING_START -> isBuffering = true
                MediaPlayer.MEDIA_INFO_BUFFERING_END -> isBuffering = false
            }
            true
        }
        player.setOnErrorListener { _, _, _ ->
            isLoading = false
            isBuffering = false
            errorText = "Video play nahi ho raha"
            true
        }
        onDispose {
            try { player.stop() } catch (_: Exception) {}
            player.release()
        }
    }

    LaunchedEffect(player) {
        while (true) {
            try {
                if (!dragging && durationSec > 0f) {
                    positionSec = player.currentPosition / 1000f
                    onPlaybackPositionUpdate?.invoke(positionSec.toLong())
                }
            } catch (_: Exception) {}
            delay(500)
        }
    }

    // Auto-hide controls when playing (purane player jaisa 3.5s)
    LaunchedEffect(showControls, isPlaying, userActivityKey) {
        if (showControls && isPlaying) {
            delay(3500)
            showControls = false
        }
    }

    LaunchedEffect(doubleTapAnimKey) {
        if (doubleTapSide != null) {
            delay(750)
            doubleTapSide = null
            doubleTapSeconds = 10
        }
    }

    LaunchedEffect(aspectToastText) {
        if (aspectToastText.isNotEmpty()) {
            delay(1200)
            aspectToastText = ""
        }
    }

    LaunchedEffect(isFullscreen, showControls) {
        if (isFullscreen) {
            applyImmersiveSticky(context.findDualActivity()?.window)
        }
    }

    fun fmt(sec: Float): String {
        val s = sec.toInt().coerceAtLeast(0)
        return "%d:%02d".format(s / 60, s % 60)
    }

    val surfaceView = remember {
        SurfaceView(context).apply {
            keepScreenOn = true
            holder.addCallback(object : SurfaceHolder.Callback {
                override fun surfaceCreated(holder: SurfaceHolder) {
                    try {
                        player.setSurface(holder.surface)
                        if (!prepared) {
                            player.prepareAsync()
                        } else if (!player.isPlaying) {
                            // Paused frame wapas dikhane ke liye wahi position seek
                            player.seekTo(player.currentPosition)
                        }
                    } catch (_: Exception) {}
                }
                override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, ht: Int) {}
                override fun surfaceDestroyed(holder: SurfaceHolder) {
                    try { player.setSurface(null) } catch (_: Exception) {}
                }
            })
        }
    }

    // Hamesha dikhne wala Hindi | English switch (controls hide hone par bhi)
    @Composable
    fun AudioSwitchChip() {
        Surface(shape = RoundedCornerShape(20.dp), color = Color.Black.copy(alpha = 0.65f)) {
            Row(modifier = Modifier.padding(3.dp)) {
                listOf("hin" to "हिंदी", "eng" to "English").forEach { (code, label) ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (audioLang == code) Color(0xFF16A34A) else Color.Transparent,
                        modifier = Modifier.clickable {
                            userActivityKey++
                            switchAudio(code)
                        }
                    ) {
                        Text(
                            text = label,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }

    // Purane player jaisa controls overlay
    @Composable
    fun ControlsOverlay(isLandscapeFullscreen: Boolean) {
        val maxDur = if (durationSec > 0f) durationSec else 100f
        val displayPos = if (dragging) dragPos else positionSec.coerceIn(0f, maxDur)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isLandscapeFullscreen) {
                    detectTapGestures(
                        onDoubleTap = { offset ->
                            val now = System.currentTimeMillis()
                            val isLeft = offset.x < size.width * 0.5f
                            val currentSide = if (isLeft) "LEFT" else "RIGHT"
                            if (doubleTapSide == currentSide && now - lastDoubleTapTime < 950L) {
                                doubleTapSeconds += 10
                            } else {
                                doubleTapSeconds = 10
                            }
                            doubleTapSide = currentSide
                            lastDoubleTapTime = now
                            doubleTapAnimKey++
                            seekBySec(if (isLeft) -10 else 10)
                            userActivityKey++
                        },
                        onTap = {
                            showControls = !showControls
                            userActivityKey++
                            if (isFullscreen) {
                                applyImmersiveSticky(context.findDualActivity()?.window)
                            }
                        },
                        onLongPress = {
                            if (isPlaying) {
                                is2xBoosting = true
                                applySpeed(2.0f)
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                        } while (event.changes.any { it.pressed })
                        if (is2xBoosting) {
                            is2xBoosting = false
                            applySpeed(playbackSpeed)
                        }
                    }
                }
        ) {
            // 2.0X SPEEDING UP BOOST BADGE
            if (is2xBoosting) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, Color(0xFF38BDF8)),
                    tonalElevation = 8.dp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 56.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.FastForward, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("2.0x Speeding Up", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // DOUBLE-TAP RIPPLE (LEFT -10s)
            if (doubleTapSide == "LEFT") {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.42f)
                        .align(Alignment.CenterStart)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color.White.copy(alpha = 0.32f), Color.Transparent)
                            ),
                            shape = RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.FastRewind, contentDescription = "-10s", tint = Color.White, modifier = Modifier.size(42.dp))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("$doubleTapSeconds seconds", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // DOUBLE-TAP RIPPLE (RIGHT +10s)
            if (doubleTapSide == "RIGHT") {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.42f)
                        .align(Alignment.CenterEnd)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.32f))
                            ),
                            shape = RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.FastForward, contentDescription = "+10s", tint = Color.White, modifier = Modifier.size(42.dp))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("$doubleTapSeconds seconds", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // LOADING / BUFFERING SPINNER
            if (isLoading || isBuffering) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .align(Alignment.Center)
                        .background(Color(0x99000000), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Color(0xFFFF0000), strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
                }
            }

            if (errorText.isNotEmpty()) {
                Text(errorText, color = Color.White, fontSize = 13.sp, modifier = Modifier.align(Alignment.Center))
            }

            if (aspectToastText.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.8f),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Text(
                        aspectToastText,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            // CONTROLS OVERLAY (Fade In / Out)
            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f))
                ) {
                    // TOP BAR: Collapse Arrow, Episode Title, Settings Gear
                    // (Hindi|English switch iske upar alag se hamesha dikhta hai)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0xCC000000), Color.Transparent)
                                )
                            )
                            .padding(
                                horizontal = if (isLandscapeFullscreen) 20.dp else 12.dp,
                                vertical = if (isLandscapeFullscreen) 12.dp else 8.dp
                            ),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (isLandscapeFullscreen) toggleFullscreen() else showControls = false
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = if (isLandscapeFullscreen) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.KeyboardArrowDown,
                                contentDescription = if (isLandscapeFullscreen) "Exit Fullscreen" else "Collapse",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        if (episodeTitle.isNotEmpty()) {
                            Text(
                                text = if (isLandscapeFullscreen && episodeIndexText.isNotEmpty()) "$episodeIndexText • $episodeTitle" else episodeTitle,
                                color = Color.White,
                                fontSize = if (isLandscapeFullscreen) 15.sp else 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp)
                            )
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }

                        // Switch chip ke liye jagah (chip hamesha-visible layer me hai)
                        Spacer(modifier = Modifier.width(150.dp))

                        IconButton(
                            onClick = {
                                userActivityKey++
                                showSettingsSheet = true
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                    }

                    // CENTER PLAYBACK CONTROLS (Previous / Play-Pause / Next)
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isLandscapeFullscreen) 64.dp else 28.dp)
                    ) {
                        IconButton(
                            onClick = {
                                userActivityKey++
                                if (onPrevEpisode != null && hasPrevEpisode) onPrevEpisode() else seekBySec(-10)
                            },
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                        ) {
                            Icon(
                                imageVector = if (onPrevEpisode != null) Icons.Default.SkipPrevious else Icons.Default.FastRewind,
                                contentDescription = "Previous",
                                tint = if (onPrevEpisode == null || hasPrevEpisode) Color.White else Color(0x66FFFFFF),
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.58f))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    userActivityKey++
                                    if (isPlaying) pausePlayback() else startPlayback()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(if (isPlaying) 34.dp else 40.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                userActivityKey++
                                if (onNextEpisode != null && hasNextEpisode) onNextEpisode() else seekBySec(10)
                            },
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                        ) {
                            Icon(
                                imageVector = if (onNextEpisode != null) Icons.Default.SkipNext else Icons.Default.FastForward,
                                contentDescription = "Next",
                                tint = if (onNextEpisode == null || hasNextEpisode) Color.White else Color(0x66FFFFFF),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    // BOTTOM BAR: Time Badge, Aspect, Fullscreen, Scrub Slider
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color(0xCC000000))
                                )
                            )
                            .padding(horizontal = if (isLandscapeFullscreen) 12.dp else 0.dp)
                            .padding(bottom = if (isLandscapeFullscreen) 8.dp else 2.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "${fmt(displayPos)} / ${fmt(durationSec)}",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        userActivityKey++
                                        aspectMode = when (aspectMode) {
                                            VideoAspectMode.FIT -> VideoAspectMode.CROP
                                            VideoAspectMode.CROP -> VideoAspectMode.STRETCH
                                            VideoAspectMode.STRETCH -> VideoAspectMode.FIT
                                        }
                                        aspectToastText = aspectMode.displayName
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AspectRatio,
                                        contentDescription = "Aspect Ratio: ${aspectMode.displayName}",
                                        tint = if (aspectMode == VideoAspectMode.FIT) Color.White else Color(0xFF38BDF8),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(4.dp))

                                IconButton(
                                    onClick = { toggleFullscreen() },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isLandscapeFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                        contentDescription = if (isLandscapeFullscreen) "Exit Fullscreen" else "Enter Fullscreen",
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }

                        Slider(
                            value = displayPos,
                            onValueChange = {
                                dragging = true
                                dragPos = it
                                userActivityKey++
                            },
                            onValueChangeFinished = {
                                try { player.seekTo((dragPos * 1000).toInt()) } catch (_: Exception) {}
                                positionSec = dragPos
                                dragging = false
                                onPlaybackPositionUpdate?.invoke(dragPos.toLong())
                                userActivityKey++
                            },
                            valueRange = 0f..maxDur,
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFFFF0000),
                                activeTrackColor = Color(0xFFFF0000),
                                inactiveTrackColor = Color.White.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(16.dp)
                                .padding(horizontal = 6.dp)
                        )
                    }
                }
            }

            // HAMESHA DIKHNE WALA AUDIO SWITCH — top-right, settings gear ke left me.
            // Controls hide hone par bhi ye dikhta rahega.
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(
                        top = if (isLandscapeFullscreen) 14.dp else 10.dp,
                        end = if (isLandscapeFullscreen) 64.dp else 52.dp
                    )
            ) {
                AudioSwitchChip()
            }
        }
    }

    @Composable
    fun VideoSurface() {
        AndroidView(
            factory = {
                (surfaceView.parent as? ViewGroup)?.removeView(surfaceView)
                surfaceView
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    when (aspectMode) {
                        VideoAspectMode.FIT -> { scaleX = 1f; scaleY = 1f }
                        VideoAspectMode.CROP -> { scaleX = 1.34f; scaleY = 1.34f }
                        VideoAspectMode.STRETCH -> { scaleX = 1.25f; scaleY = 1f }
                    }
                }
        )
    }

    // Settings content (quality fixed note + playback speed) — dono modes me same
    @Composable
    fun SettingsRows(dark: Boolean) {
        val titleColor = if (dark) Color.White else AppColors.textPrimary
        val subColor = if (dark) Color(0xFF94A3B8) else AppColors.textSecondary
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .padding(vertical = 14.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Tune, contentDescription = null, tint = titleColor, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(16.dp))
            Text("Quality", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = titleColor, modifier = Modifier.weight(1f))
            Text("Fixed (ek hi file)", fontSize = 13.sp, color = subColor)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                    showSettingsSheet = false
                    showSpeedSheet = true
                }
                .padding(vertical = 14.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Speed, contentDescription = null, tint = titleColor, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(16.dp))
            Text("Playback speed", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = titleColor, modifier = Modifier.weight(1f))
            Text(if (playbackSpeed == 1.0f) "1x" else "${playbackSpeed}x", fontSize = 13.sp, color = subColor)
            Spacer(modifier = Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = subColor, modifier = Modifier.size(16.dp))
        }
    }

    @Composable
    fun SpeedRows(dark: Boolean) {
        val titleColor = if (dark) Color.White else AppColors.textPrimary
        val presetSpeeds = listOf(
            0.5f to "0.5x",
            0.75f to "0.75x",
            1.0f to "Normal",
            1.25f to "1.25x",
            1.5f to "1.5x",
            2.0f to "2x"
        )
        presetSpeeds.forEach { (speedVal, label) ->
            val isSel = kotlin.math.abs(playbackSpeed - speedVal) < 0.05f
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (dark && isSel) Color(0xFF334155) else Color.Transparent)
                    .clickable {
                        playbackSpeed = speedVal
                        applySpeed(speedVal)
                        showSpeedSheet = false
                        userActivityKey++
                    }
                    .padding(vertical = 12.dp, horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    fontSize = 15.sp,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSel) (if (dark) Color(0xFF38BDF8) else BrandPrimary) else titleColor
                )
                if (isSel) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = if (dark) Color(0xFF38BDF8) else BrandPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    // PORTRAIT: 16:9 video + neeche bada switch bar
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black)
        ) {
            if (!isFullscreen) {
                VideoSurface()
                ControlsOverlay(isLandscapeFullscreen = false)
            }
        }

        // HAMESHA DIKHNE WALA BADA AUDIO SWITCH BAR (video ke neeche)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF111827))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = "🔊 Audio Language — हिंदी / English switch karo:",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                listOf("hin" to "हिंदी", "eng" to "English").forEach { (code, label) ->
                    val selected = audioLang == code
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) Color(0xFF16A34A) else Color.White,
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .border(
                                width = 2.dp,
                                color = if (selected) Color(0xFF16A34A) else Color(0xFF9CA3AF),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { switchAudio(code) }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = if (selected) "✓ $label" else label,
                                color = if (selected) Color.White else Color(0xFF111827),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    // FULLSCREEN LANDSCAPE OVERLAY (purane player jaisa decorView wala)
    val activity = context.findDualActivity()
    val decorView = activity?.window?.decorView as? ViewGroup
    DisposableEffect(isFullscreen) {
        if (isFullscreen && activity != null && decorView != null) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            (activity as? com.example.MainActivity)?.hideSystemBars()
            applyImmersiveSticky(activity.window)

            val fullscreenView = ComposeView(activity).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setContent {
                    com.example.ui.theme.MyApplicationTheme {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black)
                        ) {
                            BackHandler(enabled = true) { toggleFullscreen() }
                            VideoSurface()
                            ControlsOverlay(isLandscapeFullscreen = true)

                            // In-Fullscreen Settings / Speed Overlay
                            if (showSettingsSheet || showSpeedSheet) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.7f))
                                        .clickable {
                                            showSettingsSheet = false
                                            showSpeedSheet = false
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = Color(0xFF1E293B),
                                        tonalElevation = 8.dp,
                                        modifier = Modifier
                                            .width(340.dp)
                                            .clickable(enabled = false) {}
                                    ) {
                                        Column(modifier = Modifier.padding(20.dp)) {
                                            if (showSpeedSheet) {
                                                Text("Playback Speed", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                                Spacer(modifier = Modifier.height(12.dp))
                                                SpeedRows(dark = true)
                                            } else {
                                                Text("Video Settings", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                                Spacer(modifier = Modifier.height(14.dp))
                                                SettingsRows(dark = true)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            decorView.addView(fullscreenView)

            onDispose {
                decorView.removeView(fullscreenView)
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                (activity as? com.example.MainActivity)?.showSystemBars()
            }
        } else {
            onDispose { }
        }
    }

    BackHandler(enabled = isFullscreen) { toggleFullscreen() }

    // SETTINGS BOTTOM SHEET (Portrait, purane player jaisa)
    if (!isFullscreen && showSettingsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            sheetState = sheetState,
            containerColor = AppColors.surface,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 12.dp)
                        .width(42.dp)
                        .height(4.dp)
                        .background(if (AppColors.isDark) Color(0xFF475569) else Color(0xFFCBD5E1), RoundedCornerShape(2.dp))
                )
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                SettingsRows(dark = false)
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // PLAYBACK SPEED BOTTOM SHEET (Portrait)
    if (!isFullscreen && showSpeedSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSpeedSheet = false },
            sheetState = sheetState,
            containerColor = AppColors.surface,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 12.dp)
                    .width(42.dp)
                    .height(4.dp)
                    .background(if (AppColors.isDark) Color(0xFF475569) else Color(0xFFCBD5E1), RoundedCornerShape(2.dp))
                )
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "Playback speed  •  ${if (playbackSpeed == 1.0f) "Normal" else "${playbackSpeed}x"}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.textPrimary
                )
                Spacer(modifier = Modifier.height(14.dp))
                SpeedRows(dark = false)
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
