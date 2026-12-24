package dev.kui.tasks

import dev.kui.ui.components.toast.KuiToasterState
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopDropTest {
    private class TextTransferable(private val text: String) : Transferable {
        override fun getTransferDataFlavors() = arrayOf(DataFlavor.stringFlavor)
        override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == DataFlavor.stringFlavor
        override fun getTransferData(flavor: DataFlavor): Any = text
    }

    private class FileTransferable(private val files: List<File>) : Transferable {
        override fun getTransferDataFlavors() = arrayOf(DataFlavor.javaFileListFlavor)
        override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == DataFlavor.javaFileListFlavor
        override fun getTransferData(flavor: DataFlavor): Any = files
    }

    @Test fun textDropUsesQuickAddPerLineAndLimit() {
        val store = TaskStore(MemoryStore()) { 500 }
        val toaster = KuiToasterState()
        val handled = DesktopTransfer.handleDrop(store, toaster, TextTransferable("\nOne\n\nTwo !3 #tag @生活\n"), now = 500)
        assertTrue(handled)
        val tasks = store.state.value.visibleTasks()
        assertEquals(listOf("One", "Two"), tasks.map { it.title })
        assertEquals(3, tasks[1].priority)
        assertEquals(listOf("tag"), tasks[1].tags)
        assertEquals(INBOX_ID, tasks[1].listId)

        val many = (1..55).joinToString("\n") { "Task $it" }
        val limited = TaskStore(MemoryStore()) { 1000 }
        DesktopTransfer.handleDrop(limited, KuiToasterState(), TextTransferable(many), now = 1000)
        assertEquals(MAX_DROP_TASKS, limited.state.value.visibleTasks().size)
    }

    @Test fun fileDropImportsJsonAndTextAndReportsInvalid() {
        val dir = Files.createTempDirectory("kui-drop-test")
        try {
            val store = TaskStore(MemoryStore()) { 100 }
            val toaster = KuiToasterState()
            val backup = AppState(
                tasks = listOf(Task("json-1", INBOX_ID, "From backup", createdAt = 1, updatedAt = 2)),
            )
            val jsonFile = dir.resolve("backup.json").toFile().apply {
                writeText(TaskTransfer.encodeBackup(backup, now = 1))
            }
            val textFile = dir.resolve("tasks.txt").toFile().apply {
                writeText("From text !2 #drop\n\nSecond text line\n")
            }
            val badFile = dir.resolve("bad.json").toFile().apply { writeText("{broken") }
            val otherFile = dir.resolve("notes.csv").toFile().apply { writeText("a,b") }

            assertTrue(DesktopTransfer.handleDrop(store, toaster, FileTransferable(listOf(jsonFile, textFile, badFile, otherFile)), now = 100))
            val titles = store.state.value.visibleTasks().map { it.title }.toSet()
            assertEquals(setOf("From backup", "From text", "Second text line"), titles)
            assertEquals(2, store.state.value.visibleTasks().first { it.title == "From text" }.priority)
            assertEquals(listOf("drop"), store.state.value.visibleTasks().first { it.title == "From text" }.tags)

            assertFalse(DesktopTransfer.isAcceptedTransferable(object : Transferable {
                override fun getTransferDataFlavors() = emptyArray<DataFlavor>()
                override fun isDataFlavorSupported(flavor: DataFlavor) = false
                override fun getTransferData(flavor: DataFlavor): Any = error("none")
            }))
        } finally {
            dir.toFile().deleteRecursively()
        }
    }
}
