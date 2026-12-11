package com.example.githubwidget.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.githubwidget.data.AppUpdate
import com.example.githubwidget.data.AppUpdateInfo
import com.example.githubwidget.data.Repository
import com.example.githubwidget.design.WidgetLayout
import com.example.githubwidget.ui.components.AppIcons
import com.example.githubwidget.ui.components.PreviewSize
import com.example.githubwidget.ui.design.DesignScreen
import com.example.githubwidget.ui.design.WidgetCatalog
import com.example.githubwidget.ui.onboarding.OnboardingScreen
import com.example.githubwidget.ui.settings.SettingsScreen
import com.example.githubwidget.ui.stats.StatsScreen
import com.example.githubwidget.ui.theme.AppTheme
import com.example.githubwidget.ui.theme.ExpressiveMotion

enum class Tab(val label: String, val icon: ImageVector) {
    WIDGET("Widget", AppIcons.Widget),
    STATS("Stats", AppIcons.Stats),
    SETTINGS("Settings", Icons.Rounded.Settings),
}

/**
 * Top-level navigation:
 *  - no account yet → onboarding
 *  - otherwise three tabs: Widget (design), Stats, Settings
 */
@Composable
fun AppRoot(widgetOpenRequest: Int, requestedLayout: WidgetLayout?, requestedPortrait: Boolean, requestedStats: Boolean) {
    val context = LocalContext.current
    val username by Repository.username.collectAsState()
    var changingAccount by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(if (requestedStats) Tab.STATS else Tab.WIDGET) }
    var widgetDetail by rememberSaveable { mutableStateOf<WidgetLayout?>(null) }
    var widgetPreviewSize by rememberSaveable { mutableStateOf(PreviewSize.WIDE) }
    var editorSession by rememberSaveable { mutableStateOf(0) }
    var pendingOnboardingLink by rememberSaveable { mutableStateOf(false) }
    val showOnboarding = username.isBlank() || changingAccount
    val tabState = key(username) { rememberSaveableStateHolder() }
    val openWidget: (WidgetLayout?, PreviewSize) -> Unit = { layout, size ->
        tabState.removeState(editorSession)
        editorSession++
        widgetDetail = layout
        widgetPreviewSize = size
    }
    BackHandler(enabled = !showOnboarding && (tab != Tab.WIDGET || widgetDetail != null)) {
        if (tab == Tab.WIDGET) openWidget(null, PreviewSize.WIDE) else tab = Tab.WIDGET
    }
    LaunchedEffect(widgetOpenRequest) {
        if (widgetOpenRequest > 0) {
            tab = if (requestedStats) Tab.STATS else Tab.WIDGET
            openWidget(requestedLayout, if (requestedPortrait) PreviewSize.PORTRAIT else PreviewSize.WIDE)
            pendingOnboardingLink = showOnboarding
        }
    }

    // Auto-check GitHub Releases at most once a day; pops the update dialog itself.
    var autoInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var showAutoDialog by remember { mutableStateOf(false) }
    val installedVersion = remember { AppUpdate.currentVersion(context) }
    LaunchedEffect(Unit) {
        if (AppUpdate.shouldAutoCheck(context)) {
            AppUpdate.check(context)
                .onSuccess { info ->
                    AppUpdate.markChecked(context)
                    if (info != null && !AppUpdate.wasPrompted(context, info.latestVersion)) {
                        autoInfo = info
                        showAutoDialog = true
                    }
                }
                .onFailure {
                    // Stay silent; the next launch tries again.
                }
        }
    }

    Crossfade(showOnboarding, label = "root") { onboarding ->
        if (onboarding) {
            OnboardingScreen(
                changingAccount = changingAccount && username.isNotBlank(),
                onDone = {
                    changingAccount = false
                    if (!pendingOnboardingLink) {
                        tab = Tab.WIDGET
                        openWidget(null, PreviewSize.WIDE)
                    }
                    pendingOnboardingLink = false
                },
                onCancel = {
                    changingAccount = false
                    pendingOnboardingLink = false
                },
            )
        } else {
            MainTabs(
                tab = tab,
                onTab = {
                    if (it == Tab.WIDGET && tab == Tab.WIDGET && widgetDetail != null) {
                        openWidget(null, PreviewSize.WIDE)
                    }
                    tab = it
                },
                onChangeAccount = { changingAccount = true },
                tabState = tabState,
                editorSession = editorSession,
                widgetDetail = widgetDetail,
                widgetPreviewSize = widgetPreviewSize,
                onWidgetDetail = openWidget,
            )
        }
    }

    val info = autoInfo
    if (!showOnboarding && showAutoDialog && info != null) {
        val current = installedVersion
        AlertDialog(
            onDismissRequest = {
                showAutoDialog = false
                AppUpdate.markPrompted(context, info.latestVersion)
            },
            containerColor = AppTheme.colors.card,
            shape = MaterialTheme.shapes.extraLarge,
            title = {
                Text(
                    "Update available",
                    style = MaterialTheme.typography.headlineSmall,
                    color = AppTheme.colors.textPrimary,
                )
            },
            text = {
                Text(
                    "Version ${info.latestVersion} is out" +
                        (if (current != null) " (you have $current)" else "") +
                        ". Download the complete new app APK. Install it over this version to keep your profile and settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showAutoDialog = false
                    AppUpdate.markPrompted(context, info.latestVersion)
                    try {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(info.downloadUrl))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    } catch (_: ActivityNotFoundException) {
                        // No browser installed; nothing sensible to do.
                    }
                }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Download full app", style = MaterialTheme.typography.labelLarge)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAutoDialog = false
                    AppUpdate.markPrompted(context, info.latestVersion)
                }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Later", style = MaterialTheme.typography.labelLarge, color = AppTheme.colors.textSecondary)
                }
            },
        )
    }
}

@Composable
private fun MainTabs(
    tab: Tab,
    onTab: (Tab) -> Unit,
    onChangeAccount: () -> Unit,
    tabState: SaveableStateHolder,
    editorSession: Int,
    widgetDetail: WidgetLayout?,
    widgetPreviewSize: PreviewSize,
    onWidgetDetail: (WidgetLayout?, PreviewSize) -> Unit,
) {
    val colors = AppTheme.colors
    val scheme = MaterialTheme.colorScheme
    val accent = scheme.onPrimaryContainer
    val selection = scheme.primaryContainer
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
            containerColor = colors.canvas,
            bottomBar = {
                if (!useRail) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                            shape = RoundedCornerShape(32.dp),
                            color = scheme.surfaceContainerHigh.copy(alpha = 0.96f),
                            border = BorderStroke(0.75.dp, scheme.outlineVariant.copy(alpha = 0.6f)),
                            shadowElevation = 10.dp,
                            tonalElevation = 3.dp,
                        ) {
                            NavigationBar(
                                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                                tonalElevation = 0.dp,
                                windowInsets = WindowInsets(0, 0, 0, 0),
                            ) {
                                Tab.entries.forEach { destination ->
                                    NavigationBarItem(
                                        selected = destination == tab,
                                        onClick = { onTab(destination) },
                                        icon = { Icon(destination.icon, contentDescription = null) },
                                        label = { DestinationLabel(destination, destination == tab) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = accent,
                                            selectedTextColor = accent,
                                            indicatorColor = selection,
                                            unselectedIconColor = colors.textSecondary,
                                            unselectedTextColor = colors.textSecondary,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            },
        ) { padding ->
            Row(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                if (useRail) {
                    NavigationRail(
                        containerColor = scheme.surfaceContainer,
                        windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top),
                    ) {
                        Tab.entries.forEach { destination ->
                            NavigationRailItem(
                                selected = destination == tab,
                                onClick = { onTab(destination) },
                                icon = { Icon(destination.icon, contentDescription = null) },
                                label = { DestinationLabel(destination, destination == tab) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = accent,
                                    selectedTextColor = accent,
                                    indicatorColor = selection,
                                    unselectedIconColor = colors.textSecondary,
                                    unselectedTextColor = colors.textSecondary,
                                ),
                            )
                        }
                    }
                    VerticalDivider(Modifier.fillMaxHeight(), color = colors.hairline)
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                    AnimatedContent(
                        tab,
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                        transitionSpec = {
                            (fadeIn(ExpressiveMotion.defaultEffects()) +
                                scaleIn(initialScale = 0.97f, animationSpec = ExpressiveMotion.defaultSpatial())) togetherWith
                                fadeOut(ExpressiveMotion.fastEffects())
                        },
                        label = "tab",
                    ) { destination ->
                        val stateKey: Any = if (destination == Tab.WIDGET && widgetDetail != null) {
                            editorSession
                        } else {
                            destination.name
                        }
                        tabState.SaveableStateProvider(stateKey) {
                            when (destination) {
                                Tab.WIDGET -> if (widgetDetail == null) {
                                    WidgetCatalog(onOpen = onWidgetDetail, onStats = { onTab(Tab.STATS) })
                                } else {
                                    DesignScreen(
                                        widgetDetail,
                                        widgetPreviewSize,
                                        onBack = { onWidgetDetail(null, PreviewSize.WIDE) },
                                        onOpenStats = { onTab(Tab.STATS) },
                                    )
                                }
                                Tab.STATS -> StatsScreen()
                                Tab.SETTINGS -> SettingsScreen(onChangeAccount = onChangeAccount)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DestinationLabel(destination: Tab, selected: Boolean) {
    Text(
        text = destination.label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        maxLines = 1,
    )
}
