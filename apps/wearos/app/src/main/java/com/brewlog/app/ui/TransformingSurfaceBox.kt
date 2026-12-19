package com.brewlog.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope
import androidx.wear.compose.material3.SurfaceTransformation
import com.brewlog.app.theme.BrewLogWearColors

@Composable
internal fun TransformingSurfaceBox(
  transformation: SurfaceTransformation,
  modifier: Modifier = Modifier,
  containerColor: Color = BrewLogWearColors.Panel,
  borderColor: Color = BrewLogWearColors.PanelBorder,
  shape: Shape = RoundedCornerShape(12.dp),
  contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
  onClick: (() -> Unit)? = null,
  content: @Composable BoxScope.() -> Unit,
) {
  val containerPainter = remember(containerColor, borderColor, shape, transformation) {
    transformation.createContainerPainter(
      painter = ColorPainter(containerColor),
      shape = shape,
      border = BorderStroke(1.dp, borderColor),
    )
  }
  val clickableModifier = if (onClick != null) {
    Modifier
      .clip(shape)
      .clickable(role = Role.Button, onClick = onClick)
  } else {
    Modifier
  }
  Box(
    modifier = modifier
      .graphicsLayer {
        with(transformation) { applyContainerTransformation() }
      }
      .drawBehind {
        with(containerPainter) {
          draw(size)
        }
      }
      .then(clickableModifier)
      .padding(contentPadding),
  ) {
    Box(
      modifier = Modifier.graphicsLayer {
        with(transformation) { applyContentTransformation() }
      },
      content = content,
    )
  }
}

internal fun Modifier.shrinkOnTopExit(
  scope: TransformingLazyColumnItemScope,
  pivotY: Float = 0.8f,
): Modifier = graphicsLayer {
  with(scope) {
    val progress = scrollProgress
    if (!progress.isUnspecified && progress.topOffsetFraction < 0f) {
      val span = (progress.bottomOffsetFraction - progress.topOffsetFraction).coerceAtLeast(0.25f)
      val exitFraction = (-progress.topOffsetFraction / span).coerceIn(0f, 1f)
      val scale = 1f - (0.28f * exitFraction)
      scaleX = scale
      scaleY = scale
      alpha = 1f - (0.5f * exitFraction)
      transformOrigin = TransformOrigin(0.5f, pivotY)
    }
  }
}
