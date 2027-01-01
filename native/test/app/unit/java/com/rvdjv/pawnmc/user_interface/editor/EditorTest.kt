package com.rvdjv.pawnmc.user_interface.editor

import com.rvdjv.pawnmc.apps_data.data_syntax.PawnRegistry
import com.rvdjv.pawnmc.apps_data.data_syntax.InternDat
import com.rvdjv.pawnmc.user_interface.editor.syntax.CodeSymbols
import com.rvdjv.pawnmc.user_interface.editor.workspace.MAX_OPEN_WORKSPACES
import com.rvdjv.pawnmc.user_interface.editor.workspace.OpenDocument
import com.rvdjv.pawnmc.user_interface.editor.workspace.Workspace
import com.rvdjv.pawnmc.user_interface.editor.workspace.WorkspaceNode
import com.rvdjv.pawnmc.user_interface.editor.workspace.WorkspaceSession
import com.rvdjv.pawnmc.user_interface.editor.workspace.normalizeNewPawnFileName
import com.rvdjv.pawnmc.user_interface.editor.workspace.normalizeNewFolderName
import com.rvdjv.pawnmc.user_interface.editor.portal.PortalCommandParser
import com.rvdjv.pawnmc.user_interface.editor.portal.PortalText
import com.rvdjv.pawnmc.user_interface.editor.xedapi.EditorViewModel
import com.rvdjv.pawnmc.apps_data.data_config.AppStorage
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import com.rvdjv.pawnmc.user_interface.editor.xedapi.LINE_COLUMN_SEPARATOR
import com.rvdjv.pawnmc.user_interface.editor.xedapi.cursorPositionLabel
import com.rvdjv.pawnmc.user_interface.editor.xedapi.resolveEditorActiveFilePath
import com.rvdjv.pawnmc.user_interface.editor.xedapi.resolveJumpColumn
import com.rvdjv.pawnmc.user_interface.main.shouldRestoreLastSelectedFile
import kotlinx.coroutines.Dispatchers as CoroutineDispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class EditorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Before
    fun setMainDispatcher() {
        // A previous test class can leave the main dispatcher installed when its
        // own @After never ran (class-level failure), and setMain then throws
        // IllegalStateException - the "new Pawn file names" test reported exactly
        // that from this line. Resetting first makes the install unconditional.
        runCatching { CoroutineDispatchers.resetMain() }
        CoroutineDispatchers.setMain(CoroutineDispatchers.Unconfined)
        AppStorage.sharedStorageRootOverride = { tempFolder.root }
    }

    @After
    fun resetMainDispatcher() {
        // Teardown must never mask the reason the test body failed.
        runCatching { CoroutineDispatchers.resetMain() }
        AppStorage.sharedStorageRootOverride = null
    }

    @Test
    fun `line column label uses a compact separator`() {
        assertEquals("-", LINE_COLUMN_SEPARATOR)
    }

    @Test
    fun `status bar converts a zero based caret to one based display`() {
        // Sora reports the caret on line index 3 / column index 6 for the
        // fourth line, seventh column; the bar must print "4-7", not "5-7".
        assertEquals("4-7", cursorPositionLabel(line = 3, column = 6))
        assertEquals("1-1", cursorPositionLabel(line = 0, column = 0))
        assertEquals("12-1", cursorPositionLabel(line = 11, column = 0))
    }

    @Test
    fun `verifies Pawn keywords and directives in registry`() {
        assertTrue(PawnRegistry.isKeyword("new"))
        assertTrue(PawnRegistry.isKeyword("stock"))
        assertTrue(PawnRegistry.isKeyword("public"))
        assertTrue(PawnRegistry.isKeyword("forward"))
        assertTrue(PawnRegistry.isKeyword("return"))

        assertTrue(PawnRegistry.isDirective("include"))
        assertTrue(PawnRegistry.isDirective("#include"))
        assertTrue(PawnRegistry.isDirective("define"))
        assertTrue(PawnRegistry.isDirective("#pragma"))

        assertTrue(PawnRegistry.isType("Float"))
        assertTrue(PawnRegistry.isType("bool"))

        assertTrue(PawnRegistry.isConstant("INVALID_PLAYER_ID"))
        assertTrue(PawnRegistry.isConstant("MAX_PLAYERS"))
    }

    @Test
    fun `verifies extended keywords and directives`() {
        listOf(
            "assert", "break", "case", "char", "const", "continue", "default",
            "defined", "do", "else", "emit", "__emit", "enum", "exit", "for",
            "forward", "goto", "hook", "if", "native", "new", "operator", "public", "return",
            "sizeof", "sleep", "state", "static", "stock", "switch", "tagof", "while"
        ).forEach { assertTrue("keyword $it", PawnRegistry.isKeyword(it)) }

        listOf("*begin", "*end", "*then").forEach {
            assertTrue("keyword $it", PawnRegistry.isKeyword(it))
        }

        listOf(
            "#assert", "#define", "#else", "#elseif", "#emit", "#endif", "#endinput",
            "#endscript", "#error", "#file", "#if", "#include", "#line", "#pragma",
            "#tryinclude", "#undef", "#warning"
        ).forEach { assertTrue("directive $it", PawnRegistry.isDirective(it)) }
    }

    @Test
    fun `native is a highlighted keyword with autocomplete`() {
        assertTrue(PawnRegistry.isKeyword("native"))
        assertTrue(PawnRegistry.getCompletions("nat").any { it.name == "native" })
    }

    @Test
    fun `hook is a highlighted keyword with autocomplete`() {
        assertTrue(PawnRegistry.isKeyword("hook"))
        assertTrue(PawnRegistry.getCompletions("ho").any { it.name == "hook" })
    }

    @Test
    fun `verifies operator tokens`() {
        listOf(
            "*=", "/=", "%=", "+=", "-=", "<<=", ">>>=", ">>=", "&=", "^=", "|=",
            "||", "&&", "==", "!=", "<=", ">=", "<<", ">>>", ">>", "++", "--",
            "...", "..", "::"
        ).forEach { assertTrue("operator $it", PawnRegistry.isOperator(it)) }

        assertFalse(PawnRegistry.isOperator("=+"))
        assertFalse(PawnRegistry.isOperator(""))
    }

    @Test
    fun `verifies longest operator is matched first`() {
        assertEquals(">>>=", PawnRegistry.LONG_OPERATORS.first())
        assertEquals(4, PawnRegistry.LONG_OPERATORS.first().length)
        assertTrue(PawnRegistry.LONG_OPERATORS.contains(">>="))
        assertTrue(PawnRegistry.LONG_OPERATORS.none { it.length == 1 })
    }

    @Test
    fun `verifies operator heads cover every operator character`() {
        assertTrue(PawnRegistry.OPERATOR_HEADS.containsAll("+-*/%=<>!&|^~?:,;".toList()))
    }

    @Test
    fun `verifies official SA-MP functions and callbacks`() {
        assertTrue(PawnRegistry.isFunction("OnGameModeInit"))
        assertTrue(PawnRegistry.isFunction("OnPlayerConnect"))
        assertTrue(PawnRegistry.isFunction("SendClientMessage"))
        assertTrue(PawnRegistry.isFunction("SetPlayerPos"))
        assertTrue(PawnRegistry.isFunction("format"))
        assertTrue(PawnRegistry.isFunction("strlen"))

        assertFalse(PawnRegistry.isFunction("nonExistentFakeFunction123"))
    }

    @Test
    fun `verifies include symbols resolve as functions`() {
        // Symbols that only exist in the include table.
        assertTrue(PawnRegistry.isFunction("CreatePlayerObject"))
        assertTrue(PawnRegistry.isFunction("SHA256_PassHash"))
        assertTrue(PawnRegistry.isFunction("GetPlayerVehicleSeat"))
        assertTrue(PawnRegistry.isFunction("deleteproperty"))
        assertTrue(PawnRegistry.isFunction("floatpower"))
        assertTrue(PawnRegistry.isFunction("uuencode"))
        assertTrue(PawnRegistry.isFunction("gettime"))
        assertTrue(PawnRegistry.isFunction("OnPlayerUpdate"))
        assertTrue(PawnRegistry.isFunction("OnVehicleSpawn"))
    }

    @Test
    fun `verifies autocompletion covers include natives`() {
        val actorCompletions = PawnRegistry.getCompletions("CreateActor")
        assertTrue(actorCompletions.any { it.name == "CreateActor" })

        val propCompletions = PawnRegistry.getCompletions("deletepro")
        assertTrue(propCompletions.any { it.name == "deleteproperty" })

        val updateCompletions = PawnRegistry.getCompletions("OnPlayerUp")
        assertTrue(updateCompletions.any { it.name == "OnPlayerUpdate" })
    }

    @Test
    fun `finds local function declarations and ignores comments strings and registry conflicts`() {
        val source = """
            // stock commentedOut() {}
            /* public alsoCommentedOut() {} */
            stock abc(value, const name[]) {
                return 1;
            }
            public Float:OnReady(playerid) {}
            forward OnLoaded();
            native localNative(value);
            stock strcat(custom[]) { return 1; }
            new sample[] = "stock insideString() {";
        """.trimIndent()

        val functions = CodeSymbols.functions(source)

        assertEquals(listOf("abc", "OnReady", "OnLoaded", "localNative"), functions.map { it.name })
        assertTrue(functions.first().description.contains("stock abc(value, const name[])"))
        assertFalse(functions.any { it.name == "strcat" })
    }

    @Test
    fun `cancels local function scanning when a newer document edit supersedes it`() {
        var cancellationChecks = 0
        val functions = CodeSymbols.functions(" ".repeat(32 * 1024)) {
            cancellationChecks++
            cancellationChecks > 2
        }

        assertNull(functions)
        assertEquals(3, cancellationChecks)
    }

    @Test
    fun `verifies autocompletion covers operators and keywords`() {
        assertTrue(PawnRegistry.getCompletions(">>>").any { it.name == ">>>" })
        assertTrue(PawnRegistry.getCompletions("==").any { it.name == "==" })
        assertTrue(PawnRegistry.getCompletions("swit").any { it.name == "switch" })
        assertTrue(PawnRegistry.getCompletions("defin").any { it.name == "defined" })
        assertTrue(PawnRegistry.getCompletions("#try").any { it.name == "#tryinclude" })
    }

    @Test
    fun `verifies empty prefix yields no completions`() {
        assertTrue(PawnRegistry.getCompletions("").isEmpty())
        assertTrue(PawnRegistry.getCompletions("   ").isEmpty())
    }

    @Test
    fun `verifies autocompletion suggestions from registry`() {
        val sendCompletions = PawnRegistry.getCompletions("Send")
        assertTrue(sendCompletions.isNotEmpty())
        assertTrue(sendCompletions.any { it.name == "SendClientMessage" })
        assertTrue(sendCompletions.any { it.name == "SendClientMessageToAll" })

        val directiveCompletions = PawnRegistry.getCompletions("#inc")
        assertTrue(directiveCompletions.any { it.name == "#include" })
    }

    @Test
    fun `verifies file reading and direct save in EditorViewModel`() {
        val testFile = tempFolder.newFile("main.pwn")
        testFile.writeText("#include <a_samp>\n\nmain() {\n    print(\"Hello World\");\n}\n")

        val viewModel = EditorViewModel(testFile.absolutePath)
        assertEquals("main.pwn", viewModel.fileName)
        assertFalse(viewModel.hasUnsavedChanges)

        viewModel.onContentChanged("#include <a_samp>\n\nmain() {\n    print(\"Updated World\");\n}\n")
        assertTrue(viewModel.hasUnsavedChanges)

        val updatedContent = "#include <a_samp>\n\nmain() {\n    print(\"Saved Directly\");\n}\n"
        viewModel.onContentChanged(updatedContent)
        runBlocking {
            val success = viewModel.saveFileSync(updatedContent)
            assertTrue(success)
        }

        val diskContent = testFile.readText()
        assertEquals(updatedContent, diskContent)
        assertFalse(viewModel.hasUnsavedChanges)
    }

    @Test
    fun `shared starter pawn template can be edited and saved`() {
        val templateFile = AppStorage.pawnTemplateFile(tempFolder.root)
        templateFile.parentFile?.mkdirs()
        templateFile.writeText("main() { print(\"starter\"); }")

        val viewModel = EditorViewModel(templateFile.absolutePath)
        val editedContent = "main() { print(\"edited starter\"); }"
        viewModel.onContentChanged(editedContent)

        assertTrue(viewModel.hasUnsavedChanges)
        runBlocking {
            assertTrue(viewModel.saveFileSync(editedContent))
        }
        assertEquals(editedContent, templateFile.readText())
    }

    @Test
    fun `workspace starter pawn template can be edited and saved`() {
        val templateFile = AppStorage.pawnTemplateFile(tempFolder.root)
        templateFile.parentFile?.mkdirs()
        templateFile.writeText("main() { print(\"starter\"); }")
        val document = OpenDocument(templateFile)
        val editedContent = "main() { print(\"workspace edit\"); }"

        document.updateContent(editedContent)
        assertTrue(document.isDirty)
        runBlocking {
            assertTrue(WorkspaceSession().saveDocument(document))
        }

        assertEquals(editedContent, templateFile.readText())
        assertFalse(document.isDirty)
    }

    @Test
    fun `visible standalone template remains the active compile source with a workspace open`() {
        val templatePath = AppStorage.pawnTemplateFile(tempFolder.root).absolutePath
        val workspaceFilePath = File(tempFolder.root, "workspace/main.pwn").absolutePath

        assertEquals(
            templatePath,
            resolveEditorActiveFilePath(
                workspaceFilePath = null,
                standaloneFilePath = templatePath,
                standaloneFileVisible = true,
                workspaceOpen = true
            )
        )
        assertEquals(
            workspaceFilePath,
            resolveEditorActiveFilePath(
                workspaceFilePath = workspaceFilePath,
                standaloneFilePath = templatePath,
                standaloneFileVisible = true,
                workspaceOpen = true
            )
        )
        assertNull(
            resolveEditorActiveFilePath(
                workspaceFilePath = null,
                standaloneFilePath = templatePath,
                standaloneFileVisible = false,
                workspaceOpen = true
            )
        )
    }

    @Test
    fun `internal temporary starter cannot be saved and never becomes dirty`() {
        val temporaryFile = tempFolder.newFile("normal.pwn")
        val originalContent = "main() { print(\"temporary\"); }"
        temporaryFile.writeText(originalContent)

        val viewModel = EditorViewModel(
            initialFilePath = temporaryFile.absolutePath,
            initialIsTemporaryFile = true
        )
        val editedContent = "main() { print(\"edited\"); }"
        viewModel.onContentChanged(editedContent)

        assertTrue(viewModel.isTemporaryFile)
        assertFalse(viewModel.hasUnsavedChanges)
        runBlocking {
            assertFalse(viewModel.saveFileSync(editedContent))
        }
        assertEquals(originalContent, temporaryFile.readText())
    }

    @Test
    fun `workspace document stays dirty when newer edits arrive during save`() {
        val document = OpenDocument(tempFolder.newFile("workspace.pwn"))
        document.updateContent("saved snapshot")
        document.markSaved("saved snapshot")

        document.updateContent("newer unsaved edit")
        document.markSaved("saved snapshot")

        assertTrue(document.isDirty)
    }

    @Test
    fun `remembered workspace prevents restoring stale standalone unit file`() {
        assertFalse(shouldRestoreLastSelectedFile(workspaceAvailable = true))
        assertTrue(shouldRestoreLastSelectedFile(workspaceAvailable = false))
    }

    @Test
    fun `editor view model builds without a context so tests need no Android runtime`() {
        val viewModel = EditorViewModel("")
        assertFalse(viewModel.workspace.isWorkspaceOpen)
    }

    @Test
    fun `workspace folder opens without activating any previously selected file`() {
        val root = tempFolder.newFolder("empty-workspace")
        val staleStarter = File(tempFolder.root, "TMP/normal.pwn").apply {
            parentFile?.mkdirs()
            writeText("main() { print(\"stale\"); }")
        }
        assertTrue(staleStarter.isFile)

        val session = WorkspaceSession()
        session.openWorkspace(root)
        val workspace = session.activeWorkspace
        assertTrue(session.isWorkspaceOpen)
        assertTrue(workspace?.documents?.isEmpty() == true)
        assertEquals(null, workspace?.activeDocument)
        assertEquals(root.absolutePath, workspace?.root?.absolutePath)
    }

    @Test
    fun `workspace folders stay open for the life of the session and respect the limit`() {
        val session = WorkspaceSession()
        assertFalse(session.isWorkspaceOpen)

        val first = tempFolder.newFolder("gamemodes")
        val second = tempFolder.newFolder("scriptfiles")
        val third = tempFolder.newFolder("pawno")
        val fourth = tempFolder.newFolder("filterscripts")

        listOf(first, second, third).forEach { session.openWorkspace(it) }
        assertEquals(3, session.openWorkspaces.size)
        assertEquals(third.absolutePath, session.activeWorkspace?.root?.absolutePath)

        // The fourth folder is refused, and the refusal is reported instead of
        // silently dropping a folder the user picked.
        session.openWorkspace(fourth)
        assertEquals(3, session.openWorkspaces.size)
        assertEquals(MAX_OPEN_WORKSPACES, session.openWorkspaces.size)
        assertTrue(session.statusMessage?.contains("close one first") == true)

        // Reopening an already open folder just brings it to the front, no duplicate.
        session.openWorkspace(first)
        assertEquals(3, session.openWorkspaces.size)
        assertEquals(first.absolutePath, session.activeWorkspace?.root?.absolutePath)

        // Closing it again frees a slot for the folder that was refused.
        session.closeWorkspace(session.activeWorkspace!!)
        assertEquals(2, session.openWorkspaces.size)
        session.openWorkspace(fourth)
        assertEquals(3, session.openWorkspaces.size)
        assertTrue(session.openWorkspaces.any { it.root.absolutePath == fourth.absolutePath })
    }

    @Test
    fun `workspace folder must be a folder and missing folders are pruned`() {
        val session = WorkspaceSession()
        val notAFolder = tempFolder.newFile("main.pwn")

        // Positive control: without a successful open, the rest of the test would pass
        // by failing for the wrong reason (missing root folder instead of a refused file).
        val control = tempFolder.newFolder("control")
        session.openWorkspace(control)
        assertTrue("workspace session never opened a real folder", session.isWorkspaceOpen)
        session.closeWorkspace(session.activeWorkspace!!)

        session.openWorkspace(notAFolder)
        assertFalse(session.isWorkspaceOpen)
        assertTrue(session.statusMessage?.startsWith("Not a folder") == true)

        val gone = tempFolder.newFolder("removed")
        session.openWorkspace(gone)
        assertTrue(session.isWorkspaceOpen)

        assertTrue(gone.deleteRecursively())
        assertEquals(1, session.closeMissingWorkspaces())
        assertFalse(session.isWorkspaceOpen)
        assertEquals(null, session.activeWorkspace)
    }

    @Test
    fun `close missing workspace keeps active file buffer as a tab`() {
        val session = WorkspaceSession()
        val gone = tempFolder.newFolder("gone")
        val alive = tempFolder.newFolder("alive")
        val server = File(alive, "Server.pwn")
        server.writeText("main() { return 1; }\n")
        session.openWorkspace(gone)
        val workspace = session.activeWorkspace!!
        val document = OpenDocument(server)
        document.markSaved("main() { return 1; }\n")
        document.updateContent("main() { return 2; }\n")
        workspace.addDocument(document)
        workspace.activate(server.absolutePath)
        assertTrue(gone.deleteRecursively())

        assertEquals(1, session.closeMissingWorkspaces())

        assertTrue(session.isWorkspaceOpen)
        assertEquals(server.absolutePath, session.activeDocument?.file?.absolutePath)
        assertEquals("main() { return 2; }\n", session.activeDocument?.content)
        assertTrue(session.activeDocument?.isDirty == true)
        assertEquals(server.absolutePath, session.activeWorkspace?.documents?.firstOrNull()?.file?.absolutePath)
    }

    @Test
    fun `closing every workspace leaves an empty session`() {
        val session = WorkspaceSession()
        session.openWorkspace(tempFolder.newFolder("gamemodes"))
        session.openWorkspace(tempFolder.newFolder("scriptfiles"))
        assertEquals(2, session.openWorkspaces.size)

        session.closeAllWorkspaces()
        assertFalse(session.isWorkspaceOpen)
        assertEquals(0, session.openWorkspaces.size)
        assertEquals(null, session.activeWorkspace)
    }

    @Test
    fun `workspace tree lists folders before files and collapses folders`() {
        val root = tempFolder.newFolder("tree")
        File(root, "zulu.pwn").writeText("zulu")
        File(root, "alpha.pwn").writeText("alpha")
        File(root, "sub").mkdirs()
        File(root, "sub/inner.pwn").writeText("inner")
        File(root, "notes.txt").writeText("plain notes")

        val session = WorkspaceSession()
        session.openWorkspace(root)

        // The scan runs on Dispatchers.IO, so wait for it rather than racing it.
        val workspace = session.activeWorkspace!!
        val tree = waitForTree(session, workspace)
        val names = tree.map { it.file.name }

        assertEquals(listOf("sub", "alpha.pwn", "notes.txt", "zulu.pwn"), names)

        val sub = tree.first()
        assertTrue(sub.isDirectory)
        assertEquals(listOf("inner.pwn"), sub.children.map { it.file.name })

        workspace.toggleFolder(sub)
        assertFalse(workspace.isExpanded(sub))

        workspace.toggleFolder(sub)
        assertTrue(workspace.isExpanded(sub))
    }

    /** Polls until the background scan of [workspace] has landed. */
    private fun waitForTree(
        session: WorkspaceSession,
        workspace: Workspace
    ): List<WorkspaceNode> {
        repeat(200) {
            if (workspace.tree.isNotEmpty()) return workspace.tree
            Thread.sleep(10)
        }
        session.refreshTree(workspace)
        repeat(200) {
            if (workspace.tree.isNotEmpty()) return workspace.tree
            Thread.sleep(10)
        }
        return workspace.tree
    }

    @Test
    fun `new Pawn file names default to pwn and reject paths or unsupported extensions`() {
        assertEquals("new_mode.pwn", normalizeNewPawnFileName("new_mode"))
        assertEquals("library.inc", normalizeNewPawnFileName("library.inc"))
        assertEquals(null, normalizeNewPawnFileName("../outside.pwn"))
        assertEquals(null, normalizeNewPawnFileName("notes.txt"))
        assertEquals(null, normalizeNewPawnFileName(" "))
    }

    @Test
    fun `new folder names reject paths and invalid directory entries`() {
        assertEquals("gamemodes", normalizeNewFolderName("gamemodes"))
        assertEquals(null, normalizeNewFolderName("../outside"))
        assertEquals(null, normalizeNewFolderName("folder/name"))
        assertEquals(null, normalizeNewFolderName(".."))
        assertEquals(null, normalizeNewFolderName(" "))
    }

    @Test
    fun `jump column converts one-based input and falls back to column zero`() {
        assertEquals(0, resolveJumpColumn("1", 10))
        assertEquals(2, resolveJumpColumn("3", 10))
        assertEquals(0, resolveJumpColumn(null, 10))
        assertEquals(0, resolveJumpColumn("0", 10))
        assertEquals(0, resolveJumpColumn("12", 10))
        assertEquals(0, resolveJumpColumn("invalid", 10))
    }

    @Test
    fun `portal tokenizer supports quoted paths without shell expansion`() {
        assertEquals(
            listOf("pawncc", "gamemodes/test mode.pwn", "-d=3"),
            PortalCommandParser.tokenize("pawncc \"gamemodes/test mode.pwn\" -d=3")
        )
        assertEquals(null, PortalCommandParser.tokenize("pawncc \"unfinished path.pwn"))
        assertEquals(listOf("help"), PortalCommandParser.suggestions("h", "mode.pwn"))
        assertEquals(listOf("pawncc \"mode.pwn\" -d=3"), PortalCommandParser.suggestions("pawncc ", "mode.pwn"))
        assertEquals(listOf("clear"), PortalCommandParser.suggestions("cle", "mode.pwn"))
        /*
         * `celar` is a typo alias kept for users who hit it, not a suggestion: it is
         * accepted when dispatched but no longer offered in the grid, so typing `cel`
         * suggests `clear` only.
         */
        assertEquals(listOf("clear"), PortalCommandParser.suggestions("cel", "mode.pwn"))
        assertEquals(
            listOf("switch 3.10.7", "switch 3.10.11", "switch 3.10.12"),
            PortalCommandParser.suggestions("switch 3", "mode.pwn")
        )
    }

    @Test
    fun `portal suggestion grid is a 3x3 of commands that really exist`() {
        val grid = PortalCommandParser.commandGrid("mode.pwn")
        assertEquals(9, grid.size)
        assertEquals("docs", grid.first())
        assertTrue("ls must be offered, it is a real command", "ls" in grid)
        grid.forEach { cell ->
            val name = cell.substringBefore(' ')
            assertTrue("$name is dispatched by the portal", PortalCommandParser.isKnownCommand(cell))
        }

        // Without an open source there is no pawncc invocation to suggest, so the
        // last everyday command fills the ninth cell instead.
        val withoutSource = PortalCommandParser.commandGrid(null)
        assertEquals(9, withoutSource.size)
        assertTrue(withoutSource.none { it.startsWith("pawncc") })
    }

    @Test
    fun `portal suggestions cover every registered command by prefix`() {
        // Every registered command is reachable from the command registry, so the
        // suggestion list can never drift from the commands the portal dispatches.
        PortalCommandParser.commandNames.forEach { name ->
            val suggestions = PortalCommandParser.suggestions(name, null)
            assertTrue(
                "typing '$name' should suggest '$name', got $suggestions",
                suggestions.contains(name)
            )
        }
        // Typing a partial command matches every command sharing the prefix.
        assertEquals(listOf("help"), PortalCommandParser.suggestions("hel", null))
        assertEquals(listOf("pawncc"), PortalCommandParser.suggestions("pawncc", null))
        assertEquals(listOf("version"), PortalCommandParser.suggestions("ver", null))
        assertEquals(listOf("disnotify"), PortalCommandParser.suggestions("dis", null))
        // Suggestions follow the typed prefix as the input grows, and a full command
        // stays suggested so selecting it completes the input.
        assertTrue(PortalCommandParser.suggestions("da", null).contains("date"))
        assertTrue(PortalCommandParser.suggestions("d", null).isNotEmpty())
        assertTrue(PortalCommandParser.suggestions("no", null).contains("nostar"))
        assertEquals(emptyList<String>(), PortalCommandParser.suggestions("zzzz", null))
    }

    @Test
    fun `portal treats the extended commands as available and names near misses`() {
        listOf("ls", "whoami", "time", "date", "which pawncc", "deviceinfo", "version", "github", "disnotify")
            .forEach { assertTrue("$it should be recognized", PortalCommandParser.isKnownCommand(it)) }
        assertFalse(PortalCommandParser.isKnownCommand("lsfoo"))
        assertTrue("lss should point at ls", "ls" in PortalCommandParser.nearMisses("lss"))
        assertTrue("hep should point at help", "help" in PortalCommandParser.nearMisses("hep"))
        assertTrue(PortalCommandParser.isBuiltinCommand("help"))
        assertTrue(PortalCommandParser.isBuiltinCommand("celar"))
        assertFalse(PortalCommandParser.isBuiltinCommand("unknown"))
        /* Still dispatched, even though it is not suggested. */
        assertTrue(PortalCommandParser.isKnownCommand("celar"))
    }

    @Test
    fun `pawncc source is confined to workspace and Pawn files`() {
        val workspace = tempFolder.newFolder("workspace")
        val source = File(workspace, "mode.pwn").apply { writeText("main() {}") }
        val outside = tempFolder.newFile("outside.pwn")

        assertEquals(
            source.canonicalFile,
            PortalCommandParser.pawnccInvocation(listOf("mode.pwn", "-d=3"), workspace)?.source
        )
        assertEquals(null, PortalCommandParser.pawnccInvocation(emptyList(), workspace))
        assertEquals(null, PortalCommandParser.pawnccInvocation(listOf("-d=3"), workspace))
        assertEquals(null, PortalCommandParser.pawnccInvocation(listOf("../${outside.name}"), workspace))
        assertEquals(null, PortalCommandParser.pawnccInvocation(listOf("notes.txt"), workspace))
    }

    @Test
    fun `simulation data preserves localized Markdown docs`() {
        val entries = PortalText.parse(
            """
            [terminal.docs]
            local_id = "# Developer Portal\nDokumentasi"
            local_en = "# Developer Portal\nDocumentation"
            """.trimIndent()
        )

        assertEquals("# Developer Portal\nDokumentasi", entries["terminal.docs.id"])
        assertEquals("# Developer Portal\nDocumentation", entries["terminal.docs.en"])
    }

    @Test
    fun `internal completion descriptions localize and preserve signatures`() {
        val dataset = InternDat.parse(
            """
            [item.KEYWORD]
            "new" = { local_en = "Declares a local or global variable", local_id = "Mendeklarasikan variabel lokal atau global" }
            "stock" = { local_en = "Description without translation", local_id = "Description without translation" }

            [item.FUNCTION]
            "print" = { local_en = "Prints a plain string", local_id = "Mencetak teks biasa" }
            """.trimIndent()
        )

        val keyword = dataset.items.first { it.name == "new" }
        val function = dataset.items.first { it.name == "print" }
        val untranslated = dataset.items.first { it.name == "stock" }

        assertEquals("Mendeklarasikan variabel lokal atau global", keyword.descriptionFor(ContentConfig.AppLanguage.ID))
        assertEquals("Declares a local or global variable", keyword.descriptionFor(ContentConfig.AppLanguage.EN))
        assertEquals("Mencetak teks biasa", function.descriptionFor(ContentConfig.AppLanguage.ID))
        assertEquals("Description without translation", untranslated.descriptionFor(ContentConfig.AppLanguage.ID))
        assertEquals("Declares a local or global variable", keyword.descriptionFor(ContentConfig.AppLanguage.ES))
        assertEquals("Prints a plain string", function.descriptionFor(ContentConfig.AppLanguage.ES))
        assertEquals("Description without translation", untranslated.descriptionFor(ContentConfig.AppLanguage.ES))
    }
}
