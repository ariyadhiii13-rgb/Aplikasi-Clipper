package com.clipviral.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clipviral.app.data.ClipExportStatus
import com.clipviral.app.data.ExportAspectRatio
import com.clipviral.app.data.ViralClip
import com.clipviral.app.data.formatTimeMs
import com.clipviral.app.ui.theme.AccentCyan
import com.clipviral.app.ui.theme.AccentPink
import com.clipviral.app.ui.theme.AccentViolet
import com.clipviral.app.ui.theme.ScoreAmber
import com.clipviral.app.ui.theme.ScoreEmerald
import com.clipviral.app.ui.theme.ScoreRose
import com.clipviral.app.ui.theme.SurfaceCard
import com.clipviral.app.ui.theme.SurfaceCardElevated
import com.clipviral.app.ui.theme.SurfaceStroke
import com.clipviral.app.ui.theme.TextMuted
import com.clipviral.app.ui.theme.TextPrimary
import com.clipviral.app.ui.theme.TextSecondary

@Composable
fun ViralScoreRing(score: Int, modifier: Modifier = Modifier) {
    val ringColor = when {
        score >= 85 -> ScoreEmerald
        score >= 70 -> ScoreAmber
        else -> ScoreRose
    }

    Box(modifier = modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawArc(
                color = ringColor.copy(alpha = 0.2f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = (score.coerceIn(0, 100) / 100f) * 360f,
                useCenter = false,
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$score",
                color = ringColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 14.sp
            )
            Text(
                text = "SKOR",
                color = TextMuted,
                fontSize = 7.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 8.sp
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClipCard(
    clip: ViralClip,
    aspectRatio: ExportAspectRatio,
    isBusyExporting: Boolean,
    onToggleSelect: () -> Unit,
    onPreview: () -> Unit,
    onCopyCaption: () -> Unit,
    onExportSingle: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor by animateColorAsState(
        targetValue = when {
            clip.exportStatus == ClipExportStatus.DONE -> ScoreEmerald.copy(alpha = 0.7f)
            clip.isSelected -> AccentViolet.copy(alpha = 0.85f)
            else -> SurfaceStroke
        },
        label = "cardBorder"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(SurfaceCard, RoundedCornerShape(18.dp))
            .border(1.2.dp, borderColor, RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        // Top row: checkbox + rank + title + viral score ring
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (clip.isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = "Pilih klip",
                tint = if (clip.isSelected) AccentPink else TextMuted,
                modifier = Modifier
                    .size(26.dp)
                    .clickable { onToggleSelect() }
            )

            Spacer(modifier = Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .background(
                                Brush.horizontalGradient(listOf(AccentViolet, AccentPink)),
                                RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "#${clip.rank}",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${formatTimeMs(clip.startMs)} - ${formatTimeMs(clip.endMs)}",
                        color = AccentCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = clip.title,
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))
            ViralScoreRing(score = clip.viralScore)
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Middle row: thumbnail + reason & micro metrics
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(116.dp)
                    .height(72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceCardElevated)
                    .clickable { onPreview() },
                contentAlignment = Alignment.Center
            ) {
                if (clip.thumbnail != null && !clip.thumbnail.isRecycled) {
                    Image(
                        bitmap = clip.thumbnail.asImageBitmap(),
                        contentDescription = clip.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f))
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(Color.Black.copy(alpha = 0.62f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Preview",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                // Duration & aspect badge
                Text(
                    text = "${clip.durationSec}s • ${aspectRatio.shortLabel}",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = clip.reason,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MetricPill("Audio", clip.audioPeakScore, AccentPink)
                    MetricPill("Visual", clip.motionScore, AccentCyan)
                    MetricPill("Hook", clip.hookScore, ScoreAmber)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Auto-generated caption & hashtags box
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceCardElevated, RoundedCornerShape(10.dp))
                .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = clip.caption,
                    color = TextPrimary,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    clip.hashtags.take(5).forEach { tag ->
                        Text(
                            text = tag,
                            color = AccentViolet,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
            IconButton(
                onClick = onCopyCaption,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "Salin caption & hashtag",
                    tint = TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Bottom actions row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onPreview,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Preview", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }

            when (clip.exportStatus) {
                ClipExportStatus.EXPORTING -> {
                    Button(
                        onClick = {},
                        enabled = false,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1.25f)
                            .height(38.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = AccentPink
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Menyimpan...", fontSize = 12.sp)
                    }
                }
                ClipExportStatus.DONE -> {
                    Button(
                        onClick = onShare,
                        colors = ButtonDefaults.buttonColors(containerColor = ScoreEmerald),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1.25f)
                            .height(38.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Tersimpan • Share", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                ClipExportStatus.FAILED -> {
                    Button(
                        onClick = onExportSingle,
                        enabled = !isBusyExporting,
                        colors = ButtonDefaults.buttonColors(containerColor = ScoreRose),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1.25f)
                            .height(38.dp)
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Coba Lagi", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                ClipExportStatus.IDLE -> {
                    Button(
                        onClick = onExportSingle,
                        enabled = !isBusyExporting,
                        colors = ButtonDefaults.buttonColors(containerColor = AccentViolet),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1.25f)
                            .height(38.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Simpan Klip", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricPill(label: String, value: Int, color: Color) {
    Row(
        modifier = Modifier
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$label ",
            color = TextSecondary,
            fontSize = 9.5.sp
        )
        Text(
            text = "$value%",
            color = color,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
