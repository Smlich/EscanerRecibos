package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ClientRecord
import com.example.data.MonthUtils
import com.example.data.Receipt
import com.example.data.ReceiptStatus
import com.example.viewmodel.DashboardData

private enum class ClientSortMode { ROUTE, ZONE, PENDING_FIRST, ALPHA }

private enum class MonthClientStatus { COLLECTED, TO_RETURN, PENDING }

@Composable
fun ClientsScreen(
    data: DashboardData,
    isSaving: Boolean,
    onCreateReceiptForClient: (ClientRecord) -> Unit,
    onSaveClient: (
        existingId: String?,
        name: String,
        address: String,
        zone: String,
        phone: String,
        routeOrder: Int,
        preferredDay: String,
        notes: String,
        onSuccess: () -> Unit
    ) -> Unit,
    onDeleteClient: (ClientRecord) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(ClientSortMode.ROUTE) }
    var editingClient by remember { mutableStateOf<ClientRecord?>(null) }
    var showNewClientDialog by remember { mutableStateOf(false) }
    var clientToDelete by remember { mutableStateOf<ClientRecord?>(null) }

    // Map each client to their status in the currently selected month
    val monthStatusByClientId = remember(data.clients, data.receipts) {
        val byClientId = mutableMapOf<String, MutableList<Receipt>>()
        val byNormalizedName = mutableMapOf<String, MutableList<Receipt>>()
        for (r in data.receipts) {
            if (r.clientId.isNotBlank()) {
                byClientId.getOrPut(r.clientId) { mutableListOf() }.add(r)
            }
            val norm = MonthUtils.normalizeName(r.clientName)
            byNormalizedName.getOrPut(norm) { mutableListOf() }.add(r)
        }
        data.clients.associate { client ->
            val matched = byClientId[client.id].orEmpty() +
                byNormalizedName[client.normalizedName].orEmpty()
            val status = when {
                matched.any { it.parsedStatus() == ReceiptStatus.COLLECTED } -> MonthClientStatus.COLLECTED
                matched.any { it.parsedStatus() == ReceiptStatus.TO_RETURN } -> MonthClientStatus.TO_RETURN
                else -> MonthClientStatus.PENDING
            }
            client.id to status
        }
    }

    val collectedClientsCount = monthStatusByClientId.values.count { it == MonthClientStatus.COLLECTED }
    val pendingClientsCount = monthStatusByClientId.values.count { it == MonthClientStatus.PENDING }

    val displayedClients = remember(data.clients, searchQuery, sortMode, monthStatusByClientId) {
        val q = MonthUtils.normalizeName(searchQuery)
        val filtered = if (q.isEmpty()) {
            data.clients
        } else {
            data.clients.filter { client ->
                client.normalizedName.contains(q) ||
                    client.zone.lowercase().contains(q) ||
                    client.address.lowercase().contains(q) ||
                    client.notes.lowercase().contains(q)
            }
        }
        when (sortMode) {
            ClientSortMode.ROUTE -> filtered.sortedWith(
                compareBy<ClientRecord> { if (it.routeOrder <= 0L) Long.MAX_VALUE else it.routeOrder }
                    .thenBy { it.normalizedName }
            )
            ClientSortMode.ZONE -> filtered.sortedWith(
                compareBy<ClientRecord> { it.zone.ifBlank { "zzzz" }.lowercase() }
                    .thenBy { if (it.routeOrder <= 0L) Long.MAX_VALUE else it.routeOrder }
                    .thenBy { it.normalizedName }
            )
            ClientSortMode.PENDING_FIRST -> filtered.sortedWith(
                compareBy<ClientRecord> {
                    when (monthStatusByClientId[it.id] ?: MonthClientStatus.PENDING) {
                        MonthClientStatus.PENDING -> 0
                        MonthClientStatus.TO_RETURN -> 1
                        MonthClientStatus.COLLECTED -> 2
                    }
                }.thenBy { if (it.routeOrder <= 0L) Long.MAX_VALUE else it.routeOrder }
                    .thenBy { it.normalizedName }
            )
            ClientSortMode.ALPHA -> filtered.sortedBy { it.normalizedName }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Monthly Client Directory Overview Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Base de clientes",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${data.clients.size} guardados • ${MonthUtils.formatMonthDisplay(data.monthKey)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = { showNewClientDialog = true },
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("add_client_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Nuevo", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    if (data.clients.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "$collectedClientsCount cobrado(s)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp)
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "$pendingClientsCount pendiente(s)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Large Search Field
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it.take(80) },
                placeholder = { Text(stringResource(R.string.clients_search_hint)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp)
                    )
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clients_search_input")
            )
        }

        // Big Sort Buttons
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SortPill(
                    label = stringResource(R.string.clients_sort_route),
                    selected = sortMode == ClientSortMode.ROUTE,
                    onClick = { sortMode = ClientSortMode.ROUTE }
                )
                SortPill(
                    label = stringResource(R.string.clients_sort_pending),
                    selected = sortMode == ClientSortMode.PENDING_FIRST,
                    onClick = { sortMode = ClientSortMode.PENDING_FIRST }
                )
                SortPill(
                    label = stringResource(R.string.clients_sort_zone),
                    selected = sortMode == ClientSortMode.ZONE,
                    onClick = { sortMode = ClientSortMode.ZONE }
                )
                SortPill(
                    label = stringResource(R.string.clients_sort_name),
                    selected = sortMode == ClientSortMode.ALPHA,
                    onClick = { sortMode = ClientSortMode.ALPHA }
                )
            }
        }

        if (displayedClients.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            text = if (data.clients.isEmpty()) {
                                stringResource(R.string.empty_clients_title)
                            } else {
                                "No encontramos clientes con esa búsqueda"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.empty_clients_body),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(displayedClients, key = { it.id }) { client ->
                val monthStatus = monthStatusByClientId[client.id] ?: MonthClientStatus.PENDING
                ClientCard(
                    client = client,
                    monthStatus = monthStatus,
                    onCollectForClient = { onCreateReceiptForClient(client) },
                    onEditClient = { editingClient = client },
                    onDeleteRequest = { clientToDelete = client }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }

    if (showNewClientDialog || editingClient != null) {
        val nextSuggestedOrder = remember(data.clients) {
            ((data.clients.maxOfOrNull { it.routeOrder } ?: 0L) + 1L).toInt().coerceAtMost(10000)
        }
        ClientEditDialog(
            initialClient = editingClient,
            suggestedRouteOrder = nextSuggestedOrder,
            isSaving = isSaving,
            onDismiss = {
                showNewClientDialog = false
                editingClient = null
            },
            onSave = { name, address, zone, phone, routeOrder, preferredDay, notes ->
                onSaveClient(
                    editingClient?.id,
                    name,
                    address,
                    zone,
                    phone,
                    routeOrder,
                    preferredDay,
                    notes
                ) {
                    showNewClientDialog = false
                    editingClient = null
                }
            }
        )
    }

    clientToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { clientToDelete = null },
            title = {
                Text(
                    text = "¿Eliminar cliente?",
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                Text(
                    text = "Se quitará a ${target.name} de tu base de clientes. Las boletas ya cargadas no se borran.",
                    style = MaterialTheme.typography.bodyLarge
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        clientToDelete = null
                        onDeleteClient(target)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.height(50.dp)
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { clientToDelete = null },
                    modifier = Modifier.height(50.dp)
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SortPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.5.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.height(48.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun ClientCard(
    client: ClientRecord,
    monthStatus: MonthClientStatus,
    onCollectForClient: () -> Unit,
    onEditClient: () -> Unit,
    onDeleteRequest: () -> Unit
) {
    val (statusLabel, statusIcon, statusBg, statusFg) = when (monthStatus) {
        MonthClientStatus.COLLECTED -> ClientStatusStyle(
            stringResource(R.string.client_paid_this_month),
            Icons.Rounded.CheckCircle,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        MonthClientStatus.TO_RETURN -> ClientStatusStyle(
            stringResource(R.string.client_returned_this_month),
            Icons.Rounded.Undo,
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
        MonthClientStatus.PENDING -> ClientStatusStyle(
            stringResource(R.string.client_pending_this_month),
            Icons.Rounded.Schedule,
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("client_card_${client.id}"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Route Order Badge
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (client.routeOrder > 0L) "#${client.routeOrder}" else "•",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = client.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (client.zone.isNotBlank()) {
                        Text(
                            text = "Zona: ${client.zone}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Monthly status pill
            Surface(
                color = statusBg,
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = null,
                        tint = statusFg,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = statusFg
                    )
                }
            }

            if (client.address.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = client.address,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (client.phone.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.Phone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = client.phone,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (client.preferredDay.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Horario sugerido: ${client.preferredDay}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (client.lastAmount > 0.0 || client.totalReceiptsCount > 0L) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Última boleta: ${MonthUtils.formatMoney(client.lastAmount)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${client.collectedCount} cobr. / ${client.returnedCount} dev.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (client.notes.isNotBlank()) {
                Text(
                    text = "Nota: ${client.notes}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onCollectForClient,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ReceiptLong,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Cargar boleta",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                OutlinedButton(
                    onClick = onEditClient,
                    modifier = Modifier.height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Editar cliente")
                }

                IconButton(
                    onClick = onDeleteRequest,
                    modifier = Modifier.size(50.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Eliminar cliente",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun ClientEditDialog(
    initialClient: ClientRecord?,
    suggestedRouteOrder: Int,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        address: String,
        zone: String,
        phone: String,
        routeOrder: Int,
        preferredDay: String,
        notes: String
    ) -> Unit
) {
    var name by remember { mutableStateOf(initialClient?.name.orEmpty()) }
    var address by remember { mutableStateOf(initialClient?.address.orEmpty()) }
    var zone by remember { mutableStateOf(initialClient?.zone.orEmpty()) }
    var phone by remember { mutableStateOf(initialClient?.phone.orEmpty()) }
    var routeOrderText by remember {
        mutableStateOf(
            (initialClient?.routeOrder?.toInt() ?: suggestedRouteOrder).toString()
        )
    }
    var preferredDay by remember { mutableStateOf(initialClient?.preferredDay.orEmpty()) }
    var notes by remember { mutableStateOf(initialClient?.notes.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialClient == null) "Nuevo cliente" else "Organizar cliente",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(120)
                        errorMsg = null
                    },
                    label = { Text(stringResource(R.string.field_client_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = routeOrderText,
                    onValueChange = { routeOrderText = it.filter { ch -> ch.isDigit() }.take(5) },
                    label = { Text(stringResource(R.string.field_route_order)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = zone,
                    onValueChange = { zone = it.take(80) },
                    label = { Text(stringResource(R.string.field_zone)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.take(200) },
                    label = { Text(stringResource(R.string.field_address)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.take(40) },
                    label = { Text(stringResource(R.string.field_phone)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = preferredDay,
                    onValueChange = { preferredDay = it.take(60) },
                    label = { Text(stringResource(R.string.field_preferred_day)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(300) },
                    label = { Text(stringResource(R.string.field_notes)) },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        errorMsg = "Escribí el nombre del cliente."
                    } else {
                        val order = routeOrderText.toIntOrNull()?.coerceIn(0, 10000) ?: 0
                        onSave(trimmed, address, zone, phone, order, preferredDay, notes)
                    }
                },
                modifier = Modifier.height(50.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(50.dp)
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

private data class ClientStatusStyle(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val bg: androidx.compose.ui.graphics.Color,
    val fg: androidx.compose.ui.graphics.Color
)
