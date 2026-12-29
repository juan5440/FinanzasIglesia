package com.finanzasiglesia.presentation.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finanzasiglesia.domain.model.Department
import com.finanzasiglesia.domain.model.DepartmentDraft
import com.finanzasiglesia.domain.model.DepartmentStatus
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.User
import com.finanzasiglesia.domain.model.UserSession
import com.finanzasiglesia.domain.repository.DepartmentRepository
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.repository.UserRepository
import com.finanzasiglesia.domain.usecase.SaveDepartmentUseCase
import com.finanzasiglesia.util.userMessage
import com.finanzasiglesia.presentation.components.AppCard
import com.finanzasiglesia.presentation.components.AppDropdown
import com.finanzasiglesia.presentation.components.AppPage
import com.finanzasiglesia.presentation.components.AppTextField
import com.finanzasiglesia.presentation.components.CheckRow
import com.finanzasiglesia.presentation.components.ChipBadge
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
import com.finanzasiglesia.presentation.theme.GreenLight
import com.finanzasiglesia.presentation.theme.Green
import com.finanzasiglesia.presentation.theme.Muted
import com.finanzasiglesia.presentation.theme.Navy
import com.finanzasiglesia.presentation.theme.SoftGray
import com.finanzasiglesia.util.DateUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private data class DepartmentFormState(
    val visible: Boolean = false,
    val editingId: String? = null,
    val name: String = "",
    val description: String = "",
    val secretaryUserId: String? = null,
    val treasurerUserId: String? = null,
    val active: Boolean = true,
    val saving: Boolean = false,
    val error: String? = null
)

data class DepartmentsUiState(
    val loading: Boolean = true,
    val session: UserSession? = null,
    val departments: List<Department> = emptyList(),
    val users: List<User> = emptyList(),
    val formVisible: Boolean = false,
    val editingId: String? = null,
    val name: String = "",
    val description: String = "",
    val secretaryUserId: String? = null,
    val treasurerUserId: String? = null,
    val active: Boolean = true,
    val saving: Boolean = false,
    val formError: String? = null,
    val message: String? = null
) {
    val canManage: Boolean get() = session?.can(PermissionCode.ADMINISTRAR_DEPARTAMENTOS) == true
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DepartmentsViewModel @Inject constructor(
    sessionRepository: SessionRepository,
    departmentRepository: DepartmentRepository,
    userRepository: UserRepository,
    private val saveDepartmentUseCase: SaveDepartmentUseCase
) : ViewModel() {

    private val form = MutableStateFlow(DepartmentFormState())
    private val message = MutableStateFlow<String?>(null)

    private val data = sessionRepository.session.flatMapLatest { s ->
        if (s == null) flowOf(null)
        else combine(
            departmentRepository.observeDepartments(s.churchId),
            userRepository.observeUsers(s.churchId)
        ) { departments, users -> Triple(s, departments, users) }
    }

    val state: StateFlow<DepartmentsUiState> = combine(data, form, message) { triple, f, msg ->
        if (triple == null) {
            DepartmentsUiState(loading = false)
        } else {
            val (session, departments, users) = triple
            DepartmentsUiState(
                loading = false,
                session = session,
                departments = departments.sortedWith(compareBy({ it.status != DepartmentStatus.ACTIVO }, { it.name })),
                users = users.sortedWith(compareBy({ it.status.name != "ACTIVO" }, { it.fullName })),
                formVisible = f.visible,
                editingId = f.editingId,
                name = f.name,
                description = f.description,
                secretaryUserId = f.secretaryUserId,
                treasurerUserId = f.treasurerUserId,
                active = f.active,
                saving = f.saving,
                formError = f.error,
                message = msg
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DepartmentsUiState())

    fun startNew() = form.update {
        DepartmentFormState(visible = true)
    }

    fun startEdit(department: Department) = form.update {
        DepartmentFormState(
            visible = true,
            editingId = department.id,
            name = department.name,
            description = department.description,
            secretaryUserId = department.secretaryUserId,
            treasurerUserId = department.treasurerUserId,
            active = department.status == DepartmentStatus.ACTIVO
        )
    }

    fun cancelForm() = form.update { DepartmentFormState() }
    fun onName(v: String) = form.update { it.copy(name = v, error = null) }
    fun onDescription(v: String) = form.update { it.copy(description = v, error = null) }
    fun onSecretary(v: String) = form.update { it.copy(secretaryUserId = v.ifBlank { null }, error = null) }
    fun onTreasurer(v: String) = form.update { it.copy(treasurerUserId = v.ifBlank { null }, error = null) }
    fun onActive(v: Boolean) = form.update { it.copy(active = v, error = null) }

    fun save() {
        val f = form.value
        if (f.saving) return
        val error = when {
            f.name.trim().length < 3 -> "El nombre del departamento debe tener al menos 3 caracteres."
            f.secretaryUserId != null && f.secretaryUserId == f.treasurerUserId ->
                "El secretario/a y el tesorero/a deben ser personas diferentes."
            else -> null
        }
        if (error != null) {
            form.update { it.copy(error = error) }
            return
        }
        viewModelScope.launch {
            form.update { it.copy(saving = true, error = null) }
            saveDepartmentUseCase(
                DepartmentDraft(
                    id = f.editingId,
                    name = f.name,
                    description = f.description,
                    secretaryUserId = f.secretaryUserId,
                    treasurerUserId = f.treasurerUserId,
                    status = if (f.active) DepartmentStatus.ACTIVO else DepartmentStatus.INACTIVO
                )
            ).fold(
                onSuccess = {
                    form.value = DepartmentFormState()
                    message.value = "Departamento guardado correctamente."
                },
                onFailure = { e -> form.update { it.copy(saving = false, error = e.userMessage()) } }
            )
        }
    }

    fun onMessageShown() {
        message.value = null
    }
}

@Composable
fun DepartmentsScreen(
    onBack: () -> Unit,
    viewModel: DepartmentsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val session = state.session

    AppPage(
        title = "Departamentos",
        subtitle = session?.churchName,
        onBack = onBack,
        message = state.message,
        onMessageShown = viewModel::onMessageShown
    ) {
        if (state.loading) {
            LoadingBox()
            return@AppPage
        }
        if (session == null) {
            ErrorBanner("La sesión expiró. Inicie sesión nuevamente.")
            return@AppPage
        }
        if (!state.canManage) {
            InfoBanner("Su usuario no tiene el permiso \"${PermissionCode.ADMINISTRAR_DEPARTAMENTOS.label}\". Puede consultar los departamentos pero no modificarlos.")
        } else if (!state.formVisible) {
            SecondaryButton(
                text = "Nuevo departamento",
                onClick = viewModel::startNew,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (state.formVisible) {
            SectionTitle(if (state.editingId == null) "Nuevo departamento" else "Editar departamento")
            state.formError?.let { ErrorBanner(it) }
            AppCard {
                AppTextField(state.name, viewModel::onName, "Nombre del departamento")
                AppTextField(
                    state.description, viewModel::onDescription, "Descripción (opcional)",
                    singleLine = false, minLines = 2
                )
                val activeUsers = state.users.filter {
                    it.status == com.finanzasiglesia.domain.model.AccountStatus.ACTIVO ||
                        it.id == state.secretaryUserId ||
                        it.id == state.treasurerUserId
                }
                val options = listOf(DropdownOption("", "Sin asignar")) + activeUsers.map { u ->
                    DropdownOption(u.id, "${u.fullName} · ${u.role.label}")
                }
                AppDropdown(
                    label = "Secretario/a",
                    selected = state.secretaryUserId ?: "",
                    options = options,
                    onSelect = viewModel::onSecretary
                )
                AppDropdown(
                    label = "Tesorero/a",
                    selected = state.treasurerUserId ?: "",
                    options = options,
                    onSelect = viewModel::onTreasurer
                )
                CheckRow(
                    checked = state.active,
                    onCheckedChange = viewModel::onActive,
                    title = "Departamento activo",
                    subtitle = "Un departamento inactivo no permite nuevos movimientos ni fondos; conserva su historial."
                )
                Text(
                    "Una misma persona puede ser secretario/a o tesorero/a en varios departamentos. Cada departamento mantiene sus cuentas y fondos separados.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(
                        text = "Cancelar",
                        onClick = viewModel::cancelForm,
                        modifier = Modifier.weight(1f),
                        enabled = !state.saving
                    )
                    PrimaryButton(
                        text = "Guardar",
                        onClick = viewModel::save,
                        modifier = Modifier.weight(1f),
                        loading = state.saving
                    )
                }
            }
        }

        SectionTitle("Departamentos (${state.departments.size})")
        if (state.departments.isEmpty()) {
            AppCard {
                EmptyState(
                    title = "Sin departamentos",
                    message = "Cree el primer departamento para organizar los fondos y movimientos de la iglesia."
                )
            }
        } else {
            state.departments.forEach { dept ->
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(dept.name, style = MaterialTheme.typography.titleMedium, color = Navy, modifier = Modifier.weight(1f))
                        ChipBadge(
                            dept.status.label,
                            background = if (dept.status == DepartmentStatus.ACTIVO) GreenLight else SoftGray,
                            foreground = if (dept.status == DepartmentStatus.ACTIVO) Green else Muted
                        )
                    }
                    if (dept.description.isNotBlank()) {
                        Text(dept.description, style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    DividerSpaced()
                    LabelValue("Secretario/a", dept.secretaryName ?: "Sin asignar", bold = false)
                    LabelValue("Tesorero/a", dept.treasurerName ?: "Sin asignar")
                    LabelValue("Creado", DateUtils.formatDate(dept.createdAt))
                    if (state.canManage) {
                        SecondaryButton(
                            text = "Editar departamento",
                            onClick = { viewModel.startEdit(dept) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
