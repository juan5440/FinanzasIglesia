package com.finanzasiglesia.presentation.transactions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Church
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finanzasiglesia.domain.model.DepartmentStatus
import com.finanzasiglesia.domain.model.Fund
import com.finanzasiglesia.domain.model.FundStatus
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.Transaction
import com.finanzasiglesia.domain.model.TransactionStatus
import com.finanzasiglesia.domain.model.TransactionType
import com.finanzasiglesia.domain.model.UserSession
import com.finanzasiglesia.domain.repository.DepartmentRepository
import com.finanzasiglesia.domain.repository.FundRepository
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.repository.TransactionRepository
import com.finanzasiglesia.domain.usecase.SwitchDepartmentUseCase
import com.finanzasiglesia.presentation.components.AppCard
import com.finanzasiglesia.presentation.components.EmptyState
import com.finanzasiglesia.presentation.components.MainTab
import com.finanzasiglesia.presentation.components.SectionTitle
import com.finanzasiglesia.presentation.components.TabScaffold
import com.finanzasiglesia.presentation.components.TransactionRow
import com.finanzasiglesia.presentation.navigation.Routes
import com.finanzasiglesia.presentation.theme.Gold
import com.finanzasiglesia.presentation.theme.Green
import com.finanzasiglesia.presentation.theme.Muted
import com.finanzasiglesia.presentation.theme.Navy
import com.finanzasiglesia.presentation.theme.Red
import com.finanzasiglesia.util.DateUtils
import com.finanzasiglesia.util.Money
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DashboardUiState(
    val loading: Boolean = true,
    val session: UserSession? = null,
    val activeFunds: List<Fund> = emptyList(),
    val totalBalanceCents: Long = 0L,
    val monthIncomeCents: Long = 0L,
    val monthExpenseCents: Long = 0L,
    val monthLabel: String = "",
    val recent: List<Transaction> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    sessionRepository: SessionRepository,
    departmentRepository: DepartmentRepository,
    fundRepository: FundRepository,
    transactionRepository: TransactionRepository,
    private val switchDepartmentUseCase: SwitchDepartmentUseCase
) : ViewModel() {

    fun switchDepartment() {
        viewModelScope.launch { switchDepartmentUseCase() }
    }

    val state: StateFlow<DashboardUiState> = sessionRepository.session
        .flatMapLatest { s ->
            if (s == null) {
                flowOf(DashboardUiState(loading = false))
            } else {
                combine(
                    departmentRepository.observeDepartments(s.churchId),
                    fundRepository.observeFunds(s.churchId),
                    transactionRepository.observeTransactions(s.churchId)
                ) { departments, funds, transactions ->
                    val ids = s.scopedDepartmentIds
                    val activeDeptIds = departments
                        .filter { it.id in ids && it.status == DepartmentStatus.ACTIVO }
                        .map { it.id }
                        .toSet()
                    val activeFunds = funds.filter { it.departmentId in activeDeptIds && it.status == FundStatus.ACTIVO }
                    val accessibleTx = transactions.filter { it.departmentId in ids }
                    val today = DateUtils.today()
                    val (mStart, mEnd) = DateUtils.monthRange(today)
                    val startMs = DateUtils.startOfDayUtc(mStart)
                    val endMs = DateUtils.endOfDayUtc(mEnd)
                    val monthTx = accessibleTx.filter {
                        it.status == TransactionStatus.CONFIRMADO && it.date in startMs..endMs
                    }
                    DashboardUiState(
                        loading = false,
                        session = s,
                        activeFunds = activeFunds,
                        totalBalanceCents = activeFunds.sumOf { it.balanceCents },
                        monthIncomeCents = monthTx.filter { it.type == TransactionType.INGRESO }.sumOf { it.amountCents },
                        monthExpenseCents = monthTx.filter { it.type == TransactionType.EGRESO }.sumOf { it.amountCents },
                        monthLabel = DateUtils.formatMonthYear(System.currentTimeMillis()),
                        recent = accessibleTx.sortedByDescending { it.createdAt }.take(6)
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState())
}

@Composable
fun DashboardScreen(
    onNavigateTab: (String) -> Unit,
    onOpenTx: (String) -> Unit,
    onOpenRoute: (String) -> Unit,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val session = state.session

    TabScaffold(
        selected = MainTab.INICIO,
        onSelect = { onNavigateTab(it.route) },
        title = "Inicio",
        subtitle = session?.let {
            val dept = it.activeDepartmentName?.let { name -> " · $name" }.orEmpty()
            "${it.churchName}$dept"
        },
        scrollable = true
    ) {
        // Cabecera de bienvenida
        Surface(color = Navy, shape = RoundedCornerShape(18.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(color = Gold, shape = RoundedCornerShape(50)) {
                        Icon(
                            Icons.Filled.Church, contentDescription = null, tint = Navy,
                            modifier = Modifier.padding(8.dp).size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Hola, ${session?.fullName?.substringBefore(' ') ?: "usuario"}",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            buildString {
                                append(session?.effectiveRole?.label ?: "")
                                session?.activeDepartmentName?.let { append(" · $it") }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (session != null && session.accessibleDepartments.size > 1) {
                        Surface(
                            onClick = viewModel::switchDepartment,
                            color = Gold,
                            shape = RoundedCornerShape(50)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.SwapHoriz, contentDescription = null, tint = Navy, modifier = Modifier.size(16.dp))
                                Text("Cambiar", style = MaterialTheme.typography.labelMedium, color = Navy, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Text(
                    session?.activeDepartmentName?.let { "Saldo disponible · $it" } ?: "Saldo total disponible",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.75f)
                )
                Text(
                    Money.format(state.totalBalanceCents),
                    style = MaterialTheme.typography.displaySmall,
                    color = Color.White
                )
                Text(
                    "Los fondos y movimientos mostrados pertenecen exclusivamente a este departamento.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }
        }

        // Resumen del mes
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AppCard(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, tint = Green, modifier = Modifier.size(18.dp))
                    Text("Entradas", style = MaterialTheme.typography.labelMedium, color = Muted)
                }
                Text(
                    Money.format(state.monthIncomeCents),
                    style = MaterialTheme.typography.titleMedium,
                    color = Green,
                    fontWeight = FontWeight.Bold
                )
                Text(state.monthLabel, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            AppCard(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.AutoMirrored.Filled.TrendingDown, contentDescription = null, tint = Red, modifier = Modifier.size(18.dp))
                    Text("Salidas", style = MaterialTheme.typography.labelMedium, color = Muted)
                }
                Text(
                    Money.format(state.monthExpenseCents),
                    style = MaterialTheme.typography.titleMedium,
                    color = Red,
                    fontWeight = FontWeight.Bold
                )
                Text(state.monthLabel, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // Acciones rápidas
        if (session != null) {
            SectionTitle("Acciones rápidas")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (session.can(PermissionCode.REGISTRAR_INGRESOS)) {
                    QuickAction(
                        icon = Icons.Filled.Add,
                        label = "Registrar entrada",
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenRoute(Routes.txForm("INGRESO")) }
                    )
                }
                if (session.can(PermissionCode.REGISTRAR_EGRESOS)) {
                    QuickAction(
                        icon = Icons.AutoMirrored.Filled.TrendingDown,
                        label = "Registrar salida",
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenRoute(Routes.txForm("EGRESO")) }
                    )
                }
            }
            if (session.can(PermissionCode.SINCRONIZAR)) {
                QuickAction(
                    icon = Icons.Filled.Sync,
                    label = "Sincronizar con otro dispositivo (red local)",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpenRoute(Routes.SYNC) }
                )
            }
        }

        // Fondos
        SectionTitle("Fondos activos")
        if (state.loading) {
            com.finanzasiglesia.presentation.components.LoadingBox()
        } else if (state.activeFunds.isEmpty()) {
            AppCard {
                EmptyState(
                    title = "No hay fondos activos disponibles",
                    message = if (session?.can(PermissionCode.ADMINISTRAR_FONDOS) == true)
                        "Cree un fondo desde la pestaña Fondos para comenzar a registrar movimientos."
                    else "Solicite al administrador o tesorero que cree y asigne fondos a su departamento.",
                    icon = Icons.Filled.AccountBalanceWallet
                )
            }
        } else {
            state.activeFunds.sortedWith(compareBy({ it.departmentName }, { it.name })).forEach { fund ->
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(color = Color(0xFFEAF1F9), shape = RoundedCornerShape(12.dp)) {
                            Icon(
                                Icons.Filled.AccountBalanceWallet, contentDescription = null, tint = Navy,
                                modifier = Modifier.padding(9.dp).size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(fund.name, style = MaterialTheme.typography.titleSmall, color = Navy, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(fund.departmentName, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                Money.format(fund.balanceCents),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (fund.balanceCents < 0) Red else Navy
                            )
                            Text(
                                "Inicial ${Money.format(fund.initialBalanceCents)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Muted
                            )
                        }
                    }
                }
            }
        }

        // Movimientos recientes
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SectionTitle("Movimientos recientes")
            TextButton(onClick = { onNavigateTab(Routes.MOVIMIENTOS) }) {
                Text("Ver todos", color = Navy, fontWeight = FontWeight.SemiBold)
            }
        }
        if (!state.loading && state.recent.isEmpty()) {
            AppCard {
                EmptyState(
                    title = "Aún no hay movimientos",
                    message = "Las entradas y salidas que registre aparecerán aquí, ordenadas por fecha de registro.",
                    icon = Icons.AutoMirrored.Filled.ReceiptLong
                )
            }
        } else {
            state.recent.forEach { tx ->
                TransactionRow(tx = tx, showDepartment = false, onClick = { onOpenTx(tx.id) })
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Los saldos se calculan dinámicamente: solo los movimientos en estado Confirmado afectan los fondos. Los movimientos corregidos y anulados se conservan para trazabilidad.",
            style = MaterialTheme.typography.bodySmall,
            color = Muted
        )
    }
}

@Composable
private fun QuickAction(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFD5DCE6))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = Navy, modifier = Modifier.size(20.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = Navy,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
