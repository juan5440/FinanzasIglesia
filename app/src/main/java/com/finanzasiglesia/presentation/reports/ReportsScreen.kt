package com.finanzasiglesia.presentation.reports

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finanzasiglesia.data.export.CsvReportExporter
import com.finanzasiglesia.data.export.PdfReportExporter
import com.finanzasiglesia.data.export.XlsxReportExporter
import com.finanzasiglesia.domain.model.Department
import com.finanzasiglesia.domain.model.DepartmentStatus
import com.finanzasiglesia.domain.model.ExportFormat
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.ReportPeriodPreset
import com.finanzasiglesia.domain.model.ReportScope
import com.finanzasiglesia.domain.model.User
import com.finanzasiglesia.domain.model.UserSession
import com.finanzasiglesia.domain.report.ReportData
import com.finanzasiglesia.domain.repository.DepartmentRepository
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.repository.UserRepository
import com.finanzasiglesia.domain.usecase.GenerateReportUseCase
import com.finanzasiglesia.util.userMessage
import com.finanzasiglesia.presentation.components.AppCard
import com.finanzasiglesia.presentation.components.AppDropdown
import com.finanzasiglesia.presentation.components.DateField
import com.finanzasiglesia.presentation.components.DividerSpaced
import com.finanzasiglesia.presentation.components.DropdownOption
import com.finanzasiglesia.presentation.components.ErrorBanner
import com.finanzasiglesia.presentation.components.InfoBanner
import com.finanzasiglesia.presentation.components.LabelValue
import com.finanzasiglesia.presentation.components.LoadingBox
import com.finanzasiglesia.presentation.components.MainTab
import com.finanzasiglesia.presentation.components.PrimaryButton
import com.finanzasiglesia.presentation.components.SecondaryButton
import com.finanzasiglesia.presentation.components.SectionTitle
import com.finanzasiglesia.presentation.components.TabScaffold
import com.finanzasiglesia.presentation.components.TransactionRow
import com.finanzasiglesia.presentation.theme.Gold
import com.finanzasiglesia.presentation.theme.GoldLight
import com.finanzasiglesia.presentation.theme.Green
import com.finanzasiglesia.presentation.theme.Muted
import com.finanzasiglesia.presentation.theme.Navy
import com.finanzasiglesia.presentation.theme.Red
import com.finanzasiglesia.util.DateUtils
import com.finanzasiglesia.util.Money
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

data class ReportsUiState(
    val loading: Boolean = true,
    val session: UserSession? = null,
    val departments: List<Department> = emptyList(),
    val users: List<User> = emptyList(),
    val scope: ReportScope = ReportScope.DEPARTAMENTO,
    val departmentId: String? = null,
    val responsibleUserId: String? = null,
    val preset: ReportPeriodPreset = ReportPeriodPreset.MENSUAL,
    val startDate: LocalDate = DateUtils.monthRange(DateUtils.today()).first,
    val endDate: LocalDate = DateUtils.monthRange(DateUtils.today()).second,
    val generating: Boolean = false,
    val report: ReportData? = null,
    val error: String? = null,
    val message: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReportsViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    departmentRepository: DepartmentRepository,
    userRepository: UserRepository,
    private val generateReportUseCase: GenerateReportUseCase
) : ViewModel() {

    private val form = MutableStateFlow(ReportsUiState())
    private val drafts = sessionRepository.session.flatMapLatest { s ->
        if (s == null) flowOf(Triple<List<Department>, List<User>, UserSession?>(emptyList(), emptyList(), null))
        else combine(
            departmentRepository.observeDepartments(s.churchId),
            userRepository.observeUsers(s.churchId)
        ) { departments, users -> Triple(departments, users, s) }
    }

    val state: StateFlow<ReportsUiState> = combine(form, drafts) { f, (departments, users, session) ->
        if (session == null) {
            f.copy(loading = false, session = null, departments = emptyList(), users = emptyList())
        } else {
            val accessible = departments
                .filter { it.status == DepartmentStatus.ACTIVO && (session.isAdmin || it.id in session.accessibleDepartmentIds) }
                .sortedBy { it.name }
            val deptId = f.departmentId?.takeIf { id -> accessible.any { it.id == id } }
                ?: accessible.firstOrNull()?.id
            val userId = f.responsibleUserId?.takeIf { id -> users.any { it.id == id && it.churchId == session.churchId } }
            f.copy(
                loading = false,
                session = session,
                departments = accessible,
                users = users.filter { it.churchId == session.churchId }
                    .sortedWith(compareBy({ it.role != com.finanzasiglesia.domain.model.UserRole.ADMIN_GENERAL }, { it.fullName })),
                departmentId = deptId,
                responsibleUserId = userId
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReportsUiState())

    fun onScope(scope: ReportScope) = form.update { it.copy(scope = scope, report = null, error = null) }
    fun onDepartment(id: String) = form.update { it.copy(departmentId = id, report = null, error = null) }
    fun onResponsible(id: String) = form.update { it.copy(responsibleUserId = id, report = null, error = null) }

    fun onPreset(preset: ReportPeriodPreset) {
        val today = DateUtils.today()
        form.update { current ->
            val (start, end) = when (preset) {
                ReportPeriodPreset.DIARIO -> today to today
                ReportPeriodPreset.SEMANAL -> DateUtils.weekRange(today)
                ReportPeriodPreset.MENSUAL -> DateUtils.monthRange(today)
                ReportPeriodPreset.ANUAL -> DateUtils.yearRange(today.year)
                ReportPeriodPreset.PERSONALIZADO -> current.startDate to current.endDate
            }
            current.copy(preset = preset, startDate = start, endDate = end, report = null, error = null)
        }
    }

    fun onStartDate(d: LocalDate) = form.update {
        it.copy(startDate = d, preset = ReportPeriodPreset.PERSONALIZADO, report = null, error = null)
    }

    fun onEndDate(d: LocalDate) = form.update {
        it.copy(endDate = d, preset = ReportPeriodPreset.PERSONALIZADO, report = null, error = null)
    }

    fun generate() {
        val s = state.value
        if (s.generating) return
        val session = s.session
        if (session == null) {
            form.update { it.copy(error = "La sesión expiró. Inicie sesión nuevamente.") }
            return
        }
        if (!session.can(PermissionCode.GENERAR_REPORTES)) {
            form.update { it.copy(error = "No tiene permiso para: ${PermissionCode.GENERAR_REPORTES.label}.") }
            return
        }
        val error = when {
            s.startDate > s.endDate -> "La fecha de inicio no puede ser posterior a la fecha de fin."
            s.scope == ReportScope.DEPARTAMENTO && s.departmentId.isNullOrBlank() -> "Seleccione el departamento del reporte."
            s.scope == ReportScope.ENCARGADO && s.responsibleUserId.isNullOrBlank() -> "Seleccione al encargado del reporte."
            else -> null
        }
        if (error != null) {
            form.update { it.copy(error = error) }
            return
        }
        viewModelScope.launch {
            form.update { it.copy(generating = true, error = null, report = null) }
            generateReportUseCase(
                scope = s.scope,
                departmentId = s.departmentId.takeIf { s.scope == ReportScope.DEPARTAMENTO },
                responsibleUserId = s.responsibleUserId.takeIf { s.scope == ReportScope.ENCARGADO },
                startDate = s.startDate,
                endDate = s.endDate,
                preset = s.preset
            ).fold(
                onSuccess = { report -> form.update { it.copy(generating = false, report = report) } },
                onFailure = { e -> form.update { it.copy(generating = false, error = e.userMessage()) } }
            )
        }
    }

    fun onExportSuccess(format: ExportFormat) {
        form.update { it.copy(message = "Reporte ${format.label} guardado correctamente en el destino elegido.") }
    }

    fun onExportError(error: Throwable) {
        form.update { it.copy(error = "No se pudo exportar: ${error.userMessage()}") }
    }

    fun clearMessage() = form.update { it.copy(message = null, error = null) }

    fun dismissError() = form.update { it.copy(error = null) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportsScreen(
    onSelectTab: (String) -> Unit,
    viewModel: ReportsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session = state.session
    val canReport = session?.can(PermissionCode.GENERAR_REPORTES) == true

    fun finishExport(uri: Uri?, format: ExportFormat) {
        val report = state.report
        if (uri == null) return
        if (report == null) {
            viewModel.onExportError(IllegalStateException("Primero genere el reporte."))
            return
        }
        scope.launch {
            val error = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = when (format) {
                        ExportFormat.PDF -> PdfReportExporter.export(report)
                        ExportFormat.EXCEL -> XlsxReportExporter.export(report)
                        ExportFormat.CSV -> CsvReportExporter.export(report)
                    }
                    val stream = context.contentResolver.openOutputStream(uri)
                        ?: error("No se pudo abrir el archivo de destino.")
                    stream.use { it.write(bytes) }
                }.exceptionOrNull()
            }
            if (error == null) viewModel.onExportSuccess(format) else viewModel.onExportError(error)
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        finishExport(uri, ExportFormat.PDF)
    }
    val xlsxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri -> finishExport(uri, ExportFormat.EXCEL) }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        finishExport(uri, ExportFormat.CSV)
    }
    val exportBaseName = remember(state.report) {
        val r = state.report
        if (r == null) "Reporte" else "Reporte_${r.scope.name.lowercase()}_${DateUtils.formatIsoDate(r.startDate)}_${DateUtils.formatIsoDate(r.endDate)}"
    }

    TabScaffold(
        selected = MainTab.REPORTES,
        onSelect = { onSelectTab(it.route) },
        title = "Reportes",
        subtitle = session?.churchName,
        message = state.message,
        onMessageShown = viewModel::clearMessage,
        scrollable = true
    ) {
        if (state.loading) {
            LoadingBox()
            return@TabScaffold
        }
        if (session == null) {
            ErrorBanner("La sesión expiró. Inicie sesión nuevamente.")
            return@TabScaffold
        }
        state.error?.let { ErrorBanner(it) }
        if (!canReport) {
            InfoBanner("Su usuario no tiene el permiso \"${PermissionCode.GENERAR_REPORTES.label}\". Solicite al administrador general que se lo asigne.")
            return@TabScaffold
        }

        InfoBanner(
            "Los reportes incluyen todos los movimientos del rango (confirmados, corregidos y anulados); solo los Confirmados suman en los totales. " +
                "Puede exportarlos en PDF (con firmas y nota legal), Excel (.xlsx) o CSV."
        )

        SectionTitle("Configuración del reporte")
        AppCard {
            AppDropdown(
                label = "Tipo de reporte",
                selected = state.scope,
                options = ReportScope.entries.map { DropdownOption(it, it.label) },
                onSelect = viewModel::onScope
            )
            if (state.scope == ReportScope.DEPARTAMENTO) {
                AppDropdown(
                    label = "Departamento",
                    selected = state.departmentId,
                    options = state.departments.map { DropdownOption(it.id, it.name) },
                    onSelect = viewModel::onDepartment,
                    placeholder = "Seleccione un departamento"
                )
                if (state.departments.isEmpty()) {
                    Text("No hay departamentos activos a los que tenga acceso.", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            }
            if (state.scope == ReportScope.ENCARGADO) {
                AppDropdown(
                    label = "Encargado (responsable de los movimientos)",
                    selected = state.responsibleUserId,
                    options = state.users.map { u ->
                        DropdownOption(u.id, "${u.fullName} · ${u.role.label}")
                    },
                    onSelect = viewModel::onResponsible,
                    placeholder = "Seleccione un usuario"
                )
                InfoBanner(
                    "El reporte por encargado muestra los movimientos registrados por la persona seleccionada. No incluye saldo inicial ni saldo final porque agrupa movimientos por responsable, no por fondo."
                )
            }
            Text("Período", style = MaterialTheme.typography.titleSmall, color = Navy)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ReportPeriodPreset.entries.forEach { preset ->
                    AssistChip(
                        onClick = { viewModel.onPreset(preset) },
                        label = { Text(preset.label, style = MaterialTheme.typography.bodySmall) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (state.preset == preset) GoldLight else Color.Transparent,
                            labelColor = if (state.preset == preset) Navy else Muted
                        )
                    )
                }
            }
            if (state.preset == ReportPeriodPreset.PERSONALIZADO) {
                DateField(label = "Fecha de inicio", date = state.startDate, onDateChange = viewModel::onStartDate)
                DateField(label = "Fecha de fin", date = state.endDate, onDateChange = viewModel::onEndDate)
            } else {
                LabelValue("Rango calculado", DateUtils.formatPeriod(state.startDate, state.endDate), bold = true)
                Text(
                    "Los presets se calculan a partir de la fecha actual (${DateUtils.formatDate(DateUtils.startOfDayUtc(DateUtils.today()))}). Para otro rango elija Personalizado.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted
                )
            }
            InfoBanner("El rango máximo permitido es de 10 años. El reporte queda firmado como elaborado por usted con la fecha y hora de generación.", background = Color(0xFFEAF1F9), foreground = Navy)
        }

        PrimaryButton(
            text = "Generar reporte",
            onClick = viewModel::generate,
            loading = state.generating
        )

        val report = state.report
        if (report != null) {
            SectionTitle("Vista previa del reporte")
            ReportPreview(report)
            SectionTitle("Exportar")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(
                    text = "PDF",
                    onClick = { pdfLauncher.launch("$exportBaseName.pdf") },
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = "Excel",
                    onClick = { xlsxLauncher.launch("$exportBaseName.xlsx") },
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = "CSV",
                    onClick = { csvLauncher.launch("$exportBaseName.csv") },
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                "Se abrirá el selector de archivos del sistema para elegir dónde guardar el reporte (almacenamiento del dispositivo, Drive local, etc.). " +
                    "El PDF incluye bloques de firma y la nota legal; Excel y CSV incluyen los mismos datos y la nota legal.",
                style = MaterialTheme.typography.bodySmall,
                color = Muted
            )
        }
    }
}

@Composable
private fun ReportPreview(report: ReportData) {
    AppCard {
        Text(report.church.name, style = MaterialTheme.typography.labelMedium, color = Gold, fontWeight = FontWeight.Bold)
        Text(report.title, style = MaterialTheme.typography.titleLarge, color = Navy)
        LabelValue("Alcance", report.scopeLabel, bold = true)
        LabelValue("Período", report.periodLabel)
        LabelValue("Preset", report.presetLabel)
        LabelValue("Generado", DateUtils.formatDateTime(report.generatedAt))
        LabelValue("Elaborado por", report.generatedByName)
        LabelValue("Rol", report.generatedByRole)
        report.reviewedBy?.let { LabelValue("Revisado por (tesorero/a del depto.)", it) }
    }
    report.partialScopeNotice?.let {
        InfoBanner(it)
    }
    AppCard {
        Text("Resumen", style = MaterialTheme.typography.titleSmall, color = Navy)
        val s = report.summary
        s.openingCents?.let { LabelValue("Saldo inicial", Money.format(it), bold = true) }
        LabelValue("Ingresos confirmados", "+${Money.format(s.incomeCents)}", Green, bold = true)
        LabelValue("Egresos confirmados", "−${Money.format(s.expenseCents)}", Red, bold = true)
        LabelValue("Transferencias recibidas", "+${Money.format(s.transferInCents)}", Green)
        LabelValue("Transferencias enviadas", "−${Money.format(s.transferOutCents)}", Red)
        s.netCents?.let { LabelValue("Movimiento neto del período", Money.formatSigned(it), Navy, bold = true) }
        s.closingCents?.let { LabelValue("Saldo final", Money.format(it), Navy, bold = true) }
        DividerSpaced()
        LabelValue("Movimientos confirmados", s.confirmedCount.toString())
        LabelValue("Movimientos corregidos (no suman)", s.correctedCount.toString())
        LabelValue("Movimientos anulados (no suman)", s.annulledCount.toString())
    }
    if (report.categoryTotals.isNotEmpty()) {
        AppCard {
            Text("Totales por categoría (solo confirmados)", style = MaterialTheme.typography.titleSmall, color = Navy)
            report.categoryTotals.forEach { c ->
                LabelValue(
                    label = "${c.type.label} · ${c.name} (${c.count})",
                    value = Money.format(c.totalCents),
                    valueColor = if (c.type.isIncome) Green else Red,
                    bold = true
                )
            }
        }
    }
    if (report.fundTotals.isNotEmpty()) {
        AppCard {
            Text("Totales por fondo (solo confirmados)", style = MaterialTheme.typography.titleSmall, color = Navy)
            report.fundTotals.forEach { f ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${f.departmentName} · ${f.fundName}", style = MaterialTheme.typography.bodyMedium, color = Navy, fontWeight = FontWeight.SemiBold)
                    LabelValue("Ingresos / Egresos", "+${Money.format(f.incomeCents)} / −${Money.format(f.expenseCents)}")
                    LabelValue("Transferencias recibidas / enviadas", "+${Money.format(f.transferInCents)} / −${Money.format(f.transferOutCents)}")
                    LabelValue("Neto del período", Money.formatSigned(f.netCents), bold = true)
                    DividerSpaced()
                }
            }
        }
    }
    SectionTitle("Movimientos del período (${report.transactions.size})")
    if (report.transactions.isEmpty()) {
        AppCard {
            Text("No hay movimientos registrados en este rango para el alcance seleccionado.", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    } else {
        report.transactions.forEach { tx ->
            TransactionRow(tx = tx, showDepartment = true)
        }
    }
    AppCard {
        Text("Firmas", style = MaterialTheme.typography.titleSmall, color = Navy)
        LabelValue("Elaborado por", report.elaboratedBy)
        LabelValue("Revisado por", report.reviewedBy ?: "________________________")
        LabelValue("Autorizado por", report.authorizedBy ?: "________________________")
        DividerSpaced()
        Text("Nota legal", style = MaterialTheme.typography.titleSmall, color = Navy)
        Text(report.legalNote, style = MaterialTheme.typography.bodySmall, color = Muted)
    }
}
