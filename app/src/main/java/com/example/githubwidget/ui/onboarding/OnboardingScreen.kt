package com.example.githubwidget.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.githubwidget.R
import com.example.githubwidget.data.GitHubApi
import com.example.githubwidget.data.Lookup
import com.example.githubwidget.data.Repository
import com.example.githubwidget.data.SampleData
import com.example.githubwidget.data.Stats
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.design.WidgetStyle
import com.example.githubwidget.ui.components.phoneContentGutter
import com.example.githubwidget.ui.components.Avatar
import com.example.githubwidget.ui.components.PrimaryButton
import com.example.githubwidget.ui.components.WallpaperBackdrop
import com.example.githubwidget.ui.components.WidgetPreview
import com.example.githubwidget.ui.theme.AppTheme
import com.example.githubwidget.ui.theme.ExpressiveMotion
import com.example.githubwidget.ui.theme.GhTheme
import kotlinx.coroutines.launch
import java.text.NumberFormat

private enum class Step { USERNAME, CONFIRM }

/**
 * Introduce the widget alongside profile search, then confirm the matching account.
 * When [changingAccount] is true, profile search offers a cancel action.
 */
@Composable
fun OnboardingScreen(changingAccount: Boolean, onDone: () -> Unit, onCancel: () -> Unit) {
    var step by rememberSaveable { mutableStateOf(Step.USERNAME) }
    var name by rememberSaveable { mutableStateOf("") }
    var lookup by remember { mutableStateOf<Lookup?>(null) }
    var acceptingLookup by remember { mutableStateOf(true) }
    var chosenStyle by rememberSaveable { mutableStateOf<WidgetStyle?>(null) }
    val savedDesign by Repository.design.collectAsState()
    val design = savedDesign.withStyle(savedDesign.layout, chosenStyle ?: savedDesign.activeStyle)
    val cycleStyle = {
        val styles = WidgetStyle.entries
        chosenStyle = styles[(design.activeStyle.ordinal + 1) % styles.size]
    }

    // The lookup holds a bitmap and isn't saved; if it's gone (process death), ask again.
    LaunchedEffect(step, lookup) {
        if (step == Step.CONFIRM && lookup == null) step = Step.USERNAME
    }

    val canGoBack = step == Step.CONFIRM || changingAccount
    val goBack: () -> Unit = {
        if (step == Step.CONFIRM) {
            step = Step.USERNAME
        } else {
            acceptingLookup = false
            onCancel()
        }
    }
    BackHandler(enabled = canGoBack, onBack = goBack)

    // Insets are applied once around the flow, including the keyboard.
    GhTheme {
        Column(
            Modifier
                .fillMaxSize()
                .background(AppTheme.colors.canvas)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            if (canGoBack) TopBar(backIsClose = step == Step.USERNAME, onBack = goBack)
            AnimatedContent(
                targetState = step,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    val dir = if (forward) 1 else -1
                    (slideInHorizontally(ExpressiveMotion.defaultSpatial()) { dir * it / 4 } + fadeIn(ExpressiveMotion.defaultEffects()))
                        .togetherWith(slideOutHorizontally(ExpressiveMotion.defaultSpatial()) { -dir * it / 4 } + fadeOut(ExpressiveMotion.fastEffects()))
                },
                label = "onboardingStep",
            ) { s ->
                when (s) {
                    Step.USERNAME -> UsernameStep(
                        changingAccount = changingAccount,
                        name = name,
                        design = design,
                        onCycleStyle = cycleStyle,
                        onNameChange = { name = it },
                        onFound = {
                            if (acceptingLookup && step == Step.USERNAME) {
                                lookup = it
                                step = Step.CONFIRM
                            }
                        },
                    )
                    Step.CONFIRM -> lookup?.let {
                        ConfirmStep(
                            lookup = it,
                            design = design,
                            onCycleStyle = cycleStyle,
                            onConfirm = {
                                chosenStyle?.let { style ->
                                    Repository.updateDesign { it.withStyle(design.layout, style) }
                                }
                                Repository.signIn(it)
                                onDone()
                            },
                        )
                    } ?: Box(Modifier.fillMaxSize())
                }
            }
        }
    }
}

// ------------------------------------------------------------------ chrome

@Composable
private fun TopBar(backIsClose: Boolean, onBack: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp)) {
        IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart).size(48.dp)) {
            Icon(
                if (backIsClose) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(if (backIsClose) R.string.action_cancel else R.string.action_back),
                tint = AppTheme.colors.textPrimary,
            )
        }
    }
}

/** Keep actions visible on phones; let the whole page scroll when space is tight. */
@Composable
private fun StepPage(
    content: @Composable ColumnScope.() -> Unit,
    actions: (@Composable ColumnScope.() -> Unit)? = null,
) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        // Keep one composition tree as the IME changes the viewport. Swapping
        // scrolling layouts here disposes the text field and drops its focus.
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(horizontal = phoneContentGutter(24.dp), vertical = 16.dp),
        ) {
            content()
            if (actions != null) {
                Spacer(Modifier.weight(1f).heightIn(min = 24.dp))
                Column(
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    content = actions,
                )
            }
        }
    }
}

@Composable
private fun PreviewHero(
    design: WidgetDesign,
    handle: String,
    onCycleStyle: () -> Unit,
    lookup: Lookup? = null,
) {
    val haptics = LocalHapticFeedback.current
    val unfoldScale by animateFloatAsState(
        targetValue = if (lookup != null || handle.isNotBlank()) 1f else 0.97f,
        animationSpec = ExpressiveMotion.defaultSpatial(),
        label = "previewUnfold",
    )
    val data = lookup?.data ?: remember(handle) {
        SampleData.userData.copy(
            contributions = SampleData.contributions.copy(username = handle.ifBlank { "Sample" }),
            profile = null,
        )
    }
    Surface(
        modifier = Modifier.graphicsLayer {
            scaleX = unfoldScale
            scaleY = unfoldScale
        },
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        WallpaperBackdrop(contentPadding = PaddingValues(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        if (lookup == null) {
                            Text(
                                stringResource(R.string.onboarding_sample),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            if (handle.isBlank()) stringResource(R.string.onboarding_example_widget) else "@$handle",
                            style = MaterialTheme.typography.labelLarge,
                            color = AppTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val styleCd = stringResource(R.string.onboarding_style_cd, design.activeStyle.label)
                    FilledTonalButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCycleStyle()
                        },
                        modifier = Modifier.widthIn(max = 176.dp).semantics {
                            contentDescription = styleCd
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            "${design.activeStyle.label}  \u21BB",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
                WidgetPreview(
                    design = design,
                    data = data,
                    avatar = lookup?.avatar,
                    widthDp = 340f,
                    heightDp = 170f,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun UsernameStep(
    changingAccount: Boolean,
    name: String,
    design: WidgetDesign,
    onCycleStyle: () -> Unit,
    onNameChange: (String) -> Unit,
    onFound: (Lookup) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val submit: () -> Unit = submit@{
        if (loading) return@submit
        if (name.isBlank()) {
            error = context.getString(R.string.onboarding_username_empty_error)
            return@submit
        }
        error = null
        loading = true
        scope.launch {
            val result = Repository.lookup(name)
            loading = false
            result
                .onSuccess {
                    keyboard?.hide()
                    focusManager.clearFocus()
                    onFound(it)
                }
                .onFailure { error = it.message ?: context.getString(R.string.onboarding_generic_error) }
        }
    }

    StepPage(
        content = {
            PreviewHero(design, name, onCycleStyle)
            Spacer(Modifier.height(20.dp))
            Text(
                stringResource(if (changingAccount) R.string.onboarding_change_profile else R.string.onboarding_hero_title),
                style = MaterialTheme.typography.headlineMedium,
                color = AppTheme.colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = name,
                onValueChange = {
                    onNameChange(GitHubApi.cleanUsername(it.replace("\n", "").replace("\r", "")))
                    error = null
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = !loading,
                isError = error != null,
                textStyle = MaterialTheme.typography.titleLarge.copy(color = AppTheme.colors.textPrimary),
                label = { Text(stringResource(R.string.onboarding_username_label)) },
                prefix = {
                    Text("github.com/", color = AppTheme.colors.textSecondary)
                },
                placeholder = {
                    Text("octocat", style = MaterialTheme.typography.titleLarge, color = AppTheme.colors.textSecondary)
                },
                shape = MaterialTheme.shapes.large,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { submit() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = AppTheme.colors.card,
                    unfocusedContainerColor = AppTheme.colors.card,
                    disabledContainerColor = AppTheme.colors.card,
                    errorContainerColor = AppTheme.colors.card,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = AppTheme.colors.hairline,
                    disabledBorderColor = AppTheme.colors.hairline,
                    errorBorderColor = AppTheme.colors.danger,
                    disabledTextColor = AppTheme.colors.textSecondary,
                    cursorColor = MaterialTheme.colorScheme.primary,
                ),
            )
            AnimatedVisibility(error != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Row(Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Rounded.Info, null,
                        Modifier.padding(top = 1.dp).size(18.dp),
                        tint = AppTheme.colors.danger,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        error.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppTheme.colors.danger,
                    )
                }
            }
            AnimatedVisibility(
                visible = name.isEmpty() && !changingAccount,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (probe in listOf("torvalds", "octocat")) {
                        SuggestionChip(
                            onClick = {
                                error = null
                                onNameChange(probe)
                            },
                            label = { Text(probe) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.onboarding_public_note),
                style = MaterialTheme.typography.bodySmall,
                color = AppTheme.colors.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(12.dp))
            val findingCd = stringResource(R.string.onboarding_finding_cd)
            PrimaryButton(
                stringResource(if (loading) R.string.onboarding_finding_profile else R.string.onboarding_find_profile),
                submit,
                modifier = Modifier.semantics {
                    if (loading) {
                        contentDescription = findingCd
                        liveRegion = LiveRegionMode.Polite
                    }
                },
                loading = loading,
                enabled = name.isNotBlank(),
            )
        },
    )
}

@Composable
private fun ConfirmStep(
    lookup: Lookup,
    design: WidgetDesign,
    onCycleStyle: () -> Unit,
    onConfirm: () -> Unit,
) {
    val login = lookup.data.contributions.username
    val displayName = lookup.data.profile?.displayName ?: login
    val stats = remember(lookup.data.contributions) { Stats.from(lookup.data.contributions) }
    val numbers = NumberFormat.getIntegerInstance()

    StepPage(
        content = {
            PreviewHero(design, login, onCycleStyle, lookup)
            Spacer(Modifier.height(18.dp))
            Text(
                stringResource(R.string.onboarding_confirm_title),
                style = MaterialTheme.typography.headlineMedium,
                color = AppTheme.colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(lookup.avatar, displayName, 52.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "@$login",
                                style = MaterialTheme.typography.titleLarge,
                                color = AppTheme.colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (displayName != login) {
                                Text(
                                    displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AppTheme.colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TelemetryCell(stringResource(R.string.onboarding_stat_year), numbers.format(stats.total), Modifier.weight(1f))
                        TelemetryCell(stringResource(R.string.onboarding_stat_streak), "${numbers.format(stats.currentStreak)}d", Modifier.weight(1f))
                        TelemetryCell(stringResource(R.string.onboarding_stat_peak), numbers.format(stats.bestDay?.count ?: 0), Modifier.weight(1f))
                    }
                }
            }
        },
        actions = {
            PrimaryButton(stringResource(R.string.onboarding_use_account, login), onConfirm)
        },
    )
}

@Composable
private fun TelemetryCell(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = AppTheme.colors.textSecondary,
            )
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
