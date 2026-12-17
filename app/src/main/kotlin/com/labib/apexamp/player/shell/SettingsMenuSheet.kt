package com.labib.apexamp.player.shell

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.labib.apexamp.library.prefs.ApexUiPrefs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsMenuSheet(
  prefs: ApexUiPrefs,
  accentColor: Color,
  onToggleAzScroll: (Boolean) -> Unit,
  onToggleBlendedCover: (Boolean) -> Unit,
  onToggleScrollingWaveform: (Boolean) -> Unit,
  onToggleProButtons: (Boolean) -> Unit,
  onToggleMiniPlayerSeekbar: (Boolean) -> Unit,
  onToggleAmoledSkin: (Boolean) -> Unit,
  onToggleStartAtLibrary: (Boolean) -> Unit,
  onOpenSignalPath: () -> Unit,
  onOpenQueue: () -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = Color(0xFF10131C),
    contentColor = Color.White,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = "ApexAmp Menu & Look",
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        color = Color.White,
      )
      Text(
        text = "All navigation, list & player tweaks apply instantly",
        style = MaterialTheme.typography.bodySmall,
        color = Color.White.copy(alpha = 0.62f),
      )

      Spacer(Modifier.height(6.dp))
      HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

      PrefToggleRow(
        title = "A–Z Fast Scroll",
        subtitle = "Show alphabetical quick-jump rail in library lists",
        checked = prefs.azScrollEnabled,
        accentColor = accentColor,
        onCheckedChange = onToggleAzScroll,
      )
      PrefToggleRow(
        title = "Blended Full Cover",
        subtitle = "Blend edge-to-edge cover art into the dynamic backdrop",
        checked = prefs.blendedCover,
        accentColor = accentColor,
        onCheckedChange = onToggleBlendedCover,
      )
      PrefToggleRow(
        title = "Scrolling Waveform Seekbar",
        subtitle = "Center playhead with horizontally scrolling waveform",
        checked = prefs.scrollingWaveform,
        accentColor = accentColor,
        onCheckedChange = onToggleScrollingWaveform,
      )
      PrefToggleRow(
        title = "Pro Buttons (<< / >>)",
        subtitle = "Overlay skip buttons on the scrolling waveform",
        checked = prefs.proButtons,
        accentColor = accentColor,
        onCheckedChange = onToggleProButtons,
      )
      PrefToggleRow(
        title = "Seekbar in Mini-Player",
        subtitle = "Show interactive scrub seekbar along mini-player bottom",
        checked = prefs.miniPlayerSeekbarEnabled,
        accentColor = accentColor,
        onCheckedChange = onToggleMiniPlayerSeekbar,
      )
      PrefToggleRow(
        title = "AMOLED Pure Black Skin",
        subtitle = "Deep black base with subtle accent glow",
        checked = prefs.amoledSkin,
        accentColor = accentColor,
        onCheckedChange = onToggleAmoledSkin,
      )
      PrefToggleRow(
        title = "Start at Library",
        subtitle = "Open Library first on app launch",
        checked = prefs.startAtLibrary,
        accentColor = accentColor,
        onCheckedChange = onToggleStartAtLibrary,
      )

      HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
      Spacer(Modifier.height(2.dp))

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clickable { onDismiss(); onOpenSignalPath() }
          .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = accentColor)
        Spacer(Modifier.width(12.dp))
        Text("Audio Info & Signal Path", style = MaterialTheme.typography.bodyLarge, color = Color.White)
      }
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clickable { onDismiss(); onOpenQueue() }
          .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = accentColor)
        Spacer(Modifier.width(12.dp))
        Text("Queue & Load Audio Files", style = MaterialTheme.typography.bodyLarge, color = Color.White)
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
private fun PrefToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  accentColor: Color,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable { onCheckedChange(!checked) }
      .padding(vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = Color.White)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.60f))
    }
    Spacer(Modifier.width(10.dp))
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors = SwitchDefaults.colors(
        checkedThumbColor = Color.Black,
        checkedTrackColor = accentColor,
      ),
    )
  }
}
