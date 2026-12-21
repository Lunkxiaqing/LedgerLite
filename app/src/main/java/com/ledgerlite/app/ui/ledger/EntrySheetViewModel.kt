package com.ledgerlite.app.ui.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ledgerlite.app.data.model.Category
import com.ledgerlite.app.data.model.Item
import com.ledgerlite.app.data.model.PendingEntry
import com.ledgerlite.app.data.model.PendingStatus
import com.ledgerlite.app.data.repository.LedgerRepository
import com.ledgerlite.app.data.repository.PreferencesRepository
import com.ledgerlite.app.data.repository.RecordResult
import com.ledgerlite.app.domain.parser.AmountInput
import com.ledgerlite.app.domain.parser.MoneyParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A request to open the ledger entry sheet. Only a pending id is carried across screens. */
data class EntrySheetRequest(val pendingId: Long? = null)

enum class EntryNameKind { NEW_CATEGORY, NEW_ITEM }

data class EntryNameDialog(
    val kind: EntryNameKind,
    val input: String = "",
    val error: String? = null,
)

sealed interface EntryEvent {
    data class Saved(val message: String, val pendingId: Long?) : EntryEvent
    data class Message(val message: String) : EntryEvent
}

private data class EntryForm(
    val initialized: Boolean = false,
    val selectedCategoryId: Long? = null,
    val selectedItemId: Long? = null,
    val note: String = "",
    val amountInput: String = "",
    val isNegative: Boolean = false,
    val pendingId: Long? = null,
)

private data class EntryLocalState(
    val form: EntryForm = EntryForm(),
    val pending: PendingEntry? = null,
    val nameDialog: EntryNameDialog? = null,
    val saving: Boolean = false,
    val loadError: String? = null,
)

data class EntrySheetUiState(
    val initialized: Boolean = false,
    val categories: List<Category> = emptyList(),
    val items: List<Item> = emptyList(),
    val selectedCategoryId: Long? = null,
    val selectedItemId: Long? = null,
    val note: String = "",
    val amountInput: String = "",
    val isNegative: Boolean = false,
    val pending: PendingEntry? = null,
    val nameDialog: EntryNameDialog? = null,
    val saving: Boolean = false,
    val parsedMagnitudeCents: Long? = null,
    val signedAmountCents: Long? = null,
    val canSave: Boolean = false,
    val loadError: String? = null,
)

class EntrySheetViewModel(
    private val repository: LedgerRepository,
    private val preferencesRepository: PreferencesRepository,
) : ViewModel() {
    private val local = MutableStateFlow(EntryLocalState())
    private var openJob: Job? = null
    private var selectionJob: Job? = null

    private val eventsChannel = Channel<EntryEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    val uiState: StateFlow<EntrySheetUiState> = combine(
        repository.observeActiveCategories(),
        repository.observeActiveItems(),
        local,
    ) { categories, allItems, current ->
        val form = current.form
        val category = categories.firstOrNull { it.id == form.selectedCategoryId }
        val items = if (category != null) {
            allItems.filter { it.categoryId == category.id }.sortedBy { it.sortOrder }
        } else {
            emptyList()
        }
        val item = items.firstOrNull { it.id == form.selectedItemId }
        val parsedMagnitude = MoneyParser.parseYuanToCents(form.amountInput)
        val validAmount = parsedMagnitude?.takeIf { it > 0L }
        EntrySheetUiState(
            initialized = form.initialized,
            categories = categories,
            items = items,
            selectedCategoryId = category?.id,
            selectedItemId = item?.id,
            note = form.note,
            amountInput = form.amountInput,
            isNegative = form.isNegative,
            pending = current.pending,
            nameDialog = current.nameDialog,
            saving = current.saving,
            parsedMagnitudeCents = parsedMagnitude,
            signedAmountCents = validAmount?.let { if (form.isNegative) -it else it },
            canSave = form.initialized &&
                validAmount != null &&
                category != null &&
                item != null &&
                !current.saving &&
                current.loadError == null,
            loadError = current.loadError,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = EntrySheetUiState(),
    )

    /**
     * Called when the sheet opens. Keeps the sheet open during inline creation:
     * the form is only reset here, never when creating a category/item.
     */
    fun open(request: EntrySheetRequest) {
        openJob?.cancel()
        selectionJob?.cancel()
        local.value = EntryLocalState()
        openJob = viewModelScope.launch {
            try {
                val categories = repository.getActiveCategories()
                val preferences = preferencesRepository.preferences.first()
                val pending = request.pendingId?.let { repository.getPending(it) }
                if (request.pendingId != null &&
                    (pending == null || pending.status != PendingStatus.PENDING)
                ) {
                    local.value = EntryLocalState(
                        form = EntryForm(initialized = true, pendingId = request.pendingId),
                        loadError = "这条待记账条目已处理或不存在，请返回首页。",
                    )
                    return@launch
                }
                val categoryId = preferences.lastCategoryId
                    ?.takeIf { id -> categories.any { it.id == id } }
                    ?: categories.firstOrNull()?.id
                val items = categoryId?.let { repository.getActiveItems(it) }.orEmpty()
                val lastItemId = categoryId?.let { preferences.lastUsedItemByCategory[it] }
                val itemId = lastItemId?.takeIf { id -> items.any { it.id == id } }
                    ?: items.firstOrNull { it.isFallback }?.id
                    ?: items.firstOrNull()?.id
                val amountInput = pending?.parsedAmountCents
                    ?.takeIf { it > 0L }
                    ?.let { MoneyParser.centsToInput(it) }
                    .orEmpty()
                local.value = EntryLocalState(
                    form = EntryForm(
                        initialized = true,
                        selectedCategoryId = categoryId,
                        selectedItemId = itemId,
                        amountInput = amountInput,
                        pendingId = request.pendingId,
                    ),
                    pending = pending,
                )
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Throwable) {
                local.value = EntryLocalState(
                    form = EntryForm(initialized = true, pendingId = request.pendingId),
                    loadError = "无法打开记账面板，请返回后重试。",
                )
            }
        }
    }

    fun close() {
        openJob?.cancel()
        selectionJob?.cancel()
        local.value = EntryLocalState()
    }

    fun selectCategory(categoryId: Long) {
        if (local.value.saving) return
        // Clear the old item immediately so a mismatched item can never be saved.
        local.update {
            it.copy(form = it.form.copy(selectedCategoryId = categoryId, selectedItemId = null))
        }
        selectionJob?.cancel()
        selectionJob = viewModelScope.launch {
            val items = repository.getActiveItems(categoryId)
            val preferences = preferencesRepository.preferences.first()
            val lastItem = preferences.lastUsedItemByCategory[categoryId]
            val chosen = lastItem?.takeIf { id -> items.any { it.id == id } }
                ?: items.firstOrNull { it.isFallback }?.id
                ?: items.firstOrNull()?.id
            if (local.value.form.selectedCategoryId == categoryId &&
                local.value.form.selectedItemId == null
            ) {
                local.update { it.copy(form = it.form.copy(selectedItemId = chosen)) }
            }
        }
    }

    fun selectItem(itemId: Long) {
        if (local.value.saving) return
        local.update { it.copy(form = it.form.copy(selectedItemId = itemId)) }
    }

    fun onNoteChange(value: String) {
        if (local.value.saving) return
        local.update { it.copy(form = it.form.copy(note = value.take(LedgerRepository.MAX_NOTE_LENGTH))) }
    }

    fun onKey(key: Char) {
        if (local.value.saving) return
        local.update {
            it.copy(form = it.form.copy(amountInput = AmountInput.append(it.form.amountInput, key)))
        }
    }

    fun onBackspace() {
        if (local.value.saving) return
        local.update {
            it.copy(form = it.form.copy(amountInput = AmountInput.backspace(it.form.amountInput)))
        }
    }

    fun choosePositive() {
        if (local.value.saving) return
        local.update { it.copy(form = it.form.copy(isNegative = false)) }
    }

    fun chooseNegative() {
        if (local.value.saving) return
        local.update { it.copy(form = it.form.copy(isNegative = true)) }
    }

    fun openNewCategoryDialog() {
        if (local.value.saving) return
        local.update { it.copy(nameDialog = EntryNameDialog(EntryNameKind.NEW_CATEGORY)) }
    }

    fun openNewItemDialog() {
        if (local.value.saving || local.value.form.selectedCategoryId == null) return
        local.update { it.copy(nameDialog = EntryNameDialog(EntryNameKind.NEW_ITEM)) }
    }

    fun updateDialogInput(value: String) {
        local.update { state ->
            val dialog = state.nameDialog ?: return@update state
            state.copy(
                nameDialog = dialog.copy(
                    input = value.take(LedgerRepository.MAX_NAME_LENGTH),
                    error = null,
                ),
            )
        }
    }

    fun dismissNameDialog() {
        if (local.value.saving) return
        local.update { it.copy(nameDialog = null) }
    }

    fun confirmNameDialog() {
        val dialog = local.value.nameDialog ?: return
        if (local.value.saving) return
        val name = dialog.input.trim()
        if (name.isEmpty()) {
            local.update { it.copy(nameDialog = dialog.copy(error = "名称不能为空")) }
            return
        }
        local.update {
            it.copy(saving = true, nameDialog = dialog.copy(error = null))
        }
        viewModelScope.launch {
            try {
                when (dialog.kind) {
                    EntryNameKind.NEW_CATEGORY -> {
                        val created = repository.createCategory(name)
                        local.update {
                            it.copy(
                                saving = false,
                                nameDialog = null,
                                form = it.form.copy(
                                    selectedCategoryId = created.categoryId,
                                    selectedItemId = created.fallbackItemId,
                                ),
                            )
                        }
                    }
                    EntryNameKind.NEW_ITEM -> {
                        val categoryId = local.value.form.selectedCategoryId
                            ?: throw IllegalArgumentException("请先选择分区")
                        val itemId = repository.createItem(categoryId, name)
                        local.update {
                            it.copy(
                                saving = false,
                                nameDialog = null,
                                form = it.form.copy(selectedItemId = itemId),
                            )
                        }
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: IllegalArgumentException) {
                local.update {
                    it.copy(
                        saving = false,
                        nameDialog = it.nameDialog?.copy(error = error.message ?: "名称无效"),
                    )
                }
            } catch (_: Throwable) {
                local.update {
                    it.copy(
                        saving = false,
                        nameDialog = it.nameDialog?.copy(error = "创建失败，请重试"),
                    )
                }
            }
        }
    }

    fun save() {
        val current = local.value
        val state = uiState.value
        if (current.saving || !state.canSave) return
        val amountCents = state.signedAmountCents ?: return
        val category = state.categories.firstOrNull { it.id == state.selectedCategoryId } ?: return
        val item = state.items.firstOrNull { it.id == state.selectedItemId } ?: return
        local.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                val pendingId = local.value.form.pendingId
                when (
                    val result = repository.recordTransaction(
                        amountCents = amountCents,
                        categoryId = category.id,
                        itemId = item.id,
                        note = state.note,
                        pendingId = pendingId,
                    )
                ) {
                    is RecordResult.Success -> {
                        runCatching {
                            preferencesRepository.setLastCategoryId(category.id)
                            preferencesRepository.setLastUsedItem(category.id, item.id)
                        }
                        eventsChannel.send(
                            EntryEvent.Saved(
                                message = "已记入 ${category.name} · ${item.name}  ${MoneyParser.formatCents(amountCents)}",
                                pendingId = pendingId,
                            ),
                        )
                    }
                    is RecordResult.Failure -> {
                        local.update { it.copy(saving = false) }
                        eventsChannel.send(EntryEvent.Message(result.message))
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Throwable) {
                local.update { it.copy(saving = false) }
                eventsChannel.send(EntryEvent.Message("保存失败，请重试。账本没有被修改。"))
            }
        }
    }
}
