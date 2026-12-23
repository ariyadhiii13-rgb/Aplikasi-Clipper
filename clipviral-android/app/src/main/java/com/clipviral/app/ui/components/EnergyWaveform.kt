package com.clipviral.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clipviral.app.data.ViralClip
import com.clipviral.app.data.formatTimeMs
import com.clipviral.app.ui.theme.AccentCyan
import com.clipviral.app.ui.theme.AccentPink
import com.clipviral.app.ui.theme.AccentViolet
import com.clipviral.app.ui.theme.SurfaceCard
import com.clipviral.app.ui.theme.SurfaceStroke
import com.clipviral.app.ui.theme.TextMuted
import com.clipviral.app.ui.theme.TextSecondary

/**
 * Draws the full-video combined audio + motion energy curve and highlights
 * every auto-detected viral clip segment directly on the timeline.
 */
@Composable
fun EnergyWaveform(
    energyCurve: List<Float>,
    clips: List<ViralClip>,
    durationMs: Long,
    modifier: Modifier = Modifier
) {
    if (energyCurve.isEmpty() || durationMs <= 0L) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(SurfaceCard, RoundedCornerShape(16.dp))
            .border(1.dp, SurfaceStroke, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Peta Energi Viral",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "${clips.size} segmen terdeteksi",
                color = AccentCyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .padding(top = 10.dp)
        ) {
            val w = size.width
            val h = size.height
            val dur = durationMs.toFloat().coerceAtLeast(1f)

            // Draw highlighted clip zones behind bars
            clips.forEach { clip ->
                val x1 = (clip.startMs / dur) * w
                val x2 = (clip.endMs / dur) * w
                val zoneColor = if (clip.isSelected) {
                    AccentPink.copy(alpha = 0.22f)
                } else {
                    TextMuted.copy(alpha = 0.14f)
                }
                drawRoundRect(
                    color = zoneColor,
                    topLeft = Offset(x1, 0f),
                    size = Size((x2 - x1).coerceAtLeast(4f), h),
                    cornerRadius = CornerRadius(6f, 6f)
                )
                // Top marker line
                drawRect(
                    color = if (clip.isSelected) AccentPink else TextMuted.copy(alpha = 0.5f),
                    topLeft = Offset(x1, 0f),
                    size = Size((x2 - x1).coerceAtLeast(4f), 3f)
                )
            }

            // Draw energy bars
            val count = energyCurve.size
            val slotW = w / count
            val barW = (slotW * 0.62f).coerceAtLeast(2f)
            val activeBrush = Brush.verticalGradient(listOf(AccentPink, AccentViolet))

            energyCurve.forEachIndexed { idx, level ->
                val barStartMs = (idx.toFloat() / count) * dur
                val inSelectedClip = clips.any { it.isSelected && barStartMs >= it.startMs && barStartMs <= it.endMs }
                val barH = (level.coerceIn(0.06f, 1f) * (h - 8f))
                val x = idx * slotW + (slotW - barW) / 2f
                val y = h - barH

                if (inSelectedClip) {
                    drawRoundRect(
                        brush = activeBrush,
                        topLeft = Offset(x, y),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                } else {
                    drawRoundRect(
                        color = Color(0xFF334155),
                        topLeft = Offset(x, y),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("00:00", color = TextSecondary, fontSize = 10.sp)
            Text(formatTimeMs(durationMs / 2), color = TextMuted, fontSize = 10.sp)
            Text(formatTimeMs(durationMs), color = TextSecondary, fontSize = 10.sp)
        }
    }
}
