package com.brewlog.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
        .verticalScroll(scrollState)
        .padding(horizontal = 16.dp, vertical = 22.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
    Text(
      text = "Brew Complete",
      color = BrewLogWearColors.StatusSuccess,
      fontSize = 14.sp,
      fontWeight = FontWeight.Bold,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = formatTimerClock(elapsedSeconds),
      color = BrewLogWearColors.Foreground,
      style = BrewLogWearColors.TimerNumeralStyle.copy(fontSize = 30.sp),
      maxLines = 1,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = if (mode == WatchBrewMode.FREE_BREW) "$splitCount splits" else recipeName,
      color = BrewLogWearColors.ForegroundSecondary,
      fontSize = 12.sp,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(12.dp))
    Button(
      onClick = onDone,
      modifier = Modifier.fillMaxWidth(),
      colors = ButtonDefaults.buttonColors(
        containerColor = BrewLogWearColors.Accent,
        contentColor = BrewLogWearColors.Canvas,
      ),
    ) {
      Text(
        text = "Done",
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
      )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Button(
      onClick = onBrewAgain,
      modifier = Modifier.fillMaxWidth(),
      colors = ButtonDefaults.buttonColors(
        containerColor = BrewLogWearColors.Panel,
        contentColor = BrewLogWearColors.Foreground,
      ),
      border = BorderStroke(1.dp, BrewLogWearColors.PanelBorder),
    ) {
      Text(
        text = "Brew Again",
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
      )
    }
  }
  }
}
