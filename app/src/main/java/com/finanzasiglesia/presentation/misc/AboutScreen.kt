package com.finanzasiglesia.presentation.misc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.finanzasiglesia.BuildConfig
import com.finanzasiglesia.domain.report.ReportBuilder
import com.finanzasiglesia.presentation.components.AppCard
import com.finanzasiglesia.presentation.components.AppPage
import com.finanzasiglesia.presentation.components.DividerSpaced
import com.finanzasiglesia.presentation.components.InfoBanner
import com.finanzasiglesia.presentation.components.LabelValue
import com.finanzasiglesia.presentation.components.SectionTitle
import com.finanzasiglesia.presentation.theme.Muted
import com.finanzasiglesia.presentation.theme.Navy
import com.finanzasiglesia.util.Constants

@Composable
fun AboutScreen(onBack: () -> Unit) {
    AppPage(
        title = "Acerca de la aplicación",
        subtitle = "FINANZAS IGLESIA",
        onBack = onBack
    ) {
        AppCard {
            Text("FINANZAS IGLESIA", style = MaterialTheme.typography.titleLarge, color = Navy)
            LabelValue("Versión", BuildConfig.VERSION_NAME, bold = true)
            LabelValue("Paquete", BuildConfig.APPLICATION_ID)
            LabelValue("Moneda", "Dólar de los Estados Unidos (USD)")
            LabelValue("Zona horaria de visualización", "América / El Salvador")
            LabelValue("Funcionamiento", "100 % local y sin conexión a Internet")
            LabelValue("Protocolo de sincronización", "Versión ${Constants.SYNC_PROTOCOL_VERSION} · puerto TCP ${Constants.SYNC_PORT}")
            DividerSpaced()
            Text(
                "Aplicación de control financiero interno para iglesias: fondos, entradas, salidas, comprobantes, reportes y trazabilidad de cambios. " +
                    "No requiere Internet ni servicios en la nube para funcionar.",
                style = MaterialTheme.typography.bodySmall,
                color = Muted
            )
        }

        SectionTitle("Cómo protege la información")
        AppCard {
            Bullet("Los datos viven en una base SQLite privada de la aplicación en este dispositivo; no se envían a servidores externos.")
            Bullet("Las contraseñas se almacenan con hash PBKDF2 y sal aleatoria; nunca en texto plano. El PIN también se almacena con hash.")
            Bullet("Las imágenes de comprobantes se cifran con AES-256-GCM usando una clave del almacén seguro de Android (Android Keystore).")
            Bullet("Los respaldos se cifran con AES-256-GCM usando una clave derivada de la frase de respaldo (PBKDF2-HMAC-SHA256, 200 000 iteraciones).")
            Bullet("La sincronización local viaja cifrada con AES-256-GCM; la clave se deriva del código de 6 dígitos y una sal aleatoria por sesión, y el código nunca se transmite.")
            Bullet("Tras ${Constants.MAX_LOGIN_ATTEMPTS} intentos fallidos la cuenta se bloquea ${Constants.LOCKOUT_MILLIS / 60_000} minutos. La sesión se bloquea tras ${Constants.SESSION_TIMEOUT_MILLIS / 60_000} minutos en segundo plano.")
            Bullet("Los permisos se validan en la lógica de negocio (dominio), no solo en la interfaz.")
            DividerSpaced()
            Text(
                "Límite conocido: la base de datos principal no está cifrada a nivel de archivo; se apoya en el aislamiento (sandbox) de Android. " +
                    "En un dispositivo con root o comprometido, un atacante podría leer la base. Los respaldos y comprobantes sí están cifrados de forma individual.",
                style = MaterialTheme.typography.bodySmall,
                color = Muted
            )
        }

        SectionTitle("Trazabilidad y control interno")
        AppCard {
            Bullet("Los movimientos confirmados no se borran silenciosamente. Una corrección conserva el original como Corregido y crea un reemplazo enlazado, con usuario, fecha, motivo y valores anteriores y posteriores.")
            Bullet("Una anulación deja el movimiento visible como Anulado; nunca desaparece del historial.")
            Bullet("Los egresos mayores al saldo disponible del fondo requieren autorización especial de un administrador general con justificación.")
            Bullet("Los saldos se calculan dinámicamente a partir del saldo inicial del fondo y de los movimientos confirmados; no se almacena un saldo editable.")
            Bullet("Cada acción relevante queda en la auditoría, que es de solo lectura desde la interfaz.")
            Bullet("La sincronización entre teléfonos nunca sobrescribe en silencio: los cambios simultáneos del mismo registro quedan como conflicto para revisión manual.")
            Bullet("Los movimientos usan numeración por dispositivo para evitar colisiones al sincronizar.")
        }

        SectionTitle("Nota legal y alcance")
        InfoBanner(ReportBuilder.LEGAL_NOTE)
        AppCard {
            Text(
                "Puntos de la normativa salvadoreña a validar con contador o abogado tributario",
                style = MaterialTheme.typography.titleSmall,
                color = Navy,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                "Esta lista es orientativa y no constituye asesoría legal ni tributaria. La aplicación no afirma cumplir ni sustituir obligaciones legales, contables o fiscales.",
                style = MaterialTheme.typography.bodySmall,
                color = Muted
            )
            DividerSpaced()
            Numbered(
                1,
                "Código Tributario",
                "Deberes formales de documentación, registro y conservación de información; plazos de conservación y obligación de emitir comprobantes cuando corresponda."
            )
            Numbered(
                2,
                "Ley de Impuesto sobre la Renta",
                "Tratamiento de iglesias y entidades religiosas: no asumir una exención general; revisar obligaciones de retención o informes si realizan actividades económicas."
            )
            Numbered(
                3,
                "Libros contables",
                "Determinar si la entidad está obligada a contabilidad formal y qué libros debe llevar. Los reportes de la aplicación son libros de control interno, no libros legalizados."
            )
            Numbered(
                4,
                "Documentos tributarios",
                "La aplicación guarda número de comprobante y foto, pero no genera DTE ni CCF. Validar si la iglesia debe emitir documentos tributarios y cómo integrarlos."
            )
            Numbered(
                5,
                "Protección de datos personales",
                "Aplicar minimización, control de acceso y resguardo de la información de miembros, proveedores y personas que aparecen en comprobantes; conservar los respaldos cifrados."
            )
        }

        SectionTitle("Preguntas para su contador o abogado")
        AppCard {
            Bullet("¿La iglesia está inscrita como entidad religiosa y bajo qué régimen fiscal?")
            Bullet("¿La iglesia debe emitir comprobantes tributarios (CCF/DTE) por sus operaciones?")
            Bullet("¿Está obligada a llevar contabilidad formal y a legalizar libros?")
            Bullet("¿Qué plazo de conservación de registros y comprobantes le aplica?")
            Bullet("¿Cómo deben tratarse contablemente los aportes de miembros y el uso de los fondos?")
        }

        SectionTitle("Funciones de la aplicación")
        AppCard {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Incluye", style = MaterialTheme.typography.labelMedium, color = Navy)
                    Bullet("Multi-iglesia con aislamiento estricto de datos")
                    Bullet("Roles y permisos configurables")
                    Bullet("Departamentos, fondos, categorías y períodos")
                    Bullet("Entradas (ofrendas y donaciones), salidas (insumos y compras) y correcciones")
                    Bullet("Comprobantes fotográficos cifrados")
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("También", style = MaterialTheme.typography.labelMedium, color = Navy)
                    Bullet("Reportes por departamento, generales y por encargado")
                    Bullet("Exportación real a PDF, Excel (.xlsx) y CSV")
                    Bullet("Sincronización local cifrada por Wi-Fi")
                    Bullet("Respaldos cifrados y restauración validada")
                    Bullet("Auditoría de acciones y cambios")
                }
            }
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("•", style = MaterialTheme.typography.bodySmall, color = Navy)
        Text(text, style = MaterialTheme.typography.bodySmall, color = Muted)
    }
}

@Composable
private fun Numbered(number: Int, title: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$number.", style = MaterialTheme.typography.bodySmall, color = Navy, fontWeight = FontWeight.Bold)
        Column {
            Text(title, style = MaterialTheme.typography.bodySmall, color = Navy, fontWeight = FontWeight.SemiBold)
            Text(text, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
}
