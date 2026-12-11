package com.example.githubwidget.ui.stats

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
    var config by remember { mutableStateOf(ShareConfig()) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var sharing by remember { mutableStateOf(false) }

    LaunchedEffect(config, data, avatar, design, numberFont) {
        val rendered = withContext(Dispatchers.Default) {
            ShareImage.render(context, data, avatar, design, numberFont, config)
        }
        preview = rendered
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
                        scope.launch {
                            ShareImage.share(context, data, avatar, design, numberFont, config)
                            sharing = false
                        }
                    },
                    enabled = !sharing,
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(if (sharing) "Sharing…" else "Share")
                }
            }

            // Live poster preview
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(AppTheme.colors.card),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = preview
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Share poster preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(config.format.width.toFloat() / config.format.height.toFloat()),
                    )
                } else {
                    Spacer(Modifier.height(220.dp))
                }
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
                            onClick = { config = config.copy(template = template) },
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
