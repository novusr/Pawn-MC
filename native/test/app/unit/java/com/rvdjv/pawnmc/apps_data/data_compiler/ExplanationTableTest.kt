package com.rvdjv.pawnmc.apps_data.data_compiler

import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import com.rvdjv.pawnmc.apps_data.data_compiler.DiagnosticsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards the shipped compiler-message table.
 *
 * The codes come from `errmsg[]`, `fatalmsg[]` and `warnmsg[]` in the Pawn compiler
 * (`source/compiler/sc5.c`): 001-093 are errors, 100-111 are fatal, 200-239 are
 * warnings. [Explainer] looks a code up with its leading zeros stripped first and
 * then padded to three digits, so both spellings have to work.
 */
class ExplanationTableTest {

    private val explainer get() = Explainer

    private val toml: String by lazy {
        val root = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
            .firstOrNull { File(it, "native/data/_explainer.toml").isFile }
            ?: File(System.getProperty("user.dir").orEmpty())
        root?.let { File(it, "native/data/_explainer.toml").readText() } ?: ""
    }

    private val parsed: Map<String, String> by lazy { Explanations.parse(toml) }

    /** Every code the compiler can emit, in order. */
    private val compilerCodes: List<Int> = buildList {
        for (i in 1..93) add(i)
        for (i in 100..111) add(i)
        for (i in 200..239) add(i)
    }

    private fun padded(code: Int) = code.toString().padStart(3, '0')

    @Test
    fun `every compiler code is explained`() {
        val missing = compilerCodes.filter { parsed["${padded(it)}.en"].isNullOrBlank() }
        assertTrue("codes without an explanation: $missing", missing.isEmpty())
    }

    @Test
    fun `every code is explained in Indonesian as well`() {
        val missing = compilerCodes.filter { parsed["${padded(it)}.id"].isNullOrBlank() }
        assertTrue("codes without an Indonesian text: $missing", missing.isEmpty())
    }

    @Test
    fun `every compiler code has each supported localization`() {
        val languages = listOf(
            ContentConfig.AppLanguage.ES,
            ContentConfig.AppLanguage.RU,
            ContentConfig.AppLanguage.TL,
        )
        val missing = languages.flatMap { language ->
            compilerCodes.filter { parsed["${padded(it)}.${language.value}"].isNullOrBlank() }
                .map { "${padded(it)}.${language.value}" }
        }
        assertTrue("codes without a localized explanation: $missing", missing.isEmpty())
    }

    @Test
    fun `existing Spanish Russian and Tagalog explanations remain localized`() {
        val translations = mapOf(
            ContentConfig.AppLanguage.ES to "Símbolo no definido",
            ContentConfig.AppLanguage.RU to "ne opredelyon",
            ContentConfig.AppLanguage.TL to "Hindi defined ang symbol",
        )
        translations.forEach { (language, expected) ->
            val explanation = Explanations.resolve(parsed, "017", language).orEmpty()
            assertTrue(
                "missing ${language.value} explanation",
                explanation.contains(expected),
            )
        }
    }

    @Test
    fun `symbol warning descriptions stay neutral until the source symbol is applied`() {
        val text = parsed["203.en"].orEmpty()
        assertTrue(text.contains("symbol is never used"))
        // The table may only carry the `%s` placeholder, never a hard-coded symbol:
        // the Explainer fills it from the quoted symbol of the compiler line, so a
        // baked-in name would leak one message's symbol into every other line.
        val rendered = Explainer.explanationText(
            "warning 203: symbol is never used: \"myVar\"", text
        )
        assertFalse(rendered.contains("%s"))
        assertTrue(rendered.contains("myVar"))
        // And with no quoted symbol on the line the placeholder is dropped, not shown raw.
        val bare = Explainer.explanationText("warning 203", text)
        assertFalse(bare.contains("%s"))
        assertFalse(bare.contains("\"\""))
    }

    @Test
    fun `multiple string placeholders use their matching compiler tokens`() {
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : error 1: expected token: ")", but found "-identifier-"""",
            "Expected %s but found %s."
        )

        assertEquals("Expected ) but found -identifier-.", rendered)
    }

    @Test
    fun `argument mismatch explanation includes the compiler argument index once`() {
        val rendered = Explainer.explanationText(
            "mode.pwn(4) : error 35: argument type mismatch (argument 1)",
            parsed["035.en"].orEmpty()
        )

        assertFalse(rendered.contains("%d"))
        assertFalse(rendered.startsWith("Error 035:"))
        assertTrue(rendered.contains("Argument 1"))
    }

    @Test
    fun `numeric placeholders use the value described by their message`() {
        val startedLine = Explainer.explanationText(
            "mode.pwn(2 -- 12) : error 30: compound statement not closed at the end of file (started at line 2)",
            "The block started at line %d."
        )
        val truncatedName = Explainer.explanationText(
            """mode.pwn(1) : warning 200: symbol "veryLongName" is truncated to 31 characters""",
            "Symbol %s is longer than %d characters."
        )

        assertTrue(startedLine.contains("line 2"))
        assertFalse(startedLine.contains("%d"))
        assertTrue(truncatedName.contains("veryLongName"))
        assertTrue(truncatedName.contains("31 characters"))
        assertFalse(truncatedName.contains("%d"))
    }

    @Test
    fun `lookup works with and without leading zeros`() {
        // Explainer probes the stripped form first, then the padded one.
        for (code in listOf("013", "017", "100", "217")) {
            assertNotNull("stripped $code", parsed["${code.trimStart('0')}.en"])
            assertNotNull("padded $code", parsed["$code.en"])
        }
        assertTrue(Explanations.resolve(parsed, "13", ContentConfig.AppLanguage.EN).orEmpty().isNotBlank())
        assertTrue(Explanations.resolve(parsed, "013", ContentConfig.AppLanguage.ID).orEmpty().isNotBlank())
    }

    @Test
    fun `explanations state the cause instead of only repeating the code`() {
        // The old table had a handful of vague lines; every entry now has to carry
        // more than the bare "Error NNN: <message>" prefix.
        val thin = compilerCodes.filter { code ->
            val text = parsed["${padded(code)}.en"].orEmpty()
            text.length < 80
        }
        assertTrue("explanations too short: ${thin.map { padded(it) }}", thin.isEmpty())
    }

    @Test
    fun `the messages that were previously wrong are now correct`() {
        // 061 is "#elseif" after "#else", not a recursive include.
        assertTrue(parsed["061.en"].orEmpty().contains("#elseif"))
        // 100 is a read failure, 101 the matching write failure.
        assertTrue(parsed["100.en"].orEmpty().contains("read"))
        assertTrue(parsed["101.en"].orEmpty().contains("write"))
        // 217 is loose indentation, which PawnMC silences with -w217.
        assertTrue(parsed["217.en"].orEmpty().contains("indentation"))
        assertTrue(parsed["217.en"].orEmpty().contains("-w217"))
    }

    @Test
    fun `fatal codes say the build stops`() {
        val missing = (100..111).filter { code ->
            !parsed["${padded(code)}.en"].orEmpty().contains("stops", ignoreCase = true)
        }
        assertTrue("fatal codes without a stop notice: $missing", missing.isEmpty())
    }


    @Test
    fun `the per-file hint budget allows eleven explainer entries`() {
        // The injection budget was raised from 6 to 11: shorter scripts can flag
        // more lines than the old cap covered, and the editor prints eleven
        // hints without any trouble.
        assertEquals(11, DiagnosticsStore.MAX_ENTRIES_PER_FILE)
    }

    @Test
    fun `fatal error 100 keeps the first sentence with the quoted file name`() {
        // %s must be filled from the quoted symbol on the compiler line, and the
        // whole first sentence (Fatal error 100: cannot read from file: "foo.pwn".)
        // must survive, not be stripped away as "already repeated".
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : fatal error 100: cannot read from file: "foo.pwn"""",
            parsed["100.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %s", rendered.contains("%s"))
        assertTrue("must contain the quoted file name", rendered.contains("foo.pwn"))
        assertTrue("must keep the first sentence (cannot read from file)", rendered.contains("cannot read from file"))
        assertFalse("must not start with the redundant code prefix", rendered.startsWith("Fatal error 100:"))
    }

    @Test
    fun `error 035 keeps the first sentence with the argument number`() {
        // %d must be filled from the compiler argument index, and the whole first
        // sentence (Error 035: argument type mismatch (argument 1).) must survive.
        val rendered = Explainer.explanationText(
            """mode.pwn(4) : error 35: argument type mismatch (argument 1)""",
            parsed["035.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %d", rendered.contains("%d"))
        assertTrue("must contain the argument number", rendered.contains("argument 1"))
        assertTrue("must keep the first sentence (argument type mismatch)", rendered.contains("argument type mismatch"))
        assertFalse("must not start with the redundant code prefix", rendered.startsWith("Error 035:"))
    }

    @Test
    fun `fatal error 111 keeps the first sentence with the user error value`() {
        // %s must be filled from the quoted value on the compiler line, and the
        // whole first sentence (Fatal error 111: user error: "out of bounds".)
        // must survive, not be stripped away as "already repeated".
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : fatal error 111: user error: "out of bounds"""",
            parsed["111.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %s", rendered.contains("%s"))
        assertTrue("must contain the user error value", rendered.contains("out of bounds"))
        assertTrue("must keep the first sentence (user error)", rendered.contains("user error"))
        assertFalse("must not start with the redundant code prefix", rendered.startsWith("Fatal error 111:"))
    }

    @Test
    fun `fatal error 106 keeps the first sentence with the byte count via %ld`() {
        // %ld must be filled from the byte count on the compiler line, and the
        // whole first sentence (Fatal error 106: compiled script exceeds the
        // maximum memory size (65536 bytes).) must survive.
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : fatal error 106: compiled script exceeds the maximum memory size (65536 bytes).""",
            parsed["106.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %ld", rendered.contains("%ld"))
        assertTrue("must contain the byte count", rendered.contains("65536"))
        assertTrue("must keep the first sentence (maximum memory size)", rendered.contains("maximum memory size"))
        assertFalse("must not start with the redundant code prefix", rendered.startsWith("Fatal error 106:"))
    }

    // ========================================================================
    // %s placeholder tests
    // ========================================================================

    @Test
    fun `error 001 fills both %s placeholders from two quoted tokens`() {
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : error 1: expected token: ")", but found "-identifier-"""",
            parsed["001.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %s", rendered.contains("%s"))
        assertTrue("must contain first quoted token", rendered.contains("\")\""))
        assertTrue("must contain second quoted token", rendered.contains("\"-identifier-\""))
        assertTrue("must keep first sentence", rendered.contains("expected token"))
        assertFalse("must not start with code prefix", rendered.startsWith("Error 001:"))
    }

    @Test
    fun `error 004 fills %s with function name`() {
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : error 4: function "myFunc" is not implemented""",
            parsed["004.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %s", rendered.contains("%s"))
        assertTrue("must contain function name", rendered.contains("myFunc"))
        assertTrue("must keep first sentence", rendered.contains("is not implemented"))
        assertFalse("must not start with code prefix", rendered.startsWith("Error 004:"))
    }

    @Test
    fun `error 017 fills %s with undefined symbol`() {
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : error 17: undefined symbol "myVar"""",
            parsed["017.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %s", rendered.contains("%s"))
        assertTrue("must contain undefined symbol", rendered.contains("myVar"))
        assertTrue("must keep first sentence", rendered.contains("undefined symbol"))
        assertFalse("must not start with code prefix", rendered.startsWith("Error 017:"))
    }

    @Test
    fun `error 019 fills %s with label name`() {
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : error 19: not a label: "myLabel"""",
            parsed["019.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %s", rendered.contains("%s"))
        assertTrue("must contain label name", rendered.contains("myLabel"))
        assertTrue("must keep first sentence", rendered.contains("not a label"))
        assertFalse("must not start with code prefix", rendered.startsWith("Error 019:"))
    }

    @Test
    fun `error 020 fills %s with invalid symbol name`() {
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : error 20: invalid symbol name "123abc"""",
            parsed["020.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %s", rendered.contains("%s"))
        assertTrue("must contain invalid symbol", rendered.contains("123abc"))
        assertTrue("must keep first sentence", rendered.contains("invalid symbol name"))
        assertFalse("must not start with code prefix", rendered.startsWith("Error 020:"))
    }

    @Test
    fun `error 021 fills %s with already defined symbol`() {
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : error 21: symbol already defined: "myVar"""",
            parsed["021.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %s", rendered.contains("%s"))
        assertTrue("must contain defined symbol", rendered.contains("myVar"))
        assertTrue("must keep first sentence", rendered.contains("already defined"))
        assertFalse("must not start with code prefix", rendered.startsWith("Error 021:"))
    }

    @Test
    fun `error 028 fills %s with subscript value`() {
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : error 28: invalid subscript (not an array or too many subscripts): "arr"""",
            parsed["028.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %s", rendered.contains("%s"))
        assertTrue("must contain subscript value", rendered.contains("arr"))
        assertTrue("must keep first sentence", rendered.contains("invalid subscript"))
        assertFalse("must not start with code prefix", rendered.startsWith("Error 028:"))
    }

    @Test
    fun `error 046 fills %s with variable name for unknown array size`() {
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : error 46: unknown array size (variable "myArr")""",
            parsed["046.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %s", rendered.contains("%s"))
        assertTrue("must contain variable name", rendered.contains("myArr"))
        assertTrue("must keep first sentence", rendered.contains("unknown array size"))
        assertFalse("must not start with code prefix", rendered.startsWith("Error 046:"))
    }

    @Test
    fun `error 056 fills %s with variable name for public restriction`() {
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : error 56: arrays, local variables and function arguments cannot be public (variable "myVar")""",
            parsed["056.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %s", rendered.contains("%s"))
        assertTrue("must contain variable name", rendered.contains("myVar"))
        assertTrue("must keep first sentence", rendered.contains("cannot be public"))
        assertFalse("must not start with code prefix", rendered.startsWith("Error 056:"))
    }

    @Test
    fun `error 059 fills %s with argument name for default value restriction`() {
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : error 59: function argument may not have a default value (variable "myArg")""",
            parsed["059.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %s", rendered.contains("%s"))
        assertTrue("must contain argument name", rendered.contains("myArg"))
        assertTrue("must keep first sentence", rendered.contains("may not have a default value"))
        assertFalse("must not start with code prefix", rendered.startsWith("Error 059:"))
    }

    @Test
    fun `error 066 fills %s with argument name for reference restriction`() {
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : error 66: function argument may not be a reference argument or an array (argument "myArg")""",
            parsed["066.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %s", rendered.contains("%s"))
        assertTrue("must contain argument name", rendered.contains("myArg"))
        assertTrue("must keep first sentence", rendered.contains("may not be a reference argument"))
        assertFalse("must not start with code prefix", rendered.startsWith("Error 066:"))
    }

    @Test
    fun `error 067 fills %s with variable name for reference+array restriction`() {
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : error 67: variable cannot be both a reference and an array (variable "myVar")""",
            parsed["067.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %s", rendered.contains("%s"))
        assertTrue("must contain variable name", rendered.contains("myVar"))
        assertTrue("must keep first sentence", rendered.contains("cannot be both a reference and an array"))
        assertFalse("must not start with code prefix", rendered.startsWith("Error 067:"))
    }

    @Test
    fun `fatal error 100 fills %s with file name`() {
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : fatal error 100: cannot read from file: "foo.pwn"""",
            parsed["100.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %s", rendered.contains("%s"))
        assertTrue("must contain file name", rendered.contains("foo.pwn"))
        assertTrue("must keep first sentence", rendered.contains("cannot read from file"))
        assertFalse("must not start with code prefix", rendered.startsWith("Fatal error 100:"))
    }

    @Test
    fun `fatal error 101 fills %s with file name for write failure`() {
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : fatal error 101: cannot write to file: "output.amx"""",
            parsed["101.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %s", rendered.contains("%s"))
        assertTrue("must contain file name", rendered.contains("output.amx"))
        assertTrue("must keep first sentence", rendered.contains("cannot write to file"))
        assertFalse("must not start with code prefix", rendered.startsWith("Fatal error 101:"))
    }

    @Test
    fun `fatal error 110 fills %s with assertion value`() {
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : fatal error 110: assertion failed: "x > 0"""",
            parsed["110.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %s", rendered.contains("%s"))
        assertTrue("must contain assertion value", rendered.contains("x > 0"))
        assertTrue("must keep first sentence", rendered.contains("assertion failed"))
        assertFalse("must not start with code prefix", rendered.startsWith("Fatal error 110:"))
    }

    @Test
    fun `fatal error 111 fills %s with user error value`() {
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : fatal error 111: user error: "out of bounds"""",
            parsed["111.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %s", rendered.contains("%s"))
        assertTrue("must contain user error value", rendered.contains("out of bounds"))
        assertTrue("must keep first sentence", rendered.contains("user error"))
        assertFalse("must not start with code prefix", rendered.startsWith("Fatal error 111:"))
    }

    @Test
    fun `warning 200 fills both %s and %d for truncated symbol`() {
        val rendered = Explainer.explanationText(
            """mode.pwn(1) : warning 200: symbol "veryLongName" is truncated to 31 characters""",
            parsed["200.en"].orEmpty()
        )
        assertFalse("rendered must not contain raw %s", rendered.contains("%s"))
        assertFalse("rendered must not contain raw %d", rendered.contains("%d"))
        assertTrue("must contain symbol name", rendered.contains("veryLongName"))
        assertTrue("must contain character count", rendered.contains("31"))
        assertTrue("must keep first sentence", rendered.contains("is truncated"))
        assertFalse("must not start with code prefix", rendered.startsWith("Warning 200:"))
    }
}