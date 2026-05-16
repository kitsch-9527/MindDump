package com.minddump.app.web.usecase

import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.TodoLineDraft
import com.minddump.core.domain.TodoItem
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * Result of adding a todo item, returned to the bridge for JSON serialization.
 */
data class AddedTodoResult(
    val text: String,
    val completed: Boolean,
    val order: Int,
)

/**
 * Use-cases for todo item management.
 *
 * All methods are [suspend] functions; callers should bridge with [kotlinx.coroutines.runBlocking].
 */
@Singleton
class TodoUseCases @Inject constructor(
    private val capsuleRepository: CapsuleRepository,
) {

    /**
     * Returns all todo items for a capsule, ordered by sort order.
     */
    suspend fun getTodoItems(capsuleId: String): List<TodoItem> =
        capsuleRepository.observeTodoItems(capsuleId).first()

    /**
     * Batch-replaces all todo items for a capsule.
     * Looks up the capsule to determine its type for the repository call.
     */
    suspend fun replaceTodoItems(
        capsuleId: String,
        lines: List<TodoLineDraft>,
    ): Result<Unit> {
        val capsule = capsuleRepository.getById(capsuleId)
            ?: return Result.failure(Exception("capsule_not_found"))
        return capsuleRepository.replaceTodoItems(capsuleId, lines, capsule.capsuleType)
    }

    /** Toggles a specific todo item's done state by its database [itemId]. */
    suspend fun toggleTodoDone(itemId: Long, isDone: Boolean): Result<Unit> =
        capsuleRepository.toggleTodoItemDone(itemId, isDone)

    /**
     * Adds a new todo line to an existing capsule.
     * Returns [AddedTodoResult] on success, or null if the capsule is missing.
     */
    suspend fun addTodoItem(capsuleId: String, text: String): AddedTodoResult? {
        val capsule = capsuleRepository.getById(capsuleId) ?: return null
        val existingTodos = capsuleRepository.observeTodoItems(capsuleId).first()
        val lines = existingTodos.map { TodoLineDraft(it.content, it.isDone) } +
            TodoLineDraft(text, false)
        capsuleRepository.replaceTodoItems(capsuleId, lines, capsule.capsuleType)
        return AddedTodoResult(
            text = text,
            completed = false,
            order = existingTodos.size,
        )
    }

    /**
     * Toggles the done state of a todo item by its index within the capsule's list.
     */
    suspend fun toggleTodoItem(capsuleId: String, index: Int) {
        val todos = capsuleRepository.observeTodoItems(capsuleId).first()
        if (index in todos.indices) {
            capsuleRepository.toggleTodoItemDone(todos[index].id, !todos[index].isDone)
        }
    }

    /**
     * Updates the text content of a todo item at the given [index].
     */
    suspend fun updateTodoItem(capsuleId: String, index: Int, text: String) {
        val todos = capsuleRepository.observeTodoItems(capsuleId).first()
        if (index in todos.indices) {
            val updated = todos.toMutableList().also {
                it[index] = it[index].copy(content = text)
            }
            val lines = updated.map { TodoLineDraft(it.content, it.isDone) }
            capsuleRepository.replaceTodoItems(capsuleId, lines, "TODO")
        }
    }

    /**
     * Deletes the todo item at the given [index] within the capsule's list.
     */
    suspend fun deleteTodoItem(capsuleId: String, index: Int) {
        val todos = capsuleRepository.observeTodoItems(capsuleId).first()
        if (index in todos.indices) {
            val filtered = todos.filterIndexed { i, _ -> i != index }
            val lines = filtered.map { TodoLineDraft(it.content, it.isDone) }
            capsuleRepository.replaceTodoItems(capsuleId, lines, "TODO")
        }
    }

    /**
     * Reorders a todo item from [fromIndex] to [toIndex].
     */
    suspend fun reorderTodoItems(capsuleId: String, fromIndex: Int, toIndex: Int) {
        val todos = capsuleRepository.observeTodoItems(capsuleId).first()
        if (fromIndex in todos.indices && toIndex in todos.indices) {
            val mutable = todos.toMutableList()
            val item = mutable.removeAt(fromIndex)
            mutable.add(toIndex, item)
            val lines = mutable.map { TodoLineDraft(it.content, it.isDone) }
            capsuleRepository.replaceTodoItems(capsuleId, lines, "TODO")
        }
    }
}
