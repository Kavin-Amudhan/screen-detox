package com.bepresent.local.engine

import kotlin.random.Random

/**
 * Generates high-friction confirmation phrases for the Strict Mode Emergency Escape Hatch
 * (used after the 2-minute uninterrupted wait completes).
 */
object StrictEscapePhraseGenerator {

    private val wordsA = listOf(
        "calm", "still", "quiet", "clear", "steady", "lucid", "grounded", "mindful", "present", "aware"
    )
    private val wordsB = listOf(
        "river", "horizon", "cedar", "meadow", "lantern", "summit", "harbor", "pebble", "breeze", "valley"
    )
    private val wordsC = listOf(
        "focus", "choice", "breath", "intent", "habit", "clarity", "balance", "rhythm", "pause", "resolve"
    )

    fun generate(random: Random = Random.Default): String {
        val a = wordsA[random.nextInt(wordsA.size)]
        val b = wordsB[random.nextInt(wordsB.size)]
        val num = random.nextInt(100, 999)
        val c = wordsC[random.nextInt(wordsC.size)]
        return "$a-$b-$num-$c"
    }
}
