package com.finanzasiglesia.presentation.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finanzasiglesia.domain.model.AccountStatus
import com.finanzasiglesia.domain.model.ALL_PERMISSIONS
import com.finanzasiglesia.domain.model.Department
import com.finanzasiglesia.domain.model.DepartmentAssignmentDraft
import com.finanzasiglesia.domain.model.DepartmentStatus
import com.finanzasiglesia.domain.model.MemberRole
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.User
import com.finanzasiglesia.domain.model.UserDraft
import com.finanzasiglesia.domain.model.UserRole
import com.finanzasiglesia.domain.model.UserSession
import com.finanzasiglesia.domain.model.defaultPermissionsFor
import com.finanzasiglesia.domain.repository.DepartmentRepository
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.repository.UserRepository
import com.finanzasiglesia.domain.usecase.CreateUserUseCase
import com.finanzasiglesia.domain.usecase.UpdateUserUseCase
import com.finanzasiglesia.util.userMessage
import com.finanzasiglesia.presentation.components.AppCard
import com.finanzasiglesia.presentation.components.AppDropdown
import com.finanzasiglesia.presentation.components.AppPage
import com.finanzasiglesia.presentation.components.AppPasswordField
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
import com.finanzasiglesia.presentation.navigation.stringArg
import com.finanzasiglesia.presentation.theme.Green
import com.finanzasiglesia.presentation.theme.GreenLight
import com.finanzasiglesia.presentation.theme.Muted
import com.finanzasiglesia.presentation.theme.Navy
import com.finanzasiglesia.presentation.theme.SoftGray
import com.finanzasiglesia.util.DateUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// ===================== Lista de usuarios =====================

data class UsersUiState(
    val loading: Boolean = true,
    val session: UserSession? = null,
    val users: List<User> = emptyList()
) {
    val canManage: Boolean get() = session?.can(PermissionCode.ADMINISTRAR_USUARIOS) == true
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class UsersViewModel @Inject constructor(
    sessionRepository: SessionRepository,
    userRepository: UserRepository
) : ViewModel() {
    val state: StateFlow<UsersUiState> = sessionRepository.session
        .flatMapLatest { s ->
            if (s == null) flowOf(UsersUiState(loading = false))
            else userRepository.observeUsers(s.churchId).map { users ->
                UsersUiState(
                    loading = false,
                    session = s,
                    users = users.sortedWith(
                        compareBy({ it.status != AccountStatus.ACTIVO }, { it.role.ordinal }, { it.fullName })
                    )
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UsersUiState())
}

@Composable
fun UsersScreen(
    onBack: () -> Unit,
    onNew: () -> Unit,
    onEdit: (String) -> Unit,
    viewModel: UsersViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val session = state.session

    AppPage(
        title = "Usuarios y permisos",
        subtitle = session?.churchName,
        onBack = onBack,
        scrollable = false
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
            InfoBanner("Su usuario no tiene el permiso \"${PermissionCode.ADMINISTRAR_USUARIOS.label}\". Solo puede consultar la lista de usuarios.")
        } else {
            PrimaryButton(text = "Nuevo usuario", onClick = onNew)
        }
        if (!state.canManage) {
            state.users.forEach { user -> UserCard(user, session.userId, editable = false, onEdit = onEdit) }
            return@AppPage
        }
        if (state.users.isEmpty()) {
            EmptyState(
                title = "Sin usuarios",
                message = "Cree los usuarios de la iglesia y asigne sus permisos según la labor que realizan."
            )
            return@AppPage
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(state.users, key = { it.id }) { user ->
                UserCard(user, session.userId, editable = true, onEdit = onEdit)
            }
        }
    }
}

@Composable
private fun UserCard(user: User, currentUserId: String, editable: Boolean, onEdit: (String) -> Unit) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(user.fullName, style = MaterialTheme.typography.titleMedium, color = Navy, modifier = Modifier.weight(1f))
            ChipBadge(
                user.status.label,
                background = if (user.status == AccountStatus.ACTIVO) GreenLight else SoftGray,
                foreground = if (user.status == AccountStatus.ACTIVO) Green else Muted
            )
        }
        Text(
            "${user.role.label} · Usuario: ${user.username}" + if (user.id == currentUserId) " (usted)" else "",
            style = MaterialTheme.typography.bodySmall,
            color = Muted
        )
        if (user.position.isNotBlank()) {
            Text(user.position, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        if (user.isLocked) {
            Text(
                "Cuenta bloqueada temporalmente por intentos fallidos hasta ${DateUtils.formatDateTime(user.lockedUntil)}.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        DividerSpaced()
        LabelValue("Permisos", if (user.role == UserRole.ADMIN_GENERAL) "Todos (administrador general)" else "${user.permissions.size} de ${PermissionCode.entries.size}")
        if (user.role != UserRole.ADMIN_GENERAL) {
            LabelValue("Departamentos", user.departmentAssignments.size.toString())
        }
        LabelValue("Último acceso", if (user.lastAccessAt > 0) DateUtils.formatDateTime(user.lastAccessAt) else "Nunca")
        if (editable) {
            SecondaryButton(
                text = "Editar usuario",
                onClick = { onEdit(user.id) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// ===================== Formulario de usuario =====================

data class UserFormUiState(
    val loading: Boolean = true,
    val editing: Boolean = false,
    val userId: String = "",
    val fullName: String = "",
    val username: String = "",
    val position: String = "",
    val role: UserRole = UserRole.SECRETARIO,
    val originalRole: UserRole = UserRole.SECRETARIO,
    val status: AccountStatus = AccountStatus.ACTIVO,
    val originalStatus: AccountStatus = AccountStatus.ACTIVO,
    val permissions: Set<PermissionCode> = defaultPermissionsFor(UserRole.SECRETARIO),
    val churchDepartments: List<Department> = emptyList(),
    val departmentAssignments: Map<String, MemberRole> = emptyMap(),
    val password: String = "",
    val passwordConfirm: String = "",
    val pin: String = "",
    val removePin: Boolean = false,
    val isSelf: Boolean = false,
    val saving: Boolean = false,
    val loadError: String? = null,
    val actionError: String? = null,
    val done: Boolean = false
)

@HiltViewModel
class UserFormViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val sessionRepository: SessionRepository,
    private val userRepository: UserRepository,
    private val departmentRepository: DepartmentRepository,
    private val createUserUseCase: CreateUserUseCase,
    private val updateUserUseCase: UpdateUserUseCase
) : ViewModel() {

    private val _state = MutableStateFlow(UserFormUiState())
    val state: StateFlow<UserFormUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val session = sessionRepository.currentSession()
        if (session == null) {
            _state.update { it.copy(loading = false, loadError = "La sesión expiró. Inicie sesión nuevamente.") }
            return
        }
        if (!session.can(PermissionCode.ADMINISTRAR_USUARIOS)) {
            _state.update { it.copy(loading = false, loadError = "No tiene permiso para: ${PermissionCode.ADMINISTRAR_USUARIOS.label}.") }
            return
        }
        val churchDepts = departmentRepository.getDepartments(session.churchId)
            .filter { it.status == DepartmentStatus.ACTIVO }
            .sortedBy { it.name }
        val userId = savedStateHandle.stringArg("userId")
        if (userId.isBlank()) {
            _state.update { it.copy(loading = false, editing = false, churchDepartments = churchDepts) }
            return
        }
        val user = userRepository.getUser(userId)
        if (user == null || user.churchId != session.churchId) {
            _state.update { it.copy(loading = false, loadError = "Usuario no encontrado en su iglesia.") }
            return
        }
        _state.update {
            it.copy(
                loading = false,
                editing = true,
                userId = user.id,
                fullName = user.fullName,
                username = user.username,
                position = user.position,
                role = user.role,
                originalRole = user.role,
                status = user.status,
                originalStatus = user.status,
                permissions = if (user.role == UserRole.ADMIN_GENERAL) ALL_PERMISSIONS else user.permissions,
                churchDepartments = churchDepts,
                departmentAssignments = user.departmentAssignments.associate { a -> a.departmentId to a.role },
                isSelf = user.id == session.userId
            )
        }
    }

    fun onFullName(v: String) = _state.update { it.copy(fullName = v, actionError = null) }
    fun onUsername(v: String) = _state.update { it.copy(username = v, actionError = null) }
    fun onPosition(v: String) = _state.update { it.copy(position = v, actionError = null) }
    fun onPassword(v: String) = _state.update { it.copy(password = v, actionError = null) }
    fun onPasswordConfirm(v: String) = _state.update { it.copy(passwordConfirm = v, actionError = null) }
    fun onPin(v: String) = _state.update { it.copy(pin = v.filter { c -> c.isDigit() }.take(6), actionError = null) }
    fun onRemovePin(v: Boolean) = _state.update { it.copy(removePin = v, pin = if (v) "" else it.pin, actionError = null) }

    fun onRole(role: UserRole) = _state.update {
        it.copy(
            role = role,
            permissions = if (role == UserRole.ADMIN_GENERAL) ALL_PERMISSIONS else defaultPermissionsFor(role),
            actionError = null
        )
    }

    fun onStatus(status: AccountStatus) = _state.update { it.copy(status = status, actionError = null) }

    fun toggleDepartment(departmentId: String, checked: Boolean) = _state.update { s ->
        val defaultMemberRole = if (s.role == UserRole.SECRETARIO) MemberRole.SECRETARIO else MemberRole.TESORERO
        val next = if (checked) s.departmentAssignments + (departmentId to defaultMemberRole)
        else s.departmentAssignments - departmentId
        s.copy(departmentAssignments = next, actionError = null)
    }

    fun onDepartmentRole(departmentId: String, memberRole: MemberRole) = _state.update { s ->
        s.copy(departmentAssignments = s.departmentAssignments + (departmentId to memberRole), actionError = null)
    }

    fun togglePermission(code: PermissionCode) = _state.update { s ->
        val next = if (code in s.permissions) s.permissions - code else s.permissions + code
        s.copy(permissions = next, actionError = null)
    }

    fun resetPermissions() = _state.update { s ->
        s.copy(permissions = defaultPermissionsFor(s.role), actionError = null)
    }

    fun save() {
        val s = _state.value
        if (s.saving || s.done || s.loadError != null) return
        val error = when {
            s.fullName.trim().length < 3 -> "El nombre completo debe tener al menos 3 caracteres."
            s.username.trim().isBlank() -> "Ingrese un nombre de usuario."
            s.isSelf && (s.role != s.originalRole || s.status != s.originalStatus) ->
                "No puede cambiar su propio rol ni desactivar su propia cuenta."
            !s.editing && s.password.isBlank() -> "La contraseña es obligatoria para un usuario nuevo."
            s.password != s.passwordConfirm -> "La contraseña y su confirmación no coinciden."
            s.removePin && s.pin.isNotBlank() -> "No puede indicar un PIN nuevo y eliminar el PIN anterior al mismo tiempo."
            else -> null
        }
        if (error != null) {
            _state.update { it.copy(actionError = error) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(saving = true, actionError = null) }
            val permissions = if (s.role == UserRole.ADMIN_GENERAL) ALL_PERMISSIONS else s.permissions
            val draft = UserDraft(
                fullName = s.fullName,
                username = s.username,
                position = s.position,
                role = s.role,
                password = s.password,
                pin = s.pin.trim().takeIf { it.isNotBlank() && !s.removePin },
                status = s.status,
                permissions = permissions,
                departmentAssignments = if (s.role == UserRole.ADMIN_GENERAL) null else s.departmentAssignments.map { (deptId, role) ->
                    DepartmentAssignmentDraft(deptId, role)
                }
            )
            val result = if (s.editing) {
                updateUserUseCase(s.userId, draft, removePin = s.removePin)
            } else {
                createUserUseCase(draft)
            }
            result.fold(
                onSuccess = { _state.update { it.copy(saving = false, done = true) } },
                onFailure = { e -> _state.update { it.copy(saving = false, actionError = e.userMessage()) } }
            )
        }
    }
}

@Composable
fun UserFormScreen(
    onBack: () -> Unit,
    viewModel: UserFormViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onBack() }

    AppPage(
        title = if (state.editing) "Editar usuario" else "Nuevo usuario",
        subtitle = state.fullName.takeIf { state.editing && it.isNotBlank() },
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

        SectionTitle("Datos de la persona")
        AppTextField(state.fullName, viewModel::onFullName, "Nombre completo", imeAction = ImeAction.Next)
        AppTextField(state.position, viewModel::onPosition, "Cargo o función (opcional, ej.: Tesorero general)", imeAction = ImeAction.Next)

        SectionTitle("Acceso")
        AppTextField(
            value = state.username,
            onValueChange = viewModel::onUsername,
            label = "Nombre de usuario",
            supportingText = "Minúsculas, sin espacios. Se usa para iniciar sesión.",
            imeAction = ImeAction.Next
        )
        AppPasswordField(
            value = state.password,
            onValueChange = viewModel::onPassword,
            label = if (state.editing) "Nueva contraseña (dejar vacío para conservar)" else "Contraseña",
            supportingText = "Mínimo 8 caracteres, con letras y números.",
            imeAction = ImeAction.Next
        )
        AppPasswordField(
            value = state.passwordConfirm,
            onValueChange = viewModel::onPasswordConfirm,
            label = "Confirmar contraseña",
            imeAction = ImeAction.Next
        )
        AppTextField(
            value = state.pin,
            onValueChange = viewModel::onPin,
            label = if (state.editing) "Nuevo PIN de 6 dígitos (opcional)" else "PIN de 6 dígitos (opcional)",
            keyboardType = KeyboardType.NumberPassword,
            enabled = !state.removePin,
            supportingText = "El PIN permite iniciar sesión rápidamente en este dispositivo. Puede dejarlo vacío.",
            imeAction = ImeAction.Done
        )
        if (state.editing) {
            CheckRow(
                checked = state.removePin,
                onCheckedChange = viewModel::onRemovePin,
                title = "Eliminar el PIN actual",
                subtitle = "El usuario quedará iniciando sesión solo con su contraseña."
            )
        }

        SectionTitle("Rol y estado")
        AppDropdown(
            label = "Rol",
            selected = state.role,
            options = UserRole.entries.map { DropdownOption(it, it.label) },
            onSelect = viewModel::onRole,
            enabled = !state.isSelf && !state.saving
        )
        Text(state.role.description, style = MaterialTheme.typography.bodySmall, color = Muted)
        AppDropdown(
            label = "Estado de la cuenta",
            selected = state.status,
            options = AccountStatus.entries.map { DropdownOption(it, it.label) },
            onSelect = viewModel::onStatus,
            enabled = !state.isSelf && !state.saving
        )
        if (state.isSelf) {
            InfoBanner("Está editando su propia cuenta: no puede cambiar su rol ni desactivarla para evitar que pierda el acceso de administración.")
        }

        SectionTitle("Departamentos asignados")
        if (state.role == UserRole.ADMIN_GENERAL) {
            InfoBanner("El administrador general tiene acceso a todos los departamentos de la iglesia.")
        } else if (state.churchDepartments.isEmpty()) {
            InfoBanner("No hay departamentos activos creados aún. Cree departamentos primero para asignarlos.")
        } else {
            InfoBanner("Puede asignar a esta persona a varios departamentos y elegir si será secretario/a o tesorero/a en cada uno.")
            AppCard {
                state.churchDepartments.forEach { dept ->
                    val assignedRole = state.departmentAssignments[dept.id]
                    val checked = assignedRole != null
                    CheckRow(
                        checked = checked,
                        onCheckedChange = { viewModel.toggleDepartment(dept.id, it) },
                        title = dept.name,
                        subtitle = if (checked) "Cargo en este departamento: ${assignedRole!!.label}" else "Sin acceso a este departamento",
                        enabled = !state.saving
                    )
                    if (checked) {
                        AppDropdown(
                            label = "Cargo en ${dept.name}",
                            selected = assignedRole!!,
                            options = listOf(
                                DropdownOption(MemberRole.TESORERO, MemberRole.TESORERO.label),
                                DropdownOption(MemberRole.SECRETARIO, MemberRole.SECRETARIO.label)
                            ),
                            onSelect = { viewModel.onDepartmentRole(dept.id, it) },
                            enabled = !state.saving
                        )
                    }
                }
            }
        }

        SectionTitle("Permisos")
        InfoBanner(
            "Los permisos se aplican en la lógica de la aplicación (no solo en la interfaz). Cuando el usuario ingresa a un departamento con un cargo distinto al principal, se aplican los permisos propios de ese cargo."
        )
        if (state.role == UserRole.ADMIN_GENERAL) {
            InfoBanner(
                "El administrador general tiene todos los permisos por diseño (${PermissionCode.entries.size} permisos), incluida la autorización de sobregiros y la administración de períodos, usuarios y respaldos.",
                background = GreenLight,
                foreground = Green
            )
        } else {
            SecondaryButton(
                text = "Restaurar permisos por defecto del rol",
                onClick = viewModel::resetPermissions,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.saving
            )
            PermissionCode.entries.groupBy { it.group }.forEach { (group, codes) ->
                Text(group, style = MaterialTheme.typography.titleSmall, color = Navy, fontWeight = FontWeight.SemiBold)
                AppCard {
                    codes.forEach { code ->
                        CheckRow(
                            checked = code in state.permissions,
                            onCheckedChange = { viewModel.togglePermission(code) },
                            title = code.label,
                            subtitle = code.description,
                            enabled = !state.saving
                        )
                    }
                }
            }
        }

        PrimaryButton(
            text = if (state.editing) "Guardar cambios" else "Crear usuario",
            onClick = viewModel::save,
            loading = state.saving,
            enabled = !state.done
        )
        if (state.editing) {
            Text(
                "Los cambios de permisos aplican de inmediato sobre la lógica de la aplicación. Si el usuario está conectado en otro dispositivo, deberá sincronizar o volver a iniciar sesión para recibir los cambios.",
                style = MaterialTheme.typography.bodySmall,
                color = Muted
            )
        }
    }
}
