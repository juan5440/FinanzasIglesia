package com.finanzasiglesia.presentation.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Church
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.finanzasiglesia.domain.model.PermissionCode
import com.finanzasiglesia.domain.model.UserSession
import com.finanzasiglesia.domain.repository.SessionRepository
import com.finanzasiglesia.domain.usecase.LogoutUseCase
import com.finanzasiglesia.domain.usecase.SwitchDepartmentUseCase
import com.finanzasiglesia.presentation.components.AppCard
import com.finanzasiglesia.presentation.components.ConfirmDialog
import com.finanzasiglesia.presentation.components.MainTab
import com.finanzasiglesia.presentation.components.SectionTitle
import com.finanzasiglesia.presentation.components.SecondaryButton
import com.finanzasiglesia.presentation.components.TabScaffold
import com.finanzasiglesia.presentation.navigation.Routes
import com.finanzasiglesia.presentation.theme.Muted
import com.finanzasiglesia.presentation.theme.Navy
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MoreViewModel @Inject constructor(
    sessionRepository: SessionRepository,
    private val logoutUseCase: LogoutUseCase,
    private val switchDepartmentUseCase: SwitchDepartmentUseCase
) : ViewModel() {
    val session: StateFlow<UserSession?> = sessionRepository.session
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun switchDepartment() {
        viewModelScope.launch { switchDepartmentUseCase() }
    }

    fun logout() {
        viewModelScope.launch { logoutUseCase() }
    }
}

@Composable
fun MoreScreen(
    onSelectTab: (String) -> Unit,
    onOpenRoute: (String) -> Unit,
    viewModel: MoreViewModel = hiltViewModel()
) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    var confirmLogout by remember { mutableStateOf(false) }

    TabScaffold(
        selected = MainTab.MAS,
        onSelect = { onSelectTab(it.route) },
        title = "Más",
        subtitle = session?.churchName,
        scrollable = true
    ) {
        val s = session
        if (s == null) {
            Text("La sesión no está disponible.", style = MaterialTheme.typography.bodyMedium, color = Muted)
            return@TabScaffold
        }

        AppCard(onClick = { onOpenRoute(Routes.PROFILE) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(color = Navy, shape = RoundedCornerShape(50)) {
                    Icon(
                        Icons.Filled.Person, contentDescription = null, tint = Color.White,
                        modifier = Modifier.padding(10.dp).size(26.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(s.fullName, style = MaterialTheme.typography.titleMedium, color = Navy)
                    Text("${s.effectiveRole.label}${if (s.position.isNotBlank()) " · ${s.position}" else ""}", style = MaterialTheme.typography.bodySmall, color = Muted)
                    s.activeDepartmentName?.let {
                        Text("Departamento actual: $it", style = MaterialTheme.typography.bodySmall, color = Navy, fontWeight = FontWeight.Medium)
                    }
                    Text("Usuario: ${s.username}", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                Text("›", style = MaterialTheme.typography.headlineSmall, color = Muted)
            }
        }

        if (s.accessibleDepartments.size > 1) {
            MenuTile(
                Icons.Filled.SwapHoriz,
                "Cambiar de departamento",
                "Actualmente en: ${s.activeDepartmentName ?: "Sin seleccionar"} (${s.accessibleDepartments.size} disponibles)",
                onClick = viewModel::switchDepartment
            )
        }

        val canDepartments = s.can(PermissionCode.ADMINISTRAR_DEPARTAMENTOS)
        val canUsers = s.can(PermissionCode.ADMINISTRAR_USUARIOS)
        val canCategories = s.can(PermissionCode.ADMINISTRAR_FONDOS)
        val canAudit = s.can(PermissionCode.VER_AUDITORIA)
        val canSync = s.can(PermissionCode.SINCRONIZAR)
        val canBackups = s.can(PermissionCode.ADMINISTRAR_RESPALDOS)
        val canPeriods = s.isAdmin
        val canChurch = s.isAdmin

        if (canDepartments || canUsers || canCategories || canPeriods || canChurch) {
            SectionTitle("Administración")
            if (canDepartments) {
                MenuTile(Icons.Filled.Church, "Departamentos", "Cree departamentos y asigne secretario/a y tesorero/a", onClick = { onOpenRoute(Routes.DEPARTMENTS) })
            }
            if (canUsers) {
                MenuTile(Icons.Filled.Person, "Usuarios y permisos", "Cuentas, roles, permisos, contraseñas y PIN", onClick = { onOpenRoute(Routes.USERS) })
            }
            if (canCategories) {
                MenuTile(Icons.Filled.Category, "Categorías", "Categorías de ingresos y egresos", onClick = { onOpenRoute(Routes.CATEGORIES) })
            }
            if (canPeriods) {
                MenuTile(Icons.AutoMirrored.Filled.EventNote, "Períodos financieros", "Abra, cierre o reabra períodos contables", onClick = { onOpenRoute(Routes.PERIODS) })
            }
            if (canChurch) {
                MenuTile(Icons.Filled.Person, "Datos de la iglesia", "Nombre, dirección, contacto y estado", onClick = { onOpenRoute(Routes.CHURCH) })
            }
        }

        if (canAudit || canSync || canBackups) {
            SectionTitle("Control y resguardo")
            if (canAudit) {
                MenuTile(Icons.Filled.History, "Auditoría", "Historial de acciones, correcciones y anulaciones", onClick = { onOpenRoute(Routes.AUDIT) })
            }
            if (canSync) {
                MenuTile(Icons.Filled.Sync, "Sincronización local", "Intercambio cifrado por Wi-Fi local entre teléfonos", onClick = { onOpenRoute(Routes.SYNC) })
            }
            if (canBackups) {
                MenuTile(Icons.Filled.Backup, "Respaldos cifrados", "Exporte o restaure toda la base local cifrada", onClick = { onOpenRoute(Routes.BACKUPS) })
            }
        }

        if (!canDepartments || !canUsers || !canCategories || !canAudit || !canSync || !canBackups) {
            Text(
                "Su rol tiene acceso limitado: las opciones no disponibles requieren permisos que solo el administrador general puede otorgar.",
                style = MaterialTheme.typography.bodySmall,
                color = Muted
            )
        }

        SectionTitle("Información")
        MenuTile(Icons.Filled.Info, "Acerca de y notas legales", "Versión, alcance, límites y puntos legales a validar", onClick = { onOpenRoute(Routes.ABOUT) })
        MenuTile(Icons.AutoMirrored.Filled.ReceiptLong, "Reportes e informe", "Genere reportes por departamento, generales o por encargado", onClick = { onSelectTab(Routes.REPORTES) })

        SecondaryButton(
            text = "Cerrar sesión",
            onClick = { confirmLogout = true },
            modifier = Modifier.fillMaxWidth(),
            danger = true,
            icon = Icons.Filled.Lock
        )
        Text(
            "Al cerrar sesión se bloquea el acceso en este dispositivo y se requiere la contraseña o el PIN nuevamente. Los datos permanecen guardados localmente.",
            style = MaterialTheme.typography.bodySmall,
            color = Muted
        )
    }

    if (confirmLogout) {
        ConfirmDialog(
            title = "Cerrar sesión",
            text = "¿Desea cerrar la sesión actual? Deberá ingresar nuevamente su usuario y contraseña o PIN.",
            confirmLabel = "Cerrar sesión",
            onConfirm = {
                confirmLogout = false
                viewModel.logout()
            },
            onDismiss = { confirmLogout = false },
            danger = true
        )
    }
}

@Composable
private fun MenuTile(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(color = Color(0xFFEAF1F9), shape = RoundedCornerShape(12.dp)) {
                Icon(
                    icon, contentDescription = null, tint = Navy,
                    modifier = Modifier.padding(9.dp).size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = Navy, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            Text("›", style = MaterialTheme.typography.headlineSmall, color = Muted)
        }
    }
}
