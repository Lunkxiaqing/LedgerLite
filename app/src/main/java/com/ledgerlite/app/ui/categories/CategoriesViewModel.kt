package com.ledgerlite.app.ui.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ledgerlite.app.data.model.Category
import com.ledgerlite.app.data.model.Item
import com.ledgerlite.app.data.repository.LedgerRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface CategoryEditTarget {
    data object NewCategory : CategoryEditTarget
    data class CategoryName(val id: Long) : CategoryEditTarget
    data class NewItem(val categoryId: Long) : CategoryEditTarget
    data class ItemName(val id: Long) : CategoryEditTarget
}

sealed interface ArchiveTarget {
    data class Category(val id: Long) : ArchiveTarget
    data class Item(val id: Long) : ArchiveTarget
}

sealed interface CategoryDialogState {
    data class Name(
        val target: CategoryEditTarget,
        val input: String = "",
        val error: String? = null,
        val saving: Boolean = false,
    ) : CategoryDialogState

    data class ConfirmArchive(
        val target: ArchiveTarget,
        val name: String,
        val saving: Boolean = false,
    ) : CategoryDialogState

    /** Creating a category whose name exists only among archived ones: restore or insist. */
    data class RestoreOrNew(
        val name: String,
        val archivedIds: List<Long>,
        val saving: Boolean = false,
    ) : CategoryDialogState

    /**
     * 彻底删除 of an archived category that is superseded by an active same-named one.
     * The counts tell the user exactly how much history will be moved, not deleted.
     */
    data class ConfirmPermanentDelete(
        val targetId: Long,
        val name: String,
        val transactionCount: Int,
        val totalCents: Long,
        val saving: Boolean = false,
    ) : CategoryDialogState
}

data class CategoryGroup(
    val category: Category,
    val activeItems: List<Item>,
    val archivedItems: List<Item>,
    /** An active category carries the same name, so this archived one can never be restored. */
    val nameInUse: Boolean = false,
)

data class CategoriesUiState(
    val activeGroups: List<CategoryGroup> = emptyList(),
    val archivedGroups: List<CategoryGroup> = emptyList(),
    val dialog: CategoryDialogState? = null,
)

private data class CategoriesLocalState(val dialog: CategoryDialogState? = null)

class CategoriesViewModel(
    private val repository: LedgerRepository,
) : ViewModel() {
    private val local = MutableStateFlow(CategoriesLocalState())
    private val eventsChannel = Channel<String>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    val uiState: StateFlow<CategoriesUiState> = combine(
        repository.observeAllCategories(),
        repository.observeAllItems(),
        local,
    ) { categories, allItems, current ->
        val namesInUse = categories.filterNot { it.isArchived }.map { it.name }.toSet()
        val groups = categories.map { category ->
            val items = allItems
                .filter { it.categoryId == category.id }
                .sortedBy { it.sortOrder }
            CategoryGroup(
                category = category,
                activeItems = items.filterNot { it.isArchived },
                archivedItems = items.filter { it.isArchived },
                nameInUse = category.isArchived && category.name in namesInUse,
            )
        }.sortedBy { it.category.sortOrder }
        CategoriesUiState(
            activeGroups = groups.filterNot { it.category.isArchived },
            archivedGroups = groups.filter { it.category.isArchived },
            dialog = current.dialog,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CategoriesUiState(),
    )

    fun openNewCategoryDialog() {
        local.update { it.copy(dialog = CategoryDialogState.Name(CategoryEditTarget.NewCategory)) }
    }

    fun openEditCategoryDialog(id: Long) {
        val category = findCategory(id) ?: return
        local.update {
            it.copy(
                dialog = CategoryDialogState.Name(
                    target = CategoryEditTarget.CategoryName(id),
                    input = category.name,
                ),
            )
        }
    }

    fun openNewItemDialog(categoryId: Long) {
        if (findCategory(categoryId) == null) return
        local.update {
            it.copy(dialog = CategoryDialogState.Name(CategoryEditTarget.NewItem(categoryId)))
        }
    }

    fun openEditItemDialog(itemId: Long) {
        val item = findItem(itemId) ?: return
        if (item.isFallback) {
            viewModelScope.launch {
                eventsChannel.send("「其他」是自动创建的兜底条目，不能重命名或归档。")
            }
            return
        }
        local.update {
            it.copy(
                dialog = CategoryDialogState.Name(
                    target = CategoryEditTarget.ItemName(itemId),
                    input = item.name,
                ),
            )
        }
    }

    fun openArchiveCategoryDialog(id: Long) {
        val category = findCategory(id) ?: return
        local.update {
            it.copy(
                dialog = CategoryDialogState.ConfirmArchive(
                    target = ArchiveTarget.Category(id),
                    name = category.name,
                ),
            )
        }
    }

    fun openArchiveItemDialog(id: Long) {
        val item = findItem(id) ?: return
        if (item.isFallback) {
            viewModelScope.launch {
                eventsChannel.send("「其他」是兜底条目，不能归档；可以改选或新建其它条目。")
            }
            return
        }
        local.update {
            it.copy(
                dialog = CategoryDialogState.ConfirmArchive(
                    target = ArchiveTarget.Item(id),
                    name = item.name,
                ),
            )
        }
    }

    fun updateDialogInput(value: String) {
        local.update { state ->
            val dialog = state.dialog as? CategoryDialogState.Name ?: return@update state
            state.copy(
                dialog = dialog.copy(
                    input = value.take(LedgerRepository.MAX_NAME_LENGTH),
                    error = null,
                ),
            )
        }
    }

    fun dismissDialog() {
        local.update { state ->
            when (val dialog = state.dialog) {
                is CategoryDialogState.Name -> if (dialog.saving) state else state.copy(dialog = null)
                is CategoryDialogState.ConfirmArchive -> if (dialog.saving) state else state.copy(dialog = null)
                is CategoryDialogState.RestoreOrNew -> if (dialog.saving) state else state.copy(dialog = null)
                is CategoryDialogState.ConfirmPermanentDelete -> if (dialog.saving) state else state.copy(dialog = null)
                null -> state
            }
        }
    }

    fun confirmNameDialog() {
        val dialog = local.value.dialog as? CategoryDialogState.Name ?: return
        if (dialog.saving) return
        val name = dialog.input.trim()
        if (name.isEmpty()) {
            local.update {
                it.copy(dialog = dialog.copy(error = "名称不能为空"))
            }
            return
        }
        local.update { it.copy(dialog = dialog.copy(error = null, saving = true)) }
        viewModelScope.launch {
            try {
                val successMessage = when (val target = dialog.target) {
                    CategoryEditTarget.NewCategory -> {
                        if (repository.activeCategoryExists(name)) {
                            throw IllegalArgumentException("已有同名分区")
                        }
                        val archived = repository.findArchivedCategoriesWithName(name)
                        if (archived.isNotEmpty()) {
                            // Ask instead of silently ending up with two categories of the same name.
                            local.update {
                                it.copy(
                                    dialog = CategoryDialogState.RestoreOrNew(
                                        name = name,
                                        archivedIds = archived.map { it.id },
                                    ),
                                )
                            }
                            return@launch
                        }
                        repository.createCategory(name)
                        "已创建分区「$name」和兜底条目「其他」"
                    }
                    is CategoryEditTarget.CategoryName -> {
                        repository.renameCategory(target.id, name)
                        "分区已重命名"
                    }
                    is CategoryEditTarget.NewItem -> {
                        repository.createItem(target.categoryId, name)
                        "已添加条目「$name」"
                    }
                    is CategoryEditTarget.ItemName -> {
                        repository.renameItem(target.id, name)
                        "条目已重命名"
                    }
                }
                local.update { it.copy(dialog = null) }
                eventsChannel.send(successMessage)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: IllegalArgumentException) {
                local.update { state ->
                    val current = state.dialog as? CategoryDialogState.Name
                    state.copy(
                        dialog = current?.copy(
                            error = error.message ?: "名称无效",
                            saving = false,
                        ),
                    )
                }
            } catch (_: Throwable) {
                local.update { state ->
                    val current = state.dialog as? CategoryDialogState.Name
                    state.copy(
                        dialog = current?.copy(error = "保存失败，请重试", saving = false),
                    )
                }
            }
        }
    }

    fun confirmArchive() {
        val dialog = local.value.dialog as? CategoryDialogState.ConfirmArchive ?: return
        if (dialog.saving) return
        local.update { it.copy(dialog = dialog.copy(saving = true)) }
        viewModelScope.launch {
            try {
                when (val target = dialog.target) {
                    is ArchiveTarget.Category -> repository.archiveCategory(target.id)
                    is ArchiveTarget.Item -> repository.archiveItem(target.id)
                }
                local.update { it.copy(dialog = null) }
                eventsChannel.send("「${dialog.name}」已归档，历史流水仍保留")
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: IllegalArgumentException) {
                local.update { it.copy(dialog = null) }
                eventsChannel.send(error.message ?: "无法归档")
            } catch (_: Throwable) {
                local.update { it.copy(dialog = null) }
                eventsChannel.send("归档失败，请重试")
            }
        }
    }

    /**「恢复分区」: the archived category comes back with its items and history. */
    fun restoreArchivedCategory() {
        val dialog = local.value.dialog as? CategoryDialogState.RestoreOrNew ?: return
        if (dialog.saving) return
        local.update { it.copy(dialog = dialog.copy(saving = true)) }
        viewModelScope.launch {
            try {
                repository.restoreCategory(dialog.archivedIds.first())
                local.update { it.copy(dialog = null) }
                eventsChannel.send("已恢复分区「${dialog.name}」，未创建新的分区")
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: IllegalArgumentException) {
                local.update { it.copy(dialog = null) }
                eventsChannel.send(error.message ?: "无法恢复分区")
            } catch (_: Throwable) {
                local.update { it.copy(dialog = null) }
                eventsChannel.send("恢复失败，请重试")
            }
        }
    }

    /**「创建新分区」: the user insists, so a second category with the same name is created. */
    fun createNewCategoryAnyway() {
        val dialog = local.value.dialog as? CategoryDialogState.RestoreOrNew ?: return
        if (dialog.saving) return
        local.update { it.copy(dialog = dialog.copy(saving = true)) }
        viewModelScope.launch {
            try {
                repository.createCategory(dialog.name)
                local.update { it.copy(dialog = null) }
                eventsChannel.send(
                    "已创建分区「${dialog.name}」和兜底条目「其他」；旧的「${dialog.name}」仍留在已归档区域，可在那里彻底删除",
                )
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: IllegalArgumentException) {
                local.update { it.copy(dialog = null) }
                eventsChannel.send(error.message ?: "无法创建分区")
            } catch (_: Throwable) {
                local.update { it.copy(dialog = null) }
                eventsChannel.send("创建失败，请重试")
            }
        }
    }

    /** Gathers how much history the category still carries, then asks for confirmation. */
    fun openPermanentDeleteDialog(id: Long) {
        val category = findCategory(id) ?: return
        if (!category.isArchived) return
        viewModelScope.launch {
            val summary = repository.summaryForCategory(id)
            local.update {
                it.copy(
                    dialog = CategoryDialogState.ConfirmPermanentDelete(
                        targetId = id,
                        name = category.name,
                        transactionCount = summary.count,
                        totalCents = summary.totalCents,
                    ),
                )
            }
        }
    }

    fun confirmPermanentDelete() {
        val dialog = local.value.dialog as? CategoryDialogState.ConfirmPermanentDelete ?: return
        if (dialog.saving) return
        local.update { it.copy(dialog = dialog.copy(saving = true)) }
        viewModelScope.launch {
            try {
                val moved = repository.permanentlyDeleteArchivedCategory(dialog.targetId)
                local.update { it.copy(dialog = null) }
                eventsChannel.send(
                    if (moved > 0) {
                        "已彻底删除分区「${dialog.name}」，$moved 笔历史流水已转入「${dialog.name} · 其他」"
                    } else {
                        "已彻底删除分区「${dialog.name}」"
                    },
                )
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: IllegalArgumentException) {
                local.update { it.copy(dialog = null) }
                eventsChannel.send(error.message ?: "无法删除分区")
            } catch (_: Throwable) {
                local.update { it.copy(dialog = null) }
                eventsChannel.send("删除失败，请重试")
            }
        }
    }

    fun restoreCategory(id: Long) {
        viewModelScope.launch {
            try {
                repository.restoreCategory(id)
                eventsChannel.send("分区已恢复")
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: IllegalArgumentException) {
                eventsChannel.send(error.message ?: "无法恢复分区")
            } catch (_: Throwable) {
                eventsChannel.send("恢复失败，请重试")
            }
        }
    }

    fun restoreItem(id: Long) {
        viewModelScope.launch {
            try {
                repository.restoreItem(id)
                eventsChannel.send("条目已恢复")
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: IllegalArgumentException) {
                eventsChannel.send(error.message ?: "无法恢复条目")
            } catch (_: Throwable) {
                eventsChannel.send("恢复失败，请重试")
            }
        }
    }

    private fun findCategory(id: Long): Category? =
        (uiState.value.activeGroups + uiState.value.archivedGroups)
            .firstOrNull { it.category.id == id }?.category

    private fun findItem(id: Long): Item? =
        (uiState.value.activeGroups + uiState.value.archivedGroups)
            .asSequence()
            .flatMap { (it.activeItems + it.archivedItems).asSequence() }
            .firstOrNull { it.id == id }
}
