package org.banana.project.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.banana.project.model.ParsedSaleItem
import org.banana.project.model.Product
import org.banana.project.ui.theme.LedgerMono
import org.banana.project.ui.theme.muted
import org.banana.project.ui.theme.retroOutline
import org.banana.project.ui.theme.retroShadow
import org.banana.project.utils.CurrencyFormatter
import org.banana.project.utils.SpanishTextNormalizer
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParsedResultsTable(
    items: List<ParsedSaleItem>,
    availableProducts: List<Product> = emptyList(),
    onItemRemoved: (ParsedSaleItem) -> Unit = {},
    onQuantityChanged: (ParsedSaleItem, Int) -> Unit = { _, _ -> },
    onProductSelected: (ParsedSaleItem, Product) -> Unit = { _, _ -> },
    onProductMatchCleared: (ParsedSaleItem) -> Unit = {},
    onClearAllConfirmed: () -> Unit = {},
    onSubmitClick: () -> Unit = {},
    isSubmitting: Boolean = false,
    mergedItemKeys: Set<String> = emptySet(),
    onMergedAnimationComplete: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var editingItem by remember { mutableStateOf<ParsedSaleItem?>(null) }
    var tempQuantity by remember { mutableIntStateOf(0) }
    var itemPendingDeletion by remember { mutableStateOf<ParsedSaleItem?>(null) }
    var showClearAllConfirm by remember { mutableStateOf(false) }
    var pickerItem by remember { mutableStateOf<ParsedSaleItem?>(null) }
    var pickerQuery by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    val totalAmount = remember(items) {
        items.sumOf { (it.matchedProduct?.sellPrice ?: 0.0) * it.quantity }
    }
    val totalLines = items.size
    val totalUnits = remember(items) { items.sumOf { it.quantity } }
    val unmatchedCount = remember(items) { items.count { it.matchedProduct == null } }

    // Bottom Sheet for large quantity jumps (when tapping the quantity number directly)
    if (editingItem != null) {
        ModalBottomSheet(
            onDismissRequest = { editingItem = null },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp)
                    .padding(bottom = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = editingItem!!.matchedProduct?.name ?: editingItem!!.parsedName,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Modificar cantidad",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.muted
                )

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilledIconButton(
                        onClick = { if (tempQuantity > 1) tempQuantity-- },
                        modifier = Modifier.size(56.dp),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Disminuir",
                            modifier = Modifier.size(32.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    Text(
                        text = "$tempQuantity",
                        fontFamily = LedgerMono,
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(110.dp)
                    )

                    FilledIconButton(
                        onClick = { tempQuantity++ },
                        modifier = Modifier.size(56.dp),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Aumentar",
                            modifier = Modifier.size(32.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                sheetState.hide()
                                editingItem = null
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Cancelar", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            editingItem?.let { item ->
                                onQuantityChanged(item, tempQuantity)
                            }
                            scope.launch {
                                sheetState.hide()
                                editingItem = null
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text("Aceptar", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Confirmation popup for single-item removal (✕ button, swipe, or [−] at qty 1)
    val deletingSnapshot = itemPendingDeletion
    if (deletingSnapshot != null) {
        val displayName = deletingSnapshot.matchedProduct?.name ?: deletingSnapshot.parsedName
        val linePriceText = deletingSnapshot.matchedProduct?.sellPrice?.let {
            CurrencyFormatter.formatCop(it * deletingSnapshot.quantity)
        } ?: "Sin precio"

        AlertDialog(
            onDismissRequest = { itemPendingDeletion = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    text = "Eliminar producto",
                    fontWeight = FontWeight.Black
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("¿Deseas eliminar este producto de la venta actual?")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${deletingSnapshot.quantity} × $displayName",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = linePriceText,
                            fontFamily = LedgerMono,
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onItemRemoved(deletingSnapshot)
                        itemPendingDeletion = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text("Sí, eliminar", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { itemPendingDeletion = null }) {
                    Text("Cancelar", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Confirmation popup before clearing the entire list ("Limpiar")
    if (showClearAllConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    text = "¿Limpiar toda la venta?",
                    fontWeight = FontWeight.Black
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Se vaciará toda la lista actual y se eliminarán todos los productos registrados en pantalla:")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$totalLines ${if (totalLines == 1) "producto" else "productos"} ($totalUnits unds)",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = CurrencyFormatter.formatCop(totalAmount),
                            fontFamily = LedgerMono,
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearAllConfirm = false
                        onClearAllConfirmed()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text("Sí, limpiar todo", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showClearAllConfirm = false }) {
                    Text("Conservar lista", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Bottom Sheet for reassigning/matching a product on an existing row
    val pickerItemSnapshot = pickerItem
    if (pickerItemSnapshot != null) {
        ProductCatalogPickerSheet(
            title = "Elegir producto",
            subtitle = "Escuchado: \"${pickerItemSnapshot.parsedName}\"",
            query = pickerQuery,
            onQueryChange = { pickerQuery = it },
            availableProducts = availableProducts,
            selectedProductId = pickerItemSnapshot.matchedProduct?.id,
            showClearMatchButton = pickerItemSnapshot.matchedProduct != null,
            onProductPicked = { product ->
                onProductSelected(pickerItemSnapshot, product)
                pickerItem = null
            },
            onClearMatch = {
                onProductMatchCleared(pickerItemSnapshot)
                pickerItem = null
            },
            onDismiss = { pickerItem = null }
        )
    }

    RetroCard(
        backgroundColor = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxSize()
    ) {
        Surface(
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxSize()
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val showUnitColumn = maxWidth >= 500.dp
                val wideFooter = maxWidth >= 480.dp

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    // Ticket summary strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "DETALLE DE VENTA",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "$totalLines ${if (totalLines == 1) "ítem" else "ítems"} · $totalUnits ${if (totalUnits == 1) "und" else "unds"}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        if (unmatchedCount > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f))
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "⚠ $unmatchedCount sin vincular",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    // Uncramped Column Headers (Row # preserved!)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "#",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.muted,
                            modifier = Modifier.width(38.dp),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "PRODUCTO",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.muted,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 6.dp),
                            textAlign = TextAlign.Start
                        )
                        Text(
                            text = "CANT.",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.muted,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.width(136.dp),
                            textAlign = TextAlign.Center
                        )
                        if (showUnitColumn) {
                            Text(
                                text = "UNITARIO",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.muted,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.width(96.dp),
                                textAlign = TextAlign.End
                            )
                        }
                        Text(
                            text = "SUBTOTAL",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.muted,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .width(if (showUnitColumn) 144.dp else 128.dp)
                                .padding(end = 36.dp),
                            textAlign = TextAlign.End
                        )
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                        thickness = 1.5.dp
                    )

                    // Scrollable body (fills available vertical height)
                    if (items.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "Ticket listo para nueva venta",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Mantén presionado el micrófono para dictar productos o usa el botón + Manual.",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.muted,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            itemsIndexed(
                                items = items,
                                key = { index, item ->
                                    val base = item.matchedProduct?.id?.let { "p_$it" } ?: "u_${item.parsedName}"
                                    "${index}_$base"
                                }
                            ) { index, item ->
                                val dismissState = rememberSwipeToDismissBoxState(
                                    confirmValueChange = { dismissValue ->
                                        if (dismissValue == SwipeToDismissBoxValue.EndToStart) {
                                            itemPendingDeletion = item
                                        }
                                        false
                                    }
                                )

                                val haptic = LocalHapticFeedback.current
                                LaunchedEffect(dismissState.targetValue) {
                                    if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    } else if (dismissState.targetValue != SwipeToDismissBoxValue.Settled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }

                                val isSwiping = dismissState.targetValue != SwipeToDismissBoxValue.Settled
                                val beatScale = remember { Animatable(1f) }
                                LaunchedEffect(isSwiping) {
                                    if (isSwiping) {
                                        beatScale.animateTo(
                                            targetValue = 0.97f,
                                            animationSpec = infiniteRepeatable(
                                                animation = tween(250, easing = FastOutSlowInEasing),
                                                repeatMode = RepeatMode.Reverse
                                            )
                                        )
                                    } else {
                                        beatScale.animateTo(1f, animationSpec = tween(150))
                                    }
                                }

                                val itemKey = if (item.matchedProduct != null) {
                                    "product_${item.matchedProduct.id}"
                                } else {
                                    "name_${item.parsedName.lowercase()}"
                                }
                                val isMerged = mergedItemKeys.contains(itemKey)
                                val highlightAlpha = remember { Animatable(0f) }
                                LaunchedEffect(isMerged) {
                                    if (isMerged) {
                                        highlightAlpha.animateTo(0.45f, animationSpec = tween(200))
                                        highlightAlpha.animateTo(0f, animationSpec = tween(800))
                                        onMergedAnimationComplete()
                                    }
                                }
                                val mergeHighlightColor = MaterialTheme.colorScheme.tertiary
                                    .copy(alpha = highlightAlpha.value)

                                SwipeToDismissBox(
                                    state = dismissState,
                                    enableDismissFromStartToEnd = false,
                                    backgroundContent = {
                                        val bgColor = when (dismissState.targetValue) {
                                            SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.error
                                            else -> Color.Transparent
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(bgColor)
                                                .padding(horizontal = 16.dp),
                                            contentAlignment = Alignment.CenterEnd
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Eliminar producto",
                                                tint = MaterialTheme.colorScheme.onPrimary
                                            )
                                        }
                                    }
                                ) {
                                    OrderTicketRow(
                                        index = index,
                                        item = item,
                                        showUnitColumn = showUnitColumn,
                                        smoothScale = beatScale.value,
                                        mergeHighlightColor = mergeHighlightColor,
                                        highlightAlpha = highlightAlpha.value,
                                        onDecrementClick = {
                                            if (item.quantity > 1) {
                                                onQuantityChanged(item, item.quantity - 1)
                                            } else {
                                                // Guard 1 -> 0 behind single-item delete confirmation
                                                itemPendingDeletion = item
                                            }
                                        },
                                        onIncrementClick = {
                                            onQuantityChanged(item, item.quantity + 1)
                                        },
                                        onQuantityBadgeClick = {
                                            editingItem = item
                                            tempQuantity = item.quantity
                                        },
                                        onProductClick = {
                                            pickerItem = item
                                            pickerQuery = ""
                                        },
                                        onDeleteClick = {
                                            itemPendingDeletion = item
                                        }
                                    )
                                }

                                if (index < items.size - 1) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                                        thickness = 1.dp
                                    )
                                }
                            }
                        }
                    }

                    // Docked Footer: Limpiar + Oversized Grand Total + Primary Registrar Venta CTA
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        thickness = 2.dp
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    val shadowColor = MaterialTheme.colorScheme.retroShadow
                    val outlineColor = MaterialTheme.colorScheme.retroOutline

                    if (wideFooter) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            OutlinedButton(
                                onClick = { showClearAllConfirm = true },
                                enabled = items.isNotEmpty() && !isSubmitting,
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    1.5.dp,
                                    MaterialTheme.colorScheme.onSurface.copy(
                                        alpha = if (items.isNotEmpty()) 0.45f else 0.15f
                                    )
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Limpiar lista",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Limpiar",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "TOTAL A PAGAR",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        color = MaterialTheme.colorScheme.muted
                                    )
                                    Text(
                                        text = CurrencyFormatter.formatCop(totalAmount),
                                        fontFamily = LedgerMono,
                                        fontSize = 30.sp,
                                        fontWeight = FontWeight.Black,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                }

                                DockedSubmitButton(
                                    enabled = items.isNotEmpty() && !isSubmitting,
                                    isSubmitting = isSubmitting,
                                    shadowColor = shadowColor,
                                    outlineColor = outlineColor,
                                    onClick = onSubmitClick
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { showClearAllConfirm = true },
                                    enabled = items.isNotEmpty() && !isSubmitting,
                                    modifier = Modifier.height(42.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Limpiar lista",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Limpiar", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "TOTAL A PAGAR",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        color = MaterialTheme.colorScheme.muted
                                    )
                                    Text(
                                        text = CurrencyFormatter.formatCop(totalAmount),
                                        fontFamily = LedgerMono,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Black,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            DockedSubmitButton(
                                enabled = items.isNotEmpty() && !isSubmitting,
                                isSubmitting = isSubmitting,
                                shadowColor = shadowColor,
                                outlineColor = outlineColor,
                                onClick = onSubmitClick,
                                fullWidth = true
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderTicketRow(
    index: Int,
    item: ParsedSaleItem,
    showUnitColumn: Boolean,
    smoothScale: Float,
    mergeHighlightColor: Color,
    highlightAlpha: Float,
    onDecrementClick: () -> Unit,
    onIncrementClick: () -> Unit,
    onQuantityBadgeClick: () -> Unit,
    onProductClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val outlineColor = MaterialTheme.colorScheme.retroOutline
    val shadowColor = MaterialTheme.colorScheme.retroShadow
    val matchedProduct = item.matchedProduct

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .scale(smoothScale)
            .background(mergeHighlightColor)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 1f - highlightAlpha))
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Col 1: Preserved Row Number (#)
        Box(
            modifier = Modifier
                .width(38.dp)
                .padding(end = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${index + 1}.",
                    fontFamily = LedgerMono,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Col 2: Product Name (Wide, left-aligned, tappable to change/link)
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(start = 6.dp, end = 8.dp)
        ) {
            if (matchedProduct != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onProductClick() }
                        .padding(vertical = 2.dp)
                ) {
                    Text(
                        text = matchedProduct.name,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subLabel = if (showUnitColumn) {
                        "${matchedProduct.category.ifBlank { "Producto" }} · Toca para cambiar"
                    } else {
                        "${CurrencyFormatter.formatCop(matchedProduct.sellPrice)} c/u · Toca para cambiar"
                    }
                    Text(
                        text = subLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.08f))
                        .border(
                            width = 1.5.dp,
                            color = MaterialTheme.colorScheme.error,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { onProductClick() }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "⚠ ${item.parsedName}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Toca para vincular producto",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1
                    )
                }
            }
        }

        // Col 3: Direct Inline Stepper [ − ] qty [ + ]
        Row(
            modifier = Modifier.width(136.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            StepperIconBox(
                backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                outlineColor = outlineColor,
                shadowColor = shadowColor,
                onClick = onDecrementClick
            ) {
                Icon(
                    imageVector = Icons.Default.Remove,
                    contentDescription = "Disminuir cantidad",
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Text(
                text = "${item.quantity}",
                fontFamily = LedgerMono,
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .width(46.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onQuantityBadgeClick() }
                    .padding(vertical = 4.dp)
            )

            StepperIconBox(
                backgroundColor = MaterialTheme.colorScheme.tertiary,
                contentColor = MaterialTheme.colorScheme.onTertiary,
                outlineColor = outlineColor,
                shadowColor = shadowColor,
                onClick = onIncrementClick
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Aumentar cantidad",
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onTertiary
                )
            }
        }

        // Col 4: Unit Price (shown on wide/tablet viewports)
        if (showUnitColumn) {
            Text(
                text = matchedProduct?.sellPrice?.let { CurrencyFormatter.formatCop(it) } ?: "—",
                fontFamily = LedgerMono,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.muted,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.width(96.dp)
            )
        }

        // Col 5: Line Subtotal + Quick Remove Button (✕)
        Row(
            modifier = Modifier.width(if (showUnitColumn) 144.dp else 128.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End
        ) {
            val subtotalText = matchedProduct?.sellPrice?.let {
                CurrencyFormatter.formatCop(it * item.quantity)
            } ?: "N/A"

            Text(
                text = subtotalText,
                fontFamily = LedgerMono,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.End,
                maxLines = 1,
                color = if (matchedProduct == null) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
                    .clickable { onDeleteClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Eliminar fila",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

@Composable
private fun StepperIconBox(
    backgroundColor: Color,
    contentColor: Color,
    outlineColor: Color,
    shadowColor: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .padding(bottom = 2.dp, end = 2.dp)
            .size(38.dp)
            .drawBehind {
                drawRoundRect(
                    color = shadowColor,
                    topLeft = Offset(2.dp.toPx(), 2.dp.toPx()),
                    size = this.size,
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                )
            }
            .clip(RoundedCornerShape(10.dp))
            .background(backgroundColor, RoundedCornerShape(10.dp))
            .border(1.5.dp, outlineColor, RoundedCornerShape(10.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Surface(color = Color.Transparent, contentColor = contentColor) {
            content()
        }
    }
}

@Composable
private fun DockedSubmitButton(
    enabled: Boolean,
    isSubmitting: Boolean,
    shadowColor: Color,
    outlineColor: Color,
    onClick: () -> Unit,
    fullWidth: Boolean = false
) {
    Box(
        modifier = (if (fullWidth) Modifier.fillMaxWidth() else Modifier)
            .padding(bottom = 4.dp, end = 4.dp)
            .drawBehind {
                if (enabled) {
                    drawRoundRect(
                        color = shadowColor,
                        topLeft = Offset(4.dp.toPx(), 4.dp.toPx()),
                        size = this.size,
                        cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                    )
                }
            }
    ) {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = (if (fullWidth) Modifier.fillMaxWidth() else Modifier)
                .height(54.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.tertiary,
                contentColor = MaterialTheme.colorScheme.onTertiary,
                disabledContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
            ),
            border = BorderStroke(2.dp, outlineColor),
            contentPadding = PaddingValues(horizontal = 20.dp)
        ) {
            if (isSubmitting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = MaterialTheme.colorScheme.onTertiary,
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "REGISTRANDO...",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "REGISTRAR VENTA",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductCatalogPickerSheet(
    title: String,
    subtitle: String,
    query: String,
    onQueryChange: (String) -> Unit,
    availableProducts: List<Product>,
    selectedProductId: Long? = null,
    showClearMatchButton: Boolean = false,
    onProductPicked: (Product) -> Unit,
    onClearMatch: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val pickerSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = pickerSheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                text = title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.muted
            )
            Spacer(modifier = Modifier.height(14.dp))
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Buscar producto por nombre...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))

            val results = filterProducts(availableProducts, query)
            if (results.isEmpty()) {
                Text(
                    text = "Sin resultados en el catálogo",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.muted,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                ) {
                    itemsIndexed(results, key = { _, product -> product.id }) { _, product ->
                        ProductPickerRow(
                            product = product,
                            selected = selectedProductId == product.id,
                            onClick = { onProductPicked(product) }
                        )
                    }
                }
            }

            if (showClearMatchButton) {
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = onClearMatch) {
                    Text(
                        text = "Quitar coincidencia",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * Accent- and case-insensitive product search used by the manual picker.
 */
private fun filterProducts(products: List<Product>, query: String): List<Product> {
    val normalizedQuery = SpanishTextNormalizer.normalize(query)
    if (normalizedQuery.isEmpty()) return products
    return products.filter { SpanishTextNormalizer.normalize(it.name).contains(normalizedQuery) }
}

@Composable
private fun ProductPickerRow(
    product: Product,
    selected: Boolean,
    onClick: () -> Unit
) {
    val background = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
    } else {
        Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(background)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = product.name,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = product.category,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = CurrencyFormatter.formatCop(product.sellPrice),
            fontFamily = LedgerMono,
            fontSize = 16.sp,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Preview(showBackground = true, widthDp = 840, heightDp = 640)
@Composable
fun ParsedResultsTablePreview() {
    MaterialTheme {
        Surface {
            val mockProduct1 = Product(
                id = 1L,
                name = "Naranja Tangelo",
                description = "Cítricos",
                sellPrice = 2100.0,
                createdAt = Instant.now(),
                updatedAt = Instant.now()
            )
            val mockProduct2 = Product(
                id = 2L,
                name = "Banano Urabá",
                description = "Frutas",
                sellPrice = 1000.0,
                createdAt = Instant.now(),
                updatedAt = Instant.now()
            )

            val mockItems = listOf(
                ParsedSaleItem(quantity = 1, parsedName = "Naranja", matchedProduct = mockProduct1),
                ParsedSaleItem(quantity = 3, parsedName = "Banano", matchedProduct = mockProduct2),
                ParsedSaleItem(quantity = 2, parsedName = "Pitahaya", matchedProduct = null)
            )

            Box(modifier = Modifier.padding(12.dp)) {
                ParsedResultsTable(items = mockItems)
            }
        }
    }
}
