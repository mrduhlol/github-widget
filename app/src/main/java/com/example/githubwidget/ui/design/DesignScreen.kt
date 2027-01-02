package com.example.githubwidget.ui.design

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.githubwidget.data.RefreshState
import com.example.githubwidget.data.Repository
import com.example.githubwidget.data.Day
import com.example.githubwidget.data.SampleData
import com.example.githubwidget.data.Stats
import java.time.LocalDate
import java.time.ZoneOffset
import com.example.githubwidget.data.GitHubApi
import com.example.githubwidget.data.ReviewInbox
import com.example.githubwidget.data.ReviewInboxState
import com.example.githubwidget.design.AuroraColor
import com.example.githubwidget.design.ReviewColor
import com.example.githubwidget.widget.ReviewCardPainter
import com.example.githubwidget.design.Background
import com.example.githubwidget.design.CellShape
import com.example.githubwidget.design.Corners
import com.example.githubwidget.design.Palette
import com.example.githubwidget.design.NumberFont
import com.example.githubwidget.design.Palettes
import com.example.githubwidget.design.ProfileCount
import com.example.githubwidget.design.ProfileTypeface
import com.example.githubwidget.design.Range
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.design.WidgetLayout
import com.example.githubwidget.design.WidgetStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.githubwidget.ui.components.phoneContentGutter
import com.example.githubwidget.ui.components.AddWidgetHelpSheet
import com.example.githubwidget.ui.components.Field
import com.example.githubwidget.ui.components.Hairline
import com.example.githubwidget.ui.components.PreviewSize
import com.example.githubwidget.ui.components.PrimaryButton
import com.example.githubwidget.ui.components.SectionCard
import com.example.githubwidget.ui.components.SegmentedChoice
import com.example.githubwidget.ui.components.ToggleRow
import com.example.githubwidget.ui.components.WallpaperBackdrop
import com.example.githubwidget.ui.components.WavyLinearProgressIndicator
import com.example.githubwidget.ui.components.WidgetPinning
import com.example.githubwidget.ui.components.WidgetPreview
import com.example.githubwidget.ui.components.selectionBorder
import com.example.githubwidget.ui.theme.AppTheme
import com.example.githubwidget.ui.theme.ExpressiveMotion
import com.example.githubwidget.ui.theme.numberFontFamily
import com.example.githubwidget.widget.WidgetUpdater
import com.example.githubwidget.widget.WidgetKind

private enum class EditorTab(val label: String) {
    LOOK("Look"),
    CONTENT("Content"),
    FINE_TUNE("Fine-tune"),
}

/**
 * The "Widget" tab: a sticky live preview above focused editor tabs.
 * Every change is saved and applied to the home-screen widget immediately.
 */
@Composable
fun DesignScreen(layout: WidgetLayout, initialSize: PreviewSize, onBack: () -> Unit, onOpenStats: () -> Unit) {
    val context = LocalContext.current
    val language by Repository.language.collectAsState()
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val reviewExample = remember(context, language, configuration.locales) { ReviewCardPainter.example(context) }
    val sharedDesign by Repository.design.collectAsState()
    val design = sharedDesign.copy(layout = layout)
    val realData by Repository.data.collectAsState()
    val avatar by Repository.avatar.collectAsState()
    val data = realData ?: SampleData.userData
    val username by Repository.username.collectAsState()
    val activeInbox by ReviewInbox.state.collectAsState()
    val inbox = activeInbox?.takeIf { it.username == username }
        ?: remember(username) { ReviewInbox.cached(context, username) }
    LaunchedEffect(design.layout, username) {
        if (design.layout.isReviewWidget) {
            refreshReviewInbox(context, username)
        }
    }
    val tabs = remember(layout) {
        if (layout == WidgetLayout.STREAK) listOf(EditorTab.LOOK, EditorTab.FINE_TUNE)
        else listOf(EditorTab.LOOK, EditorTab.CONTENT, EditorTab.FINE_TUNE)
    }
    var activeTab by rememberSaveable(layout) { mutableStateOf(EditorTab.LOOK) }
    if (activeTab !in tabs) activeTab = tabs.first()
    var previewSize by rememberSaveable(layout, initialSize) { mutableStateOf(initialSize) }
    val widgetKinds = editorWidgetKinds(layout, previewSize)
    val placedCounts = rememberPlacedWidgetCounts()
    val hasWidget = widgetKinds.any { (placedCounts[it] ?: 0) > 0 }
    var showHelp by remember { mutableStateOf(false) }
    var pickingColor by remember { mutableStateOf(false) }
    val isProfile = layout == WidgetLayout.PROFILE
    val canRefreshGraph = layout in listOf(WidgetLayout.CLASSIC, WidgetLayout.GRAPH, WidgetLayout.NUMBERS) && username.isNotBlank()
    val refreshState by Repository.refreshState.collectAsState()
    var graphRefreshRequested by remember(layout, username) { mutableStateOf(false) }

    fun update(t: (WidgetDesign) -> WidgetDesign) = Repository.updateDesign { t(it.copy(layout = layout)) }
    fun addWidget() {
        if (!WidgetPinning.request(context, layout, previewSize == PreviewSize.PORTRAIT)) showHelp = true
    }

    val gutter = phoneContentGutter(20.dp)
    Column(Modifier.fillMaxSize().background(AppTheme.colors.canvas).statusBarsPadding()) {
        // Pinned top bar + live preview + tab switcher so changes are always visible.
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = gutter, vertical = 4.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 44.dp)) {
                    Text("‹  ${layout.label}", style = MaterialTheme.typography.titleMedium,
                        color = AppTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
                }
                Button(
                    onClick = ::addWidget,
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.heightIn(min = 38.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (hasWidget) "Add another" else "Add widget", style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.height(6.dp))
            AnimatedContent(
                targetState = previewSize,
                modifier = Modifier.fillMaxWidth(),
                transitionSpec = {
                    (fadeIn(ExpressiveMotion.defaultEffects()) + scaleIn(
                        initialScale = 0.94f,
                        animationSpec = ExpressiveMotion.defaultSpatial(),
                    )).togetherWith(
                        fadeOut(ExpressiveMotion.fastEffects()) + scaleOut(
                            targetScale = 0.96f,
                            animationSpec = ExpressiveMotion.defaultSpatial(),
                        ),
                    ).using(SizeTransform(clip = false) { _, _ -> ExpressiveMotion.defaultSpatial() })
                },
                label = "previewSize",
            ) { activeSize ->
                val previewMaxWidth = when (activeSize) {
                    PreviewSize.SMALL -> 200.dp
                    PreviewSize.PORTRAIT -> 136.dp
                    else -> 360.dp
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    WallpaperBackdrop(
                        surface = if (layout == WidgetLayout.CLASSIC) Modifier.cuttingMat() else Modifier,
                        modifier = if (isProfile) Modifier.widthIn(max = previewMaxWidth) else Modifier,
                        contentPadding = if (isProfile) PaddingValues(8.dp)
                            else PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    ) {
                        WidgetPreview(
                            design = design,
                            data = data,
                            avatar = if (realData != null) avatar else null,
                            widthDp = activeSize.widthDp,
                            heightDp = activeSize.heightDp,
                            inbox = if (layout.hasReviewColors && inbox.results == null) reviewExample
                                else inbox.takeIf { layout.isReviewWidget },
                            modifier = if (isProfile) Modifier.fillMaxWidth().aspectRatio(activeSize.widthDp / activeSize.heightDp)
                                else Modifier.fillMaxWidth().height(when (activeSize) {
                                    PreviewSize.PORTRAIT -> 210.dp
                                    PreviewSize.LARGE -> 190.dp
                                    else -> 150.dp
                                }),
                            maxScale = if (isProfile) 1.25f else 1f,
                            onRefresh = if (canRefreshGraph) {
                                {
                                    if (Repository.refreshState.value !is RefreshState.Loading) {
                                        graphRefreshRequested = true
                                        Repository.refreshAsync()
                                    }
                                }
                            } else null,
                        )
                    }
                }
            }
            val isGraphLoading = canRefreshGraph && graphRefreshRequested && refreshState == RefreshState.Loading
            if (isGraphLoading) {
                WavyLinearProgressIndicator(Modifier.padding(top = 6.dp))
            }
            val graphStatus = if (canRefreshGraph && graphRefreshRequested) {
                when (val status = refreshState) {
                    RefreshState.Loading -> "Updating activity…"
                    is RefreshState.Failed -> status.message
                    RefreshState.Idle -> null
                }
            } else null
            if (graphStatus != null) {
                Text(
                    graphStatus,
                    modifier = Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodySmall,
                    color = AppTheme.colors.textSecondary,
                )
            } else if (realData == null && !design.layout.isReviewWidget) {
                Text("Example data · Refresh Stats to load your activity",
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = AppTheme.colors.textSecondary)
            } else if (layout.hasReviewColors && inbox.results == null) {
                Text("Example pull requests",
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = AppTheme.colors.textSecondary)
            }
            Spacer(Modifier.height(10.dp))
            SegmentedChoice(
                options = tabs,
                selected = activeTab,
                label = { it.label },
                onSelect = { activeTab = it },
            )
            Spacer(Modifier.height(8.dp))
        }

        Hairline()

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = gutter, end = gutter, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (activeTab) {
                EditorTab.LOOK -> {
                    item {
                        StylePickerSection(
                            layout = layout,
                            design = design,
                            data = data,
                            avatar = if (realData != null) avatar else null,
                            inbox = if (layout.hasReviewColors && inbox.results == null) reviewExample
                                else inbox.takeIf { layout.isReviewWidget },
                            onSelect = { style -> update { it.withStyle(layout, style) } },
                        )
                    }
                    if (layout.hasReviewColors) {
                        item {
                            SectionCard(title = "Widget color", subtitle = "Shared by Up Next and Review Queue.") {
                                SegmentedChoice(ReviewColor.entries, design.reviewColor, { it.label },
                                    { color -> update { it.copy(reviewColor = color) } })
                            }
                        }
                    } else if (layout == WidgetLayout.STREAK) {
                        item {
                            SectionCard(title = "Aurora color", subtitle = "Used when you contribute today.") {
                                val day = LocalDate.now(ZoneOffset.UTC)
                                val example = remember(day) {
                                    val sample = SampleData.userData
                                    sample.copy(contributions = sample.contributions.copy(days =
                                        (0L..5L).map { Day(day.minusDays(it), if (it < 5) 1 else 0, 1) }))
                                }
                                WidgetPreview(design, example, null, 340f, 170f,
                                    Modifier.fillMaxWidth().height(135.dp), dark = true)
                                Text("Active state · Example", style = MaterialTheme.typography.bodySmall,
                                    color = AppTheme.colors.textSecondary)
                                Spacer(Modifier.height(8.dp))
                                SegmentedChoice(AuroraColor.entries, design.auroraColor, { it.label },
                                    { color -> update { it.copy(auroraColor = color) } })
                            }
                        }
                    } else {
                        item {
                            SectionCard(title = "Colors") {
                                PaletteRow(design, onSelect = { id -> update { it.copy(paletteId = id) } }, onCustom = { pickingColor = true })
                            }
                        }
                        item {
                            SectionCard(title = "Card color") {
                                Field("Background", hint = if (design.background == Background.AUTO) "Light or dark, following your phone's setting" else null) {
                                    SegmentedChoice(Background.entries, design.background, { it.label }, { b -> update { it.copy(background = b) } })
                                }
                            }
                        }
                    }
                }

                EditorTab.CONTENT -> {
                    when {
                        design.layout == WidgetLayout.PROFILE -> item { ProfileCardOptions(design, ::update) }
                        design.layout.isReviewWidget -> item { ReviewInboxSection(inbox) }
                        design.layout.isWeeklyGoal -> item {
                            SectionCard(title = "Weekly goal", subtitle = "Contribution count · Monday to Sunday") {
                                Field("Target", hint = "${design.weeklyGoal} contributions per week") {
                                    Slider(
                                        value = design.weeklyGoal.toFloat().coerceIn(1f, 200f),
                                        modifier = Modifier.semantics { contentDescription = "Weekly contribution target" },
                                        onValueChange = { value -> update { it.copy(weeklyGoal = value.toInt().coerceIn(1, 200)) } },
                                        valueRange = 1f..200f,
                                    )
                                }
                            }
                        }
                        else -> {
                            item { ShowOnWidget(design, ::update) }
                            if (design.layout in listOf(WidgetLayout.CLASSIC, WidgetLayout.GRAPH, WidgetLayout.NUMBERS)) {
                                item {
                                    SectionCard(title = "Time range") {
                                        Field(
                                            "How much to show",
                                            hint = if (design.range == Range.AUTO) "Shows as many weeks as fit. Make the widget wider to see more." else null,
                                        ) {
                                            SegmentedChoice(Range.entries, design.range, { it.label }, { r -> update { it.copy(range = r) } })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                EditorTab.FINE_TUNE -> {
                    item {
                        SectionCard(title = "Preview size") {
                            SegmentedChoice(
                                options = PreviewSize.entries,
                                selected = previewSize,
                                label = { it.label },
                                onSelect = { previewSize = it },
                            )
                        }
                    }
                    if (!layout.hasReviewColors) {
                        item {
                            SectionCard(title = "Surface") {
                                OpacitySlider(design.opacity) { v -> update { it.copy(opacity = v) } }
                                if (layout != WidgetLayout.PROFILE && layout != WidgetLayout.STREAK) {
                                    Spacer(Modifier.height(16.dp))
                                    Field("Corners") {
                                        SegmentedChoice(Corners.entries, design.corners, { it.label }, { c -> update { it.copy(corners = c) } })
                                    }
                                }
                            }
                        }
                    }
                    if (design.layout in listOf(WidgetLayout.CLASSIC, WidgetLayout.GRAPH, WidgetLayout.NUMBERS)) {
                        item {
                            SectionCard(title = "Grid") {
                                Field("Square shape") {
                                    SegmentedChoice(CellShape.entries, design.cellShape, { it.label }, { s -> update { it.copy(cellShape = s) } })
                                }
                                Spacer(Modifier.height(16.dp))
                                Field("Weeks start on") {
                                    SegmentedChoice(
                                        listOf(false, true), design.weekStartsMonday,
                                        { if (it) "Monday" else "Sunday" },
                                        { m -> update { it.copy(weekStartsMonday = m) } },
                                    )
                                }
                            }
                        }
                    }
                    if (!layout.hasReviewColors) {
                        item {
                            SectionCard(title = "Font") {
                                if (design.layout == WidgetLayout.PROFILE) {
                                    Field("Name and username") {
                                        SegmentedChoice(ProfileTypeface.entries, design.profileTypeface, { it.label },
                                            { face -> update { it.copy(profileTypeface = face) } })
                                    }
                                    Spacer(Modifier.height(16.dp))
                                }
                                Field("Typeface", hint = "Used for numbers in widgets, Stats and share images. Dot matrix keeps small labels in a regular font.") {
                                    NumberFontChoice(onSelect = { Repository.setNumberFont(it) })
                                }
                            }
                        }
                    }
                }
            }

            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (realData != null) {
                        TextButton(onClick = onOpenStats, modifier = Modifier.heightIn(min = 48.dp)) { Text("See your full activity") }
                    }
                    if (design != WidgetDesign(layout = layout, contributionLayout = design.contributionLayout)) {
                        TextButton(onClick = { update { WidgetDesign(layout = layout, contributionLayout = it.contributionLayout) } }) {
                            Text("Reset to the original look", color = AppTheme.colors.textSecondary)
                        }
                    }
                }
            }
        }
    }

    if (showHelp) AddWidgetHelpSheet(onDismiss = { showHelp = false })
    if (pickingColor) {
        ColorPickerDialog(
            initial = design.customColor,
            onDismiss = { pickingColor = false },
            onPick = { c ->
                pickingColor = false
                update { it.copy(paletteId = Palettes.CUSTOM_ID, customColor = c) }
            },
        )
    }
}

private fun Modifier.cuttingMat() = drawBehind {
    val surface = Color(0xFF195541)
    val edge = Color(0xFF0E382D)
    val ink = Color(0xFFC0E2CA)
    drawRect(Brush.linearGradient(listOf(surface, edge)))
    val margin = 8.dp.toPx()
    val pitch = 12.dp.toPx()
    val stroke = 0.75.dp.toPx()
    val right = size.width - margin
    val bottom = size.height - margin
    drawRect(
        color = ink.copy(alpha = 0.48f),
        topLeft = Offset(margin, margin),
        size = Size(right - margin, bottom - margin),
        style = Stroke(stroke),
    )

    val columns = ((right - margin) / pitch).toInt()
    val rows = ((bottom - margin) / pitch).toInt()
    for (column in 1..columns) {
        val x = margin + column * pitch
        val major = column % 5 == 0
        drawLine(ink.copy(alpha = if (major) 0.35f else 0.20f), Offset(x, margin), Offset(x, bottom), stroke)
        val tick = if (major) 7.dp.toPx() else 4.dp.toPx()
        drawLine(ink.copy(alpha = 0.58f), Offset(x, margin), Offset(x, margin - tick), stroke)
        drawLine(ink.copy(alpha = 0.58f), Offset(x, bottom), Offset(x, bottom + tick), stroke)
    }
    for (row in 1..rows) {
        val y = margin + row * pitch
        val major = row % 5 == 0
        drawLine(ink.copy(alpha = if (major) 0.35f else 0.20f), Offset(margin, y), Offset(right, y), stroke)
        val tick = if (major) 7.dp.toPx() else 4.dp.toPx()
        drawLine(ink.copy(alpha = 0.58f), Offset(margin, y), Offset(margin - tick, y), stroke)
        drawLine(ink.copy(alpha = 0.58f), Offset(right, y), Offset(right + tick, y), stroke)
    }
    val diagonal = minOf(right - margin, bottom - margin)
    drawLine(ink.copy(alpha = 0.38f), Offset(margin, bottom), Offset(margin + diagonal, bottom - diagonal), stroke)
    drawLine(ink.copy(alpha = 0.38f), Offset(right, margin), Offset(right - diagonal, margin + diagonal), stroke)
}

@Composable
private fun StylePickerSection(
    layout: WidgetLayout,
    design: WidgetDesign,
    data: com.example.githubwidget.data.UserData,
    avatar: android.graphics.Bitmap?,
    inbox: ReviewInboxState?,
    onSelect: (WidgetStyle) -> Unit,
) {
    val activeStyle = design.styleFor(layout)
    SectionCard(
        title = "Style",
        subtitle = "Saved per widget (${layout.label}). Default keeps the original look.",
    ) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 2.dp),
        ) {
            items(WidgetStyle.entries, key = { it.id }) { style ->
                val selected = activeStyle == style
                val previewDesign = remember(design, layout, style) {
                    design.withStyle(layout, style)
                }
                val shape = RoundedCornerShape(16.dp)
                val borderColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary else AppTheme.colors.hairline,
                    label = "styleBorderColor",
                )
                val containerColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                    label = "styleContainerColor",
                )
                Column(
                    modifier = Modifier
                        .width(176.dp)
                        .clip(shape)
                        .background(containerColor)
                        .border(if (selected) 2.dp else 1.dp, borderColor, shape)
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            onClick = { onSelect(style) },
                        )
                        .semantics {
                            contentDescription = "${style.label} style. ${style.subtitle}"
                        }
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(84.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(AppTheme.colors.canvas),
                        contentAlignment = Alignment.Center,
                    ) {
                        WidgetPreview(
                            design = previewDesign,
                            data = data,
                            avatar = avatar,
                            widthDp = 240f,
                            heightDp = 116f,
                            inbox = inbox,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = style.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = AppTheme.colors.textPrimary,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Text(
                        text = style.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = AppTheme.colors.textSecondary,
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

/** Both profile providers belong to the same editor, regardless of preview orientation. */
internal fun editorWidgetKinds(layout: WidgetLayout, previewSize: PreviewSize): Set<WidgetKind> =
    if (layout == WidgetLayout.PROFILE) {
        setOf(WidgetKind.PROFILE, WidgetKind.PORTRAIT_PROFILE)
    } else {
        setOf(WidgetKind.forLayout(layout, previewSize == PreviewSize.PORTRAIT))
    }

// ------------------------------------------------------------------ add widget

@Composable
private fun rememberPlacedWidgetCounts(): Map<WidgetKind, Int> {
    val context = LocalContext.current
    val revision by WidgetPinning.placementChanges.collectAsState()
    val manager = remember(context) { android.appwidget.AppWidgetManager.getInstance(context) }
    fun readCounts() = WidgetKind.entries.associateWith { manager.getAppWidgetIds(it.component(context)).size }
    var counts by remember(context) { mutableStateOf(readCounts()) }
    LaunchedEffect(context, revision) { counts = readCounts() }
    LifecycleResumeEffect(context) {
        counts = readCounts()
        onPauseOrDispose { }
    }
    return counts
}

private fun placedWidgetLabel(count: Int) = when (count) {
    0 -> "No GH Widgets on your home screen"
    1 -> "1 GH Widget on your home screen"
    else -> "$count GH Widgets on your home screen"
}

@Composable
private fun AddWidgetCard(totalPlaced: Int, hasWidget: Boolean, onAdd: () -> Unit, onHelp: () -> Unit) {
    Column {
        PrimaryButton(
            if (hasWidget) "Add another widget" else "Add to home screen",
            onAdd,
            icon = Icons.Rounded.Add,
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                placedWidgetLabel(totalPlaced),
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
                color = AppTheme.colors.textSecondary,
            )
            TextButton(onClick = onHelp) { Text("Manual setup") }
        }
    }
}

// ------------------------------------------------------------------ colors

@Composable
private fun PaletteRow(design: WidgetDesign, onSelect: (String) -> Unit, onCustom: () -> Unit) {
    val context = LocalContext.current
    val dark = AppTheme.colors.isDark
    val options = buildList {
        if (Palettes.supportsWallpaper) add(Palettes.WALLPAPER_ID)
        addAll(Palettes.presets.map { it.id })
        add(Palettes.CUSTOM_ID)
    }
    val selectedName = when (design.paletteId) {
        Palettes.WALLPAPER_ID -> "Matches your wallpaper"
        Palettes.CUSTOM_ID -> "Your own color"
        else -> Palettes.presets.firstOrNull { it.id == design.paletteId }?.name ?: ""
    }
    Text(selectedName, style = MaterialTheme.typography.bodyMedium, color = AppTheme.colors.textSecondary)
    Spacer(Modifier.height(12.dp))
    LazyRow(modifier = Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(end = 4.dp)) {
        items(options) { id ->
            val swatchDesign = design.copy(paletteId = id)
            val colors = remember(id, dark, design.customColor, design.background, design.opacity) {
                Palettes.colors(context, swatchDesign, dark)
            }
            val palette: Palette = Palettes.palette(context, swatchDesign, dark)
            val label = when (id) {
                Palettes.WALLPAPER_ID -> "Wallpaper"
                Palettes.CUSTOM_ID -> "Custom"
                else -> palette.name
            }
            Swatch(
                label = label,
                levels = colors.levels.drop(1).map { Color(it) },
                selected = design.paletteId == id,
                showEdit = id == Palettes.CUSTOM_ID,
                onClick = { if (id == Palettes.CUSTOM_ID) onCustom() else onSelect(id) },
            )
        }
    }
}

@Composable
private fun Swatch(label: String, levels: List<Color>, selected: Boolean, showEdit: Boolean, onClick: () -> Unit) {
    val ring by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = ExpressiveMotion.defaultEffects(),
        label = "ring",
    )
    val corner by animateDpAsState(
        targetValue = if (selected) 20.dp else 14.dp,
        animationSpec = ExpressiveMotion.fastSpatial(),
        label = "swatchCorner",
    )
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.04f else 1f,
        animationSpec = ExpressiveMotion.fastSpatial(),
        label = "swatchScale",
    )
    val swatchShape = RoundedCornerShape(corner)
    Column(
        Modifier
            .widthIn(min = 72.dp, max = 100.dp)
            .clip(MaterialTheme.shapes.medium)
            .semantics { if (showEdit) contentDescription = "Choose a custom color" }
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(56.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .border(selectionBorder(selected), ring, swatchShape)
                .padding(6.dp)
                .clip(RoundedCornerShape((corner - 6.dp).coerceAtLeast(8.dp)))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            // A 2×2 mini graph of the palette's four intensities.
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { Cell(levels[0]); Cell(levels[1]) }
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { Cell(levels[2]); Cell(levels[3]) }
            }
            if (selected || showEdit) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(if (selected) MaterialTheme.colorScheme.primary else AppTheme.colors.card),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (selected) Icons.Rounded.Check else Icons.Rounded.Edit, null,
                        tint = if (selected) MaterialTheme.colorScheme.onPrimary else AppTheme.colors.textSecondary,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) AppTheme.colors.textPrimary else AppTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Cell(c: Color) {
    Box(Modifier.size(15.dp).clip(RoundedCornerShape(4.dp)).background(c))
}

private val featuredWidgets = listOf(WidgetLayout.CLASSIC, WidgetLayout.WEEKLY_GOAL, WidgetLayout.STREAK)
private val featuredLabels = listOf("Graph", "Weekly goal", "Streak")
private val featuredTitles = listOf("Contribution graph", "Weekly goal", "Current streak")

@Composable
internal fun WidgetCatalog(onOpen: (WidgetLayout, PreviewSize) -> Unit, onStats: () -> Unit) {
    var showLibrary by rememberSaveable { mutableStateOf(false) }
    var index by rememberSaveable { mutableStateOf(0) }
    BackHandler(showLibrary) { showLibrary = false }
    if (showLibrary) {
        WidgetLibrary(onOpen, onBack = { showLibrary = false })
        return
    }
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val appColors = AppTheme.colors
    val design by Repository.design.collectAsState()
    val data by Repository.data.collectAsState()
    val username by Repository.username.collectAsState()
    val avatar by Repository.avatar.collectAsState()
    val placedCounts = rememberPlacedWidgetCounts()
    val placed = placedCounts.values.sum()
    val stats = remember(data) { data?.let { Stats.from(it.contributions) } }
    val recentLevels = remember(data) {
        data?.contributions?.days?.takeLast(7)?.map { it.level.coerceIn(0, 4) } ?: listOf(0, 1, 2, 1, 3, 2, 4)
    }
    var showHelp by remember { mutableStateOf(false) }
    val layout = featuredWidgets[index]
    val previewLayout = if (layout == WidgetLayout.CLASSIC) design.contributionLayout else layout
    val previewSize = PreviewSize.WIDE
    val accent = colors.primary
    val gutter = phoneContentGutter(20.dp)
    val libraryStrip = remember {
        listOf(
            WidgetLayout.CLASSIC,
            WidgetLayout.WEEKLY_GOAL,
            WidgetLayout.STREAK,
            WidgetLayout.PROFILE,
            WidgetLayout.REVIEW_QUEUE,
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(appColors.canvas).statusBarsPadding(),
        contentPadding = PaddingValues(start = gutter, end = gutter, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. Compact Header
        item {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    if (username.isNotBlank()) {
                        Text(
                            "@$username",
                            style = MaterialTheme.typography.labelMedium,
                            color = appColors.textSecondary,
                        )
                    }
                    Text(
                        "Your widgets",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = appColors.textPrimary,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                Surface(
                    onClick = {
                        context.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    },
                    shape = CircleShape,
                    color = appColors.card,
                    border = BorderStroke(1.dp, appColors.hairline),
                    modifier = Modifier.size(44.dp).semantics { contentDescription = "View home screen" },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Home,
                            contentDescription = null,
                            tint = appColors.textPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        // 2. "The Stage" Hero Card
        item {
            val stageShape = RoundedCornerShape(32.dp)
            val backdropShape = RoundedCornerShape(20.dp)
            Surface(
                shape = stageShape,
                color = appColors.card,
                border = BorderStroke(1.dp, appColors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Recessed concentric dot-grid backdrop
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(backdropShape)
                            .background(appColors.canvas)
                            .border(1.dp, appColors.hairline.copy(alpha = 0.6f), backdropShape)
                            .drawBehind {
                                val step = 16.dp.toPx()
                                val dotColor = appColors.textPrimary.copy(alpha = 0.06f)
                                val r = 1.dp.toPx()
                                var y = step
                                while (y < size.height) {
                                    var x = step
                                    while (x < size.width) {
                                        drawCircle(dotColor, r, Offset(x, y))
                                        x += step
                                    }
                                    y += step
                                }
                            }
                            .padding(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // Placement status pill
                            val statusText = when {
                                data == null -> "Example data"
                                placed > 0 -> if (placed == 1) "On home screen" else "$placed on home screen"
                                else -> "Not placed yet"
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = appColors.card.copy(alpha = 0.88f),
                                border = BorderStroke(1.dp, appColors.hairline),
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (placed > 0) accent else appColors.textTertiary),
                                    )
                                    Text(
                                        statusText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = appColors.textSecondary,
                                    )
                                }
                            }

                            AnimatedContent(
                                targetState = index,
                                modifier = Modifier.fillMaxWidth(),
                                transitionSpec = {
                                    (fadeIn(ExpressiveMotion.defaultEffects()) + scaleIn(
                                        initialScale = 0.96f,
                                        animationSpec = ExpressiveMotion.defaultSpatial(),
                                    )).togetherWith(
                                        fadeOut(ExpressiveMotion.fastEffects()) + scaleOut(
                                            targetScale = 0.98f,
                                            animationSpec = ExpressiveMotion.defaultSpatial(),
                                        ),
                                    )
                                },
                                label = "heroPreview",
                            ) { targetIndex ->
                                val targetLayout = featuredWidgets[targetIndex]
                                val targetPreviewLayout = if (targetLayout == WidgetLayout.CLASSIC) design.contributionLayout else targetLayout
                                WidgetPreview(
                                    design = design.copy(layout = targetPreviewLayout),
                                    data = data ?: SampleData.userData,
                                    avatar = avatar,
                                    widthDp = previewSize.widthDp,
                                    heightDp = previewSize.heightDp,
                                    modifier = Modifier.fillMaxWidth().height(176.dp),
                                    maxScale = 1.4f,
                                )
                            }
                        }
                    }

                    // Title & subtitle
                    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            featuredTitles[index],
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = appColors.textPrimary,
                        )
                        Text(
                            if (index == 0) "Your year of GitHub activity" else layout.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = appColors.textSecondary,
                        )
                    }

                    // Connected pill segmented control
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(999.dp))
                            .background(appColors.raised)
                            .border(1.dp, appColors.hairline.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                            .padding(4.dp)
                            .selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        featuredLabels.forEachIndexed { position, label ->
                            val isSelected = index == position
                            val bg by animateColorAsState(
                                targetValue = if (isSelected) appColors.card else Color.Transparent,
                                animationSpec = ExpressiveMotion.defaultEffects(),
                                label = "segBg",
                            )
                            Box(
                                Modifier
                                    .weight(1f)
                                    .heightIn(min = 40.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(bg)
                                    .selectable(isSelected, role = Role.RadioButton) { index = position }
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) appColors.textPrimary else appColors.textSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    // Paired equal-width 52dp pill CTAs
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { onOpen(previewLayout, previewSize) },
                            modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Customize", fontWeight = FontWeight.SemiBold)
                        }
                        Surface(
                            onClick = { if (!WidgetPinning.request(context, previewLayout)) showHelp = true },
                            modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                            shape = RoundedCornerShape(999.dp),
                            color = appColors.raised,
                            border = BorderStroke(1.dp, appColors.hairline),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Add to home",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = appColors.textPrimary,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Weekly Pulse Card
        item {
            Surface(
                onClick = onStats,
                shape = RoundedCornerShape(24.dp),
                color = appColors.card,
                border = BorderStroke(1.dp, appColors.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stats?.thisWeek?.toString() ?: "—",
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                            )
                            Text(
                                text = "this week",
                                style = MaterialTheme.typography.labelLarge,
                                color = appColors.textSecondary,
                                modifier = Modifier.padding(bottom = 5.dp),
                            )
                        }
                        Text(
                            text = if (stats != null) "${stats.currentStreak}-day streak · ${stats.today} today"
                                else "Tap to view full activity",
                            style = MaterialTheme.typography.bodySmall,
                            color = appColors.textSecondary,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        recentLevels.forEachIndexed { idx, level ->
                            val isToday = idx == recentLevels.lastIndex
                            Box(
                                Modifier
                                    .size(12.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(appColors.graph[level])
                                    .then(if (isToday) Modifier.border(1.dp, accent, RoundedCornerShape(3.dp)) else Modifier),
                            )
                        }
                    }
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "View activity",
                        tint = appColors.textSecondary,
                    )
                }
            }
        }

        // 4. Widget Library Strip
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "Library",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = appColors.textPrimary,
                    )
                    TextButton(onClick = { showLibrary = true }) {
                        Text("See all ›", color = accent)
                    }
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(libraryStrip, key = { it.name }) { itemLayout ->
                        val tileShape = RoundedCornerShape(20.dp)
                        Surface(
                            onClick = { onOpen(itemLayout, PreviewSize.WIDE) },
                            shape = tileShape,
                            color = appColors.card,
                            border = BorderStroke(1.dp, appColors.hairline),
                            modifier = Modifier.width(156.dp),
                        ) {
                            Column(
                                Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(78.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(appColors.canvas),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    WidgetPreview(
                                        design = design.copy(layout = itemLayout),
                                        data = data ?: SampleData.userData,
                                        avatar = avatar,
                                        widthDp = 240f,
                                        heightDp = 116f,
                                        inbox = if (itemLayout.hasReviewColors) remember(context, Repository.language.collectAsState().value, androidx.compose.ui.platform.LocalConfiguration.current.locales) { ReviewCardPainter.example(context) } else null,
                                        modifier = Modifier.fillMaxSize().padding(4.dp),
                                    )
                                }
                                Text(
                                    itemLayout.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = appColors.textPrimary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (showHelp) AddWidgetHelpSheet(onDismiss = { showHelp = false })
}

@Composable
private fun HeroNavigation(label: String, previous: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(36.dp).border(1.dp, Color.White.copy(alpha = .35f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.rotate(if (previous) 180f else 0f),
                tint = Color.White,
            )
        }
    }
}

@Composable
private fun ShelfAction(title: String, subtitle: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick, modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.heightIn(min = 60.dp).padding(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun WidgetLibrary(onOpen: (WidgetLayout, PreviewSize) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val language by Repository.language.collectAsState()
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val reviewExample = remember(context, language, configuration.locales) { ReviewCardPainter.example(context) }
    val totalPlaced = rememberPlacedWidgetCounts().values.sum()
    val design by Repository.design.collectAsState()
    val realData by Repository.data.collectAsState()
    val avatar by Repository.avatar.collectAsState()
    val username by Repository.username.collectAsState()
    val inbox by ReviewInbox.state.collectAsState()
    val cachedInbox = remember(username) { ReviewInbox.cached(context, username) }
    val sections = remember {
        val widgets = WidgetLayout.entries.map { layout ->
            layout to if (layout == WidgetLayout.REVIEW_QUEUE) PreviewSize.LARGE else PreviewSize.WIDE
        } + (WidgetLayout.PROFILE to PreviewSize.PORTRAIT)
        widgets.groupBy { (layout, _) ->
            when (layout) {
                WidgetLayout.CLASSIC, WidgetLayout.GRAPH, WidgetLayout.NUMBERS, WidgetLayout.STREAK -> "Contributions"
                WidgetLayout.WEEKLY_GOAL, WidgetLayout.WEEKLY_GOAL_METER,
                WidgetLayout.WEEKLY_GOAL_WEEK, WidgetLayout.WEEKLY_GOAL_ASCENT -> "Weekly Goals"
                WidgetLayout.PROFILE -> "GitHub ID"
                WidgetLayout.PR_INBOX, WidgetLayout.REVIEW_NEXT, WidgetLayout.REVIEW_QUEUE -> "Pull Requests"
            }
        }
    }
    val colors = MaterialTheme.colorScheme
    val minTileWidth = 156.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = minTileWidth),
        modifier = Modifier.fillMaxSize().background(colors.background).statusBarsPadding(),
        contentPadding = PaddingValues(start = phoneContentGutter(16.dp), top = 16.dp, end = phoneContentGutter(16.dp), bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Widget library",
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.onBackground,
                    modifier = Modifier.semantics { heading() },
                )
                TextButton(onClick = onBack) { Text("Back to widgets") }
                Text(
                    "Choose a widget to customize.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                Text(
                    placedWidgetLabel(totalPlaced),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        for ((title, widgets) in sections) {
            item(key = title, span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackground,
                    modifier = Modifier.padding(top = 8.dp).semantics { heading() },
                )
            }
            gridItems(widgets, key = { (layout, size) -> "${layout.name}-${size.name}" }) { (layout, size) ->
                val example = if (layout.isWeeklyGoal) SampleData.weeklyGoalThumbnail else null
                val previewDesign = design.copy(
                    layout = layout,
                    weeklyGoal = if (example != null) SampleData.WEEKLY_GOAL_THUMBNAIL_TARGET else design.weeklyGoal,
                )
                val sampleLabel = when {
                    layout.hasReviewColors -> "Example pull requests"
                    example != null -> "Example week"
                    realData == null && !layout.isReviewWidget -> "Example data"
                    else -> null
                }
                WidgetCatalogTile(layout, size, sampleLabel, onClick = { onOpen(layout, size) }) {
                    WidgetPreview(
                        previewDesign, example ?: realData ?: SampleData.userData, avatar, size.widthDp, size.heightDp,
                        modifier = Modifier.fillMaxSize(),
                        inbox = when {
                            layout.hasReviewColors -> reviewExample
                            layout.isReviewWidget -> inbox?.takeIf { it.username == username } ?: cachedInbox
                            else -> null
                        },
                        contentDescription = null,
                        weeklyGoalPreviewDate = example?.contributions?.days?.lastOrNull()?.date,
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetCatalogTile(
    layout: WidgetLayout,
    size: PreviewSize,
    sampleLabel: String?,
    onClick: () -> Unit,
    preview: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val portrait = size == PreviewSize.PORTRAIT
    Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainerLow) {
        Column(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Customize", onClick = onClick),
        ) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(1.5f)
                    .background(colors.surfaceContainerHighest)
                    .padding(8.dp),
            ) {
                preview()
            }
            Column(
                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        if (portrait) "Portrait profile" else layout.label,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    if (portrait) "Your GitHub ID in a vertical layout" else layout.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                if (sampleLabel != null) {
                    Text(sampleLabel, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun NumberFontChoice(onSelect: (NumberFont) -> Unit) {
    val selected by Repository.numberFont.collectAsState()
    val columns = if (LocalDensity.current.fontScale >= 1.3f) 1 else 2
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        NumberFont.entries.chunked(columns).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { font ->
                    FontCard(font, selected = font == selected, onClick = { onSelect(font) }, modifier = Modifier.weight(1f))
                }
                if (pair.size == 1 && columns == 2) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FontCard(font: NumberFont, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val family = remember(font) { numberFontFamily(context, font) }
    val corner by animateDpAsState(
        targetValue = if (selected) 22.dp else 14.dp,
        animationSpec = ExpressiveMotion.fastSpatial(),
        label = "fontCorner",
    )
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.02f else 1f,
        animationSpec = ExpressiveMotion.fastSpatial(),
        label = "fontScale",
    )
    val shape = RoundedCornerShape(corner)
    val border by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = ExpressiveMotion.defaultEffects(),
        label = "font",
    )
    val container by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow,
        animationSpec = ExpressiveMotion.defaultEffects(),
        label = "fontBg",
    )
    Column(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(container)
            .border(selectionBorder(selected), border, shape)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(14.dp),
    ) {
        Text(font.label, style = MaterialTheme.typography.labelMedium, color = AppTheme.colors.textSecondary)
        Spacer(Modifier.height(6.dp))
        Text(
            "1,182",
            fontFamily = family,
            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp),
            fontWeight = FontWeight.Bold,
            color = AppTheme.colors.textPrimary,
        )
    }
}

// ------------------------------------------------------------------ background

@Composable
private fun OpacitySlider(opacity: Int, onChange: (Int) -> Unit) {
    var local by remember(opacity) { mutableStateOf(opacity.toFloat()) }
    val label = when {
        local < 5 -> "Fully see-through"
        local >= 95 -> "Solid"
        else -> "${local.toInt()}%"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Visibility", style = MaterialTheme.typography.titleSmall, color = AppTheme.colors.textPrimary, modifier = Modifier.weight(1f))
        Text(label, style = MaterialTheme.typography.labelMedium, color = AppTheme.colors.textSecondary)
    }
    Text(
        "Lower it to let your wallpaper shine through.",
        style = MaterialTheme.typography.bodySmall,
        color = AppTheme.colors.textSecondary,
    )
    Slider(
        value = local,
        modifier = Modifier.semantics { contentDescription = "Widget background visibility" },
        onValueChange = {
            local = it
            onChange(it.toInt())
        },
        valueRange = 0f..100f,
        colors = SliderDefaults.colors(
            thumbColor = MaterialTheme.colorScheme.primary,
            activeTrackColor = MaterialTheme.colorScheme.primary,
            inactiveTrackColor = AppTheme.colors.raised,
        ),
    )
}

private suspend fun refreshReviewInbox(context: android.content.Context, username: String) {
    ReviewInbox.refresh(context, username)
    withContext(Dispatchers.Default) {
        WidgetUpdater.update(context, WidgetUpdater.reviewInboxIds(context))
    }
}

@Composable
private fun ReviewInboxSection(inbox: ReviewInboxState) {
    val context = LocalContext.current
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var refreshing by remember(inbox.username) { mutableStateOf(false) }
    fun openReviewLink(url: String) {
        runCatching { uriHandler.openUri(url) }.onFailure {
            android.widget.Toast.makeText(context, "Couldn't open GitHub", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    SectionCard(title = "Review requests", subtitle = "Open pull requests in public repositories waiting for your review.") {
        val results = inbox.results
        if (refreshing || (inbox.username.isNotBlank() && results == null && !inbox.failed)) {
            WavyLinearProgressIndicator(Modifier.padding(bottom = 8.dp))
        }
        when {
            inbox.username.isBlank() -> Text("Connect a GitHub profile to check for review requests.")
            inbox.failed && results == null -> Text("Couldn’t check for review requests.")
            inbox.failed -> Text("Couldn’t refresh. Showing the last check.")
            results == null -> Text("Checking GitHub…")
            results.total == 0 -> Text("All caught up.")
            results.requests.isEmpty() -> Text("Open GitHub to see your review requests.")
        }
        results?.requests.orEmpty().forEach { request ->
            TextButton(onClick = { openReviewLink(request.url) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Column(Modifier.fillMaxWidth()) {
                    Text(request.title)
                    Text("${request.repository} #${request.number}", style = MaterialTheme.typography.bodySmall,
                        color = AppTheme.colors.textSecondary)
                }
            }
        }
        if (inbox.username.isNotBlank()) {
            TextButton(onClick = {
                scope.launch {
                    refreshing = true
                    try {
                        refreshReviewInbox(context, inbox.username)
                    } finally {
                        refreshing = false
                    }
                }
            }, enabled = !refreshing) { Text(if (refreshing) "Refreshing…" else "Refresh") }
            if (results != null && results.total > results.requests.size) {
                TextButton(onClick = { openReviewLink(GitHubApi.reviewSearchUrl(inbox.username)) }) {
                    Text("See all on GitHub")
                }
            }
        }
    }
}

@Composable
private fun ProfileCardOptions(design: WidgetDesign, update: ((WidgetDesign) -> WidgetDesign) -> Unit) {
    val realData by Repository.data.collectAsState()
    val data = realData ?: SampleData.userData
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        SectionCard(title = "Identity", subtitle = "Choose what appears. Your settings apply to all profile cards.") {
            ProfileChoices(listOf(
                Triple("Photo", design.profileShowAvatar, { update { it.copy(profileShowAvatar = !it.profileShowAvatar) } }),
                Triple("Name", design.profileShowName, { update { it.copy(profileShowName = !it.profileShowName) } }),
                Triple("Username", design.profileShowHandle, { update { it.copy(profileShowHandle = !it.profileShowHandle) } }),
            ))
        }
        SectionCard(title = "Counts", subtitle = "Public GitHub data. Unavailable counts show a dash.") {
            ProfileChoices(listOfNotNull(
                Triple("Followers", design.profileShowFollowers, { update { it.copy(profileShowFollowers = !it.profileShowFollowers) } })
                    .takeUnless { design.profileStreakReplaces == ProfileCount.FOLLOWERS },
                Triple("Following", design.profileShowFollowing, { update { it.copy(profileShowFollowing = !it.profileShowFollowing) } })
                    .takeUnless { design.profileStreakReplaces == ProfileCount.FOLLOWING },
                Triple("Repositories", design.profileShowRepos, { update { it.copy(profileShowRepos = !it.profileShowRepos) } })
                    .takeUnless { design.profileStreakReplaces == ProfileCount.REPOS },
            ))
            Spacer(Modifier.height(12.dp))
            Field("Streak replaces", hint = "Show consecutive days with contributions in one count slot.") {
                SegmentedChoice(listOf(null) + ProfileCount.entries, design.profileStreakReplaces,
                    { it?.label ?: "Off" }, { count -> update { it.copy(profileStreakReplaces = count) } })
            }
        }
        SectionCard(title = "Connections", subtitle = "Tap a selected icon on your home screen to open it. Extra links appear under the more button.") {
            val all = com.example.githubwidget.widget.FocusWidgetPainter.profileLinks(design.copy(
                profileShowGitHub = true, profileShowWebsite = true, profileShowSocials = true, profileHiddenLinks = emptySet()), data)
            val selected = com.example.githubwidget.widget.FocusWidgetPainter.profileLinks(design, data).map { it.url }.toSet()
            ProfileChoices(all.map { link ->
                Triple(com.example.githubwidget.widget.ProfileIcons.label(link.url), link.url in selected, {
                    val next = if (link.url in selected) selected - link.url else selected + link.url
                    update { it.copy(profileShowGitHub = true, profileShowWebsite = true, profileShowSocials = true,
                        profileHiddenLinks = all.map { it.url }.toSet() - next) }
                })
            })
            Spacer(Modifier.height(10.dp))
            Text(if (realData == null) "Connect your GitHub account to choose your own links." else "Website and social accounts come from your public GitHub profile.",
                style = MaterialTheme.typography.bodySmall, color = AppTheme.colors.textSecondary)
            realData?.let { user ->
                val links = com.example.githubwidget.widget.FocusWidgetPainter.profileLinks(design, user)
                var showDestinations by remember { mutableStateOf(false) }
                if (links.isNotEmpty()) {
                    TextButton(onClick = { showDestinations = !showDestinations }) { Text(if (showDestinations) "Hide link addresses" else "View link addresses") }
                }
                if (showDestinations) {
                    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                    links.forEach { link ->
                        TextButton(onClick = { runCatching { uriHandler.openUri(link.url) } }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(link.label, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileChoices(choices: List<Triple<String, Boolean, () -> Unit>>) {
    val columns = if (LocalDensity.current.fontScale >= 1.3f) 1 else 2
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        choices.chunked(columns).forEach { group ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                group.forEach { (label, selected, onClick) ->
                    FilterChip(selected = selected, onClick = onClick, label = { Text(label) },
                        leadingIcon = if (selected) {{ Icon(Icons.Rounded.Check, null, Modifier.size(16.dp)) }} else null,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp))
                }
                if (group.size < columns) Spacer(Modifier.weight(1f))
            }
        }
    }
}

// ------------------------------------------------------------------ content toggles

@Composable
private fun ShowOnWidget(design: WidgetDesign, update: ((WidgetDesign) -> WidgetDesign) -> Unit) {
    val classic = design.layout == WidgetLayout.CLASSIC
    val numbers = design.layout == WidgetLayout.NUMBERS
    val graphOnly = design.layout == WidgetLayout.GRAPH
    SectionCard(
        title = "Show on widget",
        subtitle = when {
            graphOnly -> "The “Graph only” style shows just the squares. Pick another style for text."
            numbers -> "The “Numbers” style shows your stats next to a small graph."
            else -> null
        },
        contentPadding = 18.dp,
    ) {
        AnimatedVisibility(classic) {
            Column {
                ToggleRow("Your name", design.showName, { v -> update { it.copy(showName = v) } })
                ToggleRow("Profile photo", design.showAvatar, { v -> update { it.copy(showAvatar = v) } })
                Hairline(Modifier.padding(vertical = 4.dp))
            }
        }
        ToggleRow(
            "Total contributions", design.showTotal, { v -> update { it.copy(showTotal = v) } },
            subtitle = "For the last 12 months", enabled = !graphOnly,
        )
        ToggleRow(
            "Streak", design.showStreak, { v -> update { it.copy(showStreak = v) } },
            subtitle = "Days in a row with a contribution", enabled = !graphOnly,
        )
        ToggleRow("Today's count", design.showToday, { v -> update { it.copy(showToday = v) } }, enabled = !graphOnly)
        ToggleRow(
            "Month names", design.showMonths, { v -> update { it.copy(showMonths = v) } },
            subtitle = "Shown above the graph when there's room", enabled = !numbers,
        )
    }
}
