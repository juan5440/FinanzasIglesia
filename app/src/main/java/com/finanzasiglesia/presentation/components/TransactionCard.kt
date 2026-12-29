package com.finanzasiglesia.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.finanzasiglesia.domain.model.Transaction
import com.finanzasiglesia.domain.model.TransactionStatus
import com.finanzasiglesia.presentation.theme.Green
import com.finanzasiglesia.presentation.theme.Ink
import com.finanzasiglesia.presentation.theme.Muted
import com.finanzasiglesia.presentation.theme.Red
import com.finanzasiglesia.util.DateUtils
import com.finanzasiglesia.util.Money

/** Fila reutilizable para mostrar un movimiento en listas. */
@Composable
fun TransactionRow(
    tx: Transaction,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    showDepartment: Boolean = true
) {
    AppCard(modifier = modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        tx.type.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            tx.status != TransactionStatus.CONFIRMADO -> Muted
                            tx.type.isIncome -> Green
                            else -> Red
                        }
                    )
                    StatusBadge(tx.status)
                    if (tx.receiptCount > 0) {
                        ChipBadge("${tx.receiptCount} comprobante(s)")
                    }
                }
                Text(
                    tx.description,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    buildString {
                        append(tx.movementNumber)
                        append(" · ")
                        append(DateUtils.formatDate(tx.date))
                        if (showDepartment) {
                            append(" · ")
                            append(tx.departmentName)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    buildString {
                        append(tx.fundName)
                        tx.categoryName?.let { append(" · $it") }
                        append(" · Responsable: ${tx.responsibleName}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (tx.type.isIncome) "+${Money.format(tx.amountCents)}" else "−${Money.format(tx.amountCents)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        tx.status != TransactionStatus.CONFIRMADO -> Muted
                        tx.type.isIncome -> Green
                        else -> Red
                    }
                )
                if (tx.replacesTransactionId != null) {
                    Text("Reemplazo", style = MaterialTheme.typography.labelSmall, color = Muted)
                }
                if (tx.type.isTransfer) {
                    Text("Transferencia", style = MaterialTheme.typography.labelSmall, color = Muted)
                }
            }
        }
    }
}

/** Color de texto para montos según tipo/estado. */
fun amountColor(tx: Transaction): Color = when {
    tx.status != TransactionStatus.CONFIRMADO -> Muted
    tx.type.isIncome -> Green
    else -> Red
}
