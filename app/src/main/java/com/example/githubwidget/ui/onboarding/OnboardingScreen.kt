package com.example.githubwidget.ui.onboarding

import android.graphics.BitmapFactory
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.githubwidget.R
import com.example.githubwidget.data.Lookup
import com.example.githubwidget.data.Repository
import com.example.githubwidget.data.SampleData
import com.example.githubwidget.data.ReviewInboxState
import com.example.githubwidget.data.ReviewRequest
import com.example.githubwidget.data.ReviewResults
import com.example.githubwidget.design.NumberFont
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.design.WidgetLayout
import com.example.githubwidget.widget.WidgetRenderer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.example.githubwidget.ui.components.AddWidgetHelpSheet
import com.example.githubwidget.ui.components.AppIcons
import com.example.githubwidget.ui.components.Avatar
import com.example.githubwidget.ui.components.PrimaryButton
import com.example.githubwidget.ui.components.SecondaryButton
import com.example.githubwidget.ui.components.WallpaperBackdrop
import com.example.githubwidget.ui.components.WidgetPinning
import com.example.githubwidget.ui.components.WidgetPreview
import com.example.githubwidget.ui.theme.AppTheme
import com.example.githubwidget.ui.theme.GhTheme
import com.example.githubwidget.ui.theme.numberFontFamily
import com.example.githubwidget.widget.WidgetUpdater
import kotlinx.coroutines.launch
import java.text.NumberFormat

private enum class Step { WELCOME, USERNAME, CONFIRM }

/**
 * First-run flow: welcome → "what's your username?" → "is this you?" + add widget.
 * When [changingAccount] is true the welcome step is skipped and the user can cancel.
 */
@Composable
fun OnboardingScreen(changingAccount: Boolean, onDone: () -> Unit, onCancel: () -> Unit) {
    val steps = remember(changingAccount) {
        if (changingAccount) listOf(Step.USERNAME, Step.CONFIRM) else Step.entries.toList()
    }
    var step by rememberSaveable { mutableStateOf(steps.first()) }
    var name by rememberSaveable { mutableStateOf("") }
    var lookup by remember { mutableStateOf<Lookup?>(null) }

    // The lookup holds a bitmap and isn't saved; if it's gone (process death), ask again.
    LaunchedEffect(step, lookup) {
        if (step == Step.CONFIRM && lookup == null) step = Step.USERNAME
    }

    val index = steps.indexOf(step).coerceAtLeast(0)
    val canGoBack = index > 0 || changingAccount
    val goBack: () -> Unit = {
        if (index > 0) step = steps[index - 1] else onCancel()
    }
    BackHandler(enabled = canGoBack, onBack = goBack)

    // Insets are applied once around the flow, including the keyboard.
    GhTheme {
        Column(
            Modifier
                .fillMaxSize()
                .background(AppTheme.colors.canvas)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            TopBar(
                count = steps.size,
                index = index,
                showBack = canGoBack,
                backIsClose = index == 0,
                onBack = goBack,
            )
            AnimatedContent(
                targetState = step,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    val dir = if (forward) 1 else -1
                    (slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { dir * it / 4 } + fadeIn(tween(260, 60)))
                        .togetherWith(slideOutHorizontally(tween(280, easing = FastOutSlowInEasing)) { -dir * it / 4 } + fadeOut(tween(180)))
                },
                label = "onboardingStep",
            ) { s ->
                when (s) {
                    Step.WELCOME -> WelcomeStep(onNext = { step = Step.USERNAME })
                    Step.USERNAME -> UsernameStep(
                        name = name,
                        onNameChange = { name = it },
                        onFound = {
                            if (step == Step.USERNAME) {
                                lookup = it
                                step = Step.CONFIRM
                            }
                        },
                    )
                    Step.CONFIRM -> lookup?.let {
                        ConfirmStep(
                            lookup = it,
                            changingAccount = changingAccount,
                            onNotMe = { step = Step.USERNAME },
                            onDone = onDone,
                        )
                    } ?: Box(Modifier.fillMaxSize())
                }
            }
        }
    }
}

// ------------------------------------------------------------------ chrome

@Composable
private fun TopBar(count: Int, index: Int, showBack: Boolean, backIsClose: Boolean, onBack: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp)) {
        if (showBack) {
            IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart).size(48.dp)) {
                Icon(
                    if (backIsClose) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = if (backIsClose) "Cancel" else "Back",
                    tint = AppTheme.colors.textPrimary,
                )
            }
        }
        if (count > 1) {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    "Step ${index + 1} of $count",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppTheme.colors.textSecondary,
                )
                StepDots(count, index)
            }
        }
    }
}

@Composable
private fun StepDots(count: Int, index: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val active = i == index
            val w by animateDpAsState(if (active) 22.dp else 7.dp, tween(280), label = "dotWidth")
            val c by animateColorAsState(
                when {
                    active -> MaterialTheme.colorScheme.primary
                    i < index -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    else -> AppTheme.colors.hairline
                },
                label = "dotColor",
            )
            Box(Modifier.height(7.dp).width(w).clip(CircleShape).background(c))
        }
    }
}

/** Keep actions visible on phones; let the whole page scroll when space is tight. */
@Composable
private fun StepPage(
    content: @Composable ColumnScope.() -> Unit,
    actions: @Composable ColumnScope.() -> Unit,
    centered: Boolean = false,
) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        // Keep one composition tree as the IME changes the viewport. Swapping
        // scrolling layouts here disposes the text field and drops its focus.
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            content()
            Spacer(Modifier.weight(1f).heightIn(min = 24.dp))
            Column(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = actions,
            )
        }
    }
}

// ------------------------------------------------------------------ step 1: welcome

private enum class WelcomeWidget(
    val layout: WidgetLayout,
    val art: Int,
    val label: String = layout.label,
    val example: Int? = null,
) {
    CONTRIBUTIONS(WidgetLayout.CLASSIC, R.drawable.onboarding_contribution_tiles, "Contributions"),
    STREAK_ACTIVE(WidgetLayout.STREAK, R.drawable.onboarding_streak, "Streak · Active today", R.drawable.onboarding_aurora_active),
    STREAK_PENDING(WidgetLayout.STREAK, R.drawable.onboarding_streak, "Streak · Pending", R.drawable.onboarding_aurora_pending),
    STREAK_BROKEN(WidgetLayout.STREAK, R.drawable.onboarding_streak, "Streak · Broken", R.drawable.onboarding_aurora_broken),
    GOAL(WidgetLayout.WEEKLY_GOAL, R.drawable.onboarding_goal),
    PROFILE(WidgetLayout.PROFILE, R.drawable.onboarding_profile),
    INBOX(WidgetLayout.PR_INBOX, R.drawable.onboarding_inbox),
    GRAPH(WidgetLayout.GRAPH, R.drawable.onboarding_contribution_tiles),
    NUMBERS(WidgetLayout.NUMBERS, R.drawable.onboarding_contribution_tiles);

    fun next() = entries[(ordinal + 1) % entries.size]
}

@Composable
private fun WelcomeStep(onNext: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var widget by rememberSaveable { mutableStateOf(WelcomeWidget.CONTRIBUTIONS) }
    var elapsedMs by rememberSaveable { mutableStateOf(0L) }
    val previews by produceState<Map<WelcomeWidget, ImageBitmap>>(emptyMap(), context) {
        val inbox = ReviewInboxState("octocat", ReviewResults(1, listOf(
            ReviewRequest("Improve search ordering", "octocat/hello-world", "42",
                "https://github.com/octocat/hello-world/pull/42", "Show exact matches before partial results."),
        ), 0L))
        withContext(Dispatchers.Default) {
            for (slide in WelcomeWidget.entries) {
                val preview = slide.example?.let { BitmapFactory.decodeResource(context.resources, it) }
                    ?: WidgetRenderer.render(context, WidgetDesign(layout = slide.layout, opacity = 58),
                        SampleData.userData, null, 340f, 170f, dark = true, maxPixels = 120_000,
                        inbox = inbox.takeIf { slide == WelcomeWidget.INBOX })
                val image = preview.asImageBitmap()
                withContext(Dispatchers.Main) { value = value + (slide to image) }
            }
        }
    }
    val ready = previews.size == WelcomeWidget.entries.size
    val showcaseDuration = 7_000L
    val unlocked = elapsedMs >= showcaseDuration
    val secondsLeft = (showcaseDuration - elapsedMs + 999) / 1_000
    LaunchedEffect(lifecycle, ready) {
        if (!ready || unlocked) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val start = SystemClock.elapsedRealtime() - elapsedMs
            try {
                while (elapsedMs < showcaseDuration) {
                    val count = WelcomeWidget.entries.size
                    val index = (elapsedMs * count / showcaseDuration).toInt()
                    widget = WelcomeWidget.entries[index]
                    val nextSlide = ((index + 1) * showcaseDuration + count - 1) / count
                    val nextSecond = (elapsedMs / 1_000 + 1) * 1_000
                    val nextUpdate = minOf(nextSlide, nextSecond, showcaseDuration)
                    delay((start + nextUpdate - SystemClock.elapsedRealtime()).coerceAtLeast(1L))
                    elapsedMs = (SystemClock.elapsedRealtime() - start).coerceAtMost(showcaseDuration)
                }
            } finally {
                elapsedMs = (SystemClock.elapsedRealtime() - start).coerceAtMost(showcaseDuration)
            }
        }
    }
    val fade = tween<Float>(260, easing = LinearOutSlowInEasing)
    // The wallpaper is intentionally dark in either system theme.
    val foreground = Color(0xFFF3F8F5)
    val secondary = Color(0xFFC5D0CA)
    Box(Modifier.fillMaxSize().background(Color(0xFF080E0D))) {
        Crossfade(widget.art, modifier = Modifier.matchParentSize(), animationSpec = fade, label = "widget artwork") { art ->
            Image(
                painter = painterResource(art),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to Color(0xE5080E0D),
            .48f to Color(0x35080E0D),
            1f to Color(0xF0080E0D),
        )))
        StepPage(
            content = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(AppIcons.Octocat, null, Modifier.size(20.dp), tint = foreground)
                    Text("GH Widgets", style = MaterialTheme.typography.titleMedium, color = foreground)
                }
                Spacer(Modifier.height(24.dp))
                Text(
                    "Your GitHub. At a glance.",
                    style = MaterialTheme.typography.displaySmall,
                    fontFamily = numberFontFamily(context, NumberFont.SPACE_GROTESK),
                    color = foreground,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "See your contributions without opening GitHub.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = secondary,
                )
                Spacer(Modifier.height(20.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0x40101A18),
                    border = BorderStroke(1.dp, Color(0x438EB6A6)),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Crossfade(widget, animationSpec = fade, label = "widget example") { slide ->
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    val width = minOf(maxWidth, 340.dp)
                                    Box(Modifier.width(width).height(width / 2), contentAlignment = Alignment.Center) {
                                        previews[slide]?.let { bitmap ->
                                            Image(bitmap, "Example ${slide.label} widget", Modifier.fillMaxSize())
                                        }
                                    }
                                }
                                Text("${slide.label} · Example", style = MaterialTheme.typography.bodySmall, color = secondary)
                            }
                        }
                    }
                }
                TextButton(onClick = { widget = widget.next() }, enabled = unlocked) {
                    Text("Next widget")
                }
            },
            actions = {
                Button(
                    onClick = onNext,
                    enabled = unlocked,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFACDFB7),
                        contentColor = Color(0xFF132119),
                        disabledContainerColor = Color(0xFF303632),
                        disabledContentColor = Color(0xFFC5D0CA),
                    ),
                ) { Text(if (unlocked) "Get started" else "Get started · ${secondsLeft}s") }
                Spacer(Modifier.height(8.dp))
                Text("Just your GitHub username", style = MaterialTheme.typography.bodySmall,
                    color = secondary, textAlign = TextAlign.Center)
            },
        )
    }
}

// ------------------------------------------------------------------ step 2: username

@Composable
private fun UsernameStep(name: String, onNameChange: (String) -> Unit, onFound: (Lookup) -> Unit) {
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        // Wait for the slide-in to settle so the keyboard doesn't fight the animation.
        kotlinx.coroutines.delay(250)
        runCatching { focus.requestFocus() }
    }

    val submit: () -> Unit = submit@{
        if (loading) return@submit
        if (name.isBlank()) {
            error = "Type your GitHub username to continue."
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
                .onFailure { error = it.message ?: "Something went wrong. Please try again." }
        }
    }

    StepPage(
        content = {
            Spacer(Modifier.height(16.dp))
            Text(
                "Find your GitHub profile",
                style = MaterialTheme.typography.headlineMedium,
                color = AppTheme.colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "Enter a username or paste your GitHub profile link. We only need your public profile.",
                style = MaterialTheme.typography.bodyLarge,
                color = AppTheme.colors.textSecondary,
            )
            Spacer(Modifier.height(12.dp))
            ProfileLinkExample()
            Spacer(Modifier.height(28.dp))
            OutlinedTextField(
                value = name,
                onValueChange = {
                    onNameChange(it.replace("\n", ""))
                    error = null
                },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                singleLine = true,
                enabled = !loading,
                isError = error != null,
                textStyle = MaterialTheme.typography.titleLarge.copy(color = AppTheme.colors.textPrimary),
                label = { Text("GitHub username") },
                placeholder = {
                    Text("username", style = MaterialTheme.typography.titleLarge, color = AppTheme.colors.textSecondary)
                },
                prefix = {
                    Text("@", style = MaterialTheme.typography.titleLarge, color = AppTheme.colors.textSecondary)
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
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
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
            Spacer(Modifier.height(16.dp))
            Text(
                "No password or access token required.",
                style = MaterialTheme.typography.bodySmall,
                color = AppTheme.colors.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(16.dp))
        },
        actions = {
            PrimaryButton(
                if (loading) "Finding profile…" else "Find my profile",
                submit,
                modifier = Modifier.semantics { contentDescription = if (loading) "Finding GitHub profile" else "Find my profile" },
                loading = loading,
                enabled = name.isNotBlank(),
            )
        },
    )
}

/** A profile-link example that remains readable at large font sizes. */
@Composable
private fun ProfileLinkExample() {
    Text(
        "For example: github.com/username",
        style = MaterialTheme.typography.bodyMedium,
        color = AppTheme.colors.textSecondary,
    )
}

// ------------------------------------------------------------------ step 3: confirm

@Composable
private fun ConfirmStep(lookup: Lookup, changingAccount: Boolean, onNotMe: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val design by Repository.design.collectAsState()
    val hasWidget = remember { WidgetUpdater.hasWidgets(context) }
    var showHelp by remember { mutableStateOf(false) }

    val login = lookup.data.contributions.username
    val displayName = lookup.data.profile?.displayName ?: login
    val total = lookup.data.contributions.totalLastYear
    val totalText = NumberFormat.getIntegerInstance().format(total)

    fun finish() {
        Repository.signIn(lookup)
        onDone()
    }

    StepPage(
        content = {
            Spacer(Modifier.height(16.dp))
            Text(
                if (changingAccount || hasWidget) "Confirm your profile" else "Make it your home screen",
                style = MaterialTheme.typography.headlineMedium,
                color = AppTheme.colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                if (changingAccount || hasWidget) "Check that this is the profile you want to follow." else "Check your profile, then add your widget.",
                style = MaterialTheme.typography.bodyLarge,
                color = AppTheme.colors.textSecondary,
            )
            Spacer(Modifier.height(20.dp))
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = AppTheme.colors.card,
                border = BorderStroke(1.dp, AppTheme.colors.hairline),
            ) {
                Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(lookup.avatar, displayName, 56.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            displayName,
                            style = MaterialTheme.typography.titleLarge,
                            color = AppTheme.colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (displayName != login) {
                            Text(
                                "@$login",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppTheme.colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (total == 1) "1 contribution in the last year" else "$totalText contributions in the last year",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            WallpaperBackdrop {
                WidgetPreview(
                    design = design,
                    data = lookup.data,
                    avatar = lookup.avatar,
                    widthDp = 340f,
                    heightDp = 170f,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                when {
                    changingAccount -> "Your widget will switch to this account."
                    hasWidget -> "Your widget will show this graph right away."
                    else -> "This is how your widget will look. You can change its style later."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = AppTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
        },
        actions = {
            when {
                changingAccount -> {
                    PrimaryButton("Use this account", ::finish)
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton("Not me", onNotMe, Modifier.fillMaxWidth())
                }
                hasWidget -> {
                    PrimaryButton("Looks good", ::finish)
                    Spacer(Modifier.height(4.dp))
                    QuietButton("Not me, go back", onNotMe)
                }
                else -> {
                    PrimaryButton("Add to home screen", onClick = {
                        if (WidgetPinning.isSupported(context)) {
                            // Save first so the new widget shows this graph immediately.
                            Repository.signIn(lookup)
                            WidgetPinning.request(context)
                            onDone()
                        } else {
                            // Saving would close onboarding, so show the steps first.
                            showHelp = true
                        }
                    })
                    Spacer(Modifier.height(4.dp))
                    QuietButton("I'll add it later", ::finish, Modifier.fillMaxWidth())
                    QuietButton("Choose another profile", onNotMe, Modifier.fillMaxWidth())
                }
            }
        },
    )

    if (showHelp) {
        AddWidgetHelpSheet(onDismiss = {
            showHelp = false
            finish()
        })
    }
}

@Composable
private fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp)) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = AppTheme.colors.textSecondary, textAlign = TextAlign.Center)
    }
}
