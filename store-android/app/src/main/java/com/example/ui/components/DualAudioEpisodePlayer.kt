package com.example.ui.components

import android.media.MediaPlayer
import android.media.MediaFormat
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

/**
 * TEST: ek hi MP4 file me Hindi + English 2 audio tracks.
 * Native MediaPlayer track select karke audio switch hota hai —
 * video ek hi rehta hai, sync kabhi aage-pichhe nahi hota.
 * (WebView/Rumble player dusra audio track switch nahi kar sakta,
 * isliye dual-audio file ke liye native player zaroori hai.)
 */
@Composable
fun DualAudioEpisodePlayer(
    videoUrl: String,
    episodeTitle: String = "",
    initialPositionSec: Long = 0L,
    onPlaybackPositionUpdate: ((Long) -> Unit)? = null,
    onIsPlayingChanged: ((Boolean) -> Unit)? = null,
    onEpisodeCompleted: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(false) }
    var positionSec by remember { mutableFloatStateOf(initialPositionSec.toFloat()) }
    var durationSec by remember { mutableFloatStateOf(0f) }
    var audioLang by remember { mutableStateOf("hin") }
    var hindiTrack by remember { mutableIntStateOf(-1) }
    var englishTrack by remember { mutableIntStateOf(-1) }
    var dragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableFloatStateOf(0f) }
    var errorText by remember { mutableStateOf("") }

    val player = remember {
        MediaPlayer().apply {
            try {
                setDataSource(videoUrl)
            } catch (e: Exception) {
                errorText = "Video load nahi hua"
            }
        }
    }

    DisposableEffect(player) {
        player.setOnPreparedListener { mp ->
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
            if (hindiTrack >= 0) {
                try { mp.selectTrack(hindiTrack) } catch (_: Exception) {}
            }
            if (initialPositionSec > 0) mp.seekTo((initialPositionSec * 1000).toInt())
            mp.start()
            isPlaying = true
            onIsPlayingChanged?.invoke(true)
        }
        player.setOnCompletionListener {
            isPlaying = false
            onIsPlayingChanged?.invoke(false)
            onEpisodeCompleted?.invoke()
        }
        player.setOnErrorListener { _, _, _ ->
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

    fun switchAudio(lang: String) {
        val track = if (lang == "eng") englishTrack else hindiTrack
        if (track < 0 || audioLang == lang) return
        try {
            val pos = player.currentPosition
            val wasPlaying = player.isPlaying
            player.selectTrack(track)
            // Track change turant sunai dene ke liye wahi position par seek (flush)
            player.seekTo(pos)
            if (wasPlaying && !player.isPlaying) player.start()
            audioLang = lang
        } catch (_: Exception) {}
    }

    fun fmt(sec: Float): String {
        val s = sec.toInt().coerceAtLeast(0)
        return "%d:%02d".format(s / 60, s % 60)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    keepScreenOn = true
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            try {
                                player.setSurface(holder.surface)
                                if (durationSec == 0f) player.prepareAsync()
                            } catch (_: Exception) {}
                        }
                        override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, ht: Int) {}
                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            try { player.setSurface(null) } catch (_: Exception) {}
                        }
                    })
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Tap = play/pause
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable {
                    try {
                        if (player.isPlaying) {
                            player.pause(); isPlaying = false
                        } else {
                            player.start(); isPlaying = true
                        }
                        onIsPlayingChanged?.invoke(isPlaying)
                    } catch (_: Exception) {}
                }
        )

        // TOP: title + Hindi/English audio switch
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = episodeTitle,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Surface(shape = RoundedCornerShape(20.dp), color = Color.Black.copy(alpha = 0.65f)) {
                Row(modifier = Modifier.padding(3.dp)) {
                    listOf("hin" to "हिंदी", "eng" to "English").forEach { (code, label) ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (audioLang == code) Color(0xFF16A34A) else Color.Transparent,
                            modifier = Modifier.clickable { switchAudio(code) }
                        ) {
                            Text(
                                text = label,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }

        if (!isPlaying) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.58f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = Color.White, modifier = Modifier.size(36.dp))
            }
        }

        if (errorText.isNotEmpty()) {
            Text(errorText, color = Color.White, fontSize = 13.sp, modifier = Modifier.align(Alignment.Center))
        }

        // BOTTOM: seek + time + 10s buttons
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 10.dp, vertical = 2.dp)
        ) {
            Slider(
                value = if (dragging) dragPos else positionSec,
                onValueChange = { dragging = true; dragPos = it },
                onValueChangeFinished = {
                    try { player.seekTo((dragPos * 1000).toInt()) } catch (_: Exception) {}
                    positionSec = dragPos
                    dragging = false
                },
                valueRange = 0f..durationSec.coerceAtLeast(1f),
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFFFF0000),
                    activeTrackColor = Color(0xFFFF0000),
                    inactiveTrackColor = Color.White.copy(alpha = 0.35f)
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${fmt(if (dragging) dragPos else positionSec)} / ${fmt(durationSec)}",
                    color = Color.White, fontSize = 12.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        try { player.seekTo((player.currentPosition - 10000).coerceAtLeast(0)) } catch (_: Exception) {}
                    }) {
                        Icon(Icons.Default.FastRewind, contentDescription = "-10s", tint = Color.White)
                    }
                    IconButton(onClick = {
                        try {
                            if (player.isPlaying) { player.pause(); isPlaying = false }
                            else { player.start(); isPlaying = true }
                            onIsPlayingChanged?.invoke(isPlaying)
                        } catch (_: Exception) {}
                    }) {
                        Icon(
                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play/Pause", tint = Color.White
                        )
                    }
                    IconButton(onClick = {
                        try { player.seekTo(player.currentPosition + 10000) } catch (_: Exception) {}
                    }) {
                        Icon(Icons.Default.FastForward, contentDescription = "+10s", tint = Color.White)
                    }
                }
                Text(
                    if (audioLang == "eng") "Audio: English" else "Audio: हिंदी",
                    color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
