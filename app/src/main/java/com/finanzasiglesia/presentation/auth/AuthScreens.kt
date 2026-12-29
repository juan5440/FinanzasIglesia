package com.finanzasiglesia.presentation.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Church
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.finanzasiglesia.domain.model.FundDraft
import com.finanzasiglesia.domain.model.SetupRequest
import com.finanzasiglesia.domain.usecase.LoginUseCase
import com.finanzasiglesia.domain.usecase.SetupChurchUseCase
import com.finanzasiglesia.util.userMessage
import com.finanzasiglesia.presentation.backup.LoginRestoreSection
import com.finanzasiglesia.presentation.components.AppDropdown
import com.finanzasiglesia.presentation.components.AppPage
import com.finanzasiglesia.presentation.components.AppPasswordField
import com.finanzasiglesia.presentation.components.AppTextField
import com.finanzasiglesia.presentation.components.DateField
import com.finanzasiglesia.presentation.components.DropdownOption
import com.finanzasiglesia.presentation.components.ErrorBanner
import com.finanzasiglesia.presentation.components.InfoBanner
import com.finanzasiglesia.presentation.components.PrimaryButton
import com.finanzasiglesia.presentation.components.SecondaryButton
import com.finanzasiglesia.presentation.components.SectionTitle
import com.finanzasiglesia.presentation.theme.Gold
import com.finanzasiglesia.presentation.theme.Ink
import com.finanzasiglesia.presentation.theme.Muted
import com.finanzasiglesia.presentation.theme.Navy
import com.finanzasiglesia.util.Constants
import com.finanzasiglesia.util.DateUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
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
            Text("FINANZAS IGLESIA", style = MaterialTheme.typography.headlineMedium, color = Color.White)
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
fun WelcomeScreen(onSetup: () -> Unit, onLogin: () -> Unit) {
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
                Text("FINANZAS IGLESIA", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Text(
                    "Control financiero por departamentos, con trazabilidad completa y funcionamiento sin Internet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.82f)
                )
            }
        }
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FeatureRow("1", "Configuración guiada", "Cree su iglesia, administrador, primer departamento, secretario, tesorero, fondos iniciales y período financiero en pocos pasos.")
            FeatureRow("2", "Movimientos trazables", "Ingresos, egresos y transferencias. Las correcciones y anulaciones conservan el original, el motivo, el usuario y la fecha.")
            FeatureRow("3", "Reportes y respaldos", "Reportes en PDF, Excel y CSV; respaldos cifrados; sincronización local entre teléfonos por Wi-Fi.")
            InfoBanner(
                "La aplicación funciona completamente sin conexión a Internet. La sincronización es local, opcional y requiere que ambos teléfonos estén en la misma red Wi-Fi o zona Wi-Fi del anfitrión.",
                background = Color(0xFFEAF1F9), foreground = Navy
            )
            Spacer(Modifier.height(4.dp))
            PrimaryButton(text = "Configurar mi iglesia", onClick = onSetup, icon = Icons.Filled.Church)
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
    AppPage(title = "Iniciar sesión", subtitle = "FINANZAS IGLESIA", scrollable = true) {
        Surface(color = Navy, shape = RoundedCornerShape(20.dp)) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Lock, contentDescription = null, tint = Gold, modifier = Modifier.size(30.dp))
                Text("Bienvenido de nuevo", style = MaterialTheme.typography.titleLarge, color = Color.White)
                Text(
                    "Ingrese con su usuario y contraseña, o con su PIN de 6 dígitos si lo configuró.",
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
            Text("¿Primera vez? Configurar una iglesia", color = Navy, fontWeight = FontWeight.SemiBold)
        }
        LoginRestoreSection()
    }
}

// ===================== Setup (asistente de 7 pasos) =====================

data class SetupUiState(
    val step: Int = 0,
    val churchName: String = "",
    val address: String = "",
    val municipality: String = "",
    val department: String = "",
    val contactPhone: String = "",
    val contactEmail: String = "",
    val pastorName: String = "",
    val adminFullName: String = "",
    val adminUsername: String = "",
    val adminPassword: String = "",
    val adminPasswordConfirm: String = "",
    val adminPin: String = "",
    val departmentName: String = "",
    val departmentDescription: String = "",
    val secretaryFullName: String = "",
    val secretaryUsername: String = "",
    val secretaryPassword: String = "",
    val secretaryPasswordConfirm: String = "",
    val secretaryPin: String = "",
    val treasurerFullName: String = "",
    val treasurerUsername: String = "",
    val treasurerPassword: String = "",
    val treasurerPasswordConfirm: String = "",
    val treasurerPin: String = "",
    val funds: List<FundDraft> = emptyList(),
    val periodName: String = "Período ${DateUtils.today().year}",
    val periodStart: LocalDate = LocalDate.of(DateUtils.today().year, 1, 1),
    val periodEnd: LocalDate = LocalDate.of(DateUtils.today().year, 12, 31),
    val loading: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class SetupViewModel @Inject constructor(
    private val setupChurchUseCase: SetupChurchUseCase
) : ViewModel() {
    private val _state = MutableStateFlow(SetupUiState())
    val state: StateFlow<SetupUiState> = _state.asStateFlow()

    private fun edit(block: (SetupUiState) -> SetupUiState) = _state.update { block(it).copy(error = null) }

    fun onChurchName(v: String) = edit { it.copy(churchName = v) }
    fun onAddress(v: String) = edit { it.copy(address = v) }
    fun onMunicipality(v: String) = edit { it.copy(municipality = v) }
    fun onDepartment(v: String) = edit { it.copy(department = v) }
    fun onContactPhone(v: String) = edit { it.copy(contactPhone = v.filter { c -> c.isDigit() || c == '+' || c == ' ' || c == '-' }) }
    fun onContactEmail(v: String) = edit { it.copy(contactEmail = v) }
    fun onPastorName(v: String) = edit { it.copy(pastorName = v) }

    fun onAdminFullName(v: String) = edit { it.copy(adminFullName = v) }
    fun onAdminUsername(v: String) = edit { it.copy(adminUsername = v) }
    fun onAdminPassword(v: String) = edit { it.copy(adminPassword = v) }
    fun onAdminPasswordConfirm(v: String) = edit { it.copy(adminPasswordConfirm = v) }
    fun onAdminPin(v: String) = edit { it.copy(adminPin = v.filter(Char::isDigit).take(6)) }

    fun onDepartmentName(v: String) = edit { it.copy(departmentName = v) }
    fun onDepartmentDescription(v: String) = edit { it.copy(departmentDescription = v) }

    fun onSecretaryFullName(v: String) = edit { it.copy(secretaryFullName = v) }
    fun onSecretaryUsername(v: String) = edit { it.copy(secretaryUsername = v) }
    fun onSecretaryPassword(v: String) = edit { it.copy(secretaryPassword = v) }
    fun onSecretaryPasswordConfirm(v: String) = edit { it.copy(secretaryPasswordConfirm = v) }
    fun onSecretaryPin(v: String) = edit { it.copy(secretaryPin = v.filter(Char::isDigit).take(6)) }

    fun onTreasurerFullName(v: String) = edit { it.copy(treasurerFullName = v) }
    fun onTreasurerUsername(v: String) = edit { it.copy(treasurerUsername = v) }
    fun onTreasurerPassword(v: String) = edit { it.copy(treasurerPassword = v) }
    fun onTreasurerPasswordConfirm(v: String) = edit { it.copy(treasurerPasswordConfirm = v) }
    fun onTreasurerPin(v: String) = edit { it.copy(treasurerPin = v.filter(Char::isDigit).take(6)) }

    fun addFund(name: String = "") = edit { s -> s.copy(funds = s.funds + FundDraft(name, "", "0.00")) }
    fun updateFund(index: Int, fund: FundDraft) = edit { s ->
        s.copy(funds = s.funds.mapIndexed { i, f -> if (i == index) fund else f })
    }
    fun removeFund(index: Int) = edit { s -> s.copy(funds = s.funds.filterIndexed { i, _ -> i != index }) }

    fun onPeriodName(v: String) = edit { it.copy(periodName = v) }
    fun onPeriodStart(v: LocalDate) = edit { it.copy(periodStart = v) }
    fun onPeriodEnd(v: LocalDate) = edit { it.copy(periodEnd = v) }

    fun back() {
        val s = _state.value
        if (s.loading) return
        if (s.step > 0) edit { it.copy(step = it.step - 1) }
    }

    fun next() {
        val s = _state.value
        if (s.loading) return
        val error = validateStep(s)
        if (error != null) {
            _state.update { it.copy(error = error) }
            return
        }
        when (s.step) {
            6 -> submit()
            else -> _state.update { it.copy(step = it.step + 1, error = null) }
        }
    }

    private fun validateStep(s: SetupUiState): String? = when (s.step) {
        0 -> when {
            s.churchName.trim().length < 3 -> "El nombre de la iglesia debe tener al menos 3 caracteres."
            s.address.trim().isBlank() -> "La dirección es obligatoria."
            s.municipality.trim().isBlank() -> "El municipio es obligatorio."
            s.department.isBlank() -> "Seleccione el departamento de El Salvador."
            s.pastorName.trim().length < 3 -> "Indique el nombre del pastor o representante."
            else -> null
        }
        1 -> validatePerson("administrador", s.adminFullName, s.adminUsername, s.adminPassword, s.adminPasswordConfirm, s.adminPin, optionalPin = true)
        2 -> when {
            s.departmentName.trim().length < 3 -> "El nombre del primer departamento debe tener al menos 3 caracteres."
            else -> null
        }
        3 -> validatePerson("secretario/a", s.secretaryFullName, s.secretaryUsername, s.secretaryPassword, s.secretaryPasswordConfirm, s.secretaryPin, optionalPin = true)
        4 -> validatePerson("tesorero/a", s.treasurerFullName, s.treasurerUsername, s.treasurerPassword, s.treasurerPasswordConfirm, s.treasurerPin, optionalPin = true)
        5 -> when {
            s.funds.isEmpty() -> "Agregue al menos un fondo inicial."
            s.funds.any { it.name.trim().length < 3 } -> "Cada fondo debe tener un nombre de al menos 3 caracteres."
            s.funds.map { it.name.trim().lowercase() }.toSet().size != s.funds.size -> "No repita nombres de fondos."
            s.funds.any { com.finanzasiglesia.util.Money.parseToCents(it.initialBalanceInput) == null } -> "Revise los saldos iniciales: use montos como 0.00 o 150.00."
            else -> null
        }
        6 -> when {
            s.periodName.trim().length < 3 -> "El nombre del período debe tener al menos 3 caracteres."
            s.periodStart > s.periodEnd -> "La fecha de inicio del período no puede ser posterior a la de fin."
            else -> null
        }
        else -> null
    }

    private fun validatePerson(
        role: String, fullName: String, username: String, password: String, confirm: String, pin: String, optionalPin: Boolean
    ): String? {
        if (fullName.trim().length < 3) return "El nombre completo del $role debe tener al menos 3 caracteres."
        com.finanzasiglesia.domain.security.CredentialPolicy.validateUsername(username)?.let { return "Usuario del $role: $it" }
        com.finanzasiglesia.domain.security.CredentialPolicy.validatePassword(password, "La contraseña del $role")?.let { return it }
        if (password != confirm) return "Las contraseñas del $role no coinciden."
        if (!optionalPin || pin.isNotBlank()) {
            com.finanzasiglesia.domain.security.CredentialPolicy.validatePin(pin)?.let { return "PIN del $role: $it" }
        }
        return null
    }

    private fun submit() {
        val s = _state.value
        val request = SetupRequest(
            churchName = s.churchName,
            address = s.address,
            municipality = s.municipality,
            department = s.department,
            contactPhone = s.contactPhone,
            contactEmail = s.contactEmail,
            pastorName = s.pastorName,
            adminFullName = s.adminFullName,
            adminUsername = s.adminUsername,
            adminPassword = s.adminPassword,
            adminPin = s.adminPin,
            departmentName = s.departmentName,
            departmentDescription = s.departmentDescription,
            secretaryFullName = s.secretaryFullName,
            secretaryUsername = s.secretaryUsername,
            secretaryPassword = s.secretaryPassword,
            secretaryPin = s.secretaryPin,
            treasurerFullName = s.treasurerFullName,
            treasurerUsername = s.treasurerUsername,
            treasurerPassword = s.treasurerPassword,
            treasurerPin = s.treasurerPin,
            funds = s.funds,
            periodName = s.periodName,
            periodStart = DateUtils.startOfDayUtc(s.periodStart),
            periodEnd = DateUtils.endOfDayUtc(s.periodEnd)
        )
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            setupChurchUseCase(request).fold(
                onSuccess = { _state.update { it.copy(loading = false) } },
                onFailure = { e -> _state.update { it.copy(loading = false, error = e.userMessage()) } }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupScreen(onBack: () -> Unit, viewModel: SetupViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val steps = listOf(
        "Iglesia", "Administrador", "Primer departamento", "Secretario/a", "Tesorero/a", "Fondos iniciales", "Período financiero"
    )
    AppPage(
        title = "Configuración inicial",
        subtitle = "Paso ${state.step + 1} de ${steps.size} · ${steps[state.step]}",
        onBack = { if (state.step > 0) viewModel.back() else onBack() }
    ) {
        LinearProgressIndicator(
            progress = { (state.step + 1) / steps.size.toFloat() },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = Gold,
            trackColor = Color(0xFFE4E7EC)
        )
        state.error?.let { ErrorBanner(it) }

        when (state.step) {
            0 -> StepChurch(state, viewModel)
            1 -> StepPerson(
                title = "Administrador general",
                help = "Tendrá control total de la iglesia: departamentos, usuarios, permisos, reportes, respaldos y sincronización.",
                fullName = state.adminFullName, onFullName = viewModel::onAdminFullName,
                username = state.adminUsername, onUsername = viewModel::onAdminUsername,
                password = state.adminPassword, onPassword = viewModel::onAdminPassword,
                confirm = state.adminPasswordConfirm, onConfirm = viewModel::onAdminPasswordConfirm,
                pin = state.adminPin, onPin = viewModel::onAdminPin
            )
            2 -> {
                SectionTitle("Datos del departamento")
                InfoBanner("El primer departamento es obligatorio. El administrador general tendrá acceso a todos los departamentos; el secretario y el tesorero que cree a continuación quedarán asignados a este departamento y luego podrá agregar más departamentos y miembros.")
                AppTextField(state.departmentName, viewModel::onDepartmentName, "Nombre del departamento")
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Sugerencias (toque para usar)", style = MaterialTheme.typography.bodySmall, color = Muted)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Constants.SUGGESTED_DEPARTMENTS.forEach { suggestion ->
                            AssistChip(onClick = { viewModel.onDepartmentName(suggestion) }, label = { Text(suggestion, style = MaterialTheme.typography.bodySmall) })
                        }
                    }
                }
                AppTextField(state.departmentDescription, viewModel::onDepartmentDescription, "Descripción (opcional)", singleLine = false, minLines = 2, imeAction = ImeAction.Done)
            }
            3 -> StepPerson(
                title = "Secretario/a",
                help = "Se creará con permisos por defecto para secretaría: ver y registrar ingresos, revisar operaciones, generar reportes y sincronizar. El administrador podrá ajustar sus permisos después.",
                fullName = state.secretaryFullName, onFullName = viewModel::onSecretaryFullName,
                username = state.secretaryUsername, onUsername = viewModel::onSecretaryUsername,
                password = state.secretaryPassword, onPassword = viewModel::onSecretaryPassword,
                confirm = state.secretaryPasswordConfirm, onConfirm = viewModel::onSecretaryPasswordConfirm,
                pin = state.secretaryPin, onPin = viewModel::onSecretaryPin
            )
            4 -> StepPerson(
                title = "Tesorero/a",
                help = "Se creará con permisos por defecto para tesorería: registrar ingresos y egresos, administrar fondos, generar reportes y sincronizar.",
                fullName = state.treasurerFullName, onFullName = viewModel::onTreasurerFullName,
                username = state.treasurerUsername, onUsername = viewModel::onTreasurerUsername,
                password = state.treasurerPassword, onPassword = viewModel::onTreasurerPassword,
                confirm = state.treasurerPasswordConfirm, onConfirm = viewModel::onTreasurerPasswordConfirm,
                pin = state.treasurerPin, onPin = viewModel::onTreasurerPin
            )
            5 -> StepFunds(state, viewModel)
            6 -> StepPeriod(state, viewModel)
        }

        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (state.step > 0) {
                OutlinedButton(
                    onClick = viewModel::back,
                    modifier = Modifier.weight(1f).height(52.dp),
                    enabled = !state.loading,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Navy)
                ) { Text("Atrás") }
            }
            PrimaryButton(
                text = if (state.step == 6) "Configurar y comenzar" else "Continuar",
                onClick = viewModel::next,
                modifier = Modifier.weight(1.4f),
                loading = state.loading
            )
        }
        if (state.step == 0) {
            Text(
                "Todos los datos se guardan únicamente en este dispositivo. Al finalizar se iniciará sesión como administrador general.",
                style = MaterialTheme.typography.bodySmall, color = Muted
            )
        }
    }
}

@Composable
private fun StepChurch(state: SetupUiState, vm: SetupViewModel) {
    SectionTitle("Datos de la iglesia")
    AppTextField(state.churchName, vm::onChurchName, "Nombre de la iglesia")
    AppTextField(state.address, vm::onAddress, "Dirección")
    AppTextField(state.municipality, vm::onMunicipality, "Municipio")
    AppDropdown(
        label = "Departamento de El Salvador",
        selected = state.department.takeIf { it.isNotBlank() },
        options = Constants.EL_SALVADOR_DEPARTMENTS.map { DropdownOption(it, it) },
        onSelect = vm::onDepartment,
        placeholder = "Seleccione el departamento"
    )
    AppTextField(state.pastorName, vm::onPastorName, "Pastor o representante legal")
    AppTextField(state.contactPhone, vm::onContactPhone, "Teléfono de contacto (opcional)", keyboardType = KeyboardType.Phone)
    AppTextField(state.contactEmail, vm::onContactEmail, "Correo electrónico (opcional)", keyboardType = KeyboardType.Email, imeAction = ImeAction.Done)
}

@Composable
private fun StepPerson(
    title: String,
    help: String,
    fullName: String, onFullName: (String) -> Unit,
    username: String, onUsername: (String) -> Unit,
    password: String, onPassword: (String) -> Unit,
    confirm: String, onConfirm: (String) -> Unit,
    pin: String, onPin: (String) -> Unit
) {
    SectionTitle(title)
    InfoBanner(help)
    AppTextField(fullName, onFullName, "Nombre completo")
    AppTextField(username, onUsername, "Nombre de usuario (minúsculas, sin espacios)")
    AppPasswordField(password, onPassword, "Contraseña (mínimo 8, con letras y números)")
    AppPasswordField(confirm, onConfirm, "Confirmar contraseña")
    AppTextField(
        pin, onPin, "PIN de 6 dígitos (opcional)", keyboardType = KeyboardType.NumberPassword,
        supportingText = "Si lo deja vacío, esta persona iniciará sesión solo con su contraseña.", imeAction = ImeAction.Done
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepFunds(state: SetupUiState, vm: SetupViewModel) {
    SectionTitle("Fondos iniciales")
    InfoBanner("Registre los fondos con su saldo inicial real a la fecha de inicio del período. Puede agregar varios fondos por departamento (por ejemplo: general, ofrendas, actividades).")
    state.funds.forEachIndexed { index, fund ->
        Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE4E7EC))) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Fondo #${index + 1}", style = MaterialTheme.typography.titleSmall, color = Navy, modifier = Modifier.weight(1f))
                    IconButton(onClick = { vm.removeFund(index) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Quitar fondo", tint = MaterialTheme.colorScheme.error)
                    }
                }
                AppTextField(fund.name, { vm.updateFund(index, fund.copy(name = it)) }, "Nombre del fondo")
                AppTextField(fund.description, { vm.updateFund(index, fund.copy(description = it)) }, "Descripción (opcional)")
                AppTextField(
                    fund.initialBalanceInput,
                    { vm.updateFund(index, fund.copy(initialBalanceInput = it.filter { c -> c.isDigit() || c == '.' || c == ',' })) },
                    "Saldo inicial (USD)", keyboardType = KeyboardType.Decimal, prefix = "$", imeAction = ImeAction.Done
                )
            }
        }
    }
    SecondaryButton(text = "Agregar fondo", onClick = { vm.addFund() }, icon = Icons.Filled.Add)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Fondos sugeridos (toque para agregar)", style = MaterialTheme.typography.bodySmall, color = Muted)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Constants.SUGGESTED_FUNDS.filter { s -> state.funds.none { it.name.equals(s, ignoreCase = true) } }.forEach { suggestion ->
                AssistChip(onClick = { vm.addFund(suggestion) }, label = { Text(suggestion, style = MaterialTheme.typography.bodySmall) })
            }
        }
    }
}

@Composable
private fun StepPeriod(state: SetupUiState, vm: SetupViewModel) {
    SectionTitle("Período financiero inicial")
    InfoBanner("Los movimientos solo pueden registrarse dentro de un período financiero abierto. Se creará un período abierto con las fechas elegidas; luego el administrador podrá crear o cerrar períodos.")
    AppTextField(state.periodName, vm::onPeriodName, "Nombre del período")
    DateField("Fecha de inicio", state.periodStart, vm::onPeriodStart)
    DateField("Fecha de fin", state.periodEnd, vm::onPeriodEnd)
    Surface(color = Color(0xFFEAF1F9), shape = RoundedCornerShape(12.dp)) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Resumen", style = MaterialTheme.typography.titleSmall, color = Navy)
            Text("Iglesia: ${state.churchName}", style = MaterialTheme.typography.bodySmall)
            Text("Administrador: ${state.adminFullName} (${state.adminUsername.lowercase()})", style = MaterialTheme.typography.bodySmall)
            Text("Departamento: ${state.departmentName}", style = MaterialTheme.typography.bodySmall)
            Text("Secretario/a: ${state.secretaryFullName}", style = MaterialTheme.typography.bodySmall)
            Text("Tesorero/a: ${state.treasurerFullName}", style = MaterialTheme.typography.bodySmall)
            Text("Fondos: ${state.funds.size}", style = MaterialTheme.typography.bodySmall)
        }
    }
}
