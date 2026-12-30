package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.backup.BudgetAlertWorker
import com.example.data.repository.AppPreferences
import com.example.di.AppContainer
import com.example.security.BiometricHelper
import com.example.ui.budgets.BudgetsReportsScreen
import com.example.ui.budgets.BudgetsReportsViewModel
import com.example.ui.components.BrandedSplashOverlay
import com.example.ui.expenses.AddEditExpenseScreen
import com.example.ui.expenses.AddEditExpenseViewModel
import com.example.ui.expenses.AddExpenseBottomSheet
import com.example.ui.expenses.ExpensesScreen
import com.example.ui.expenses.ExpensesViewModel
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.income.AddEditMoneyReceivedScreen
import com.example.ui.income.AddEditMoneyReceivedViewModel
import com.example.ui.income.MoneyReceivedScreen
import com.example.ui.income.MoneyReceivedViewModel
import com.example.ui.navigation.AddEditExpenseRoute
import com.example.ui.navigation.AddEditMoneyReceivedRoute
import com.example.ui.navigation.BudgetsRoute
import com.example.ui.navigation.DataHealthRoute
import com.example.ui.navigation.ExpensesRoute
import com.example.ui.navigation.GlobalSearchRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.MoneyReceivedRoute
import com.example.ui.navigation.PeopleRoute
import com.example.ui.navigation.PersonDetailRoute
import com.example.ui.navigation.RecurringRulesRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.navigation.WalletsRoute
import com.example.ui.onboarding.OnboardingScreen
import com.example.ui.people.PeopleScreen
import com.example.ui.people.PeopleViewModel
import com.example.ui.people.PersonDetailScreen
import com.example.ui.people.PersonDetailViewModel
import com.example.ui.recurring.RecurringRulesScreen
import com.example.ui.recurring.RecurringRulesViewModel
import com.example.ui.search.GlobalSearchScreen
import com.example.ui.security.SecurityGateScreen
import com.example.ui.security.SecurityStage
import com.example.ui.security.SecurityViewModel
import com.example.ui.settings.DataHealthScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.RupeeLedgerTheme
import com.example.ui.wallets.WalletsScreen
import com.example.ui.wallets.WalletsViewModel
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    private lateinit var securityViewModel: SecurityViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as RupeeLedgerApp
        val container = app.container
        securityViewModel = ViewModelProvider(
            this,
            SecurityViewModel.Factory(container.pinManager, container.preferencesRepository)
        )[SecurityViewModel::class.java]

        val biometricAvailable = BiometricHelper.isBiometricAvailable(this)
        BudgetAlertWorker.schedulePeriodic(applicationContext)

        setContent {
            val prefs by container.preferencesRepository.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = AppPreferences()
            )
            val securityState by securityViewModel.uiState.collectAsStateWithLifecycle()
            var showSplash by remember { mutableStateOf(true) }

            LaunchedEffect(prefs.screenPrivacyEnabled) {
                if (prefs.screenPrivacyEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            RupeeLedgerTheme(
                themeMode = prefs.themeMode,
                dynamicColor = prefs.dynamicColorEnabled
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    when {
                        securityState.stage == SecurityStage.LOCKED ||
                            securityState.stage == SecurityStage.RECOVERY_INPUT ||
                            securityState.isChangePinFlow -> {
                            LaunchedEffect(securityState.stage, securityState.biometricEnabled) {
                                if (securityState.stage == SecurityStage.LOCKED &&
                                    securityState.biometricEnabled &&
                                    biometricAvailable &&
                                    securityState.lockoutRemainingSeconds == 0
                                ) {
                                    BiometricHelper.showPrompt(
                                        activity = this@MainActivity,
                                        onSuccess = securityViewModel::onBiometricSuccess,
                                        onError = securityViewModel::onBiometricError
                                    )
                                }
                            }

                            SecurityGateScreen(
                                state = securityState,
                                biometricAvailable = biometricAvailable,
                                onDigit = securityViewModel::onPinDigit,
                                onBackspace = securityViewModel::onPinBackspace,
                                onSubmitPin = securityViewModel::onSubmitSetupPin,
                                onToggleRecoverySaved = securityViewModel::toggleRecoverySaved,
                                onCompleteRecoveryStep = securityViewModel::completeRecoveryStep,
                                onTriggerBiometric = {
                                    BiometricHelper.showPrompt(
                                        activity = this@MainActivity,
                                        onSuccess = securityViewModel::onBiometricSuccess,
                                        onError = securityViewModel::onBiometricError
                                    )
                                },
                                onOpenRecoveryInput = securityViewModel::openRecoveryInput,
                                onCloseRecoveryInput = securityViewModel::closeRecoveryInput,
                                onRecoveryInputChanged = securityViewModel::onRecoveryInputChanged,
                                onVerifyRecoveryCode = securityViewModel::verifyRecoveryCode,
                                onCancelChangePin = securityViewModel::cancelChangePinFlow,
                                onContinueDespiteVaultError = securityViewModel::continueDespiteVaultError
                            )
                        }

                        !prefs.onboardingCompleted && !container.pinManager.isPinConfigured() -> {
                            OnboardingScreen(
                                repository = container.ledgerRepository,
                                preferencesRepository = container.preferencesRepository,
                                backupService = container.backupService,
                                pinManager = container.pinManager,
                                onRequestPinSetup = securityViewModel::startChangePinFlow,
                                onFinish = {}
                            )
                        }

                        securityState.stage != SecurityStage.UNLOCKED -> {
                            SecurityGateScreen(
                                state = securityState,
                                biometricAvailable = biometricAvailable,
                                onDigit = securityViewModel::onPinDigit,
                                onBackspace = securityViewModel::onPinBackspace,
                                onSubmitPin = securityViewModel::onSubmitSetupPin,
                                onToggleRecoverySaved = securityViewModel::toggleRecoverySaved,
                                onCompleteRecoveryStep = securityViewModel::completeRecoveryStep,
                                onTriggerBiometric = {},
                                onOpenRecoveryInput = securityViewModel::openRecoveryInput,
                                onCloseRecoveryInput = securityViewModel::closeRecoveryInput,
                                onRecoveryInputChanged = securityViewModel::onRecoveryInputChanged,
                                onVerifyRecoveryCode = securityViewModel::verifyRecoveryCode,
                                onCancelChangePin = securityViewModel::cancelChangePinFlow,
                                onContinueDespiteVaultError = securityViewModel::continueDespiteVaultError
                            )
                        }

                        else -> {
                            RupeeLedgerAppShell(
                                app = app,
                                container = container,
                                biometricAvailable = biometricAvailable,
                                onChangePin = securityViewModel::startChangePinFlow,
                                onLockNow = securityViewModel::lockNow
                            )
                        }
                    }

                    if (showSplash) {
                        BrandedSplashOverlay(onFinished = { showSplash = false })
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (::securityViewModel.isInitialized) {
            securityViewModel.onAppBackgrounded()
        }
    }

    override fun onStart() {
        super.onStart()
        if (::securityViewModel.isInitialized) {
            securityViewModel.onAppForegrounded()
        }
    }
}

private data class TopLevelNavItem(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
private fun RupeeLedgerAppShell(
    app: RupeeLedgerApp,
    container: AppContainer,
    biometricAvailable: Boolean,
    onChangePin: () -> Unit,
    onLockNow: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val scope = rememberCoroutineScope()
    val hazeState = remember { HazeState() }
    var showQuickAddSheet by remember { mutableStateOf(false) }

    val topLevelItems = remember {
        listOf(
            TopLevelNavItem(HomeRoute, "Home", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
            TopLevelNavItem(ExpensesRoute, "Expenses", Icons.Rounded.ReceiptLong, Icons.Outlined.ReceiptLong, "nav_expenses"),
            TopLevelNavItem(PeopleRoute, "People", Icons.Rounded.Groups, Icons.Outlined.Groups, "nav_people"),
            TopLevelNavItem(BudgetsRoute, "Budgets", Icons.Rounded.PieChart, Icons.Outlined.PieChart, "nav_budgets")
        )
    }

    val isTopLevel = currentDest == null ||
        currentDest.hasRoute(HomeRoute::class) ||
        currentDest.hasRoute(ExpensesRoute::class) ||
        currentDest.hasRoute(PeopleRoute::class) ||
        currentDest.hasRoute(BudgetsRoute::class)

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    if (showQuickAddSheet) {
        AddExpenseBottomSheet(
            repository = container.ledgerRepository,
            preferencesRepository = container.preferencesRepository,
            onDismiss = { showQuickAddSheet = false },
            onOpenFullEditor = { _, _ ->
                navController.navigate(AddEditExpenseRoute())
            },
            onSavedExpense = { _, _ ->
                scope.launch {
                    BudgetAlertWorker.checkAndNotify(app.applicationContext, app)
                }
            }
        )
    }

    val ledgerColors = LocalLedgerColors.current

    val navItemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.primary,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    )
    val railItemColors = NavigationRailItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.primary,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavRail && isTopLevel) {
                NavigationRail(
                    modifier = Modifier.fillMaxHeight(),
                    containerColor = ledgerColors.frostedBarSurface
                ) {
                    topLevelItems.forEach { item ->
                        val selected = currentDest?.hasRoute(item.route::class) == true
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTopLevel(item.route) },
                            colors = railItemColors,
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label
                                )
                            },
                            label = { Text(item.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag(item.testTag)
                        )
                    }
                }
                VerticalDivider(
                    thickness = 0.5.dp,
                    color = ledgerColors.subtleSeparator.copy(alpha = 0.75f)
                )
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (!useNavRail && isTopLevel) {
                        Surface(
                            color = Color.Transparent,
                            tonalElevation = 0.dp,
                            modifier = Modifier.hazeChild(
                                state = hazeState,
                                style = HazeStyle(
                                    backgroundColor = ledgerColors.frostedBarSurface,
                                    tint = HazeTint(ledgerColors.frostedBarSurface.copy(alpha = 0.78f)),
                                    blurRadius = 20.dp
                                )
                            )
                        ) {
                            Column {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = ledgerColors.subtleSeparator.copy(alpha = 0.75f)
                                )
                                NavigationBar(
                                    containerColor = Color.Transparent,
                                    tonalElevation = 0.dp
                                ) {
                                    topLevelItems.forEach { item ->
                                        val selected = currentDest?.hasRoute(item.route::class) == true
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { navigateTopLevel(item.route) },
                                            colors = navItemColors,
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                    contentDescription = item.label
                                                )
                                            },
                                            label = { Text(item.label, style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.testTag(item.testTag)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = HomeRoute,
                    enterTransition = { fadeIn() + slideInHorizontally { it / 16 } },
                    exitTransition = { fadeOut() },
                    popEnterTransition = { fadeIn() },
                    popExitTransition = { fadeOut() + slideOutHorizontally { it / 16 } },
                    modifier = Modifier
                        .fillMaxSize()
                        .haze(state = hazeState)
                        .padding(innerPadding)
                ) {
                    composable<HomeRoute> {
                        val vm: HomeViewModel = viewModel(
                            factory = HomeViewModel.Factory(
                                repository = container.ledgerRepository,
                                preferencesRepository = container.preferencesRepository
                            )
                        )
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        HomeScreen(
                            state = state,
                            onPreviousMonth = vm::previousMonth,
                            onNextMonth = vm::nextMonth,
                            onResetToCurrentMonth = vm::resetToCurrentMonth,
                            onQuickAddExpense = { showQuickAddSheet = true },
                            onQuickAddReceived = { navController.navigate(AddEditMoneyReceivedRoute()) },
                            onOpenMoneyReceived = { navController.navigate(MoneyReceivedRoute) },
                            onOpenRecurringRules = { navController.navigate(RecurringRulesRoute) },
                            onLogDueRuleNow = vm::logDueRuleNow,
                            onEditDueExpenseRule = { ruleId ->
                                navController.navigate(AddEditExpenseRoute(recurringRuleId = ruleId))
                            },
                            onEditDueReceivedRule = { ruleId ->
                                navController.navigate(AddEditMoneyReceivedRoute(recurringRuleId = ruleId))
                            },
                            onSkipDueRule = vm::skipDueRule,
                            onClearFeedback = vm::clearFeedback,
                            onEditExpense = { id -> navController.navigate(AddEditExpenseRoute(expenseId = id)) },
                            onViewAllExpenses = { navigateTopLevel(ExpensesRoute) },
                            onOpenPeople = { navigateTopLevel(PeopleRoute) },
                            onOpenBudgets = { navigateTopLevel(BudgetsRoute) },
                            onOpenSettings = { navController.navigate(SettingsRoute) },
                            onQuickRepeatExpense = { sourceId ->
                                navController.navigate(AddEditExpenseRoute(repeatExpenseId = sourceId))
                            },
                            onToggleBalanceHidden = vm::toggleBalanceHidden,
                            onOpenSearch = { navController.navigate(GlobalSearchRoute) },
                            onOpenWallets = { navController.navigate(WalletsRoute) },
                            hazeState = hazeState
                        )
                    }

                    composable<ExpensesRoute> {
                        val vm: ExpensesViewModel = viewModel(
                            factory = ExpensesViewModel.Factory(container.ledgerRepository)
                        )
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        ExpensesScreen(
                            state = state,
                            onAddExpense = { showQuickAddSheet = true },
                            onEditExpense = { id -> navController.navigate(AddEditExpenseRoute(expenseId = id)) },
                            onSearchChange = vm::setSearchQuery,
                            onToggleCategory = vm::toggleCategoryFilter,
                            onSelectDatePreset = vm::setDatePreset,
                            onMinAmountTextChange = vm::setMinAmountText,
                            onMaxAmountTextChange = vm::setMaxAmountText,
                            onSetSharedOnly = vm::setSharedOnly,
                            onClearFilters = vm::clearFilters,
                            onSoftDelete = vm::softDeleteExpense,
                            onRestore = vm::restoreExpense,
                            onAddCategory = vm::addCategory,
                            onUpdateCategory = vm::updateCategory,
                            onToggleArchiveCategory = vm::toggleCategoryArchived,
                            onToggleCalendarView = vm::toggleCalendarView,
                            onSelectCalendarDay = vm::selectCalendarDay,
                            onPreviousCalendarMonth = vm::previousCalendarMonth,
                            onNextCalendarMonth = vm::nextCalendarMonth,
                            onDuplicateExpense = { id -> navController.navigate(AddEditExpenseRoute(repeatExpenseId = id)) }
                        )
                    }

                    composable<GlobalSearchRoute> {
                        GlobalSearchScreen(
                            repository = container.ledgerRepository,
                            preferencesRepository = container.preferencesRepository,
                            onBack = { navController.popBackStack() },
                            onOpenExpense = { id -> navController.navigate(AddEditExpenseRoute(expenseId = id)) },
                            onOpenPerson = { id -> navController.navigate(PersonDetailRoute(id)) }
                        )
                    }

                    composable<WalletsRoute> {
                        val vm: WalletsViewModel = viewModel(
                            factory = WalletsViewModel.Factory(container.ledgerRepository)
                        )
                        WalletsScreen(
                            viewModel = vm,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<DataHealthRoute> {
                        DataHealthScreen(
                            repository = container.ledgerRepository,
                            preferencesRepository = container.preferencesRepository,
                            pinManager = container.pinManager,
                            onBack = { navController.popBackStack() },
                            onOpenSettingsBackup = { navController.popBackStack() }
                        )
                    }

                    composable<AddEditExpenseRoute> { entry ->
                        val route = entry.toRoute<AddEditExpenseRoute>()
                        val existingId = route.expenseId.takeIf { it > 0L }
                        val recurringRuleId = route.recurringRuleId.takeIf { it > 0L }
                        val repeatExpenseId = route.repeatExpenseId.takeIf { it > 0L }
                        val vm: AddEditExpenseViewModel = viewModel(
                            factory = AddEditExpenseViewModel.Factory(
                                repository = container.ledgerRepository,
                                existingExpenseId = existingId,
                                recurringRuleId = recurringRuleId,
                                repeatExpenseId = repeatExpenseId
                            )
                        )
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        AddEditExpenseScreen(
                            state = state,
                            onBack = { navController.popBackStack() },
                            onKeypadDigit = vm::onKeypadDigit,
                            onKeypadDecimal = vm::onKeypadDecimal,
                            onKeypadBackspace = vm::onKeypadBackspace,
                            onSelectCategory = vm::selectCategory,
                            onSelectPaymentMethod = vm::selectPaymentMethod,
                            onSelectAccount = vm::selectAccount,
                            onSelectDate = vm::setDateMillis,
                            onSelectTime = vm::setTimeOfDay,
                            onNoteChange = vm::setNote,
                            onToggleShared = vm::setShared,
                            onSelectPaidBy = vm::setPaidBy,
                            onSelectSplitMode = vm::setSplitMode,
                            onToggleIncludeMe = vm::toggleIncludeMe,
                            onToggleParticipant = vm::toggleParticipant,
                            onExactInputChange = vm::setExactInput,
                            onPercentInputChange = vm::setPercentInput,
                            onSave = vm::save,
                            onDelete = vm::deleteEditingExpense,
                            onApplyQuickTemplate = vm::applyQuickTemplate
                        )
                    }

                    composable<MoneyReceivedRoute> {
                        val vm: MoneyReceivedViewModel = viewModel(
                            factory = MoneyReceivedViewModel.Factory(container.ledgerRepository)
                        )
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        MoneyReceivedScreen(
                            state = state,
                            onBack = { navController.popBackStack() },
                            onAddReceived = { navController.navigate(AddEditMoneyReceivedRoute()) },
                            onEditReceived = { id -> navController.navigate(AddEditMoneyReceivedRoute(entryId = id)) },
                            onSelectSourceFilter = vm::selectSourceFilter,
                            onSoftDelete = vm::softDelete,
                            onRestore = vm::restore
                        )
                    }

                    composable<AddEditMoneyReceivedRoute> { entry ->
                        val route = entry.toRoute<AddEditMoneyReceivedRoute>()
                        val existingId = route.entryId.takeIf { it > 0L }
                        val recurringRuleId = route.recurringRuleId.takeIf { it > 0L }
                        val vm: AddEditMoneyReceivedViewModel = viewModel(
                            factory = AddEditMoneyReceivedViewModel.Factory(
                                repository = container.ledgerRepository,
                                existingEntryId = existingId,
                                recurringRuleId = recurringRuleId
                            )
                        )
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        AddEditMoneyReceivedScreen(
                            state = state,
                            onBack = { navController.popBackStack() },
                            onKeypadDigit = vm::onKeypadDigit,
                            onKeypadDecimal = vm::onKeypadDecimal,
                            onKeypadBackspace = vm::onKeypadBackspace,
                            onSelectSource = vm::selectSource,
                            onSelectPaymentMethod = vm::selectPaymentMethod,
                            onSelectDate = vm::setDateMillis,
                            onSelectTime = vm::setTimeOfDay,
                            onNoteChange = vm::setNote,
                            onSave = vm::save,
                            onDelete = vm::deleteEditingEntry
                        )
                    }

                    composable<RecurringRulesRoute> {
                        val vm: RecurringRulesViewModel = viewModel(
                            factory = RecurringRulesViewModel.Factory(
                                appContext = container.appContext,
                                repository = container.ledgerRepository,
                                preferencesRepository = container.preferencesRepository
                            )
                        )
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        RecurringRulesScreen(
                            state = state,
                            onBack = { navController.popBackStack() },
                            onSaveRule = vm::saveRule,
                            onToggleRuleActive = vm::setRuleActive,
                            onDeleteRule = vm::deleteRule,
                            onLogNow = vm::logRuleNow,
                            onEditAndLogExpense = { ruleId ->
                                navController.navigate(AddEditExpenseRoute(recurringRuleId = ruleId))
                            },
                            onEditAndLogReceived = { ruleId ->
                                navController.navigate(AddEditMoneyReceivedRoute(recurringRuleId = ruleId))
                            },
                            onSkipRule = vm::skipRule,
                            onToggleNotifications = vm::setRemindersNotificationEnabled,
                            onClearFeedback = vm::clearFeedback
                        )
                    }

                    composable<PeopleRoute> {
                        val vm: PeopleViewModel = viewModel(
                            factory = PeopleViewModel.Factory(container.ledgerRepository)
                        )
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        PeopleScreen(
                            state = state,
                            onOpenPerson = { id -> navController.navigate(PersonDetailRoute(id)) },
                            onAddPerson = vm::addPerson
                        )
                    }

                    composable<PersonDetailRoute> { entry ->
                        val route = entry.toRoute<PersonDetailRoute>()
                        val vm: PersonDetailViewModel = viewModel(
                            factory = PersonDetailViewModel.Factory(container.ledgerRepository, route.personId)
                        )
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        PersonDetailScreen(
                            state = state,
                            onBack = { navController.popBackStack() },
                            onAddLent = vm::addLent,
                            onAddBorrowed = vm::addBorrowed,
                            onSettleUp = vm::settleUp,
                            onDeleteEntry = vm::deleteLedgerEntry,
                            onRestoreEntry = vm::restoreLedgerEntry,
                            onAssignEntryAccount = vm::assignEntryAccount
                        )
                    }

                    composable<BudgetsRoute> {
                        val vm: BudgetsReportsViewModel = viewModel(
                            factory = BudgetsReportsViewModel.Factory(
                                repository = container.ledgerRepository,
                                preferencesRepository = container.preferencesRepository
                            )
                        )
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        BudgetsReportsScreen(
                            state = state,
                            onPreviousMonth = vm::previousMonth,
                            onNextMonth = vm::nextMonth,
                            onSaveBudget = vm::saveBudget,
                            onInspectExpense = { id -> navController.navigate(AddEditExpenseRoute(expenseId = id)) },
                            onCopyFromPreviousMonth = vm::copyFromPreviousMonth,
                            onClearFeedback = vm::clearFeedback,
                            onSaveSavingsGoal = vm::saveSavingsGoal,
                            onContributeSavingsGoal = vm::contributeSavingsGoal,
                            onDeleteSavingsGoal = vm::deleteSavingsGoal
                        )
                    }

                    composable<SettingsRoute> {
                        val vm: SettingsViewModel = viewModel(
                            factory = SettingsViewModel.Factory(
                                appContext = container.appContext,
                                preferencesRepository = container.preferencesRepository,
                                pinManager = container.pinManager,
                                backupService = container.backupService,
                                preImportSnapshotStore = container.preImportSnapshotStore
                            )
                        )
                        val state by vm.uiState.collectAsStateWithLifecycle()
                        SettingsScreen(
                            state = state,
                            biometricAvailable = biometricAvailable,
                            onBack = { navController.popBackStack() },
                            onOpenRecurringRules = { navController.navigate(RecurringRulesRoute) },
                            onOpenMoneyReceived = { navController.navigate(MoneyReceivedRoute) },
                            onToggleRecurringReminders = vm::toggleRecurringReminders,
                            onChangePin = onChangePin,
                            onLockNow = onLockNow,
                            onRegenerateRecovery = vm::regenerateRecoveryCode,
                            onDismissRecoveryDialog = vm::dismissRecoveryDialog,
                            onToggleBiometric = vm::setBiometricEnabled,
                            onToggleScreenPrivacy = vm::setScreenPrivacyEnabled,
                            onToggleHideNotificationAmounts = vm::setHideNotificationAmounts,
                            onSelectAutoLockDelay = vm::setAutoLockDelay,
                            onSelectThemeMode = vm::setThemeMode,
                            onExportEncryptedBackup = vm::exportEncryptedBackupToUri,
                            onImportEncryptedBackup = vm::prepareEncryptedBackupImport,
                            onConfirmPendingBackupImport = vm::confirmPendingBackupImport,
                            onCancelPendingBackupImport = vm::cancelPendingBackupImport,
                            onRestorePreImportSnapshot = vm::restorePreImportSnapshot,
                            onExportCsv = vm::exportCsvToUri,
                            onExportMoneyReceivedCsv = vm::exportMoneyReceivedCsvToUri,
                            onAutoBackupFolderSelected = vm::onAutoBackupFolderChosen,
                            onToggleWeeklyAutoBackup = vm::toggleWeeklyAutoBackup,
                            onRunBackupNow = vm::runBackupNow,
                            onToggleAutoRolloverBudgets = vm::setAutoRolloverBudgetsEnabled,
                            onToggleDynamicColor = vm::setDynamicColorEnabled,
                            onToggleBudgetAlerts = vm::setBudgetAlertsEnabled,
                            onToggleMonthEndSummary = vm::setMonthEndSummaryEnabled,
                            onOpenWallets = { navController.navigate(WalletsRoute) },
                            onOpenDataHealth = { navController.navigate(DataHealthRoute) },
                            onReplayOnboarding = vm::replayOnboarding
                        )
                    }
                }
            }
        }
    }
}
