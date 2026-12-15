package com.muhammadfadhil0.calories

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.muhammadfadhil0.calories.data.startOfDay
import com.muhammadfadhil0.calories.data.AnalysisRange
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.muhammadfadhil0.calories.data.ai.AiAccess
import com.muhammadfadhil0.calories.data.ai.aiAccessOf
import com.muhammadfadhil0.calories.data.ai.isSignedIn
import com.muhammadfadhil0.calories.data.ai.AiPlanRepository
import com.muhammadfadhil0.calories.data.ai.rememberAiPlanState
import com.muhammadfadhil0.calories.data.akun.AuthRepository
import com.muhammadfadhil0.calories.data.akun.GuestMigration
import com.muhammadfadhil0.calories.data.AUTH_HOST
import com.muhammadfadhil0.calories.data.AUTH_SCHEME
import com.muhammadfadhil0.calories.data.supabase
import com.muhammadfadhil0.calories.data.sync.SyncWorker
import com.muhammadfadhil0.calories.data.notifikasi.WeighInReminder
import com.muhammadfadhil0.calories.data.tubuh.seedDummyWeights
import com.muhammadfadhil0.calories.data.tubuh.rememberWeighInDue
import com.muhammadfadhil0.calories.data.tampilan.applyAppNightMode
import com.muhammadfadhil0.calories.data.tampilan.localizedContext
import com.muhammadfadhil0.calories.data.tampilan.rememberThemeSetting
import com.muhammadfadhil0.calories.data.tubuh.rememberOnboarded
import com.muhammadfadhil0.calories.data.update.UpdateChecker
import com.muhammadfadhil0.calories.data.update.clearDownloadedUpdates
import com.muhammadfadhil0.calories.ui.components.AppDestination
import com.muhammadfadhil0.calories.ui.components.AppLoader
import com.muhammadfadhil0.calories.ui.components.AppTourHost
import com.muhammadfadhil0.calories.ui.components.AuthActions
import com.muhammadfadhil0.calories.ui.components.GuestUploadSheet
import com.muhammadfadhil0.calories.ui.components.GuestUploadState
import com.muhammadfadhil0.calories.ui.components.LocalAuth
import com.muhammadfadhil0.calories.ui.components.ProActivatedDialog
import com.muhammadfadhil0.calories.ui.components.CaloriesBottomBar
import com.muhammadfadhil0.calories.ui.components.ManualMealSheet
import com.muhammadfadhil0.calories.ui.components.ScanBottomSheet
import com.muhammadfadhil0.calories.ui.widget.WidgetAction
import com.muhammadfadhil0.calories.ui.widget.WidgetLaunch
import com.muhammadfadhil0.calories.ui.widget.WidgetPreviews
import com.muhammadfadhil0.calories.ui.components.ScanTipsSheet
import com.muhammadfadhil0.calories.ui.components.UpdateSheet
import com.muhammadfadhil0.calories.ui.components.shouldShowScanTips
import com.muhammadfadhil0.calories.ui.pages.Analysis
import com.muhammadfadhil0.calories.ui.pages.EditMeal
import com.muhammadfadhil0.calories.ui.pages.ForgotPassword
import com.muhammadfadhil0.calories.ui.pages.Home
import com.muhammadfadhil0.calories.ui.pages.Login
import com.muhammadfadhil0.calories.ui.pages.Profile
import com.muhammadfadhil0.calories.ui.pages.SetPassword
import com.muhammadfadhil0.calories.ui.pages.Plan
import com.muhammadfadhil0.calories.ui.pages.Welcome
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import io.github.jan.supabase.auth.handleDeeplinks
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    // Below Android 13 the chosen language is applied here; newer versions do it themselves.
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(localizedContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Password-reset and confirmation links come back through the app's own scheme (PKCE).
        handleAuthIntent(intent)
        // A restored activity already handled its launch intent before it was recreated.
        if (savedInstanceState == null) WidgetLaunch.consumeIntent(intent)
        WidgetPreviews.publishIfNeeded(this)
        enableEdgeToEdge()
        setContent {
            val theme by rememberThemeSetting(this)
            val dark = when (theme) {
                "Dark" -> true
                "Light" -> false
                else -> isSystemInDarkTheme()
            }
            LaunchedEffect(theme) { applyAppNightMode(this@MainActivity, theme) }
            // Bar icons follow the app's theme, not the system's, so they stay readable when the two differ.
            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark }
                )
            }
            CaloriesTheme(darkTheme = dark, dynamicColor = false) {
                AppGate()
                // Above every screen, Login and Plan included: an old version may need updating before anything works.
                UpdateGate()
            }
        }
    }

    // The activity is singleTop-ish only through the launcher; the reset email can arrive while it's open.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAuthIntent(intent)
        WidgetLaunch.consumeIntent(intent)
    }

    /**
     * Marks a password-recovery link before the library exchanges its code, so the gate asks for a
     * new password. A normal sign-in link never sets the flag.
     */
    private fun handleAuthIntent(intent: Intent?) {
        val data = intent?.data ?: return
        // Only a link that actually carries a code can sign in; an expired link has error params.
        val exchangeable = data.getQueryParameter("code") != null &&
            data.getQueryParameter("error") == null && data.getQueryParameter("error_code") == null
        val recovery = data.scheme == AUTH_SCHEME && data.host == AUTH_HOST && exchangeable &&
            (data.getQueryParameter("type") == "recovery" || data.path?.trimEnd('/') == "/recovery")
        if (recovery) AuthRepository.setPasswordRecoveryPending(true, this)
        supabase.handleDeeplinks(intent)
    }
}

// Same scrims enableEdgeToEdge uses by default (its own constants are private).
private val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)

@Composable
private fun UpdateGate() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val offer by UpdateChecker.offer.collectAsState()
    LaunchedEffect(Unit) { clearDownloadedUpdates(context) }
    // Checks on every return to the app, not just a cold start (throttled inside autoCheck).
    LifecycleResumeEffect(Unit) {
        val job = scope.launch { UpdateChecker.autoCheck(context) }
        onPauseOrDispose { job.cancel() }
    }
    offer?.let { UpdateSheet(info = it, onDismiss = UpdateChecker::dismiss) }
}

// Full-screen pages drawn above the app when an AI feature needs an account or a plan.
private enum class AuthPage { Login, ForgotPassword, Plan }

/**
 * The app works without an account; only AI needs one (plus a Pro or BYOK plan). Login and Plan
 * open above the app on demand, so going back returns to the same screen. Each sign-in starts a
 * sync; a guest's first sign-in uploads what they recorded on this phone first.
 */
@Composable
private fun AppGate() {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val status by AuthRepository.status.collectAsState()
    val background = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
    // Set once this composition finishes the reset, so the gate doesn't keep asking for a password.
    var resetDone by remember { mutableStateOf(false) }
    var authPage by rememberSaveable { mutableStateOf<AuthPage?>(null) }
    // Email typed on Login, handed to the forgot-password page.
    var forgotEmail by rememberSaveable { mutableStateOf("") }
    // What the user tapped before being asked to sign in; runs once AI is ready. Not saved: after
    // the process is killed the user simply taps again.
    var pendingAi by remember { mutableStateOf<(() -> Unit)?>(null) }
    var upload by remember { mutableStateOf<GuestUploadState?>(null) }
    var showUploadSheet by remember { mutableStateOf(false) }
    val (plan, entitlement) = rememberAiPlanState().value
    val signedIn = status.isSignedIn()
    val access = aiAccessOf(signedIn, plan, entitlement)

    // The saved session is still loading; a blank screen avoids flashing Welcome.
    if (status == SessionStatus.Initializing) {
        Box(background)
        return
    }

    suspend fun uploadGuestData() {
        val withSheet = GuestMigration.pendingRows(context) > 0
        showUploadSheet = withSheet
        upload = GuestUploadState.Uploading(null)
        upload = try {
            GuestMigration.run(context) { upload = GuestUploadState.Uploading(it) }
            if (withSheet) GuestUploadState.Done else null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            showUploadSheet = true
            GuestUploadState.Error(e.message ?: resources.getString(R.string.error_generic))
        }
    }

    LaunchedEffect(Unit) { WeighInReminder.schedule(context) }
    if (signedIn) {
        LaunchedEffect(Unit) {
            // Outside this effect's scope, so the upload survives the recovery screen swapping in.
            if (GuestMigration.isPending(context)) scope.launch { uploadGuestData() } else SyncWorker.request(context)
            // Keeps the cached entitlement fresh, so an ended Pro sends AI features to the Plan page.
            runCatching { AiPlanRepository(context).refreshEntitlement() }
        }
    } else {
        LaunchedEffect(Unit) {
            // A new sign-out must be able to ask for the new password again.
            resetDone = false
            GuestMigration.markGuest(context)
        }
    }

    // Moves on once the account is ready: Login → Plan (if none chosen) → back to the app, then the
    // action that asked for sign-in. Waits until the upload sheet is closed.
    val uploadOpen = upload is GuestUploadState.Uploading || (showUploadSheet && upload != null)
    LaunchedEffect(signedIn, access, authPage, uploadOpen) {
        if (!signedIn || uploadOpen) return@LaunchedEffect
        when (authPage) {
            AuthPage.Login, AuthPage.ForgotPassword -> authPage = if (access == AiAccess.NEEDS_PLAN) AuthPage.Plan else null
            AuthPage.Plan -> if (access == AiAccess.READY) authPage = null
            null -> if (access == AiAccess.READY) pendingAi?.let { pendingAi = null; it() }
        }
    }

    val recovering = status is SessionStatus.Authenticated && !resetDone && AuthRepository.isPasswordRecoveryPending(context)
    if (recovering) {
        SetPassword(
            background,
            onDone = { resetDone = true },
            onCancel = { scope.launch { AuthRepository.cancelPasswordRecovery(context) } }
        )
        return
    }

    val auth = AuthActions(
        signedIn = signedIn,
        aiReady = access == AiAccess.READY,
        openLogin = { authPage = AuthPage.Login },
        requestAi = { action ->
            when (access) {
                AiAccess.READY -> action()
                AiAccess.GUEST -> { pendingAi = action; authPage = AuthPage.Login }
                AiAccess.NEEDS_PLAN -> { pendingAi = action; authPage = AuthPage.Plan }
            }
        }
    )
    CompositionLocalProvider(LocalAuth provides auth) {
        Box(Modifier.fillMaxSize()) {
            OnboardingGate(background, signedIn)
            AnimatedContent(
                targetState = authPage,
                // Login (and Plan) rise from the bottom over the app and sink back down when closed;
                // moving between them (Login → Plan) just fades. No size animation: the empty (null)
                // state would otherwise make the page grow out of a corner like a hero transition.
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    when {
                        initialState == null -> slideInVertically(tween(400, easing = FastOutSlowInEasing)) { it } togetherWith ExitTransition.None
                        targetState == null -> EnterTransition.None togetherWith slideOutVertically(tween(300, easing = FastOutLinearInEasing)) { it }
                        else -> fadeIn(tween(210, delayMillis = 90)) togetherWith fadeOut(tween(90))
                    }.using(null)
                },
                label = "authPage"
            ) { page ->
                if (page == null) return@AnimatedContent
                val close = { authPage = null; pendingAi = null }
                // Composed after the app's own handlers, so Back closes this page first.
                BackHandler { if (page == AuthPage.ForgotPassword) authPage = AuthPage.Login else close() }
                // Swallows taps so they don't reach the app underneath.
                Box(
                    Modifier
                        .fillMaxSize()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                ) {
                    when (page) {
                        AuthPage.Login -> Login(
                            background,
                            onForgotPassword = { forgotEmail = it; authPage = AuthPage.ForgotPassword },
                            onBack = close
                        )
                        AuthPage.ForgotPassword -> ForgotPassword(
                            background,
                            initialEmail = forgotEmail,
                            onBack = { authPage = AuthPage.Login }
                        )
                        AuthPage.Plan -> Plan(background, onBack = close)
                    }
                }
            }
        }
    }

    upload?.takeIf { showUploadSheet }?.let { state ->
        GuestUploadSheet(
            state = state,
            onRetry = { scope.launch { uploadGuestData() } },
            onClose = { showUploadSheet = false; upload = null }
        )
    }
    ProActivatedDialog()
}

private enum class Stage { Loading, Welcome, App }

// How long a new phone waits for the first profile pull before assuming the account is new (e.g. offline).
private const val ONBOARDED_WAIT_MS = 5_000L

/** Welcome until the body profile is filled in (on this phone for a guest, from the account once signed in), then the app. */
@Composable
private fun OnboardingGate(background: Modifier, signedIn: Boolean) {
    val onboarded by rememberOnboarded()
    val context = LocalContext.current
    var waitedTooLong by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(ONBOARDED_WAIT_MS); waitedTooLong = true }
    val stage = when (onboarded) {
        true -> Stage.App
        false -> Stage.Welcome
        // A guest has nothing to pull; a signed-in phone waits for the profile.
        null -> if (!signedIn || waitedTooLong) Stage.Welcome else Stage.Loading
    }
    AnimatedContent(
        targetState = stage,
        modifier = background,
        transitionSpec = {
            if (initialState == Stage.Welcome && targetState == Stage.App) {
                // Welcome clears to a plain (white) screen first, then Home fades in slowly.
                fadeIn(tween(600, delayMillis = 550)) togetherWith fadeOut(tween(150))
            } else {
                fadeIn(tween(210, delayMillis = 90)) togetherWith fadeOut(tween(90))
            }
        },
        label = "onboarding"
    ) { shown ->
        when (shown) {
            Stage.Loading -> Box(background, contentAlignment = Alignment.Center) { AppLoader() }
            Stage.Welcome -> Welcome(background)
            Stage.App -> {
                // TEMPORARY: sample weigh-ins for reviewing the weight chart; remove with DummyWeights.kt.
                LaunchedEffect(Unit) { seedDummyWeights(context) }
                CaloriesApp()
            }
        }
    }
}

// Full-screen pages shown instead of the tabs. Derived from saveable state, so it needs no Saver itself.
private sealed interface Page {
    data object Tabs : Page
    data class Analysis(val dayStart: Long) : Page
    data class EditMeal(val entryId: Long) : Page
}

@Composable
fun CaloriesApp() {
    val weighInDue = rememberWeighInDue()
    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.HOME) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var showScanTips by rememberSaveable { mutableStateOf(false) }
    var showScanSheet by rememberSaveable { mutableStateOf(false) }
    var showManualSheet by rememberSaveable { mutableStateOf(false) }
    // Reopens the manual sheet on its AI step after the user signed in for it.
    var manualWithAi by rememberSaveable { mutableStateOf(false) }
    val auth = LocalAuth.current
    var addMenuOpen by rememberSaveable { mutableStateOf(false) }
    // Day shown on the Analysis page; null means the page is closed. Not a tab, so it isn't in AppDestination.
    var analysisDate by rememberSaveable { mutableStateOf<Long?>(null) }
    // Tab Analysis opens on; the week widget asks for Week. Bumping the generation drops the page's saved state.
    var analysisRange by rememberSaveable { mutableStateOf(AnalysisRange.Day) }
    var analysisGeneration by rememberSaveable { mutableIntStateOf(0) }
    // Meal being edited; null means the Edit page is closed. Opened from Home's meal sheet.
    var editMealId by rememberSaveable { mutableStateOf<Long?>(null) }
    val page = editMealId?.let { Page.EditMeal(it) } ?: analysisDate?.let { Page.Analysis(it) } ?: Page.Tabs
    // Keeps each page's saved state (e.g. Home's selected date) while another page is on screen.
    val pageStates = rememberSaveableStateHolder()

    // Widget taps take the same paths as the app's own buttons (sign-in and "Before you scan" included).
    val widgetAction by WidgetLaunch.pending.collectAsState()
    LaunchedEffect(widgetAction) {
        val action = widgetAction ?: return@LaunchedEffect
        WidgetLaunch.clear()
        addMenuOpen = false
        when (action) {
            WidgetAction.SCAN -> auth.requestAi { if (shouldShowScanTips(context)) showScanTips = true else showScanSheet = true }
            WidgetAction.MANUAL -> showManualSheet = true
            WidgetAction.WEEK_ANALYSIS -> {
                editMealId = null
                // A fresh page state, so it opens on this week even if Analysis was left on another range or date.
                pageStates.removeState("analysis-$analysisGeneration")
                analysisGeneration++
                analysisRange = AnalysisRange.Week
                analysisDate = startOfDay(System.currentTimeMillis())
            }
        }
    }

    BackHandler(enabled = analysisDate != null) { analysisDate = null }
    BackHandler(enabled = addMenuOpen) { addMenuOpen = false }
    BackHandler(enabled = editMealId != null) { editMealId = null }

    // The first-run tour (only right after Welcome) spotlights parts of Home and the Add menu.
    AppTourHost(onAddMenuChange = { addMenuOpen = it }) {
        if (showScanTips) ScanTipsSheet(
            context = context,
            onContinue = { showScanTips = false; showScanSheet = true },
            onDismiss = { showScanTips = false }
        )
        if (showScanSheet) ScanBottomSheet(onDismiss = { showScanSheet = false })

        if (showManualSheet) ManualMealSheet(
            onDismiss = { showManualSheet = false; manualWithAi = false },
            startWithAi = manualWithAi,
            // The sheet sits above every page, so it closes while Login or Plan is open.
            onSignInForAi = {
                showManualSheet = false
                auth.requestAi { manualWithAi = true; showManualSheet = true }
            }
        )

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (page == Page.Tabs) CaloriesBottomBar(
                    selectedDestination = currentDestination,
                    onDestinationSelected = { currentDestination = it },
                    onScanClick = { auth.requestAi { if (shouldShowScanTips(context)) showScanTips = true else showScanSheet = true } },
                    onManualClick = { showManualSheet = true },
                    addMenuExpanded = addMenuOpen,
                    onAddMenuExpandedChange = { addMenuOpen = it },
                    badges = if (weighInDue) setOf(AppDestination.HOME) else emptySet()
                )
            }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize()) {
                // Shared axis (Y): Analysis and Edit rise from below and sink back down; the tabs fade behind them.
                AnimatedContent(
                    targetState = page,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        val opening = targetState != Page.Tabs
                        val dir = if (opening) 1 else -1
                        (fadeIn(tween(210, delayMillis = 90)) + slideInVertically(tween(300)) { dir * it / 8 })
                            .togetherWith(fadeOut(tween(90)) + slideOutVertically(tween(300)) { -dir * it / 8 })
                    },
                    label = "page"
                ) { shown ->
                    if (shown is Page.EditMeal) {
                        pageStates.SaveableStateProvider("edit") {
                            EditMeal(
                                entryId = shown.entryId,
                                onBack = { editMealId = null },
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                    .padding(innerPadding)
                            )
                        }
                    } else if (shown is Page.Analysis) {
                        pageStates.SaveableStateProvider("analysis-$analysisGeneration") {
                            Analysis(
                                dayStart = shown.dayStart,
                                initialRange = analysisRange,
                                onBack = { analysisDate = null },
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                    .padding(innerPadding)
                            )
                        }
                    } else pageStates.SaveableStateProvider(currentDestination.name) {
                        when (currentDestination) {
                            // Home runs behind the bottom bar so the sheet reaches the screen bottom; the Scan button draws above it.
                            AppDestination.HOME -> Home(
                                name = "Android",
                                modifier = Modifier.padding(top = innerPadding.calculateTopPadding()),
                                bottomPadding = innerPadding.calculateBottomPadding(),
                                onOpenAnalysis = { analysisRange = AnalysisRange.Day; analysisDate = it },
                                onEditMeal = { editMealId = it }
                            )

                            // Like Home, Profile scrolls behind the bar; it draws its own background so it also fills behind the status bar.
                            AppDestination.PROFILE -> Profile(
                                topPadding = innerPadding.calculateTopPadding(),
                                bottomPadding = innerPadding.calculateBottomPadding()
                            )
                        }
                    }
                }

                // Behind the bar while the Add menu is open: dims the page and closes the menu on a tap.
                AnimatedVisibility(visible = addMenuOpen, enter = fadeIn(), exit = fadeOut()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                addMenuOpen = false
                            }
                    )
                }
            }
        }
    }
}

@PreviewScreenSizes
@Composable
private fun CaloriesAppPreview() {
    CaloriesTheme(dynamicColor = false) {
        CaloriesApp()
    }
}
