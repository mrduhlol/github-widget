package com.example.githubwidget.ui.stats

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.githubwidget.data.UserData
import com.example.githubwidget.design.CellShape
import com.example.githubwidget.design.NumberFont
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.ui.components.SegmentedChoice
import com.example.githubwidget.ui.components.ToggleRow
import com.example.githubwidget.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShareStudioSheet(
    data: UserData,
    avatar: Bitmap?,
    design: WidgetDesign,
    numberFont: NumberFont,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var config by remember { mutableStateOf(ShareConfig(numberFont = numberFont, cellShape = design.cellShape)) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var sharing by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var animProgress by remember { mutableStateOf(1f) }
    val isAnimated = config.exportType != ExportType.PNG

    LaunchedEffect(config, data, avatar, design, numberFont) {
        if (!isAnimated) {
            animProgress = 1f
            preview = withContext(Dispatchers.Default) {
                ShareImage.render(context, data, avatar, design, numberFont, config, 1f)
            }
        }
    }

    LaunchedEffect(isAnimated, config.template, config.format) {
        if (!isAnimated) return@LaunchedEffect
        val loopNs = 3_600_000_000L
        var startNs = 0L
        while (true) {
            withFrameNanos { now ->
                if (startNs == 0L) startNs = now
                animProgress = ((now - startNs) % loopNs).toFloat() / loopNs.toFloat()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AppTheme.colors.canvas,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        "Share Studio",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = AppTheme.colors.textPrimary,
                    )
                    Text(
                        "Customize your year-in-review poster",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppTheme.colors.textSecondary,
                    )
                }
                Button(
                    onClick = {
                        if (sharing) return@Button
                        sharing = true
                        exportProgress = null
                        scope.launch {
                            ShareImage.share(context, data, avatar, design, numberFont, config) { done, total ->
                                exportProgress = done to total
                            }
                            sharing = false
                            exportProgress = null
                        }
                    },
                    enabled = !sharing,
                    shape = RoundedCornerShape(999.dp),
                ) {
                    val prog = exportProgress
                    Text(
                        when {
                            !sharing -> "Share ${config.exportType.label}"
                            prog != null -> "${prog.first}/${prog.second}"
                            else -> "Rendering…"
                        },
                    )
                }
            }

            // Live poster preview — fits 100% inside box with zero top/bottom clipping
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(AppTheme.colors.card)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val ratio = config.format.width.toFloat() / config.format.height.toFloat()
                    val previewMod = if (ratio >= 1f) {
                        Modifier.fillMaxWidth().aspectRatio(ratio)
                    } else {
                        Modifier.height(304.dp).aspectRatio(ratio)
                    }
                    if (isAnimated) {
                        Canvas(previewMod.clip(RoundedCornerShape(12.dp))) {
                            drawIntoCanvas { canvas ->
                                ShareImage.drawFrame(
                                    canvas.nativeCanvas, context, data, avatar, design, numberFont, config, animProgress,
                                    targetWidth = size.width, targetHeight = size.height,
                                )
                            }
                        }
                    } else {
                        val bmp = preview
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Share poster preview",
                                contentScale = ContentScale.Fit,
                                modifier = previewMod.clip(RoundedCornerShape(12.dp)),
                            )
                        } else {
                            Spacer(Modifier.height(220.dp))
                        }
                    }
                }
                if (isAnimated) {
                    LinearProgressIndicator(
                        progress = { animProgress },
                        modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(999.dp)),
                    )
                }
            }

            // Export Type (PNG / GIF / MP4)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Export as", style = MaterialTheme.typography.labelLarge, color = AppTheme.colors.textSecondary)
                SegmentedChoice(
                    options = ExportType.entries,
                    selected = config.exportType,
                    label = { it.label },
                    onSelect = { config = config.copy(exportType = it) },
                )
            }

            // Twinkle speed (for GIF & MP4)
            if (isAnimated) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Dot twinkle speed", style = MaterialTheme.typography.labelLarge, color = AppTheme.colors.textSecondary)
                    SegmentedChoice(
                        options = TwinkleSpeed.entries,
                        selected = config.twinkleSpeed,
                        label = { it.label },
                        onSelect = { config = config.copy(twinkleSpeed = it) },
                    )
                }
            }

            // Font & Box shape pickers
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Font", style = MaterialTheme.typography.labelLarge, color = AppTheme.colors.textSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(NumberFont.entries) { fontOption ->
                        FilterChip(
                            selected = (config.numberFont ?: numberFont) == fontOption,
                            onClick = { config = config.copy(numberFont = fontOption) },
                            label = { Text(fontOption.label) },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Box shape", style = MaterialTheme.typography.labelLarge, color = AppTheme.colors.textSecondary)
                SegmentedChoice(
                    options = CellShape.entries,
                    selected = config.cellShape ?: design.cellShape,
                    label = { it.label },
                    onSelect = { config = config.copy(cellShape = it) },
                )
            }

            // 6 Templates
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Template", style = MaterialTheme.typography.labelLarge, color = AppTheme.colors.textSecondary)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                ) {
                    items(ShareTemplate.entries) { template ->
                        FilterChip(
                            selected = config.template == template,
                            onClick = {
                                config = if (template == ShareTemplate.STORY_RIBBON) {
                                    config.copy(template = template, format = ShareFormat.STORY)
                                } else {
                                    config.copy(template = template)
                                }
                            },
                            label = { Text(template.label) },
                        )
                    }
                }
            }

            // Format & Headline
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Format", style = MaterialTheme.typography.labelLarge, color = AppTheme.colors.textSecondary)
                SegmentedChoice(
                    options = ShareFormat.entries,
                    selected = config.format,
                    label = { it.label },
                    onSelect = { config = config.copy(format = it) },
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Headline", style = MaterialTheme.typography.labelLarge, color = AppTheme.colors.textSecondary)
                SegmentedChoice(
                    options = ShareHeadline.entries,
                    selected = config.headline,
                    label = { it.label },
                    onSelect = { config = config.copy(headline = it) },
                )
            }

            // Show / hide elements
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = AppTheme.colors.card,
                border = BorderStroke(1.dp, AppTheme.colors.hairline),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    ToggleRow("Profile & avatar", config.showProfile, onCheckedChange = { config = config.copy(showProfile = it) })
                    ToggleRow("Archetype badge", config.showArchetype, onCheckedChange = { config = config.copy(showArchetype = it) })
                    ToggleRow("Peak-day callout", config.showPeakCallout, onCheckedChange = { config = config.copy(showPeakCallout = it) })
                    ToggleRow("3-stat strip", config.showStatsStrip, onCheckedChange = { config = config.copy(showStatsStrip = it) })
                    ToggleRow("GH Widgets footer", config.showBranding, onCheckedChange = { config = config.copy(showBranding = it) })
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
