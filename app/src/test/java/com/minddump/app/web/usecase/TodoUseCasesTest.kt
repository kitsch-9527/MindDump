package com.minddump.app.web.usecase

import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.TodoLineDraft
import com.minddump.core.domain.FlashCapsule
import com.minddump.core.domain.TodoItem
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class TodoUseCasesTest {

    private lateinit var capsuleRepository: CapsuleRepository
    private lateinit var todoUseCases: TodoUseCases

    private val fixedNow: Long = 1718452800000L

    @Before
    fun setup() {
        capsuleRepository = mockk(relaxUnitFun = true)
        todoUseCases = TodoUseCases(capsuleRepository)
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    private fun capsule(
        id: String = "c1",
        capsuleType: String = "FLASH",
    ): FlashCapsule = FlashCapsule(
        id = id,
        content = "Test note",
        capsuleType = capsuleType,
        inputMethod = "MANUAL",
        triggerSource = "web",
        createdAt = fixedNow,
        updatedAt = fixedNow,
        deletedAt = null,
        syncStatus = "LOCAL_ONLY",
        contentMode = "NOTE",
        tags = null,
        attributionSource = null,
    )

    // ======================================================================
    // replaceTodoItems — batch replace via formatted input
    // ======================================================================

    @Test
    fun `replaceTodoItems parses lines and replaces all items`() = runBlocking {
        val lines = listOf(TodoLineDraft("Task A", false), TodoLineDraft("Task B", true))
        val capsule = capsule(id = "c1", capsuleType = "TODO")
        coEvery { capsuleRepository.getById("c1") } returns capsule
        coEvery {
            capsuleRepository.replaceTodoItems(eq("c1"), any<List<TodoLineDraft>>(), eq("TODO"))
        } returns Result.success(Unit)

        val result = todoUseCases.replaceTodoItems("c1", lines)

        assertEquals(Result.success(Unit), result)
        coVerify {
            capsuleRepository.replaceTodoItems(eq("c1"), match { l ->
                l.size == 2 && l[0].text == "Task A" && !l[0].isDone &&
                    l[1].text == "Task B" && l[1].isDone
            }, eq("TODO"))
        }
    }

    @Test
    fun `replaceTodoItems returns error on repository failure`() = runBlocking {
        val lines = listOf(TodoLineDraft("Task", false))
        coEvery { capsuleRepository.getById("c1") } returns capsule(id = "c1")
        coEvery { capsuleRepository.replaceTodoItems(any(), any(), any()) } returns
            Result.failure(Exception("replace_failed"))

        val result = todoUseCases.replaceTodoItems("c1", lines)
        assert(result.isFailure)
    }

    // ======================================================================
    // toggleTodoDone — toggle by item ID
    // ======================================================================

    @Test
    fun `toggleTodoDone calls toggleTodoItemDone with correct params`() = runBlocking {
        coEvery { capsuleRepository.toggleTodoItemDone(itemId = 42L, isDone = true) } returns
            Result.success(Unit)

        val result = todoUseCases.toggleTodoDone(42L, true)

        assertEquals(Result.success(Unit), result)
        coVerify { capsuleRepository.toggleTodoItemDone(itemId = 42L, isDone = true) }
    }

    // ======================================================================
    // addTodoItem — add line to existing capsule
    // ======================================================================

    @Test
    fun `addTodoItem adds line to existing capsule`() = runBlocking {
        coEvery { capsuleRepository.getById("c1") } returns capsule()
        every { capsuleRepository.observeTodoItems("c1") } returns flowOf(
            listOf(
                TodoItem(id = 1L, capsuleId = "c1", content = "Existing", sortOrder = 0, isDone = false, doneAt = null),
            ),
        )
        coEvery { capsuleRepository.replaceTodoItems(eq("c1"), any<List<TodoLineDraft>>(), eq("FLASH")) } returns
            Result.success(Unit)

        val result = todoUseCases.addTodoItem("c1", "New item")

        assertEquals("New item", result?.text)
        assertEquals(false, result?.completed)
        assertEquals(1, result?.order)
    }

    @Test
    fun `addTodoItem returns null for missing capsule`() = runBlocking {
        coEvery { capsuleRepository.getById("missing") } returns null

        val result = todoUseCases.addTodoItem("missing", "text")
        assertNull(result)
    }

    // ======================================================================
    // toggleTodoItem — toggle by index
    // ======================================================================

    @Test
    fun `toggleTodoItem flips done state at index`() = runBlocking {
        every { capsuleRepository.observeTodoItems("c1") } returns flowOf(
            listOf(
                TodoItem(id = 10L, capsuleId = "c1", content = "A", sortOrder = 0, isDone = false, doneAt = null),
                TodoItem(id = 11L, capsuleId = "c1", content = "B", sortOrder = 1, isDone = true, doneAt = null),
            ),
        )
        coEvery { capsuleRepository.toggleTodoItemDone(itemId = 10L, isDone = true) } returns Result.success(Unit)

        todoUseCases.toggleTodoItem("c1", 0)
        coVerify { capsuleRepository.toggleTodoItemDone(itemId = 10L, isDone = true) }
    }

    @Test
    fun `toggleTodoItem out-of-range index does nothing`() = runBlocking {
        every { capsuleRepository.observeTodoItems("c1") } returns flowOf(emptyList())

        todoUseCases.toggleTodoItem("c1", 99)
        coVerify(exactly = 0) { capsuleRepository.toggleTodoItemDone(any(), any()) }
    }

    // ======================================================================
    // updateTodoItem — replace text at index
    // ======================================================================

    @Test
    fun `updateTodoItem replaces text at given index`() = runBlocking {
        every { capsuleRepository.observeTodoItems("c1") } returns flowOf(
            listOf(
                TodoItem(id = 1L, capsuleId = "c1", content = "Old", sortOrder = 0, isDone = false, doneAt = null),
            ),
        )
        coEvery { capsuleRepository.replaceTodoItems(eq("c1"), any<List<TodoLineDraft>>(), eq("TODO")) } returns
            Result.success(Unit)

        todoUseCases.updateTodoItem("c1", 0, "New text")
        coVerify {
            capsuleRepository.replaceTodoItems(eq("c1"), match { lines ->
                lines.size == 1 && lines[0].text == "New text"
            }, eq("TODO"))
        }
    }

    @Test
    fun `updateTodoItem out-of-range index does nothing`() = runBlocking {
        every { capsuleRepository.observeTodoItems("c1") } returns flowOf(
            listOf(TodoItem(id = 1L, capsuleId = "c1", content = "Only", sortOrder = 0, isDone = false, doneAt = null)),
        )

        todoUseCases.updateTodoItem("c1", 5, "New")
        coVerify(exactly = 0) { capsuleRepository.replaceTodoItems(any(), any(), any()) }
    }

    // ======================================================================
    // deleteTodoItem — remove item at index
    // ======================================================================

    @Test
    fun `deleteTodoItem removes item at index`() = runBlocking {
        every { capsuleRepository.observeTodoItems("c1") } returns flowOf(
            listOf(
                TodoItem(id = 1L, capsuleId = "c1", content = "Keep", sortOrder = 0, isDone = false, doneAt = null),
                TodoItem(id = 2L, capsuleId = "c1", content = "Remove", sortOrder = 1, isDone = false, doneAt = null),
            ),
        )
        coEvery { capsuleRepository.replaceTodoItems(eq("c1"), any<List<TodoLineDraft>>(), eq("TODO")) } returns
            Result.success(Unit)

        todoUseCases.deleteTodoItem("c1", 1)
        coVerify {
            capsuleRepository.replaceTodoItems(eq("c1"), match { lines ->
                lines.size == 1 && lines[0].text == "Keep"
            }, eq("TODO"))
        }
    }

    @Test
    fun `deleteTodoItem out-of-range index does nothing`() = runBlocking {
        every { capsuleRepository.observeTodoItems("c1") } returns flowOf(
            listOf(TodoItem(id = 1L, capsuleId = "c1", content = "Only", sortOrder = 0, isDone = false, doneAt = null)),
        )

        todoUseCases.deleteTodoItem("c1", 5)
        coVerify(exactly = 0) { capsuleRepository.replaceTodoItems(any(), any(), any()) }
    }

    // ======================================================================
    // reorderTodoItems — move item from index A to B
    // ======================================================================

    @Test
    fun `reorderTodoItems moves item from index A to B`() = runBlocking {
        every { capsuleRepository.observeTodoItems("c1") } returns flowOf(
            listOf(
                TodoItem(id = 1L, capsuleId = "c1", content = "A", sortOrder = 0, isDone = false, doneAt = null),
                TodoItem(id = 2L, capsuleId = "c1", content = "B", sortOrder = 1, isDone = false, doneAt = null),
                TodoItem(id = 3L, capsuleId = "c1", content = "C", sortOrder = 2, isDone = false, doneAt = null),
            ),
        )
        coEvery { capsuleRepository.replaceTodoItems(eq("c1"), any<List<TodoLineDraft>>(), eq("TODO")) } returns
            Result.success(Unit)

        todoUseCases.reorderTodoItems("c1", 0, 2)
        coVerify {
            capsuleRepository.replaceTodoItems(eq("c1"), match { lines ->
                lines.size == 3 && lines[0].text == "B" && lines[1].text == "C" && lines[2].text == "A"
            }, eq("TODO"))
        }
    }

    @Test
    fun `reorderTodoItems out-of-range indices does nothing`() = runBlocking {
        every { capsuleRepository.observeTodoItems("c1") } returns flowOf(
            listOf(TodoItem(id = 1L, capsuleId = "c1", content = "A", sortOrder = 0, isDone = false, doneAt = null)),
        )

        todoUseCases.reorderTodoItems("c1", 5, 0)
        todoUseCases.reorderTodoItems("c1", 0, 5)
        coVerify(exactly = 0) { capsuleRepository.replaceTodoItems(any(), any(), any()) }
    }
}
