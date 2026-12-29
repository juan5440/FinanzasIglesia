package com.finanzasiglesia.presentation.transactions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finanzasiglesia.domain.model.Department
import com.finanzasiglesia.domain.model.DepartmentStatus
import com.finanzasiglesia.domain.model.Fund
import com.finanzasiglesia.domain.model.FundStatus
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.repository.ReceiptDraft
import com.finanzasiglesia.domain.model.Transaction
import com.finanzasiglesia.domain.model.TransactionCategory
import com.finanzasiglesia.domain.model.TransactionStatus
import com.finanzasiglesia.domain.model.TransactionType
import com.finanzasiglesia.domain.model.UserSession
import com.finanzasiglesia.domain.repository.CategoryRepository
import com.finanzasiglesia.domain.repository.DepartmentRepository
import com.finanzasiglesia.domain.repository.FundRepository
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.repository.TransactionRepository
import com.finanzasiglesia.domain.usecase.CorrectTransactionUseCase
import com.finanzasiglesia.domain.usecase.RegisterExpenseUseCase
import com.finanzasiglesia.domain.usecase.RegisterIncomeUseCase
import com.finanzasiglesia.util.userMessage
import com.finanzasiglesia.presentation.components.AppCard
import com.finanzasiglesia.presentation.components.AppDropdown
import com.finanzasiglesia.presentation.components.AppPage
import com.finanzasiglesia.presentation.components.AppTextField
import com.finanzasiglesia.presentation.components.CheckRow
import com.finanzasiglesia.presentation.components.DateField
import com.finanzasiglesia.presentation.components.DividerSpaced
import com.finanzasiglesia.presentation.components.DropdownOption
import com.finanzasiglesia.presentation.components.ErrorBanner
import com.finanzasiglesia.presentation.components.InfoBanner
import com.finanzasiglesia.presentation.components.LabelValue
import com.finanzasiglesia.presentation.components.LoadingBox
import com.finanzasiglesia.presentation.components.PrimaryButton
import com.finanzasiglesia.presentation.components.SectionTitle
import com.finanzasiglesia.presentation.components.SecondaryButton
import com.finanzasiglesia.presentation.navigation.stringArg
import com.finanzasiglesia.presentation.theme.Muted
import com.finanzasiglesia.presentation.theme.Navy
import com.finanzasiglesia.util.DateUtils
import com.finanzasiglesia.util.ImageUtils
import com.finanzasiglesia.util.Money
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

enum class TxFormKind { INGRESO, EGRESO, CORRECCION }

data class TxFormUiState(
    val loading: Boolean = true,
    val kind: TxFormKind = TxFormKind.INGRESO,
    val original: Transaction? = null,
    val session: UserSession? = null,
    val departments: List<Department> = emptyList(),
    val funds: List<Fund> = emptyList(),
    val categories: List<TransactionCategory> = emptyList(),
    val departmentId: String = "",
    val fundId: String = "",
    val categoryId: String? = null,
    val date: LocalDate = DateUtils.today(),
    val description: String = "",
    val amountInput: String = "",
    val beneficiary: String = "",
    val receiptNumber: String = "",
    val observations: String = "",
    val reason: String = "",
    val keepExistingReceipts: Boolean = true,
    val newReceipts: List<ReceiptDraft> = emptyList(),
    val authorizeOverspend: Boolean = false,
    val overspendJustification: String = "",
    val saving: Boolean = false,
    val loadError: String? = null,
    val actionError: String? = null,
    val done: Boolean = false
)

private fun TxFormUiState.effectiveType(): TransactionType? = when (kind) {
    TxFormKind.INGRESO -> TransactionType.INGRESO
    TxFormKind.EGRESO -> TransactionType.EGRESO
    TxFormKind.CORRECCION -> original?.type?.takeIf { !it.isTransfer }
}

private fun TxFormUiState.isExpenseKind(): Boolean = effectiveType() == TransactionType.EGRESO

private fun TxFormUiState.selectedFund(): Fund? = funds.firstOrNull { it.id == fundId }

private fun TxFormUiState.availableCents(): Long {
    val fund = selectedFund() ?: return 0L
    val originalReversal = if (
        kind == TxFormKind.CORRECCION &&
        original?.type == TransactionType.EGRESO &&
        original.fundId == fundId
    ) original.amountCents else 0L
    return fund.balanceCents + originalReversal
}

private fun TxFormUiState.allowedCategories(): List<TransactionCategory> {
    val type = effectiveType() ?: return emptyList()
    return categories.filter { it.type == type }.sortedBy { it.name }
}

private fun TxFormUiState.needsOverspend(): Boolean {
    if (!isExpenseKind()) return false
    val amount = Money.parseToCents(amountInput.trim()) ?: return false
    val fund = selectedFund() ?: return false
    return amount > availableCents() && amount > 0
}

@HiltViewModel
class TransactionFormViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val sessionRepository: SessionRepository,
    private val departmentRepository: DepartmentRepository,
    private val fundRepository: FundRepository,
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
    private val registerIncomeUseCase: RegisterIncomeUseCase,
    private val registerExpenseUseCase: RegisterExpenseUseCase,
    private val correctTransactionUseCase: CorrectTransactionUseCase
) : ViewModel() {

    private val _state = MutableStateFlow(TxFormUiState())
    val state: StateFlow<TxFormUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val s = sessionRepository.currentSession()
        if (s == null) {
            _state.update { it.copy(loading = false, loadError = "La sesión expiró. Inicie sesión nuevamente.") }
            return
        }
        val kind = when (savedStateHandle.stringArg("type").uppercase()) {
            "EGRESO" -> TxFormKind.EGRESO
            "CORRECCION" -> TxFormKind.CORRECCION
            else -> TxFormKind.INGRESO
        }
        val required = when (kind) {
            TxFormKind.INGRESO -> PermissionCode.REGISTRAR_INGRESOS
            TxFormKind.EGRESO -> PermissionCode.REGISTRAR_EGRESOS
            TxFormKind.CORRECCION -> PermissionCode.CORREGIR_MOVIMIENTOS
        }
        if (!s.can(required)) {
            _state.update {
                it.copy(
                    loading = false, kind = kind, session = s,
                    loadError = "No tiene permiso para: ${required.label}. Solicite acceso al administrador."
                )
            }
            return
        }
        val departments = departmentRepository.getDepartments(s.churchId)
            .filter { it.id in s.scopedDepartmentIds && it.status == DepartmentStatus.ACTIVO }
            .sortedBy { it.name }
        val accessibleDeptIds = departments.map { it.id }.toSet()
        val funds = fundRepository.getFunds(s.churchId)
            .filter { it.departmentId in accessibleDeptIds && it.status == FundStatus.ACTIVO }
            .sortedWith(compareBy({ it.departmentName }, { it.name }))
        val categories = categoryRepository.observeCategories(s.churchId).first()
            .filter { it.active }
            .sortedBy { it.name }

        if (kind == TxFormKind.CORRECCION) {
            val originalId = savedStateHandle.stringArg("originalId")
            val original = if (originalId.isBlank()) null else transactionRepository.getTransaction(originalId)
            if (original == null) {
                _state.update {
                    it.copy(loading = false, kind = kind, session = s, loadError = "El movimiento original no existe o no está disponible.")
                }
                return
            }
            if (original.churchId != s.churchId) {
                _state.update {
                    it.copy(loading = false, kind = kind, session = s, original = original, loadError = "El movimiento no pertenece a su iglesia.")
                }
                return
            }
            if (original.departmentId !in s.scopedDepartmentIds) {
                _state.update {
                    it.copy(loading = false, kind = kind, session = s, original = original, loadError = "El movimiento pertenece a otro departamento. Cambie de departamento para corregirlo.")
                }
                return
            }
            if (original.status != TransactionStatus.CONFIRMADO) {
                _state.update {
                    it.copy(
                        loading = false, kind = kind, session = s, original = original,
                        loadError = "Solo se pueden corregir movimientos en estado Confirmado. Este movimiento está ${original.status.label.lowercase()}."
                    )
                }
                return
            }
            if (original.type.isTransfer) {
                _state.update {
                    it.copy(
                        loading = false, kind = kind, session = s, original = original,
                        loadError = "Las transferencias no se corrigen directamente. Anule la transferencia y registre una nueva."
                    )
                }
                return
            }
            val originalFundActive = funds.firstOrNull { it.id == original.fundId }
            val originalCategory = categories.firstOrNull { it.id == original.categoryId && it.type == original.type }
            val startFund = originalFundActive ?: funds.firstOrNull()
            _state.update {
                it.copy(
                    loading = false,
                    kind = kind,
                    original = original,
                    session = s,
                    departments = departments,
                    funds = funds,
                    categories = categories,
                    departmentId = startFund?.departmentId.orEmpty(),
                    fundId = startFund?.id.orEmpty(),
                    categoryId = originalCategory?.id,
                    date = DateUtils.toLocalDate(original.date),
                    description = original.description,
                    amountInput = Money.centsToPlain(original.amountCents),
                    beneficiary = original.beneficiary.orEmpty(),
                    receiptNumber = original.receiptNumber.orEmpty(),
                    observations = original.observations.orEmpty(),
                    loadError = when {
                        funds.isEmpty() -> "No hay fondos activos disponibles. Solicite al administrador o tesorero crear un fondo."
                        else -> null
                    }
                )
            }
            return
        }

        val requestedDept = savedStateHandle.stringArg("deptId")
        val requestedFund = funds.firstOrNull { it.departmentId == requestedDept }
        val startFund = requestedFund ?: funds.firstOrNull()
        val expectedType = if (kind == TxFormKind.EGRESO) TransactionType.EGRESO else TransactionType.INGRESO
        val typedCategories = categories.filter { it.type == expectedType }
        val defaultCategory = when (expectedType) {
            TransactionType.INGRESO -> typedCategories.firstOrNull { it.name.equals("Ofrendas", ignoreCase = true) }
                ?: typedCategories.firstOrNull { it.name.equals("Donaciones", ignoreCase = true) }
            TransactionType.EGRESO -> typedCategories.firstOrNull { it.name.equals("Insumos para actividades", ignoreCase = true) }
                ?: typedCategories.firstOrNull { it.name.equals("Compras", ignoreCase = true) }
            else -> null
        } ?: typedCategories.firstOrNull()

        _state.update {
            it.copy(
                loading = false,
                kind = kind,
                session = s,
                departments = departments,
                funds = funds,
                categories = categories,
                departmentId = startFund?.departmentId.orEmpty(),
                fundId = startFund?.id.orEmpty(),
                categoryId = defaultCategory?.id,
                loadError = when {
                    departments.isEmpty() -> "No hay departamentos activos a los que tenga acceso."
                    funds.isEmpty() -> "No hay fondos activos disponibles. Solicite al administrador o tesorero crear un fondo."
                    else -> null
                }
            )
        }
    }

    fun onFund(id: String) = _state.update { s ->
        val fund = s.funds.firstOrNull { it.id == id }
        s.copy(fundId = id, departmentId = fund?.departmentId ?: s.departmentId, actionError = null)
    }

    fun onCategory(id: String?) = _state.update { it.copy(categoryId = id, actionError = null) }
    fun onDate(d: LocalDate) = _state.update { it.copy(date = d, actionError = null) }
    fun onDescription(v: String) = _state.update { it.copy(description = v, actionError = null) }
    fun onAmount(v: String) = _state.update { it.copy(amountInput = v.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(15), actionError = null) }
    fun onBeneficiary(v: String) = _state.update { it.copy(beneficiary = v) }
    fun onReceiptNumber(v: String) = _state.update { it.copy(receiptNumber = v) }
    fun onObservations(v: String) = _state.update { it.copy(observations = v) }
    fun onReason(v: String) = _state.update { it.copy(reason = v, actionError = null) }
    fun onKeepExistingReceipts(v: Boolean) = _state.update { it.copy(keepExistingReceipts = v) }
    fun onAuthorizeOverspend(v: Boolean) = _state.update { it.copy(authorizeOverspend = v, actionError = null) }
    fun onOverspendJustification(v: String) = _state.update { it.copy(overspendJustification = v, actionError = null) }

    fun addReceipts(drafts: List<ReceiptDraft>) {
        if (drafts.isEmpty()) return
        _state.update { s ->
            val remaining = 3 - s.newReceipts.size
            when {
                remaining <= 0 -> s.copy(actionError = "Ya adjuntó el máximo de 3 comprobantes nuevos para este movimiento.")
                drafts.size > remaining -> s.copy(actionError = "Solo puede adjuntar $remaining comprobante(s) más (máximo 3 por movimiento). Seleccione menos imágenes.")
                else -> s.copy(newReceipts = s.newReceipts + drafts, actionError = null)
            }
        }
    }

    fun onReceiptError(message: String) = _state.update { it.copy(actionError = message) }

    fun removeReceipt(index: Int) = _state.update { s ->
        s.copy(newReceipts = s.newReceipts.filterIndexed { i, _ -> i != index })
    }

    private fun validate(s: TxFormUiState): String? {
        if (s.selectedFund() == null) return "Seleccione un fondo activo."
        if (s.categoryId.isNullOrBlank()) return "Seleccione una categoría para el movimiento."
        if (s.description.trim().length < 3) return "La descripción debe tener al menos 3 caracteres."
        val cents = Money.parseToCents(s.amountInput.trim())
        if (cents == null || cents <= 0) return "El monto no es válido. Escríbalo como 125.50 (mayor que cero)."
        if (s.kind == TxFormKind.CORRECCION) {
            if (s.original == null) return "No se encontró el movimiento original."
            if (s.reason.trim().length < 5) return "Indique el motivo de la corrección (mínimo 5 caracteres)."
        }
        if (s.needsOverspend()) {
            if (s.session?.can(PermissionCode.AUTORIZAR_SOBREGIRO) != true) {
                return "Saldo insuficiente: el monto (${Money.format(cents)}) supera el disponible (${Money.format(s.availableCents())}). " +
                    "Un egreso mayor al saldo requiere autorización especial del administrador general. Ajuste el monto o solicite autorización."
            }
            if (!s.authorizeOverspend) {
                return "Saldo insuficiente: marque la autorización de sobregiro y escriba la justificación correspondiente."
            }
            if (s.overspendJustification.trim().length < 10) {
                return "Justifique el sobregiro (mínimo 10 caracteres)."
            }
        }
        return null
    }

    fun submit() {
        val s = _state.value
        if (s.saving || s.done || s.loadError != null) return
        val err = validate(s)
        if (err != null) {
            _state.update { it.copy(actionError = err) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(saving = true, actionError = null) }
            val result: Result<Transaction> = when (s.kind) {
                TxFormKind.INGRESO -> registerIncomeUseCase(
                    departmentId = s.departmentId,
                    fundId = s.fundId,
                    categoryId = s.categoryId,
                    date = s.date,
                    description = s.description,
                    amountInput = s.amountInput,
                    receiptNumber = s.receiptNumber.ifBlank { null },
                    observations = s.observations.ifBlank { null },
                    receipts = s.newReceipts
                )
                TxFormKind.EGRESO -> registerExpenseUseCase(
                    departmentId = s.departmentId,
                    fundId = s.fundId,
                    categoryId = s.categoryId,
                    date = s.date,
                    description = s.description,
                    amountInput = s.amountInput,
                    beneficiary = s.beneficiary.ifBlank { null },
                    receiptNumber = s.receiptNumber.ifBlank { null },
                    observations = s.observations.ifBlank { null },
                    authorizeOverspend = s.authorizeOverspend,
                    overspendJustification = s.overspendJustification.ifBlank { null },
                    receipts = s.newReceipts
                )
                TxFormKind.CORRECCION -> correctTransactionUseCase(
                    originalId = s.original?.id.orEmpty(),
                    fundId = s.fundId,
                    categoryId = s.categoryId,
                    date = s.date,
                    description = s.description,
                    amountInput = s.amountInput,
                    beneficiary = s.beneficiary.ifBlank { null },
                    receiptNumber = s.receiptNumber.ifBlank { null },
                    observations = s.observations.ifBlank { null },
                    authorizeOverspend = s.authorizeOverspend,
                    overspendJustification = s.overspendJustification.ifBlank { null },
                    reason = s.reason,
                    newReceipts = s.newReceipts,
                    keepExistingReceipts = s.keepExistingReceipts
                )
            }
            result.fold(
                onSuccess = { _state.update { it.copy(saving = false, done = true) } },
                onFailure = { e -> _state.update { it.copy(saving = false, actionError = e.userMessage()) } }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransactionFormScreen(
    onBack: () -> Unit,
    viewModel: TransactionFormViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.done) {
        if (state.done) onBack()
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                var firstError: String? = null
                val drafts = withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri ->
                        runCatching { ImageUtils.prepareReceiptDraft(context, uri) }
                            .getOrElse { e ->
                                if (firstError == null) firstError = e.userMessage()
                                null
                            }
                    }
                }
                firstError?.let { viewModel.onReceiptError(it) }
                if (drafts.isNotEmpty()) viewModel.addReceipts(drafts)
            }
        }
    }

    val title = when (state.kind) {
        TxFormKind.INGRESO -> "Registrar entrada"
        TxFormKind.EGRESO -> "Registrar salida"
        TxFormKind.CORRECCION -> "Corregir movimiento"
    }

    AppPage(
        title = title,
        subtitle = state.original?.let { "Reemplaza a ${it.movementNumber}" }
            ?: state.selectedFund()?.let { "${it.departmentName} · ${it.name}" },
        onBack = onBack
    ) {
        if (state.loading) {
            LoadingBox()
            return@AppPage
        }
        state.loadError?.let { error ->
            ErrorBanner(error)
            SecondaryButton(text = "Volver", onClick = onBack, modifier = Modifier.fillMaxWidth())
            return@AppPage
        }
        state.actionError?.let { ErrorBanner(it) }

        val effectiveType = state.effectiveType()
        val selectedFund = state.selectedFund()
        val available = state.availableCents()
        val amount = Money.parseToCents(state.amountInput.trim())
        val needsOverspend = state.needsOverspend()
        val canAuthorize = state.session?.can(PermissionCode.AUTORIZAR_SOBREGIRO) == true

        if (state.kind == TxFormKind.CORRECCION && state.original != null) {
            val original = state.original!!
            SectionTitle("Movimiento original")
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(original.type.label, style = MaterialTheme.typography.titleSmall, color = Navy, modifier = Modifier.weight(1f))
                    com.finanzasiglesia.presentation.components.StatusBadge(original.status)
                }
                LabelValue("Número", original.movementNumber)
                LabelValue("Monto", Money.format(original.amountCents))
                LabelValue("Fondo", original.fundName)
                LabelValue("Fecha", DateUtils.formatDate(original.date))
                LabelValue("Descripción", original.description)
                LabelValue("Comprobantes actuales", original.receiptCount.toString())
            }
            InfoBanner(
                "La corrección no borra el movimiento original: se marcará como Corregido y se creará un movimiento de reemplazo (con número -C1, -C2…). Ambos quedarán visibles y solo el reemplazo afectará los saldos."
            )
        }

        SectionTitle("Datos del movimiento")
        val allowedCategories = state.allowedCategories()
        if (allowedCategories.isNotEmpty()) {
            Text(
                if (state.isExpenseKind()) "Tipo de salida (toque para elegir)" else "Tipo de entrada (toque para elegir)",
                style = MaterialTheme.typography.bodySmall,
                color = Muted
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                allowedCategories.forEach { cat ->
                    FilterChip(
                        selected = state.categoryId == cat.id,
                        onClick = { viewModel.onCategory(cat.id) },
                        label = { Text(cat.name, style = MaterialTheme.typography.bodySmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = com.finanzasiglesia.presentation.theme.GoldLight,
                            selectedLabelColor = Navy
                        )
                    )
                }
            }
        }
        AppTextField(
            value = state.amountInput,
            onValueChange = viewModel::onAmount,
            label = "Monto (USD)",
            prefix = "$",
            keyboardType = KeyboardType.Decimal,
            imeAction = ImeAction.Next
        )
        AppTextField(
            value = state.description,
            onValueChange = viewModel::onDescription,
            label = if (state.isExpenseKind()) "Descripción (ej.: Compra de insumos para actividad)" else "Descripción (ej.: Ofrenda del culto o donación)",
            singleLine = false,
            minLines = 2,
            imeAction = ImeAction.Next
        )
        if (state.funds.size > 1) {
            AppDropdown(
                label = if (effectiveType == TransactionType.INGRESO) "Fondo que recibe" else "Fondo de donde sale",
                selected = state.fundId.takeIf { it.isNotBlank() },
                options = state.funds.map { f ->
                    DropdownOption(f.id, "${f.name} — Saldo ${Money.format(f.balanceCents)}")
                },
                onSelect = viewModel::onFund
            )
        }
        DateField(label = "Fecha", date = state.date, onDateChange = viewModel::onDate)
        if (state.isExpenseKind()) {
            AppTextField(
                value = state.beneficiary,
                onValueChange = viewModel::onBeneficiary,
                label = "Beneficiario (opcional)",
                imeAction = ImeAction.Next
            )
        }
        AppTextField(
            value = state.receiptNumber,
            onValueChange = viewModel::onReceiptNumber,
            label = "N° de comprobante o recibo (opcional)",
            imeAction = ImeAction.Next
        )
        AppTextField(
            value = state.observations,
            onValueChange = viewModel::onObservations,
            label = "Observaciones (opcional)",
            singleLine = false,
            minLines = 2,
            imeAction = ImeAction.Done
        )

        if (selectedFund != null) {
            Surface(color = androidx.compose.ui.graphics.Color(0xFFEAF1F9), shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Saldo actual del fondo: ${Money.format(selectedFund.balanceCents)}", style = MaterialTheme.typography.bodySmall, color = Navy, fontWeight = FontWeight.Medium)
                    if (state.kind == TxFormKind.CORRECCION && state.original?.type == TransactionType.EGRESO && state.original?.fundId == state.fundId) {
                        Text("Disponible para la corrección (incluye el egreso original): ${Money.format(available)}", style = MaterialTheme.typography.bodySmall, color = Navy)
                    }
                    if (amount != null && amount > 0) {
                        val resulting = if (state.isExpenseKind()) available - amount else available + amount
                        Text(
                            if (state.isExpenseKind()) "Saldo resultante estimado: ${Money.format(resulting)}" else "Saldo resultante estimado: ${Money.format(resulting)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (resulting < 0) MaterialTheme.colorScheme.error else Navy
                        )
                    }
                    Text("Cálculo referencial; el saldo definitivo se valida al guardar.", style = MaterialTheme.typography.labelSmall, color = Muted)
                }
            }
        }

        if (needsOverspend) {
            if (canAuthorize) {
                SectionTitle("Autorización de sobregiro")
                InfoBanner(
                    "El monto (${Money.format(amount ?: 0)}) supera el saldo disponible (${Money.format(available)}). " +
                        "Como administrador general puede autorizar este egreso; quedarán registrados su usuario, la fecha y la justificación.",
                    background = com.finanzasiglesia.presentation.theme.RedLight,
                    foreground = com.finanzasiglesia.presentation.theme.Red
                )
                CheckRow(
                    checked = state.authorizeOverspend,
                    onCheckedChange = viewModel::onAuthorizeOverspend,
                    title = "Autorizo este egreso superior al saldo disponible",
                    subtitle = "Se registrará como autorizador del sobregiro."
                )
                if (state.authorizeOverspend) {
                    AppTextField(
                        value = state.overspendJustification,
                        onValueChange = viewModel::onOverspendJustification,
                        label = "Justificación del sobregiro",
                        singleLine = false,
                        minLines = 2,
                        supportingText = "Mínimo 10 caracteres. Explique por qué el egreso debe realizarse.",
                        imeAction = ImeAction.Done
                    )
                }
            } else {
                ErrorBanner(
                    "Saldo insuficiente: el monto (${Money.format(amount ?: 0)}) supera el saldo disponible (${Money.format(available)}). " +
                        "Un egreso mayor al saldo requiere autorización especial del administrador general. Solicítela o ajuste el monto."
                )
            }
        }

        if (state.kind == TxFormKind.CORRECCION) {
            SectionTitle("Motivo de la corrección")
            AppTextField(
                value = state.reason,
                onValueChange = viewModel::onReason,
                label = "Motivo (obligatorio)",
                singleLine = false,
                minLines = 2,
                supportingText = "Mínimo 5 caracteres. Quedará en la auditoría junto con los valores anteriores y nuevos.",
                imeAction = ImeAction.Done
            )
            if ((state.original?.receiptCount ?: 0) > 0) {
                CheckRow(
                    checked = state.keepExistingReceipts,
                    onCheckedChange = viewModel::onKeepExistingReceipts,
                    title = "Conservar los comprobantes del movimiento original",
                    subtitle = "Se copiarán al movimiento de reemplazo. Si lo desmarca, el reemplazo solo tendrá los adjuntos nuevos."
                )
            }
        }

        SectionTitle("Comprobantes nuevos (${state.newReceipts.size}/3)")
        state.newReceipts.forEachIndexed { index, draft ->
            Surface(color = androidx.compose.ui.graphics.Color.White, shape = RoundedCornerShape(12.dp), border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFFE4E7EC))) {
                Row(modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.AttachFile, contentDescription = null, tint = Navy, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        Text(draft.fileName, style = MaterialTheme.typography.bodySmall, color = Navy, maxLines = 1)
                        Text(formatBytes(draft.bytes.size.toLong()), style = MaterialTheme.typography.labelSmall, color = Muted)
                    }
                    IconButton(onClick = { viewModel.removeReceipt(index) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Quitar comprobante", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        SecondaryButton(
            text = "Adjuntar comprobante (imagen)",
            onClick = { picker.launch("image/*") },
            modifier = Modifier.fillMaxWidth(),
            enabled = state.newReceipts.size < 3 && !state.saving,
            icon = Icons.Filled.AttachFile
        )
        Text(
            "Puede adjuntar hasta 3 imágenes por movimiento (JPG/PNG). Se comprimen, se cifran con una clave del dispositivo y se guardan localmente. Para comprobantes en PDF use el número de comprobante y observaciones.",
            style = MaterialTheme.typography.bodySmall,
            color = Muted
        )

        DividerSpaced()
        if (needsOverspend && (!canAuthorize || !state.authorizeOverspend || state.overspendJustification.trim().length < 10)) {
            ErrorBanner("No se puede guardar todavía: el egreso supera el saldo disponible y requiere autorización de sobregiro con justificación.")
        }
        PrimaryButton(
            text = when (state.kind) {
                TxFormKind.INGRESO -> "Guardar entrada"
                TxFormKind.EGRESO -> "Guardar salida"
                TxFormKind.CORRECCION -> "Guardar corrección"
            },
            onClick = viewModel::submit,
            loading = state.saving,
            enabled = !state.done
        )
        Text(
            "El movimiento se valida contra el período financiero abierto que cubra la fecha contable, el estado del fondo y el saldo disponible. Los datos quedan solo en este dispositivo hasta que decida sincronizar o respaldar.",
            style = MaterialTheme.typography.bodySmall,
            color = Muted
        )
    }
}
