package com.example.githubwidget.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.githubwidget.design.Palettes
import com.example.githubwidget.ui.theme.AppTheme

@Composable
internal fun StudioColors(config: ShareConfig, onChange: (ShareConfig) -> Unit) {
    val colors = AppTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Accent color", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
            LazyRow(
                modifier = Modifier.selectableGroup(),
                state = rememberLazyListState(
                    initialFirstVisibleItemIndex = Palettes.presets.indexOfFirst { it.id == config.dotPaletteId }.coerceAtLeast(0),
                ),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item {
                    ColorSwatch(
                        label = "Auto",
                        fill = Brush.sweepGradient(Palettes.presets.map { Color(it.accent) }),
                        selected = config.dotPaletteId == null,
                        onClick = { onChange(config.copy(dotPaletteId = null)) },
                    )
                }
                items(Palettes.presets) { palette ->
                    ColorSwatch(
                        label = palette.name,
                        fill = SolidColor(Color(palette.accent)),
                        selected = config.dotPaletteId == palette.id,
                        onClick = { onChange(config.copy(dotPaletteId = palette.id)) },
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Background", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
            LazyRow(
                modifier = Modifier.selectableGroup(),
                state = rememberLazyListState(
                    initialFirstVisibleItemIndex = (config.bgPreset.ordinal - 1).coerceAtLeast(0),
                ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(ShareBgPreset.entries) { preset ->
                    val top = preset.top?.let { Color(it) } ?: colors.raised
                    val bottom = preset.bottom?.let { Color(it) } ?: colors.hairline
                    ColorSwatch(
                        label = preset.label,
                        fill = Brush.verticalGradient(listOf(top, bottom)),
                        selected = config.bgPreset == preset,
                        background = true,
                        onClick = { onChange(config.copy(bgPreset = preset)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorSwatch(
    label: String,
    fill: Brush,
    selected: Boolean,
    background: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = AppTheme.colors
    val shape = if (background) RoundedCornerShape(10.dp) else CircleShape
    Column(
        modifier = Modifier
            .widthIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            modifier = Modifier
                .size(width = if (background) 64.dp else 38.dp, height = 38.dp)
                .then(if (selected) Modifier.border(2.dp, colors.textPrimary, shape) else Modifier)
                .padding(4.dp)
                .background(fill, shape)
                .border(1.dp, colors.hairline, shape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp).background(colors.textPrimary, CircleShape).padding(2.dp),
                    tint = colors.card,
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) colors.textPrimary else colors.textSecondary,
        )
    }
}
