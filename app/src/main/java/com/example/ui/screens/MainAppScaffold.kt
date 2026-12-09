package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.auth.signOutUser
import com.example.data.ClientRecord
import com.example.data.Receipt
import com.example.viewmodel.CollectionViewModel
import com.example.viewmodel.UiState

private enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    SUMMARY(R.string.nav_summary, Icons.Rounded.Calculate, Icons.Outlined.Calculate, "nav_tab_summary"),
    RECEIPTS(R.string.nav_receipts, Icons.Rounded.ReceiptLong, Icons.Outlined.ReceiptLong, "nav_tab_receipts"),
    CLIENTS(R.string.nav_clients, Icons.Rounded.Groups, Icons.Outlined.Groups, "nav_tab_clients")
}

private data class EntryModalState(
    val startInPhotoChooser: Boolean = true,
    val editingReceipt: Receipt? = null,
    val prefillClient: ClientRecord? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScaffold(
    viewModel: CollectionViewModel,
    userDisplayName: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val dashboardState by viewModel.dashboardState.collectAsStateWithLifecycle()
    val scannerState by viewModel.scannerState.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.SUMMARY) }
    var entryModal by remember { mutableStateOf<EntryModalState?>(null) }
    var showSignOutDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short
            )
            viewModel.clearSnackbar()
        }
    }

    // Back button from secondary tabs returns smoothly to Summary
    BackHandler(enabled = entryModal == null && currentTab != AppTab.SUMMARY) {
        currentTab = AppTab.SUMMARY
    }

    // Full-screen Receipt Entry / Scanner modal when active
    val activeModal = entryModal
    if (activeModal != null) {
        val existingClients = (dashboardState as? UiState.Success)?.data?.clients.orEmpty()
        ReceiptEntryScreen(
            startInPhotoChooser = activeModal.startInPhotoChooser,
            editingReceipt = activeModal.editingReceipt,
            prefillClient = activeModal.prefillClient,
            existingClients = existingClients,
            scannerState = scannerState,
            isSaving = isSaving,
            onScanUri = { uri -> viewModel.scanReceiptFromUri(context, uri) },
            onResetScanner = { viewModel.resetScanner() },
            onSaveNew = { name, amount, status, number, addr, zone, due, notes, byAi, clientId ->
                viewModel.addReceipt(
                    clientName = name,
                    amount = amount,
                    status = status,
                    receiptNumber = number,
                    clientAddress = addr,
                    clientZone = zone,
                    dueDateText = due,
                    notes = notes,
                    scannedByAi = byAi,
                    explicitClientId = clientId,
                    onSuccess = { entryModal = null }
                )
            },
            onUpdateExisting = { recId, name, amount, status, number, addr, zone, due, notes ->
                viewModel.updateReceipt(
                    receiptId = recId,
                    clientName = name,
                    amount = amount,
                    status = status,
                    receiptNumber = number,
                    clientAddress = addr,
                    clientZone = zone,
                    dueDateText = due,
                    notes = notes,
                    onSuccess = { entryModal = null }
                )
            },
            onDismiss = {
                viewModel.resetScanner()
                entryModal = null
            }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (!userDisplayName.isNullOrBlank()) {
                                Text(
                                    text = "Hola, $userDisplayName",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showSignOutDialog = true },
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = stringResource(R.string.action_sign_out),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        shape = RoundedCornerShape(16.dp),
                        containerColor = MaterialTheme.colorScheme.onSurface,
                        contentColor = MaterialTheme.colorScheme.surface
                    )
                }
            },
            floatingActionButton = {
                if (currentTab == AppTab.RECEIPTS) {
                    ExtendedFloatingActionButton(
                        onClick = { entryModal = EntryModalState(startInPhotoChooser = true) },
                        icon = { Icon(Icons.Rounded.CameraAlt, contentDescription = null) },
                        text = {
                            Text(
                                text = "Foto boleta",
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_scan_receipt")
                    )
                }
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                modifier = Modifier.testTag(tab.testTag),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                        modifier = Modifier.size(28.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                modifier = Modifier.testTag(tab.testTag),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                        modifier = Modifier.size(28.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxSize()
                    ) {
                        when (val state = dashboardState) {
                            is UiState.Loading -> {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(52.dp),
                                        strokeWidth = 5.dp
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        text = "Cargando tus boletas y clientes…",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            is UiState.Error -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.errorContainer,
                                        shape = RoundedCornerShape(20.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(24.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = "Ocurrió un problema",
                                                style = MaterialTheme.typography.headlineSmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                            Text(
                                                text = state.message,
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                            is UiState.Success -> {
                                when (currentTab) {
                                    AppTab.SUMMARY -> SummaryScreen(
                                        data = state.data,
                                        onPreviousMonth = { viewModel.previousMonth() },
                                        onNextMonth = { viewModel.nextMonth() },
                                        onOpenPhotoScanner = {
                                            viewModel.resetScanner()
                                            entryModal = EntryModalState(startInPhotoChooser = true)
                                        },
                                        onOpenManualEntry = {
                                            viewModel.resetScanner()
                                            entryModal = EntryModalState(startInPhotoChooser = false)
                                        },
                                        onSaveReceivedCount = { count ->
                                            viewModel.saveReceivedReceiptsCount(count)
                                        },
                                        onGoToReceipts = { currentTab = AppTab.RECEIPTS }
                                    )
                                    AppTab.RECEIPTS -> ReceiptsScreen(
                                        data = state.data,
                                        onPreviousMonth = { viewModel.previousMonth() },
                                        onNextMonth = { viewModel.nextMonth() },
                                        onOpenPhotoScanner = {
                                            viewModel.resetScanner()
                                            entryModal = EntryModalState(startInPhotoChooser = true)
                                        },
                                        onEditReceipt = { receipt ->
                                            viewModel.resetScanner()
                                            entryModal = EntryModalState(
                                                startInPhotoChooser = false,
                                                editingReceipt = receipt
                                            )
                                        },
                                        onToggleStatus = { receipt ->
                                            viewModel.toggleReceiptStatus(receipt)
                                        },
                                        onDeleteReceipt = { receipt ->
                                            viewModel.deleteReceipt(receipt)
                                        }
                                    )
                                    AppTab.CLIENTS -> ClientsScreen(
                                        data = state.data,
                                        isSaving = isSaving,
                                        onCreateReceiptForClient = { client ->
                                            viewModel.resetScanner()
                                            entryModal = EntryModalState(
                                                startInPhotoChooser = false,
                                                prefillClient = client
                                            )
                                        },
                                        onSaveClient = { id, name, addr, zone, phone, order, prefDay, notes, onDone ->
                                            viewModel.saveClientProfile(
                                                existingClientId = id,
                                                name = name,
                                                address = addr,
                                                zone = zone,
                                                phone = phone,
                                                routeOrder = order,
                                                preferredDay = prefDay,
                                                notes = notes,
                                                onSuccess = onDone
                                            )
                                        },
                                        onDeleteClient = { client ->
                                            viewModel.deleteClient(client)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.action_sign_out_confirm_title),
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.action_sign_out_confirm_body),
                    style = MaterialTheme.typography.bodyLarge
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        signOutUser(credentialManager, scope)
                    },
                    modifier = Modifier.height(50.dp)
                ) {
                    Text(stringResource(R.string.action_sign_out))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSignOutDialog = false },
                    modifier = Modifier.height(50.dp)
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
