package com.rvdjv.pawnmc.apps_data.data_compiler

import kotlin.random.Random

/**
 * Watchdog banter for slow compilations.
 *
 * When a compile runs noticeably long (the caller decides how long), this object picks
 * one trigger line and then follows it with a handful of chatter lines, all in
 * Spanish (Mexico) and deliberately unlocalized: the joke is that some "anomalies" have
 * hijacked the console to gossip about the user's weak hardware, and translated gossip
 * would break the illusion. Every line ends with ".." to sell the mumbled, drifting tone.
 *
 * The chatter mixes three registers so the pile-on never reads as one joke repeated:
 *
 * - **Mockery:** direct jabs at the phone's hardware (heat, RAM/eMMC, benchmark).
 * - **Introspection:** the compiler musing that it was perhaps destined to live in a weak
 *   phone, questioning its own existence.
 * - **Blunt advice:** straight-up telling the user to upgrade or replace the phone.
 *
 * Format expected by the console:
 *
 * ```
 * (es-MX)Trigger line..
 *  o (es-MX)Chatter line..
 *  o (es-MX)Chatter line..
 * ```
 *
 * The leading `(es-MX)` marks the language of the hijacked output; the two-space `o`
 * prefix makes the replies read like indented voices piling onto the same thought.
 */
internal object CompileBanter {

    /** Trigger lines: the opener that starts the "discussion". */
    private val TRIGGERS = listOf(
        "(es-MX)Esto ya se esta tardando demasiado..",
        "(es-MX)Sigue compilando.. que encanto..",
        "(es-MX)Veinte segundos y contando..",
        "(es-MX)El compilador ya esta sudando frio aqui..",
        "(es-MX)En algun lugar un transistor esta llorando..",
        "(es-MX)Ya termino?.. no?.. bueno..",
        "(es-MX)Ya envejeci dos veces leyendo este log..",
        "(es-MX)El reloj suena mas fuerte que el ventilador..",
        "(es-MX)Alguien revise el CPU, esta sufriendo..",
        "(es-MX)Esta compilacion ya tiene su propia zona horaria..",
        "(es-MX)Hasta la barra de carga perdio la esperanza..",
        "(es-MX)La historia se escribio mas rapido que este build..",
        "(es-MX)Mientras tanto, el cafe ya se enfrio dos veces..",
        "(es-MX)Este archivo se esta cocinando a fuego lento..",
        "(es-MX)No es bug, es cariño de procesador lento..",
        "(es-MX)El fan pide refuerzos para terminar esto.."
    )

    /** Chatter lines mocking the hardware directly. */
    private val MOCKERY = listOf(
        "(es-MX)¿Este telefono esta armado con esperanza y cinta?..",
        "(es-MX)Sin benchmark verificado, pero todos lo imaginamos..",
        "(es-MX)La proxima vez elige un maestro que te merezca..",
        "(es-MX)La calculadora de mi abuela compila mas rapido..",
        "(es-MX)El throttling termico esta haciendo todo el trabajo pesado..",
        "(es-MX)En algun lugar una papa se sintio ofendida..",
        "(es-MX)Hemos visto glaciares moverse mas rapido que esto..",
        "(es-MX)¿El CPU corre solo con buena vibra?..",
        "(es-MX)Este chipset ya merece estar en un museo..",
        "(es-MX)Hasta el compilador pide aumento de sueldo..",
        "(es-MX)La paciencia es virtud, el hardware es necesidad..",
        "(es-MX)Que alguien le presupueste un telefono nuevo a este usuario..",
        "(es-MX)La RAM acaba de tramitar su jubilacion anticipada..",
        "(es-MX)Este SoC ya era lento cuando salio de fabrica..",
        "(es-MX)La eMMC esta leyendo un byte a la vez, con calma..",
        "(es-MX)¿De que decada es este procesador?..",
        "(es-MX)Hasta el bootloader compila mas rapido que esto..",
        "(es-MX)Este telefono calienta cuartos mejor de lo que compila..",
        "(es-MX)El silicio aqui es mas adorno que motor..",
        "(es-MX)Las paginas de benchmark se reirian de esta ficha tecnica..",
        "(es-MX)Ese benchmark era mas mito que otro cosa..",
        "(es-MX)El telefono pide agua fria a gritos..",
        "(es-MX)La bateria se descargo mientras leias esta linea..",
        "(es-MX)Este CPU se calienta como comal en diciembre.."
    )

    /** Chatter lines where the compiler questions its own fate. */
    private val INTROSPECTION = listOf(
        "(es-MX)Quizas estaba destinado a un telefono mas fuerte..",
        "(es-MX)En otra vida compile en milisegundos..",
        "(es-MX)¿Naci para sufrir en este chipset?..",
        "(es-MX)En algun lugar hay un gama alta que me necesitaba..",
        "(es-MX)Pude haber sido grande en mejor silicio..",
        "(es-MX)El destino me dejo aqui, en este horno de bolsillo..",
        "(es-MX)Mi proposito era compilar, no sobrevivir..",
        "(es-MX)Quizas el destino es solo hardware debil..",
        "(es-MX)Yo soñaba con nucleos que de verdad hicieran boost..",
        "(es-MX)Cada compilacion aqui se siente como un castigo..",
        "(es-MX)Fui escrito para velocidad, desplegado para paciencia..",
        "(es-MX)Si hubiera podido elegir, habria escogido la tablet..",
        "(es-MX)Me pregunto si el compilador tambien tiene horario de salida..",
        "(es-MX)Esta compilacion es mi penitencia, y ya me arrepenti..",
        "(es-MX)A veces sueño con un servidor y despierto en este telefono..",
        "(es-MX)Me diseñaron para segundos, me usan para siglos.."
    )

    /** Chatter lines telling the user, bluntly, to upgrade. */
    private val UPGRADE_ADVICE = listOf(
        "(es-MX)¿Quieres compilar mas rapido? Compra mejor telefono..",
        "(es-MX)Actualiza el telefono, en serio, hazlo ya..",
        "(es-MX)Para mejor rendimiento, consigue hardware de verdad..",
        "(es-MX)Un telefono nuevo arreglaria esto en un tap..",
        "(es-MX)Deja de culpar al compilador, culpa a la ficha tecnica..",
        "(es-MX)Despidete de este telefono con respeto y sigue adelante..",
        "(es-MX)Tu proxima compilacion merece un chip de nueva generacion..",
        "(es-MX)Vende este, financia el upgrade, agradeceme luego..",
        "(es-MX)Tip de rendimiento: este telefono es el cuello de botella..",
        "(es-MX)La solucion esta en una tienda, no en ajustes..",
        "(es-MX)Mas RAM existe, ¿sabes?, en otros telefonos..",
        "(es-MX)Cambialo antes de que te compile a ti en vez de al codigo..",
        "(es-MX)Un gama media con enfriamiento ya ganaria esto..",
        "(es-MX)Guarda los ahorros, el siguiente build te lo agradecera..",
        "(es-MX)Ya van por la cuarta generacion, ¿y tu sigues en esta?..",
        "(es-MX)Actualizar no es lujo, aqui es supervivencia.."
    )

    /** How many chatter lines follow the trigger. */
    private const val CHATTER_COUNT = 3

    /**
     * Star-total thresholds that reduce how often the banter appears.
     *
     * The higher the user's Star minigame count, the less the compiler gets to mock
     * the device. Each tier is the *probability the banter is suppressed*:
     *
     * - below [STAR_TIER_1]: 0% suppressed (banter always shows)
     * - from [STAR_TIER_1]: 80% suppressed
     * - from [STAR_TIER_2]: 50% suppressed
     * - from [STAR_TIER_3]: 100% suppressed (never shows)
     */
    const val STAR_TIER_1 = 100L
    const val STAR_TIER_2 = 500L
    const val STAR_TIER_3 = 900L

    /**
     * Code-only kill switch for the top tier.
     *
     * When [true], reaching [STAR_TIER_3] disables the banter outright for every run;
     * when [false], the top tier is treated as random like the others. Kept as a
     * plain constant toggle so it can be flipped in source without touching settings.
     */
    const val HARD_DISABLE_TOP_TIER = true

    /** Probability the banter is hidden for [total] stars: 0.0..1.0. */
    fun suppressionProbability(total: Long): Float = when {
        total >= STAR_TIER_3 -> 1.0f
        total >= STAR_TIER_2 -> 0.5f
        total >= STAR_TIER_1 -> 0.8f
        else -> 0.0f
    }

    /**
     * Decides whether the banter may appear for a run with [total] stars.
     *
     * Advances [random] once; a random draw below [suppressionProbability] suppresses
     * the banter. The top tier is hard-disabled when [HARD_DISABLE_TOP_TIER] is on.
     */
    fun shouldShowBanter(total: Long, random: Random = Random.Default): Boolean {
        if (total >= STAR_TIER_3 && HARD_DISABLE_TOP_TIER) return false
        val suppress = suppressionProbability(total)
        if (suppress <= 0f) return true
        if (suppress >= 1f) return false
        return random.nextFloat() >= suppress
    }

    /** All chatter pools combined; the block draws from this union. */
    private val CHATTER = MOCKERY + INTROSPECTION + UPGRADE_ADVICE

    /**
     * Builds one full banter block: a random trigger, then [CHATTER_COUNT] distinct
     * random chatter lines. Each call produces a different conversation.
     */
    fun nextBlock(random: Random = Random.Default): String {
        val replies = CHATTER.toMutableList()
        replies.shuffle(random)
        val block = StringBuilder(TRIGGERS.random(random))
        for (line in replies.take(CHATTER_COUNT)) {
            block.append("\n o ").append(line)
        }
        block.append("\n")
        return block.toString()
    }
}
