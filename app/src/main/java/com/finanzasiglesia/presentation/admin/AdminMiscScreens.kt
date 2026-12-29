package com.finanzasiglesia.presentation.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finanzasiglesia.data.synchronization.SyncEntityType
import com.finanzasiglesia.domain.model.AccountingPeriod
import com.finanzasiglesia.domain.model.AuditLog
import com.finanzasiglesia.domain.model.Church
import com.finanzasiglesia.domain.model.ChurchStatus
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.PeriodStatus
import com.finanzasiglesia.domain.model.TransactionCategory
import com.finanzasiglesia.domain.model.TransactionType
import com.finanzasiglesia.domain.model.UserSession
import com.finanzasiglesia.domain.repository.AuditRepository
import com.finanzasiglesia.domain.repository.CategoryRepository
import com.finanzasiglesia.domain.repository.ChurchRepository
import com.finanzasiglesia.domain.repository.PeriodRepository
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.usecase.CreateCategoryUseCase
import com.finanzasiglesia.domain.usecase.CreatePeriodUseCase
import com.finanzasiglesia.domain.usecase.SetCategoryActiveUseCase
import com.finanzasiglesia.domain.usecase.SetPeriodStatusUseCase
import com.finanzasiglesia.domain.usecase.UpdateChurchUseCase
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
import com.finanzasiglesia.presentation.components.PrimaryButton
import com.finanzasiglesia.presentation.components.SecondaryButton
import com.finanzasiglesia.presentation.components.SectionTitle
import com.finanzasiglesia.presentation.theme.Green
import com.finanzasiglesia.presentation.theme.GreenLight
import com.finanzasiglesia.presentation.theme.Muted
import com.finanzasiglesia.presentation.theme.Navy
import com.finanzasiglesia.presentation.theme.Red
import com.finanzasiglesia.presentation.theme.RedLight
import com.finanzasiglesia.presentation.theme.SoftGray
import com.finanzasiglesia.util.Constants
import com.finanzasiglesia.util.DateUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

// ===================== Categorías =====================

private data class CategoryForm(
    val name: String = "",
    val type: TransactionType = TransactionType.INGRESO,
    val saving: Boolean = false,
    val error: String? = null,
    val message: String? = null
)

data class CategoriesUiState(
    val loading: Boolean = true,
    val session: UserSession? = null,
    val categories: List<TransactionCategory> = emptyList(),
    val name: String = "",
    val type: TransactionType = TransactionType.INGRESO,
    val saving: Boolean = false,
    val error: String? = null,
    val message: String? = null
) {
    val canManage: Boolean get() = session?.can(PermissionCode.ADMINISTRAR_FONDOS) == true
    val incomeCategories: List<TransactionCategory> get() = categories.filter { it.type == TransactionType.INGRESO }
    val expenseCategories: List<TransactionCategory> get() = categories.filter { it.type == TransactionType.EGRESO }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CategoriesViewModel @Inject constructor(
    sessionRepository: SessionRepository,
    categoryRepository: CategoryRepository,
    private val createCategoryUseCase: CreateCategoryUseCase,
    private val setCategoryActiveUseCase: SetCategoryActiveUseCase
) : ViewModel() {

    private val form = MutableStateFlow(CategoryForm())
    private val data = sessionRepository.session.flatMapLatest { s ->
        if (s == null) flowOf(null)
        else categoryRepository.observeCategories(s.churchId).map { cats -> s to cats }
    }

    val state: StateFlow<CategoriesUiState> = combine(data, form) { pair, f ->
        if (pair == null) {
            CategoriesUiState(loading = false)
        } else {
            val (session, cats) = pair
            CategoriesUiState(
                loading = false,
                session = session,
                categories = cats.sortedWith(compareBy({ it.type != TransactionType.INGRESO }, { !it.active }, { it.name })),
                name = f.name,
                type = f.type,
                saving = f.saving,
                error = f.error,
                message = f.message
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoriesUiState())

    fun onName(v: String) = form.update { it.copy(name = v, error = null) }
    fun onType(t: TransactionType) = form.update { it.copy(type = t, error = null) }

    fun create() {
        val f = form.value
        if (f.saving) return
        viewModelScope.launch {
            form.update { it.copy(saving = true, error = null) }
            createCategoryUseCase(f.name, f.type).fold(
                onSuccess = { created ->
                    form.update {
                        it.copy(
                            saving = false,
                            name = "",
                            message = "Categoría \"${created.name}\" creada para ${created.type.label.lowercase()}s."
                        )
                    }
                },
                onFailure = { e -> form.update { it.copy(saving = false, error = e.userMessage()) } }
            )
        }
    }

    fun toggle(category: TransactionCategory) {
        viewModelScope.launch {
            form.update { it.copy(error = null) }
            setCategoryActiveUseCase(category.id, !category.active).fold(
                onSuccess = { updated ->
                    form.update {
                        it.copy(message = "Categoría \"${updated.name}\" ${if (updated.active) "activada" else "desactivada"}.")
                    }
                },
                onFailure = { e -> form.update { it.copy(error = e.userMessage()) } }
            )
        }
    }

    fun onMessageShown() = form.update { it.copy(message = null, error = null) }
}

@Composable
fun CategoriesScreen(
    onBack: () -> Unit,
    viewModel: CategoriesViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    AppPage(
        title = "Categorías",
        subtitle = state.session?.churchName,
        onBack = onBack,
        message = state.message,
        onMessageShown = viewModel::onMessageShown
    ) {
        if (state.loading) {
            LoadingBox()
            return@AppPage
        }
        if (state.session == null) {
            ErrorBanner("La sesión expiró. Inicie sesión nuevamente.")
            return@AppPage
        }
        state.error?.let { ErrorBanner(it) }
        InfoBanner(
            "Las categorías clasifican los ingresos y egresos en los reportes. Las categorías predeterminadas del sistema se pueden desactivar si su iglesia no las usa, pero no se eliminan para conservar el historial."
        )
        if (!state.canManage) {
            InfoBanner("Su usuario no tiene el permiso \"${PermissionCode.ADMINISTRAR_FONDOS.label}\". Puede consultar las categorías pero no modificarlas.")
        } else {
            SectionTitle("Nueva categoría")
            AppCard {
                AppTextField(state.name, viewModel::onName, "Nombre de la categoría (ej.: Ofrendas, Alquiler)")
                AppDropdown(
                    label = "Tipo",
                    selected = state.type,
                    options = listOf(
                        DropdownOption(TransactionType.INGRESO, "Ingreso"),
                        DropdownOption(TransactionType.EGRESO, "Egreso")
                    ),
                    onSelect = viewModel::onType
                )
                PrimaryButton(
                    text = "Agregar categoría",
                    onClick = viewModel::create,
                    loading = state.saving
                )
            }
        }

        SectionTitle("Categorías de ingreso (${state.incomeCategories.size})")
        if (state.incomeCategories.isEmpty()) {
            Text("No hay categorías de ingreso registradas.", style = MaterialTheme.typography.bodySmall, color = Muted)
        } else {
            state.incomeCategories.forEach { category ->
                CategoryCard(category, state.canManage, viewModel::toggle)
            }
        }
        SectionTitle("Categorías de egreso (${state.expenseCategories.size})")
        if (state.expenseCategories.isEmpty()) {
            Text("No hay categorías de egreso registradas.", style = MaterialTheme.typography.bodySmall, color = Muted)
        } else {
            state.expenseCategories.forEach { category ->
                CategoryCard(category, state.canManage, viewModel::toggle)
            }
        }
    }
}

@Composable
private fun CategoryCard(category: TransactionCategory, canManage: Boolean, onToggle: (TransactionCategory) -> Unit) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(category.name, style = MaterialTheme.typography.titleMedium, color = Navy, modifier = Modifier.weight(1f))
            if (category.isDefault) {
                ChipBadge("Predeterminada", background = SoftGray, foreground = Muted)
            }
            ChipBadge(
                if (category.active) "Activa" else "Inactiva",
                background = if (category.active) GreenLight else RedLight,
                foreground = if (category.active) Green else Red
            )
        }
        Text(
            if (category.active) "Disponible al registrar movimientos de ${category.type.label.lowercase()}." else "No aparece al crear movimientos nuevos; los movimientos históricos la conservan.",
            style = MaterialTheme.typography.bodySmall,
            color = Muted
        )
        if (canManage) {
            SecondaryButton(
                text = if (category.active) "Desactivar categoría" else "Activar categoría",
                onClick = { onToggle(category) },
                modifier = Modifier.fillMaxWidth(),
                danger = category.active
            )
        }
    }
}

// ===================== Períodos financieros =====================

private data class PeriodForm(
    val name: String = "Período ${DateUtils.today().year}",
    val startDate: LocalDate = DateUtils.yearRange(DateUtils.today().year).first,
    val endDate: LocalDate = DateUtils.yearRange(DateUtils.today().year).second,
    val creating: Boolean = false,
    val error: String? = null,
    val message: String? = null
)

data class PeriodsUiState(
    val loading: Boolean = true,
    val session: UserSession? = null,
    val periods: List<AccountingPeriod> = emptyList(),
    val name: String = "",
    val startDate: LocalDate = DateUtils.today(),
    val endDate: LocalDate = DateUtils.today(),
    val creating: Boolean = false,
    val error: String? = null,
    val message: String? = null
) {
    val isAdmin: Boolean get() = session?.isAdmin == true
    val hasOpenPeriod: Boolean get() = periods.any { it.status == PeriodStatus.ABIERTO }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PeriodsViewModel @Inject constructor(
    sessionRepository: SessionRepository,
    periodRepository: PeriodRepository,
    private val createPeriodUseCase: CreatePeriodUseCase,
    private val setPeriodStatusUseCase: SetPeriodStatusUseCase
) : ViewModel() {

    private val form = MutableStateFlow(PeriodForm())
    private val data = sessionRepository.session.flatMapLatest { s ->
        if (s == null) flowOf(null)
        else periodRepository.observePeriods(s.churchId).map { periods -> s to periods }
    }

    val state: StateFlow<PeriodsUiState> = combine(data, form) { pair, f ->
        if (pair == null) {
            PeriodsUiState(loading = false)
        } else {
            val (session, periods) = pair
            PeriodsUiState(
                loading = false,
                session = session,
                periods = periods.sortedByDescending { it.startDate },
                name = f.name,
                startDate = f.startDate,
                endDate = f.endDate,
                creating = f.creating,
                error = f.error,
                message = f.message
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PeriodsUiState())

    fun onName(v: String) = form.update { it.copy(name = v, error = null) }
    fun onStartDate(d: LocalDate) = form.update { it.copy(startDate = d, error = null) }
    fun onEndDate(d: LocalDate) = form.update { it.copy(endDate = d, error = null) }

    fun create() {
        val f = form.value
        if (f.creating) return
        if (f.startDate > f.endDate) {
            form.update { it.copy(error = "La fecha de inicio no puede ser posterior a la fecha de fin.") }
            return
        }
        viewModelScope.launch {
            form.update { it.copy(creating = true, error = null) }
            createPeriodUseCase(
                name = f.name,
                startDate = DateUtils.startOfDayUtc(f.startDate),
                endDate = DateUtils.endOfDayUtc(f.endDate)
            ).fold(
                onSuccess = { created ->
                    form.update {
                        it.copy(
                            creating = false,
                            name = "",
                            message = "Período \"${created.name}\" creado en estado ${created.status.label.lowercase()}."
                        )
                    }
                },
                onFailure = { e -> form.update { it.copy(creating = false, error = e.userMessage()) } }
            )
        }
    }

    fun setStatus(periodId: String, close: Boolean, reason: String?) {
        viewModelScope.launch {
            form.update { it.copy(error = null) }
            setPeriodStatusUseCase(periodId, close, reason).fold(
                onSuccess = { updated ->
                    form.update {
                        it.copy(message = "Período \"${updated.name}\" ${if (close) "cerrado" else "reabierto"}. El cambio quedó en auditoría.")
                    }
                },
                onFailure = { e -> form.update { it.copy(error = e.userMessage()) } }
            )
        }
    }

    fun onMessageShown() = form.update { it.copy(message = null, error = null) }
}

private data class PeriodAction(val period: AccountingPeriod, val close: Boolean)

@Composable
fun PeriodsScreen(
    onBack: () -> Unit,
    viewModel: PeriodsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var pending by remember { mutableStateOf<PeriodAction?>(null) }

    AppPage(
        title = "Períodos financieros",
        subtitle = state.session?.churchName,
        onBack = onBack,
        message = state.message,
        onMessageShown = viewModel::onMessageShown
    ) {
        if (state.loading) {
            LoadingBox()
            return@AppPage
        }
        if (state.session == null) {
            ErrorBanner("La sesión expiró. Inicie sesión nuevamente.")
            return@AppPage
        }
        state.error?.let { ErrorBanner(it) }
        if (!state.isAdmin) {
            InfoBanner("Solo el administrador general puede crear, cerrar o reabrir períodos financieros. Puede consultar los períodos existentes.")
        } else {
            InfoBanner(
                "Los movimientos solo pueden registrarse, corregirse o anularse si su fecha contable está dentro de un período Abierto. No se permiten períodos superpuestos. " +
                    "Cerrar un período lo bloquea para nuevos movimientos; reabrirlo requiere motivo y queda en auditoría."
            )
            if (!state.hasOpenPeriod && !state.loading) {
                ErrorBanner("No hay ningún período abierto: los usuarios no podrán registrar movimientos hasta que cree o reabra un período.")
            }
            SectionTitle("Nuevo período")
            AppCard {
                AppTextField(state.name, viewModel::onName, "Nombre del período (ej.: Período 2026)")
                DateField("Fecha de inicio", state.startDate, viewModel::onStartDate)
                DateField("Fecha de fin", state.endDate, viewModel::onEndDate)
                PrimaryButton(
                    text = "Crear período",
                    onClick = viewModel::create,
                    loading = state.creating
                )
            }
        }

        SectionTitle("Períodos registrados (${state.periods.size})")
        if (state.periods.isEmpty()) {
            AppCard {
                EmptyState(
                    title = "Sin períodos financieros",
                    message = "Cree un período abierto que cubra las fechas de los movimientos que desea registrar."
                )
            }
        } else {
            state.periods.forEach { period ->
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(period.name, style = MaterialTheme.typography.titleMedium, color = Navy, modifier = Modifier.weight(1f))
                        ChipBadge(
                            period.status.label,
                            background = if (period.status == PeriodStatus.ABIERTO) GreenLight else RedLight,
                            foreground = if (period.status == PeriodStatus.ABIERTO) Green else Red
                        )
                    }
                    LabelValue(
                        "Vigencia",
                        DateUtils.formatPeriod(DateUtils.toLocalDate(period.startDate), DateUtils.toLocalDate(period.endDate))
                    )
                    LabelValue("Estado", period.status.label, bold = true)
                    if (state.isAdmin) {
                        SecondaryButton(
                            text = if (period.status == PeriodStatus.ABIERTO) "Cerrar período" else "Reabrir período",
                            onClick = { pending = PeriodAction(period, period.status == PeriodStatus.ABIERTO) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    pending?.let { action ->
        var reason by remember(action) { mutableStateOf("") }
        var localError by remember(action) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { if (!state.creating) pending = null },
            title = {
                Text(
                    if (action.close) "Cerrar período" else "Reabrir período",
                    style = MaterialTheme.typography.titleLarge,
                    color = Navy
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (action.close) {
                            "Al cerrar \"${action.period.name}\" no se podrán registrar, corregir ni anular movimientos con fechas dentro de ese período. " +
                                "Puede indicar un motivo (opcional); quedará registrado en la auditoría."
                        } else {
                            "Para reabrir \"${action.period.name}\" indique el motivo (obligatorio, mínimo 5 caracteres). " +
                                "Reabrir un período permite nuevamente modificar movimientos dentro de esas fechas; la acción quedará en auditoría."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    AppTextField(
                        value = reason,
                        onValueChange = { reason = it; localError = null },
                        label = if (action.close) "Motivo del cierre (opcional)" else "Motivo de la reapertura",
                        singleLine = false,
                        minLines = 2,
                        error = localError
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (!action.close && reason.trim().length < 5) {
                            localError = "Indique el motivo (mínimo 5 caracteres)."
                        } else {
                            viewModel.setStatus(action.period.id, action.close, reason.trim().ifBlank { null })
                            pending = null
                        }
                    }
                ) {
                    Text(if (action.close) "Cerrar período" else "Reabrir período", color = Navy, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text("Cancelar") }
            }
        )
    }
}

// ===================== Auditoría =====================

data class AuditUiState(
    val loading: Boolean = true,
    val session: UserSession? = null,
    val logs: List<AuditLog> = emptyList(),
    val canView: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AuditViewModel @Inject constructor(
    sessionRepository: SessionRepository,
    private val auditRepository: AuditRepository
) : ViewModel() {
    val state: StateFlow<AuditUiState> = sessionRepository.session
        .flatMapLatest { s ->
            when {
                s == null -> flowOf(AuditUiState(loading = false))
                !s.can(PermissionCode.VER_AUDITORIA) -> flowOf(AuditUiState(loading = false, session = s, canView = false))
                else -> auditRepository.observeAuditLogs(s.churchId).map { logs ->
                    AuditUiState(loading = false, session = s, logs = logs, canView = true)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AuditUiState())
}

@Composable
fun AuditScreen(
    onBack: () -> Unit,
    viewModel: AuditViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    AppPage(
        title = "Auditoría",
        subtitle = state.session?.churchName,
        onBack = onBack,
        scrollable = false
    ) {
        if (state.loading) {
            LoadingBox()
            return@AppPage
        }
        if (state.session == null) {
            ErrorBanner("La sesión expiró. Inicie sesión nuevamente.")
            return@AppPage
        }
        if (!state.canView) {
            InfoBanner("Su usuario no tiene el permiso \"${PermissionCode.VER_AUDITORIA.label}\".")
            return@AppPage
        }
        InfoBanner("Registro de solo lectura: cada acción relevante guarda usuario, fecha, valores anteriores y nuevos, y motivo cuando aplica. Se muestran los ${state.logs.size} registros más recientes.")
        if (state.logs.isEmpty()) {
            EmptyState(title = "Sin registros de auditoría", message = "Las acciones realizadas en la aplicación aparecerán aquí.")
            return@AppPage
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(state.logs, key = { it.id }) { log -> AuditCard(log) }
        }
    }
}

@Composable
private fun AuditCard(log: AuditLog) {
    var expanded by remember(log.id) { mutableStateOf(false) }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(log.action, style = MaterialTheme.typography.titleSmall, color = Navy, modifier = Modifier.weight(1f))
            Text(DateUtils.formatDateTime(log.createdAt), style = MaterialTheme.typography.labelSmall, color = Muted)
        }
        LabelValue("Usuario", log.userName ?: "Sistema / sincronización")
        LabelValue("Entidad", "${SyncEntityType.label(log.entityType)} · ${log.entityId.take(8)}")
        if (!log.departmentId.isNullOrBlank()) {
            LabelValue("Departamento", log.departmentId.take(8))
        }
        if (!log.reason.isNullOrBlank()) {
            LabelValue("Motivo", log.reason)
        }
        if (!log.beforeJson.isNullOrBlank() || !log.afterJson.isNullOrBlank()) {
            DividerSpaced()
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "Ocultar detalle" else "Ver detalle (antes / después)", color = Navy)
            }
            if (expanded) {
                if (!log.beforeJson.isNullOrBlank()) {
                    Text("Antes", style = MaterialTheme.typography.labelMedium, color = Navy, fontWeight = FontWeight.Bold)
                    Text(log.beforeJson, style = MaterialTheme.typography.labelSmall, color = Muted)
                }
                if (!log.afterJson.isNullOrBlank()) {
                    Text("Después", style = MaterialTheme.typography.labelMedium, color = Navy, fontWeight = FontWeight.Bold)
                    Text(log.afterJson, style = MaterialTheme.typography.labelSmall, color = Muted)
                }
            }
        }
    }
}

// ===================== Datos de la iglesia =====================

data class ChurchSettingsUiState(
    val loading: Boolean = true,
    val session: UserSession? = null,
    val canEdit: Boolean = false,
    val name: String = "",
    val address: String = "",
    val municipality: String = "",
    val department: String = "",
    val contactPhone: String = "",
    val contactEmail: String = "",
    val pastorName: String = "",
    val active: Boolean = true,
    val saving: Boolean = false,
    val loadError: String? = null,
    val actionError: String? = null,
    val message: String? = null
)

@HiltViewModel
class ChurchSettingsViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val churchRepository: ChurchRepository,
    private val updateChurchUseCase: UpdateChurchUseCase
) : ViewModel() {

    private val _state = MutableStateFlow(ChurchSettingsUiState())
    val state: StateFlow<ChurchSettingsUiState> = _state.asStateFlow()

    private var churchId: String = ""

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val session = sessionRepository.currentSession()
        if (session == null) {
            _state.update { it.copy(loading = false, loadError = "La sesión expiró. Inicie sesión nuevamente.") }
            return
        }
        val church: Church? = churchRepository.getById(session.churchId)
        if (church == null) {
            _state.update { it.copy(loading = false, session = session, loadError = "No se encontró la iglesia de la sesión.") }
            return
        }
        churchId = church.id
        _state.update {
            it.copy(
                loading = false,
                session = session,
                canEdit = session.isAdmin,
                name = church.name,
                address = church.address,
                municipality = church.municipality,
                department = church.department,
                contactPhone = church.contactPhone,
                contactEmail = church.contactEmail,
                pastorName = church.pastorName,
                active = church.status == ChurchStatus.ACTIVA
            )
        }
    }

    fun onName(v: String) = _state.update { it.copy(name = v, actionError = null) }
    fun onAddress(v: String) = _state.update { it.copy(address = v, actionError = null) }
    fun onMunicipality(v: String) = _state.update { it.copy(municipality = v, actionError = null) }
    fun onDepartment(v: String) = _state.update { it.copy(department = v, actionError = null) }
    fun onContactPhone(v: String) = _state.update { it.copy(contactPhone = v, actionError = null) }
    fun onContactEmail(v: String) = _state.update { it.copy(contactEmail = v, actionError = null) }
    fun onPastorName(v: String) = _state.update { it.copy(pastorName = v, actionError = null) }
    fun onActive(v: Boolean) = _state.update { it.copy(active = v, actionError = null) }

    fun save() {
        val s = _state.value
        if (s.saving || !s.canEdit || s.loadError != null) return
        if (s.name.trim().length < 3) {
            _state.update { it.copy(actionError = "El nombre de la iglesia debe tener al menos 3 caracteres.") }
            return
        }
        if (s.pastorName.trim().length < 3) {
            _state.update { it.copy(actionError = "El nombre del pastor debe tener al menos 3 caracteres.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(saving = true, actionError = null) }
            updateChurchUseCase(
                churchId = churchId,
                name = s.name,
                address = s.address,
                municipality = s.municipality,
                department = s.department,
                contactPhone = s.contactPhone,
                contactEmail = s.contactEmail,
                pastorName = s.pastorName,
                active = s.active
            ).fold(
                onSuccess = { _state.update { it.copy(saving = false, message = "Datos de la iglesia actualizados.") } },
                onFailure = { e -> _state.update { it.copy(saving = false, actionError = e.userMessage()) } }
            )
        }
    }

    fun onMessageShown() = _state.update { it.copy(message = null, actionError = null) }
}

@Composable
fun ChurchSettingsScreen(
    onBack: () -> Unit,
    viewModel: ChurchSettingsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    AppPage(
        title = "Datos de la iglesia",
        subtitle = state.session?.churchName,
        onBack = onBack,
        message = state.message,
        onMessageShown = viewModel::onMessageShown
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
        if (!state.canEdit) {
            InfoBanner("Solo el administrador general puede modificar los datos de la iglesia. Los datos se muestran en modo consulta.")
        }
        val enabled = state.canEdit && !state.saving
        AppTextField(state.name, viewModel::onName, "Nombre de la iglesia", enabled = enabled, imeAction = ImeAction.Next)
        AppTextField(state.address, viewModel::onAddress, "Dirección", enabled = enabled, imeAction = ImeAction.Next)
        AppTextField(state.municipality, viewModel::onMunicipality, "Municipio", enabled = enabled, imeAction = ImeAction.Next)
        AppDropdown(
            label = "Departamento de El Salvador",
            selected = state.department.takeIf { it.isNotBlank() },
            options = Constants.EL_SALVADOR_DEPARTMENTS.map { DropdownOption(it, it) },
            onSelect = viewModel::onDepartment,
            enabled = enabled
        )
        AppTextField(state.pastorName, viewModel::onPastorName, "Pastor o representante legal", enabled = enabled, imeAction = ImeAction.Next)
        AppTextField(state.contactPhone, viewModel::onContactPhone, "Teléfono de contacto (opcional)", enabled = enabled, keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next)
        AppTextField(state.contactEmail, viewModel::onContactEmail, "Correo electrónico (opcional)", enabled = enabled, keyboardType = KeyboardType.Email, imeAction = ImeAction.Done)
        if (state.canEdit) {
            CheckRow(
                checked = state.active,
                onCheckedChange = viewModel::onActive,
                title = "Iglesia activa",
                subtitle = "Una iglesia inactiva no permite iniciar sesión a sus usuarios, pero conserva todos sus datos.",
                enabled = !state.saving
            )
            if (!state.active) {
                InfoBanner(
                    "Advertencia: si guarda la iglesia como inactiva, se cerrará su sesión actual y ningún usuario de esta iglesia podrá iniciar sesión hasta restaurar un respaldo.",
                    background = RedLight,
                    foreground = Red
                )
            }
            PrimaryButton(
                text = "Guardar cambios",
                onClick = viewModel::save,
                loading = state.saving
            )
        }
        Text(
            "Estos datos aparecen en los encabezados de los reportes exportados. El nombre y la dirección deben coincidir con la documentación legal de la iglesia; la aplicación no valida la personería jurídica.",
            style = MaterialTheme.typography.bodySmall,
            color = Muted
        )
        LabelValue("Estado", if (state.active) "Activa" else "Inactiva")
    }
}
