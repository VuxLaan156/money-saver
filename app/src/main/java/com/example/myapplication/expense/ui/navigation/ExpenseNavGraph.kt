package com.example.myapplication.expense.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.ui.budget.BudgetScreen
import com.example.myapplication.expense.ui.components.AppBottomNavigation
import com.example.myapplication.expense.ui.components.AppNavTabs
import com.example.myapplication.expense.ui.components.DailyReportBottomSheet
import com.example.myapplication.expense.ui.dashboard.DashboardScreen
import com.example.myapplication.expense.ui.settings.DemoSimulatorSection
import com.example.myapplication.expense.ui.settings.SettingsScreen
import com.example.myapplication.expense.ui.transaction.TransactionEditorScreen
import com.example.myapplication.expense.ui.transaction.TransactionLedgerScreen
import kotlinx.coroutines.launch

object ExpenseRoutes {
    const val DASHBOARD = AppNavTabs.ROUTE_DASHBOARD
    const val LEDGER = AppNavTabs.ROUTE_LEDGER
    const val BUDGET = AppNavTabs.ROUTE_BUDGET
    const val SETTINGS = AppNavTabs.ROUTE_SETTINGS
    const val TRANSACTION_NEW = "transaction/new"
    const val TRANSACTION_EDIT = "transaction/edit/{transactionId}"

    fun editTransaction(id: String) = "transaction/edit/$id"
}

@Composable
fun ExpenseNavGraph(
    budgetScreenContent: @Composable () -> Unit = { BudgetScreen() },
    budgetAlertsBanner: (@Composable () -> Unit)? = null,
    pendingEditTransactionId: String? = null,
    onConsumePendingEditTransaction: () -> Unit = {},
    pendingOpenDailyReport: Boolean = false,
    onConsumePendingDailyReport: () -> Unit = {},
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var selectedCategoryFilter by rememberSaveable { mutableStateOf<ExpenseCategory?>(null) }
    var periodStart by rememberSaveable { mutableStateOf(0L) }
    var periodEnd by rememberSaveable { mutableStateOf(0L) }
    var periodFilterLabel by rememberSaveable { mutableStateOf<String?>(null) }
    var showDailyReportSheet by remember { mutableStateOf(false) }

    LaunchedEffect(pendingEditTransactionId) {
        if (!pendingEditTransactionId.isNullOrBlank()) {
            navController.navigate(ExpenseRoutes.editTransaction(pendingEditTransactionId)) {
                launchSingleTop = true
            }
            onConsumePendingEditTransaction()
        }
    }

    LaunchedEffect(pendingOpenDailyReport) {
        if (pendingOpenDailyReport) {
            showDailyReportSheet = true
            onConsumePendingDailyReport()
        }
    }

    val showBottomBar = currentRoute in AppNavTabs.allRoutes

    fun navigateToTab(route: String) {
        snackbarHostState.currentSnackbarData?.dismiss()
        if (route == ExpenseRoutes.LEDGER && currentRoute != ExpenseRoutes.LEDGER) {
            selectedCategoryFilter = null
            periodStart = 0L
            periodEnd = 0L
            periodFilterLabel = null
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun showMessage(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                AppBottomNavigation(
                    currentRoute = currentRoute,
                    onNavigateTab = ::navigateToTab,
                    onAddClick = {
                        navController.navigate(ExpenseRoutes.TRANSACTION_NEW) {
                            launchSingleTop = true
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = ExpenseRoutes.DASHBOARD,
            enterTransition = { fadeIn(animationSpec = tween(200)) },
            exitTransition = { fadeOut(animationSpec = tween(180)) },
            popEnterTransition = { fadeIn(animationSpec = tween(200)) },
            popExitTransition = { fadeOut(animationSpec = tween(180)) },
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(ExpenseRoutes.DASHBOARD) {
                DashboardScreen(
                    budgetAlertsBanner = budgetAlertsBanner,
                    onCategoryClick = { category, period ->
                        snackbarHostState.currentSnackbarData?.dismiss()
                        periodStart = period.startInclusiveUtcMs
                        periodEnd = period.endExclusiveUtcMs
                        periodFilterLabel = period.labelVi
                        selectedCategoryFilter = category
                        navController.navigate(ExpenseRoutes.LEDGER) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onViewAllTransactionsClick = {
                        selectedCategoryFilter = null
                        periodStart = 0L
                        periodEnd = 0L
                        periodFilterLabel = null
                        navigateToTab(ExpenseRoutes.LEDGER)
                    },
                    onTransactionClick = { tx ->
                        navController.navigate(ExpenseRoutes.editTransaction(tx.id)) {
                            launchSingleTop = true
                        }
                    },
                    onViewBudgetClick = { navigateToTab(ExpenseRoutes.BUDGET) },
                    onAddTransactionClick = {
                        navController.navigate(ExpenseRoutes.TRANSACTION_NEW) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(ExpenseRoutes.LEDGER) {
                TransactionLedgerScreen(
                    initialCategoryFilter = selectedCategoryFilter,
                    period = if (periodEnd > periodStart) periodStart until periodEnd else Long.MIN_VALUE..Long.MAX_VALUE,
                    periodLabel = periodFilterLabel,
                    onClearFilter = {
                        selectedCategoryFilter = null
                        periodStart = 0L
                        periodEnd = 0L
                        periodFilterLabel = null
                    },
                    onAddClick = {
                        navController.navigate(ExpenseRoutes.TRANSACTION_NEW) {
                            launchSingleTop = true
                        }
                    },
                    onTransactionClick = { tx ->
                        navController.navigate(ExpenseRoutes.editTransaction(tx.id)) {
                            launchSingleTop = true
                        }
                    },
                    onShowMessage = ::showMessage,
                )
            }
            composable(ExpenseRoutes.BUDGET) {
                budgetScreenContent()
            }
            composable(ExpenseRoutes.SETTINGS) {
                SettingsScreen(
                    onOpenDailyReport = { showDailyReportSheet = true },
                    demoSection = { DemoSimulatorSection(onShowMessage = ::showMessage) },
                )
            }
            composable(ExpenseRoutes.TRANSACTION_NEW) {
                TransactionEditorScreen(
                    transactionId = null,
                    onDone = { resultMessage ->
                        if (resultMessage != null) showMessage(resultMessage)
                        navController.popBackStack()
                    },
                )
            }
            composable(
                route = ExpenseRoutes.TRANSACTION_EDIT,
                arguments = listOf(navArgument("transactionId") { type = NavType.StringType }),
            ) { entry ->
                val id = entry.arguments?.getString("transactionId")
                TransactionEditorScreen(
                    transactionId = id,
                    onDone = { resultMessage ->
                        if (resultMessage != null) showMessage(resultMessage)
                        navController.popBackStack()
                    },
                )
            }
        }
    }

    if (showDailyReportSheet) {
        DailyReportBottomSheet(onDismiss = { showDailyReportSheet = false })
    }
}
