package com.hyunwoo.musicplayer

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.hyunwoo.musicplayer.data.Lyrics
import com.hyunwoo.musicplayer.data.Track
import com.hyunwoo.musicplayer.data.TrackImporter
import com.hyunwoo.musicplayer.data.TrackStore
import com.hyunwoo.musicplayer.playback.PlaybackService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) { MusicApp() }
            }
        }
    }
}

private fun Track.toMediaItem(): MediaItem =
    MediaItem.Builder()
        .setUri(uri)
        .setMediaId(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist.ifBlank { null })
                .apply { artworkPath?.let { setArtworkUri(Uri.fromFile(File(it))) } }
                .build()
        )
        .build()

private fun formatTime(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0) / 1000).toInt()
    return String.format(Locale.US, "%d:%02d", totalSec / 60, totalSec % 60)
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MusicApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { TrackStore(context) }
    val tracks by store.tracks.collectAsState(initial = emptyList())

    var controller by remember { mutableStateOf<MediaController?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentUri by remember { mutableStateOf<String?>(null) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var shuffle by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }
    var showPlayer by remember { mutableStateOf(false) }

    // 다이얼로그/파일 선택 대상 곡
    var renameTarget by remember { mutableStateOf<Track?>(null) }
    var lyricsPasteTarget by remember { mutableStateOf<Track?>(null) }
    var lyricsFileTarget by remember { mutableStateOf<Track?>(null) }
    var exportTarget by remember { mutableStateOf<Track?>(null) }

    fun saveTracks(newTracks: List<Track>) {
        scope.launch { store.save(newTracks) }
    }

    fun updateTrack(updated: Track) {
        saveTracks(tracks.map { if (it.uri == updated.uri) updated else it })
    }

    // 재생 서비스(MediaSession)에 MediaController로 연결
    DisposableEffect(Unit) {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future: ListenableFuture<MediaController> =
            MediaController.Builder(context, token).buildAsync()
        future.addListener({
            runCatching { future.get() }.getOrNull()?.let { c ->
                controller = c
                isPlaying = c.isPlaying
                currentUri = c.currentMediaItem?.mediaId
                shuffle = c.shuffleModeEnabled
                repeatMode = c.repeatMode
                c.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
                    override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                        currentUri = item?.mediaId
                    }
                    override fun onShuffleModeEnabledChanged(enabled: Boolean) { shuffle = enabled }
                    override fun onRepeatModeChanged(mode: Int) { repeatMode = mode }
                })
            }
        }, MoreExecutors.directExecutor())
        onDispose { MediaController.releaseFuture(future) }
    }

    // 재생 위치 폴링 (가사 트래킹/재생 바용)
    LaunchedEffect(controller) {
        while (true) {
            controller?.let { c ->
                positionMs = c.currentPosition
                durationMs = c.duration.coerceAtLeast(0)
                currentUri = c.currentMediaItem?.mediaId
            }
            delay(250)
        }
    }

    fun playTrack(track: Track) {
        val c = controller ?: return
        val index = tracks.indexOfFirst { it.uri == track.uri }
        if (index < 0) return
        val queueUris = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).mediaId }
        if (queueUris == tracks.map { it.uri }) {
            c.seekTo(index, 0)
        } else {
            c.setMediaItems(tracks.map { it.toMediaItem() }, index, 0)
            c.prepare()
        }
        c.play()
        showPlayer = true
    }

    val songPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val imported = withContext(Dispatchers.IO) { TrackImporter.import(context, uris) }
            val existing = tracks.map { it.uri }.toSet()
            saveTracks(tracks + imported.filter { it.uri !in existing })
        }
    }

    val lyricsFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val target = lyricsFileTarget
        lyricsFileTarget = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) { TrackImporter.readText(context, uri) }
            if (!text.isNullOrBlank()) updateTrack(target.copy(lyrics = Lyrics.autoSync(text, target.durationMs)))
        }
    }

    val exportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val target = exportTarget
        exportTarget = null
        if (uri == null || target?.lyrics == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(target.lyrics.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    val currentTrack = tracks.firstOrNull { it.uri == currentUri }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (showPlayer) "재생 중" else "짹짹뮤직") },
                navigationIcon = {
                    if (showPlayer) {
                        IconButton(onClick = { showPlayer = false }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "목록으로")
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (!showPlayer) {
                FloatingActionButton(onClick = { songPicker.launch(arrayOf("audio/*")) }) {
                    Icon(Icons.Filled.Add, contentDescription = "곡 추가")
                }
            }
        },
        bottomBar = {
            if (!showPlayer && currentTrack != null) {
                MiniPlayer(
                    track = currentTrack,
                    isPlaying = isPlaying,
                    onClick = { showPlayer = true },
                    onPlayPause = {
                        controller?.let { if (it.isPlaying) it.pause() else it.play() }
                    },
                    onNext = { controller?.seekToNext() },
                )
            }
        },
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (showPlayer && currentTrack != null) {
                PlayerScreen(
                    track = currentTrack,
                    isPlaying = isPlaying,
                    positionMs = positionMs,
                    durationMs = if (durationMs > 0) durationMs else currentTrack.durationMs,
                    shuffle = shuffle,
                    repeatMode = repeatMode,
                    onPlayPause = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
                    onNext = { controller?.seekToNext() },
                    onPrevious = { controller?.seekToPrevious() },
                    onSeek = { controller?.seekTo(it) },
                    onToggleShuffle = { controller?.shuffleModeEnabled = !shuffle },
                    onCycleRepeat = {
                        controller?.repeatMode = when (repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                    },
                    onRename = { renameTarget = currentTrack },
                    onPasteLyrics = { lyricsPasteTarget = currentTrack },
                    onPickLyricsFile = {
                        lyricsFileTarget = currentTrack
                        lyricsFilePicker.launch(arrayOf("text/*"))
                    },
                    onExportLyrics = {
                        exportTarget = currentTrack
                        exportPicker.launch("${currentTrack.title}.lrc")
                    },
                    onSaveLyrics = { text -> updateTrack(currentTrack.copy(lyrics = text)) },
                    onRestartForSync = {
                        controller?.let { it.seekTo(0); it.play() }
                    },
                )
            } else {
                PlaylistScreen(
                    tracks = tracks,
                    currentUri = currentUri,
                    isPlaying = isPlaying,
                    onPlay = { playTrack(it) },
                    onRename = { renameTarget = it },
                    onPasteLyrics = { lyricsPasteTarget = it },
                    onPickLyricsFile = {
                        lyricsFileTarget = it
                        lyricsFilePicker.launch(arrayOf("text/*"))
                    },
                    onDelete = { saveTracks(tracks.filter { t -> t.uri != it.uri }) },
                )
            }
        }
    }

    renameTarget?.let { target ->
        TextInputDialog(
            title = "제목 수정",
            initial = target.title,
            singleLine = true,
            onDismiss = { renameTarget = null },
            onConfirm = { text ->
                if (text.isNotBlank()) updateTrack(target.copy(title = text.trim()))
                renameTarget = null
            },
        )
    }

    lyricsPasteTarget?.let { target ->
        TextInputDialog(
            title = "가사 붙여넣기",
            initial = target.lyrics.orEmpty(),
            singleLine = false,
            onDismiss = { lyricsPasteTarget = null },
            onConfirm = { text ->
                updateTrack(target.copy(lyrics = text.ifBlank { null }?.let { Lyrics.autoSync(it, target.durationMs) }))
                lyricsPasteTarget = null
            },
        )
    }
}

@Composable
private fun Artwork(track: Track, size: Int) {
    val bitmap = remember(track.artworkPath) {
        track.artworkPath?.let { path ->
            runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
        }
    }
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                Icons.Filled.MusicNote,
                contentDescription = null,
                modifier = Modifier.size((size / 2).dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PlaylistScreen(
    tracks: List<Track>,
    currentUri: String?,
    isPlaying: Boolean,
    onPlay: (Track) -> Unit,
    onRename: (Track) -> Unit,
    onPasteLyrics: (Track) -> Unit,
    onPickLyricsFile: (Track) -> Unit,
    onDelete: (Track) -> Unit,
) {
    if (tracks.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, modifier = Modifier.size(64.dp))
            Spacer(Modifier.height(16.dp))
            Text("아직 곡이 없어요", style = MaterialTheme.typography.titleMedium)
            Text(
                "오른쪽 아래 + 버튼으로 휴대폰 음악 파일을 골라 넣어 주세요.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        itemsIndexed(tracks, key = { _, t -> t.uri }) { _, track ->
            var menuOpen by remember { mutableStateOf(false) }
            val isCurrent = track.uri == currentUri
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPlay(track) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(track, size = 52)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        track.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        color = if (isCurrent) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        listOf(track.artist, formatTime(track.durationMs))
                            .filter { it.isNotBlank() && it != "0:00" }
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isCurrent) {
                    Icon(
                        if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "곡 메뉴")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("제목 수정") },
                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                            onClick = { menuOpen = false; onRename(track) },
                        )
                        DropdownMenuItem(
                            text = { Text("가사 붙여넣기") },
                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                            onClick = { menuOpen = false; onPasteLyrics(track) },
                        )
                        DropdownMenuItem(
                            text = { Text("가사 파일 연결") },
                            leadingIcon = { Icon(Icons.Filled.UploadFile, contentDescription = null) },
                            onClick = { menuOpen = false; onPickLyricsFile(track) },
                        )
                        DropdownMenuItem(
                            text = { Text("목록에서 빼기") },
                            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                            onClick = { menuOpen = false; onDelete(track) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPlayer(
    track: Track,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    Surface(tonalElevation = 3.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onClick() }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(track, size = 44)
            Spacer(Modifier.width(12.dp))
            Text(
                track.title,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = onPlayPause) {
                Icon(
                    if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "일시정지" else "재생",
                )
            }
            IconButton(onClick = onNext) {
                Icon(Icons.Filled.SkipNext, contentDescription = "다음 곡")
            }
        }
    }
}

@Composable
private fun TextInputDialog(
    title: String,
    initial: String,
    singleLine: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = singleLine,
                minLines = if (singleLine) 1 else 8,
                maxLines = if (singleLine) 1 else 14,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(text) }) { Text("저장") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

@Composable
private fun PlayerScreen(
    track: Track,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    shuffle: Boolean,
    repeatMode: Int,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onRename: () -> Unit,
    onPasteLyrics: () -> Unit,
    onPickLyricsFile: () -> Unit,
    onExportLyrics: () -> Unit,
    onSaveLyrics: (String) -> Unit,
    onRestartForSync: () -> Unit,
) {
    var autoScroll by remember { mutableStateOf(true) }
    var scrubbing by remember { mutableStateOf<Float?>(null) }

    // 탭 싱크 상태: 줄 시작마다 버튼을 눌러 타임스탬프 기록
    var syncing by remember(track.uri) { mutableStateOf(false) }
    var syncIndex by remember(track.uri) { mutableIntStateOf(0) }
    val syncStamps = remember(track.uri) { mutableStateListOf<Long>() }

    val lyricLines = remember(track.lyrics) {
        track.lyrics?.let { Lyrics.parse(it) }.orEmpty()
    }
    val synced = Lyrics.isSynced(lyricLines)
    val currentLine = if (syncing) syncIndex
    else Lyrics.currentLineIndex(lyricLines, positionMs, durationMs)

    val lyricsState = rememberLazyListState()
    LaunchedEffect(currentLine, autoScroll, syncing) {
        if ((autoScroll || syncing) && currentLine >= 0 && lyricLines.isNotEmpty()) {
            lyricsState.animateScrollToItem(currentLine.coerceAtMost(lyricLines.lastIndex))
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Artwork(track, size = 180)
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                track.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            IconButton(onClick = onRename) {
                Icon(Icons.Filled.Edit, contentDescription = "제목 수정", modifier = Modifier.size(18.dp))
            }
        }
        if (track.artist.isNotBlank()) {
            Text(track.artist, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))

        val sliderValue = scrubbing ?: positionMs.toFloat()
        Slider(
            value = sliderValue,
            onValueChange = { scrubbing = it },
            onValueChangeFinished = {
                scrubbing?.let { onSeek(it.toLong()) }
                scrubbing = null
            },
            valueRange = 0f..durationMs.coerceAtLeast(1).toFloat(),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(sliderValue.toLong()), style = MaterialTheme.typography.bodySmall)
            Text(formatTime(durationMs), style = MaterialTheme.typography.bodySmall)
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier.fillMaxWidth(),
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    Icons.Filled.Shuffle,
                    contentDescription = "랜덤 재생",
                    tint = if (shuffle) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onPrevious) {
                Icon(Icons.Filled.SkipPrevious, contentDescription = "이전 곡", modifier = Modifier.size(36.dp))
            }
            IconButton(onClick = onPlayPause) {
                Icon(
                    if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "일시정지" else "재생",
                    modifier = Modifier.size(56.dp),
                )
            }
            IconButton(onClick = onNext) {
                Icon(Icons.Filled.SkipNext, contentDescription = "다음 곡", modifier = Modifier.size(36.dp))
            }
            IconButton(onClick = onCycleRepeat) {
                Icon(
                    if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                    contentDescription = "반복",
                    tint = if (repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            when {
                shuffle -> "랜덤 재생 중"
                repeatMode == Player.REPEAT_MODE_ONE -> "한 곡 반복 중"
                repeatMode == Player.REPEAT_MODE_ALL -> "전체 반복 중"
                else -> "순차 재생 중"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(16.dp))

        // 가사 영역
        if (lyricLines.isEmpty()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("가사가 없어요", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onPasteLyrics) { Text("가사 붙여넣기") }
                    OutlinedButton(onClick = onPickLyricsFile) { Text("가사 파일") }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    if (synced) "동기화 가사 (자동 배분이면 탭 싱크로 다듬어 보세요)" else "가사 (대략 자동 스크롤)",
                    style = MaterialTheme.typography.labelLarge,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("자동 스크롤", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = autoScroll, onCheckedChange = { autoScroll = it })
                }
            }

            LazyColumn(
                state = lyricsState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                itemsIndexed(lyricLines) { index, line ->
                    val isCurrent = index == currentLine
                    Text(
                        text = line.text.ifBlank { " " },
                        fontSize = if (isCurrent) 19.sp else 16.sp,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                        color = if (isCurrent) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            if (syncing) {
                Text(
                    "탭 싱크 중: ${syncIndex + 1} / ${lyricLines.size} 줄 — 줄이 시작될 때 버튼을 누르세요",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        syncStamps.add(positionMs)
                        if (syncIndex >= lyricLines.lastIndex) {
                            // 마지막 줄까지 기록 → .lrc 형식으로 저장
                            val lrc = lyricLines.mapIndexed { i, line ->
                                val stamp = syncStamps.getOrNull(i)
                                if (stamp != null) "${Lyrics.formatLrcTime(stamp)}${line.text}" else line.text
                            }.joinToString("\n")
                            onSaveLyrics(lrc)
                            syncing = false
                        } else {
                            syncIndex++
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                ) {
                    Text(if (syncIndex >= lyricLines.lastIndex) "마지막 줄 기록하고 저장" else "이 줄 시작!")
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            if (syncStamps.isNotEmpty()) {
                                syncStamps.removeAt(syncStamps.lastIndex)
                                syncIndex = (syncIndex - 1).coerceAtLeast(0)
                            }
                        },
                        enabled = syncStamps.isNotEmpty(),
                    ) { Text("한 줄 되돌리기") }
                    OutlinedButton(onClick = { syncing = false }) { Text("취소") }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    run {
                        Button(onClick = {
                            syncStamps.clear()
                            syncIndex = 0
                            syncing = true
                            onRestartForSync()
                        }) {
                            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (synced) "탭 싱크 다듬기" else "탭 싱크 시작")
                        }
                    }
                    OutlinedButton(onClick = onPasteLyrics) { Text("가사 수정") }
                    if (synced) {
                        OutlinedButton(onClick = onExportLyrics) { Text(".lrc 내보내기") }
                    }
                }
            }
        }
    }
}
