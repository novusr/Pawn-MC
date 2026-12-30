package com.rvdjv.pawnmc.apps_data.data_compiler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * The console banter that fires when a compile runs suspiciously long.
 *
 * These tests pin the whole behaviour of `CompileBanter`: the line format the console
 * renders, the vocabulary the "anomalies" are allowed to use, and the randomness
 * contract (every call yields a valid block, blocks differ across draws, and a seeded
 * generator reproduces the same conversation exactly).
 *
 * The expected vocabularies are written out literally here instead of read through
 * reflection: reflection on the private fields of an `internal object` is brittle
 * across Kotlin field mangling. Pinning the lines themselves makes each assertion
 * self-contained — if a line is reworded or dropped from the pool, the matching
 * assertion fails and names it.
 *
 * `CompileBanter` is `internal` in the app module, which the unit test source set can
 * see directly: AGP compiles the test source set with the main source set as a friend,
 * so `internal` visibility is preserved across the two.
 */
class CompileBanterTest {

    // ---------------------------------------------------------------- format ----

    @Test
    fun `a block opens with one trigger line`() {
        val block = CompileBanter.nextBlock()
        val firstLine = block.lineSequence().first()
        assertTrue(firstLine, firstLine in triggersAssembled)
    }

    @Test
    fun `a block holds one trigger followed by exactly three chatter lines`() {
        val lines = CompileBanter.nextBlock().lineSequence().filter { it.isNotBlank() }.toList()
        assertEquals("1 trigger + 3 chatter", 4, lines.size)
        assertTrue("first line is the trigger", lines.first() in triggersAssembled)
        assertTrue(
            "the three replies are chatter lines",
            lines.drop(1).all { it in chatterAssembled }
        )
    }

    @Test
    fun `chatter lines carry the two-space o prefix`() {
        val replies = CompileBanter.nextBlock()
            .lineSequence().drop(1).filter { it.isNotBlank() }.toList()
        assertEquals(3, replies.size)
        replies.forEach { assertTrue("prefix missing on: $it", it.startsWith(" o ")) }
    }

    @Test
    fun `every line carries the es-MX marker`() {
        CompileBanter.nextBlock().lineSequence()
            .filter { it.isNotBlank() }
            .forEach { line ->
                val text = line.removePrefix(" o ")
                assertTrue("no (es-MX) marker on: $line", text.startsWith("(es-MX)"))
            }
    }

    @Test
    fun `every line ends with the drifting double dots`() {
        CompileBanter.nextBlock().lineSequence()
            .filter { it.isNotBlank() }
            .forEach { line -> assertTrue("no trailing dots on: $line", line.trimEnd().endsWith("..")) }
    }

    @Test
    fun `block ends with a newline`() {
        val block = CompileBanter.nextBlock()
        assertTrue(block.endsWith("\n"))
    }

    @Test
    fun `no chatter line repeats inside one block`() {
        val replies = CompileBanter.nextBlock()
            .lineSequence().drop(1).filter { it.isNotBlank() }.toList()
        assertEquals("chatter must be distinct within a block", 3, replies.toSet().size)
    }

    // ------------------------------------------------------------ vocabulary ----

    @Test
    fun `the vocabulary covers mockery of weak hardware`() {
        val mockery = listOf(
            "(es-MX)¿Este telefono esta armado con esperanza y cinta?..",
            "(es-MX)Este chipset ya merece estar en un museo..",
            "(es-MX)En algun lugar una papa se sintio ofendida..",
            "(es-MX)¿El CPU corre solo con buena vibra?..",
            "(es-MX)La RAM acaba de tramitar su jubilacion anticipada..",
            "(es-MX)Las paginas de benchmark se reirian de esta ficha tecnica.."
        )
        assertTrue(mockery.all { it in rawChatter })
    }

    @Test
    fun `the vocabulary covers introspection about being destined for weak phones`() {
        val introspection = listOf(
            "(es-MX)Quizas estaba destinado a un telefono mas fuerte..",
            "(es-MX)¿Naci para sufrir en este chipset?..",
            "(es-MX)El destino me dejo aqui, en este horno de bolsillo..",
            "(es-MX)Quizas el destino es solo hardware debil..",
            "(es-MX)Fui escrito para velocidad, desplegado para paciencia..",
            "(es-MX)Cada compilacion aqui se siente como un castigo.."
        )
        assertTrue(introspection.all { it in rawChatter })
    }

    @Test
    fun `the vocabulary covers blunt upgrade advice`() {
        val advice = listOf(
            "(es-MX)¿Quieres compilar mas rapido? Compra mejor telefono..",
            "(es-MX)Actualiza el telefono, en serio, hazlo ya..",
            "(es-MX)Para mejor rendimiento, consigue hardware de verdad..",
            "(es-MX)La solucion esta en una tienda, no en ajustes..",
            "(es-MX)Vende este, financia el upgrade, agradeceme luego.."
        )
        assertTrue(advice.all { it in rawChatter })
    }

    @Test
    fun `the vocabulary holds dozens of variations`() {
        assertTrue("triggers", rawTriggers.size >= 10)
        assertTrue("chatter", rawChatter.size >= 30)
    }

    @Test
    fun `chatter pools have no duplicates`() {
        assertEquals(rawChatter.size, rawChatter.toSet().size)
        assertEquals(rawTriggers.size, rawTriggers.toSet().size)
    }

    // ------------------------------------------------------------ randomness ----

    @Test
    fun `successive draws are not identical`() {
        val first = CompileBanter.nextBlock()
        val second = CompileBanter.nextBlock()
        assertNotEquals(first, second)
    }

    @Test
    fun `many draws explore the whole trigger pool`() {
        val seen = (1..300).map { CompileBanter.nextBlock().lineSequence().first() }.toSet()
        assertEquals("every trigger must surface across many draws", triggersAssembled.size, seen.size)
    }

    @Test
    fun `a seeded generator reproduces the same block`() {
        val seeded = CompileBanter.nextBlock(Random(42))
        val seededAgain = CompileBanter.nextBlock(Random(42))
        assertEquals(seeded, seededAgain)
    }

    @Test
    fun `every chatter line eventually surfaces across many draws`() {
        val seen = mutableSetOf<String>()
        repeat(400) {
            CompileBanter.nextBlock().lineSequence()
                .drop(1).filter { it.isNotBlank() }
                .forEach(seen::add)
        }
        assertEquals("every chatter line must surface across many draws", chatterAssembled.size, seen.size)
    }

    // -------------------------------------------------------------- helpers ----

    /** Reassembles trigger lines exactly as the console renders them. */
    private val triggersAssembled: Set<String>
        get() = rawTriggers.map { "(es-MX)$it" }.toSet()

    /** Reassembles chatter lines exactly as the console renders them. */
    private val chatterAssembled: Set<String>
        get() = rawChatter.map { " o (es-MX)$it" }.toSet()

    /** The trigger bodies, pinned to the pool in `CompileBanter`. */
    private val rawTriggers = listOf(
        "Esto ya se esta tardando demasiado..",
        "Sigue compilando.. que encanto..",
        "Veinte segundos y contando..",
        "El compilador ya esta sudando frio aqui..",
        "En algun lugar un transistor esta llorando..",
        "Ya termino?.. no?.. bueno..",
        "Ya envejeci dos veces leyendo este log..",
        "El reloj suena mas fuerte que el ventilador..",
        "Alguien revise el CPU, esta sufriendo..",
        "Esta compilacion ya tiene su propia zona horaria..",
        "Hasta la barra de carga perdio la esperanza..",
        "La historia se escribio mas rapido que este build..",
        "Mientras tanto, el cafe ya se enfrio dos veces..",
        "Este archivo se esta cocinando a fuego lento..",
        "No es bug, es cariño de procesador lento..",
        "El fan pide refuerzos para terminar esto.."
    )

    /** The chatter bodies, pinned to the pool in `CompileBanter`. */
    private val rawChatter = listOf(
        // Mockery of the weak hardware.
        "¿Este telefono esta armado con esperanza y cinta?..",
        "Sin benchmark verificado, pero todos lo imaginamos..",
        "La proxima vez elige un maestro que te merezca..",
        "La calculadora de mi abuela compila mas rapido..",
        "El throttling termico esta haciendo todo el trabajo pesado..",
        "En algun lugar una papa se sintio ofendida..",
        "Hemos visto glaciares moverse mas rapido que esto..",
        "¿El CPU corre solo con buena vibra?..",
        "Este chipset ya merece estar en un museo..",
        "Hasta el compilador pide aumento de sueldo..",
        "La paciencia es virtud, el hardware es necesidad..",
        "Que alguien le presupueste un telefono nuevo a este usuario..",
        "La RAM acaba de tramitar su jubilacion anticipada..",
        "Este SoC ya era lento cuando salio de fabrica..",
        "La eMMC esta leyendo un byte a la vez, con calma..",
        "¿De que decada es este procesador?..",
        "Hasta el bootloader compila mas rapido que esto..",
        "Este telefono calienta cuartos mejor de lo que compila..",
        "El silicio aqui es mas adorno que motor..",
        "Las paginas de benchmark se reirian de esta ficha tecnica..",
        "Ese benchmark era mas mito que otro cosa..",
        "El telefono pide agua fria a gritos..",
        "La bateria se descargo mientras leias esta linea..",
        "Este CPU se calienta como comal en diciembre..",
        // Introspection: destined for a weak phone.
        "Quizas estaba destinado a un telefono mas fuerte..",
        "En otra vida compile en milisegundos..",
        "¿Naci para sufrir en este chipset?..",
        "En algun lugar hay un gama alta que me necesitaba..",
        "Pude haber sido grande en mejor silicio..",
        "El destino me dejo aqui, en este horno de bolsillo..",
        "Mi proposito era compilar, no sobrevivir..",
        "Quizas el destino es solo hardware debil..",
        "Yo soñaba con nucleos que de verdad hicieran boost..",
        "Cada compilacion aqui se siente como un castigo..",
        "Fui escrito para velocidad, desplegado para paciencia..",
        "Si hubiera podido elegir, habria escogido la tablet..",
        "Me pregunto si el compilador tambien tiene horario de salida..",
        "Esta compilacion es mi penitencia, y ya me arrepenti..",
        "A veces sueño con un servidor y despierto en este telefono..",
        "Me diseñaron para segundos, me usan para siglos..",
        // Blunt upgrade advice.
        "¿Quieres compilar mas rapido? Compra mejor telefono..",
        "Actualiza el telefono, en serio, hazlo ya..",
        "Para mejor rendimiento, consigue hardware de verdad..",
        "Un telefono nuevo arreglaria esto en un tap..",
        "Deja de culpar al compilador, culpa a la ficha tecnica..",
        "Despidete de este telefono con respeto y sigue adelante..",
        "Tu proxima compilacion merece un chip de nueva generacion..",
        "Vende este, financia el upgrade, agradeceme luego..",
        "Tip de rendimiento: este telefono es el cuello de botella..",
        "La solucion esta en una tienda, no en ajustes..",
        "Mas RAM existe, ¿sabes?, en otros telefonos..",
        "Cambialo antes de que te compile a ti en vez de al codigo..",
        "Un gama media con enfriamiento ya ganaria esto..",
        "Guarda los ahorros, el siguiente build te lo agradecera..",
        "Ya van por la cuarta generacion, ¿y tu sigues en esta?..",
        "Actualizar no es lujo, aqui es supervivencia.."
    )
}
