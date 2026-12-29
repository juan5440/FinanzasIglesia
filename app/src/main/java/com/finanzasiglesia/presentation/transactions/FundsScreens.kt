package com.finanzasiglesia.presentation.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finanzasiglesia.domain.model.Department
import com.finanzasiglesia.domain.model.DepartmentStatus
import com.finanzasiglesia.domain.model.Fund
import com.finanzasiglesia.domain.model.FundDraft
import com.finanzasiglesia.domain.model.FundStatus
import com.finanzasiglesia.domain.model.FundUpdateDraft
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.UserSession
import com.finanzasiglesia.domain.repository.DepartmentRepository
import com.finanzasiglesia.domain.repository.FundRepository
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.usecase.CreateFundUseCase
import com.finanzasiglesia.domain.usecase.RegisterTransferUseCase
import com.finanzasiglesia.domain.usecase.UpdateFundUseCase
import com.finanzasiglesia.util.userMessage
import com.finanzasiglesia.presentation.components.AppCard
import com.finanzasiglesia.presentation.components.AppDropdown
import com.finanzasiglesia.presentation.components.AppPage
import com.finanzasiglesia.presentation.components.AppTextField
import com.finanzasiglesia.presentation.components.CheckRow
import com.finanzasiglesia.presentation.components.ChipBadge
import com.finanzasiglesia.presentation.components.DateField
import com.finanzasiglesia.presentation.components.DividerSpaced
import com.finanzasiglesia.presentation.components.DropdownOption
import com.finanzasiglesia.presentation.components.EmptyState
import com.finanzasiglesia.presentation.components.ErrorBanner
import com.finanzasiglesia.presentation.components.InfoBanner
import com.finanzasiglesia.presentation.components.LabelValue
import com.finanzasiglesia.presentation.components.LoadingBox
import com.finanzasiglesia.presentation.components.MainTab
import com.finanzasiglesia.presentation.components.PrimaryButton
import com.finanzasiglesia.presentation.components.SectionTitle
import com.finanzasiglesia.presentation.components.SecondaryButton
import com.finanzasiglesia.presentation.components.TabScaffold
import com.finanzasiglesia.presentation.navigation.stringArg
import com.finanzasiglesia.presentation.theme.Green
import com.finanzasiglesia.presentation.theme.Muted
import com.finanzasiglesia.presentation.theme.Navy
import com.finanzasiglesia.presentation.theme.Red
import com.finanzasiglesia.presentation.theme.SoftGray
import com.finanzasiglesia.util.DateUtils
import com.finanzasiglesia.util.Money
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

// ===================== Lista de fondos =====================

data class FundsUiState(
    val loading: Boolean = true,
    val session: UserSession? = null,
    val funds: List<Fund> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FundsViewModel @Inject constructor(
    sessionRepository: SessionRepository,
    departmentRepository: DepartmentRepository,
    fundRepository: FundRepository
) : ViewModel() {

    val state: StateFlow<FundsUiState> = sessionRepository.session
        .flatMapLatest { s ->
            if (s == null) {
                flowOf(FundsUiState(loading = false))
            } else {
                combine(
                    departmentRepository.observeDepartments(s.churchId),
                    fundRepository.observeFunds(s.churchId)
                ) { departments, funds ->
                    val activeDeptIds = departments
                        .filter { it.id in s.accessibleDepartmentIds && it.status == DepartmentStatus.ACTIVO }
                        .map { it.id }
                        .toSet()
                    FundsUiState(
                        loading = false,
                        session = s,
                        funds = funds.filter { it.departmentId in activeDeptIds }
                            .sortedWith(compareBy({ it.departmentName }, { it.status != FundStatus.ACTIVO }, { it.name }))
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FundsUiState())
}

@Composable
fun FundsScreen(
    onSelectTab: (String) -> Unit,
    onNewFund: (String?) -> Unit,
    onEditFund: (String) -> Unit,
    onTransfer: () -> Unit,
    viewModel: FundsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val session = state.session
    val canManage = session?.can(PermissionCode.ADMINISTRAR_FONDOS) == true
    val activeFunds = state.funds.filter { it.status == FundStatus.ACTIVO }
    val totalBalance = activeFunds.sumOf { it.balanceCents }

    TabScaffold(
        selected = MainTab.FONDOS,
        onSelect = { onSelectTab(it.route) },
        title = "Fondos",
        subtitle = if (state.loading) null else "${activeFunds.size} fondo(s) activo(s) · ${Money.format(totalBalance)}",
        scrollable = true
    ) {
        Surface(color = Navy, shape = RoundedCornerShape(18.dp)) {
            Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Saldo total en fondos activos", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f))
                Text(Money.format(totalBalance), style = MaterialTheme.typography.displaySmall, color = Color.White)
                Text(
                    "El saldo de cada fondo = saldo inicial + ingresos − egresos + transferencias recibidas − transferencias enviadas (solo movimientos Confirmados).",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }
        }

        if (session == null) {
            ErrorBanner("La sesión no está disponible. Inicie sesión nuevamente.")
            return@TabScaffold
        }

        if (canManage) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(
                    text = "Nuevo fondo",
                    onClick = { onNewFund(null) },
                    modifier = Modifier.weight(1f),
                    icon = Icons.Filled.Add
                )
                SecondaryButton(
                    text = "Transferir",
                    onClick = onTransfer,
                    modifier = Modifier.weight(1f),
                    enabled = activeFunds.size >= 2,
                    icon = Icons.Filled.SwapHoriz
                )
            }
            if (activeFunds.size < 2) {
                Text(
                    "Para transferir necesita al menos dos fondos activos en los departamentos a los que tiene acceso.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted
                )
            }
        }

        when {
            state.loading -> LoadingBox()
            state.funds.isEmpty() -> AppCard {
                EmptyState(
                    title = "Sin fondos disponibles",
                    message = if (canManage)
                        "Cree el primer fondo para un departamento activo. El saldo inicial es el dinero realmente disponible al momento de iniciar el control."
                    else "No hay fondos en los departamentos a los que tiene acceso. Solicite al tesorero o administrador que cree fondos y lo asigne a un departamento.",
                    icon = Icons.Filled.AccountBalanceWallet
                )
            }
            else -> {
                state.funds.groupBy { it.departmentName }.forEach { (deptName, funds) ->
                    SectionTitle(deptName)
                    funds.forEach { fund ->
                        FundCard(fund = fund, canManage = canManage, onEdit = { onEditFund(fund.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun FundCard(fund: Fund, canManage: Boolean, onEdit: () -> Unit) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(fund.name, style = MaterialTheme.typography.titleMedium, color = Navy, modifier = Modifier.weight(1f))
            if (fund.status == FundStatus.INACTIVO) {
                ChipBadge("Inactivo", background = SoftGray, foreground = Muted)
            }
        }
        if (fund.description.isNotBlank()) {
            Text(fund.description, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Saldo actual", style = MaterialTheme.typography.bodySmall, color = Muted)
            Text(
                Money.format(fund.balanceCents),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = if (fund.balanceCents < 0) Red else Navy
            )
        }
        DividerSpaced()
        LabelValue("Saldo inicial", Money.format(fund.initialBalanceCents))
        LabelValue("Ingresos confirmados", "+${Money.format(fund.totalIncomeCents)}", Green)
        LabelValue("Egresos confirmados", "−${Money.format(fund.totalExpenseCents)}", Red)
        LabelValue("Transferencias recibidas", "+${Money.format(fund.transferInCents)}", Green)
        LabelValue("Transferencias enviadas", "−${Money.format(fund.transferOutCents)}", Red)
        LabelValue("Movimiento neto", Money.formatSigned(fund.netMovementCents), bold = true)
        if (canManage) {
            Spacer(Modifier.height(2.dp))
            SecondaryButton(text = "Editar fondo", onClick = onEdit, modifier = Modifier.fillMaxWidth())
        }
    }
}

// ===================== Formulario de fondo =====================

data class FundFormUiState(
    val loading: Boolean = true,
    val fundId: String = "",
    val editing: Boolean = false,
    val name: String = "",
    val description: String = "",
    val initialBalanceInput: String = "0.00",
    val departmentId: String = "",
    val departments: List<Department> = emptyList(),
    val active: Boolean = true,
    val saving: Boolean = false,
    val loadError: String? = null,
    val actionError: String? = null,
    val done: Boolean = false
)

@HiltViewModel
class FundFormViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val sessionRepository: SessionRepository,
    private val departmentRepository: DepartmentRepository,
    private val fundRepository: FundRepository,
    private val createFundUseCase: CreateFundUseCase,
    private val updateFundUseCase: UpdateFundUseCase
) : ViewModel() {

    private val _state = MutableStateFlow(FundFormUiState())
    val state: StateFlow<FundFormUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val session = sessionRepository.currentSession()
        if (session == null) {
            _state.update { it.copy(loading = false, loadError = "La sesión expiró. Inicie sesión nuevamente.") }
            return
        }
        if (!session.can(PermissionCode.ADMINISTRAR_FONDOS)) {
            _state.update { it.copy(loading = false, loadError = "No tiene permiso para: ${PermissionCode.ADMINISTRAR_FONDOS.label}.") }
            return
        }
        val departments = departmentRepository.getDepartments(session.churchId)
            .filter { it.id in session.accessibleDepartmentIds && it.status == DepartmentStatus.ACTIVO }
            .sortedBy { it.name }
        val fundId = savedStateHandle.stringArg("fundId")
        if (fundId.isNotBlank()) {
            val fund = fundRepository.getFund(fundId)
            if (fund == null || fund.churchId != session.churchId) {
                _state.update { it.copy(loading = false, loadError = "Fondo no encontrado.") }
                return
            }
            if (!session.can(PermissionCode.ADMINISTRAR_FONDOS)) {
                _state.update { it.copy(loading = false, loadError = "No tiene permiso para editar este fondo.") }
                return
            }
            _state.update {
                it.copy(
                    loading = false,
                    fundId = fund.id,
                    editing = true,
                    name = fund.name,
                    description = fund.description,
                    departmentId = fund.departmentId,
                    active = fund.status == FundStatus.ACTIVO,
                    departments = departments,
                    loadError = if (departments.isEmpty()) "El departamento del fondo está inactivo o no tiene acceso." else null
                )
            }
            return
        }
        if (departments.isEmpty()) {
            _state.update {
                it.copy(
                    loading = false,
                    loadError = "No hay departamentos activos a los que tenga acceso. Cree o active un departamento primero."
                )
            }
            return
        }
        val requestedDept = savedStateHandle.stringArg("deptId")
        val deptId = departments.firstOrNull { it.id == requestedDept }?.id ?: departments.first().id
        _state.update { it.copy(loading = false, departments = departments, departmentId = deptId) }
    }

    fun onName(v: String) = _state.update { it.copy(name = v, actionError = null) }
    fun onDescription(v: String) = _state.update { it.copy(description = v, actionError = null) }
    fun onInitialBalance(v: String) = _state.update { it.copy(initialBalanceInput = v.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(15), actionError = null) }
    fun onDepartment(v: String) = _state.update { it.copy(departmentId = v, actionError = null) }
    fun onActive(v: Boolean) = _state.update { it.copy(active = v, actionError = null) }

    fun save() {
        val s = _state.value
        if (s.saving || s.done || s.loadError != null) return
        if (s.name.trim().length < 3) {
            _state.update { it.copy(actionError = "El nombre del fondo debe tener al menos 3 caracteres.") }
            return
        }
        if (!s.editing) {
            val cents = Money.parseToCents(s.initialBalanceInput.trim())
            if (cents == null || cents < 0) {
                _state.update { it.copy(actionError = "El saldo inicial no es un monto válido. Use por ejemplo 150.00.") }
                return
            }
            if (s.departmentId.isBlank()) {
                _state.update { it.copy(actionError = "Seleccione el departamento del fondo.") }
                return
            }
        }
        viewModelScope.launch {
            _state.update { it.copy(saving = true, actionError = null) }
            val result = if (s.editing) {
                updateFundUseCase(
                    s.fundId,
                    FundUpdateDraft(
                        name = s.name,
                        description = s.description,
                        status = if (s.active) FundStatus.ACTIVO else FundStatus.INACTIVO
                    )
                )
            } else {
                createFundUseCase(s.departmentId, FundDraft(s.name, s.description, s.initialBalanceInput))
            }
            result.fold(
                onSuccess = { _state.update { it.copy(saving = false, done = true) } },
                onFailure = { e -> _state.update { it.copy(saving = false, actionError = e.userMessage()) } }
            )
        }
    }
}

@Composable
fun FundFormScreen(
    onBack: () -> Unit,
    viewModel: FundFormViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onBack() }

    AppPage(
        title = if (state.editing) "Editar fondo" else "Nuevo fondo",
        subtitle = state.name.takeIf { state.editing && it.isNotBlank() },
        onBack = onBack
    ) {
        if (state.loading) {
            LoadingBox()
            return@AppPage
        }
        state.loadError?.let {
            ErrorBanner(it)
            SecondaryButton(text = "Volver", onClick = onBack, modifier = Modifier.fillMaxWidth())
            return@AppPage
        }
        state.actionError?.let { ErrorBanner(it) }

        AppTextField(state.name, viewModel::onName, "Nombre del fondo")
        AppTextField(state.description, viewModel::onDescription, "Descripción (opcional)", singleLine = false, minLines = 2)
        if (state.editing) {
            InfoBanner("El saldo inicial y el departamento no se modifican después de crear el fondo para preservar la trazabilidad. El saldo se calcula con los movimientos confirmados.")
            CheckRow(
                checked = state.active,
                onCheckedChange = viewModel::onActive,
                title = "Fondo activo",
                subtitle = "Un fondo inactivo no permite nuevos movimientos, pero conserva su historial y su saldo."
            )
        } else {
            AppDropdown(
                label = "Departamento",
                selected = state.departmentId.takeIf { it.isNotBlank() },
                options = state.departments.map { DropdownOption(it.id, it.name) },
                onSelect = viewModel::onDepartment
            )
            AppTextField(
                value = state.initialBalanceInput,
                onValueChange = viewModel::onInitialBalance,
                label = "Saldo inicial (USD)",
                prefix = "$",
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                supportingText = "Dinero realmente disponible en el fondo al momento de iniciar el control. No puede ser negativo."
            )
            InfoBanner("El saldo inicial no podrá editarse después de crear el fondo. Verifique el monto antes de guardar.")
        }
        PrimaryButton(
            text = if (state.editing) "Guardar cambios" else "Crear fondo",
            onClick = viewModel::save,
            loading = state.saving,
            enabled = !state.done
        )
    }
}

// ===================== Transferencia entre fondos =====================

data class TransferUiState(
    val loading: Boolean = true,
    val funds: List<Fund> = emptyList(),
    val sourceFundId: String = "",
    val destinationFundId: String = "",
    val date: LocalDate = DateUtils.today(),
    val amountInput: String = "",
    val description: String = "",
    val observations: String = "",
    val saving: Boolean = false,
    val loadError: String? = null,
    val actionError: String? = null,
    val done: Boolean = false
)

@HiltViewModel
class TransferViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val fundRepository: FundRepository,
    private val registerTransferUseCase: RegisterTransferUseCase
) : ViewModel() {

    private val _state = MutableStateFlow(TransferUiState())
    val state: StateFlow<TransferUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val session = sessionRepository.currentSession()
            if (session == null) {
                _state.update { it.copy(loading = false, loadError = "La sesión expiró. Inicie sesión nuevamente.") }
                return@launch
            }
            if (!session.can(PermissionCode.ADMINISTRAR_FONDOS)) {
                _state.update { it.copy(loading = false, loadError = "No tiene permiso para: ${PermissionCode.ADMINISTRAR_FONDOS.label}.") }
                return@launch
            }
            val funds = fundRepository.getFunds(session.churchId)
                .filter { it.departmentId in session.accessibleDepartmentIds && it.status == FundStatus.ACTIVO }
                .sortedWith(compareBy({ it.departmentName }, { it.name }))
            if (funds.size < 2) {
                _state.update {
                    it.copy(
                        loading = false,
                        funds = funds,
                        loadError = "Se necesitan al menos dos fondos activos en los departamentos a los que tiene acceso para realizar una transferencia."
                    )
                }
                return@launch
            }
            _state.update {
                it.copy(
                    loading = false,
                    funds = funds,
                    sourceFundId = funds[0].id,
                    destinationFundId = funds[1].id
                )
            }
        }
    }

    fun onSource(id: String) = _state.update { s ->
        s.copy(
            sourceFundId = id,
            destinationFundId = if (s.destinationFundId == id) s.funds.firstOrNull { it.id != id }?.id.orEmpty() else s.destinationFundId,
            actionError = null
        )
    }

    fun onDestination(id: String) = _state.update { s ->
        s.copy(
            destinationFundId = id,
            sourceFundId = if (s.sourceFundId == id) s.funds.firstOrNull { it.id != id }?.id.orEmpty() else s.sourceFundId,
            actionError = null
        )
    }

    fun onDate(d: LocalDate) = _state.update { it.copy(date = d, actionError = null) }
    fun onAmount(v: String) = _state.update { it.copy(amountInput = v.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(15), actionError = null) }
    fun onDescription(v: String) = _state.update { it.copy(description = v, actionError = null) }
    fun onObservations(v: String) = _state.update { it.copy(observations = v, actionError = null) }

    fun submit() {
        val s = _state.value
        if (s.saving || s.done || s.loadError != null) return
        val error = when {
            s.sourceFundId.isBlank() || s.destinationFundId.isBlank() -> "Seleccione el fondo de origen y el fondo de destino."
            s.sourceFundId == s.destinationFundId -> "El fondo de origen y el de destino deben ser diferentes."
            s.description.trim().length < 3 -> "La descripción debe tener al menos 3 caracteres."
            (Money.parseToCents(s.amountInput.trim()) ?: 0L) <= 0L -> "El monto no es válido. Escríbalo como 125.50 (mayor que cero)."
            s.funds.firstOrNull { it.id == s.sourceFundId }?.let { (Money.parseToCents(s.amountInput.trim()) ?: 0L) > it.balanceCents } == true ->
                "El fondo de origen no tiene saldo suficiente para la transferencia."
            else -> null
        }
        if (error != null) {
            _state.update { it.copy(actionError = error) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(saving = true, actionError = null) }
            registerTransferUseCase(
                sourceFundId = s.sourceFundId,
                destinationFundId = s.destinationFundId,
                date = s.date,
                amountInput = s.amountInput,
                description = s.description,
                observations = s.observations.ifBlank { null }
            ).fold(
                onSuccess = { _state.update { it.copy(saving = false, done = true) } },
                onFailure = { e -> _state.update { it.copy(saving = false, actionError = e.userMessage()) } }
            )
        }
    }
}

@Composable
fun TransferScreen(
    onBack: () -> Unit,
    viewModel: TransferViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onBack() }

    AppPage(title = "Transferir entre fondos", subtitle = "Genera un movimiento de salida y uno de entrada", onBack = onBack) {
        if (state.loading) {
            LoadingBox()
            return@AppPage
        }
        state.loadError?.let {
            ErrorBanner(it)
            SecondaryButton(text = "Volver", onClick = onBack, modifier = Modifier.fillMaxWidth())
            return@AppPage
        }
        state.actionError?.let { ErrorBanner(it) }

        val source = state.funds.firstOrNull { it.id == state.sourceFundId }
        val destination = state.funds.firstOrNull { it.id == state.destinationFundId }
        val amount = Money.parseToCents(state.amountInput.trim())

        InfoBanner("La transferencia mueve dinero entre dos fondos de la iglesia. Se crean dos movimientos enlazados: Transferencia enviada (origen) y Transferencia recibida (destino). Si se anula, se anulan ambas partes y quedan visibles.")
        AppDropdown(
            label = "Fondo de origen",
            selected = state.sourceFundId.takeIf { it.isNotBlank() },
            options = state.funds.map { DropdownOption(it.id, "${it.departmentName} · ${it.name} — ${Money.format(it.balanceCents)}") },
            onSelect = viewModel::onSource
        )
        AppDropdown(
            label = "Fondo de destino",
            selected = state.destinationFundId.takeIf { it.isNotBlank() },
            options = state.funds.filter { it.id != state.sourceFundId }.map { DropdownOption(it.id, "${it.departmentName} · ${it.name} — ${Money.format(it.balanceCents)}") },
            onSelect = viewModel::onDestination
        )
        DateField("Fecha contable", state.date, viewModel::onDate)
        AppTextField(
            value = state.amountInput,
            onValueChange = viewModel::onAmount,
            label = "Monto a transferir (USD)",
            prefix = "$",
            keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal
        )
        AppTextField(state.description, viewModel::onDescription, "Descripción (ej.: Traslado para actividad de jóvenes)")
        AppTextField(state.observations, viewModel::onObservations, "Observaciones (opcional)", singleLine = false, minLines = 2)

        if (source != null) {
            Surface(color = Color(0xFFEAF1F9), shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LabelValue("Origen", "${source.departmentName} · ${source.name}")
                    LabelValue("Saldo actual origen", Money.format(source.balanceCents))
                    if (amount != null && amount > 0) {
                        val after = source.balanceCents - amount
                        LabelValue(
                            "Saldo estimado después",
                            Money.format(after),
                            valueColor = if (after < 0) Red else Navy,
                            bold = true
                        )
                    }
                    destination?.let { LabelValue("Destino", "${it.departmentName} · ${it.name}") }
                }
            }
        }
        if (source != null && amount != null && amount > source.balanceCents) {
            ErrorBanner("El fondo de origen no tiene saldo suficiente. Las transferencias no pueden dejar un fondo con saldo negativo.")
        }
        PrimaryButton(
            text = "Registrar transferencia",
            onClick = viewModel::submit,
            loading = state.saving,
            enabled = !state.done
        )
        Text(
            "La fecha debe estar cubierta por un período financiero abierto. Las transferencias no se corrigen directamente: si se equivocó, anúlela y registre una nueva.",
            style = MaterialTheme.typography.bodySmall,
            color = Muted
        )
    }
}
