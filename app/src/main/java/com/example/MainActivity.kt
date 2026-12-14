package com.example

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.analytics.AnalyticsRole
import com.example.analytics.MemoCareAnalytics
import com.example.data.AppDatabase
import com.example.data.ReminderRepository
import com.example.firebase.AppUpgradeConfig
import com.example.firebase.AppUpgradeDialog
import com.example.firebase.AppUpgradeManager
import com.example.firebase.CareCircleConstants
import com.example.firebase.CareCircleFirestoreRepository
import com.example.firebase.CaregiverAlertWorker
import com.example.firebase.FirestoreErrorHandler
import com.example.firebase.GoogleAuthHelper
import com.example.firebase.MemoCareMessagingService
import com.example.firebase.OperationType
import com.example.firebase.PatientHeartbeatWorker
import com.example.firebase.UserProfile
import com.example.ui.AuthScreen
import com.example.ui.CareViewModel
import com.example.ui.CaregiverShell
import com.example.ui.CaregiverViewModel
import com.example.ui.GuidedPermissionsScreen
import com.example.ui.HistoryScreen
import com.example.ui.ManualSetupScreen
import com.example.ui.MemoCareGuideScreen
import com.example.ui.OnboardingScreen
import com.example.ui.PatientInviteApprovalScreen
import com.example.ui.PremiumPaywallScreen
import com.example.ui.RoleSelectionScreen
import com.example.ui.RoutinesScreen
import com.example.ui.SettingsScreen
import com.example.ui.TodayScreen
import com.example.ui.UiFeedbackEvent
import com.example.ui.components.AutoFitCtaText
import com.example.ui.components.CtaTextTier
import com.example.ui.theme.MemoCareThemeMode
import com.example.ui.theme.MyApplicationTheme
import com.example.util.AlarmReadinessChecker
import com.example.util.InviteLinkHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

private enum class MainTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    TODAY("today", "Today", Icons.Rounded.Today),
    ROUTINES("routines", "Routines", Icons.Rounded.EventRepeat),
    LOG("log", "Log", Icons.Rounded.FactCheck),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings)
}

class MainActivity : ComponentActivity() {

    private val updateRequestCode = 9991
    private val pendingInviteCodeFlow = MutableStateFlow<String?>(null)
    private val openCaregiverAlertsFlow = MutableStateFlow(false)

    private fun checkForInAppUpdates() {
        try {
            val appUpdateManager = com.google.android.play.core.appupdate.AppUpdateManagerFactory.create(this)
            appUpdateManager.appUpdateInfo.addOnSuccessListener { appUpdateInfo ->
                if (appUpdateInfo.updateAvailability() ==
                    com.google.android.play.core.install.model.UpdateAvailability.UPDATE_AVAILABLE &&
                    appUpdateInfo.isUpdateTypeAllowed(com.google.android.play.core.install.model.AppUpdateType.IMMEDIATE)
                ) {
                    try {
                        appUpdateManager.startUpdateFlowForResult(
                            appUpdateInfo,
                            com.google.android.play.core.install.model.AppUpdateType.IMMEDIATE,
                            this,
                            updateRequestCode
                        )
                    } catch (e: Exception) {
                        Log.e("MainActivity", "Failed to start update flow", e)
                    }
                }
            }
        } catch (e: Exception) {
            Log.d("MainActivity", "In-app update check skipped: ${e.message}")
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureIncomingIntent(intent)
    }

    private fun captureIncomingIntent(incoming: Intent?) {
        if (incoming?.getBooleanExtra("open_caregiver_alerts", false) == true) {
            openCaregiverAlertsFlow.value = true
        }
        val codeFromLink = InviteLinkHelper.extractInviteCodeFromIntent(incoming)
        if (!codeFromLink.isNullOrBlank()) {
            InviteLinkHelper.savePendingInviteCode(applicationContext, codeFromLink)
            pendingInviteCodeFlow.value = codeFromLink
        }
    }

    override fun onResume() {
        super.onResume()
        try {
            val appUpdateManager = com.google.android.play.core.appupdate.AppUpdateManagerFactory.create(this)
            appUpdateManager.appUpdateInfo.addOnSuccessListener { appUpdateInfo ->
                if (appUpdateInfo.updateAvailability() ==
                    com.google.android.play.core.install.model.UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
                ) {
                    appUpdateManager.startUpdateFlowForResult(
                        appUpdateInfo,
                        com.google.android.play.core.install.model.AppUpdateType.IMMEDIATE,
                        this,
                        updateRequestCode
                    )
                }
            }
        } catch (_: Exception) {
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        checkForInAppUpdates()

        // Privacy-safe install & Day-14 retention analytics (zero PHI)
        MemoCareAnalytics.trackAppOpenAndRetention(applicationContext)

        // Capture deep link (`memocare://join?code=XXXXXX`) or previously saved invite code
        pendingInviteCodeFlow.value = InviteLinkHelper.getPendingInviteCode(applicationContext)
        captureIncomingIntent(intent)

        val db = AppDatabase.getDatabase(applicationContext)
        val repo = ReminderRepository(db.reminderDao(), applicationContext)
        val firestoreRepo = repo.firestoreRepo

        setContent {
            val authUser by remember { GoogleAuthHelper.authStateFlow() }
                .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
            val pendingInviteCode by pendingInviteCodeFlow.collectAsStateWithLifecycle()
            val openCaregiverAlerts by openCaregiverAlertsFlow.collectAsStateWithLifecycle()

            var themeMode by remember { mutableStateOf(repo.getThemeMode()) }
            var textSizePref by remember { mutableStateOf(repo.getPrefString("text_size", "Large")) }
            var upgradeConfig by remember { mutableStateOf<AppUpgradeConfig?>(null) }
            var dismissedOptionalVersion by remember { mutableIntStateOf(-1) }

            LaunchedEffect(Unit) {
                upgradeConfig = AppUpgradeManager.fetchUpgradeConfig(applicationContext)
                // One-time Play Install Referrer lookup for caregiver-first WhatsApp/SMS links
                val referrerCode = InviteLinkHelper.fetchInstallReferrerInviteCodeOnce(applicationContext)
                if (!referrerCode.isNullOrBlank() && pendingInviteCodeFlow.value.isNullOrBlank()) {
                    pendingInviteCodeFlow.value = referrerCode
                }
            }

            MyApplicationTheme(
                themeMode = themeMode,
                textSizePref = textSizePref
            ) {
                val activeUpgrade = upgradeConfig
                if (activeUpgrade != null &&
                    (activeUpgrade.isForceUpgrade || activeUpgrade.latestVersionCode != dismissedOptionalVersion)
                ) {
                    AppUpgradeDialog(
                        config = activeUpgrade,
                        onDismiss = { dismissedOptionalVersion = activeUpgrade.latestVersionCode }
                    )
                }
                val signedInUser = authUser
                if (signedInUser == null) {
                    LaunchedEffect(Unit) {
                        CaregiverAlertWorker.cancelPeriodicChecks(applicationContext)
                        PatientHeartbeatWorker.cancelPeriodicHeartbeat(applicationContext)
                    }
                    AuthScreen()
                } else {
                    val uid = signedInUser.uid
                    LaunchedEffect(uid) {
                        MemoCareMessagingService.syncCurrentToken(applicationContext, firestoreRepo)
                    }
                    key(uid) {
                        AuthenticatedMemoCareRoot(
                            uid = uid,
                            displayName = signedInUser.displayName
                                ?: signedInUser.email?.substringBefore("@")
                                ?: "MemoCare User",
                            openCaregiverAlerts = openCaregiverAlerts,
                            pendingInviteCode = pendingInviteCode,
                            onClearPendingInviteCode = {
                                InviteLinkHelper.clearPendingInviteCode(applicationContext)
                                pendingInviteCodeFlow.value = null
                            },
                            repo = repo,
                            firestoreRepo = firestoreRepo,
                            themeMode = themeMode,
                            textSizePref = textSizePref,
                            onThemeChanged = { newMode ->
                                themeMode = newMode
                                repo.editPrefs {
                                    putString("theme_mode", newMode.prefValue)
                                    putBoolean("contrast_mode", newMode == MemoCareThemeMode.HIGH_CONTRAST)
                                }
                            },
                            onTextSizeChanged = { newSize ->
                                textSizePref = newSize
                                repo.editPrefs { putString("text_size", newSize) }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedMemoCareRoot(
    uid: String,
    displayName: String,
    openCaregiverAlerts: Boolean,
    pendingInviteCode: String?,
    onClearPendingInviteCode: () -> Unit,
    repo: ReminderRepository,
    firestoreRepo: CareCircleFirestoreRepository,
    themeMode: MemoCareThemeMode,
    textSizePref: String,
    onThemeChanged: (MemoCareThemeMode) -> Unit,
    onTextSizeChanged: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var profileLoaded by remember(uid) { mutableStateOf(false) }
    var userProfile by remember(uid) { mutableStateOf<UserProfile?>(null) }
    var roleBusy by remember(uid) { mutableStateOf(false) }
    var roleError by remember(uid) { mutableStateOf<String?>(null) }

    LaunchedEffect(uid) {
        val ensured = firestoreRepo.ensureUserProfile(preferredDisplayName = displayName)
        ensured.onSuccess {
            userProfile = it
            profileLoaded = true
        }.onFailure { err ->
            roleError = FirestoreErrorHandler.friendlyMessage(err)
            profileLoaded = true
        }

        firestoreRepo.observeUserProfile(uid)
            .catch { err ->
                val fsEx = FirestoreErrorHandler.extractFirestoreException(err)
                if (err is CancellationException && fsEx == null) throw err
                roleError = FirestoreErrorHandler.handleFirestoreError(err, OperationType.GET, "users/$uid")
            }
            .collect { profile ->
                if (profile != null) {
                    userProfile = profile
                    profileLoaded = true
                }
            }
    }

    val currentRole = userProfile?.role ?: CareCircleConstants.ROLE_UNSET

    if (!profileLoaded) {
        Scaffold(containerColor = MaterialTheme.colorScheme.background) { pad ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator()
                    Text("Loading your Care Circle...", style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        return
    }

    when (currentRole) {
        CareCircleConstants.ROLE_UNSET -> {
            RoleSelectionScreen(
                displayName = userProfile?.displayName?.ifBlank { displayName } ?: displayName,
                isBusy = roleBusy,
                errorMessage = roleError,
                pendingInviteCode = pendingInviteCode,
                onSelectPatient = {
                    scope.launch {
                        roleBusy = true
                        roleError = null
                        val res = firestoreRepo.updateUserRole(CareCircleConstants.ROLE_PATIENT, uid)
                        roleBusy = false
                        res.onSuccess {
                            MemoCareAnalytics.trackRoleChosen(
                                context = context,
                                role = AnalyticsRole.PATIENT,
                                viaInvite = !pendingInviteCode.isNullOrBlank()
                            )
                        }.onFailure { roleError = FirestoreErrorHandler.friendlyMessage(it) }
                    }
                },
                onSelectCaregiver = {
                    scope.launch {
                        roleBusy = true
                        roleError = null
                        val res = firestoreRepo.updateUserRole(CareCircleConstants.ROLE_CAREGIVER)
                        roleBusy = false
                        res.onSuccess {
                            MemoCareAnalytics.trackRoleChosen(
                                context = context,
                                role = AnalyticsRole.CAREGIVER,
                                viaInvite = !pendingInviteCode.isNullOrBlank()
                            )
                        }.onFailure { roleError = FirestoreErrorHandler.friendlyMessage(it) }
                    }
                },
                onSignOut = {
                    scope.launch {
                        MemoCareMessagingService.clearCurrentToken(context, firestoreRepo)
                        GoogleAuthHelper.signOutSafely(context) {
                            CaregiverAlertWorker.cancelPeriodicChecks(context)
                        }
                    }
                }
            )
        }

        CareCircleConstants.ROLE_CAREGIVER -> {
            val bgAlertsEnabled = userProfile?.backgroundAlertsEnabled ?: true
            LaunchedEffect(uid, bgAlertsEnabled) {
                PatientHeartbeatWorker.cancelPeriodicHeartbeat(context.applicationContext)
                if (bgAlertsEnabled) {
                    CaregiverAlertWorker.schedulePeriodicChecks(context.applicationContext)
                } else {
                    CaregiverAlertWorker.cancelPeriodicChecks(context.applicationContext)
                }
            }

            val caregiverViewModel: CaregiverViewModel = viewModel(
                key = "caregiver_$uid",
                factory = object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        return CaregiverViewModel(context.applicationContext, uid, firestoreRepo) as T
                    }
                }
            )

            CaregiverShell(
                viewModel = caregiverViewModel,
                initialOpenAlerts = openCaregiverAlerts,
                themeMode = themeMode,
                textSizePref = textSizePref,
                backgroundAlertsEnabled = bgAlertsEnabled,
                onThemeModeChange = onThemeChanged,
                onTextSizeChange = onTextSizeChanged,
                onToggleBackgroundAlerts = { enabled ->
                    scope.launch {
                        firestoreRepo.updateUserPreferences(backgroundAlertsEnabled = enabled)
                    }
                },
                onSwitchToPatientMode = {
                    scope.launch {
                        CaregiverAlertWorker.cancelPeriodicChecks(context.applicationContext)
                        firestoreRepo.updateUserRole(CareCircleConstants.ROLE_PATIENT, uid)
                    }
                },
                onSignOut = {
                    scope.launch {
                        MemoCareMessagingService.clearCurrentToken(context, firestoreRepo)
                        GoogleAuthHelper.signOutSafely(context) {
                            CaregiverAlertWorker.cancelPeriodicChecks(context)
                        }
                    }
                }
            )
        }

        else -> {
            // Patient Mode
            LaunchedEffect(uid) {
                CaregiverAlertWorker.cancelPeriodicChecks(context.applicationContext)
                PatientHeartbeatWorker.schedulePeriodicHeartbeat(context.applicationContext)
            }

            val careViewModel: CareViewModel = viewModel(
                key = "patient_$uid",
                factory = CareViewModel.factory(repo, context.applicationContext)
            )
            val prefs by careViewModel.prefsState.collectAsStateWithLifecycle()
            val allReminders by careViewModel.allReminders.collectAsStateWithLifecycle()
            val pendingDraftInvite by careViewModel.pendingDraftInvite.collectAsStateWithLifecycle()
            val careCircleBusy by careViewModel.careCircleBusy.collectAsStateWithLifecycle()
            val inviteLookupError by careViewModel.inviteLookupError.collectAsStateWithLifecycle()
            val lifecycleOwner = LocalLifecycleOwner.current

            LaunchedEffect(prefs.themeMode) { onThemeChanged(prefs.themeMode) }
            LaunchedEffect(prefs.textSize) { onTextSizeChanged(prefs.textSize) }
            LaunchedEffect(uid) { careViewModel.bindPatientCloudSync(uid) }

            // Automatically look up caregiver-first invite links captured via Play Store / Deep Link
            LaunchedEffect(pendingInviteCode) {
                if (!pendingInviteCode.isNullOrBlank()) {
                    careViewModel.lookupCaregiverDraftInvite(pendingInviteCode)
                }
            }

            DisposableEffect(lifecycleOwner, careViewModel) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        careViewModel.onAppForegrounded()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            // Show Patient Invite Approval screen whenever a caregiver-first invite is loaded
            val activeInvite = pendingDraftInvite
            if (activeInvite != null) {
                PatientInviteApprovalScreen(
                    invite = activeInvite,
                    defaultPatientName = prefs.userName.ifBlank { displayName },
                    isBusy = careCircleBusy,
                    errorMessage = inviteLookupError,
                    onApprove = { chosenName, approvedDrafts ->
                        careViewModel.approveCaregiverDraftInvite(
                            invite = activeInvite,
                            approvedDrafts = approvedDrafts,
                            patientName = chosenName,
                            onApproved = {
                                onClearPendingInviteCode()
                                careViewModel.completeOnboarding()
                            }
                        )
                    },
                    onDecline = {
                        onClearPendingInviteCode()
                        careViewModel.clearPendingDraftInvite()
                    }
                )
                return
            }

            // Preserve existing users: never re-force onboarding if reminders already exist
            val effectiveOnboardingComplete = prefs.onboardingComplete || allReminders.isNotEmpty()

            MemoCareAppShell(
                viewModel = careViewModel,
                onboardingComplete = effectiveOnboardingComplete,
                onSwitchToCaregiverMode = {
                    scope.launch {
                        careViewModel.detachCloudSync()
                        firestoreRepo.updateUserRole(CareCircleConstants.ROLE_CAREGIVER)
                    }
                },
                onSignOut = {
                    scope.launch {
                        MemoCareMessagingService.clearCurrentToken(context, firestoreRepo)
                        GoogleAuthHelper.signOutSafely(context) {
                            careViewModel.detachCloudSync()
                            CaregiverAlertWorker.cancelPeriodicChecks(context.applicationContext)
                            PatientHeartbeatWorker.cancelPeriodicHeartbeat(context.applicationContext)
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun MemoCareAppShell(
    viewModel: CareViewModel,
    onboardingComplete: Boolean,
    onSwitchToCaregiverMode: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val startDestination = remember {
        if (onboardingComplete) MainTab.TODAY.route else "onboarding"
    }

    val topLevelRoutes = remember { MainTab.entries.map { it.route }.toSet() }
    val showNavigationChrome = currentRoute in topLevelRoutes

    // Centralized snackbar with Undo support
    LaunchedEffect(viewModel) {
        viewModel.feedback.collect { event ->
            snackbarHostState.currentSnackbarData?.dismiss()
            when (event) {
                is UiFeedbackEvent.ActionWithUndo -> {
                    val result = snackbarHostState.showSnackbar(
                        message = event.snapshot.actionLabel,
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoReminderAction(event.snapshot)
                    }
                }
                is UiFeedbackEvent.ShiftWithUndo -> {
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoMealShift(event.snapshot)
                    }
                }
                is UiFeedbackEvent.Message -> {
                    snackbarHostState.showSnackbar(
                        message = event.text,
                        duration = SnackbarDuration.Short
                    )
                }
            }
        }
    }

    fun navigateToTab(tab: MainTab) {
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 700.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                if (currentRoute == MainTab.TODAY.route) {
                    ExtendedFloatingActionButton(
                        onClick = { navController.navigate("manual_setup") },
                        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        text = { AutoFitCtaText(text = "Add", tier = CtaTextTier.PRIMARY) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.testTag("today_fab_add")
                    )
                }
            },
            bottomBar = {
                if (showNavigationChrome && !useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { AutoFitCtaText(text = tab.label, tier = CtaTextTier.COMPACT) },
                                modifier = Modifier.testTag("nav_tab_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize()) {
                if (showNavigationChrome && useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.statusBarsPadding()
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        MainTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { AutoFitCtaText(text = tab.label, tier = CtaTextTier.COMPACT) },
                                modifier = Modifier.testTag("rail_tab_${tab.route}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(
                            top = if (showNavigationChrome) innerPadding.calculateTopPadding() else 0.dp,
                            bottom = if (showNavigationChrome) innerPadding.calculateBottomPadding() else 0.dp
                        )
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = startDestination
                    ) {
                        composable("onboarding") {
                            OnboardingScreen(
                                viewModel = viewModel,
                                onOpenInviteCode = { code ->
                                    viewModel.lookupCaregiverDraftInvite(code)
                                },
                                onComplete = {
                                    navController.navigate(MainTab.TODAY.route) {
                                        popUpTo("onboarding") { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable("guided_permissions") {
                            GuidedPermissionsScreen(
                                isStandalone = true,
                                finishButtonLabel = "Done — Back to Today",
                                onFinish = { navController.popBackStack() },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(MainTab.TODAY.route) {
                            TodayScreen(
                                viewModel = viewModel,
                                onOpenRoutines = { navigateToTab(MainTab.ROUTINES) },
                                onOpenSettings = { navigateToTab(MainTab.SETTINGS) },
                                onOpenGuidedPermissions = { navController.navigate("guided_permissions") },
                                onAddReminder = { navController.navigate("manual_setup") },
                                onEditReminder = { id -> navController.navigate("manual_setup?editingId=$id") }
                            )
                        }

                        composable(MainTab.ROUTINES.route) {
                            RoutinesScreen(
                                viewModel = viewModel,
                                onAddReminder = { navController.navigate("manual_setup") },
                                onAddFollowUpStep = { parentId ->
                                    navController.navigate("manual_setup?parentId=$parentId")
                                },
                                onEditReminder = { id -> navController.navigate("manual_setup?editingId=$id") },
                                onOpenGuide = { navController.navigate("user_guide") }
                            )
                        }

                        composable(MainTab.LOG.route) {
                            HistoryScreen(viewModel = viewModel)
                        }

                        composable(MainTab.SETTINGS.route) {
                            SettingsScreen(
                                viewModel = viewModel,
                                onOpenGuide = { navController.navigate("user_guide") },
                                onOpenPaywall = { navController.navigate("paywall") },
                                onOpenGuidedPermissions = { navController.navigate("guided_permissions") },
                                onSwitchToCaregiverMode = onSwitchToCaregiverMode,
                                onSignOut = onSignOut
                            )
                        }

                        composable(
                            route = "manual_setup?editingId={editingId}&parentId={parentId}",
                            arguments = listOf(
                                navArgument("editingId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                },
                                navArgument("parentId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { entry ->
                            val editingId = entry.arguments?.getString("editingId")?.toIntOrNull()
                            val parentId = entry.arguments?.getString("parentId")?.toIntOrNull()
                            ManualSetupScreen(
                                viewModel = viewModel,
                                editingId = editingId,
                                preselectedParentId = parentId,
                                onSaved = {
                                    navController.popBackStack()
                                    if (AlarmReadinessChecker.check(context).hasCriticalRisk) {
                                        navController.navigate("guided_permissions")
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable("user_guide") {
                            MemoCareGuideScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable("paywall") {
                            PremiumPaywallScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
