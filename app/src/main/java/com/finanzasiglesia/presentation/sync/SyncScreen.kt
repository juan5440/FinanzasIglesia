package com.finanzasiglesia.presentation.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finanzasiglesia.data.synchronization.LocalSyncTransport
import com.finanzasiglesia.data.synchronization.SyncEntityType
import com.finanzasiglesia.data.synchronization.SyncHostEvent
import com.finanzasiglesia.data.synchronization.SyncOutcome
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.SyncConflict
import com.finanzasiglesia.domain.model.SyncConflictStatus
import com.finanzasiglesia.domain.model.SyncRecord
import com.finanzasiglesia.domain.model.SyncStatus
import com.finanzasiglesia.domain.model.UserSession
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.usecase.HostSyncUseCase
import com.finanzasiglesia.domain.usecase.JoinSyncUseCase
import com.finanzasiglesia.domain.usecase.ObserveSyncConflictsUseCase
import com.finanzasiglesia.domain.usecase.ObserveSyncHistoryUseCase
import com.finanzasiglesia.domain.usecase.ResolveSyncConflictUseCase
import com.finanzasiglesia.presentation.components.AppCard
import com.finanzasiglesia.presentation.components.AppPage
import com.finanzasiglesia.presentation.components.AppTextField
import com.finanzasiglesia.presentation.components.ChipBadge
import com.finanzasiglesia.presentation.components.ConfirmDialog
import com.finanzasiglesia.presentation.components.DividerSpaced
import com.finanzasiglesia.presentation.components.EmptyState
import com.finanzasiglesia.presentation.components.ErrorBanner
import com.finanzasiglesia.presentation.components.InfoBanner
import com.finanzasiglesia.presentation.components.LabelValue
import com.finanzasiglesia.presentation.components.LoadingBox
import com.finanzasiglesia.presentation.components.PrimaryButton
import com.finanzasiglesia.presentation.components.SecondaryButton
import com.finanzasiglesia.presentation.components.SectionTitle
import com.finanzasiglesia.presentation.theme.Gold
import com.finanzasiglesia.presentation.theme.Green
import com.finanzasiglesia.presentation.theme.GreenLight
import com.finanzasiglesia.presentation.theme.Muted
import com.finanzasiglesia.presentation.theme.Navy
import com.finanzasiglesia.presentation.theme.Red
import com.finanzasiglesia.presentation.theme.RedLight
import com.finanzasiglesia.presentation.theme.SoftGray
import com.finanzasiglesia.util.Constants
import com.finanzasiglesia.util.DateUtils
import com.finanzasiglesia.util.appRunCatching
import com.finanzasiglesia.util.userMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.security.SecureRandom
import java.util.Locale
import javax.inject.Inject

private data class SyncLocalState(
    val hosting: Boolean = false,
    val hostCode: String = "",
    val addresses: List<String> = emptyList(),
    val hostPeerName: String? = null,
    val hostWaiting: Boolean = false,
    val joining: Boolean = false,
    val joinAddress: String = "",
    val joinCode: String = "",
    val outcome: SyncOutcome? = null,
    val error: String? = null,
    val message: String? = null
)

data class SyncUiState(
    val loading: Boolean = true,
    val session: UserSession? = null,
    val conflicts: List<SyncConflict> = emptyList(),
    val history: List<SyncRecord> = emptyList(),
    val hosting: Boolean = false,
    val hostCode: String = "",
    val addresses: List<String> = emptyList(),
    val hostPeerName: String? = null,
    val hostWaiting: Boolean = false,
    val joining: Boolean = false,
    val joinAddress: String = "",
    val joinCode: String = "",
    val outcome: SyncOutcome? = null,
    val error: String? = null,
    val message: String? = null
) {
    val canSync: Boolean get() = session?.can(PermissionCode.SINCRONIZAR) == true
    val pendingConflicts: List<SyncConflict> get() = conflicts.filter { it.status == SyncConflictStatus.PENDIENTE }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SyncViewModel @Inject constructor(
    sessionRepository: SessionRepository,
    private val hostSyncUseCase: HostSyncUseCase,
    private val joinSyncUseCase: JoinSyncUseCase,
    private val observeSyncConflictsUseCase: ObserveSyncConflictsUseCase,
    private val observeSyncHistoryUseCase: ObserveSyncHistoryUseCase,
    private val resolveSyncConflictUseCase: ResolveSyncConflictUseCase
) : ViewModel() {

    private val random = SecureRandom()
    private val local = MutableStateFlow(SyncLocalState())
    private var hostJob: Job? = null

    private val sessionFlow = sessionRepository.session
    private val conflictsFlow = sessionFlow.filterNotNull().flatMapLatest { observeSyncConflictsUseCase() }
    private val historyFlow = sessionFlow.filterNotNull().flatMapLatest { observeSyncHistoryUseCase() }

    val state: StateFlow<SyncUiState> = combine(sessionFlow, conflictsFlow, historyFlow, local) { session, conflicts, history, l ->
        SyncUiState(
            loading = false,
            session = session,
            conflicts = conflicts,
            history = history,
            hosting = l.hosting,
            hostCode = l.hostCode,
            addresses = l.addresses,
            hostPeerName = l.hostPeerName,
            hostWaiting = l.hostWaiting,
            joining = l.joining,
            joinAddress = l.joinAddress,
            joinCode = l.joinCode,
            outcome = l.outcome,
            error = l.error,
            message = l.message
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SyncUiState())

    fun onJoinAddress(v: String) = local.update { it.copy(joinAddress = v, error = null) }
    fun onJoinCode(v: String) = local.update { it.copy(joinCode = v.filter { c -> c.isDigit() }.take(6), error = null) }

    fun startHost() {
        val current = local.value
        if (current.hosting || current.joining) return
        val code = String.format(Locale.US, "%06d", random.nextInt(1_000_000))
        local.update {
            it.copy(
                hosting = true,
                hostCode = code,
                addresses = LocalSyncTransport.localIpv4Addresses(),
                hostPeerName = null,
                hostWaiting = true,
                outcome = null,
                error = null,
                message = null
            )
        }
        hostJob = viewModelScope.launch {
            val result = hostSyncUseCase(code) { event ->
                when (event) {
                    is SyncHostEvent.Listening -> local.update {
                        it.copy(addresses = event.addresses, hostWaiting = true)
                    }
                    is SyncHostEvent.Connected -> local.update {
                        it.copy(hostPeerName = event.peerName, hostWaiting = false)
                    }
                }
            }
            result.fold(
                onSuccess = { outcome ->
                    local.update {
                        it.copy(
                            hosting = false,
                            hostWaiting = false,
                            hostCode = "",
                            addresses = emptyList(),
                            outcome = outcome,
                            message = "Sincronización completada con ${outcome.peerName}."
                        )
                    }
                },
                onFailure = { e ->
                    if (e !is CancellationException) {
                        local.update {
                            it.copy(
                                hosting = false,
                                hostWaiting = false,
                                hostCode = "",
                                addresses = emptyList(),
                                hostPeerName = null,
                                error = e.userMessage()
                            )
                        }
                    }
                }
            )
        }
    }

    fun stopHost() {
        if (!local.value.hosting) return
        hostJob?.cancel()
        hostJob = null
        local.update {
            it.copy(
                hosting = false,
                hostWaiting = false,
                hostCode = "",
                addresses = emptyList(),
                hostPeerName = null,
                joining = false,
                message = "Sincronización detenida. No se modificaron datos parciales: cada movimiento se aplica de forma atómica."
            )
        }
    }

    fun join() {
        val current = local.value
        if (current.hosting || current.joining) return
        val address = current.joinAddress.trim()
        val code = current.joinCode.trim()
        val error = when {
            address.isBlank() -> "Ingrese la dirección IP que muestra el dispositivo anfitrión."
            !code.matches(Regex("^\\d{6}$")) -> "El código de emparejamiento debe tener exactamente 6 dígitos."
            else -> null
        }
        if (error != null) {
            local.update { it.copy(error = error) }
            return
        }
        local.update { it.copy(joining = true, error = null, message = null, outcome = null) }
        viewModelScope.launch {
            joinSyncUseCase(address, code).fold(
                onSuccess = { outcome ->
                    local.update {
                        it.copy(
                            joining = false,
                            outcome = outcome,
                            joinCode = "",
                            message = "Sincronización completada con ${outcome.peerName}."
                        )
                    }
                },
                onFailure = { e ->
                    if (e !is CancellationException) {
                        local.update { it.copy(joining = false, error = e.userMessage()) }
                    }
                }
            )
        }
    }

    fun resolve(conflictId: String, useRemote: Boolean) {
        viewModelScope.launch {
            local.update { it.copy(error = null) }
            resolveSyncConflictUseCase(conflictId, useRemote).fold(
                onSuccess = {
                    local.update {
                        it.copy(
                            message = if (useRemote) {
                                "Conflicto resuelto: se aplicó la versión remota y quedó registrado en auditoría."
                            } else {
                                "Conflicto resuelto: se conservó la versión de este dispositivo y quedó registrado en auditoría."
                            }
                        )
                    }
                },
                onFailure = { e -> local.update { it.copy(error = e.userMessage()) } }
            )
        }
    }

    fun clearMessage() = local.update { it.copy(message = null, error = null) }
    fun dismissError() = local.update { it.copy(error = null) }

    override fun onCleared() {
        hostJob?.cancel()
        super.onCleared()
    }
}

@Composable
fun SyncScreen(
    onBack: () -> Unit,
    viewModel: SyncViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var pendingResolution by remember { mutableStateOf<Pair<SyncConflict, Boolean>?>(null) }

    AppPage(
        title = "Sincronización local",
        subtitle = state.session?.churchName,
        onBack = onBack,
        message = state.message,
        onMessageShown = viewModel::clearMessage
    ) {
        if (state.loading) {
            LoadingBox()
            return@AppPage
        }
        if (state.session == null) {
            ErrorBanner("La sesión expiró. Inicie sesión nuevamente.")
            return@AppPage
        }
        state.error?.let { ErrorBanner(it) }

        if (!state.canSync) {
            InfoBanner("Su usuario no tiene el permiso \"${PermissionCode.SINCRONIZAR.label}\". Solicítelo al administrador general para intercambiar datos con otro teléfono de la iglesia.")
            return@AppPage
        }

        InfoBanner(
            "Intercambio directo entre teléfonos de la misma iglesia por Wi-Fi u hotspot local, sin Internet ni servidores externos. " +
                "Un dispositivo es anfitrión (muestra IP y código) y el otro es invitado (escribe IP y código). " +
                "El canal viaja cifrado con AES-256-GCM usando una clave derivada del código de 6 dígitos; el código no se transmite. " +
                "Solo se sincronizan datos de esta iglesia. Si ambos modificaron el mismo registro, no se sobrescribe: queda como conflicto para revisión."
        )

        state.outcome?.let { outcome ->
            AppCard(containerColor = GreenLight) {
                Text(
                    "Sincronización completada con ${outcome.peerName}",
                    style = MaterialTheme.typography.titleSmall,
                    color = Green,
                    fontWeight = FontWeight.Bold
                )
                LabelValue("Registros enviados", outcome.recordsSent.toString(), Green, bold = true)
                LabelValue("Registros recibidos", outcome.recordsReceived.toString(), Green, bold = true)
                LabelValue("Cambios aplicados desde el otro dispositivo", outcome.appliedFromRemote.toString(), Green)
                LabelValue(
                    "Conflictos pendientes de revisión",
                    outcome.conflicts.toString(),
                    if (outcome.conflicts > 0) Red else Green,
                    bold = outcome.conflicts > 0
                )
            }
        }

        SectionTitle("Dispositivo anfitrión")
        AppCard {
            Text(
                "El anfitrión abre un puerto local temporal (${Constants.SYNC_PORT}) y espera a un solo invitado. Mantenga esta pantalla abierta hasta terminar.",
                style = MaterialTheme.typography.bodySmall,
                color = Muted
            )
            if (state.hosting) {
                Text(
                    "Código de emparejamiento",
                    style = MaterialTheme.typography.labelMedium,
                    color = Muted
                )
                Text(
                    state.hostCode,
                    style = MaterialTheme.typography.headlineLarge,
                    color = Navy,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = MaterialTheme.typography.headlineLarge.letterSpacing
                )
                Text(
                    "Dígale al invitado este código de un solo uso. No lo comparta con personas ajenas a la iglesia.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted
                )
                DividerSpaced()
                if (state.addresses.isEmpty()) {
                    ErrorBanner(
                        "No se detectó una red Wi-Fi local. Conecte ambos teléfonos a la misma red Wi-Fi o active un hotspot y vuelva a intentarlo."
                    )
                } else {
                    Text("Dirección IP para el invitado", style = MaterialTheme.typography.labelMedium, color = Muted)
                    state.addresses.forEach { ip ->
                        Text("$ip:${Constants.SYNC_PORT}", style = MaterialTheme.typography.titleMedium, color = Navy, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "Si hay varias direcciones, use la de la red Wi-Fi/hotspot compartida con el otro teléfono.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted
                    )
                }
                if (state.hostPeerName != null) {
                    InfoBanner("Dispositivo conectado: ${state.hostPeerName}. Intercambiando datos…")
                } else {
                    InfoBanner("Esperando conexión del dispositivo invitado…")
                }
                SecondaryButton(
                    text = "Detener anfitrión",
                    onClick = viewModel::stopHost,
                    modifier = Modifier.fillMaxWidth(),
                    danger = true
                )
            } else {
                PrimaryButton(
                    text = "Iniciar como anfitrión",
                    onClick = viewModel::startHost,
                    enabled = !state.joining
                )
            }
        }

        SectionTitle("Dispositivo invitado")
        AppCard {
            Text(
                "El invitado se conecta al anfitrión. Ingrese la IP y el código que muestra la pantalla del anfitrión. Ambos teléfonos deben estar en la misma red Wi-Fi o hotspot.",
                style = MaterialTheme.typography.bodySmall,
                color = Muted
            )
            AppTextField(
                value = state.joinAddress,
                onValueChange = viewModel::onJoinAddress,
                label = "Dirección IP del anfitrión (ej.: 192.168.1.25)",
                enabled = !state.joining && !state.hosting,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Next
            )
            AppTextField(
                value = state.joinCode,
                onValueChange = viewModel::onJoinCode,
                label = "Código de 6 dígitos",
                enabled = !state.joining && !state.hosting,
                keyboardType = KeyboardType.NumberPassword,
                imeAction = ImeAction.Done,
                supportingText = "El código lo muestra el dispositivo anfitrión en esta misma pantalla."
            )
            PrimaryButton(
                text = "Conectar y sincronizar",
                onClick = viewModel::join,
                enabled = !state.hosting,
                loading = state.joining
            )
        }

        SectionTitle("Conflictos pendientes (${state.pendingConflicts.size})")
        if (state.pendingConflicts.isEmpty()) {
            AppCard {
                Text(
                    "No hay conflictos pendientes. Cuando ambos teléfonos cambian el mismo registro entre sincronizaciones, aparecerá aquí para que usted decida qué versión conservar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted
                )
            }
        } else {
            InfoBanner(
                "Cada conflicto muestra dos versiones del mismo registro. La sincronización no elige por usted: hasta que resuelva, la versión de este dispositivo es la que permanece en la base local.",
                background = RedLight,
                foreground = Red
            )
            state.pendingConflicts.forEach { conflict ->
                ConflictCard(
                    conflict = conflict,
                    onResolve = { useRemote -> pendingResolution = conflict to useRemote }
                )
            }
        }

        SectionTitle("Historial de sincronizaciones (${state.history.size})")
        if (state.history.isEmpty()) {
            AppCard {
                Text(
                    "Todavía no se registró ninguna sincronización en este dispositivo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted
                )
            }
        } else {
            state.history.forEach { record -> HistoryCard(record) }
        }
    }

    pendingResolution?.let { (conflict, useRemote) ->
        ConfirmDialog(
            title = if (useRemote) "Usar versión remota" else "Conservar versión local",
            text = if (useRemote) {
                "Se reemplazará en este dispositivo el registro \"${SyncEntityType.label(conflict.entityType)}\" por la versión que envió el otro teléfono. " +
                    "La versión local anterior y la decisión quedarán registradas en auditoría. Esta acción no se puede deshacer desde la interfaz."
            } else {
                "Se conservará la versión actual de este dispositivo para \"${SyncEntityType.label(conflict.entityType)}\". " +
                    "La próxima sincronización enviará esta versión al otro teléfono, salvo que el otro decida conservar la suya; la decisión quedará registrada en auditoría."
            },
            confirmLabel = if (useRemote) "Usar remota" else "Conservar local",
            danger = useRemote,
            onConfirm = {
                val id = conflict.id
                pendingResolution = null
                viewModel.resolve(id, useRemote)
            },
            onDismiss = { pendingResolution = null }
        )
    }
}

@Composable
private fun ConflictCard(conflict: SyncConflict, onResolve: (Boolean) -> Unit) {
    var expanded by remember(conflict.id) { mutableStateOf(false) }
    AppCard(borderColor = Red.copy(alpha = 0.4f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                SyncEntityType.label(conflict.entityType),
                style = MaterialTheme.typography.titleMedium,
                color = Navy,
                modifier = Modifier.weight(1f)
            )
            ChipBadge(conflict.status.label, background = RedLight, foreground = Red)
        }
        Text("Registro: ${conflict.entityId}", style = MaterialTheme.typography.bodySmall, color = Muted)
        LabelValue("Modificado en este dispositivo", DateUtils.formatDateTime(conflict.localUpdatedAt))
        LabelValue("Modificado en el otro dispositivo", DateUtils.formatDateTime(conflict.remoteUpdatedAt))
        LabelValue("Detectado", DateUtils.formatDateTime(conflict.createdAt))
        TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "Ocultar datos de las versiones" else "Ver datos de las versiones", color = Navy)
        }
        if (expanded) {
            Text("Versión local", style = MaterialTheme.typography.labelMedium, color = Navy, fontWeight = FontWeight.Bold)
            Text(
                conflict.localJson.take(1200),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = Muted
            )
            Text("Versión remota", style = MaterialTheme.typography.labelMedium, color = Navy, fontWeight = FontWeight.Bold)
            Text(
                conflict.remoteJson.take(1200),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = Muted
            )
        }
        DividerSpaced()
        SecondaryButton(
            text = "Conservar versión local",
            onClick = { onResolve(false) },
            modifier = Modifier.fillMaxWidth()
        )
        SecondaryButton(
            text = "Usar versión remota",
            onClick = { onResolve(true) },
            modifier = Modifier.fillMaxWidth(),
            danger = true
        )
    }
}

@Composable
private fun HistoryCard(record: SyncRecord) {
    val ok = record.status == SyncStatus.EXITOSO
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Con ${record.peerDeviceName.ifBlank { "otro dispositivo" }}",
                style = MaterialTheme.typography.titleSmall,
                color = Navy,
                modifier = Modifier.weight(1f)
            )
            ChipBadge(
                record.status.label,
                background = if (ok) GreenLight else RedLight,
                foreground = if (ok) Green else Red
            )
        }
        LabelValue("Fecha", DateUtils.formatDateTime(record.startedAt))
        LabelValue("Sentido", record.direction.label)
        LabelValue("Registros enviados / recibidos", "${record.recordsSent} / ${record.recordsReceived}")
        LabelValue(
            "Conflictos",
            record.conflicts.toString(),
            if (record.conflicts > 0) Red else Navy,
            bold = record.conflicts > 0
        )
        if (!record.errorMessage.isNullOrBlank()) {
            Text(
                "Detalle: ${record.errorMessage}",
                style = MaterialTheme.typography.bodySmall,
                color = Red
            )
        }
    }
}
