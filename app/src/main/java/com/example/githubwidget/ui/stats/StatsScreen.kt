package com.example.githubwidget.ui.stats

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.githubwidget.data.RefreshState
import com.example.githubwidget.data.Repository
import com.example.githubwidget.data.Stats
import com.example.githubwidget.data.UserData
import com.example.githubwidget.design.NumberFont
import com.example.githubwidget.design.Palettes
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.ui.components.phoneContentGutter
import com.example.githubwidget.ui.components.AppIcons
import com.example.githubwidget.ui.components.Avatar
import com.example.githubwidget.ui.components.ExpressiveLoadingIndicator
import com.example.githubwidget.ui.components.PrimaryButton
import com.example.githubwidget.ui.components.SectionCard
import com.example.githubwidget.ui.components.SegmentedListGroup
import com.example.githubwidget.ui.theme.AppTheme
import com.example.githubwidget.ui.theme.ExpressiveMotion
import com.example.githubwidget.ui.theme.numberFontFamily
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val numbers: NumberFormat get() = NumberFormat.getIntegerInstance()

private fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "${numbers.format(n)} $many"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen() {
    val data by Repository.data.collectAsState()
    val avatar by Repository.avatar.collectAsState()
    val design by Repository.design.collectAsState()
    val refresh by Repository.refreshState.collectAsState()
    val numberFont by Repository.numberFont.collectAsState()
    val username by Repository.username.collectAsState()
    val loading = refresh is RefreshState.Loading

    // Only show the pull indicator when the user actually pulled.
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(loading) { if (!loading) pulled = false }

    val current = data
    if (current == null) {
        EmptyState(username, loading, (refresh as? RefreshState.Failed)?.message)
        return
    }

    PullToRefreshBox(
        isRefreshing = pulled && loading,
        onRefresh = {
            pulled = true
            Repository.refreshAsync()
        },
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
    ) {
        StatsContent(current, avatar, design, refresh, numberFont)
    }
}

@Composable
private fun StatsContent(
    data: UserData,
    avatar: android.graphics.Bitmap?,
    design: WidgetDesign,
    refresh: RefreshState,
    numberFont: NumberFont,
) {
    val context = LocalContext.current
    val numbersFamily = remember(numberFont) { numberFontFamily(context, numberFont) }
    val displayFamily = remember(context) { numberFontFamily(context, NumberFont.SPACE_GROTESK) }
    val dark = AppTheme.colors.isDark
    val emptyCell = AppTheme.colors.raised
    val levels = remember(context, design, dark, emptyCell) {
        val palette = Palettes.colors(context, design.copy(opacity = 100), dark)
        listOf(emptyCell) + palette.levels.drop(1).map { Color(it) }
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        now = System.currentTimeMillis()
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = System.currentTimeMillis()
        }
    }
    val today = Instant.ofEpochMilli(now).atOffset(ZoneOffset.UTC).toLocalDate()
    val stats = remember(data.contributions, today) { Stats.from(data.contributions, today) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = phoneContentGutter(20.dp), end = phoneContentGutter(20.dp), bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item("header") {
            var lastError by remember { mutableStateOf("") }
            if (refresh is RefreshState.Failed) lastError = refresh.message
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Activity journal",
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = displayFamily),
                            color = AppTheme.colors.textPrimary,
                        )
                        Text(
                            if (refresh is RefreshState.Loading) "Updating activity…" else updatedText(data.fetchedAt, now),
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppTheme.colors.textSecondary,
                        )
                    }
                    RefreshAction(refresh is RefreshState.Loading)
                }
                AnimatedVisibility(
                    visible = refresh is RefreshState.Failed,
                    enter = fadeIn(ExpressiveMotion.defaultEffects()) + expandVertically(ExpressiveMotion.defaultSpatial()),
                    exit = fadeOut(ExpressiveMotion.defaultEffects()) + shrinkVertically(ExpressiveMotion.defaultSpatial()),
                ) {
                    Column {
                        Spacer(Modifier.height(4.dp))
                        ErrorBanner(lastError)
                    }
                }
            }
        }
        item("bento-highlights") { StatsBentoStrip(stats, numbersFamily) }
        // Scope the calendar and its saved state to the active account.
        // The heatmap itself saves its selected date, dialog visibility, and scroll position.
        item(key = "year:${data.contributions.username.lowercase(Locale.ROOT)}") {
            ActivityCalendar(data, avatar, stats, displayFamily, levels, design)
        }
        item("activity-summary") { ActivitySummary(stats, numbersFamily) }
        item("month") { InsightCard(stats, numbersFamily) }
        item("weekdays") { WeekdayCard(stats, design.weekStartsMonday) }
        item("months") { MonthsCard(stats) }
        item("share") { ShareCard(data, avatar, design, numberFont) }
    }
}

// ------------------------------------------------------------------ header

private fun updatedText(fetchedAt: Long, now: Long): String {
    if (fetchedAt <= 0L) return "Not updated yet"
    val minutes = ((now - fetchedAt) / 60_000).coerceAtLeast(0)
    return when {
        minutes < 1 -> "Updated just now"
        minutes < 60 -> "Updated $minutes min ago"
        minutes < 24 * 60 -> (minutes / 60).toInt().let { if (it == 1) "Updated 1 hour ago" else "Updated $it hours ago" }
        minutes < 48 * 60 -> "Updated yesterday"
        else -> {
            val date = Instant.ofEpochMilli(fetchedAt).atZone(ZoneId.systemDefault()).toLocalDate()
            "Updated on " + date.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))
        }
    }
}

@Composable
private fun RefreshAction(loading: Boolean) {
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        AnimatedContent(
            targetState = loading,
            transitionSpec = {
                fadeIn(ExpressiveMotion.fastEffects()) togetherWith fadeOut(ExpressiveMotion.fastEffects())
            },
            label = "refreshAction",
        ) { isLoading ->
            if (isLoading) {
                ExpressiveLoadingIndicator(
                    Modifier.size(22.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                IconButton(onClick = { Repository.refreshAsync() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = AppTheme.colors.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    val warning = AppTheme.colors.warning
    Surface(
        shape = MaterialTheme.shapes.large,
        color = warning.copy(alpha = if (AppTheme.colors.isDark) 0.12f else 0.08f),
        border = BorderStroke(1.dp, warning.copy(alpha = 0.35f)),
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.Warning, contentDescription = null, tint = warning, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Couldn't update", style = MaterialTheme.typography.titleSmall, color = AppTheme.colors.textPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text(message, style = MaterialTheme.typography.bodyMedium, color = AppTheme.colors.textSecondary)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { Repository.clearError() }) {
                    Text("Dismiss", color = AppTheme.colors.textSecondary)
                }
                TextButton(onClick = { Repository.refreshAsync() }) {
                    Text("Try again", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun StatsBentoStrip(stats: Stats, numbersFamily: FontFamily) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            modifier = Modifier.weight(1f),
            shape = MaterialTheme.shapes.large,
            color = scheme.primaryContainer,
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "CURRENT STREAK",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onPrimaryContainer.copy(alpha = 0.82f),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "${stats.currentStreak}d",
                    style = MaterialTheme.typography.headlineMedium.copy(fontFamily = numbersFamily),
                    color = scheme.onPrimaryContainer,
                )
            }
        }
        Surface(
            modifier = Modifier.weight(1f),
            shape = MaterialTheme.shapes.large,
            color = scheme.surfaceContainerLow,
            border = BorderStroke(0.5.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "TODAY",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppTheme.colors.textTertiary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    java.text.NumberFormat.getIntegerInstance().format(stats.today),
                    style = MaterialTheme.typography.headlineMedium.copy(fontFamily = numbersFamily),
                    color = AppTheme.colors.textPrimary,
                )
            }
        }
    }
}

@Composable
private fun ActivityCalendar(
    data: UserData,
    avatar: android.graphics.Bitmap?,
    stats: Stats,
    displayFamily: FontFamily,
    levels: List<Color>,
    design: WidgetDesign,
) {
    val login = data.profile?.login ?: data.contributions.username
    val name = data.profile?.displayName ?: login
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Avatar(avatar, name, 36.dp)
                Column(Modifier.weight(1f)) {
                    if (!name.equals(login, ignoreCase = true)) {
                        Text(name, style = MaterialTheme.typography.titleMedium, color = AppTheme.colors.textPrimary)
                    }
                    Text("@$login", style = MaterialTheme.typography.bodyMedium, color = AppTheme.colors.textSecondary)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 16.dp), color = AppTheme.colors.hairline)
            Text(
                "Contribution calendar",
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = displayFamily),
                color = AppTheme.colors.textPrimary,
            )
            Text(
                if (stats.total == 0) "No contributions in the past year"
                else "${count(stats.total, "contribution", "contributions")} in the past year",
                style = MaterialTheme.typography.bodyMedium,
                color = AppTheme.colors.textSecondary,
            )
            Spacer(Modifier.height(16.dp))
            YearHeatmap(
                days = data.contributions.days,
                levels = levels,
                radiusFraction = design.cellShape.radiusFraction,
                weekStartsMonday = design.weekStartsMonday,
            )
        }
    }
}

@Composable
private fun Pill(text: String, color: Color = MaterialTheme.colorScheme.primary, icon: ImageVector? = null) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (color == MaterialTheme.colorScheme.primary) MaterialTheme.colorScheme.onPrimaryContainer else color,
        )
    }
}

private data class Metric(val label: String, val value: String, val detail: String? = null)

@Composable
private fun ActivitySummary(stats: Stats, numbersFamily: FontFamily) {
    val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    val metrics = listOf(
        Metric("Today", numbers.format(stats.today)),
        Metric("This week", numbers.format(stats.thisWeek)),
        Metric("This month", numbers.format(stats.thisMonth)),
        Metric("Current streak", count(stats.currentStreak, "day", "days")),
        Metric("Longest streak", count(stats.longestStreak, "day", "days")),
        Metric("Best day", numbers.format(stats.bestDay?.count ?: 0), stats.bestDay?.date?.format(dateFormat)),
        Metric("Active days", numbers.format(stats.activeDays), "of ${numbers.format(stats.trackedDays)} tracked"),
    )
    val stacked = LocalDensity.current.fontScale >= 1.3f
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            "Activity summary",
            modifier = Modifier.semantics { heading() }.padding(start = 4.dp, bottom = 10.dp),
            style = MaterialTheme.typography.titleLarge,
            color = AppTheme.colors.textPrimary,
        )
        SegmentedListGroup(itemCount = metrics.size) { index ->
            val metric = metrics[index]
            if (stacked) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)) {
                    MetricLabel(metric)
                    MetricValue(metric, numbersFamily)
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(Modifier.weight(1f)) { MetricLabel(metric) }
                    MetricValue(metric, numbersFamily)
                }
            }
        }
    }
}

@Composable
private fun MetricLabel(metric: Metric) {
    Text(metric.label, style = MaterialTheme.typography.bodyLarge, color = AppTheme.colors.textPrimary)
    metric.detail?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, color = AppTheme.colors.textSecondary)
    }
}

@Composable
private fun MetricValue(metric: Metric, numbersFamily: FontFamily) {
    Text(
        metric.value,
        style = MaterialTheme.typography.titleMedium.copy(fontFamily = numbersFamily),
        color = AppTheme.colors.textPrimary,
    )
}

// ------------------------------------------------------------------ insights

private fun weekdayPlural(day: DayOfWeek): String =
    day.getDisplayName(TextStyle.FULL, Locale.getDefault()).let { if (Locale.getDefault().language == "en") "${it}s" else it }

@Composable
private fun InsightCard(stats: Stats, numbersFamily: FontFamily) {
    val last = stats.last30
    val prev = stats.previous30
    val change: Int? = if (prev != null && prev > 0) (((last - prev) * 100.0) / prev).roundToInt() else null
    val sentence = when {
        last == 0 && (prev == null || prev == 0) -> "No contributions in the last 30 days. Your next one will show up here."
        last == 0 -> "No contributions in the last 30 days, down from ${numbers.format(prev!!)} the 30 days before."
        prev == null -> "You made ${count(last, "contribution", "contributions")} in the last 30 days."
        prev == 0 -> "You made ${count(last, "contribution", "contributions")}, up from none the 30 days before."
        change != null && abs(change) < 5 -> "You made ${count(last, "contribution", "contributions")} — about the same as the 30 days before."
        change != null && change > 0 -> "You made ${count(last, "contribution", "contributions")} — $change% more than the 30 days before."
        else -> "You made ${count(last, "contribution", "contributions")} — ${abs(change ?: 0)}% fewer than the 30 days before."
    }

    SectionCard(title = "Last 30 days") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                numbers.format(last),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 36.sp,
                    lineHeight = 40.sp,
                    letterSpacing = (-0.6).sp,
                    fontFamily = numbersFamily,
                ),
                fontWeight = FontWeight.Bold,
                color = AppTheme.colors.textPrimary,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(12.dp))
            when {
                change != null && abs(change) >= 5 && change > 0 ->
                    Pill("$change%", AppTheme.colors.success, Icons.Rounded.KeyboardArrowUp)
                change != null && abs(change) >= 5 ->
                    Pill("${abs(change)}%", AppTheme.colors.textSecondary, Icons.Rounded.KeyboardArrowDown)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(sentence, style = MaterialTheme.typography.bodyLarge, color = AppTheme.colors.textSecondary)

        val busiest = stats.busiestWeekday
        if (busiest != null || stats.activeDays > 0) {
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(AppTheme.colors.hairline))
            Spacer(Modifier.height(16.dp))
            if (busiest != null) {
                InsightLine(AppIcons.Stats, "You're most active on ${weekdayPlural(busiest)}.")
            }
            if (stats.activeDays > 0) {
                if (busiest != null) Spacer(Modifier.height(10.dp))
                val avg = stats.averagePerActiveDay
                val avgText = if (avg < 10) String.format(Locale.getDefault(), "%.1f", avg) else numbers.format(avg.roundToInt())
                InsightLine(AppIcons.Graph, "On days you contribute, you make $avgText on average.")
            }
        }
    }
}

@Composable
private fun InsightLine(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = AppTheme.colors.textPrimary)
    }
}

// ------------------------------------------------------------------ charts

@Composable
private fun WeekdayCard(stats: Stats, weekStartsMonday: Boolean) {
    // weekdayTotals is Monday first; rotate for Sunday-first weeks.
    val order = if (weekStartsMonday) (0..6).toList() else listOf(6) + (0..5)
    val values = order.map { stats.weekdayTotals[it] }
    val labels = order.map {
        DayOfWeek.of(it + 1).getDisplayName(TextStyle.SHORT, Locale.getDefault()).trimEnd('.')
    }
    val busiest = stats.busiestWeekday
    val defaultHighlight = busiest?.let { order.indexOf(it.value - 1) }
        ?: values.indices.maxByOrNull { values[it] }?.takeIf { values[it] > 0 }
    var selected by remember(values, weekStartsMonday) { mutableStateOf(defaultHighlight) }
    SectionCard(title = "Days of the week", subtitle = "Contributions for each day of the week over the last year.") {
        BarChart(
            values = values,
            labels = labels,
            highlight = selected,
            onSelect = { selected = it },
            description = buildString {
                append("Contributions by day of the week. ")
                order.forEachIndexed { i, d ->
                    append("${DayOfWeek.of(d + 1).getDisplayName(TextStyle.FULL, Locale.getDefault())}: ${numbers.format(values[i])}. ")
                }
            },
        )
    }
}

@Composable
private fun MonthsCard(stats: Stats) {
    val values = stats.months.map { it.second }
    val labels = stats.months.map { (ym, _) ->
        ym.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()).trimEnd('.').take(3)
    }
    val best = values.indices.maxByOrNull { values[it] }?.takeIf { values[it] > 0 }
    var selected by remember(values) { mutableStateOf(best) }
    val active = selected ?: best
    SectionCard(title = "Months") {
        if (active != null && active in stats.months.indices) {
            val (ym, total) = stats.months[active]
            val monthName = ym.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
            val title = if (active == best) "Your best month was $monthName" else "$monthName ${ym.year}"
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = AppTheme.colors.textPrimary,
            )
            Text(
                "${count(total, "contribution", "contributions")} that month",
                style = MaterialTheme.typography.bodySmall,
                color = AppTheme.colors.textSecondary,
            )
        } else {
            Text(
                "No contributions in the last 12 months yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = AppTheme.colors.textSecondary,
            )
        }
        Spacer(Modifier.height(16.dp))
        BarChart(
            values = values,
            labels = labels,
            highlight = active,
            onSelect = { selected = it },
            spacing = 5.dp,
            barAreaHeight = 110.dp,
            description = buildString {
                append("Contributions per month. ")
                stats.months.forEach { (ym, v) ->
                    append("${ym.month.getDisplayName(TextStyle.FULL, Locale.getDefault())}: ${numbers.format(v)}. ")
                }
            },
        )
    }
}

// ------------------------------------------------------------------ share

@Composable
private fun ShareCard(data: UserData, avatar: android.graphics.Bitmap?, design: WidgetDesign, numberFont: NumberFont) {
    var showStudio by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportingCsv by remember { mutableStateOf(false) }
    var csvFailed by remember { mutableStateOf(false) }
    SectionCard(title = "Share") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Graph, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Share your year", style = MaterialTheme.typography.titleMedium, color = AppTheme.colors.textPrimary)
                Text(
                    "Customize templates and stats in Share Studio, or export daily counts as a CSV.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppTheme.colors.textSecondary,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton(
            text = "Open Share Studio",
            icon = Icons.Rounded.Share,
            onClick = { showStudio = true },
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                exportingCsv = true
                csvFailed = false
                scope.launch {
                    try {
                        csvFailed = !ShareImage.shareCsv(context, data.contributions.days)
                    } finally {
                        exportingCsv = false
                    }
                }
            },
            enabled = !exportingCsv && data.contributions.days.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text(if (exportingCsv) "Preparing CSV…" else "Share CSV")
        }
        if (csvFailed) {
            Text("Couldn’t share contribution data. Try again.", color = MaterialTheme.colorScheme.error)
        }
    }
    if (showStudio) {
        ShareStudioSheet(
            data = data,
            avatar = avatar,
            design = design,
            numberFont = numberFont,
            onDismiss = { showStudio = false },
        )
    }
}

// ------------------------------------------------------------------ empty

@Composable
private fun EmptyState(username: String, loading: Boolean, failure: String?) {
    Box(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 360.dp).verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (loading) {
                ExpressiveLoadingIndicator(Modifier.size(36.dp), color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(20.dp))
                Text(
                    "Loading your activity…",
                    style = MaterialTheme.typography.titleMedium,
                    color = AppTheme.colors.textPrimary,
                )
            } else {
                Box(
                    Modifier.size(72.dp).clip(MaterialTheme.shapes.extraLarge)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.Graph, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    when {
                        username.isBlank() -> "Add a GitHub profile"
                        failure != null -> "Unable to load activity"
                        else -> "Activity has yet to load"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = AppTheme.colors.textPrimary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (username.isBlank()) "Set your GitHub username in Settings to see your contributions."
                    else failure ?: "Load the contribution calendar for @$username.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
                if (username.isNotBlank()) {
                    Spacer(Modifier.height(24.dp))
                    PrimaryButton(
                        if (failure != null) "Try again" else "Load activity",
                        onClick = { Repository.refreshAsync() },
                        icon = Icons.Rounded.Refresh,
                    )
                }
            }
        }
    }
}
