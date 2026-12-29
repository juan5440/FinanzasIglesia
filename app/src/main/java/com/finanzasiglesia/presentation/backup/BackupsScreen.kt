package com.finanzasiglesia.presentation.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finanzasiglesia.data.backup.BackupManager
import com.finanzasiglesia.data.backup.BackupRestoreSummary
import com.finanzasiglesia.data.backup.CreatedBackup
import com.finanzasiglesia.domain.model.BackupRecord
import com.finanzasiglesia.domain.model.BackupType
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.UserSession
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.usecase.CreateBackupUseCase
import com.finanzasiglesia.domain.usecase.RecordExportedBackupUseCase
import com.finanzasiglesia.domain.usecase.RestoreBackupUseCase
import com.finanzasiglesia.util.userMessage
import com.finanzasiglesia.presentation.components.AppCard
import com.finanzasiglesia.presentation.components.AppPage
import com.finanzasiglesia.presentation.components.AppPasswordField
import com.finanzasiglesia.presentation.components.ChipBadge
import com.finanzasiglesia.presentation.components.DividerSpaced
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
import com.finanzasiglesia.presentation.transactions.formatBytes
import com.finanzasiglesia.util.DateUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val MAX_BACKUP_BYTES = 512L * 1024 * 1024

private data class BackupsLocalState(
    val passphrase: String = "",
    val confirmPassphrase: String = "",
    val creating: Boolean = false,
    val restoring: Boolean = false,
    val readyBackup: CreatedBackup? = null,
    val restoreSummary: BackupRestoreSummary? = null,
    val error: String? = null,
    val message: String? = null
)

data class BackupsUiState(
    val loading: Boolean = true,
    val session: UserSession? = null,
    val backups: List<BackupRecord> = emptyList(),
    val passphrase: String = "",
    val confirmPassphrase: String = "",
    val creating: Boolean = false,
    val restoring: Boolean = false,
    val restoreSummary: BackupRestoreSummary? = null,
    val error: String? = null,
    val message: String? = null
) {
    val canManage: Boolean get() = session?.can(PermissionCode.ADMINISTRAR_RESPALDOS) == true
}

@HiltViewModel
class BackupsViewModel @Inject constructor(
    sessionRepository: SessionRepository,
    backupManager: BackupManager,
    private val createBackupUseCase: CreateBackupUseCase,
    private val recordExportedBackupUseCase: RecordExportedBackupUseCase,
    private val restoreBackupUseCase: RestoreBackupUseCase
) : ViewModel() {

    private val local = MutableStateFlow(BackupsLocalState())

    val state: StateFlow<BackupsUiState> = combine(
        sessionRepository.session,
        backupManager.observeBackups(),
        local
    ) { session, backups, l ->
        BackupsUiState(
            loading = false,
            session = session,
            backups = backups,
            passphrase = l.passphrase,
            confirmPassphrase = l.confirmPassphrase,
            creating = l.creating,
            restoring = l.restoring,
            restoreSummary = l.restoreSummary,
            error = l.error,
            message = l.message
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BackupsUiState())

    /** El respaldo recién creado en memoria queda aquí hasta que el usuario elige el destino. */
    private val _readyBackup = MutableStateFlow<CreatedBackup?>(null)
    val pendingBackup: StateFlow<CreatedBackup?> = _readyBackup

    fun onPassphrase(v: String) = local.update { it.copy(passphrase = v, error = null) }
    fun onConfirmPassphrase(v: String) = local.update { it.copy(confirmPassphrase = v, error = null) }

    fun createBackup() {
        val l = local.value
        if (l.creating || l.restoring) return
        val error = when {
            l.passphrase.length < CreateBackupUseCase.MIN_LENGTH ->
                "La frase de respaldo debe tener al menos ${CreateBackupUseCase.MIN_LENGTH} caracteres."
            l.passphrase != l.confirmPassphrase -> "La frase y su confirmación no coinciden."
            else -> null
        }
        if (error != null) {
            local.update { it.copy(error = error) }
            return
        }
        local.update { it.copy(creating = true, error = null, message = null) }
        viewModelScope.launch {
            createBackupUseCase(l.passphrase).fold(
                onSuccess = { created ->
                    _readyBackup.value = created
                    local.update {
                        it.copy(
                            creating = false,
                            passphrase = "",
                            confirmPassphrase = "",
                            message = "Respaldo creado en memoria. Elija dónde guardar el archivo."
                        )
                    }
                },
                onFailure = { e ->
                    local.update { it.copy(creating = false, error = e.userMessage()) }
                }
            )
        }
    }

    fun onExportCancelled() {
        _readyBackup.value = null
        local.update { it.copy(message = "Exportación cancelada. El respaldo no se guardó.") }
    }

    fun onExported(created: CreatedBackup) {
        _readyBackup.value = null
        viewModelScope.launch {
            recordExportedBackupUseCase(created).fold(
                onSuccess = {
                    local.update {
                        it.copy(
                            message = "Respaldo guardado (${formatBytes(created.sizeBytes)}) y registrado en el historial."
                        )
                    }
                },
                onFailure = { e ->
                    local.update {
                        it.copy(
                            error = "El archivo se guardó en el destino elegido, pero no se pudo registrar en el historial: ${e.userMessage()}"
                        )
                    }
                }
            )
        }
    }

    fun onExportFailed(message: String) {
        _readyBackup.value = null
        local.update { it.copy(error = message) }
    }

    fun restoreBackup(fileBytes: ByteArray, passphrase: String) {
        if (local.value.restoring) return
        if (passphrase.length < CreateBackupUseCase.MIN_LENGTH) {
            local.update {
                it.copy(error = "La frase de respaldo debe tener al menos ${CreateBackupUseCase.MIN_LENGTH} caracteres.")
            }
            return
        }
        local.update { it.copy(restoring = true, error = null, message = null) }
        viewModelScope.launch {
            restoreBackupUseCase(fileBytes, passphrase).fold(
                onSuccess = { summary ->
                    local.update {
                        it.copy(
                            restoring = false,
                            restoreSummary = summary,
                            message = "Respaldo restaurado correctamente."
                        )
                    }
                },
                onFailure = { e -> local.update { it.copy(restoring = false, error = e.userMessage()) } }
            )
        }
    }

    fun clearMessage() = local.update { it.copy(message = null, error = null) }
    fun dismissError() = local.update { it.copy(error = null) }

    companion object {
        const val MAX_FILE_BYTES = MAX_BACKUP_BYTES
    }
}

/** Lee el archivo elegido por el usuario en segundo plano con un límite de tamaño. */
internal suspend fun readBackupFileFromUri(context: android.content.Context, uri: Uri): Result<ByteArray> =
    withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val declaredSize = runCatching {
                resolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
            }.getOrNull()
            if (declaredSize != null && declaredSize > BackupsViewModel.MAX_FILE_BYTES) {
                error("El archivo es demasiado grande para ser un respaldo de esta aplicación.")
            }
            val input = resolver.openInputStream(uri) ?: error("No se pudo abrir el archivo seleccionado.")
            input.use { stream ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > BackupsViewModel.MAX_FILE_BYTES) {
                        error("El archivo es demasiado grande para ser un respaldo de esta aplicación.")
                    }
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
        }
    }

@Composable
fun BackupsScreen(
    onBack: () -> Unit,
    viewModel: BackupsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pendingBackup by viewModel.pendingBackup.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingRestore by remember { mutableStateOf<ByteArray?>(null) }
    var restorePassphrase by remember { mutableStateOf("") }
    var restoreDialogError by remember { mutableStateOf<String?>(null) }
    var selectingFile by remember { mutableStateOf(false) }

    val createLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val created = pendingBackup
        if (created == null || uri == null) {
            viewModel.onExportCancelled()
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val out = context.contentResolver.openOutputStream(uri)
                        ?: error("No se pudo abrir el archivo de destino.")
                    out.use { stream ->
                        stream.write(created.bytes)
                        stream.flush()
                    }
                }
            }
            result.fold(
                onSuccess = { viewModel.onExported(created) },
                onFailure = { e ->
                    viewModel.onExportFailed(
                        "No se pudo guardar el archivo: ${e.message?.takeIf { it.isNotBlank() } ?: "error de escritura"}"
                    )
                }
            )
        }
    }

    LaunchedEffect(pendingBackup) {
        pendingBackup?.let { created -> createLauncher.launch(created.fileName) }
    }

    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) {
            selectingFile = false
        } else {
            scope.launch {
                readBackupFileFromUri(context, uri).fold(
                    onSuccess = { bytes ->
                        selectingFile = false
                        pendingRestore = bytes
                        restorePassphrase = ""
                        restoreDialogError = null
                    },
                    onFailure = { e ->
                        selectingFile = false
                        viewModel.onExportFailed(e.message ?: "No se pudo leer el archivo seleccionado.")
                    }
                )
            }
        }
    }

    AppPage(
        title = "Respaldos cifrados",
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

        InfoBanner(
            "El respaldo contiene TODA la base local del dispositivo (todas las iglesias, usuarios, movimientos, comprobantes y auditoría). " +
                "Se comprime y cifra con AES-256-GCM usando una clave derivada de su frase mediante PBKDF2-HMAC-SHA256 (200 000 iteraciones). " +
                "Guárdelo en un lugar seguro: sin la frase no se puede recuperar, y la aplicación no puede recuperarla por usted."
        )

        state.restoreSummary?.let { summary ->
            AppCard(containerColor = GreenLight) {
                Text(
                    "Respaldo restaurado",
                    style = MaterialTheme.typography.titleMedium,
                    color = Green,
                    fontWeight = FontWeight.Bold
                )
                LabelValue("Iglesias restauradas", summary.churches.toString(), Green, bold = true)
                LabelValue("Usuarios", summary.users.toString(), Green)
                LabelValue("Departamentos", summary.departments.toString(), Green)
                LabelValue("Fondos", summary.funds.toString(), Green)
                LabelValue("Movimientos", summary.transactions.toString(), Green)
                LabelValue("Comprobantes", summary.receipts.toString(), Green)
                Text(
                    "Los datos anteriores fueron reemplazados. Por seguridad la sesión se cerró: inicie sesión nuevamente con un usuario del respaldo restaurado.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Green
                )
            }
        }

        val session = state.session
        if (session == null) {
            if (state.restoreSummary == null) {
                ErrorBanner("La sesión expiró. Inicie sesión nuevamente.")
            }
            return@AppPage
        }

        if (!state.canManage) {
            InfoBanner(
                "Su usuario no tiene el permiso \"${PermissionCode.ADMINISTRAR_RESPALDOS.label}\". " +
                    "Solicítelo al administrador general para crear o restaurar respaldos."
            )
        } else {
            SectionTitle("Crear respaldo")
            AppCard {
                Text(
                    "Escriba una frase de respaldo de al menos ${CreateBackupUseCase.MIN_LENGTH} caracteres. La necesitará para restaurar el archivo; no se guarda en ninguna parte.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted
                )
                AppPasswordField(
                    value = state.passphrase,
                    onValueChange = viewModel::onPassphrase,
                    label = "Frase de respaldo",
                    supportingText = "Mínimo ${CreateBackupUseCase.MIN_LENGTH} caracteres. Use una frase que pueda recordar o guardar en un lugar seguro."
                )
                AppPasswordField(
                    value = state.confirmPassphrase,
                    onValueChange = viewModel::onConfirmPassphrase,
                    label = "Confirmar frase de respaldo",
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done
                )
                PrimaryButton(
                    text = "Crear respaldo cifrado",
                    onClick = viewModel::createBackup,
                    loading = state.creating,
                    enabled = !state.restoring && pendingBackup == null
                )
                Text(
                    "Al tocar el botón se genera el archivo y el sistema le pedirá dónde guardarlo (almacenamiento del dispositivo, tarjeta SD, nube local, etc.). " +
                        "El respaldo no se sube a Internet. Si algún comprobante no se puede leer, el respaldo no se genera para evitar copias incompletas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted
                )
            }

            SectionTitle("Restaurar respaldo")
            AppCard(borderColor = Red.copy(alpha = 0.35f)) {
                InfoBanner(
                    "Restaurar REEMPLAZA todos los datos actuales del dispositivo por los del archivo. Es una operación irreversible para los datos actuales salvo que antes haya creado otro respaldo. " +
                        "Se verifica la integridad de los comprobantes (SHA-256) y las referencias antes de modificar la base; si algo falla, no se cambia nada. Al terminar se cierra la sesión.",
                    background = RedLight,
                    foreground = Red
                )
                SecondaryButton(
                    text = if (selectingFile) "Leyendo archivo…" else "Seleccionar archivo de respaldo (.fibk)",
                    onClick = {
                        selectingFile = true
                        openLauncher.launch(arrayOf("*/*"))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.restoring && !state.creating && pendingBackup == null,
                    danger = true
                )
                if (state.restoring) {
                    LoadingBox()
                    Text(
                        "Descifrando y validando el respaldo. No cierre la aplicación…",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted
                    )
                }
            }

            SectionTitle("Historial de respaldos (${state.backups.size})")
            if (state.backups.isEmpty()) {
                AppCard {
                    EmptyState(
                        title = "Sin respaldos registrados",
                        message = "Cada respaldo que exporte o restaure quedará registrado aquí con su fecha, tamaño y huella SHA-256."
                    )
                }
            } else {
                state.backups.forEach { record -> BackupRecordCard(record) }
            }
        }
    }

    pendingRestore?.let { bytes ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {
                if (!state.restoring) {
                    pendingRestore = null
                    restorePassphrase = ""
                    restoreDialogError = null
                }
            },
            title = {
                Text("Restaurar respaldo", style = MaterialTheme.typography.titleLarge, color = Navy)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Archivo seleccionado: ${formatBytes(bytes.size.toLong())}. " +
                            "Ingrese la frase de respaldo con la que se creó el archivo. Si es incorrecta, el archivo no se podrá descifrar y no se modificará nada.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    AppPasswordField(
                        value = restorePassphrase,
                        onValueChange = { restorePassphrase = it; restoreDialogError = null },
                        label = "Frase de respaldo",
                        error = restoreDialogError
                    )
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    enabled = !state.restoring,
                    onClick = {
                        if (restorePassphrase.length < CreateBackupUseCase.MIN_LENGTH) {
                            restoreDialogError = "La frase debe tener al menos ${CreateBackupUseCase.MIN_LENGTH} caracteres."
                        } else {
                            val phrase = restorePassphrase
                            restorePassphrase = ""
                            pendingRestore = null
                            viewModel.restoreBackup(bytes, phrase)
                        }
                    }
                ) {
                    Text("Restaurar", color = Red, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    enabled = !state.restoring,
                    onClick = {
                        pendingRestore = null
                        restorePassphrase = ""
                        restoreDialogError = null
                    }
                ) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun BackupRecordCard(record: BackupRecord) {
    val isRestore = record.type == BackupType.RESTAURACION
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                record.fileName,
                style = MaterialTheme.typography.titleSmall,
                color = Navy,
                modifier = Modifier.weight(1f)
            )
            ChipBadge(
                record.type.label,
                background = if (isRestore) SoftGray else GreenLight,
                foreground = if (isRestore) Muted else Green
            )
        }
        LabelValue("Fecha", DateUtils.formatDateTime(record.createdAt))
        LabelValue("Tamaño", formatBytes(record.sizeBytes))
        LabelValue("Cifrado", if (record.encrypted) "Sí (AES-256-GCM)" else "No")
        if (!record.churchId.isNullOrBlank()) {
            LabelValue("Ámbito", "Iglesia ${record.churchId.take(8)}… · todas las iglesias del dispositivo")
        }
        if (!record.createdBy.isNullOrBlank()) {
            LabelValue("Usuario", record.createdBy.take(8) + "…")
        }
        DividerSpaced()
        Text("SHA-256 del archivo", style = MaterialTheme.typography.labelSmall, color = Muted)
        Text(
            record.sha256,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = Muted
        )
    }
}
