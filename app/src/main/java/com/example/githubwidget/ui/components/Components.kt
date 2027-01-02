package com.example.githubwidget.ui.components

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.githubwidget.data.Repository
import com.example.githubwidget.data.UserData
import com.example.githubwidget.data.ReviewInboxState
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.ui.theme.AppTheme
import com.example.githubwidget.ui.theme.ExpressiveMotion
import com.example.githubwidget.ui.theme.GhTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import com.example.githubwidget.widget.GraphPainter
import com.example.githubwidget.widget.WidgetRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// ------------------------------------------------------------------ layout

/** Large page title with optional subtitle and trailing action. */
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            // Peggy-style headline: lead word in primary + regular feel, rest bold navy/white.
            val lead = title.substringBefore(' ', missingDelimiterValue = "")
            val rest = title.substringAfter(' ', missingDelimiterValue = "")
            if (rest.isEmpty()) {
                Text(title, style = MaterialTheme.typography.headlineMedium, color = AppTheme.colors.textPrimary)
            } else {
                Text(
                    buildAnnotatedString {
                        withStyle(
                            SpanStyle(
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Normal,
                            ),
                        ) { append("$lead ") }
                        withStyle(
                            SpanStyle(
                                color = AppTheme.colors.textPrimary,
                                fontWeight = FontWeight.Bold,
                            ),
                        ) { append(rest) }
                    },
                    style = MaterialTheme.typography.headlineMedium,
                )
            }
            if (subtitle != null) {
                Spacer(Modifier.height(4.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = AppTheme.colors.textSecondary)
            }
        }
        action?.invoke()
    }
}

/** A rounded surface that groups related controls, with an optional title. */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    contentPadding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        if (title != null) {
            SectionLabel(title, Modifier.padding(start = 4.dp, bottom = 8.dp))
        }
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        ) {
            Column(Modifier.fillMaxWidth().padding(contentPadding)) {
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AppTheme.colors.textSecondary)
                    Spacer(Modifier.height(12.dp))
                }
                content()
            }
        }
    }
}

/** Small uppercase label above a group. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall,
        color = AppTheme.colors.textTertiary,
    )
}

/** A labelled control inside a card: title on top, control below. */
@Composable
fun Field(label: String, modifier: Modifier = Modifier, hint: String? = null, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = AppTheme.colors.textPrimary)
        if (hint != null) {
            Text(hint, style = MaterialTheme.typography.bodySmall, color = AppTheme.colors.textSecondary)
        }
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)))
}

/**
 * Material Design 3 Expressive segmented list group: outer items have large
 * 24dp corners, inner edges have crisp 6dp corners, separated by 2dp canvas gaps.
 */
@Composable
fun SegmentedListGroup(
    itemCount: Int,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    itemContent: @Composable (index: Int) -> Unit,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (index in 0 until itemCount) {
            val top = if (index == 0) 24.dp else 6.dp
            val bottom = if (index == itemCount - 1) 24.dp else 6.dp
            Surface(
                shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
                color = containerColor,
            ) {
                itemContent(index)
            }
        }
    }
}

/**
 * Material Design 3 Expressive organic morphing loading indicator.
 * Renders a smoothly rotating scalloped polygon that breathes gently.
 */
@Composable
fun ExpressiveLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val animate = remember { ValueAnimator.areAnimatorsEnabled() }
    val transition = rememberInfiniteTransition(label = "expressiveLoading")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1800, easing = LinearEasing)),
        label = "angle",
    )
    val morph by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "morph",
    )
    val effectiveAngle = if (animate) angle else 0f
    val effectiveMorph = if (animate) morph else 0.5f

    Canvas(modifier.size(24.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseRadius = size.minDimension * 0.40f
        val amplitude = size.minDimension * (0.06f + 0.05f * effectiveMorph)
        val lobes = 6
        val steps = 72
        val path = Path()
        for (i in 0..steps) {
            val theta = (i.toFloat() / steps) * (2f * PI.toFloat())
            val r = baseRadius + amplitude * cos(lobes * theta)
            val x = cx + r * cos(theta)
            val y = cy + r * sin(theta)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        rotate(effectiveAngle) {
            drawPath(path = path, color = color)
        }
    }
}

/**
 * Material Design 3 Expressive wavy indeterminate linear progress bar.
 */
@Composable
fun WavyLinearProgressIndicator(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
) {
    val animate = remember { ValueAnimator.areAnimatorsEnabled() }
    val transition = rememberInfiniteTransition(label = "wavyProgress")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(durationMillis = 950, easing = LinearEasing)),
        label = "phase",
    )
    val effectivePhase = if (animate) phase else 0f
    Canvas(modifier.fillMaxWidth().height(10.dp)) {
        val midY = size.height / 2f
        val strokeWidth = 3.dp.toPx()
        val amplitude = (size.height - strokeWidth) * 0.36f
        val wavelength = 24.dp.toPx().coerceAtLeast(12f)
        drawLine(
            color = trackColor,
            start = androidx.compose.ui.geometry.Offset(0f, midY),
            end = androidx.compose.ui.geometry.Offset(size.width, midY),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
        val path = Path()
        val stepPx = 3f
        var x = 0f
        var first = true
        while (x <= size.width) {
            val y = midY + amplitude * sin((x / wavelength) * (2f * PI.toFloat()) - effectivePhase)
            if (first) {
                path.moveTo(x, y)
                first = false
            } else {
                path.lineTo(x, y)
            }
            x += stepPx
        }
        drawPath(path = path, color = color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
    }
}

/** Uses the phone width while keeping wider-screen margins intact. */
@Composable
fun phoneContentGutter(wide: Dp): Dp = when (LocalConfiguration.current.screenWidthDp) {
    in 1 until 360 -> 12.dp
    in 360 until 600 -> 16.dp
    else -> wide
}

// ------------------------------------------------------------------ buttons

private val ActionButtonPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)

/** Full-width primary action with MD3E pill-to-squircle press morphing and expressive loading. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed) 14.dp else 28.dp,
        animationSpec = ExpressiveMotion.fastSpatial(),
        label = "primaryCorner",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = ExpressiveMotion.fastSpatial(),
        label = "primaryScale",
    )
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .graphicsLayer(scaleX = scale, scaleY = scale),
        shape = RoundedCornerShape(corner),
        contentPadding = ActionButtonPadding,
        colors = ButtonDefaults.buttonColors(
            disabledContainerColor = if (loading) scheme.primary else scheme.onSurface.copy(alpha = 0.12f),
            disabledContentColor = if (loading) scheme.onPrimary else scheme.onSurface.copy(alpha = 0.38f),
        ),
    ) {
        if (loading) {
            ExpressiveLoadingIndicator(Modifier.size(20.dp), color = scheme.onPrimary)
            Spacer(Modifier.width(10.dp))
        } else if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed) 14.dp else 26.dp,
        animationSpec = ExpressiveMotion.fastSpatial(),
        label = "secondaryCorner",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = ExpressiveMotion.fastSpatial(),
        label = "secondaryScale",
    )
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .heightIn(min = 52.dp)
            .graphicsLayer(scaleX = scale, scaleY = scale),
        shape = RoundedCornerShape(corner),
        contentPadding = ActionButtonPadding,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

// ------------------------------------------------------------------ choices

/**
 * Pill-shaped segmented control for 2–4 short options. The selected option
 * gets a raised "thumb", like iOS/Android settings.
 */
@Composable
fun <T> SegmentedChoice(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val maxColumns = ((maxWidth.value - 4f) / (80f * fontScale + 4f)).toInt().coerceAtLeast(1)
        val rowCount = ((options.size + maxColumns - 1) / maxColumns).coerceAtLeast(1)
        val columns = ((options.size + rowCount - 1) / rowCount).coerceAtLeast(1)
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { option ->
                        val isSelected = option == selected
                        val background by animateColorAsState(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            animationSpec = ExpressiveMotion.defaultEffects(),
                            label = "segmentBackground",
                        )
                        val foreground by animateColorAsState(
                            if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else AppTheme.colors.textSecondary,
                            animationSpec = ExpressiveMotion.defaultEffects(),
                            label = "segmentText",
                        )
                        val corner by animateDpAsState(
                            targetValue = if (isSelected) 22.dp else 12.dp,
                            animationSpec = ExpressiveMotion.fastSpatial(),
                            label = "segmentCorner",
                        )
                        Box(
                            Modifier.weight(1f).heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(corner))
                                .background(background)
                                .selectable(isSelected, role = Role.RadioButton) { onSelect(option) }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label(option),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = foreground,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A row with a title, optional description and a switch. The whole row is tappable. */
@Composable
fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .heightIn(min = 48.dp)
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) AppTheme.colors.textPrimary else AppTheme.colors.textTertiary,
            )
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AppTheme.colors.textSecondary)
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedTrackColor = AppTheme.colors.raised,
                uncheckedBorderColor = AppTheme.colors.hairline,
            ),
        )
    }
}

/** A tappable settings-style row with leading icon and trailing chevron (or [trailing]). */
@Composable
fun NavRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = AppTheme.colors.textSecondary,
    titleColor: Color = AppTheme.colors.textPrimary,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    /** Plain 24dp icon with no container, like the system Settings list. */
    flatIcon: Boolean = false,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            if (flatIcon) {
                Icon(icon, null, Modifier.size(24.dp), tint = iconTint)
            } else {
                Box(
                    Modifier.size(36.dp).clip(MaterialTheme.shapes.small).background(AppTheme.colors.raised),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, null, Modifier.size(20.dp), tint = iconTint)
                }
            }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = titleColor)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AppTheme.colors.textSecondary)
            }
        }
        if (trailing != null) {
            trailing()
        } else {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight, null,
                tint = AppTheme.colors.textTertiary,
            )
        }
    }
}

// ------------------------------------------------------------------ identity

/** Circular avatar; falls back to the first letter of [name]. */
@Composable
fun Avatar(bitmap: Bitmap?, name: String, size: Dp, modifier: Modifier = Modifier) {
    val image: ImageBitmap? = remember(bitmap) { bitmap?.asImageBitmap() }
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
            .border(1.dp, AppTheme.colors.hairline, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        } else {
            Text(
                name.take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

// ------------------------------------------------------------------ widget preview

/** Typical home-screen sizes, in dp, for previews. */
enum class PreviewSize(val label: String, val widthDp: Float, val heightDp: Float) {
    SMALL("Small", 170f, 170f),
    WIDE("Wide", 340f, 170f),
    LARGE("Large", 340f, 260f),
    PORTRAIT("Portrait", 170f, 340f),
}

/**
 * Renders the real widget bitmap (same code as the home screen) at
 * [widthDp]×[heightDp], scaled to fit the available width.
 */
@Composable
fun WidgetPreview(
    design: WidgetDesign,
    data: UserData?,
    avatar: Bitmap?,
    widthDp: Float,
    heightDp: Float,
    modifier: Modifier = Modifier,
    dark: Boolean = AppTheme.colors.isDark,
    inbox: ReviewInboxState? = null,
    contentDescription: String? = "Widget preview",
    weeklyGoalPreviewDate: java.time.LocalDate? = null,
    maxScale: Float = 1f,
    onRefresh: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val language by Repository.language.collectAsState()
    val font by Repository.numberFont.collectAsState()
    var replayStarted by remember { mutableStateOf<Long?>(null) }
    val bitmap by produceState<ImageBitmap?>(
        null, design, data, avatar, widthDp, heightDp, dark, font, inbox, weeklyGoalPreviewDate, replayStarted, language, configuration.locales,
    ) {
        suspend fun render(elapsed: Long?) = withContext(Dispatchers.Default) {
            WidgetRenderer.render(
                context, design, data, avatar, widthDp, heightDp, dark, font = font, inbox = inbox,
                weeklyGoalPreviewDate = weeklyGoalPreviewDate, replayElapsedMs = elapsed,
            ).asImageBitmap()
        }

        replayStarted?.let { started ->
            var elapsed = SystemClock.uptimeMillis() - started
            while (elapsed < GraphPainter.REPLAY_DURATION_MS) {
                value = render(elapsed)
                delay(32)
                elapsed = SystemClock.uptimeMillis() - started
            }
        }
        value = render(null)
    }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        var scale = minOf(maxScale, maxWidth.value / widthDp)
        if (constraints.hasBoundedHeight) scale = minOf(scale, maxHeight.value / heightDp)
        val w = (widthDp * scale).dp
        val h = (heightDp * scale).dp
        val shown = bitmap
        if (shown != null) {
            val refreshAction = if (onRefresh == null) Modifier else Modifier.clickable(
                onClickLabel = "Refresh contributions",
                role = Role.Button,
            ) {
                if (ValueAnimator.areAnimatorsEnabled()) replayStarted = SystemClock.uptimeMillis()
                onRefresh()
            }
            Image(shown, contentDescription = contentDescription, modifier = Modifier.size(w, h).then(refreshAction))
        } else {
            Box(Modifier.size(w, h), contentAlignment = Alignment.Center) {
                ExpressiveLoadingIndicator(Modifier.size(28.dp))
            }
        }
    }
}

/**
 * A soft gradient "wallpaper" behind widget previews, so see-through
 * backgrounds look like they will on a real home screen.
 */
@Composable
fun WallpaperBackdrop(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 22.dp),
    surface: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // Rich ambient wash with a subtle primary glow so widget previews feel sculpted and alive.
    val scheme = MaterialTheme.colorScheme
    val baseBrush = androidx.compose.ui.graphics.Brush.linearGradient(
        listOf(scheme.surfaceContainerLow, scheme.surfaceContainerHighest),
    )
    val glowBrush = androidx.compose.ui.graphics.Brush.radialGradient(
        colors = listOf(scheme.primary.copy(alpha = if (AppTheme.colors.isDark) 0.16f else 0.10f), Color.Transparent),
        radius = 620f,
    )
    Box(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(baseBrush)
            .background(glowBrush)
            .then(surface)
            .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.65f), MaterialTheme.shapes.extraLarge)
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** Animated border width for selectable cards. */
@Composable
fun selectionBorder(selected: Boolean): Dp {
    val w by animateDpAsState(
        if (selected) 2.dp else 1.dp,
        animationSpec = ExpressiveMotion.fastSpatial(),
        label = "border",
    )
    return w
}

// ------------------------------------------------------------------ previews

@Preview(name = "Components · Light", showBackground = true)
@Preview(name = "Components · Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ComponentsPreview() {
    GhTheme {
        Column(
            Modifier.background(AppTheme.colors.canvas).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ScreenHeader("Title", subtitle = "Subtitle explains this screen")
            SectionCard(title = "Group") {
                NavRow(title = "Row", subtitle = "Description", icon = AppIcons.Graph, onClick = {})
            }
            PrimaryButton("Primary action", onClick = {})
            SecondaryButton("Secondary", onClick = {})
            SegmentedChoice(listOf("One", "Two", "Three"), "Two", { it }, {})
            ToggleRow("Toggle", checked = true, onCheckedChange = {})
            Avatar(null, "mrduhlol", 52.dp)
        }
    }
}
