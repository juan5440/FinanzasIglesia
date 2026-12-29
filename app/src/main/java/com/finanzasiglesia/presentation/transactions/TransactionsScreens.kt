package com.finanzasiglesia.presentation.transactions

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finanzasiglesia.domain.model.Department
import com.finanzasiglesia.domain.model.DepartmentStatus
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.Receipt
import com.finanzasiglesia.domain.model.Transaction
import com.finanzasiglesia.domain.model.TransactionStatus
import com.finanzasiglesia.domain.model.TransactionType
import com.finanzasiglesia.domain.model.UserSession
import com.finanzasiglesia.domain.repository.DepartmentRepository
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.repository.TransactionRepository
import com.finanzasiglesia.domain.security.ReceiptStorage
import com.finanzasiglesia.domain.usecase.ReverseTransactionUseCase
import com.finanzasiglesia.util.userMessage
import com.finanzasiglesia.presentation.components.AppCard
import com.finanzasiglesia.presentation.components.AppPage
import com.finanzasiglesia.presentation.components.AppTextField
import com.finanzasiglesia.presentation.components.DividerSpaced
import com.finanzasiglesia.presentation.components.EmptyState
import com.finanzasiglesia.presentation.components.ErrorBanner
import com.finanzasiglesia.presentation.components.InfoBanner
import com.finanzasiglesia.presentation.components.LabelValue
import com.finanzasiglesia.presentation.components.LoadingBox
import com.finanzasiglesia.presentation.components.MainTab
import com.finanzasiglesia.presentation.components.SectionTitle
import com.finanzasiglesia.presentation.components.SecondaryButton
import com.finanzasiglesia.presentation.components.StatusBadge
import com.finanzasiglesia.presentation.components.TabScaffold
import com.finanzasiglesia.presentation.components.TransactionRow
import com.finanzasiglesia.presentation.components.uiLabel
import com.finanzasiglesia.presentation.navigation.stringArg
import com.finanzasiglesia.presentation.theme.Gold
import com.finanzasiglesia.presentation.theme.GoldLight
import com.finanzasiglesia.presentation.theme.Green
import com.finanzasiglesia.presentation.theme.Muted
import com.finanzasiglesia.presentation.theme.Navy
import com.finanzasiglesia.presentation.theme.Red
import com.finanzasiglesia.presentation.theme.SoftGray
import com.finanzasiglesia.util.DateUtils
import com.finanzasiglesia.util.Money
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

// ===================== Lista de movimientos =====================

data class TxFilters(
    val query: String = "",
    val type: TransactionType? = null,
    val status: TransactionStatus? = null,
    val categoryName: String? = null
)

data class TransactionsUiState(
    val loading: Boolean = true,
    val session: UserSession? = null,
    val departments: List<Department> = emptyList(),
    val categoryNames: List<String> = emptyList(),
    val transactions: List<Transaction> = emptyList(),
    val totalCount: Int = 0,
    val filters: TxFilters = TxFilters()
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TransactionsViewModel @Inject constructor(
    sessionRepository: SessionRepository,
    departmentRepository: DepartmentRepository,
    transactionRepository: TransactionRepository
) : ViewModel() {

    private val filters = MutableStateFlow(TxFilters())

    private val scopeData = sessionRepository.session.flatMapLatest { s ->
        if (s == null) {
            flowOf(null)
        } else {
            combine(
                departmentRepository.observeDepartments(s.churchId),
                transactionRepository.observeTransactions(s.churchId)
            ) { departments, transactions -> Triple(s, departments, transactions) }
        }
    }

    val state: StateFlow<TransactionsUiState> = combine(scopeData, filters) { data, f ->
        if (data == null) return@combine TransactionsUiState(loading = false)
        val (s, departments, transactions) = data
        val ids = s.scopedDepartmentIds
        val accessibleDepts = departments.filter { it.id in ids }
        val accessibleTx = transactions.filter { it.departmentId in ids }
        val categoryNames = accessibleTx.mapNotNull { it.categoryName }.distinct().sorted()
        val q = f.query.trim().lowercase()
        val filtered = accessibleTx.filter { tx ->
            val typeOk = when (f.type) {
                null -> true
                TransactionType.INGRESO -> tx.type.isIncome
                TransactionType.EGRESO -> tx.type.isExpense
                else -> tx.type == f.type
            }
            typeOk &&
                (f.status == null || tx.status == f.status) &&
                (f.categoryName == null || tx.categoryName == f.categoryName) &&
                (q.isEmpty() ||
                    tx.description.lowercase().contains(q) ||
                    tx.movementNumber.lowercase().contains(q) ||
                    tx.fundName.lowercase().contains(q) ||
                    tx.responsibleName.lowercase().contains(q) ||
                    (tx.categoryName?.lowercase()?.contains(q) == true) ||
                    (tx.beneficiary?.lowercase()?.contains(q) == true) ||
                    (tx.receiptNumber?.lowercase()?.contains(q) == true))
        }.sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.createdAt })
        TransactionsUiState(
            loading = false,
            session = s,
            departments = accessibleDepts,
            categoryNames = categoryNames,
            transactions = filtered,
            totalCount = accessibleTx.size,
            filters = f
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TransactionsUiState())

    fun onQuery(v: String) = filters.update { it.copy(query = v) }
    fun onType(v: TransactionType?) = filters.update { it.copy(type = v) }
    fun onStatus(v: TransactionStatus?) = filters.update { it.copy(status = v) }
    fun onCategory(v: String?) = filters.update { it.copy(categoryName = v) }
    fun clearFilters() { filters.value = TxFilters() }
}

@Composable
fun TransactionsScreen(
    onSelectTab: (String) -> Unit,
    onOpenTx: (String) -> Unit,
    onNew: (String) -> Unit,
    viewModel: TransactionsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val session = state.session
    val f = state.filters
    var searchExpanded by remember { mutableStateOf(false) }
    var categoryMenuOpen by remember { mutableStateOf(false) }
    var statusMenuOpen by remember { mutableStateOf(false) }
    val hasFilters = f.query.isNotBlank() || f.type != null || f.status != null || f.categoryName != null
    val visibleIncome = state.transactions
        .filter { it.status == TransactionStatus.CONFIRMADO && it.type.isIncome }
        .sumOf { it.amountCents }
    val visibleExpense = state.transactions
        .filter { it.status == TransactionStatus.CONFIRMADO && it.type == TransactionType.EGRESO }
        .sumOf { it.amountCents }

    TabScaffold(
        selected = MainTab.MOVIMIENTOS,
        onSelect = { onSelectTab(it.route) },
        title = "Movimientos",
        subtitle = if (state.loading) null else {
            val deptPrefix = session?.activeDepartmentName?.let { "$it · " }.orEmpty()
            "$deptPrefix${state.transactions.size} de ${state.totalCount}"
        },
        actions = {
            IconButton(onClick = {
                if (searchExpanded && !hasFilters) {
                    searchExpanded = false
                } else {
                    searchExpanded = !searchExpanded
                }
            }) {
                Icon(
                    imageVector = if (searchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                    contentDescription = if (searchExpanded) "Cerrar búsqueda y filtros" else "Buscar y filtrar movimientos",
                    tint = if (hasFilters) Gold else androidx.compose.ui.graphics.Color.White
                )
            }
        },
        scrollable = false
    ) {
        // El buscador y los filtros solo aparecen al tocar el botón de búsqueda;
        // la lista de movimientos ocupa el resto de la pantalla y nunca queda tapada.
        if (searchExpanded) {
            OutlinedTextField(
                value = f.query,
                onValueChange = viewModel::onQuery,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Buscar descripción, categoría o fondo", style = MaterialTheme.typography.bodySmall) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = Muted, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (f.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onQuery("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Limpiar búsqueda", tint = Muted, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val chipColors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = GoldLight,
                    selectedLabelColor = Navy
                )
                FilterChip(
                    selected = f.type == null,
                    onClick = { viewModel.onType(null) },
                    label = { Text("Todos", style = MaterialTheme.typography.bodySmall) },
                    colors = chipColors
                )
                FilterChip(
                    selected = f.type == TransactionType.INGRESO,
                    onClick = { viewModel.onType(if (f.type == TransactionType.INGRESO) null else TransactionType.INGRESO) },
                    label = { Text("Entradas", style = MaterialTheme.typography.bodySmall) },
                    colors = chipColors
                )
                FilterChip(
                    selected = f.type == TransactionType.EGRESO,
                    onClick = { viewModel.onType(if (f.type == TransactionType.EGRESO) null else TransactionType.EGRESO) },
                    label = { Text("Salidas", style = MaterialTheme.typography.bodySmall) },
                    colors = chipColors
                )
                Box {
                    FilterChip(
                        selected = f.categoryName != null,
                        onClick = { categoryMenuOpen = true },
                        label = { Text(f.categoryName ?: "Categoría ▾", style = MaterialTheme.typography.bodySmall, maxLines = 1) },
                        colors = chipColors
                    )
                    DropdownMenu(expanded = categoryMenuOpen, onDismissRequest = { categoryMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Todas las categorías") },
                            onClick = { viewModel.onCategory(null); categoryMenuOpen = false }
                        )
                        state.categoryNames.forEach { name ->
                            DropdownMenuItem(
                                text = { Text(name) },
                                onClick = { viewModel.onCategory(if (f.categoryName == name) null else name); categoryMenuOpen = false }
                            )
                        }
                    }
                }
                Box {
                    FilterChip(
                        selected = f.status != null,
                        onClick = { statusMenuOpen = true },
                        label = { Text(f.status?.label ?: "Estado ▾", style = MaterialTheme.typography.bodySmall) },
                        colors = chipColors
                    )
                    DropdownMenu(expanded = statusMenuOpen, onDismissRequest = { statusMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Todos los estados") },
                            onClick = { viewModel.onStatus(null); statusMenuOpen = false }
                        )
                        TransactionStatus.entries.forEach { status ->
                            DropdownMenuItem(
                                text = { Text(status.label) },
                                onClick = { viewModel.onStatus(if (f.status == status) null else status); statusMenuOpen = false }
                            )
                        }
                    }
                }
                if (hasFilters) {
                    TextButton(onClick = viewModel::clearFilters) {
                        Text("Limpiar", style = MaterialTheme.typography.bodySmall, color = Navy)
                    }
                }
            }
        }

        if (!state.loading && state.transactions.isNotEmpty()) {
            Text(
                "Entradas ${Money.format(visibleIncome)}  ·  Salidas ${Money.format(visibleExpense)}" +
                    if (hasFilters) "  (según filtros)" else "  (confirmados)",
                style = MaterialTheme.typography.labelSmall,
                color = Muted
            )
        }

        when {
            state.loading -> LoadingBox()
            state.totalCount == 0 -> AppCard {
                EmptyState(
                    title = "Todavía no hay movimientos",
                    message = if (session?.can(PermissionCode.REGISTRAR_INGRESOS) == true || session?.can(PermissionCode.REGISTRAR_EGRESOS) == true)
                        "Registre la primera entrada o salida de este departamento."
                    else "Aún no se han registrado movimientos en este departamento.",
                    icon = Icons.AutoMirrored.Filled.ReceiptLong
                )
            }
            state.transactions.isEmpty() -> AppCard {
                EmptyState(
                    title = "Sin resultados",
                    message = "Ningún movimiento coincide con los filtros actuales.",
                    icon = Icons.AutoMirrored.Filled.ReceiptLong
                )
                TextButton(onClick = viewModel::clearFilters, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Limpiar filtros", color = Navy)
                }
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(state.transactions, key = { it.id }) { tx ->
                    TransactionRow(tx = tx, showDepartment = false, onClick = { onOpenTx(tx.id) })
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }
}

// ===================== Detalle del movimiento =====================

data class TransactionDetailUiState(
    val loading: Boolean = true,
    val transaction: Transaction? = null,
    val receipts: List<Receipt> = emptyList(),
    val session: UserSession? = null,
    val message: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TransactionDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    sessionRepository: SessionRepository,
    transactionRepository: TransactionRepository,
    private val reverseUseCase: ReverseTransactionUseCase,
    private val receiptStorage: ReceiptStorage
) : ViewModel() {
    private val txId: String = savedStateHandle.stringArg("id")
    private val message = MutableStateFlow<String?>(null)

    private val txAndReceipts = transactionRepository.observeTransaction(txId).flatMapLatest { tx ->
        if (tx == null) flowOf(null to emptyList<Receipt>())
        else transactionRepository.observeReceipts(tx.id).map { tx to it }
    }

    val state: StateFlow<TransactionDetailUiState> = combine(
        sessionRepository.session,
        txAndReceipts,
        message
    ) { session, pair, msg ->
        TransactionDetailUiState(
            loading = false,
            transaction = pair.first,
            receipts = pair.second,
            session = session,
            message = msg
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TransactionDetailUiState())

    fun consumeMessage() {
        message.value = null
    }

    fun reverse(reason: String) {
        viewModelScope.launch {
            reverseUseCase(txId, reason).fold(
                onSuccess = {
                    message.value = "Movimiento anulado. El original se conserva en el historial con su motivo y responsable."
                },
                onFailure = { e -> message.value = e.userMessage() }
            )
        }
    }

    suspend fun previewPaths(receipts: List<Receipt>): Map<String, String> = withContext(Dispatchers.IO) {
        receipts.associate { r ->
            val path = runCatching { receiptStorage.toPreviewFile(r)?.absolutePath }.getOrNull().orEmpty()
            r.id to path
        }
    }
}

@Composable
fun TransactionDetailScreen(
    onBack: () -> Unit,
    onCorrect: (String) -> Unit,
    onOpenTx: (String) -> Unit,
    viewModel: TransactionDetailViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val tx = state.transaction
    val session = state.session
    var showReverseDialog by remember { mutableStateOf(false) }
    var reverseReason by remember { mutableStateOf("") }

    AppPage(
        title = "Detalle del movimiento",
        subtitle = tx?.movementNumber,
        onBack = onBack,
        message = state.message,
        onMessageShown = viewModel::consumeMessage
    ) {
        when {
            state.loading -> LoadingBox()
            tx == null -> AppCard {
                EmptyState(
                    title = "Movimiento no encontrado",
                    message = "El movimiento solicitado no existe en este dispositivo o fue reemplazado por un respaldo. Vuelva a la lista de movimientos.",
                    icon = Icons.AutoMirrored.Filled.ReceiptLong
                )
            }
            else -> {
                // Encabezado
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tx.type.uiLabel(), style = MaterialTheme.typography.titleMedium, color = Navy, modifier = Modifier.weight(1f))
                        StatusBadge(tx.status)
                    }
                    Text(
                        if (tx.type.isIncome) "+${Money.format(tx.amountCents)}" else "−${Money.format(tx.amountCents)}",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            tx.status != TransactionStatus.CONFIRMADO -> Muted
                            tx.type.isIncome -> Green
                            else -> Red
                        }
                    )
                    Text(tx.description, style = MaterialTheme.typography.bodyLarge, color = Navy)
                    DividerSpaced()
                    LabelValue("Departamento", tx.departmentName)
                    LabelValue("Fondo", tx.fundName)
                    LabelValue("Categoría", tx.categoryName ?: "Sin categoría")
                    LabelValue("Fecha contable", DateUtils.formatDate(tx.date))
                }

                if (tx.status == TransactionStatus.CORREGIDO) {
                    InfoBanner(
                        "Este movimiento fue corregido y ya no afecta los saldos de los fondos. Se conserva como respaldo del original.",
                        background = SoftGray,
                        foreground = Navy
                    )
                    tx.supersededByTransactionId?.let { replacementId ->
                        SecondaryButton(
                            text = "Ver movimiento de reemplazo",
                            onClick = { onOpenTx(replacementId) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                if (tx.status == TransactionStatus.ANULADO) {
                    ErrorBanner("Este movimiento fue anulado y no afecta los saldos de los fondos. Se conserva visible para trazabilidad.")
                }
                if (tx.replacesTransactionId != null) {
                    InfoBanner("Este movimiento es una corrección y reemplaza a un movimiento anterior. El original queda marcado como Corregido.")
                    SecondaryButton(
                        text = "Ver movimiento original",
                        onClick = { onOpenTx(tx.replacesTransactionId) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (tx.type.isTransfer) {
                    InfoBanner("Movimiento de transferencia entre fondos. Las dos partes comparten el mismo grupo: al anular, ambas se anulan y siguen visibles.")
                }

                // Trazabilidad
                SectionTitle("Trazabilidad")
                AppCard {
                    LabelValue("Registrado por", tx.responsibleName)
                    LabelValue("Fecha de registro", DateUtils.formatDateTime(tx.createdAt))
                    LabelValue("Última modificación", DateUtils.formatDateTime(tx.updatedAt))
                    if (!tx.beneficiary.isNullOrBlank()) LabelValue("Beneficiario", tx.beneficiary)
                    if (!tx.receiptNumber.isNullOrBlank()) LabelValue("N° de comprobante", tx.receiptNumber)
                    if (!tx.observations.isNullOrBlank()) LabelValue("Observaciones", tx.observations)
                    if (tx.overspendAuthorizedBy != null) {
                        DividerSpaced()
                        LabelValue("Sobregiro autorizado por", "Administrador general")
                        LabelValue("Justificación", tx.overspendJustification.orEmpty())
                    }
                }

                // Comprobantes
                SectionTitle("Comprobantes adjuntos (${state.receipts.size})")
                if (state.receipts.isEmpty()) {
                    Text("Este movimiento no tiene comprobantes adjuntos.", style = MaterialTheme.typography.bodySmall, color = Muted)
                } else {
                    val paths by produceState(initialValue = emptyMap<String, String>(), key1 = state.receipts) {
                        value = viewModel.previewPaths(state.receipts)
                    }
                    state.receipts.forEach { receipt ->
                        ReceiptPreviewRow(receipt = receipt, path = paths[receipt.id])
                    }
                    Text(
                        "Los comprobantes están cifrados en el dispositivo. Solo se descifran para su vista previa.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted
                    )
                }

                // Acciones
                if (tx.status == TransactionStatus.CONFIRMADO && session != null) {
                    SectionTitle("Acciones permitidas")
                    val canCorrect = session.can(PermissionCode.CORREGIR_MOVIMIENTOS)
                    val canReverse = session.can(PermissionCode.ANULAR_MOVIMIENTOS)
                    if (canCorrect) {
                        if (tx.type.isTransfer) {
                            InfoBanner("Las transferencias no se corrigen directamente: anúlelas y registre una transferencia nueva.")
                        } else {
                            SecondaryButton(
                                text = "Corregir movimiento",
                                onClick = { onCorrect(tx.id) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    if (canReverse) {
                        SecondaryButton(
                            text = if (tx.type.isTransfer) "Anular transferencia (ambas partes)" else "Anular movimiento",
                            onClick = { showReverseDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            danger = true
                        )
                    }
                    if (!canCorrect && !canReverse) {
                        Text(
                            "Su rol no tiene permisos para corregir ni anular movimientos.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted
                        )
                    }
                    Text(
                        "Toda corrección o anulación conserva el registro original, el usuario, la fecha, el motivo y los valores anteriores y nuevos en la auditoría.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted
                    )
                }
            }
        }
    }

    if (showReverseDialog && tx != null) {
        AlertDialog(
            onDismissRequest = { showReverseDialog = false },
            title = { Text(if (tx.type.isTransfer) "Anular transferencia" else "Anular movimiento", color = Navy) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (tx.type.isTransfer)
                            "Se anularán ambas partes de la transferencia (${tx.movementNumber}). Los movimientos seguirán visibles como Anulados y se registrará el motivo en la auditoría."
                        else
                            "El movimiento ${tx.movementNumber} quedará en estado Anulado y dejará de afectar el saldo del fondo. No se elimina: permanece visible con su motivo.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    AppTextField(
                        value = reverseReason,
                        onValueChange = { reverseReason = it },
                        label = "Motivo de la anulación",
                        singleLine = false,
                        minLines = 2,
                        supportingText = "Mínimo 5 caracteres."
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val reason = reverseReason.trim()
                        showReverseDialog = false
                        viewModel.reverse(reason)
                        reverseReason = ""
                    },
                    enabled = reverseReason.trim().length >= 5
                ) { Text("Anular", color = Red, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showReverseDialog = false; reverseReason = "" }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun ReceiptPreviewRow(receipt: Receipt, path: String?) {
    val bitmap = remember(path) {
        if (path.isNullOrBlank()) null else runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
    }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = receipt.fileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(84.dp).clip(RoundedCornerShape(10.dp))
                )
            } else {
                Surface(modifier = Modifier.size(84.dp), color = SoftGray, shape = RoundedCornerShape(10.dp)) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.AttachFile, contentDescription = null, tint = Muted, modifier = Modifier.size(28.dp))
                    }
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(receipt.fileName, style = MaterialTheme.typography.bodyMedium, color = Navy, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(formatBytes(receipt.sizeBytes), style = MaterialTheme.typography.bodySmall, color = Muted)
                Text("Adjuntado: ${DateUtils.formatDateTime(receipt.createdAt)}", style = MaterialTheme.typography.bodySmall, color = Muted)
                if (bitmap == null) {
                    Text(
                        "Vista previa no disponible en este momento.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Red,
                        textAlign = TextAlign.Start
                    )
                }
            }
        }
    }
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(java.util.Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024 -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}
