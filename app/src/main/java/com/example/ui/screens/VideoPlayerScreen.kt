package com.example.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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
import com.example.R
import com.example.data.VideoFormatValidator
import com.example.ui.components.PLAYBACK_SPEED_OPTIONS
import com.example.ui.components.SafPlaybackCheckResult
import com.example.ui.components.buildFriendlyPlaybackError
import com.example.ui.components.formatPlaybackSpeedLabel
import com.example.ui.components.validateSafVideoUri
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.GoldenAmber
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhite
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
  videoUriString: String,
  videoTitle: String,
  videoFormat: String,
  onBack: () -> Unit,
  activeFolderTreeUriString: String? = null,
) {
  val context = LocalContext.current
  val view = LocalView.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val activity = context as? Activity

  var isFullscreen by rememberSaveable { mutableStateOf(false) }
  var isLandscape by rememberSaveable { mutableStateOf(false) }
  var controlsVisible by rememberSaveable { mutableStateOf(true) }

  var isPlaying by remember { mutableStateOf(false) }
  var isBuffering by remember { mutableStateOf(true) }
  var durationMs by remember { mutableLongStateOf(0L) }
  var positionMs by remember { mutableLongStateOf(0L) }
  var isScrubbing by remember { mutableStateOf(false) }
  var scrubPositionMs by remember { mutableLongStateOf(0L) }
  var currentSpeed by remember { mutableFloatStateOf(1f) }
  var currentVolume by remember { mutableFloatStateOf(1f) }
  var lastNonZeroVolume by remember { mutableFloatStateOf(1f) }
  var playerErrorMessage by remember { mutableStateOf<String?>(null) }
  var retryNonce by remember { mutableIntStateOf(0) }

  // Single managed ExoPlayer instance, created lazily ONLY after SAF URI validation succeeds
  var exoPlayer by remember { mutableStateOf<ExoPlayer?>(null) }

  // Attach listener BEFORE loading any media item, and release cleanly on exit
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

        override fun onVolumeChanged(volume: Float) {
          currentVolume = volume
          if (volume > 0f) lastNonZeroVolume = volume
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

  // Validate SAF URI readability and persisted permission BEFORE creating/preparing ExoPlayer
  LaunchedEffect(videoUriString, activeFolderTreeUriString, retryNonce) {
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
        rawUriString = videoUriString,
        activeFolderTreeUriString = activeFolderTreeUriString,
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
          activePlayer.volume = currentVolume
          activePlayer.setMediaItem(MediaItem.fromUri(check.playableUri))
          activePlayer.setPlaybackSpeed(currentSpeed)
          activePlayer.prepare()
          activePlayer.playWhenReady = true
        }.onFailure { err ->
          isBuffering = false
          isPlaying = false
          playerErrorMessage =
            "Gagal memuat video (${err.localizedMessage ?: err.javaClass.simpleName})."
        }
      }
    }
  }

  // Pause playback when app goes to background so audio never leaks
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

  // Apply fullscreen system bar visibility
  DisposableEffect(isFullscreen, view) {
    val window = activity?.window
    val controller = if (window != null) {
      WindowCompat.getInsetsController(window, view)
    } else {
      null
    }
    if (controller != null) {
      controller.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      if (isFullscreen) {
        controller.hide(WindowInsetsCompat.Type.systemBars())
      } else {
        controller.show(WindowInsetsCompat.Type.systemBars())
      }
    }
    onDispose {
      controller?.show(WindowInsetsCompat.Type.systemBars())
    }
  }

  // Apply landscape orientation toggle and restore on exit
  DisposableEffect(isLandscape) {
    if (activity != null) {
      activity.requestedOrientation = if (isLandscape) {
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
      } else {
        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
      }
    }
    onDispose {
      activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
  }

  // Poll timeline position smoothly while playing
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

  // Auto-hide controls after inactivity during playback
  LaunchedEffect(controlsVisible, isPlaying, isScrubbing) {
    if (controlsVisible && isPlaying && !isScrubbing) {
      delay(3500L)
      controlsVisible = false
    }
  }

  val handleBack = {
    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    onBack()
  }

  BackHandler(onBack = handleBack)

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black)
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
      ) {
        controlsVisible = !controlsVisible
      }
      .testTag("video_player_root"),
  ) {
    // Video render surface (initialized only after URI validation passes)
    exoPlayer?.let { activePlayer ->
      ContentFrame(
        player = activePlayer,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Fit,
      )
    }

    if (isBuffering && playerErrorMessage == null) {
      CircularProgressIndicator(
        modifier = Modifier
          .align(Alignment.Center)
          .size(48.dp),
        color = GoldenAmber,
        trackColor = NavyBorder,
      )
    }

    // Format / playback error overlay
    if (playerErrorMessage != null) {
      PlayerErrorOverlay(
        message = playerErrorMessage.orEmpty(),
        onRetry = { retryNonce++ },
        onBack = handleBack,
        modifier = Modifier.align(Alignment.Center),
      )
    }

    // Player HUD controls
    AnimatedVisibility(
      visible = controlsVisible && playerErrorMessage == null,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.fillMaxSize(),
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors = listOf(
                NavyVoid.copy(alpha = 0.85f),
                Color.Black.copy(alpha = 0.25f),
                NavyVoid.copy(alpha = 0.92f),
              )
            )
          )
      ) {
        // Top Bar
        Row(
          modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .then(if (!isFullscreen) Modifier.statusBarsPadding() else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
          ) {
            IconButton(
              onClick = handleBack,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(NavyCard.copy(alpha = 0.78f))
                .testTag("player_back_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                tint = TextWhite,
              )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = videoTitle,
                style = MaterialTheme.typography.titleMedium,
                color = TextWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "$videoFormat • ${formatPlaybackSpeedLabel(currentSpeed)}",
                style = MaterialTheme.typography.labelSmall,
                color = GoldenAmber,
              )
            }
          }

          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = { isLandscape = !isLandscape },
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(12.dp))
                .background(
                  if (isLandscape) ElectricBlue else NavyCard.copy(alpha = 0.78f)
                )
                .testTag("player_rotate_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.ScreenRotation,
                contentDescription = if (isLandscape) "Mode Portrait" else "Rotasi Landscape",
                tint = TextWhite,
              )
            }

            IconButton(
              onClick = { isFullscreen = !isFullscreen },
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(12.dp))
                .background(
                  if (isFullscreen) ElectricBlue else NavyCard.copy(alpha = 0.78f)
                )
                .testTag("player_fullscreen_button"),
            ) {
              Icon(
                imageVector = if (isFullscreen) {
                  Icons.Filled.FullscreenExit
                } else {
                  Icons.Filled.Fullscreen
                },
                contentDescription = if (isFullscreen) "Keluar Fullscreen" else "Fullscreen",
                tint = TextWhite,
              )
            }
          }
        }

        // Center Transport Controls
        Row(
          modifier = Modifier.align(Alignment.Center),
          horizontalArrangement = Arrangement.spacedBy(24.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = {
              val activePlayer = exoPlayer ?: return@IconButton
              val target = (activePlayer.currentPosition - 10_000L).coerceAtLeast(0L)
              activePlayer.seekTo(target)
              positionMs = target
            },
            modifier = Modifier
              .size(54.dp)
              .clip(CircleShape)
              .background(NavyCard.copy(alpha = 0.75f))
              .testTag("player_rewind_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Replay10,
              contentDescription = "Mundur 10 detik",
              tint = TextWhite,
              modifier = Modifier.size(28.dp),
            )
          }

          IconButton(
            onClick = {
              val activePlayer = exoPlayer ?: return@IconButton
              if (activePlayer.playbackState == Player.STATE_ENDED) {
                activePlayer.seekTo(0L)
                activePlayer.play()
              } else if (activePlayer.isPlaying) {
                activePlayer.pause()
              } else {
                activePlayer.play()
              }
            },
            modifier = Modifier
              .size(68.dp)
              .clip(CircleShape)
              .background(ElectricBlue)
              .testTag("player_play_pause_button"),
          ) {
            Icon(
              imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
              contentDescription = if (isPlaying) "Jeda" else "Putar",
              tint = TextWhite,
              modifier = Modifier.size(36.dp),
            )
          }

          IconButton(
            onClick = {
              val activePlayer = exoPlayer ?: return@IconButton
              val maxDur = activePlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
              val target = (activePlayer.currentPosition + 10_000L).coerceAtMost(maxDur)
              activePlayer.seekTo(target)
              positionMs = target
            },
            modifier = Modifier
              .size(54.dp)
              .clip(CircleShape)
              .background(NavyCard.copy(alpha = 0.75f))
              .testTag("player_forward_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Forward10,
              contentDescription = "Maju 10 detik",
              tint = TextWhite,
              modifier = Modifier.size(28.dp),
            )
          }
        }

        // Bottom Controls: Timeline, Speed (1x..4x), Volume
        Column(
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .then(if (!isFullscreen) Modifier.navigationBarsPadding() else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val displayedPosition = if (isScrubbing) scrubPositionMs else positionMs
          val sliderMax = durationMs.coerceAtLeast(1L).toFloat()

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = VideoFormatValidator.formatDuration(displayedPosition),
              style = MaterialTheme.typography.labelSmall,
              color = TextWhite,
              modifier = Modifier.testTag("player_current_time"),
            )
            Text(
              text = VideoFormatValidator.formatDuration(if (durationMs > 0L) durationMs else null),
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary,
              modifier = Modifier.testTag("player_total_duration"),
            )
          }

          Slider(
            value = displayedPosition.toFloat().coerceIn(0f, sliderMax),
            onValueChange = { newVal ->
              isScrubbing = true
              scrubPositionMs = newVal.toLong()
            },
            onValueChangeFinished = {
              exoPlayer?.seekTo(scrubPositionMs)
              positionMs = scrubPositionMs
              isScrubbing = false
            },
            valueRange = 0f..sliderMax,
            enabled = durationMs > 0L && exoPlayer != null,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("player_seek_slider"),
            colors = SliderDefaults.colors(
              thumbColor = GoldenAmber,
              activeTrackColor = ElectricBlue,
              inactiveTrackColor = NavyBorder,
            ),
          )

          // Speed Selector Row (1x, 1.5x, 2x, 3x, 4x) & Volume Control
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              PLAYBACK_SPEED_OPTIONS.forEach { speed ->
                val selected = kotlin.math.abs(currentSpeed - speed) < 0.05f
                Surface(
                  modifier = Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                      currentSpeed = speed
                      exoPlayer?.let { player ->
                        player.setPlaybackSpeed(speed)
                        currentSpeed = player.playbackParameters.speed
                      }
                    }
                    .testTag("speed_chip_${formatPlaybackSpeedLabel(speed)}"),
                  shape = RoundedCornerShape(10.dp),
                  color = if (selected) GoldenAmber else NavyCard.copy(alpha = 0.85f),
                  border = BorderStroke(
                    1.dp,
                    if (selected) GoldenAmber else NavyBorder,
                  ),
                ) {
                  Box(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = formatPlaybackSpeedLabel(speed),
                      style = MaterialTheme.typography.labelSmall,
                      color = if (selected) NavyVoid else TextWhite,
                      fontWeight = FontWeight.Bold,
                    )
                  }
                }
              }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Volume Control
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.widthIn(min = 120.dp, max = 168.dp),
            ) {
              IconButton(
                onClick = {
                  val targetVol = if (currentVolume > 0f) 0f else lastNonZeroVolume.coerceAtLeast(0.5f)
                  exoPlayer?.volume = targetVol
                  currentVolume = targetVol
                },
                modifier = Modifier
                  .minimumInteractiveComponentSize()
                  .size(40.dp)
                  .testTag("player_mute_button"),
              ) {
                Icon(
                  imageVector = if (currentVolume <= 0.01f) {
                    Icons.AutoMirrored.Filled.VolumeOff
                  } else {
                    Icons.AutoMirrored.Filled.VolumeUp
                  },
                  contentDescription = if (currentVolume <= 0.01f) "Nyalakan suara" else "Bisukan",
                  tint = if (currentVolume <= 0.01f) ErrorCoral else ElectricBlueBright,
                )
              }

              Slider(
                value = currentVolume,
                onValueChange = { vol ->
                  val clamped = vol.coerceIn(0f, 1f)
                  exoPlayer?.volume = clamped
                  currentVolume = clamped
                  if (clamped > 0f) lastNonZeroVolume = clamped
                },
                valueRange = 0f..1f,
                modifier = Modifier
                  .weight(1f)
                  .testTag("player_volume_slider"),
                colors = SliderDefaults.colors(
                  thumbColor = TextWhite,
                  activeTrackColor = ElectricBlueBright,
                  inactiveTrackColor = NavyBorder,
                ),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PlayerErrorOverlay(
  message: String,
  onRetry: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .padding(24.dp)
      .widthIn(max = 420.dp)
      .testTag("player_error_overlay"),
    shape = RoundedCornerShape(20.dp),
    color = NavyCard,
    border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.55f)),
  ) {
    Column(
      modifier = Modifier.padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.ErrorOutline,
        contentDescription = null,
        tint = ErrorCoral,
        modifier = Modifier.size(48.dp),
      )
      Text(
        text = stringResource(R.string.player_error_title),
        style = MaterialTheme.typography.titleMedium,
        color = TextWhite,
        textAlign = TextAlign.Center,
      )
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        textAlign = TextAlign.Center,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onBack,
          modifier = Modifier
            .weight(1f)
            .height(48.dp),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, NavyBorder),
        ) {
          Text(text = stringResource(R.string.action_back), color = TextWhite)
        }
        Button(
          onClick = onRetry,
          modifier = Modifier
            .weight(1f)
            .height(48.dp),
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = ElectricBlue,
            contentColor = TextWhite,
          ),
          contentPadding = PaddingValues(horizontal = 12.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(text = stringResource(R.string.action_retry))
        }
      }
    }
  }
}
