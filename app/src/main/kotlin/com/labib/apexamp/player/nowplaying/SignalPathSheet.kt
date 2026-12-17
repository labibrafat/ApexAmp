package com.labib.apexamp.player.nowplaying

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.labib.apexamp.model.SignalPathReport

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignalPathSheet(
  report: SignalPathReport,
  accentColor: Color,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = Color(0xFF12161F),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(modifier = Modifier.size(10.dp).background(accentColor, CircleShape))
        Text("Audio Signal Path", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
      }

      val srcDesc = if (report.sourceRateHz > 0) {
        val bits = if (report.sourceBitDepth > 0) "${report.sourceBitDepth}-bit " else ""
        "${report.sourceCodec} • $bits${report.sourceRateHz} Hz • ${report.sourceChannels}ch"
      } else {
        "Idle — No active stream"
      }

      StageCard(
        stage = "1. Native Decoder",
        detail = srcDesc,
        badge = if (report.nextTrackPreloaded) "Dual-Deck Preloaded" else "Single Deck",
        accentColor = accentColor,
      )
      StageCard(
        stage = "2. Float32 / 64-bit SVF DSP",
        detail = "${report.activeMode} • IEEE-754 + FTZ Guard",
        badge = if (report.crossfadeMs > 0) "Crossfade ${report.crossfadeMs / 1000}s" else "Gapless",
        accentColor = accentColor,
      )
      StageCard(
        stage = "3. 2-Stage O(1) Lookahead Limiter",
        detail = "1.5 ms sliding peak hold + boxcar FIR • -0.3 dBFS ceiling",
        badge = "0 Heap Allocs",
        accentColor = accentColor,
      )
      StageCard(
        stage = "4. ${report.outputBackend}",
        detail = "Sharing: ${report.actualSharingMode} • Output: ${report.outputRateHz} Hz",
        badge = "XRuns: ${report.xrunCount}",
        accentColor = if (report.actualSharingMode == "Exclusive") Color(0xFF56E39F) else accentColor,
      )

      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
private fun StageCard(
  stage: String,
  detail: String,
  badge: String,
  accentColor: Color,
) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    color = Color.White.copy(alpha = 0.05f),
    border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.10f)),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(stage, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
        Spacer(Modifier.height(2.dp))
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      Spacer(Modifier.width(8.dp))
      Surface(
        shape = RoundedCornerShape(50),
        color = accentColor.copy(alpha = 0.16f),
      ) {
        Text(
          badge,
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
          color = accentColor,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
      }
    }
  }
}
