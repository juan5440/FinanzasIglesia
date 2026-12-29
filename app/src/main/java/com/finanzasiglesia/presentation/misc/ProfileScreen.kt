package com.finanzasiglesia.presentation.misc

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finanzasiglesia.data.security.AppPreferences
import com.finanzasiglesia.domain.model.UserSession
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.usecase.ChangePasswordUseCase
import com.finanzasiglesia.domain.usecase.CreateBackupUseCase
import com.finanzasiglesia.domain.usecase.LogoutUseCase
import com.finanzasiglesia.domain.usecase.UpdateProfileUseCase
import com.finanzasiglesia.util.userMessage
import com.finanzasiglesia.presentation.components.AppCard
import com.finanzasiglesia.presentation.components.AppPage
import com.finanzasiglesia.presentation.components.AppPasswordField
import com.finanzasiglesia.presentation.components.AppTextField
import com.finanzasiglesia.presentation.components.CheckRow
import com.finanzasiglesia.presentation.components.ConfirmDialog
import com.finanzasiglesia.presentation.components.ErrorBanner
import com.finanzasiglesia.presentation.components.InfoBanner
import com.finanzasiglesia.presentation.components.LabelValue
import com.finanzasiglesia.presentation.components.LoadingBox
import com.finanzasiglesia.presentation.components.PrimaryButton
import com.finanzasiglesia.presentation.components.SecondaryButton
import com.finanzasiglesia.presentation.components.SectionTitle
import com.finanzasiglesia.presentation.theme.Gold
import com.finanzasiglesia.presentation.theme.GoldLight
import com.finanzasiglesia.presentation.theme.Muted
import com.finanzasiglesia.presentation.theme.Navy
import com.finanzasiglesia.presentation.theme.Red
import com.finanzasiglesia.util.ImageUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class ProfileUiState(
    val loading: Boolean = true,
    val session: UserSession? = null,
    val fullName: String = "",
    val position: String = "",
    val photoPath: String? = null,
    val newPin: String = "",
    val removePin: Boolean = false,
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val savingProfile: Boolean = false,
    val savingPassword: Boolean = false,
    val screenshotProtection: Boolean = false,
    val error: String? = null,
    val passwordError: String? = null,
    val message: String? = null,
    val loggedOut: Boolean = false
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val appPreferences: AppPreferences,
    private val updateProfileUseCase: UpdateProfileUseCase,
    private val changePasswordUseCase: ChangePasswordUseCase,
    private val logoutUseCase: LogoutUseCase
) : ViewModel() {

    private val _state = MutableStateFlow(ProfileUiState())
    val state: StateFlow<ProfileUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val session = sessionRepository.currentSession()
            val protected = appPreferences.screenshotProtection.first()
            if (session == null) {
                _state.update { it.copy(loading = false, screenshotProtection = protected, error = "La sesión expiró. Inicie sesión nuevamente.") }
            } else {
                _state.update {
                    it.copy(
                        loading = false,
                        session = session,
                        fullName = session.fullName,
                        position = session.position,
                        photoPath = session.photoPath,
                        screenshotProtection = protected
                    )
                }
            }
        }
    }

    fun onFullName(v: String) = _state.update { it.copy(fullName = v, error = null) }
    fun onPosition(v: String) = _state.update { it.copy(position = v, error = null) }
    fun onNewPin(v: String) = _state.update {
        it.copy(newPin = v.filter { c -> c.isDigit() }.take(6), error = null)
    }
    fun onRemovePin(v: Boolean) = _state.update {
        it.copy(removePin = v, newPin = if (v) "" else it.newPin, error = null)
    }
    fun onPhotoPicked(relativePath: String) = _state.update { it.copy(photoPath = relativePath, error = null) }
    fun onScreenshotProtection(enabled: Boolean) {
        _state.update { it.copy(screenshotProtection = enabled) }
        viewModelScope.launch {
            appPreferences.setScreenshotProtection(enabled)
        }
    }
    fun onError(message: String) = _state.update { it.copy(error = message) }

    fun onCurrentPassword(v: String) = _state.update { it.copy(currentPassword = v, passwordError = null) }
    fun onNewPassword(v: String) = _state.update { it.copy(newPassword = v, passwordError = null) }
    fun onConfirmPassword(v: String) = _state.update { it.copy(confirmPassword = v, passwordError = null) }

    fun saveProfile() {
        val s = _state.value
        if (s.savingProfile || s.session == null) return
        val error = when {
            s.fullName.trim().length < 3 -> "El nombre completo debe tener al menos 3 caracteres."
            s.removePin && s.newPin.isNotBlank() -> "No puede indicar un PIN nuevo y eliminar el PIN actual al mismo tiempo."
            !s.removePin && s.newPin.isNotBlank() && s.newPin.length != 6 -> "El PIN debe tener exactamente 6 dígitos."
            else -> null
        }
        if (error != null) {
            _state.update { it.copy(error = error) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(savingProfile = true, error = null, message = null) }
            updateProfileUseCase(
                fullName = s.fullName,
                position = s.position,
                photoPath = s.photoPath,
                newPin = s.newPin.takeIf { it.isNotBlank() && !s.removePin },
                removePin = s.removePin
            ).fold(
                onSuccess = { updated ->
                    _state.update {
                        it.copy(
                            savingProfile = false,
                            session = updated,
                            fullName = updated.fullName,
                            position = updated.position,
                            photoPath = updated.photoPath,
                            newPin = "",
                            removePin = false,
                            message = "Perfil actualizado correctamente."
                        )
                    }
                },
                onFailure = { e -> _state.update { it.copy(savingProfile = false, error = e.userMessage()) } }
            )
        }
    }

    fun changePassword() {
        val s = _state.value
        if (s.savingPassword) return
        val error = when {
            s.currentPassword.isBlank() -> "Ingrese su contraseña actual."
            s.newPassword.isBlank() -> "Ingrese la nueva contraseña."
            s.newPassword != s.confirmPassword -> "La nueva contraseña y su confirmación no coinciden."
            else -> null
        }
        if (error != null) {
            _state.update { it.copy(passwordError = error) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(savingPassword = true, passwordError = null, message = null) }
            changePasswordUseCase(s.currentPassword, s.newPassword).fold(
                onSuccess = {
                    _state.update {
                        it.copy(
                            savingPassword = false,
                            currentPassword = "",
                            newPassword = "",
                            confirmPassword = "",
                            message = "Contraseña actualizada. Use la nueva contraseña en su próximo inicio de sesión."
                        )
                    }
                },
                onFailure = { e -> _state.update { it.copy(savingPassword = false, passwordError = e.userMessage()) } }
            )
        }
    }

    fun logout() {
        viewModelScope.launch {
            logoutUseCase()
            _state.update { it.copy(loggedOut = true) }
        }
    }

    fun clearMessage() = _state.update { it.copy(message = null, error = null, passwordError = null) }
    fun dismissError() = _state.update { it.copy(error = null) }
}

@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmLogout by remember { mutableStateOf(false) }

    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val session = state.session
        if (uri != null && session != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching { ImageUtils.saveProfilePhoto(context, session.userId, uri) }
                }
                result.fold(
                    onSuccess = { relative -> viewModel.onPhotoPicked(relative) },
                    onFailure = { e -> viewModel.onError(e.message ?: "No se pudo guardar la foto seleccionada.") }
                )
            }
        }
    }

    AppPage(
        title = "Mi perfil",
        subtitle = state.session?.churchName,
        onBack = onBack,
        message = state.message,
        onMessageShown = viewModel::clearMessage
    ) {
        if (state.loading) {
            LoadingBox()
            return@AppPage
        }
        state.error?.let { ErrorBanner(it) }
        val session = state.session
        if (session == null) {
            ErrorBanner("La sesión expiró. Inicie sesión nuevamente.")
            return@AppPage
        }

        AppCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ProfileAvatar(context = context, userId = session.userId, photoPath = state.photoPath, fullName = state.fullName)
                Column(modifier = Modifier.weight(1f)) {
                    Text(state.fullName.ifBlank { session.fullName }, style = MaterialTheme.typography.titleMedium, color = Navy)
                    Text(session.role.label, style = MaterialTheme.typography.bodySmall, color = Muted)
                    Text("Usuario: ${session.username}", style = MaterialTheme.typography.bodySmall, color = Muted)
                    Text(
                        if (session.isAdmin) "Todos los permisos (administrador general)" else "${session.permissions.size} permisos asignados",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted
                    )
                }
            }
        }

        SectionTitle("Datos personales")
        AppCard {
            AppTextField(state.fullName, viewModel::onFullName, "Nombre completo", imeAction = ImeAction.Next)
            AppTextField(state.position, viewModel::onPosition, "Cargo o función (ej.: Tesorero general)", imeAction = ImeAction.Next)
            SecondaryButton(
                text = "Cambiar foto de perfil",
                onClick = { photoLauncher.launch("image/*") },
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.savingProfile
            )
            Text(
                "La foto se guarda comprimida en el almacenamiento privado de la aplicación. Es opcional y no se incluye en la sincronización entre teléfonos.",
                style = MaterialTheme.typography.bodySmall,
                color = Muted
            )
            Text("PIN de inicio rápido", style = MaterialTheme.typography.titleSmall, color = Navy, fontWeight = FontWeight.SemiBold)
            AppTextField(
                value = state.newPin,
                onValueChange = viewModel::onNewPin,
                label = if (session.photoPath != null || state.removePin) "Nuevo PIN de 6 dígitos (opcional)" else "PIN de 6 dígitos (opcional)",
                enabled = !state.removePin && !state.savingProfile,
                keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword,
                supportingText = "El PIN permite iniciar sesión más rápido en este dispositivo. Debe tener 6 dígitos.",
                imeAction = ImeAction.Done
            )
            CheckRow(
                checked = state.removePin,
                onCheckedChange = viewModel::onRemovePin,
                title = "Eliminar mi PIN",
                subtitle = "Quedará iniciando sesión solo con su contraseña.",
                enabled = !state.savingProfile
            )
            InfoBanner("Dejar el campo de PIN vacío conserva el PIN actual. Para cambiarlo escriba uno nuevo de 6 dígitos.")
            PrimaryButton(
                text = "Guardar cambios del perfil",
                onClick = viewModel::saveProfile,
                loading = state.savingProfile
            )
        }

        SectionTitle("Cambiar contraseña")
        AppCard {
            state.passwordError?.let { ErrorBanner(it) }
            Text(
                "Cambiar la contraseña no cambia su PIN. La nueva contraseña debe cumplir la política de seguridad (mínimo 8 caracteres, con letras y números).",
                style = MaterialTheme.typography.bodySmall,
                color = Muted
            )
            AppPasswordField(
                value = state.currentPassword,
                onValueChange = viewModel::onCurrentPassword,
                label = "Contraseña actual",
                imeAction = ImeAction.Next
            )
            AppPasswordField(
                value = state.newPassword,
                onValueChange = viewModel::onNewPassword,
                label = "Nueva contraseña",
                supportingText = "Mínimo 8 caracteres, con letras y números.",
                imeAction = ImeAction.Next
            )
            AppPasswordField(
                value = state.confirmPassword,
                onValueChange = viewModel::onConfirmPassword,
                label = "Confirmar nueva contraseña",
                imeAction = ImeAction.Done
            )
            PrimaryButton(
                text = "Actualizar contraseña",
                onClick = viewModel::changePassword,
                loading = state.savingPassword
            )
        }

        SectionTitle("Seguridad en este dispositivo")
        AppCard {
            CheckRow(
                checked = state.screenshotProtection,
                onCheckedChange = viewModel::onScreenshotProtection,
                title = "Proteger pantalla contra capturas (FLAG_SECURE)",
                subtitle = "Bloquea capturas de pantalla, grabaciones y la vista previa en el selector de aplicaciones recientes."
            )
        }

        SectionTitle("Sesión")
        AppCard {
            LabelValue("Iglesia", session.churchName)
            LabelValue("Cargo principal", session.role.label)
            session.activeDepartmentName?.let {
                LabelValue("Departamento activo", "$it (${session.effectiveRole.label})")
            }
            LabelValue("Departamentos accesibles", session.accessibleDepartments.size.toString())
            Text(
                "Por seguridad, la sesión se bloquea automáticamente tras 10 minutos en segundo plano. Al cerrar sesión se requiere nuevamente contraseña o PIN.",
                style = MaterialTheme.typography.bodySmall,
                color = Muted
            )
            SecondaryButton(
                text = "Cerrar sesión",
                onClick = { confirmLogout = true },
                modifier = Modifier.fillMaxWidth(),
                danger = true
            )
        }
    }

    if (confirmLogout) {
        ConfirmDialog(
            title = "Cerrar sesión",
            text = "¿Desea cerrar la sesión actual? Deberá ingresar nuevamente su usuario y contraseña o PIN.",
            confirmLabel = "Cerrar sesión",
            danger = true,
            onConfirm = {
                confirmLogout = false
                viewModel.logout()
            },
            onDismiss = { confirmLogout = false }
        )
    }
}

@Composable
private fun ProfileAvatar(context: android.content.Context, userId: String, photoPath: String?, fullName: String) {
    val bitmap = remember(userId, photoPath) {
        val path = photoPath?.takeIf { it.isNotBlank() } ?: return@remember null
        val file = File(context.filesDir, path)
        if (!file.exists()) null else runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(GoldLight),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Foto de perfil",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(72.dp).clip(CircleShape)
            )
        } else {
            val initials = fullName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.take(2)
                .joinToString("") { it.first().uppercase() }.ifBlank { "?" }
            Text(
                initials,
                style = MaterialTheme.typography.headlineSmall,
                color = Navy,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
