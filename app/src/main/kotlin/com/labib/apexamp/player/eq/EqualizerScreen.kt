package com.labib.apexamp.player.eq

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.labib.apexamp.model.EqBandConfig
import com.labib.apexamp.model.EqFilterType
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun EqualizerScreen(
  bands: List<EqBandConfig>,
  selectedBandIndex: Int,
  preampDb: Float,
  eqBypassed: Boolean,
  crossfadeMs: Int,
  accentColor: Color,
  onSelectBand: (Int) -> Unit,
  onPreampChange: (Float) -> Unit,
  onBypassToggle: (Boolean) -> Unit,
  onBandUpdate: (Int, EqFilterType?, Float?, Float?, Float?, Boolean?) -> Unit,
  onCrossfadeChangeMs: (Int) -> Unit,
  onResetEq: () -> Unit,
  bottomContentPadding: androidx.compose.ui.unit.Dp = 0.dp,
  modifier: Modifier = Modifier,
) {
  val bassDb = bands.getOrNull(0)?.gainDb ?: 0f
  val trebleDb = bands.getOrNull(9)?.gainDb ?: 0f

  Column(
    modifier = modifier
      .fillMaxSize()
      .statusBarsPadding()
      .verticalScroll(rememberScrollState())
      .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomContentPadding + 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Hardware Console Top Header
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        Text("64-bit SVF Equalizer", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        Text("Double-tap any dial to reset", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Active", style = MaterialTheme.typography.labelMedium)
        Switch(checked = !eqBypassed, onCheckedChange = { onBypassToggle(!it) })
        OutlinedButton(onClick = onResetEq) { Text("Flat") }
      }
    }

    // 4 Tactile Rotary Dials (Preamp, Bass Shelf, Treble Shelf, Crossfade)
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
      RotaryKnob(
        label = "PREAMP",
        value = preampDb,
        valueRange = -15f..15f,
        defaultValue = 0f,
        valueText = String.format(Locale.US, "%+.1fdB", preampDb),
        accentColor = accentColor,
        onValueChange = onPreampChange,
      )
      RotaryKnob(
        label = "BASS",
        value = bassDb,
        valueRange = -12f..12f,
        defaultValue = 0f,
        valueText = String.format(Locale.US, "%+.1fdB", bassDb),
        accentColor = Color(0xFFFFB74D),
        onValueChange = { db ->
          onBandUpdate(0, EqFilterType.LOW_SHELF, null, 0.71f, db, true)
        },
      )
      RotaryKnob(
        label = "TREBLE",
        value = trebleDb,
        valueRange = -12f..12f,
        defaultValue = 0f,
        valueText = String.format(Locale.US, "%+.1fdB", trebleDb),
        accentColor = Color(0xFF56E39F),
        onValueChange = { db ->
          onBandUpdate(9, EqFilterType.HIGH_SHELF, null, 0.71f, db, true)
        },
      )
      RotaryKnob(
        label = "XFADE",
        value = crossfadeMs / 1000f,
        valueRange = 0f..10f,
        defaultValue = 0f,
        valueText = String.format(Locale.US, "%.1fs", crossfadeMs / 1000f),
        accentColor = accentColor,
        bidirectional = false,
        onValueChange = { sec -> onCrossfadeChangeMs((sec * 1000f).roundToInt()) },
      )
    }

    // Interactive Logarithmic Frequency Response Graph
    EqCurveGraph(
      bands = bands,
      selectedBandIndex = selectedBandIndex,
      preampDb = preampDb,
      eqBypassed = eqBypassed,
      accentColor = accentColor,
      onSelectBand = onSelectBand,
      onBandDrag = { idx, freq, gain ->
        onBandUpdate(idx, null, freq, null, gain, true)
      },
    )

    // Preset Strip
    EqPresetBar(
      accentColor = accentColor,
      onApplyPreset = { preset ->
        preset.gainsDb.forEachIndexed { idx, gain ->
          if (idx < bands.size) {
            onBandUpdate(idx, EqFilterType.PEAK, EqBandConfig.DEFAULT_FREQS_HZ[idx], 1.41f, gain, true)
          }
        }
      },
    )

    // 10-Band Strip & Fine Editor
    EqBandEditorCard(
      bands = bands,
      selectedBandIndex = selectedBandIndex,
      accentColor = accentColor,
      onSelectBand = onSelectBand,
      onBandUpdate = onBandUpdate,
    )
  }
}
