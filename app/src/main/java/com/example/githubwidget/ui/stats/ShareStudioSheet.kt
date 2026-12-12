package com.example.githubwidget.ui.stats

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.githubwidget.data.UserData
import com.example.githubwidget.design.CellShape
import com.example.githubwidget.design.NumberFont
import com.example.githubwidget.design.Palettes
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.ui.components.SegmentedChoice
import com.example.githubwidget.ui.components.ToggleRow
import com.example.githubwidget.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    var config by remember {
        mutableStateOf(ShareConfig.load(context, numberFont, design.cellShape))
    }
    fun updateConfig(next: ShareConfig) {
        config = next
        next.save(context)
    }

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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BackHandler(onBack = onDismiss)
        Column(
            Modifier
                .fillMaxSize()
                .background(AppTheme.colors.canvas)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top bar with Back arrow + Share button (no accidental swipe-down!)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = AppTheme.colors.textPrimary,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "Share Studio",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = AppTheme.colors.textPrimary,
                    )
                    Text(
                        "Settings are remembered automatically",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppTheme.colors.textSecondary,
                    )
                }
                OutlinedButton(
                    onClick = {
                        if (sharing) return@OutlinedButton
                        sharing = true
                        exportProgress = null
                        scope.launch {
                            val ok = ShareImage.saveToGallery(context, data, avatar, design, numberFont, config) { done, total ->
                                exportProgress = done to total
                            }
                            sharing = false
                            exportProgress = null
                            Toast.makeText(
                                context,
                                if (ok) "Saved ${config.exportType.label} to gallery" else "Couldn't save file",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    enabled = !sharing,
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text("Save")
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

            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Live poster preview — fits 100% inside box with zero clipping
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
                        onSelect = { updateConfig(config.copy(exportType = it)) },
                    )
                }

                if (isAnimated) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Dot animation", style = MaterialTheme.typography.labelLarge, color = AppTheme.colors.textSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(DotAnimation.entries) { anim ->
                                FilterChip(
                                    selected = config.dotAnimation == anim,
                                    onClick = { updateConfig(config.copy(dotAnimation = anim)) },
                                    label = { Text(anim.label) },
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Animation speed", style = MaterialTheme.typography.labelLarge, color = AppTheme.colors.textSecondary)
                        SegmentedChoice(
                            options = TwinkleSpeed.entries,
                            selected = config.twinkleSpeed,
                            label = { it.label },
                            onSelect = { updateConfig(config.copy(twinkleSpeed = it)) },
                        )
                    }
                }

                // Templates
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
                                    updateConfig(
                                        if (template == ShareTemplate.STORY_RIBBON) {
                                            config.copy(template = template, format = ShareFormat.STORY)
                                        } else {
                                            config.copy(template = template)
                                        },
                                    )
                                },
                                label = { Text(template.label) },
                            )
                        }
                    }
                }

                // Background gradient picker
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Background gradient", style = MaterialTheme.typography.labelLarge, color = AppTheme.colors.textSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ShareBgPreset.entries) { preset ->
                            FilterChip(
                                selected = config.bgPreset == preset,
                                onClick = { updateConfig(config.copy(bgPreset = preset)) },
                                leadingIcon = if (preset.top != null) {
                                    { Box(Modifier.size(12.dp).clip(CircleShape).background(Color(preset.top))) }
                                } else null,
                                label = { Text(preset.label) },
                            )
                        }
                    }
                }

                // Dot color picker
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Dot color", style = MaterialTheme.typography.labelLarge, color = AppTheme.colors.textSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = config.dotPaletteId == null,
                                onClick = { updateConfig(config.copy(dotPaletteId = null)) },
                                label = { Text("Auto") },
                            )
                        }
                        items(Palettes.presets) { p ->
                            FilterChip(
                                selected = config.dotPaletteId == p.id,
                                onClick = { updateConfig(config.copy(dotPaletteId = p.id)) },
                                leadingIcon = { Box(Modifier.size(12.dp).clip(CircleShape).background(Color(p.accent))) },
                                label = { Text(p.name) },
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
                        onSelect = { updateConfig(config.copy(format = it)) },
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Headline", style = MaterialTheme.typography.labelLarge, color = AppTheme.colors.textSecondary)
                    SegmentedChoice(
                        options = ShareHeadline.entries,
                        selected = config.headline,
                        label = { it.label },
                        onSelect = { updateConfig(config.copy(headline = it)) },
                    )
                }

                // Font & Box shape
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Font", style = MaterialTheme.typography.labelLarge, color = AppTheme.colors.textSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(NumberFont.entries) { fontOption ->
                            FilterChip(
                                selected = (config.numberFont ?: numberFont) == fontOption,
                                onClick = { updateConfig(config.copy(numberFont = fontOption)) },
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
                        onSelect = { updateConfig(config.copy(cellShape = it)) },
                    )
                }

                // Show / hide elements
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = AppTheme.colors.card,
                    border = BorderStroke(1.dp, AppTheme.colors.hairline),
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        ToggleRow("Profile & avatar", config.showProfile, onCheckedChange = { updateConfig(config.copy(showProfile = it)) })
                        ToggleRow("Archetype badge", config.showArchetype, onCheckedChange = { updateConfig(config.copy(showArchetype = it)) })
                        ToggleRow("Peak-day callout", config.showPeakCallout, onCheckedChange = { updateConfig(config.copy(showPeakCallout = it)) })
                        ToggleRow("3-stat strip", config.showStatsStrip, onCheckedChange = { updateConfig(config.copy(showStatsStrip = it)) })
                        ToggleRow("GH Widgets footer", config.showBranding, onCheckedChange = { updateConfig(config.copy(showBranding = it)) })
                    }
                }

                Spacer(Modifier.height(20.dp))
            }
        }
    }
}
