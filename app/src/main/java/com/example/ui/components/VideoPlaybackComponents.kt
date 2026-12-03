package com.example.ui.components

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import com.example.R
import com.example.data.VideoFormatValidator
import com.example.model.VideoItem
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.GoldenAmber
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhite
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

val PLAYBACK_SPEED_OPTIONS = listOf(1f, 1.5f, 2f, 3f, 4f)

sealed interface SafPlaybackCheckResult {
  data class Ready(val playableUri: Uri) : SafPlaybackCheckResult
  data class Error(val message: String) : SafPlaybackCheckResult
}

fun formatPlaybackSpeedLabel(speed: Float): String {
  return if (speed == speed.toInt().toFloat()) {
    "${speed.toInt()}x"
  } else {
    "${speed}x"
  }
}

fun buildFriendlyPlaybackError(error: PlaybackException): String {
  return when (error.errorCode) {
    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
    PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED -> {
      "Format atau codec video tidak didukung oleh decoder perangkat ini (${error.errorCodeName})."
    }
    PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> {
      "Izin baca SAF untuk file video ini ditolak atau kedaluwarsa. Pilih ulang folder video Anda (${error.errorCodeName})."
    }
    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
    PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
    PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> {
      "File video tidak dapat diakses, rusak, atau telah dipindahkan (${error.errorCodeName})."
    }
    else -> {
      "Gagal memutar video (${error.errorCodeName}). Periksa izin folder, file, atau codec video."
    }
  }
}

/**
 * Validates SAF/content URI readability before feeding it to Media3 ExoPlayer,
 * ensuring persisted tree permissions and post-rename URIs are resolved reliably.
 */
suspend fun validateSafVideoUri(
  context: Context,
  rawUriString: String,
  activeFolderTreeUriString: String? = null,
  documentId: String? = null,
): SafPlaybackCheckResult = withContext(Dispatchers.IO) {
  if (rawUriString.isBlank()) {
    return@withContext SafPlaybackCheckResult.Error(
      "URI video kosong atau tidak valid."
    )
  }

  val primaryUri = runCatching { Uri.parse(rawUriString) }.getOrNull()
    ?: return@withContext SafPlaybackCheckResult.Error("Format URI video tidak valid.")

  if (primaryUri.scheme.equals("file", ignoreCase = true)) {
    val file = File(primaryUri.path.orEmpty())
    return@withContext if (file.exists() && file.canRead()) {
      SafPlaybackCheckResult.Ready(primaryUri)
    } else {
      SafPlaybackCheckResult.Error("File video tidak ditemukan atau tidak dapat dibaca.")
    }
  }

  val candidateUris = buildList {
    add(primaryUri)
    if (!activeFolderTreeUriString.isNullOrBlank()) {
      val treeUri = runCatching { Uri.parse(activeFolderTreeUriString) }.getOrNull()
      val resolvedDocId = documentId?.takeIf { it.isNotBlank() }
        ?: runCatching { DocumentsContract.getDocumentId(primaryUri) }.getOrNull()
      if (treeUri != null && !resolvedDocId.isNullOrBlank()) {
        val treeDocUri = runCatching {
          DocumentsContract.buildDocumentUriUsingTree(treeUri, resolvedDocId)
        }.getOrNull()
        if (treeDocUri != null && treeDocUri != primaryUri) {
          add(treeDocUri)
        }
      }
    }
  }

  val resolver = context.contentResolver
  var lastThrowable: Throwable? = null

  for (candidate in candidateUris) {
    try {
      resolver.openAssetFileDescriptor(candidate, "r")?.use { afd ->
        if (afd.length == 0L) {
          return@withContext SafPlaybackCheckResult.Error(
            "File video berukuran 0 byte atau belum selesai ditulis."
          )
        }
        return@withContext SafPlaybackCheckResult.Ready(candidate)
      }
    } catch (throwable: Throwable) {
      lastThrowable = throwable
    }
  }

  val hasAnyPersistedRead = if (!activeFolderTreeUriString.isNullOrBlank()) {
    val activeTree = runCatching { Uri.parse(activeFolderTreeUriString) }.getOrNull()
    resolver.persistedUriPermissions.any { it.uri == activeTree && it.isReadPermission }
  } else {
    resolver.persistedUriPermissions.any { it.isReadPermission }
  }

  val message = when {
    lastThrowable is SecurityException || (!hasAnyPersistedRead && candidateUris.any { it.scheme == "content" }) -> {
      "Izin baca SAF untuk folder video tidak tersedia atau sudah kedaluwarsa. Silakan pilih ulang folder pada tab Video."
    }
    lastThrowable is FileNotFoundException -> {
      "File video tidak ditemukan di folder SAF. File mungkin telah dipindahkan atau dihapus."
    }
    lastThrowable != null -> {
      "Video tidak dapat dibuka (${lastThrowable.localizedMessage ?: lastThrowable.javaClass.simpleName})."
    }
    else -> {
      "File video tidak dapat dibuka dari penyimpanan SAF."
    }
  }

  SafPlaybackCheckResult.Error(message)
}

@Composable
fun QuickReorderVideoPreviewCard(
  selectedVideo: VideoItem?,
  activeFolderTreeUriString: String?,
  onClearPreview: () -> Unit,
  onOpenFullscreen: (VideoItem) -> Unit,
  modifier: Modifier = Modifier,
) {
  CompactInlineVideoPreviewCard(
    selectedVideo = selectedVideo,
    activeFolderTreeUriString = activeFolderTreeUriString,
    onClearPreview = onClearPreview,
    onOpenFullscreen = onOpenFullscreen,
    showEmptyHintCard = true,
    modifier = modifier,
  )
}

@OptIn(UnstableApi::class)
@Composable
fun CompactInlineVideoPreviewCard(
  selectedVideo: VideoItem?,
  activeFolderTreeUriString: String?,
  onClearPreview: () -> Unit,
  onOpenFullscreen: (VideoItem) -> Unit,
  modifier: Modifier = Modifier,
  showEmptyHintCard: Boolean = false,
  isCollapsed: Boolean = false,
  onToggleCollapsed: (() -> Unit)? = null,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  if (selectedVideo == null) {
    if (showEmptyHintCard) {
      Surface(
        modifier = modifier
          .fillMaxWidth()
          .testTag("quick_preview_empty_card"),
        shape = RoundedCornerShape(16.dp),
        color = NavyCard,
        border = BorderStroke(1.dp, NavyBorder),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            modifier = Modifier
              .size(44.dp, 32.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(ElectricBlueContainer),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Filled.Movie,
              contentDescription = null,
              tint = GoldenAmber,
              modifier = Modifier.size(18.dp),
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.quick_preview_title),
              style = MaterialTheme.typography.titleSmall,
              color = TextWhite,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = stringResource(R.string.quick_preview_empty_hint),
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
    return
  }

  var isPlaying by remember { mutableStateOf(false) }
  var isBuffering by remember { mutableStateOf(true) }
  var durationMs by remember { mutableLongStateOf(0L) }
  var positionMs by remember { mutableLongStateOf(0L) }
  var isScrubbing by remember { mutableStateOf(false) }
  var scrubPositionMs by remember { mutableLongStateOf(0L) }
  var currentSpeed by remember { mutableFloatStateOf(1f) }
  var isMuted by remember { mutableStateOf(false) }
  var playerErrorMessage by remember { mutableStateOf<String?>(null) }
  var retryNonce by remember { mutableIntStateOf(0) }

  // Single managed ExoPlayer instance, created lazily ONLY after SAF URI validation succeeds
  var exoPlayer by remember { mutableStateOf<ExoPlayer?>(null) }

  // Attach listener and release cleanly when leaving screen
  DisposableEffect(exoPlayer) {
    val activePlayer = exoPlayer
    if (activePlayer == null) {
      onDispose { }
    } else {
      val listener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
          isPlaying = playing
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
          isBuffering = playbackState == Player.STATE_BUFFERING
          if (playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED) {
            val dur = activePlayer.duration
            if (dur > 0L) durationMs = dur
          }
          if (playbackState == Player.STATE_ENDED) {
            isPlaying = false
          }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
          currentSpeed = playbackParameters.speed
        }

        override fun onPlayerError(error: PlaybackException) {
          isPlaying = false
          isBuffering = false
          runCatching { activePlayer.stop() }
          playerErrorMessage = buildFriendlyPlaybackError(error)
        }
      }
      activePlayer.addListener(listener)
      onDispose {
        runCatching { activePlayer.stop() }
        runCatching { activePlayer.removeListener(listener) }
        runCatching { activePlayer.release() }
      }
    }
  }

  // Pause automatically when lifecycle goes background/inactive
  DisposableEffect(lifecycleOwner, exoPlayer) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
        runCatching { exoPlayer?.pause() }
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  LaunchedEffect(isCollapsed) {
    if (isCollapsed) {
      runCatching { exoPlayer?.pause() }
    }
  }

  // Validate URI BEFORE constructing/preparing ExoPlayer; reuse single player instance across switches
  LaunchedEffect(selectedVideo.uriString, activeFolderTreeUriString, retryNonce) {
    runCatching {
      exoPlayer?.stop()
      exoPlayer?.clearMediaItems()
    }
    isPlaying = false
    isBuffering = true
    durationMs = 0L
    positionMs = 0L
    scrubPositionMs = 0L
    isScrubbing = false
    playerErrorMessage = null

    when (
      val check = validateSafVideoUri(
        context = context,
        rawUriString = selectedVideo.uriString,
        activeFolderTreeUriString = activeFolderTreeUriString,
        documentId = selectedVideo.documentId,
      )
    ) {
      is SafPlaybackCheckResult.Error -> {
        isBuffering = false
        isPlaying = false
        playerErrorMessage = check.message
      }
      is SafPlaybackCheckResult.Ready -> {
        val activePlayer = exoPlayer ?: runCatching {
          val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
          ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(audioAttributes, true)
            setHandleAudioBecomingNoisy(true)
          }
        }.getOrElse { err ->
          isBuffering = false
          isPlaying = false
          playerErrorMessage =
            "Pemutar gagal diinisialisasi (${err.localizedMessage ?: err.javaClass.simpleName})."
          return@LaunchedEffect
        }.also { created ->
          exoPlayer = created
        }

        runCatching {
          activePlayer.volume = if (isMuted) 0f else 1f
          activePlayer.setMediaItem(MediaItem.fromUri(check.playableUri))
          activePlayer.setPlaybackSpeed(currentSpeed)
          activePlayer.prepare()
          activePlayer.playWhenReady = !isCollapsed
        }.onFailure { err ->
          isBuffering = false
          isPlaying = false
          playerErrorMessage =
            "Gagal memuat video (${err.localizedMessage ?: err.javaClass.simpleName})."
        }
      }
    }
  }

  // Poll timeline position smoothly while active
  LaunchedEffect(exoPlayer, isPlaying, isScrubbing) {
    val activePlayer = exoPlayer ?: return@LaunchedEffect
    while (true) {
      if (!isScrubbing) {
        positionMs = activePlayer.currentPosition.coerceAtLeast(0L)
        val dur = activePlayer.duration
        if (dur > 0L) durationMs = dur
      }
      delay(if (isPlaying) 200L else 500L)
    }
  }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .testTag("quick_preview_player_card"),
    shape = RoundedCornerShape(16.dp),
    color = NavyCard,
    border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.65f)),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      // Top Title Bar
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = ElectricBlueContainer,
        ) {
          Text(
            text = selectedVideo.formatLabel,
            style = MaterialTheme.typography.labelSmall,
            color = GoldenAmber,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }

        Text(
          text = selectedVideo.name,
          style = MaterialTheme.typography.labelLarge,
          color = TextWhite,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )

        if (onToggleCollapsed != null) {
          IconButton(
            onClick = onToggleCollapsed,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .size(36.dp)
              .testTag(if (isCollapsed) "quick_preview_show_button" else "quick_preview_hide_button"),
          ) {
            Icon(
              imageVector = if (isCollapsed) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
              contentDescription = if (isCollapsed) "Tampilkan pratinjau" else "Sembunyikan pratinjau",
              tint = GoldenAmber,
              modifier = Modifier.size(20.dp),
            )
          }
        }

        IconButton(
          onClick = {
            runCatching { exoPlayer?.pause() }
            onOpenFullscreen(selectedVideo)
          },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(36.dp)
            .testTag("quick_preview_fullscreen_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Fullscreen,
            contentDescription = "Buka pemutar layar penuh",
            tint = ElectricBlueBright,
            modifier = Modifier.size(20.dp),
          )
        }

        IconButton(
          onClick = {
            runCatching {
              exoPlayer?.stop()
              exoPlayer?.clearMediaItems()
            }
            onClearPreview()
          },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(36.dp)
            .testTag("quick_preview_close_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = "Tutup pratinjau cepat",
            tint = TextSecondary,
            modifier = Modifier.size(20.dp),
          )
        }
      }

      if (isCollapsed) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(NavySurface)
            .clickable { onToggleCollapsed?.invoke() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("quick_preview_collapsed_bar"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "Pratinjau disembunyikan • ketuk untuk menampilkan kembali",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            modifier = Modifier.weight(1f),
          )
          Text(
            text = "Tampilkan",
            style = MaterialTheme.typography.labelSmall,
            color = GoldenAmber,
            fontWeight = FontWeight.Bold,
          )
        }
      } else {

      // 16:9 Viewport matching portrait width proportionally (uncropped, un-stretched)
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 380.dp)
          .align(Alignment.CenterHorizontally)
          .aspectRatio(16f / 9f)
          .clip(RoundedCornerShape(12.dp))
          .background(Color.Black)
          .testTag("quick_preview_viewport"),
        contentAlignment = Alignment.Center,
      ) {
        exoPlayer?.let { activePlayer ->
          ContentFrame(
            player = activePlayer,
            modifier = Modifier.fillMaxSize(),
            surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
            contentScale = ContentScale.Fit,
          )
        }

        if (isBuffering && playerErrorMessage == null) {
          CircularProgressIndicator(
            modifier = Modifier.size(34.dp),
            color = GoldenAmber,
            trackColor = NavyBorder,
            strokeWidth = 3.dp,
          )
        }

        if (playerErrorMessage != null) {
          Column(
            modifier = Modifier
              .fillMaxSize()
              .background(NavyVoid.copy(alpha = 0.92f))
              .padding(12.dp)
              .testTag("quick_preview_error_box"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
          ) {
            Icon(
              imageVector = Icons.Filled.ErrorOutline,
              contentDescription = null,
              tint = ErrorCoral,
              modifier = Modifier.size(28.dp),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = playerErrorMessage.orEmpty(),
              style = MaterialTheme.typography.bodySmall,
              color = TextWhite,
              textAlign = TextAlign.Center,
              maxLines = 3,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(
                onClick = { retryNonce++ },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                colors = ButtonDefaults.buttonColors(
                  containerColor = ElectricBlue,
                  contentColor = TextWhite,
                ),
              ) {
                Icon(
                  imageVector = Icons.Filled.Refresh,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = stringResource(R.string.action_retry),
                  style = MaterialTheme.typography.labelSmall,
                )
              }
              TextButton(
                onClick = onClearPreview,
                modifier = Modifier.height(36.dp),
              ) {
                Text(
                  text = stringResource(R.string.action_close),
                  style = MaterialTheme.typography.labelSmall,
                  color = TextSecondary,
                )
              }
            }
          }
        }
      }

      // Play/Pause + Seek Bar + Duration + Mute
      val displayedPosition = if (isScrubbing) scrubPositionMs else positionMs
      val sliderMax = durationMs.coerceAtLeast(1L).toFloat()

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        IconButton(
          onClick = {
            val activePlayer = exoPlayer
            if (playerErrorMessage != null || activePlayer == null) {
              retryNonce++
            } else if (activePlayer.playbackState == Player.STATE_ENDED) {
              activePlayer.seekTo(0L)
              activePlayer.play()
            } else if (activePlayer.isPlaying) {
              activePlayer.pause()
            } else {
              activePlayer.play()
            }
          },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(40.dp)
            .clip(CircleShape)
            .background(ElectricBlue)
            .testTag("quick_preview_play_pause"),
        ) {
          Icon(
            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = if (isPlaying) "Jeda pratinjau" else "Putar pratinjau",
            tint = TextWhite,
            modifier = Modifier.size(22.dp),
          )
        }

        Text(
          text = VideoFormatValidator.formatDuration(displayedPosition),
          style = MaterialTheme.typography.labelSmall,
          color = TextWhite,
          modifier = Modifier.testTag("quick_preview_current_time"),
        )

        Slider(
          value = displayedPosition.toFloat().coerceIn(0f, sliderMax),
          onValueChange = { value ->
            isScrubbing = true
            scrubPositionMs = value.toLong()
          },
          onValueChangeFinished = {
            exoPlayer?.seekTo(scrubPositionMs)
            positionMs = scrubPositionMs
            isScrubbing = false
          },
          valueRange = 0f..sliderMax,
          enabled = durationMs > 0L && playerErrorMessage == null && exoPlayer != null,
          modifier = Modifier
            .weight(1f)
            .height(28.dp)
            .testTag("quick_preview_seek_slider"),
          colors = SliderDefaults.colors(
            thumbColor = GoldenAmber,
            activeTrackColor = ElectricBlue,
            inactiveTrackColor = NavyBorder,
          ),
        )

        Text(
          text = VideoFormatValidator.formatDuration(
            if (durationMs > 0L) durationMs else selectedVideo.durationMs
          ),
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
          modifier = Modifier.testTag("quick_preview_total_duration"),
        )

        IconButton(
          onClick = {
            val nextMuted = !isMuted
            isMuted = nextMuted
            exoPlayer?.volume = if (nextMuted) 0f else 1f
          },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(36.dp)
            .testTag("quick_preview_mute_button"),
        ) {
          Icon(
            imageVector = if (isMuted) {
              Icons.AutoMirrored.Filled.VolumeOff
            } else {
              Icons.AutoMirrored.Filled.VolumeUp
            },
            contentDescription = if (isMuted) "Nyalakan suara" else "Bisukan suara",
            tint = if (isMuted) ErrorCoral else ElectricBlueBright,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      // Speed Controls (1x .. 4x)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Kecepatan:",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )
        PLAYBACK_SPEED_OPTIONS.forEach { speed ->
          val selected = kotlin.math.abs(currentSpeed - speed) < 0.05f
          val speedLabel = formatPlaybackSpeedLabel(speed)
          Surface(
            modifier = Modifier
              .height(30.dp)
              .clip(RoundedCornerShape(8.dp))
              .clickable {
                currentSpeed = speed
                exoPlayer?.let { player ->
                  player.setPlaybackSpeed(speed)
                  currentSpeed = player.playbackParameters.speed
                }
              }
              .testTag("quick_preview_speed_$speedLabel"),
            shape = RoundedCornerShape(8.dp),
            color = if (selected) GoldenAmber else NavySurface,
            border = BorderStroke(1.dp, if (selected) GoldenAmber else NavyBorder),
          ) {
            Box(
              modifier = Modifier.padding(horizontal = 10.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = speedLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) NavyVoid else TextWhite,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
      }
      }
    }
  }
}
