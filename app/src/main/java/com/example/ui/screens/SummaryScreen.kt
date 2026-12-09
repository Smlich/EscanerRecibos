package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MonthUtils
import com.example.data.MonthlyCalculation
import com.example.viewmodel.DashboardData
import kotlin.math.abs

@Composable
fun MonthSelectorBar(
    monthKey: String,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            FilledTonalIconButton(
                onClick = onPreviousMonth,
                modifier = Modifier
                    .size(52.dp)
                    .testTag("previous_month_button"),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Mes anterior",
                    modifier = Modifier.size(28.dp)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Mes seleccionado",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = MonthUtils.formatMonthDisplay(monthKey),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            FilledTonalIconButton(
                onClick = onNextMonth,
                modifier = Modifier
                    .size(52.dp)
                    .testTag("next_month_button"),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "Mes siguiente",
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
fun SummaryScreen(
    data: DashboardData,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onOpenPhotoScanner: () -> Unit,
    onOpenManualEntry: () -> Unit,
    onSaveReceivedCount: (Int) -> Unit,
    onGoToReceipts: () -> Unit
) {
    var showReceivedDialog by remember { mutableStateOf(false) }
    val calc = data.calculation

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        MonthSelectorBar(
            monthKey = data.monthKey,
            onPreviousMonth = onPreviousMonth,
            onNextMonth = onNextMonth
        )

        // GIANT PRIMARY CTA FOR PHOTOGRAPHING A RECEIPT
        Button(
            onClick = onOpenPhotoScanner,
            modifier = Modifier
                .fillMaxWidth()
                .height(76.dp)
                .testTag("scan_receipt_cta_button"),
            shape = RoundedCornerShape(22.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CameraAlt,
                contentDescription = null,
                modifier = Modifier.size(34.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = stringResource(R.string.cta_photo_receipt),
                style = MaterialTheme.typography.titleLarge
            )
        }

        // SECONDARY LARGE MANUAL ENTRY BUTTON
        OutlinedButton(
            onClick = onOpenManualEntry,
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .testTag("manual_receipt_button"),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            )
        ) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = null,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.cta_manual_receipt),
                style = MaterialTheme.typography.titleMedium
            )
        }

        // 18% COMMISSION & DIFFERENCE CALCULATION CARD
        CalculationCard(calc = calc)

        // RECEIPT RECONCILIATION / TALLY CARD
        BatchReconciliationCard(
            calc = calc,
            onEditReceivedCount = { showReceivedDialog = true },
            onViewReceipts = onGoToReceipts
        )

        Spacer(modifier = Modifier.height(12.dp))
    }

    if (showReceivedDialog) {
        ReceivedCountDialog(
            initialCount = calc.receivedCount,
            monthLabel = MonthUtils.formatMonthDisplay(data.monthKey),
            onDismiss = { showReceivedDialog = false },
            onConfirm = { newCount ->
                showReceivedDialog = false
                onSaveReceivedCount(newCount)
            }
        )
    }
}

@Composable
private fun CalculationCard(calc: MonthlyCalculation) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("monthly_calculation_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top emerald band for Total Collected
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.88f)
                            )
                        )
                    )
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.section_monthly_calc).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                    )
                    Text(
                        text = stringResource(R.string.label_total_collected),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(
                        text = MonthUtils.formatMoney(calc.totalCollected),
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("total_collected_value")
                    )
                }
            }

            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 18% Commission Row (Warm Amber Highlight)
                HighlightMoneyRow(
                    title = stringResource(R.string.label_commission_18),
                    subtitle = "Tu comisión por las boletas cobradas",
                    amountText = MonthUtils.formatMoney(calc.commissionAmount),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    valueTag = "commission_18_value"
                )

                // Difference to Company Row (82% Cobalt Highlight)
                HighlightMoneyRow(
                    title = stringResource(R.string.label_difference_company),
                    subtitle = "Total cobrado menos tu 18%",
                    amountText = MonthUtils.formatMoney(calc.differenceToCompany),
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    valueTag = "difference_82_value"
                )

                if (calc.toReturnCount > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.label_to_return_amount),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${calc.toReturnCount} boleta(s) no cobradas",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = MonthUtils.formatMoney(calc.toReturnAmount),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HighlightMoneyRow(
    title: String,
    subtitle: String,
    amountText: String,
    containerColor: Color,
    contentColor: Color,
    valueTag: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = containerColor,
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = contentColor
            )
            Text(
                text = amountText,
                style = MaterialTheme.typography.headlineLarge,
                color = contentColor,
                modifier = Modifier.testTag(valueTag)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun BatchReconciliationCard(
    calc: MonthlyCalculation,
    onEditReceivedCount: () -> Unit,
    onViewReceipts: () -> Unit
) {
    val (bannerColor, bannerTextColor, bannerIcon, bannerMessage) = when {
        calc.receivedCount == 0 -> Quadruple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurface,
            Icons.Rounded.Inventory2,
            "Indicá cuántas boletas te entregó la empresa este mes para controlar que no falte ninguna."
        )
        calc.isReconciled -> Quadruple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Rounded.CheckCircle,
            "¡Todo controlado! Las ${calc.receivedCount} boletas están cobradas o listas para devolver."
        )
        calc.hasExcess -> Quadruple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Rounded.Warning,
            "Hay ${abs(calc.remainingCount)} boleta(s) de más respecto a las ${calc.receivedCount} recibidas. Revisá la cantidad."
        )
        else -> Quadruple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            Icons.Rounded.FactCheck,
            "Faltan controlar ${calc.remainingCount} boleta(s) de las ${calc.receivedCount} que recibiste."
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("batch_reconciliation_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.FactCheck,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = stringResource(R.string.section_batch_control),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Status Banner
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = bannerColor,
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = bannerIcon,
                        contentDescription = null,
                        tint = bannerTextColor,
                        modifier = Modifier.size(30.dp)
                    )
                    Text(
                        text = bannerMessage,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = bannerTextColor
                    )
                }
            }

            // 2x2 Big Readable Counters
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CountTile(
                    label = stringResource(R.string.label_received_from_company),
                    value = calc.receivedCount.toString(),
                    bgColor = MaterialTheme.colorScheme.surfaceVariant,
                    textColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                CountTile(
                    label = if (calc.hasExcess) {
                        stringResource(R.string.label_extra_count)
                    } else {
                        stringResource(R.string.label_missing_count)
                    },
                    value = if (calc.receivedCount == 0) "-" else abs(calc.remainingCount).toString(),
                    bgColor = when {
                        calc.isReconciled -> MaterialTheme.colorScheme.primaryContainer
                        calc.hasExcess -> MaterialTheme.colorScheme.errorContainer
                        calc.receivedCount > 0 -> MaterialTheme.colorScheme.secondaryContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    textColor = when {
                        calc.isReconciled -> MaterialTheme.colorScheme.onPrimaryContainer
                        calc.hasExcess -> MaterialTheme.colorScheme.onErrorContainer
                        calc.receivedCount > 0 -> MaterialTheme.colorScheme.onSecondaryContainer
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CountTile(
                    label = stringResource(R.string.label_collected_count),
                    value = calc.collectedCount.toString(),
                    bgColor = MaterialTheme.colorScheme.primaryContainer,
                    textColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f)
                )
                CountTile(
                    label = stringResource(R.string.label_to_return_count),
                    value = calc.toReturnCount.toString(),
                    bgColor = MaterialTheme.colorScheme.errorContainer,
                    textColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f)
                )
            }

            FilledTonalButton(
                onClick = onEditReceivedCount,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .testTag("edit_received_count_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Inventory2,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (calc.receivedCount == 0) {
                        "Cargar boletas recibidas"
                    } else {
                        stringResource(R.string.action_edit_received) + " (${calc.receivedCount})"
                    },
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (calc.registeredCount > 0) {
                TextButton(
                    onClick = onViewReceipts,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("view_month_receipts_button")
                ) {
                    Text(
                        text = "Ver las ${calc.registeredCount} boletas cargadas →",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun CountTile(
    label: String,
    value: String,
    bgColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineLarge,
            color = textColor
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ReceivedCountDialog(
    initialCount: Int,
    monthLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var countText by remember { mutableStateOf(if (initialCount > 0) initialCount.toString() else "") }
    val currentVal = countText.toIntOrNull()?.coerceIn(0, 10000) ?: 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.dialog_received_title),
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = "¿Cuántas boletas te entregó la empresa para $monthLabel?",
                    style = MaterialTheme.typography.bodyLarge
                )

                OutlinedTextField(
                    value = countText,
                    onValueChange = { input ->
                        val digits = input.filter { it.isDigit() }.take(5)
                        countText = digits
                    },
                    label = { Text(stringResource(R.string.dialog_received_hint)) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.headlineMedium.copy(textAlign = TextAlign.Center),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("received_count_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { countText = (currentVal - 5).coerceAtLeast(0).toString() },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Text("-5", style = MaterialTheme.typography.titleMedium)
                    }
                    FilledTonalButton(
                        onClick = { countText = (currentVal - 1).coerceAtLeast(0).toString() },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Restar 1")
                    }
                    FilledTonalButton(
                        onClick = { countText = (currentVal + 1).coerceAtMost(10000).toString() },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Sumar 1")
                    }
                    FilledTonalButton(
                        onClick = { countText = (currentVal + 5).coerceAtMost(10000).toString() },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Text("+5", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(currentVal) },
                modifier = Modifier
                    .height(52.dp)
                    .testTag("confirm_received_count_button")
            ) {
                Text(stringResource(R.string.action_save), style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(52.dp)
            ) {
                Text(stringResource(R.string.action_cancel), style = MaterialTheme.typography.labelLarge)
            }
        }
    )
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)
