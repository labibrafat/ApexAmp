package com.labib.apexamp.player.eq

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.labib.apexamp.model.EqBandConfig
import com.labib.apexamp.model.EqFilterType
import java.util.Locale
import kotlin.math.roundToInt

data class EqPresetSpec(val name: String, val gainsDb: List<Float>)

val BUILTIN_EQ_PRESETS = listOf(
  EqPresetSpec("Flat", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
  EqPresetSpec("Bass & Clarity", listOf(5.5f, 4.0f, 2.0f, 0f, -1.0f, 0f, 1.5f, 3.0f, 3.5f, 2.5f)),
  EqPresetSpec("V-Shape", listOf(5.0f, 3.5f, 1.0f, -1.5f, -2.5f, -1.5f, 1.0f, 3.5f, 4.5f, 3.5f)),
  EqPresetSpec("Vocal Focus", listOf(-2.0f, -1.0f, 0f, 1.5f, 3.5f, 4.0f, 2.5f, 1.0f, 0f, -1.0f)),
  EqPresetSpec("Warm Studio", listOf(3.0f, 2.5f, 1.5f, 0.5f, 0f, -0.5f, -1.0f, -1.5f, -2.0f, -2.5f)),
)

@Composable
fun EqPresetBar(
  accentColor: Color,
  onApplyPreset: (EqPresetSpec) -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    BUILTIN_EQ_PRESETS.forEach { preset ->
      Surface(
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.06f),
        border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.14f)),
        modifier = Modifier.clickable { onApplyPreset(preset) },
      ) {
        Text(
          text = preset.name,
          style = MaterialTheme.typography.labelMedium,
          color = accentColor,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        )
      }
    }
  }
}

@Composable
fun EqBandEditorCard(
  bands: List<EqBandConfig>,
  selectedBandIndex: Int,
  accentColor: Color,
  onSelectBand: (Int) -> Unit,
  onBandUpdate: (Int, EqFilterType?, Float?, Float?, Float?, Boolean?) -> Unit,
) {
  val selected = bands.getOrNull(selectedBandIndex) ?: return

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    // Horizontal band selector pills showing frequency + gain
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      bands.forEach { band ->
        val isSel = band.index == selectedBandIndex
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = if (isSel) accentColor.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f),
          border = BorderStroke(
            width = if (isSel) 1.dp else 0.5.dp,
            color = if (isSel) accentColor else Color.White.copy(alpha = 0.10f),
          ),
          modifier = Modifier
            .width(66.dp)
            .clickable { onSelectBand(band.index) },
        ) {
          Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = formatShortFreq(band.freqHz),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Text(
              text = String.format(Locale.US, "%+.1f", band.gainDb),
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
              color = if (isSel || band.gainDb != 0f) accentColor else MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    }

    // Fine Controls for Selected Band
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(16.dp),
      color = Color.White.copy(alpha = 0.04f),
      border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.10f)),
    ) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            "Band ${selected.index + 1} • ${selected.freqHz.roundToInt()} Hz • ${String.format(Locale.US, "%+.1f dB", selected.gainDb)}",
            style = MaterialTheme.typography.labelLarge,
          )
          Switch(
            checked = selected.enabled,
            onCheckedChange = { onBandUpdate(selected.index, null, null, null, null, it) },
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          EqFilterType.entries.forEach { ft ->
            FilterChip(
              selected = selected.type == ft,
              onClick = { onBandUpdate(selected.index, ft, null, null, null, null) },
              label = { Text(ft.label) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = accentColor.copy(alpha = 0.2f),
                selectedLabelColor = accentColor,
              ),
            )
          }
        }

        val sliderColors = SliderDefaults.colors(
          thumbColor = accentColor,
          activeTrackColor = accentColor,
        )
        Text("Gain", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
          value = selected.gainDb,
          valueRange = -15f..15f,
          onValueChange = { onBandUpdate(selected.index, null, null, null, it, null) },
          colors = sliderColors,
        )
        Text(
          String.format(Locale.US, "Q Resonance: %.2f", selected.q),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
          value = selected.q,
          valueRange = 0.1f..12.0f,
          onValueChange = { onBandUpdate(selected.index, null, null, it, null, null) },
          colors = sliderColors,
        )
      }
    }
  }
}

private fun formatShortFreq(hz: Float): String {
  val rounded = hz.roundToInt()
  return if (rounded >= 1000) "${rounded / 1000}k" else "${rounded}"
}
