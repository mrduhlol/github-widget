package com.example.githubwidget.ui.design

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.githubwidget.ui.theme.AppTheme
import com.example.githubwidget.ui.theme.ExpressiveMotion
import kotlin.math.roundToInt

private val quickColors = listOf(
    0xFF39D353, 0xFF2DA44E, 0xFF14B8A6, 0xFF06B6D4, 0xFF3B82F6, 0xFF6366F1,
    0xFF8B5CF6, 0xFFD946EF, 0xFFEC4899, 0xFFF43F5E, 0xFFEF4444, 0xFFF97316,
    0xFFF59E0B, 0xFFEAB308, 0xFF84CC16, 0xFFA3A3A3,
).map { it.toInt() }

private fun hsvColor(hue: Float, saturation: Float, brightness: Float) =
    Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, brightness)))

private fun colorHex(color: Int) = "#%06X".format(color and 0xFFFFFF)

/** Full-range HSV controls with Material slider keyboard and accessibility support. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPickerDialog(initial: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val hsv = remember(initial) { FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) } }
    var hue by remember(initial) { mutableFloatStateOf(hsv[0]) }
    var sat by remember(initial) { mutableFloatStateOf(hsv[1]) }
    var value by remember(initial) { mutableFloatStateOf(hsv[2]) }
    val color = hsvColor(hue, sat, value)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text("Pick a color", style = MaterialTheme.typography.headlineSmall, color = AppTheme.colors.textPrimary) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Box(
                            Modifier.fillMaxWidth().height(56.dp).clip(MaterialTheme.shapes.medium)
                                .background(color).border(1.dp, AppTheme.colors.textSecondary, MaterialTheme.shapes.medium),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Selected color: ${colorHex(color.toArgb())}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppTheme.colors.textPrimary,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    quickColors.forEach { c ->
                        val selected = color.toArgb() == c
                        val corner by animateDpAsState(
                            targetValue = if (selected) 14.dp else 24.dp,
                            animationSpec = ExpressiveMotion.fastSpatial(),
                            label = "presetCorner",
                        )
                        val scale by animateFloatAsState(
                            targetValue = if (selected) 1.06f else 1f,
                            animationSpec = ExpressiveMotion.fastSpatial(),
                            label = "presetScale",
                        )
                        val shape = RoundedCornerShape(corner)
                        Box(
                            Modifier.size(48.dp)
                                .graphicsLayer { scaleX = scale; scaleY = scale }
                                .clip(shape)
                                .background(Color(c))
                                .border(
                                    width = if (selected) 2.5.dp else 1.5.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else AppTheme.colors.textSecondary,
                                    shape = shape,
                                )
                                .semantics { contentDescription = "Preset ${colorHex(c)}" }
                                .selectable(selected = selected, role = Role.RadioButton, onClick = {
                                    val h = FloatArray(3)
                                    android.graphics.Color.colorToHSV(c, h)
                                    hue = h[0]; sat = h[1]; value = h[2]
                                }),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(
                                    Icons.Default.Check, contentDescription = null,
                                    tint = if (Color(c).luminance() > 0.179f) Color.Black else Color.White,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                ColorSlider(
                    label = "Hue", valueLabel = "${hue.roundToInt()} degrees", fraction = hue / 360f,
                    colors = (0..6).map { hsvColor(it * 60f, 1f, 1f) },
                    thumb = hsvColor(hue, 1f, 1f),
                ) { hue = it * 360f }
                Spacer(Modifier.height(16.dp))
                ColorSlider(
                    label = "Saturation", valueLabel = "${(sat * 100).roundToInt()} percent", fraction = sat,
                    colors = listOf(hsvColor(hue, 0f, value), hsvColor(hue, 1f, value)),
                    thumb = color,
                ) { sat = it }
                Spacer(Modifier.height(16.dp))
                ColorSlider(
                    label = "Brightness", valueLabel = "${(value * 100).roundToInt()} percent", fraction = value,
                    colors = listOf(hsvColor(hue, sat, 0f), hsvColor(hue, sat, 1f)),
                    thumb = color,
                ) { value = it }
            }
        },
        confirmButton = {
            Button(onClick = { onPick(color.toArgb()) }, shape = CircleShape) {
                Text("Use color")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = AppTheme.colors.textSecondary) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColorSlider(
    label: String,
    valueLabel: String,
    fraction: Float,
    colors: List<Color>,
    thumb: Color,
    onChange: (Float) -> Unit,
) {
    Text("$label: $valueLabel", style = MaterialTheme.typography.bodyMedium, color = AppTheme.colors.textPrimary)
    Slider(
        value = fraction,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().semantics {
            contentDescription = label
            stateDescription = valueLabel
        },
        colors = SliderDefaults.colors(thumbColor = thumb),
        track = {
            Box(
                Modifier.fillMaxWidth().height(14.dp).clip(CircleShape)
                    .background(Brush.horizontalGradient(colors))
                    .border(1.dp, AppTheme.colors.textSecondary, CircleShape),
            )
        },
    )
}
