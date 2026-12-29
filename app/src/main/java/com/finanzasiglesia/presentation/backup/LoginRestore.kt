package com.finanzasiglesia.presentation.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finanzasiglesia.data.backup.BackupRestoreSummary
import com.finanzasiglesia.domain.usecase.CreateBackupUseCase
import com.finanzasiglesia.domain.usecase.RestoreBackupUseCase
import com.finanzasiglesia.util.userMessage
import com.finanzasiglesia.presentation.components.AppCard
import com.finanzasiglesia.presentation.components.AppPasswordField
import com.finanzasiglesia.presentation.components.ErrorBanner
import com.finanzasiglesia.presentation.components.InfoBanner
import com.finanzasiglesia.presentation.components.LabelValue
import com.finanzasiglesia.presentation.components.LoadingBox
import com.finanzasiglesia.presentation.components.SecondaryButton
import com.finanzasiglesia.presentation.theme.Green
import com.finanzasiglesia.presentation.theme.GreenLight
import com.finanzasiglesia.presentation.theme.Muted
import com.finanzasiglesia.presentation.theme.Navy
import com.finanzasiglesia.presentation.theme.Red
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LoginRestoreUiState(
    val restoring: Boolean = false,
    val summary: BackupRestoreSummary? = null,
    val error: String? = null
)

@HiltViewModel
class LoginRestoreViewModel @Inject constructor(
    private val restoreBackupUseCase: RestoreBackupUseCase
) : ViewModel() {

    private val _state = MutableStateFlow(LoginRestoreUiState())
    val state: StateFlow<LoginRestoreUiState> = _state.asStateFlow()

    fun onFileError(message: String) {
        _state.update { it.copy(error = message) }
    }

    fun restore(fileBytes: ByteArray, passphrase: String) {
        if (_state.value.restoring) return
        _state.update { it.copy(restoring = true, error = null, summary = null) }
        viewModelScope.launch {
            restoreBackupUseCase(fileBytes, passphrase).fold(
                onSuccess = { summary -> _state.update { it.copy(restoring = false, summary = summary) } },
                onFailure = { e -> _state.update { it.copy(restoring = false, error = e.userMessage()) } }
            )
        }
    }

    fun dismissError() = _state.update { it.copy(error = null) }
}

/**
 * Restauración de un respaldo desde la pantalla de inicio de sesión, para recuperar el acceso
 * cuando ningún usuario puede iniciar sesión o el dispositivo es nuevo.
 */
@Composable
fun LoginRestoreSection(viewModel: LoginRestoreViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingBytes by remember { mutableStateOf<ByteArray?>(null) }
    var passphrase by remember { mutableStateOf("") }
    var dialogError by remember { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf(false) }

    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) {
            reading = false
        } else {
            scope.launch {
                readBackupFileFromUri(context, uri).fold(
                    onSuccess = { bytes ->
                        reading = false
                        pendingBytes = bytes
                        passphrase = ""
                        dialogError = null
                    },
                    onFailure = { e ->
                        reading = false
                        viewModel.onFileError(e.message ?: "No se pudo leer el archivo seleccionado.")
                    }
                )
            }
        }
    }

    state.error?.let { ErrorBanner(it) }

    state.summary?.let { summary ->
        AppCard(containerColor = GreenLight) {
            Text(
                "Respaldo restaurado",
                style = MaterialTheme.typography.titleMedium,
                color = Green,
                fontWeight = FontWeight.Bold
            )
            LabelValue("Iglesias", summary.churches.toString(), Green, bold = true)
            LabelValue("Usuarios", summary.users.toString(), Green)
            LabelValue("Departamentos", summary.departments.toString(), Green)
            LabelValue("Fondos", summary.funds.toString(), Green)
            LabelValue("Movimientos", summary.transactions.toString(), Green)
            LabelValue("Comprobantes", summary.receipts.toString(), Green)
            Text(
                if (summary.churches > 0) "Ya puede iniciar sesión con un usuario del respaldo restaurado."
                else "El respaldo no contiene iglesias. Puede configurar una iglesia nueva.",
                style = MaterialTheme.typography.bodySmall,
                color = Green
            )
        }
    }

    if (state.restoring) {
        LoadingBox()
        Text(
            "Descifrando y validando el respaldo. No cierre la aplicación…",
            style = MaterialTheme.typography.bodySmall,
            color = Muted
        )
    }

    SecondaryButton(
        text = when {
            reading -> "Leyendo archivo…"
            state.restoring -> "Restaurando…"
            else -> "Restaurar respaldo cifrado (.fibk)"
        },
        onClick = {
            reading = true
            openLauncher.launch(arrayOf("*/*"))
        },
        modifier = Modifier.fillMaxWidth(),
        enabled = !reading && !state.restoring
    )
    InfoBanner(
        "Si tiene un archivo de respaldo cifrado, puede restaurarlo aquí sin iniciar sesión. Restaurar reemplaza todos los datos actuales del dispositivo y requiere la frase de respaldo.",
        background = MaterialTheme.colorScheme.surfaceVariant,
        foreground = Muted
    )

    pendingBytes?.let { bytes ->
        AlertDialog(
            onDismissRequest = { pendingBytes = null; passphrase = ""; dialogError = null },
            title = { Text("Restaurar respaldo", style = MaterialTheme.typography.titleLarge, color = Navy) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Archivo de ${formatBytesForRestore(bytes.size.toLong())}. Ingrese la frase con la que se creó el respaldo.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    AppPasswordField(
                        value = passphrase,
                        onValueChange = { passphrase = it; dialogError = null },
                        label = "Frase de respaldo",
                        error = dialogError
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (passphrase.length < CreateBackupUseCase.MIN_LENGTH) {
                        dialogError = "La frase debe tener al menos ${CreateBackupUseCase.MIN_LENGTH} caracteres."
                    } else {
                        val phrase = passphrase
                        passphrase = ""
                        pendingBytes = null
                        viewModel.restore(bytes, phrase)
                    }
                }) {
                    Text("Restaurar", color = Red, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingBytes = null; passphrase = ""; dialogError = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

private fun formatBytesForRestore(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(java.util.Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024 -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes bytes"
}
