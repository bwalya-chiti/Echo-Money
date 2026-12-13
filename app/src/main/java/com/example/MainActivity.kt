package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.Transaction
import com.example.ui.dialogs.AddManualTransactionDialog
import com.example.ui.dialogs.ReconcileDialog
import com.example.ui.dialogs.SetPinDialog
import com.example.ui.dialogs.SmsPermissionHelpDialog
import com.example.ui.dialogs.TransactionDetailDialog
import com.example.ui.screens.AccountsScreen
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.BackupRestoreScreen
import com.example.ui.screens.DailyClosingReportScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.PinLockScreen
import com.example.ui.screens.ReviewCentreScreen
import com.example.ui.screens.SecurityGateScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SpendingBreakdownScreen
import com.example.ui.screens.TransactionsScreen
import com.example.ui.theme.AbsoluteBlack
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.EchoMoneyTheme
import com.example.ui.theme.ElectricIndigo
import com.example.ui.theme.ElectricIndigoLight
import com.example.ui.theme.GlassBorderTop
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SoftWhite
import com.example.ui.viewmodel.EchoMoneyViewModel

enum class NavigationTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD("Dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    TRANSACTIONS("Activity", Icons.AutoMirrored.Filled.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong),
    ANALYTICS("Analytics", Icons.Filled.BarChart, Icons.Outlined.BarChart),
    ACCOUNTS("Accounts", Icons.Filled.AccountBalance, Icons.Outlined.AccountBalance),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

private const val SMS_PERMISSION_REQUEST_CODE = 1001

class MainActivity : FragmentActivity() {

    private val viewModel: EchoMoneyViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        intent?.getStringExtra("target_screen")?.let { viewModel.setNavTarget(it) }

        setContent {
            EchoMoneyTheme {
                MainContent(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val hasReceiveSms = ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
        val hasReadSms = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
        val hasNotif = com.example.sms.NotificationHelper.hasNotificationPermission(this)
        viewModel.setSmsPermissionGranted(hasReceiveSms && hasReadSms)
        viewModel.setNotificationPermissionGranted(hasNotif)
        if (hasReadSms) {
            viewModel.autoScanInboxOnForeground()
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra("target_screen")?.let { viewModel.setNavTarget(it) }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == SMS_PERMISSION_REQUEST_CODE) {
            val hasReceiveSms = ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
            val hasReadSms = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
            viewModel.setSmsPermissionGranted(hasReceiveSms && hasReadSms)
            viewModel.setNotificationPermissionGranted(com.example.sms.NotificationHelper.hasNotificationPermission(this))
            if (hasReadSms) {
                viewModel.autoScanInboxOnForeground()
            }
        }
    }
}

fun findActivity(context: android.content.Context): FragmentActivity? {
    var currentContext = context
    while (currentContext is android.content.ContextWrapper) {
        if (currentContext is FragmentActivity) return currentContext
        currentContext = currentContext.baseContext
    }
    return null
}

@Composable
fun MainContent(viewModel: EchoMoneyViewModel) {
    val context = LocalContext.current
    val activity = remember(context) { findActivity(context) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentTab by remember { mutableStateOf(NavigationTab.DASHBOARD) }
    var isBalancesHidden by remember { mutableStateOf(false) }

    // Handle incoming intent for navigation
    val navTarget by viewModel.navTarget.collectAsStateWithLifecycle()
    LaunchedEffect(navTarget) {
        if (navTarget == "transactions") {
            currentTab = NavigationTab.TRANSACTIONS
            viewModel.clearNavTarget()
        }
    }

    // Dialog & Secondary screen states
    var selectedTransaction by remember { mutableStateOf<Transaction?>(null) }
    var showAddManual by remember { mutableStateOf(false) }
    var reconcileProvider by remember { mutableStateOf<String?>(null) }
    var showSetPin by remember { mutableStateOf(false) }
    var showBackupVault by remember { mutableStateOf(false) }
    var showReviewCentre by remember { mutableStateOf(false) }
    var showDailyStatement by remember { mutableStateOf(false) }
    var showSpendingBreakdown by remember { mutableStateOf(false) }
    var showSmsPermissionHelp by remember { mutableStateOf(false) }
    var lastPermissionRequestUserTriggered by remember { mutableStateOf(false) }

    fun openAppSettings() {
        val intent = android.content.Intent(
            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            android.net.Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            viewModel.showMessage("Open phone Settings → Apps → ECHO MONEY → Permissions to allow SMS.")
        }
    }

    // Check & request SMS and Notification permissions
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val smsGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
        val readGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
        val notifGranted = com.example.sms.NotificationHelper.hasNotificationPermission(context)
        viewModel.setSmsPermissionGranted(smsGranted && readGranted)
        viewModel.setNotificationPermissionGranted(notifGranted)

        val smsNewlyGranted = results[Manifest.permission.RECEIVE_SMS] == true ||
            results[Manifest.permission.READ_SMS] == true
        val notifNewlyGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            results[Manifest.permission.POST_NOTIFICATIONS] == true
        } else {
            false
        }

        if (smsGranted && readGranted && smsNewlyGranted) {
            viewModel.showMessage("SMS tracking enabled! Syncing your mobile money inbox...")
            viewModel.scanInboxSms(silentIfEmpty = true)
        } else if (notifNewlyGranted) {
            com.example.sms.NotificationHelper.createNotificationChannel(context)
            viewModel.showMessage("Sound notifications enabled for new transactions.")
        } else if ((results.containsKey(Manifest.permission.RECEIVE_SMS) || results.containsKey(Manifest.permission.READ_SMS)) && (!smsGranted || !readGranted)) {
            if (lastPermissionRequestUserTriggered) {
                showSmsPermissionHelp = true
            } else {
                viewModel.showMessage("SMS access was not granted. Tap Allow SMS for Android Restricted Settings help.")
            }
        }
        lastPermissionRequestUserTriggered = false
    }

    fun requestPermissions(silentIfAlreadyActive: Boolean = false) {
        val missing = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.RECEIVE_SMS)
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.READ_SMS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (missing.isEmpty()) {
            viewModel.setSmsPermissionGranted(true)
            viewModel.setNotificationPermissionGranted(true)
            if (!silentIfAlreadyActive) {
                viewModel.showMessage("Automatic SMS tracking and sound alerts are already active.")
            }
            return
        }
        lastPermissionRequestUserTriggered = !silentIfAlreadyActive
        val permsArray = missing.toTypedArray()
        try {
            permissionLauncher.launch(permsArray)
        } catch (e: Exception) {
            activity?.let { act ->
                androidx.core.app.ActivityCompat.requestPermissions(
                    act,
                    permsArray,
                    SMS_PERMISSION_REQUEST_CODE
                )
            } ?: run {
                showSmsPermissionHelp = true
            }
        }
    }

    LaunchedEffect(Unit) {
        val hasReceiveSms = ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
        val hasReadSms = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
        val hasNotif = com.example.sms.NotificationHelper.hasNotificationPermission(context)
        viewModel.setSmsPermissionGranted(hasReceiveSms && hasReadSms)
        viewModel.setNotificationPermissionGranted(hasNotif)
        if (hasReadSms) {
            viewModel.autoScanInboxOnForeground()
        }
        if (!viewModel.securityManager.hasRequestedInitialPermissions()) {
            viewModel.securityManager.markInitialPermissionsRequested()
            if (!hasReceiveSms || !hasReadSms || !hasNotif) {
                requestPermissions(silentIfAlreadyActive = true)
            }
        }
    }

    // Snackbar reaction
    LaunchedEffect(uiState.messageSnackbar) {
        uiState.messageSnackbar?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissSnackbar()
        }
    }

    // Back button handling
    BackHandler(enabled = currentTab != NavigationTab.DASHBOARD && !showReviewCentre && !showDailyStatement && !showBackupVault && !showSpendingBreakdown) {
        currentTab = NavigationTab.DASHBOARD
    }

    if (uiState.isPinLocked) {
        PinLockScreen(
            isBiometricEnabled = uiState.isBiometricConfigured,
            onUnlockAttempt = { pin -> viewModel.unlockApp(pin) },
            onBiometricUnlockRequest = {
                activity?.let { act ->
                    com.example.security.BiometricHelper.authenticate(
                        activity = act,
                        onSuccess = { viewModel.unlockWithBiometrics() },
                        onError = { err -> viewModel.showMessage(err) }
                    )
                }
            }
        )
        return
    }

    val openReconcileWithAuth: (String) -> Unit = { provider ->
        if (uiState.isBiometricConfigured) {
            activity?.let { act ->
                com.example.security.BiometricHelper.authenticate(
                    activity = act,
                    title = "Confirm Identity",
                    subtitle = "Verify it's you before updating your $provider balance",
                    onSuccess = { reconcileProvider = provider },
                    onError = { err -> viewModel.showMessage(err) }
                )
            } ?: run {
                viewModel.showMessage("Unable to verify identity right now.")
            }
        } else {
            reconcileProvider = provider
        }
    }

    val isSecondaryScreenOpen = showReviewCentre || showDailyStatement || showBackupVault || showSpendingBreakdown
    val showFab = !isSecondaryScreenOpen &&
        currentTab == NavigationTab.TRANSACTIONS

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(AbsoluteBlack)
    ) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = AbsoluteBlack,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                )
            },
            floatingActionButton = {
                if (showFab) {
                    FloatingActionButton(
                        onClick = { showAddManual = true },
                        containerColor = ElectricIndigo,
                        contentColor = SoftWhite,
                        shape = RoundedCornerShape(16.dp),
                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
                        modifier = Modifier.testTag("fab_add_transaction")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add Transaction")
                    }
                }
            },
            bottomBar = {
                if (!isSecondaryScreenOpen && !useNavRail) {
                    NavigationBar(
                        containerColor = ObsidianBlack.copy(alpha = 0.96f),
                        contentColor = SoftWhite,
                        tonalElevation = 8.dp,
                        windowInsets = WindowInsets.navigationBars,
                        modifier = Modifier.border(
                            BorderStroke(
                                1.dp,
                                Brush.verticalGradient(listOf(GlassBorderTop, Color.Transparent))
                            )
                        )
                    ) {
                        NavigationTab.entries.forEach { tab ->
                            val isSelected = currentTab == tab
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = { currentTab = tab },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        fontFamily = DisplayFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricIndigoLight,
                                    selectedTextColor = ElectricIndigoLight,
                                    unselectedIconColor = MutedSilver,
                                    unselectedTextColor = MutedSilver,
                                    indicatorColor = ElectricIndigo.copy(alpha = 0.28f)
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            if (showReviewCentre) {
                BackHandler { showReviewCentre = false }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                ) {
                    ReviewCentreScreen(
                        uiState = uiState,
                        onBack = { showReviewCentre = false },
                        onResolveReview = { id, approved, cat -> viewModel.resolveReview(id, approved, cat) },
                        onResolveDiscrepancy = { id, notes -> viewModel.resolveDiscrepancy(id, notes) },
                        onSyncToReportedSms = { provider -> viewModel.syncToReportedSmsBalance(provider) },
                        onApproveAllReviews = { viewModel.approveAllPendingReviews() },
                        onConfirmUnexplainedCharge = { id, extraMinor, isLevy ->
                            viewModel.confirmUnexplainedChargeAsFee(id, extraMinor, isLevy)
                        }
                    )
                }
            } else if (showDailyStatement) {
                BackHandler { showDailyStatement = false }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                ) {
                    DailyClosingReportScreen(
                        uiState = uiState,
                        onBack = { showDailyStatement = false },
                        onRefresh = { viewModel.refreshDailyStatement() }
                    )
                }
            } else if (showBackupVault) {
                BackHandler { showBackupVault = false }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                ) {
                    BackupRestoreScreen(
                        state = uiState,
                        onBack = { showBackupVault = false },
                        onCreateBackup = { pwd -> viewModel.createEncryptedBackup(pwd) },
                        onExportBackupToStream = { pwd, stream -> viewModel.exportEncryptedBackup(pwd, stream) },
                        onInspectBackup = { stream, pwd -> viewModel.inspectBackup(stream, pwd) },
                        onRestoreBackup = { stream, pwd, mode -> viewModel.restoreBackup(stream, pwd, mode) },
                        onDeleteBackup = { path -> viewModel.deleteLocalBackup(path) },
                        onDeleteAllLocalBackups = { viewModel.deleteAllLocalBackups() },
                        onUpdateAutoBackupSchedule = { freq -> viewModel.updateAutoBackupSchedule(freq) }
                    )
                }
            } else if (showSpendingBreakdown) {
                BackHandler { showSpendingBreakdown = false }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                ) {
                    SpendingBreakdownScreen(
                        state = uiState,
                        isBalancesHidden = isBalancesHidden,
                        onBack = { showSpendingBreakdown = false },
                        onSelectTransaction = { selectedTransaction = it }
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavRail) {
                        NavigationRail(
                            containerColor = ObsidianBlack,
                            contentColor = SoftWhite,
                            modifier = Modifier
                                .fillMaxHeight()
                                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))
                                .border(
                                    BorderStroke(
                                        1.dp,
                                        Brush.horizontalGradient(listOf(Color.Transparent, GlassBorderTop))
                                    )
                                )
                        ) {
                            Spacer(modifier = Modifier.height(16.dp))
                            NavigationTab.entries.forEach { tab ->
                                val isSelected = currentTab == tab
                                NavigationRailItem(
                                    selected = isSelected,
                                    onClick = { currentTab = tab },
                                    modifier = Modifier.testTag("nav_rail_${tab.name.lowercase()}"),
                                    icon = {
                                        Icon(
                                            imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            fontFamily = DisplayFontFamily,
                                            fontSize = 11.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = ElectricIndigoLight,
                                        selectedTextColor = ElectricIndigoLight,
                                        unselectedIconColor = MutedSilver,
                                        unselectedTextColor = MutedSilver,
                                        indicatorColor = ElectricIndigo.copy(alpha = 0.28f)
                                    )
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.statusBars),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 860.dp)
                        ) {
                            Crossfade(
                                targetState = currentTab,
                                animationSpec = tween(180),
                                label = "main_tab_crossfade"
                            ) { tab ->
                                when (tab) {
                                    NavigationTab.DASHBOARD -> {
                                        if (uiState.isDashboardGated && !uiState.isSessionAuthenticated) {
                                            SecurityGateScreen(
                                                title = "Balances Locked",
                                                onAuthenticate = {
                                                    activity?.let { act ->
                                                        com.example.security.BiometricHelper.authenticate(
                                                            activity = act,
                                                            title = "Show Balances",
                                                            subtitle = "Verify your identity to view balances",
                                                            onSuccess = { viewModel.authenticateSession() },
                                                            onError = { err -> viewModel.showMessage(err) }
                                                        )
                                                    }
                                                }
                                            )
                                        } else {
                                            DashboardScreen(
                                                state = uiState,
                                                isBalancesHidden = isBalancesHidden,
                                                onToggleBalancesHidden = {
                                                    isBalancesHidden = !isBalancesHidden
                                                    viewModel.showMessage(
                                                        if (isBalancesHidden) "Balances hidden for privacy" else "Balances shown"
                                                    )
                                                },
                                                onPeriodSelect = { viewModel.setPeriod(it) },
                                                onRequestSmsPermission = { requestPermissions() },
                                                onOpenAddManual = { showAddManual = true },
                                                onOpenReconcile = openReconcileWithAuth,
                                                onNavigateToAccounts = { currentTab = NavigationTab.ACCOUNTS },
                                                onSelectTransaction = { selectedTransaction = it },
                                                onNavigateToTransactions = { currentTab = NavigationTab.TRANSACTIONS },
                                                onOpenReviewCentre = { showReviewCentre = true },
                                                onOpenDailyStatement = { showDailyStatement = true },
                                                onOpenSpendingBreakdown = { showSpendingBreakdown = true }
                                            )
                                        }
                                    }
                                    NavigationTab.TRANSACTIONS -> TransactionsScreen(
                                        state = uiState,
                                        isBalancesHidden = isBalancesHidden,
                                        onSearchChange = { viewModel.setSearchQuery(it) },
                                        onProviderFilter = { viewModel.setProviderFilter(it) },
                                        onTypeFilter = { viewModel.setTypeFilter(it) },
                                        onSortChange = { viewModel.setSortOrder(it) },
                                        onSelectTransaction = { selectedTransaction = it }
                                    )
                                    NavigationTab.ANALYTICS -> {
                                        if (uiState.isDashboardGated && !uiState.isSessionAuthenticated) {
                                            SecurityGateScreen(
                                                title = "Charts Locked",
                                                onAuthenticate = {
                                                    activity?.let { act ->
                                                        com.example.security.BiometricHelper.authenticate(
                                                            activity = act,
                                                            title = "Show Spending Charts",
                                                            subtitle = "Verify your identity to view spending trends",
                                                            onSuccess = { viewModel.authenticateSession() },
                                                            onError = { err -> viewModel.showMessage(err) }
                                                        )
                                                    }
                                                }
                                            )
                                        } else {
                                            AnalyticsScreen(
                                                state = uiState,
                                                onPeriodSelect = { viewModel.setPeriod(it) },
                                                onOpenSpendingBreakdown = { showSpendingBreakdown = true },
                                                onSelectTransaction = { selectedTransaction = it },
                                                onCostOfMoneyPeriodChange = { period, startMs, endMs ->
                                                    viewModel.setCostOfMoneyPeriod(period, startMs, endMs)
                                                }
                                            )
                                        }
                                    }
                                    NavigationTab.ACCOUNTS -> AccountsScreen(
                                        state = uiState,
                                        isBalancesHidden = isBalancesHidden,
                                        onOpenReconcile = openReconcileWithAuth,
                                        onQuickMatchSms = { prov ->
                                            if (uiState.isBiometricConfigured) {
                                                activity?.let { act ->
                                                    com.example.security.BiometricHelper.authenticate(
                                                        activity = act,
                                                        title = "Confirm Identity",
                                                        subtitle = "Verify it's you before syncing your $prov balance",
                                                        onSuccess = { viewModel.syncToReportedSmsBalance(prov) },
                                                        onError = { err -> viewModel.showMessage(err) }
                                                    )
                                                } ?: run {
                                                    viewModel.showMessage("Unable to verify identity right now.")
                                                }
                                            } else {
                                                viewModel.syncToReportedSmsBalance(prov)
                                            }
                                        }
                                    )
                                    NavigationTab.SETTINGS -> SettingsScreen(
                                        state = uiState,
                                        onRequestSmsPermission = { requestPermissions() },
                                        onRequestNotificationPermission = { requestPermissions() },
                                        onToggleSoundNotifications = { viewModel.setSoundNotificationsEnabled(it) },
                                        onTestNotificationSound = { viewModel.testSoundNotification() },
                                        onToggleHandsFreeProcessing = { viewModel.setHandsFreeProcessingEnabled(it) },
                                        onScanInboxSms = { viewModel.scanInboxSms(silentIfEmpty = false) },
                                        onOpenSetPin = { showSetPin = true },
                                        onDisablePin = { viewModel.disablePin() },
                                        onToggleBiometrics = { enabled ->
                                            if (enabled) {
                                                activity?.let { act ->
                                                    com.example.security.BiometricHelper.authenticate(
                                                        activity = act,
                                                        title = "Turn On Fingerprint / Face Unlock",
                                                        subtitle = "Confirm your identity to enable unlock",
                                                        onSuccess = { viewModel.setBiometricEnabled(true) },
                                                        onError = { err -> viewModel.showMessage(err) }
                                                    )
                                                }
                                            } else {
                                                viewModel.setBiometricEnabled(false)
                                            }
                                        },
                                        onOpenBackupVault = {
                                            if (uiState.isBiometricConfigured) {
                                                activity?.let { act ->
                                                    com.example.security.BiometricHelper.authenticate(
                                                        activity = act,
                                                        title = "Open Backups",
                                                        subtitle = "Verify your identity to access your backups",
                                                        onSuccess = { showBackupVault = true },
                                                        onError = { err -> viewModel.showMessage(err) }
                                                    )
                                                }
                                            } else {
                                                showBackupVault = true
                                            }
                                        },
                                        onExportCsv = { viewModel.exportCsv() },
                                        onExportJson = { viewModel.exportJson() },
                                        onImportJson = { viewModel.importJson(it) },
                                        onImportStatementCsv = { csv, defaultProv, onDone ->
                                            viewModel.importStatementCsv(csv, defaultProv, onDone)
                                        },
                                        onAddTariffRule = { prov, type, minZ, maxZ, feeZ, levyZ ->
                                            viewModel.addTariffRule(prov, type, minZ, maxZ, feeZ, levyZ)
                                        },
                                        onDeleteTariffRule = { ruleId -> viewModel.deleteTariffRule(ruleId) },
                                        onToggleDashboardGated = { viewModel.setDashboardGated(it) },
                                        onClearAllData = {
                                            if (uiState.isBiometricConfigured) {
                                                activity?.let { act ->
                                                    com.example.security.BiometricHelper.authenticate(
                                                        activity = act,
                                                        title = "Confirm Delete All Data",
                                                        subtitle = "Verify your identity to erase all records",
                                                        onSuccess = { viewModel.clearAllData() },
                                                        onError = { err -> viewModel.showMessage(err) }
                                                    )
                                                }
                                            } else {
                                                viewModel.clearAllData()
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Dialogs
        selectedTransaction?.let { txn ->
            val freshTxn = uiState.transactions.firstOrNull { it.id == txn.id } ?: txn
            val reconResult = uiState.walletSequenceAudits[freshTxn.provider.uppercase()]
                ?.transactionResults
                ?.firstOrNull { it.transactionId == freshTxn.id }
            TransactionDetailDialog(
                transaction = freshTxn,
                onDismiss = { selectedTransaction = null },
                onToggleInternalTransfer = { id -> viewModel.toggleInternalTransfer(id) },
                onDelete = { id -> viewModel.deleteTransaction(id) },
                onReverseTransaction = { id, reason -> viewModel.reverseTransaction(id, reason) },
                onConfirmUnexplainedCharge = { id, extraMinor, isLevy ->
                    viewModel.confirmUnexplainedChargeAsFee(id, extraMinor, isLevy)
                },
                reconciliationResult = reconResult,
                loadJournalLines = { id -> viewModel.getJournalLinesForTransaction(id) }
            )
        }

        if (showAddManual) {
            AddManualTransactionDialog(
                onDismiss = { showAddManual = false },
                onSave = { txn -> viewModel.addManualTransaction(txn) }
            )
        }

        reconcileProvider?.let { prov ->
            val normalizedProv = prov.uppercase()
            val acc = uiState.accounts.find { it.provider.equals(normalizedProv, ignoreCase = true) }
            val opening = acc?.openingBalance ?: 0.0
            val hasReportedSms = acc?.lastReportedBalanceMinor != null
            val reported = when (normalizedProv) {
                "AIRTEL" -> uiState.metrics.airtelReportedBalance
                "MTN" -> uiState.metrics.mtnReportedBalance
                "BANK" -> uiState.metrics.bankReportedBalance
                "CARD" -> uiState.metrics.cardReportedBalance
                else -> acc?.lastReportedBalance ?: 0.0
            }
            val calculated = when (normalizedProv) {
                "AIRTEL" -> uiState.metrics.airtelCalculatedBalance
                "MTN" -> uiState.metrics.mtnCalculatedBalance
                "BANK" -> uiState.metrics.bankCalculatedBalance
                "CARD" -> uiState.metrics.cardCalculatedBalance
                else -> acc?.calculatedBalance ?: 0.0
            }
            val integrity = when (normalizedProv) {
                "AIRTEL" -> uiState.metrics.airtelIntegrity
                "MTN" -> uiState.metrics.mtnIntegrity
                "BANK" -> uiState.metrics.bankIntegrity
                "CARD" -> uiState.metrics.cardIntegrity
                else -> null
            }
            val auditResult = uiState.walletSequenceAudits[normalizedProv]
            ReconcileDialog(
                provider = normalizedProv,
                currentOpeningBalance = opening,
                currentReported = reported,
                currentCalculated = calculated,
                hasReportedSmsBalance = hasReportedSms,
                integrity = integrity,
                auditResult = auditResult,
                onDismiss = { reconcileProvider = null },
                onSaveOpeningBalance = { bal -> viewModel.updateOpeningBalance(normalizedProv, bal) },
                onReconcile = { bal -> viewModel.reconcileAccount(normalizedProv, bal) },
                onReconcileWithReason = { bal, reason ->
                    viewModel.reconcileAccount(normalizedProv, bal, reason)
                },
                onQuickSyncToSms = if (hasReportedSms) {
                    { viewModel.syncToReportedSmsBalance(normalizedProv) }
                } else null
            )
        }

        if (showSetPin) {
            SetPinDialog(
                onDismiss = { showSetPin = false },
                onSavePin = { pin -> viewModel.setPin(pin) }
            )
        }

        if (showSmsPermissionHelp) {
            SmsPermissionHelpDialog(
                onDismiss = { showSmsPermissionHelp = false },
                onOpenAppSettings = { openAppSettings() }
            )
        }
    }
}
