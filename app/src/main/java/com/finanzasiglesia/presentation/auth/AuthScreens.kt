package com.finanzasiglesia.presentation.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Church
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finanzasiglesia.domain.model.Church
import com.finanzasiglesia.domain.model.ChurchStatus
import com.finanzasiglesia.domain.model.Department
import com.finanzasiglesia.domain.model.DepartmentStatus
import com.finanzasiglesia.domain.model.MemberRole
import com.finanzasiglesia.domain.model.RegisterDepartmentDraft
import com.finanzasiglesia.domain.model.RegisterRequest
import com.finanzasiglesia.domain.model.UserRole
import com.finanzasiglesia.domain.model.UserSession
import com.finanzasiglesia.domain.repository.ChurchRepository
import com.finanzasiglesia.domain.repository.DepartmentRepository
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.security.CredentialPolicy
import com.finanzasiglesia.domain.usecase.LoginUseCase
import com.finanzasiglesia.domain.usecase.LogoutUseCase
import com.finanzasiglesia.domain.usecase.RegisterUserUseCase
import com.finanzasiglesia.domain.usecase.SelectDepartmentUseCase
import com.finanzasiglesia.presentation.backup.LoginRestoreSection
import com.finanzasiglesia.presentation.components.AppCard
import com.finanzasiglesia.presentation.components.AppDropdown
import com.finanzasiglesia.presentation.components.AppPage
import com.finanzasiglesia.presentation.components.AppPasswordField
import com.finanzasiglesia.presentation.components.AppTextField
import com.finanzasiglesia.presentation.components.ChipBadge
import com.finanzasiglesia.presentation.components.DropdownOption
import com.finanzasiglesia.presentation.components.ErrorBanner
import com.finanzasiglesia.presentation.components.InfoBanner
import com.finanzasiglesia.presentation.components.LoadingBox
import com.finanzasiglesia.presentation.components.PrimaryButton
import com.finanzasiglesia.presentation.components.SecondaryButton
import com.finanzasiglesia.presentation.components.SectionTitle
import com.finanzasiglesia.presentation.theme.Gold
import com.finanzasiglesia.presentation.theme.GoldLight
import com.finanzasiglesia.presentation.theme.Ink
import com.finanzasiglesia.presentation.theme.Muted
import com.finanzasiglesia.presentation.theme.Navy
import com.finanzasiglesia.util.Constants
import com.finanzasiglesia.util.userMessage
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
import javax.inject.Inject

// ===================== Splash =====================

@Composable
fun SplashScreen() {
    Box(
        modifier = Modifier.fillMaxSize().background(Navy),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(color = Gold, shape = RoundedCornerShape(24.dp)) {
                Icon(
                    Icons.Filled.Church, contentDescription = null, tint = Navy,
                    modifier = Modifier.padding(20.dp).size(56.dp)
                )
            }
            Text("RAVAD", style = MaterialTheme.typography.headlineMedium, color = Color.White)
            Text(
                "Administración financiera local, transparente y trazable",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.8f),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            CircularProgressIndicator(color = Gold, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
        }
    }
}

// ===================== Welcome =====================

@Composable
fun WelcomeScreen(onRegister: () -> Unit, onLogin: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState())) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Navy)
                .padding(horizontal = 24.dp, vertical = 36.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(color = Gold, shape = RoundedCornerShape(18.dp)) {
                    Icon(
                        Icons.Filled.Church, contentDescription = null, tint = Navy,
                        modifier = Modifier.padding(14.dp).size(38.dp)
                    )
                }
                Text("RAVAD", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Text(
                    "Control financiero por departamentos separados, con trazabilidad completa y funcionamiento sin Internet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.82f)
                )
            }
        }
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FeatureRow("1", "Registro sencillo", "Primero sus datos personales (nombre, contraseña y PIN), luego su iglesia y pastor, y finalmente el departamento o departamentos a los que pertenece.")
            FeatureRow("2", "Cuentas separadas por departamento", "Si es secretario/a o tesorero/a en varios departamentos, al iniciar sesión elige a cuál ingresar para mantener sus fondos y movimientos aislados.")
            FeatureRow("3", "Reportes y respaldos", "Reportes en PDF, Excel y CSV; respaldos cifrados; sincronización local entre teléfonos por Wi-Fi.")
            InfoBanner(
                "La aplicación funciona completamente sin conexión a Internet. Sus datos permanecen guardados localmente en el dispositivo.",
                background = Color(0xFFEAF1F9), foreground = Navy
            )
            Spacer(Modifier.height(4.dp))
            PrimaryButton(text = "Crear cuenta / Registrarme", onClick = onRegister, icon = Icons.Filled.PersonAdd)
            TextButton(onClick = onLogin, modifier = Modifier.fillMaxWidth()) {
                Text("Ya tengo cuenta · Iniciar sesión", color = Navy, fontWeight = FontWeight.SemiBold)
            }
            LoginRestoreSection()
            Text(
                "El Salvador · Montos en dólares (USD) · Control interno, no sustituye la contabilidad formal.",
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun FeatureRow(number: String, title: String, text: String) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(color = Navy, shape = RoundedCornerShape(50)) {
            Text(
                number,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                color = Gold,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
        }
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Ink)
            Text(text, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
}

// ===================== Login =====================

data class LoginUiState(
    val username: String = "",
    val credential: String = "",
    val loading: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val loginUseCase: LoginUseCase
) : ViewModel() {
    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    fun onUsername(value: String) = _state.update { it.copy(username = value, error = null) }
    fun onCredential(value: String) = _state.update { it.copy(credential = value, error = null) }

    fun submit() {
        val s = _state.value
        if (s.loading) return
        if (s.username.isBlank()) { _state.update { it.copy(error = "Ingrese su nombre de usuario.") }; return }
        if (s.credential.isBlank()) { _state.update { it.copy(error = "Ingrese su contraseña o PIN.") }; return }
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val result = loginUseCase(s.username, s.credential)
            result.fold(
                onSuccess = { _state.update { it.copy(loading = false, credential = "") } },
                onFailure = { e -> _state.update { it.copy(loading = false, error = e.userMessage()) } }
            )
        }
    }
}

@Composable
fun LoginScreen(onRegister: () -> Unit, viewModel: LoginViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AppPage(title = "Iniciar sesión", subtitle = "RAVAD", scrollable = true) {
        Surface(color = Navy, shape = RoundedCornerShape(20.dp)) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Lock, contentDescription = null, tint = Gold, modifier = Modifier.size(30.dp))
                Text("Bienvenido de nuevo", style = MaterialTheme.typography.titleLarge, color = Color.White)
                Text(
                    "Ingrese con su usuario y contraseña (o PIN de 6 dígitos). Si pertenece a varios departamentos, podrá elegir a cuál ingresar a continuación.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.8f)
                )
            }
        }
        state.error?.let { ErrorBanner(it) }
        AppTextField(value = state.username, onValueChange = viewModel::onUsername, label = "Usuario", enabled = !state.loading)
        AppPasswordField(
            value = state.credential,
            onValueChange = viewModel::onCredential,
            label = "Contraseña o PIN",
            error = null
        )
        PrimaryButton(text = "Ingresar", onClick = viewModel::submit, loading = state.loading, icon = Icons.Filled.Lock)
        InfoBanner("Tras 5 intentos fallidos la cuenta se bloquea temporalmente por 5 minutos. Si su cuenta fue bloqueada, espere o solicite al administrador que restablezca su acceso.")
        TextButton(onClick = onRegister, modifier = Modifier.fillMaxWidth()) {
            Text("¿No tiene cuenta? Registrarse aquí", color = Navy, fontWeight = FontWeight.SemiBold)
        }
        LoginRestoreSection()
    }
}

// ===================== Registro único de usuario =====================

private const val NEW_CHURCH_SENTINEL = "__NEW_CHURCH__"

private data class RegisterFormState(
    val fullName: String = "",
    val username: String = "",
    val password: String = "",
    val passwordConfirm: String = "",
    val pin: String = "",
    val selectedChurchOption: String? = null, // null = auto (primera existente o nueva), NEW_CHURCH_SENTINEL = nueva
    val churchName: String = "",
    val pastorName: String = "",
    val role: UserRole = UserRole.TESORERO,
    val position: String = "",
    val departments: List<RegisterDepartmentDraft> = listOf(
        RegisterDepartmentDraft(name = "", role = MemberRole.TESORERO)
    ),
    val loading: Boolean = false,
    val error: String? = null
)

data class RegisterUiState(
    val existingChurches: List<Church> = emptyList(),
    val existingDepartments: List<Department> = emptyList(),
    val selectedChurchOption: String = NEW_CHURCH_SENTINEL,
    val creatingNewChurch: Boolean = true,
    val churchName: String = "",
    val pastorName: String = "",
    val selectedChurchPastor: String = "",
    val fullName: String = "",
    val username: String = "",
    val password: String = "",
    val passwordConfirm: String = "",
    val pin: String = "",
    val role: UserRole = UserRole.TESORERO,
    val position: String = "",
    val departments: List<RegisterDepartmentDraft> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RegisterViewModel @Inject constructor(
    churchRepository: ChurchRepository,
    departmentRepository: DepartmentRepository,
    private val registerUserUseCase: RegisterUserUseCase
) : ViewModel() {

    private val form = MutableStateFlow(RegisterFormState())
    private val churchesFlow = churchRepository.observeChurches()

    private val selectedChurchIdFlow = combine(churchesFlow, form) { churches, f ->
        val activeChurches = churches.filter { it.status == ChurchStatus.ACTIVA }
        when {
            activeChurches.isEmpty() -> null
            f.selectedChurchOption == NEW_CHURCH_SENTINEL -> null
            f.selectedChurchOption != null && activeChurches.any { it.id == f.selectedChurchOption } -> f.selectedChurchOption
            else -> activeChurches.first().id
        }
    }

    private val departmentsFlow = selectedChurchIdFlow.flatMapLatest { churchId ->
        if (churchId == null) flowOf(emptyList())
        else departmentRepository.observeDepartments(churchId)
    }

    val state: StateFlow<RegisterUiState> = combine(
        churchesFlow,
        departmentsFlow,
        form
    ) { churches, existingDepts, f ->
        val activeChurches = churches.filter { it.status == ChurchStatus.ACTIVA }
        val resolvedOption = when {
            activeChurches.isEmpty() -> NEW_CHURCH_SENTINEL
            f.selectedChurchOption == NEW_CHURCH_SENTINEL -> NEW_CHURCH_SENTINEL
            f.selectedChurchOption != null && activeChurches.any { it.id == f.selectedChurchOption } -> f.selectedChurchOption
            else -> activeChurches.first().id
        }
        val selectedChurch = activeChurches.firstOrNull { it.id == resolvedOption }
        RegisterUiState(
            existingChurches = activeChurches,
            existingDepartments = existingDepts.filter { it.status == DepartmentStatus.ACTIVO }.sortedBy { it.name },
            selectedChurchOption = resolvedOption,
            creatingNewChurch = selectedChurch == null,
            churchName = f.churchName,
            pastorName = f.pastorName,
            selectedChurchPastor = selectedChurch?.pastorName.orEmpty(),
            fullName = f.fullName,
            username = f.username,
            password = f.password,
            passwordConfirm = f.passwordConfirm,
            pin = f.pin,
            role = f.role,
            position = f.position,
            departments = f.departments,
            loading = f.loading,
            error = f.error
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RegisterUiState())

    private fun edit(block: (RegisterFormState) -> RegisterFormState) =
        form.update { block(it).copy(error = null) }

    fun onFullName(v: String) = edit { it.copy(fullName = v) }
    fun onUsername(v: String) = edit { it.copy(username = v) }
    fun onPassword(v: String) = edit { it.copy(password = v) }
    fun onPasswordConfirm(v: String) = edit { it.copy(passwordConfirm = v) }
    fun onPin(v: String) = edit { it.copy(pin = v.filter(Char::isDigit).take(6)) }
    fun onChurchOption(option: String) = edit {
        it.copy(
            selectedChurchOption = option,
            departments = it.departments.map { d -> d.copy(departmentId = null) }
        )
    }
    fun onChurchName(v: String) = edit { it.copy(churchName = v) }
    fun onPastorName(v: String) = edit { it.copy(pastorName = v) }
    fun onPosition(v: String) = edit { it.copy(position = v) }

    fun onRole(role: UserRole) = edit { s ->
        val defaultMemberRole = when (role) {
            UserRole.SECRETARIO -> MemberRole.SECRETARIO
            UserRole.TESORERO, UserRole.ADMIN_GENERAL -> MemberRole.TESORERO
        }
        val updatedDepts = if (s.departments.size == 1 && s.departments.first().name.isBlank()) {
            listOf(s.departments.first().copy(role = defaultMemberRole))
        } else {
            s.departments
        }
        s.copy(role = role, departments = updatedDepts)
    }

    fun addDepartment() = edit { s ->
        val defaultRole = if (s.role == UserRole.SECRETARIO) MemberRole.SECRETARIO else MemberRole.TESORERO
        s.copy(departments = s.departments + RegisterDepartmentDraft(name = "", role = defaultRole))
    }

    fun updateDepartmentName(index: Int, name: String) = edit { s ->
        s.copy(departments = s.departments.mapIndexed { i, d ->
            if (i == index) d.copy(departmentId = null, name = name) else d
        })
    }

    fun pickExistingDepartment(index: Int, department: Department) = edit { s ->
        s.copy(departments = s.departments.mapIndexed { i, d ->
            if (i == index) d.copy(departmentId = department.id, name = department.name) else d
        })
    }

    fun updateDepartmentRole(index: Int, role: MemberRole) = edit { s ->
        s.copy(departments = s.departments.mapIndexed { i, d ->
            if (i == index) d.copy(role = role) else d
        })
    }

    fun removeDepartment(index: Int) = edit { s ->
        if (s.departments.size <= 1) s
        else s.copy(departments = s.departments.filterIndexed { i, _ -> i != index })
    }

    fun submit() {
        val ui = state.value
        val s = form.value
        if (s.loading) return

        val err = when {
            s.fullName.trim().length < 3 -> "El nombre completo debe tener al menos 3 caracteres."
            CredentialPolicy.validateUsername(s.username) != null -> CredentialPolicy.validateUsername(s.username)
            CredentialPolicy.validatePassword(s.password, "La contraseña") != null -> CredentialPolicy.validatePassword(s.password, "La contraseña")
            s.password != s.passwordConfirm -> "Las contraseñas no coinciden."
            s.pin.isNotBlank() && CredentialPolicy.validatePin(s.pin) != null -> CredentialPolicy.validatePin(s.pin)
            ui.creatingNewChurch && s.churchName.trim().length < 3 -> "Indique a qué iglesia pertenece (mínimo 3 caracteres)."
            ui.creatingNewChurch && s.pastorName.trim().length < 3 -> "Indique el nombre del pastor de la iglesia (mínimo 3 caracteres)."
            s.departments.isEmpty() -> "Agregue al menos un departamento al que pertenece."
            s.departments.any { it.departmentId.isNullOrBlank() && it.name.trim().length < 3 } ->
                "Cada departamento debe tener un nombre de al menos 3 caracteres."
            s.departments.map { it.departmentId ?: it.name.trim().lowercase() }.toSet().size != s.departments.size ->
                "No repita el mismo departamento más de una vez."
            else -> null
        }
        if (err != null) {
            form.update { it.copy(error = err) }
            return
        }

        val churchId = if (ui.creatingNewChurch) null else ui.selectedChurchOption
        val request = RegisterRequest(
            fullName = s.fullName,
            username = s.username,
            password = s.password,
            pin = s.pin.takeIf { it.isNotBlank() },
            churchId = churchId,
            churchName = s.churchName,
            pastorName = s.pastorName,
            role = s.role,
            position = s.position,
            departments = s.departments
        )

        viewModelScope.launch {
            form.update { it.copy(loading = true, error = null) }
            registerUserUseCase(request).fold(
                onSuccess = { form.update { it.copy(loading = false) } },
                onFailure = { e -> form.update { it.copy(loading = false, error = e.userMessage()) } }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RegisterScreen(onBack: () -> Unit, viewModel: RegisterViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    AppPage(
        title = "Registro de usuario",
        subtitle = "Una sola cuenta con sus departamentos",
        onBack = onBack
    ) {
        state.error?.let { ErrorBanner(it) }

        SectionTitle("Datos personales")
        AppTextField(state.fullName, viewModel::onFullName, "Nombre completo", enabled = !state.loading, imeAction = ImeAction.Next)
        AppTextField(
            state.username,
            viewModel::onUsername,
            "Nombre de usuario (minúsculas, sin espacios)",
            enabled = !state.loading,
            imeAction = ImeAction.Next
        )
        AppPasswordField(
            state.password,
            viewModel::onPassword,
            "Contraseña (mínimo 8, letras y números)",
            imeAction = ImeAction.Next
        )
        AppPasswordField(
            state.passwordConfirm,
            viewModel::onPasswordConfirm,
            "Confirmar contraseña",
            imeAction = ImeAction.Next
        )
        AppTextField(
            state.pin,
            viewModel::onPin,
            "PIN de 6 dígitos (opcional)",
            keyboardType = KeyboardType.NumberPassword,
            enabled = !state.loading,
            supportingText = "Opcional para ingresar más rápido en este teléfono.",
            imeAction = ImeAction.Next
        )

        SectionTitle("Iglesia y pastor")
        if (state.existingChurches.isNotEmpty()) {
            val options = state.existingChurches.map {
                DropdownOption(it.id, "${it.name} · Pastor: ${it.pastorName.ifBlank { "No indicado" }}")
            } + DropdownOption(NEW_CHURCH_SENTINEL, "Registrar otra iglesia")
            AppDropdown(
                label = "Iglesia a la que pertenece",
                selected = state.selectedChurchOption,
                options = options,
                onSelect = viewModel::onChurchOption,
                enabled = !state.loading
            )
            if (!state.creatingNewChurch && state.selectedChurchPastor.isNotBlank()) {
                InfoBanner("Pastor registrado: ${state.selectedChurchPastor}")
            }
        }
        if (state.creatingNewChurch) {
            AppTextField(state.churchName, viewModel::onChurchName, "Nombre de la iglesia", enabled = !state.loading, imeAction = ImeAction.Next)
            AppTextField(state.pastorName, viewModel::onPastorName, "Nombre del pastor", enabled = !state.loading, imeAction = ImeAction.Next)
        }

        SectionTitle("Cargo")
        AppDropdown(
            label = "Cargo principal",
            selected = state.role,
            options = UserRole.entries.map { DropdownOption(it, it.label) },
            onSelect = viewModel::onRole,
            enabled = !state.loading
        )
        Text(state.role.description, style = MaterialTheme.typography.bodySmall, color = Muted)
        AppTextField(
            state.position,
            viewModel::onPosition,
            "Detalle del cargo (opcional, ej.: Tesorero de jóvenes)",
            enabled = !state.loading,
            imeAction = ImeAction.Done
        )

        SectionTitle("Departamento(s) al que pertenece")
        InfoBanner(
            "Una persona puede pertenecer a uno o varios departamentos y ser secretario/a o tesorero/a en cada uno. Cada departamento maneja sus fondos y movimientos completamente por separado."
        )

        state.departments.forEachIndexed { index, dept ->
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Departamento #${index + 1}",
                        style = MaterialTheme.typography.titleSmall,
                        color = Navy,
                        modifier = Modifier.weight(1f)
                    )
                    if (state.departments.size > 1) {
                        IconButton(onClick = { viewModel.removeDepartment(index) }, enabled = !state.loading) {
                            Icon(Icons.Filled.Delete, contentDescription = "Quitar departamento", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                AppTextField(
                    value = dept.name,
                    onValueChange = { viewModel.updateDepartmentName(index, it) },
                    label = "Nombre del departamento",
                    enabled = !state.loading,
                    imeAction = ImeAction.Done
                )
                if (state.existingDepartments.isNotEmpty()) {
                    Text("Departamentos existentes de esta iglesia:", style = MaterialTheme.typography.labelSmall, color = Muted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        state.existingDepartments.forEach { existing ->
                            AssistChip(
                                onClick = { viewModel.pickExistingDepartment(index, existing) },
                                label = { Text(existing.name, style = MaterialTheme.typography.bodySmall) }
                            )
                        }
                    }
                }
                val suggestions = Constants.SUGGESTED_DEPARTMENTS.filter { sug ->
                    state.existingDepartments.none { it.name.equals(sug, ignoreCase = true) }
                }
                if (suggestions.isNotEmpty()) {
                    Text("Sugerencias rápidas:", style = MaterialTheme.typography.labelSmall, color = Muted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        suggestions.forEach { suggestion ->
                            AssistChip(
                                onClick = { viewModel.updateDepartmentName(index, suggestion) },
                                label = { Text(suggestion, style = MaterialTheme.typography.bodySmall) }
                            )
                        }
                    }
                }
                AppDropdown(
                    label = "Cargo en este departamento",
                    selected = dept.role,
                    options = listOf(
                        DropdownOption(MemberRole.TESORERO, MemberRole.TESORERO.label),
                        DropdownOption(MemberRole.SECRETARIO, MemberRole.SECRETARIO.label)
                    ),
                    onSelect = { viewModel.updateDepartmentRole(index, it) },
                    enabled = !state.loading
                )
            }
        }

        SecondaryButton(
            text = "Agregar otro departamento",
            onClick = viewModel::addDepartment,
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.loading,
            icon = Icons.Filled.Add
        )

        Spacer(Modifier.height(4.dp))
        PrimaryButton(
            text = "Crear cuenta y comenzar",
            onClick = viewModel::submit,
            loading = state.loading,
            icon = Icons.Filled.PersonAdd
        )
        Text(
            "Si agrega varios departamentos, al finalizar podrá indicar a cuál departamento desea ingresar primero.",
            style = MaterialTheme.typography.bodySmall,
            color = Muted
        )
    }
}

// ===================== Selector de departamento =====================

data class SelectDepartmentUiState(
    val loading: Boolean = true,
    val session: UserSession? = null,
    val selectingId: String? = null,
    val error: String? = null
)

@HiltViewModel
class SelectDepartmentViewModel @Inject constructor(
    sessionRepository: SessionRepository,
    private val selectDepartmentUseCase: SelectDepartmentUseCase,
    private val logoutUseCase: LogoutUseCase
) : ViewModel() {

    private val selectingId = MutableStateFlow<String?>(null)
    private val error = MutableStateFlow<String?>(null)

    val state: StateFlow<SelectDepartmentUiState> = combine(
        sessionRepository.session,
        selectingId,
        error
    ) { session, selId, err ->
        SelectDepartmentUiState(
            loading = session == null,
            session = session,
            selectingId = selId,
            error = err
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SelectDepartmentUiState())

    fun select(departmentId: String) {
        if (selectingId.value != null) return
        viewModelScope.launch {
            selectingId.value = departmentId
            error.value = null
            selectDepartmentUseCase(departmentId).fold(
                onSuccess = { selectingId.value = null },
                onFailure = { e ->
                    selectingId.value = null
                    error.value = e.userMessage()
                }
            )
        }
    }

    fun logout() {
        viewModelScope.launch { logoutUseCase() }
    }
}

@Composable
fun SelectDepartmentScreen(
    viewModel: SelectDepartmentViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val session = state.session

    AppPage(
        title = "Seleccionar departamento",
        subtitle = session?.churchName,
        scrollable = true
    ) {
        if (state.loading || session == null) {
            LoadingBox()
            return@AppPage
        }

        Surface(color = Navy, shape = RoundedCornerShape(18.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "Hola, ${session.fullName}",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
                Text(
                    "¿A qué departamento desea ingresar?",
                    style = MaterialTheme.typography.titleMedium,
                    color = Gold
                )
                Text(
                    "Cada departamento maneja sus cuentas, fondos y movimientos de forma separada. Seleccione uno para trabajar en él.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.82f)
                )
            }
        }

        state.error?.let { ErrorBanner(it) }

        if (session.accessibleDepartments.isEmpty()) {
            InfoBanner(
                "Su cuenta aún no tiene departamentos activos asignados. Solicite al administrador que lo asigne a un departamento o cierre sesión."
            )
        } else {
            SectionTitle("Sus departamentos (${session.accessibleDepartments.size})")
            session.accessibleDepartments.forEach { dept ->
                val isSelecting = state.selectingId == dept.departmentId
                AppCard(onClick = { if (state.selectingId == null) viewModel.select(dept.departmentId) }) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(color = Color(0xFFEAF1F9), shape = RoundedCornerShape(12.dp)) {
                            Icon(
                                Icons.Filled.AccountBalanceWallet,
                                contentDescription = null,
                                tint = Navy,
                                modifier = Modifier.padding(10.dp).size(24.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                dept.departmentName,
                                style = MaterialTheme.typography.titleMedium,
                                color = Navy,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (dept.description.isNotBlank()) {
                                Text(dept.description, style = MaterialTheme.typography.bodySmall, color = Muted)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                ChipBadge(
                                    text = dept.role?.label ?: "Administrador general",
                                    background = GoldLight,
                                    foreground = Navy
                                )
                            }
                        }
                        if (isSelecting) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Navy)
                        } else {
                            Text("›", style = MaterialTheme.typography.headlineSmall, color = Muted)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        SecondaryButton(
            text = "Cerrar sesión",
            onClick = viewModel::logout,
            modifier = Modifier.fillMaxWidth(),
            danger = true,
            icon = Icons.Filled.Lock
        )
    }
}
