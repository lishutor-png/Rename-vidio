package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.GoldenAmber
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextWhite

@Composable
fun LishLogoMark(
  modifier: Modifier = Modifier,
  size: Dp = 44.dp,
) {
  Box(
    modifier = modifier
      .size(size)
      .clip(RoundedCornerShape(12.dp))
      .background(
        Brush.linearGradient(
          colors = listOf(NavyCard, NavyVoid),
        )
      )
      .border(1.dp, ElectricBlue.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.size(size * 0.68f)) {
      val w = this.size.width
      val h = this.size.height

      // Golden folder top tab
      val tabPath = Path().apply {
        moveTo(w * 0.10f, h * 0.25f)
        lineTo(w * 0.42f, h * 0.25f)
        lineTo(w * 0.52f, h * 0.36f)
        lineTo(w * 0.88f, h * 0.36f)
        lineTo(w * 0.88f, h * 0.44f)
        lineTo(w * 0.10f, h * 0.44f)
        close()
      }
      drawPath(path = tabPath, color = GoldenAmber)

      // Electric blue folder body
      drawRoundRect(
        brush = Brush.verticalGradient(
          colors = listOf(ElectricBlueBright, ElectricBlue),
        ),
        topLeft = Offset(w * 0.08f, h * 0.34f),
        size = Size(w * 0.84f, h * 0.54f),
        cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
      )

      // Crisp navy outline around folder
      drawRoundRect(
        color = NavyVoid,
        topLeft = Offset(w * 0.08f, h * 0.34f),
        size = Size(w * 0.84f, h * 0.54f),
        cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
        style = Stroke(width = w * 0.05f),
      )

      // Centered white cinema play triangle
      val playPath = Path().apply {
        moveTo(w * 0.42f, h * 0.47f)
        lineTo(w * 0.68f, h * 0.61f)
        lineTo(w * 0.42f, h * 0.75f)
        close()
      }
      drawPath(path = playPath, color = TextWhite)
      drawPath(
        path = playPath,
        color = TextWhite,
        style = Stroke(width = w * 0.04f, cap = StrokeCap.Round, join = StrokeJoin.Round),
      )
    }
  }
}

@Composable
fun LishHeaderBar(
  onSettingsClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.weight(1f),
    ) {
      LishLogoMark(size = 44.dp)
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.titleLarge,
          color = TextWhite,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = stringResource(R.string.app_subtitle),
            style = MaterialTheme.typography.labelMedium,
            color = GoldenAmber,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }

    IconButton(
      onClick = onSettingsClick,
      modifier = Modifier
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(12.dp))
        .background(NavyCard)
        .border(1.dp, NavyBorder, RoundedCornerShape(12.dp))
        .testTag("settings_button"),
    ) {
      Icon(
        imageVector = Icons.Outlined.Settings,
        contentDescription = stringResource(R.string.action_settings),
        tint = TextSecondary,
      )
    }
  }
}
