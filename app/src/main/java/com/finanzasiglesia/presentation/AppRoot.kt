package com.finanzasiglesia.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.finanzasiglesia.domain.repository.ChurchRepository
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.presentation.admin.AuditScreen
import com.finanzasiglesia.presentation.admin.CategoriesScreen
import com.finanzasiglesia.presentation.admin.ChurchSettingsScreen
import com.finanzasiglesia.presentation.admin.DepartmentsScreen
import com.finanzasiglesia.presentation.admin.PeriodsScreen
import com.finanzasiglesia.presentation.admin.UserFormScreen
import com.finanzasiglesia.presentation.admin.UsersScreen
import com.finanzasiglesia.presentation.auth.LoginScreen
import com.finanzasiglesia.presentation.auth.RegisterScreen
import com.finanzasiglesia.presentation.auth.SelectDepartmentScreen
import com.finanzasiglesia.presentation.auth.SplashScreen
import com.finanzasiglesia.presentation.auth.WelcomeScreen
import com.finanzasiglesia.presentation.backup.BackupsScreen
import com.finanzasiglesia.presentation.misc.AboutScreen
import com.finanzasiglesia.presentation.misc.ProfileScreen
import com.finanzasiglesia.presentation.navigation.Routes
import com.finanzasiglesia.presentation.reports.ReportsScreen
import com.finanzasiglesia.presentation.sync.SyncScreen
import com.finanzasiglesia.presentation.transactions.DashboardScreen
import com.finanzasiglesia.presentation.transactions.FundFormScreen
import com.finanzasiglesia.presentation.transactions.FundsScreen
import com.finanzasiglesia.presentation.transactions.MoreScreen
import com.finanzasiglesia.presentation.transactions.TransactionDetailScreen
import com.finanzasiglesia.presentation.transactions.TransactionFormScreen
import com.finanzasiglesia.presentation.transactions.TransactionsScreen
import com.finanzasiglesia.presentation.theme.FinanzasTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

sealed interface RootState {
    data object Loading : RootState
    data object Setup : RootState
    data object Login : RootState
    data object SelectDepartment : RootState
    data object Authenticated : RootState
}

@HiltViewModel
class RootViewModel @Inject constructor(
    sessionRepository: SessionRepository,
    churchRepository: ChurchRepository
) : ViewModel() {
    val state: StateFlow<RootState> = combine(
        sessionRepository.session,
        churchRepository.observeChurches()
    ) { session, churches ->
        when {
            session != null && session.activeDepartmentId == null &&
                (!session.isAdmin || session.accessibleDepartments.size > 1) -> RootState.SelectDepartment
            session != null -> RootState.Authenticated
            churches.isEmpty() -> RootState.Setup
            else -> RootState.Login
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, RootState.Loading)
}

@Composable
fun AppRoot(rootViewModel: RootViewModel = hiltViewModel()) {
    val state by rootViewModel.state.collectAsStateWithLifecycle()
    val nav = rememberNavController()

    LaunchedEffect(state) {
        val current = nav.currentDestination?.route
        val authScreens = setOf(
            Routes.SPLASH, Routes.WELCOME, Routes.REGISTER, Routes.LOGIN, Routes.SELECT_DEPARTMENT
        )
        when (state) {
            RootState.Loading -> Unit
            RootState.SelectDepartment -> {
                if (current != Routes.SELECT_DEPARTMENT) {
                    nav.navigate(Routes.SELECT_DEPARTMENT) { popUpTo(0) { inclusive = true }; launchSingleTop = true }
                }
            }
            RootState.Authenticated -> {
                if (current == null || current in authScreens) {
                    nav.navigate(Routes.INICIO) { popUpTo(0) { inclusive = true }; launchSingleTop = true }
                }
            }
            RootState.Setup -> {
                if (current != Routes.WELCOME && current != Routes.REGISTER && current != Routes.LOGIN) {
                    nav.navigate(Routes.WELCOME) { popUpTo(0) { inclusive = true } }
                }
            }
            RootState.Login -> {
                if (current != Routes.LOGIN && current != Routes.WELCOME && current != Routes.REGISTER) {
                    nav.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                }
            }
        }
    }

    fun navigateTab(route: String) {
        if (nav.currentDestination?.route == route) return
        nav.navigate(route) {
            popUpTo(Routes.INICIO) { inclusive = route == Routes.INICIO }
            launchSingleTop = true
        }
    }

    FinanzasTheme {
        NavHost(navController = nav, startDestination = Routes.SPLASH) {
            composable(Routes.SPLASH) { SplashScreen() }
            composable(Routes.WELCOME) {
                WelcomeScreen(
                    onRegister = { nav.navigate(Routes.REGISTER) },
                    onLogin = {
                        if (!nav.popBackStack(Routes.LOGIN, false)) {
                            nav.navigate(Routes.LOGIN)
                        }
                    }
                )
            }
            composable(Routes.REGISTER) {
                RegisterScreen(onBack = { nav.popBackStack() })
            }
            composable(Routes.LOGIN) {
                LoginScreen(onRegister = { nav.navigate(Routes.REGISTER) })
            }
            composable(Routes.SELECT_DEPARTMENT) {
                SelectDepartmentScreen()
            }

            composable(Routes.INICIO) {
                DashboardScreen(
                    onNavigateTab = { route -> navigateTab(route) },
                    onOpenTx = { nav.navigate(Routes.txDetail(it)) },
                    onOpenRoute = { nav.navigate(it) }
                )
            }
            composable(Routes.MOVIMIENTOS) {
                TransactionsScreen(
                    onSelectTab = { route -> navigateTab(route) },
                    onOpenTx = { nav.navigate(Routes.txDetail(it)) },
                    onNew = { type -> nav.navigate(Routes.txForm(type)) }
                )
            }
            composable(Routes.FONDOS) {
                FundsScreen(
                    onSelectTab = { route -> navigateTab(route) },
                    onNewFund = { dept -> nav.navigate(Routes.fundForm(deptId = dept)) },
                    onEditFund = { id -> nav.navigate(Routes.fundForm(fundId = id)) }
                )
            }
            composable(Routes.REPORTES) {
                ReportsScreen(onSelectTab = { route -> navigateTab(route) })
            }
            composable(Routes.MAS) {
                MoreScreen(
                    onSelectTab = { route -> navigateTab(route) },
                    onOpenRoute = { nav.navigate(it) }
                )
            }

            composable(
                Routes.TX_FORM,
                arguments = listOf(
                    navArgument("type") { type = NavType.StringType; defaultValue = "INGRESO" },
                    navArgument("originalId") { type = NavType.StringType; defaultValue = "" },
                    navArgument("deptId") { type = NavType.StringType; defaultValue = "" }
                )
            ) {
                TransactionFormScreen(onBack = { nav.popBackStack() })
            }
            composable(Routes.TX_DETAIL, arguments = listOf(navArgument("id") { type = NavType.StringType })) {
                TransactionDetailScreen(
                    onBack = { nav.popBackStack() },
                    onCorrect = { id -> nav.navigate(Routes.txForm("CORRECCION", originalId = id)) },
                    onOpenTx = { id -> nav.navigate(Routes.txDetail(id)) }
                )
            }
            composable(
                Routes.FUND_FORM,
                arguments = listOf(
                    navArgument("fundId") { type = NavType.StringType; defaultValue = "" },
                    navArgument("deptId") { type = NavType.StringType; defaultValue = "" }
                )
            ) {
                FundFormScreen(onBack = { nav.popBackStack() })
            }
            composable(Routes.DEPARTMENTS) { DepartmentsScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.USERS) {
                UsersScreen(
                    onBack = { nav.popBackStack() },
                    onNew = { nav.navigate(Routes.userForm()) },
                    onEdit = { id -> nav.navigate(Routes.userForm(id)) }
                )
            }
            composable(
                Routes.USER_FORM,
                arguments = listOf(navArgument("userId") { type = NavType.StringType; defaultValue = "" })
            ) {
                UserFormScreen(onBack = { nav.popBackStack() })
            }
            composable(Routes.CATEGORIES) { CategoriesScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.PERIODS) { PeriodsScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.AUDIT) { AuditScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.SYNC) { SyncScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.BACKUPS) { BackupsScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.CHURCH) { ChurchSettingsScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.PROFILE) { ProfileScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.ABOUT) { AboutScreen(onBack = { nav.popBackStack() }) }
        }
    }
}
