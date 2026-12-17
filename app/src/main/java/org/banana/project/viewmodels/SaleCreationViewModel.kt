package org.banana.project.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.banana.project.data.CatalogSyncer
import org.banana.project.domain.usecase.GetProductCatalogUseCase
import org.banana.project.domain.usecase.ParseAndMatchSpeechUseCase
import org.banana.project.domain.usecase.RegisterSaleResult
import org.banana.project.domain.usecase.RegisterSaleUseCase
import org.banana.project.model.ParsedSaleItem
import org.banana.project.model.Product
import org.banana.project.model.Sale
import org.banana.project.model.SaleItem
import java.time.Instant
import javax.inject.Inject

@HiltViewModel
class SaleCreationViewModel @Inject constructor(
    private val parseAndMatchSpeechUseCase: ParseAndMatchSpeechUseCase,
    private val catalogSyncer: CatalogSyncer,
    private val getProductCatalogUseCase: GetProductCatalogUseCase,
    private val registerSaleUseCase: RegisterSaleUseCase
) : ViewModel() {

    private companion object {
        const val MAX_UNDO_HISTORY = 15
    }

    private val _catalog = MutableStateFlow<List<Product>>(emptyList())

    /** The locally synced product catalog, used by the manual product picker. */
    val catalog: StateFlow<List<Product>> = _catalog.asStateFlow()

    init {
        viewModelScope.launch {
            catalogSyncer.sync()
        }
        viewModelScope.launch {
            getProductCatalogUseCase().collect { products ->
                _catalog.value = products
            }
        }
    }

    private val _parsedItems = MutableStateFlow<List<ParsedSaleItem>>(emptyList())
    val parsedItems: StateFlow<List<ParsedSaleItem>> = _parsedItems.asStateFlow()

    private val _mergedItemKeys = MutableStateFlow<Set<String>>(emptySet())
    val mergedItemKeys: StateFlow<Set<String>> = _mergedItemKeys.asStateFlow()

    private val undoHistory = ArrayDeque<List<ParsedSaleItem>>()
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _submitResult = MutableStateFlow<SubmitResult?>(null)
    val submitResult: StateFlow<SubmitResult?> = _submitResult.asStateFlow()

    sealed class SubmitResult {
        data class Success(val saleId: Long) : SubmitResult()
        data class SavedOffline(val localSaleId: Long) : SubmitResult()
        data class Error(val message: String) : SubmitResult()
    }

    sealed class SaleCreationEvent {
        data class ParseSpeech(val texts: List<String>) : SaleCreationEvent()
        data class AddManualProduct(val product: Product, val quantity: Int = 1) : SaleCreationEvent()
        data class RemoveItem(val item: ParsedSaleItem) : SaleCreationEvent()
        data class UpdateItemQuantity(val item: ParsedSaleItem, val newQuantity: Int) : SaleCreationEvent()
        data class SelectProduct(val item: ParsedSaleItem, val product: Product) : SaleCreationEvent()
        data class ClearProductMatch(val item: ParsedSaleItem) : SaleCreationEvent()
        data class SubmitSale(val paymentMethod: String) : SaleCreationEvent()
        object UndoLastChange : SaleCreationEvent()
        object ClearSubmitResult : SaleCreationEvent()
        object ClearItems : SaleCreationEvent()
        object ClearMergedKeys : SaleCreationEvent()
    }

    /**
     * Returns true if any item in the list has no matched product.
     */
    val hasUnmatchedItems: Boolean
        get() = _parsedItems.value.any { it.matchedProduct == null }

    /**
     * Returns the names of unmatched items for display in the UI.
     */
    val unmatchedItemNames: List<String>
        get() = _parsedItems.value
            .filter { it.matchedProduct == null }
            .map { it.parsedName }

    /**
     * Single entry point to handle user and UI events.
     */
    fun onEvent(event: SaleCreationEvent) {
        when (event) {
            is SaleCreationEvent.ParseSpeech -> parseSpeechInput(event.texts)
            is SaleCreationEvent.AddManualProduct -> addManualProduct(event.product, event.quantity)
            is SaleCreationEvent.RemoveItem -> removeItem(event.item)
            is SaleCreationEvent.UpdateItemQuantity -> updateItemQuantity(event.item, event.newQuantity)
            is SaleCreationEvent.SelectProduct -> selectProduct(event.item, event.product)
            is SaleCreationEvent.ClearProductMatch -> clearProductMatch(event.item)
            is SaleCreationEvent.SubmitSale -> submitSale(event.paymentMethod)
            is SaleCreationEvent.UndoLastChange -> undoLastChange()
            is SaleCreationEvent.ClearSubmitResult -> clearSubmitResult()
            is SaleCreationEvent.ClearItems -> clearItems()
            is SaleCreationEvent.ClearMergedKeys -> clearMergedKeys()
        }
    }

    private fun recordUndoSnapshot() {
        if (undoHistory.size >= MAX_UNDO_HISTORY) {
            undoHistory.removeFirst()
        }
        undoHistory.addLast(_parsedItems.value.toList())
        _canUndo.value = undoHistory.isNotEmpty()
    }

    private fun clearUndoHistory() {
        undoHistory.clear()
        _canUndo.value = false
    }

    private fun undoLastChange() {
        if (undoHistory.isEmpty()) return
        _parsedItems.value = undoHistory.removeLast()
        _mergedItemKeys.value = emptySet()
        _canUndo.value = undoHistory.isNotEmpty()
    }

    private fun parseSpeechInput(texts: List<String>) {
        viewModelScope.launch {
            val matchedItems = parseAndMatchSpeechUseCase(texts)
            if (matchedItems.isNotEmpty()) {
                recordUndoSnapshot()
            }
            val (merged, mergedKeys) = mergeItems(_parsedItems.value, matchedItems)
            _parsedItems.value = merged
            _mergedItemKeys.value = mergedKeys
        }
    }

    private fun addManualProduct(product: Product, quantity: Int) {
        val clampedQty = quantity.coerceAtLeast(1)
        recordUndoSnapshot()
        val manualItem = ParsedSaleItem(
            quantity = clampedQty,
            parsedName = product.name,
            matchedProduct = product
        )
        val (merged, mergedKeys) = mergeItems(_parsedItems.value, listOf(manualItem))
        _parsedItems.value = merged
        _mergedItemKeys.value = mergedKeys
    }

    private fun removeItem(item: ParsedSaleItem) {
        if (_parsedItems.value.none { it == item }) return
        recordUndoSnapshot()
        _parsedItems.value = _parsedItems.value.filter { it != item }
    }

    private fun updateItemQuantity(item: ParsedSaleItem, newQuantity: Int) {
        val clampedQuantity = newQuantity.coerceAtLeast(1)
        val existing = _parsedItems.value.find { it == item } ?: return
        if (existing.quantity == clampedQuantity) return
        recordUndoSnapshot()
        _parsedItems.value = _parsedItems.value.map {
            if (it == item) it.copy(quantity = clampedQuantity) else it
        }
    }

    /**
     * Assigns a manually picked product to a line and re-runs the merge pass so a
     * product already present in the list collapses into a single line.
     */
    private fun selectProduct(item: ParsedSaleItem, product: Product) {
        if (_parsedItems.value.none { it == item }) return
        recordUndoSnapshot()
        val withProduct = _parsedItems.value.map { current ->
            if (current == item) current.copy(matchedProduct = product) else current
        }
        val (merged, mergedKeys) = mergeItems(emptyList(), withProduct)
        _parsedItems.value = merged
        _mergedItemKeys.value = mergedKeys
    }

    private fun clearProductMatch(item: ParsedSaleItem) {
        val target = _parsedItems.value.find { it == item } ?: return
        if (target.matchedProduct == null) return
        recordUndoSnapshot()
        _parsedItems.value = _parsedItems.value.map { current ->
            if (current == item) current.copy(matchedProduct = null) else current
        }
    }

    private fun submitSale(paymentMethod: String) {
        val currentItems = _parsedItems.value
        if (currentItems.isEmpty()) return

        if (currentItems.any { it.matchedProduct == null }) {
            _submitResult.value = SubmitResult.Error(
                "Hay productos sin identificar en la lista. Elimínalos antes de registrar la venta."
            )
            return
        }

        viewModelScope.launch {
            _isSubmitting.value = true

            val saleItems = currentItems.map { parsed ->
                SaleItem(
                    productId = parsed.matchedProduct!!.id,
                    quantity = parsed.quantity,
                    unitPrice = parsed.matchedProduct.sellPrice
                )
            }

            val totalAmount = currentItems.sumOf { parsed ->
                (parsed.matchedProduct?.sellPrice ?: 0.0) * parsed.quantity
            }

            val sale = Sale(
                id = 0,
                items = emptyList(),
                totalAmount = totalAmount,
                dateTime = Instant.now()
            )

            val result = registerSaleUseCase(sale, saleItems, paymentMethod)

            result.fold(
                onSuccess = { outcome ->
                    _submitResult.value = when (outcome) {
                        is RegisterSaleResult.Synced -> SubmitResult.Success(outcome.saleId)
                        is RegisterSaleResult.SavedOffline -> SubmitResult.SavedOffline(outcome.localSaleId)
                    }
                    _parsedItems.value = emptyList()
                    _mergedItemKeys.value = emptySet()
                    clearUndoHistory()
                },
                onFailure = { error ->
                    _submitResult.value = SubmitResult.Error(
                        error.localizedMessage ?: "Error al registrar la venta"
                    )
                }
            )

            _isSubmitting.value = false
        }
    }

    private fun clearSubmitResult() {
        _submitResult.value = null
    }

    private fun clearItems() {
        if (_parsedItems.value.isEmpty()) return
        recordUndoSnapshot()
        _parsedItems.value = emptyList()
        _mergedItemKeys.value = emptySet()
    }

    private fun clearMergedKeys() {
        _mergedItemKeys.value = emptySet()
    }

    private fun itemKey(item: ParsedSaleItem): String {
        return if (item.matchedProduct != null) {
            "product_${item.matchedProduct.id}"
        } else {
            "name_${item.parsedName.lowercase()}"
        }
    }

    private fun mergeItems(
        existing: List<ParsedSaleItem>,
        incoming: List<ParsedSaleItem>
    ): Pair<List<ParsedSaleItem>, Set<String>> {
        val merged = existing.toMutableList()
        val mergedKeys = mutableSetOf<String>()

        for (newItem in incoming) {
            val newKey = itemKey(newItem)
            val existingIndex = merged.indexOfFirst { itemKey(it) == newKey }

            if (existingIndex != -1) {
                val current = merged[existingIndex]
                merged[existingIndex] = current.copy(
                    quantity = current.quantity + newItem.quantity
                )
                mergedKeys.add(newKey)
            } else {
                merged.add(newItem)
            }
        }

        return merged to mergedKeys
    }
}
