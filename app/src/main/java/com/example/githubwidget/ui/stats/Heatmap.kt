package com.example.githubwidget.ui.stats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.example.githubwidget.data.Day
import com.example.githubwidget.ui.theme.AppTheme
import com.example.githubwidget.ui.theme.ExpressiveMotion
import com.example.githubwidget.widget.GraphPainter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JTextStyle
import java.util.Locale

private const val WEEKS = 53
private val CELL = 13.dp
private val GAP = 3.dp

/**
 * A full year of squares, newest week on the right. Scrolls sideways (it starts
 * scrolled to today) and tapping a square tells you about that day.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun YearHeatmap(
    days: List<Day>,
    levels: List<Color>,
    radiusFraction: Float,
    weekStartsMonday: Boolean,
    modifier: Modifier = Modifier,
) {
    val today = remember(days) { days.maxOfOrNull { it.date } ?: LocalDate.now() }
    val firstWeek = remember(today, weekStartsMonday) {
        GraphPainter.weekStart(today, weekStartsMonday).minusWeeks((WEEKS - 1).toLong())
    }
    val byDate = remember(days) { days.associateBy { it.date } }
    var selected by rememberSaveable(firstWeek, today) { mutableStateOf<LocalDate?>(null) }

    var choosingDate by rememberSaveable { mutableStateOf(false) }

    val tertiary = AppTheme.colors.textTertiary
    val ring = AppTheme.colors.textPrimary
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val locale = Locale.getDefault()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = tertiary)
    val cellSize = maxOf(CELL, with(density) { measurer.measure("Mg", labelStyle).size.height.toDp() })
    val monthRow = with(density) { measurer.measure("Mg", labelStyle).size.height.toDp() } + 6.dp

    // Month names above the first column of each month, never crowding each other.
    val monthLayouts = remember(firstWeek, labelStyle, density, locale) {
        val marks = mutableListOf<Pair<Int, String>>()
        var prev = -1
        for (col in 0 until WEEKS) {
            val month = firstWeek.plusWeeks(col.toLong()).plusDays(6).month
            if (month.value != prev) {
                marks += col to month.getDisplayName(JTextStyle.SHORT, Locale.getDefault()).trimEnd('.')
                prev = month.value
            }
        }
        if (marks.size > 1 && marks[1].first - marks[0].first < 3) marks.removeAt(0)
        marks.map { (col, label) -> col to measurer.measure(label, labelStyle) }
    }
    val dayLayouts = remember(weekStartsMonday, labelStyle, density, locale) {
        val rows = if (weekStartsMonday) listOf(0, 2, 4) else listOf(1, 3, 5)
        rows.map { row ->
            val dow = GraphPainter.weekStart(today, weekStartsMonday).plusDays(row.toLong()).dayOfWeek
            row to measurer.measure(dow.getDisplayName(JTextStyle.SHORT, Locale.getDefault()).trimEnd('.'), labelStyle)
        }
    }

    val scroll = rememberScrollState()
    val dayColumn = with(density) { dayLayouts.maxOf { it.second.size.width }.toDp() } + 8.dp
    val gridHeight = monthRow + cellSize * 7 + GAP * 6
    val gridWidth = cellSize * WEEKS + GAP * (WEEKS - 1)
    val scope = rememberCoroutineScope()
    fun scrollOffset(date: LocalDate): Int = with(density) {
        val column = ChronoUnit.WEEKS.between(firstWeek, date).toInt()
        val viewport = gridWidth.roundToPx() - scroll.maxValue
        (column * (cellSize + GAP).toPx() + cellSize.toPx() / 2 - viewport / 2).toInt()
            .coerceIn(0, scroll.maxValue)
    }
    LaunchedEffect(firstWeek, gridWidth) {
        val max = snapshotFlow { scroll.maxValue }.first { it != Int.MAX_VALUE }
        scroll.scrollTo(selected?.let { scrollOffset(it) } ?: max)
    }

    val availableDates = remember(byDate, firstWeek, today) {
        byDate.keys.filter { it in firstWeek..today }.sorted()
    }
    fun selectAdjacent(forward: Boolean): Boolean {
        val anchor = selected ?: today
        val date = if (forward) availableDates.firstOrNull { it > anchor }
            else availableDates.lastOrNull { it < anchor }
        if (date == null) return false
        selected = date
        scope.launch { scroll.animateScrollTo(scrollOffset(date)) }
        return true
    }

    if (choosingDate && days.isNotEmpty()) {
        HeatmapDatePicker(selected ?: today, firstWeek, today, byDate,
            onDismiss = { choosingDate = false },
            onSelect = { date ->
                selected = date
                choosingDate = false
                scope.launch { scroll.animateScrollTo(scrollOffset(date)) }
            },
        )
    }

    Column(modifier.fillMaxWidth()) {
        SelectedDayLine(selected, byDate)
        Spacer(Modifier.height(14.dp))
        Row {
            Canvas(Modifier.width(dayColumn).height(gridHeight)) {
                val cell = cellSize.toPx()
                val step = cell + GAP.toPx()
                val top = monthRow.toPx()
                dayLayouts.forEach { (row, layout) ->
                    val y = top + row * step + (cell - layout.size.height) / 2f
                    drawText(layout, topLeft = Offset(0f, y))
                }
            }
            Box(Modifier.weight(1f).horizontalScroll(scroll)) {
                Canvas(
                    Modifier
                        .width(gridWidth)
                        .height(gridHeight)
                        .semantics {
                            contentDescription = "Contribution heatmap for the last year"
                            customActions = listOf(
                                CustomAccessibilityAction("Previous available day") { selectAdjacent(false) },
                                CustomAccessibilityAction("Next available day") { selectAdjacent(true) },
                            )
                            if (days.isNotEmpty()) {
                                onClick(label = "Find date") {
                                    choosingDate = true
                                    true
                                }
                            }
                        }
                        .pointerInput(firstWeek, byDate, cellSize, monthRow, selected) {
                            detectTapGestures { pos ->
                                val step = (cellSize + GAP).toPx()
                                val cell = cellSize.toPx()
                                val y = pos.y - monthRow.toPx()
                                if (y < 0 || pos.x % step >= cell || y % step >= cell) return@detectTapGestures
                                val col = (pos.x / step).toInt()
                                val row = (y / step).toInt()
                                if (col !in 0 until WEEKS || row !in 0..6) return@detectTapGestures
                                val date = firstWeek.plusWeeks(col.toLong()).plusDays(row.toLong())
                                if (date !in byDate) return@detectTapGestures
                                selected = if (selected == date) null else date
                            }
                        },
                ) {
                    val cell = cellSize.toPx()
                    val step = cell + GAP.toPx()
                    val top = monthRow.toPx()
                    val radius = CornerRadius(cell * radiusFraction)
                    val visibleStart = scroll.value.toFloat()
                    var labelEnd = visibleStart
                    monthLayouts.forEach { (col, layout) ->
                        val x = col * step
                        if (x >= labelEnd && x + layout.size.width <= size.width) {
                            drawText(layout, topLeft = Offset(x, 0f))
                            labelEnd = x + layout.size.width + GAP.toPx()
                        }
                    }
                    for (col in 0 until WEEKS) {
                        val start = firstWeek.plusWeeks(col.toLong())
                        for (row in 0..6) {
                            val date = start.plusDays(row.toLong())
                            if (date.isAfter(today)) break
                            val level = (byDate[date]?.level ?: 0).coerceIn(0, 4)
                            val origin = Offset(col * step, top + row * step)
                            drawRoundRect(levels[level], origin, Size(cell, cell), radius)
                            if (date == selected) {
                                val w = 1.5.dp.toPx()
                                drawRoundRect(
                                    ring,
                                    origin - Offset(w, w),
                                    Size(cell + 2 * w, cell + 2 * w),
                                    CornerRadius(cell * radiusFraction + w),
                                    style = Stroke(w),
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        FlowRow(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = { choosingDate = true },
                enabled = days.isNotEmpty(),
                shape = CircleShape,
            ) { Text("Find date") }
            Legend(levels, radiusFraction, Modifier.heightIn(min = 48.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HeatmapDatePicker(
    initial: LocalDate,
    firstWeek: LocalDate,
    last: LocalDate,
    byDate: Map<LocalDate, Day>,
    onDismiss: () -> Unit,
    onSelect: (LocalDate) -> Unit,
) {
    val allowed = remember(firstWeek, last, byDate) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val date = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
                return date in firstWeek..last && date in byDate
            }
        }
    }
    // The calendar has seven fixed columns; text entry fits compact windows and
    // enlarged system text while retaining Material's calendar toggle.
    val configuration = LocalConfiguration.current
    val state = rememberDatePickerState(
        initialDisplayMode = if (configuration.screenWidthDp < 360 || configuration.fontScale > 1.3f)
            DisplayMode.Input else DisplayMode.Picker,
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        yearRange = maxOf(firstWeek, byDate.keys.min()).year..last.year,
        selectableDates = allowed,
    )
    val millis = state.selectedDateMillis
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(enabled = millis != null && allowed.isSelectableDate(millis), onClick = {
                millis?.let { onSelect(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
            }) { Text("Show day") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DatePicker(state) }
}

@Composable
private fun SelectedDayLine(selected: LocalDate?, byDate: Map<LocalDate, Day>) {
    val formatter = remember { DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy", Locale.getDefault()) }
    val numbers = remember { NumberFormat.getIntegerInstance() }
    AnimatedContent(
        targetState = selected,
        transitionSpec = {
            (fadeIn(ExpressiveMotion.defaultEffects()) +
                slideInVertically(ExpressiveMotion.fastSpatial()) { it / 4 }) togetherWith
                (fadeOut(ExpressiveMotion.defaultEffects()) +
                    slideOutVertically(ExpressiveMotion.fastSpatial()) { -it / 4 })
        },
        label = "selectedDay",
        modifier = Modifier.heightIn(min = 20.dp).semantics { liveRegion = LiveRegionMode.Polite },
    ) { date ->
        if (date == null) {
            Text(
                "Tap a square or use Find date",
                style = MaterialTheme.typography.bodyMedium,
                color = AppTheme.colors.textTertiary,
            )
        } else {
            val count = byDate[date]?.count ?: 0
            val what = when (count) {
                0 -> "No contributions"
                1 -> "1 contribution"
                else -> "${numbers.format(count)} contributions"
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    date.format(formatter),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = AppTheme.colors.textPrimary,
                )
                Text(
                    what,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun Legend(levels: List<Color>, radiusFraction: Float, modifier: Modifier = Modifier) {
    Row(
        modifier.clearAndSetSemantics { contentDescription = "Contribution intensity, from fewer on the left to more on the right." },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("Less", style = MaterialTheme.typography.labelSmall, color = AppTheme.colors.textTertiary)
        Spacer(Modifier.width(2.dp))
        levels.forEach {
            Box(Modifier.size(11.dp).clip(RoundedCornerShape(11.dp * radiusFraction)).background(it))
        }
        Spacer(Modifier.width(2.dp))
        Text("More", style = MaterialTheme.typography.labelSmall, color = AppTheme.colors.textTertiary)
    }
}
