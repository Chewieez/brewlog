package com.brewlog.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.brewlog.app.model.WatchBrewMode
import com.brewlog.app.model.formatTimerClock
import com.brewlog.app.theme.BrewLogWearColors

@Composable
fun BrewCompleteScreen(
  recipeName: String,
  elapsedSeconds: Int,
  mode: WatchBrewMode,
  splitCount: Int,
  onDone: () -> Unit,
  onBrewAgain: () -> Unit,
) {
  val scrollState = rememberScrollState()
  val focusRequester = remember { FocusRequester() }

  ScreenScaffold(
    scrollState = scrollState,
    modifier = Modifier
      .fillMaxSize()
      .background(BrewLogWearColors.Canvas),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .background(BrewLogWearColors.Canvas)
        .requestFocusOnHierarchyActive()
        .rotaryScrollable(
          behavior = RotaryScrollableDefaults.behavior(scrollableState = scrollState),
          focusRequester = focusRequester,
        )
        .verticalScroll(scrollState)
        .padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 22.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Text(
        text = "Brew Complete",
        color = BrewLogWearColors.StatusSuccess,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(3.dp))
      Text(
        text = formatTimerClock(elapsedSeconds),
        color = BrewLogWearColors.Foreground,
        style = BrewLogWearColors.TimerNumeralStyle.copy(fontSize = 34.sp),
        maxLines = 1,
      )
      Spacer(modifier = Modifier.height(3.dp))
      val splitWord = if (splitCount == 1) "split" else "splits"
      Text(
        text = if (mode == WatchBrewMode.FREE_BREW) "$splitCount $splitWord" else recipeName,
        color = BrewLogWearColors.ForegroundSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(8.dp))
      Button(
        onClick = onDone,
        modifier = Modifier
          .fillMaxWidth(0.62f)
          .height(36.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = BrewLogWearColors.Accent,
          contentColor = BrewLogWearColors.Canvas,
        ),
      ) {
        Text(
          text = "Done",
          modifier = Modifier.fillMaxWidth(),
          textAlign = TextAlign.Center,
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp,
          maxLines = 1,
        )
      }
      Spacer(modifier = Modifier.height(5.dp))
      Button(
        onClick = onBrewAgain,
        modifier = Modifier
          .fillMaxWidth(0.52f)
          .height(33.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = BrewLogWearColors.Panel,
          contentColor = BrewLogWearColors.Foreground,
        ),
        border = BorderStroke(1.dp, BrewLogWearColors.PanelBorder),
      ) {
        Text(
          text = "Brew Again",
          modifier = Modifier.fillMaxWidth(),
          textAlign = TextAlign.Center,
          fontWeight = FontWeight.SemiBold,
          fontSize = 12.sp,
          maxLines = 1,
        )
      }
    }
  }
}
