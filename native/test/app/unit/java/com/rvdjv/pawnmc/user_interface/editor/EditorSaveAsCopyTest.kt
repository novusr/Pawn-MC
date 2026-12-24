package com.rvdjv.pawnmc.user_interface.editor

import androidx.lifecycle.ViewModelStore
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import com.rvdjv.pawnmc.user_interface.editor.xedapi.EditorViewModel
import kotlinx.coroutines.Dispatchers as CoroutineDispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Save As picks a name the user chose: no extension gate, and an existing name becomes
 * `nama - copy1`, `nama - copy2`, ... instead of overwriting.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EditorSaveAsCopyTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var viewModel: EditorViewModel
    private val viewModelStore = ViewModelStore()

    @Before
    fun setUp() {
        CoroutineDispatchers.setMain(CoroutineDispatchers.Unconfined)
        viewModel = EditorViewModel("")
        viewModelStore.put("editor", viewModel)
        viewModelStore.put("workspace", viewModel.workspace)
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        runCatching { CoroutineDispatchers.resetMain() }
        runCatching { ContentConfig.resetInstanceForTest() }
    }

    @Test
    fun `an unused name is returned unchanged`() {
        val dir = tempFolder.newFolder("saveas")
        assertEquals("main.pwn", viewModel.uniqueSaveAsName("main.pwn", dir))
    }

    @Test
    fun `a taken name gets the copy suffix with the first free index`() {
        val dir = tempFolder.newFolder("saveas")
        File(dir, "main.pwn").writeText("a")

        assertEquals("main - copy1.pwn", viewModel.uniqueSaveAsName("main.pwn", dir))

        File(dir, "main - copy1.pwn").writeText("b")
        assertEquals("main - copy2.pwn", viewModel.uniqueSaveAsName("main.pwn", dir))

        File(dir, "main - copy2.pwn").writeText("c")
        assertEquals("main - copy3.pwn", viewModel.uniqueSaveAsName("main.pwn", dir))
    }

    @Test
    fun `a name without an extension still gets a copy suffix`() {
        val dir = tempFolder.newFolder("saveas")
        File(dir, "notes").writeText("n")
        assertEquals("notes - copy1", viewModel.uniqueSaveAsName("notes", dir))
    }
}
