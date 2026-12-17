package org.banana.project.navigation

import android.Manifest
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.core.screen.Screen
import org.banana.project.ui.components.MicrophoneAndStatus
import org.banana.project.ui.components.ParsedResultsTable
import org.banana.project.ui.components.ProductCatalogPickerSheet
import org.banana.project.ui.theme.LedgerMono
import org.banana.project.utils.AppLogger
import org.banana.project.utils.CurrencyFormatter
import org.banana.project.viewmodels.SaleCreationViewModel

class SaleCreationScreen : Screen {

    @Composable
    override fun Content() {
        val viewModel = hiltViewModel<SaleCreationViewModel>()
        val parsedItems by viewModel.parsedItems.collectAsStateWithLifecycle()
        val catalog by viewModel.catalog.collectAsStateWithLifecycle()
        val mergedKeys by viewModel.mergedItemKeys.collectAsStateWithLifecycle()
        val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
        val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
        val submitResult by viewModel.submitResult.collectAsStateWithLifecycle()

        val context = LocalContext.current
        val defaultMessage = "Mantén presionado el micrófono para hablar"
        var recognizedText by remember { mutableStateOf(defaultMessage) }
        var isRecording by remember { mutableStateOf(false) }
        var errorMessage by remember { mutableStateOf<String?>(null) }
        var hasPermission by remember { mutableStateOf(false) }
        var showConfirmDialog by remember { mutableStateOf(false) }
        var showManualCatalogSheet by remember { mutableStateOf(false) }
        var manualSearchQuery by remember { mutableStateOf("") }

        var speechRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
        val snackbarHostState = remember { SnackbarHostState() }

        LaunchedEffect(submitResult) {
            when (val result = submitResult) {
                is SaleCreationViewModel.SubmitResult.Success -> {
                    recognizedText = defaultMessage
                    snackbarHostState.showSnackbar(
                        message = "¡Venta registrada exitosamente!",
                        duration = SnackbarDuration.Short
                    )
                    viewModel.onEvent(SaleCreationViewModel.SaleCreationEvent.ClearSubmitResult)
                }
                is SaleCreationViewModel.SubmitResult.SavedOffline -> {
                    recognizedText = defaultMessage
                    snackbarHostState.showSnackbar(
                        message = "Venta guardada localmente; se sincronizará cuando haya conexión.",
                        duration = SnackbarDuration.Long
                    )
                    viewModel.onEvent(SaleCreationViewModel.SaleCreationEvent.ClearSubmitResult)
                }
                is SaleCreationViewModel.SubmitResult.Error -> {
                    snackbarHostState.showSnackbar(
                        message = result.message,
                        duration = SnackbarDuration.Long
                    )
                    viewModel.onEvent(SaleCreationViewModel.SaleCreationEvent.ClearSubmitResult)
                }
                null -> {}
            }
        }

        val permissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
            onResult = { isGranted ->
                hasPermission = isGranted
                if (!isGranted) {
                    errorMessage = "Se requiere permiso de micrófono para usar voz"
                }
            }
        )

        LaunchedEffect(Unit) {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }

        DisposableEffect(Unit) {
            val listener = object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    recognizedText = "Escuchando..."
                    errorMessage = null
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    errorMessage = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "No se entendió el audio, intenta de nuevo"
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No se detectó voz, intenta de nuevo"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Falta permiso de micrófono"
                        SpeechRecognizer.ERROR_NETWORK -> "Error de red en el reconocimiento"
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "Paquete de voz sin conexión no encontrado"
                        else -> "Error de reconocimiento: $error"
                    }
                    isRecording = false
                }
                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    if (!matches.isNullOrEmpty()) {
                        recognizedText = matches[0]
                        viewModel.onEvent(SaleCreationViewModel.SaleCreationEvent.ParseSpeech(matches.toList()))
                    }
                    isRecording = false
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    if (!matches.isNullOrEmpty()) {
                        recognizedText = matches[0]
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            }
            speechRecognizer = (if (SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }).apply {
                setRecognitionListener(listener)
            }

            onDispose {
                speechRecognizer?.destroy()
            }
        }

        val speechIntent = remember {
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "es-ES")
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            }
        }

        // Manual product addition catalog sheet (fallback for noisy POS conditions)
        if (showManualCatalogSheet) {
            ProductCatalogPickerSheet(
                title = "Agregar producto manualmente",
                subtitle = "Toca un producto del catálogo para sumarlo a la venta",
                query = manualSearchQuery,
                onQueryChange = { manualSearchQuery = it },
                availableProducts = catalog,
                onProductPicked = { product ->
                    viewModel.onEvent(SaleCreationViewModel.SaleCreationEvent.AddManualProduct(product))
                    showManualCatalogSheet = false
                },
                onDismiss = { showManualCatalogSheet = false }
            )
        }

        // Sale payment & confirmation dialog
        if (showConfirmDialog) {
            val totalAmount = parsedItems.sumOf {
                (it.matchedProduct?.sellPrice ?: 0.0) * it.quantity
            }
            val itemCount = parsedItems.size
            val totalUnits = parsedItems.sumOf { it.quantity }
            val hasUnmatched = viewModel.hasUnmatchedItems
            var selectedPaymentMethod by remember { mutableStateOf("Cash") }

            AlertDialog(
                onDismissRequest = { showConfirmDialog = false },
                icon = {
                    Icon(
                        imageVector = if (hasUnmatched) Icons.Default.Warning else Icons.Default.ShoppingCart,
                        contentDescription = null,
                        tint = if (hasUnmatched) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                },
                title = {
                    Text(
                        if (hasUnmatched) "No se puede registrar" else "Confirmar venta",
                        fontWeight = FontWeight.Black
                    )
                },
                text = {
                    if (hasUnmatched) {
                        Column {
                            Text("Hay productos sin identificar en la lista. Vincúlalos tocándolos en la tabla o elimínalos antes de registrar la venta:")
                            Spacer(modifier = Modifier.height(8.dp))
                            viewModel.unmatchedItemNames.forEach { name ->
                                Text(
                                    "• $name",
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else {
                        Column {
                            Text("¿Deseas confirmar y registrar esta venta?")
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                "$itemCount ${if (itemCount == 1) "producto" else "productos"} ($totalUnits unds)",
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Total: ${CurrencyFormatter.formatCop(totalAmount)}",
                                fontFamily = LedgerMono,
                                fontWeight = FontWeight.Black,
                                fontSize = 22.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                "Método de pago",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    "Efectivo" to "Cash",
                                    "Tarjeta" to "Card",
                                    "Transferencia" to "Transfer"
                                ).forEach { (label, value) ->
                                    FilterChip(
                                        selected = selectedPaymentMethod == value,
                                        onClick = { selectedPaymentMethod = value },
                                        label = { Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    if (!hasUnmatched) {
                        Button(
                            onClick = {
                                showConfirmDialog = false
                                viewModel.onEvent(SaleCreationViewModel.SaleCreationEvent.SubmitSale(selectedPaymentMethod))
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            )
                        ) {
                            Text("Confirmar Cobro", fontWeight = FontWeight.Bold)
                        }
                    }
                },
                dismissButton = {
                    OutlinedButton(onClick = { showConfirmDialog = false }) {
                        Text(if (hasUnmatched) "Entendido" else "Cancelar", fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        val onMicPressStart: () -> Unit = {
            AppLogger.d("Microphone button pressed")
            if (hasPermission) {
                try {
                    isRecording = true
                    errorMessage = null
                    speechRecognizer?.startListening(speechIntent)
                } catch (e: Exception) {
                    AppLogger.e("Error starting speech recognition", e)
                    errorMessage = "Error al iniciar micrófono: ${e.localizedMessage}"
                    isRecording = false
                }
            } else {
                errorMessage = "Concede permiso de micrófono primero"
            }
        }

        val onMicPressEnd: () -> Unit = {
            AppLogger.d("Microphone button released")
            if (isRecording) {
                try {
                    isRecording = false
                    speechRecognizer?.stopListening()
                } catch (e: Exception) {
                    AppLogger.e("Error stopping speech recognition", e)
                    errorMessage = "Error al detener micrófono: ${e.localizedMessage}"
                }
            }
        }

        val configuration = LocalConfiguration.current
        val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }
        ) { paddingValues ->
            if (isLandscape) {
                // Optimized 33% Voice / 67% Full-Height Ticket POS Grid for 1280x800 (16:10) tablets
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left Zone (33%): Voice + Transcript + Deshacer / + Manual
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .weight(0.33f)
                            .fillMaxHeight()
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.Black.copy(alpha = 0.14f))
                            .border(
                                width = 1.5.dp,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(20.dp)
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        MicrophoneAndStatus(
                            isRecording = isRecording,
                            hasPermission = hasPermission,
                            recognizedText = recognizedText,
                            errorMessage = errorMessage,
                            onPressStart = onMicPressStart,
                            onPressEnd = onMicPressEnd,
                            canUndo = canUndo,
                            onUndoClick = {
                                viewModel.onEvent(SaleCreationViewModel.SaleCreationEvent.UndoLastChange)
                            },
                            onManualAddClick = {
                                manualSearchQuery = ""
                                showManualCatalogSheet = true
                            },
                            fillHeight = true
                        )
                    }

                    // Right Zone (67%): Always-visible, full-height order ticket with docked footer
                    Box(
                        modifier = Modifier
                            .weight(0.67f)
                            .fillMaxHeight()
                    ) {
                        ParsedResultsTable(
                            items = parsedItems,
                            availableProducts = catalog,
                            onItemRemoved = {
                                viewModel.onEvent(SaleCreationViewModel.SaleCreationEvent.RemoveItem(it))
                            },
                            onQuantityChanged = { item, newQty ->
                                viewModel.onEvent(SaleCreationViewModel.SaleCreationEvent.UpdateItemQuantity(item, newQty))
                            },
                            onProductSelected = { item, product ->
                                viewModel.onEvent(SaleCreationViewModel.SaleCreationEvent.SelectProduct(item, product))
                            },
                            onProductMatchCleared = { item ->
                                viewModel.onEvent(SaleCreationViewModel.SaleCreationEvent.ClearProductMatch(item))
                            },
                            onClearAllConfirmed = {
                                recognizedText = defaultMessage
                                viewModel.onEvent(SaleCreationViewModel.SaleCreationEvent.ClearItems)
                            },
                            onSubmitClick = { showConfirmDialog = true },
                            isSubmitting = isSubmitting,
                            mergedItemKeys = mergedKeys,
                            onMergedAnimationComplete = {
                                viewModel.onEvent(SaleCreationViewModel.SaleCreationEvent.ClearMergedKeys)
                            }
                        )
                    }
                }
            } else {
                // Portrait phone/tablet fallback
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(top = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MicrophoneAndStatus(
                        isRecording = isRecording,
                        hasPermission = hasPermission,
                        recognizedText = recognizedText,
                        errorMessage = errorMessage,
                        onPressStart = onMicPressStart,
                        onPressEnd = onMicPressEnd,
                        canUndo = canUndo,
                        onUndoClick = {
                            viewModel.onEvent(SaleCreationViewModel.SaleCreationEvent.UndoLastChange)
                        },
                        onManualAddClick = {
                            manualSearchQuery = ""
                            showManualCatalogSheet = true
                        },
                        compactMode = true
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        ParsedResultsTable(
                            items = parsedItems,
                            availableProducts = catalog,
                            onItemRemoved = {
                                viewModel.onEvent(SaleCreationViewModel.SaleCreationEvent.RemoveItem(it))
                            },
                            onQuantityChanged = { item, newQty ->
                                viewModel.onEvent(SaleCreationViewModel.SaleCreationEvent.UpdateItemQuantity(item, newQty))
                            },
                            onProductSelected = { item, product ->
                                viewModel.onEvent(SaleCreationViewModel.SaleCreationEvent.SelectProduct(item, product))
                            },
                            onProductMatchCleared = { item ->
                                viewModel.onEvent(SaleCreationViewModel.SaleCreationEvent.ClearProductMatch(item))
                            },
                            onClearAllConfirmed = {
                                recognizedText = defaultMessage
                                viewModel.onEvent(SaleCreationViewModel.SaleCreationEvent.ClearItems)
                            },
                            onSubmitClick = { showConfirmDialog = true },
                            isSubmitting = isSubmitting,
                            mergedItemKeys = mergedKeys,
                            onMergedAnimationComplete = {
                                viewModel.onEvent(SaleCreationViewModel.SaleCreationEvent.ClearMergedKeys)
                            }
                        )
                    }
                }
            }
        }
    }
}
