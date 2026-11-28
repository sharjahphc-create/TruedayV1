package com.elisha.trueday.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.elisha.trueday.app.data.security.BiometricAuthHelper
import com.elisha.trueday.app.data.security.BiometricAvailability
import com.elisha.trueday.app.ui.components.ApplyTemplateBottomSheet
import com.elisha.trueday.app.ui.components.BalanceMyDayBottomSheet
import com.elisha.trueday.app.ui.components.DeferredReflectionDialog
import com.elisha.trueday.app.ui.components.ImportErrorDialog
import com.elisha.trueday.app.ui.components.OneInOneOutBottomSheet
import com.elisha.trueday.app.ui.components.SaveTemplateDialog
import com.elisha.trueday.app.ui.components.TaskEditorSheet
import com.elisha.trueday.app.ui.navigation.InboxRoute
import com.elisha.trueday.app.ui.navigation.SettingsRoute
import com.elisha.trueday.app.ui.navigation.TodayRoute
import com.elisha.trueday.app.ui.screens.InboxScreen
import com.elisha.trueday.app.ui.screens.LockScreen
import com.elisha.trueday.app.ui.screens.OnboardingScreen
import com.elisha.trueday.app.ui.screens.SettingsScreen
import com.elisha.trueday.app.ui.screens.TodayScreen
import com.elisha.trueday.app.ui.theme.TrueDayTheme
import com.elisha.trueday.app.ui.viewmodel.TrueDayViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TrueDayRoot(activity = this)
        }
    }
}

private data class NavDestinationItem(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
private fun TrueDayRoot(
    activity: FragmentActivity,
    viewModel: TrueDayViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    // Privacy lock gate (persists unlocked state across screen rotations via rememberSaveable)
    var isUnlocked by rememberSaveable { mutableStateOf(false) }
    var lockError by remember { mutableStateOf<String?>(null) }
    var hasAutoPromptedCurrentLock by remember { mutableStateOf(false) }
    var suppressNextBackgroundLock by remember { mutableStateOf(false) }
    var biometricAvailability by remember {
        mutableStateOf(BiometricAuthHelper.checkAvailability(activity))
    }

    val triggerBiometricUnlock: () -> Unit = {
        lockError = null
        suppressNextBackgroundLock = true
        BiometricAuthHelper.authenticate(
            activity = activity,
            title = "Unlock TrueDay",
            subtitle = "Confirm your identity to view your day.",
            onSuccess = {
                suppressNextBackgroundLock = false
                isUnlocked = true
                lockError = null
            },
            onError = { message ->
                suppressNextBackgroundLock = false
                lockError = message
            },
            onCancel = {
                suppressNextBackgroundLock = false
                lockError = "Tap Unlock to try again."
            }
        )
    }

    // Re-lock cleanly whenever the app goes to background (excluding system prompts & SAF pickers)
    DisposableEffect(lifecycleOwner, uiState.settings.biometricLockEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (uiState.settings.biometricLockEnabled && isUnlocked && !suppressNextBackgroundLock) {
                        isUnlocked = false
                        hasAutoPromptedCurrentLock = false
                        lockError = null
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    biometricAvailability = BiometricAuthHelper.checkAvailability(activity)
                    suppressNextBackgroundLock = false
                    viewModel.refreshTodayIfNeeded()
                    viewModel.rescheduleAllReminders()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Refresh logical "Today" and reminders immediately if the OS clock, date, or time zone changes while open
    DisposableEffect(activity) {
        val timeReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                viewModel.refreshTodayIfNeeded()
                viewModel.rescheduleAllReminders()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }
        ContextCompat.registerReceiver(
            activity,
            timeReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            runCatching { activity.unregisterReceiver(timeReceiver) }
        }
    }

    // Wait for DataStore to finish loading before resolving lock state (prevents race condition!)
    LaunchedEffect(uiState.isSettingsLoaded, uiState.settings.biometricLockEnabled, isUnlocked) {
        if (!uiState.isSettingsLoaded) return@LaunchedEffect

        if (!uiState.settings.biometricLockEnabled) {
            isUnlocked = true
            hasAutoPromptedCurrentLock = false
            lockError = null
        } else if (!isUnlocked && !hasAutoPromptedCurrentLock) {
            val avail = BiometricAuthHelper.checkAvailability(activity)
            biometricAvailability = avail
            if (avail == BiometricAvailability.AVAILABLE) {
                hasAutoPromptedCurrentLock = true
                triggerBiometricUnlock()
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { event ->
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = event.actionLabel,
                duration = if (event.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                event.onAction?.invoke()
            }
        }
    }

    TrueDayTheme(themeMode = uiState.settings.themeMode) {
        // Blank monochrome surface while DataStore loads (~5-15ms) so locked content never flashes
        if (!uiState.isSettingsLoaded) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Box(modifier = Modifier.fillMaxSize())
            }
            return@TrueDayTheme
        }

        if (uiState.settings.biometricLockEnabled && !isUnlocked) {
            LockScreen(
                canUseBiometrics = biometricAvailability == BiometricAvailability.AVAILABLE,
                hasAppPin = uiState.settings.hasAppPin,
                errorMessage = lockError,
                onBiometricUnlockClick = triggerBiometricUnlock,
                onVerifyAppPin = { enteredPin ->
                    val valid = BiometricAuthHelper.verifyPin(
                        pin = enteredPin,
                        expectedHash = uiState.settings.appPinHash,
                        salt = uiState.settings.appPinSalt
                    )
                    if (valid) {
                        isUnlocked = true
                        lockError = null
                    }
                    valid
                },
                onOpenSecuritySettings = {
                    suppressNextBackgroundLock = true
                    BiometricAuthHelper.openDeviceSecuritySettings(activity)
                }
            )
            return@TrueDayTheme
        }

        if (uiState.showOnboarding) {
            OnboardingScreen(
                todayDate = uiState.todayDate,
                initialAvailableMinutes = uiState.settings.availableMinutesFor(uiState.todayDate),
                isReplay = uiState.isReplayingOnboarding,
                onSkip = viewModel::skipOnboarding,
                onFinish = viewModel::finishOnboarding
            )
            return@TrueDayTheme
        }

        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = backStackEntry?.destination

        val destinations = remember {
            listOf(
                NavDestinationItem(
                    route = TodayRoute,
                    labelRes = R.string.nav_today,
                    selectedIcon = Icons.Filled.Today,
                    unselectedIcon = Icons.Outlined.Today,
                    testTag = "nav_today"
                ),
                NavDestinationItem(
                    route = InboxRoute,
                    labelRes = R.string.nav_inbox,
                    selectedIcon = Icons.Filled.Inbox,
                    unselectedIcon = Icons.Outlined.Inbox,
                    testTag = "nav_inbox"
                ),
                NavDestinationItem(
                    route = SettingsRoute,
                    labelRes = R.string.nav_settings,
                    selectedIcon = Icons.Filled.Settings,
                    unselectedIcon = Icons.Outlined.Settings,
                    testTag = "nav_settings"
                )
            )
        }

        val navigateToTab: (Any) -> Unit = { route ->
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 840.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavigationRail) {
                        androidx.compose.foundation.layout.Column {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outline
                            )
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                destinations.forEach { dest ->
                                    val selected = currentDestination?.hasRoute(dest.route::class) == true
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateToTab(dest.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = null
                                            )
                                        },
                                        label = { Text(stringResource(dest.labelRes)) },
                                        modifier = Modifier.testTag(dest.testTag)
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavigationRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            destinations.forEach { dest ->
                                val selected = currentDestination?.hasRoute(dest.route::class) == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = null
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                        VerticalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }

                    NavHost(
                        navController = navController,
                        startDestination = TodayRoute,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable<TodayRoute> {
                            TodayScreen(
                                uiState = uiState,
                                onSelectDate = viewModel::selectDate,
                                onJumpToToday = viewModel::jumpToToday,
                                onDecrementHours = { viewModel.adjustAvailableMinutes(-30) },
                                onIncrementHours = { viewModel.adjustAvailableMinutes(30) },
                                onToggleRealityTax = viewModel::toggleRealityTax,
                                onToggleRoughDayMode = viewModel::toggleRoughDayMode,
                                onBalanceMyDay = viewModel::openBalanceMyDaySheet,
                                onMoveAllUnfinishedToTomorrow = viewModel::moveAllUnfinishedToTomorrow,
                                onClearCompleted = viewModel::clearCompletedForSelectedDay,
                                onSaveTemplate = viewModel::openSaveTemplateDialog,
                                onApplyTemplate = viewModel::openApplyTemplateSheet,
                                onQuickAdd = viewModel::submitQuickAdd,
                                onOpenFullEditor = { viewModel.openNewItemEditor(uiState.selectedDate) },
                                onEditItem = { viewModel.openEditItemEditor(it) },
                                onToggleComplete = viewModel::toggleComplete,
                                onDeferToTomorrow = viewModel::deferItemToTomorrow,
                                onTogglePin = viewModel::togglePinTop3,
                                onClearSampleItems = viewModel::clearSampleItems,
                                onDismissQuickAddHint = viewModel::dismissQuickAddHint,
                                onNotificationPermissionDenied = {
                                    viewModel.notifyMessage(
                                        "Notification permission denied — item saved without alert."
                                    )
                                },
                                onNotifyMessage = viewModel::notifyMessage,
                                onBeforeExternalActivity = { suppressNextBackgroundLock = true }
                            )
                        }

                        composable<InboxRoute> {
                            InboxScreen(
                                uiState = uiState,
                                onQuickAddToInbox = viewModel::submitQuickAdd,
                                onOpenFullEditor = { viewModel.openNewItemEditor(null) },
                                onMoveToToday = viewModel::moveItemToToday,
                                onScheduleToDate = viewModel::scheduleItemToDate,
                                onUpdateDuration = viewModel::updateItemDuration,
                                onEditItem = { viewModel.openEditItemEditor(it) },
                                onApplyTemplate = viewModel::applyTemplateToToday,
                                onDeleteTemplate = viewModel::deleteTemplate,
                                onSaveTodayAsTemplate = viewModel::openSaveTemplateDialog,
                                onDismissQuickAddHint = viewModel::dismissQuickAddHint,
                                onNotificationPermissionDenied = {
                                    viewModel.notifyMessage(
                                        "Notification permission denied — item saved without alert."
                                    )
                                },
                                onNotifyMessage = viewModel::notifyMessage,
                                onBeforeExternalActivity = { suppressNextBackgroundLock = true }
                            )
                        }

                        composable<SettingsRoute> {
                            SettingsScreen(
                                uiState = uiState,
                                onAdjustHoursForDay = viewModel::adjustAvailableMinutesForDay,
                                onCopyMondayToWeekdays = viewModel::copyMondayToAllWeekdays,
                                onAdjustDayStartHour = viewModel::adjustDayStartHour,
                                onToggleRealityTax = viewModel::toggleRealityTax,
                                onToggleRoughDayMode = viewModel::toggleRoughDayMode,
                                onSelectThemeMode = viewModel::setThemeMode,
                                onRequestEnableBiometricLock = {
                                    val avail = BiometricAuthHelper.checkAvailability(activity)
                                    biometricAvailability = avail
                                    if (avail == BiometricAvailability.AVAILABLE) {
                                        suppressNextBackgroundLock = true
                                        BiometricAuthHelper.authenticate(
                                            activity = activity,
                                            title = "Enable Privacy Lock",
                                            subtitle = "Verify with biometrics or device PIN to turn on lock.",
                                            onSuccess = {
                                                suppressNextBackgroundLock = false
                                                isUnlocked = true
                                                viewModel.setBiometricLockEnabled(true)
                                            },
                                            onError = { msg ->
                                                suppressNextBackgroundLock = false
                                                viewModel.notifyMessage(msg)
                                            },
                                            onCancel = {
                                                suppressNextBackgroundLock = false
                                                viewModel.notifyMessage("Privacy lock was not enabled.")
                                            }
                                        )
                                    } else if (uiState.settings.hasAppPin) {
                                        isUnlocked = true
                                        viewModel.setBiometricLockEnabled(true)
                                    }
                                },
                                onRequestDisableBiometricLock = {
                                    val avail = BiometricAuthHelper.checkAvailability(activity)
                                    if (avail == BiometricAvailability.AVAILABLE) {
                                        suppressNextBackgroundLock = true
                                        BiometricAuthHelper.authenticate(
                                            activity = activity,
                                            title = "Disable Privacy Lock",
                                            subtitle = "Confirm your identity to turn off lock.",
                                            onSuccess = {
                                                suppressNextBackgroundLock = false
                                                viewModel.setBiometricLockEnabled(false)
                                            },
                                            onError = { msg ->
                                                suppressNextBackgroundLock = false
                                                viewModel.notifyMessage(msg)
                                            },
                                            onCancel = {
                                                suppressNextBackgroundLock = false
                                            }
                                        )
                                    } else {
                                        viewModel.setBiometricLockEnabled(false)
                                    }
                                },
                                onSaveAppPinAndEnableLock = { pin ->
                                    isUnlocked = true
                                    viewModel.saveAppPinAndEnableLock(pin)
                                },
                                onClearAppPin = viewModel::clearAppPin,
                                onLockNow = {
                                    lockError = null
                                    hasAutoPromptedCurrentLock = false
                                    isUnlocked = false
                                },
                                onBeforeExternalActivity = {
                                    suppressNextBackgroundLock = true
                                },
                                onExportJson = viewModel::exportJsonBackup,
                                onImportJson = viewModel::importJsonBackup,
                                onExportPdf = viewModel::exportPrintablePdf,
                                onReplayOnboarding = viewModel::replayOnboardingFromSettings,
                                onNotifyMessage = viewModel::notifyMessage
                            )
                        }
                    }
                }
            }
        }

        // --- Global Modals & Guardrail Sheets ---

        uiState.editorSheet?.let { editor ->
            TaskEditorSheet(
                initialItem = editor.item,
                isNew = editor.isNew,
                todayDate = uiState.todayDate,
                currentLocalTimeProvider = viewModel::currentLocalTime,
                onDismiss = viewModel::dismissEditorSheet,
                onSave = { edited -> viewModel.saveFromEditor(edited, editor.isNew) },
                onDelete = viewModel::deleteItem,
                onMoveToTomorrow = { item ->
                    viewModel.dismissEditorSheet()
                    viewModel.deferItemToTomorrow(item)
                },
                onNotificationPermissionDenied = {
                    viewModel.notifyMessage(
                        "Notification permission denied — reminder saved locally without alert."
                    )
                },
                onNotifyMessage = viewModel::notifyMessage,
                onBeforeExternalActivity = { suppressNextBackgroundLock = true }
            )
        }

        uiState.oneInOneOut?.let { prompt ->
            OneInOneOutBottomSheet(
                prompt = prompt,
                onSwapExisting = viewModel::resolveOneInOneOutSwap,
                onKeepBothAnyway = viewModel::resolveOneInOneOutKeepBoth,
                onDismiss = viewModel::dismissOneInOneOut
            )
        }

        uiState.balanceSuggestions?.let { suggestions ->
            BalanceMyDayBottomSheet(
                suggestions = suggestions,
                onConfirm = viewModel::confirmBalanceMyDay,
                onDismiss = viewModel::dismissBalanceMyDaySheet
            )
        }

        uiState.deferredReflectionItem?.let { item ->
            DeferredReflectionDialog(
                item = item,
                onBreakDown = { viewModel.breakDownDeferredItem(item) },
                onKeep = viewModel::dismissDeferredReflection,
                onDelete = { viewModel.deleteItem(item) }
            )
        }

        if (uiState.showSaveTemplateDialog) {
            SaveTemplateDialog(
                activeItemCount = uiState.todayItems.count { !it.isCompleted && !it.isSample },
                onConfirm = viewModel::saveCurrentDayAsTemplate,
                onDismiss = viewModel::dismissSaveTemplateDialog
            )
        }

        if (uiState.showApplyTemplateSheet) {
            ApplyTemplateBottomSheet(
                templates = uiState.templates,
                onApply = viewModel::applyTemplateToToday,
                onDelete = viewModel::deleteTemplate,
                onDismiss = viewModel::dismissApplyTemplateSheet
            )
        }

        uiState.importErrorDialog?.let { errorMsg ->
            ImportErrorDialog(
                errorMessage = errorMsg,
                onDismiss = viewModel::dismissImportErrorDialog
            )
        }
    }
}
