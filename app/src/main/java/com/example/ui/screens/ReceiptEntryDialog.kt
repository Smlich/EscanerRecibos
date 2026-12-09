package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.ClientRecord
import com.example.data.MonthUtils
import com.example.data.MonthlyCalculation
import com.example.data.Receipt
import com.example.data.ReceiptStatus
import com.example.viewmodel.ScannerUiState
import java.io.File

private fun createTempReceiptPhotoUri(context: Context): Uri {
    val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
    val photoFile = File(dir, "boleta_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        photoFile
    )
}

@Composable
fun ReceiptEntryScreen(
    startInPhotoChooser: Boolean,
    editingReceipt: Receipt?,
    prefillClient: ClientRecord?,
    existingClients: List<ClientRecord>,
    scannerState: ScannerUiState,
    isSaving: Boolean,
    onScanUri: (Uri) -> Unit,
    onResetScanner: () -> Unit,
    onSaveNew: (
        clientName: String,
        amount: Double,
        status: ReceiptStatus,
        receiptNumber: String,
        address: String,
        zone: String,
        dueDate: String,
        notes: String,
        scannedByAi: Boolean,
        explicitClientId: String
    ) -> Unit,
    onUpdateExisting: (
        receiptId: String,
        clientName: String,
        amount: Double,
        status: ReceiptStatus,
        receiptNumber: String,
        address: String,
        zone: String,
        dueDate: String,
        notes: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler {
        onResetScanner()
        onDismiss()
    }

    val context = LocalContext.current
    var showPhotoChooser by remember {
        mutableStateOf(startInPhotoChooser && editingReceipt == null && prefillClient == null)
    }
    var cameraPermissionMessage by remember { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    var clientName by remember {
        mutableStateOf(editingReceipt?.clientName ?: prefillClient?.name.orEmpty())
    }
    var amountText by remember {
        mutableStateOf(
            when {
                editingReceipt != null && editingReceipt.amount > 0.0 ->
                    editingReceipt.amount.toString()
                prefillClient != null && prefillClient.lastAmount > 0.0 ->
                    prefillClient.lastAmount.toString()
                else -> ""
            }
        )
    }
    var receiptNumber by remember { mutableStateOf(editingReceipt?.receiptNumber.orEmpty()) }
    var address by remember {
        mutableStateOf(editingReceipt?.clientAddress ?: prefillClient?.address.orEmpty())
    }
    var zone by remember {
        mutableStateOf(editingReceipt?.clientZone ?: prefillClient?.zone.orEmpty())
    }
    var dueDate by remember { mutableStateOf(editingReceipt?.dueDateText.orEmpty()) }
    var notes by remember { mutableStateOf(editingReceipt?.notes.orEmpty()) }
    var status by remember {
        mutableStateOf(editingReceipt?.parsedStatus() ?: ReceiptStatus.COLLECTED)
    }
    var scannedByAi by remember { mutableStateOf(editingReceipt?.scannedByAi ?: false) }
    var explicitClientId by remember {
        mutableStateOf(editingReceipt?.clientId ?: prefillClient?.id.orEmpty())
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    // Populate form automatically when AI finishes reading a receipt photo
    LaunchedEffect(scannerState) {
        if (scannerState is ScannerUiState.Scanned) {
            val ext = scannerState.extracted
            if (ext.clientName.isNotBlank()) clientName = ext.clientName
            if (ext.amount > 0.0) amountText = ext.amount.toString()
            if (ext.receiptNumber.isNotBlank()) receiptNumber = ext.receiptNumber
            if (ext.address.isNotBlank()) address = ext.address
            if (ext.zone.isNotBlank()) zone = ext.zone
            if (ext.dueDateText.isNotBlank()) dueDate = ext.dueDateText
            if (ext.notes.isNotBlank()) notes = ext.notes
            scannedByAi = true
            showPhotoChooser = false
        } else if (scannerState is ScannerUiState.Error) {
            showPhotoChooser = false
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            showPhotoChooser = false
            onScanUri(uri)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraPermissionMessage = null
            val uri = createTempReceiptPhotoUri(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
            cameraPermissionMessage = context.getString(R.string.scanner_camera_permission_denied)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            showPhotoChooser = false
            onScanUri(uri)
        }
    }

    fun launchCameraFlow() {
        val hasCamera = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCamera) {
            cameraPermissionMessage = null
            val uri = createTempReceiptPhotoUri(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            // Simple clear top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        onResetScanner()
                        onDismiss()
                    },
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("close_receipt_entry_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (editingReceipt != null) {
                        "Editar boleta"
                    } else {
                        stringResource(R.string.scanner_title)
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // STEP 1: PHOTO SOURCE CHOOSER (Big Simple Buttons)
                    if (showPhotoChooser && scannerState is ScannerUiState.Idle) {
                        Text(
                            text = "¿Cómo querés cargar la boleta?",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Sacá una foto clara sobre una mesa con buena luz y la app leerá los datos por vos.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (cameraPermissionMessage != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = cameraPermissionMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }

                        Button(
                            onClick = { launchCameraFlow() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(78.dp)
                                .testTag("take_photo_camera_button"),
                            shape = RoundedCornerShape(22.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                modifier = Modifier.size(34.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = stringResource(R.string.scanner_take_photo),
                                style = MaterialTheme.typography.titleLarge
                            )
                        }

                        FilledTonalButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(68.dp)
                                .testTag("pick_photo_gallery_button"),
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.scanner_pick_photo),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        OutlinedButton(
                            onClick = { showPhotoChooser = false },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp)
                                .testTag("switch_to_manual_button"),
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.scanner_manual_only),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    } else if (scannerState is ScannerUiState.Analyzing) {
                        // STEP 2: AI ANALYZING PHOTO
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                scannerState.previewBitmap?.let { bmp ->
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Vista previa de boleta",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(200.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                    )
                                }
                                CircularProgressIndicator(
                                    modifier = Modifier.size(54.dp),
                                    strokeWidth = 5.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.scanner_reading),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.scanner_reading_hint),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        // STEP 3: REVIEW / MANUAL FORM
                        val previewBitmap = when (scannerState) {
                            is ScannerUiState.Scanned -> scannerState.previewBitmap
                            is ScannerUiState.Error -> scannerState.previewBitmap
                            else -> null
                        }

                        if (previewBitmap != null) {
                            Image(
                                bitmap = previewBitmap.asImageBitmap(),
                                contentDescription = "Foto de la boleta escaneada",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(18.dp))
                            )
                        }

                        if (scannerState is ScannerUiState.Scanned) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "Datos leídos de la foto. Revisá que estén bien y tocá Guardar.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        } else if (scannerState is ScannerUiState.Error) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = scannerState.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(onClick = { launchCameraFlow() }) {
                                            Text("Sacar otra foto")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                photoPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            }
                                        ) {
                                            Text("Otra imagen")
                                        }
                                    }
                                }
                            }
                        } else if (editingReceipt == null) {
                            // Quick shortcut to photograph if user came via manual button
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { launchCameraFlow() },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                ) {
                                    Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Sacar foto")
                                }
                                OutlinedButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                ) {
                                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Galería")
                                }
                            }
                        }

                        // BIG TWO-BUTTON STATUS SELECTOR: COBRADA vs PARA DEVOLVER
                        Text(
                            text = "Estado de esta boleta",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StatusChoiceCard(
                                label = stringResource(R.string.status_collected),
                                selected = status == ReceiptStatus.COLLECTED,
                                icon = Icons.Rounded.CheckCircle,
                                selectedBg = MaterialTheme.colorScheme.primary,
                                selectedContent = MaterialTheme.colorScheme.onPrimary,
                                onClick = { status = ReceiptStatus.COLLECTED },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("status_collected_choice")
                            )
                            StatusChoiceCard(
                                label = stringResource(R.string.status_to_return),
                                selected = status == ReceiptStatus.TO_RETURN,
                                icon = Icons.Rounded.Undo,
                                selectedBg = MaterialTheme.colorScheme.error,
                                selectedContent = MaterialTheme.colorScheme.onError,
                                onClick = { status = ReceiptStatus.TO_RETURN },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("status_return_choice")
                            )
                        }

                        // CLIENT NAME + SUGGESTIONS FROM EXISTING DATABASE
                        OutlinedTextField(
                            value = clientName,
                            onValueChange = {
                                clientName = it.take(120)
                                explicitClientId = ""
                                validationError = null
                            },
                            label = { Text(stringResource(R.string.field_client_name)) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.titleMedium,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("receipt_client_name_input")
                        )

                        // Quick existing client suggestions when typing
                        val matchingClients = remember(clientName, existingClients) {
                            val q = MonthUtils.normalizeName(clientName)
                            if (q.length < 2) emptyList()
                            else existingClients
                                .filter { it.normalizedName.contains(q) && it.normalizedName != q }
                                .take(4)
                        }
                        if (matchingClients.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                matchingClients.forEach { suggested ->
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            clientName = suggested.name
                                            explicitClientId = suggested.id
                                            if (address.isBlank()) address = suggested.address
                                            if (zone.isBlank()) zone = suggested.zone
                                        },
                                        label = {
                                            Text(
                                                text = suggested.name,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        // AMOUNT INPUT + LIVE 18% PREVIEW
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = {
                                amountText = it.take(20)
                                validationError = null
                            },
                            label = { Text(stringResource(R.string.field_amount)) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.headlineSmall,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("receipt_amount_input")
                        )

                        val parsedPreview = MonthUtils.parseUserAmount(amountText)
                        if (parsedPreview != null && parsedPreview > 0.0 && status == ReceiptStatus.COLLECTED) {
                            val comm = MonthlyCalculation.round2(parsedPreview * 0.18)
                            val diff = MonthlyCalculation.round2(parsedPreview - comm)
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Tu 18%: ${MonthUtils.formatMoney(comm)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "A rendir: ${MonthUtils.formatMoney(diff)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }

                        // OPTIONAL FIELDS
                        OutlinedTextField(
                            value = receiptNumber,
                            onValueChange = { receiptNumber = it.take(60) },
                            label = { Text(stringResource(R.string.field_receipt_number)) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it.take(200) },
                            label = { Text(stringResource(R.string.field_address)) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = zone,
                                onValueChange = { zone = it.take(80) },
                                label = { Text(stringResource(R.string.field_zone)) },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = dueDate,
                                onValueChange = { dueDate = it.take(40) },
                                label = { Text(stringResource(R.string.field_due_date)) },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it.take(300) },
                            label = { Text(stringResource(R.string.field_notes)) },
                            minLines = 2,
                            maxLines = 3,
                            textStyle = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (validationError != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = validationError.orEmpty(),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }

                        // GIANT SAVE BUTTON
                        Button(
                            onClick = {
                                val trimmedName = clientName.trim()
                                val parsedAmount = MonthUtils.parseUserAmount(amountText)
                                when {
                                    trimmedName.isEmpty() -> {
                                        validationError = "Por favor escribí el nombre del cliente."
                                    }
                                    parsedAmount == null -> {
                                        validationError = "Por favor ingresá un monto válido (por ejemplo: 12500)."
                                    }
                                    else -> {
                                        validationError = null
                                        if (editingReceipt != null) {
                                            onUpdateExisting(
                                                editingReceipt.id,
                                                trimmedName,
                                                parsedAmount,
                                                status,
                                                receiptNumber,
                                                address,
                                                zone,
                                                dueDate,
                                                notes
                                            )
                                        } else {
                                            onSaveNew(
                                                trimmedName,
                                                parsedAmount,
                                                status,
                                                receiptNumber,
                                                address,
                                                zone,
                                                dueDate,
                                                notes,
                                                scannedByAi,
                                                explicitClientId
                                            )
                                        }
                                    }
                                }
                            },
                            enabled = !isSaving,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(68.dp)
                                .testTag("save_receipt_button"),
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(26.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 3.dp
                                )
                            } else {
                                Text(
                                    text = if (editingReceipt != null) {
                                        stringResource(R.string.action_update_receipt)
                                    } else {
                                        stringResource(R.string.action_save_receipt)
                                    },
                                    style = MaterialTheme.typography.titleLarge
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusChoiceCard(
    label: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selectedBg: androidx.compose.ui.graphics.Color,
    selectedContent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(68.dp),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) selectedBg else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 0.dp else 1.5.dp,
            color = if (selected) selectedBg else MaterialTheme.colorScheme.outline
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) selectedContent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) selectedContent else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
