package com.naomi.hoshimusic.ui.player

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal enum class PlayerSheet { Queue, Speed, Info }

private val SPEED_PRESETS = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpeedSheet(speed: Float, onSet: (Float) -> Unit) {
    val speedLabel = remember(speed) { "${"%.2f".format(speed)}×" }
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Text("Kecepatan Pemutaran", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, color = Color.White)
        Spacer(Modifier.height(20.dp))
        Text(speedLabel, style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(16.dp))
        Slider(value = speed, onValueChange = onSet, valueRange = 0.5f..2f, steps = 5, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SPEED_PRESETS.forEach { preset ->
                val presetLabel = remember(preset) { "${preset}×" }
                TextButton(
                    onClick = { onSet(preset) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(presetLabel, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
