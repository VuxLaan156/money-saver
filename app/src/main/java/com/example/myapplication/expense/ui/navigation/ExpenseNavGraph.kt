package com.example.myapplication.expense.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.ui.budget.BudgetScreen
import com.example.myapplication.expense.ui.budget.DashboardBudgetAlertsBanner
import com.example.myapplication.expense.ui.dashboard.DashboardScreen
import com.example.myapplication.expense.ui.settings.DemoSimulatorSection
import com.example.myapplication.expense.ui.settings.SettingsScreen
import com.example.myapplication.expense.ui.transaction.TransactionEditorScreen
import com.example.myapplication.expense.ui.transaction.TransactionLedgerScreen

object ExpenseRoutes {
    const val DASHBOARD = "dashboard"
    const val LEDGER = "ledger"
    const val BUDGET = "budget"
    const val SETTINGS = "settings"
    const val TRANSACTION_NEW = "transaction/new"
    const val TRANSACTION_EDIT = "transaction/edit/{transactionId}"

    fun editTransaction(id: String) = "transaction/edit/$id"
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val bottomTabs = listOf(
    BottomNavTab(ExpenseRoutes.DASHBOARD, "Tổng quan", Icons.Default.PieChart),
    BottomNavTab(ExpenseRoutes.LEDGER, "Sổ thu chi", Icons.AutoMirrored.Filled.List),
    BottomNavTab(ExpenseRoutes.BUDGET, "Ngân sách", Icons.Default.AccountBalanceWallet),
    BottomNavTab(ExpenseRoutes.SETTINGS, "Cài đặt", Icons.Default.Settings),
)

@Composable
fun ExpenseNavGraph(
    budgetScreenContent: @Composable () -> Unit = { BudgetScreen() },
    budgetAlertsBanner: (@Composable () -> Unit)? = { DashboardBudgetAlertsBanner() },
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    var selectedCategoryFilter by rememberSaveable { mutableStateOf<ExpenseCategory?>(null) }
    var periodStart by rememberSaveable { mutableStateOf(0L) }
    var periodEnd by rememberSaveable { mutableStateOf(0L) }

    val showBottomBar = currentRoute in bottomTabs.map { it.route }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomTabs.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                if (tab.route == ExpenseRoutes.LEDGER) {
                                    selectedCategoryFilter = null
                                }
                                navController.navigate(tab.route) {
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = ExpenseRoutes.DASHBOARD,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(ExpenseRoutes.DASHBOARD) {
                DashboardScreen(
                    budgetAlertsBanner = budgetAlertsBanner,
                    onCategoryClick = { category, period ->
                        periodStart = period.startInclusiveUtcMs
                        periodEnd = period.endExclusiveUtcMs
                        selectedCategoryFilter = category
                        navController.navigate(ExpenseRoutes.LEDGER) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(ExpenseRoutes.LEDGER) {
                TransactionLedgerScreen(
                    initialCategoryFilter = selectedCategoryFilter,
                    period = periodStart until periodEnd,
                    onClearFilter = { selectedCategoryFilter = null },
                    onAddClick = { navController.navigate(ExpenseRoutes.TRANSACTION_NEW) },
                    onTransactionClick = { tx ->
                        navController.navigate(ExpenseRoutes.editTransaction(tx.id))
                    },
                )
            }
            composable(ExpenseRoutes.BUDGET) {
                budgetScreenContent()
            }
            composable(ExpenseRoutes.SETTINGS) {
                SettingsScreen(
                    demoSection = { DemoSimulatorSection() },
                )
            }
            composable(ExpenseRoutes.TRANSACTION_NEW) {
                TransactionEditorScreen(
                    transactionId = null,
                    onDone = { navController.popBackStack() },
                )
            }
            composable(
                route = ExpenseRoutes.TRANSACTION_EDIT,
                arguments = listOf(navArgument("transactionId") { type = NavType.StringType }),
            ) { entry ->
                val id = entry.arguments?.getString("transactionId")
                TransactionEditorScreen(
                    transactionId = id,
                    onDone = { navController.popBackStack() },
                )
            }
        }
    }
}
