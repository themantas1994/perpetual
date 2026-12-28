package game.perpetual.core.humans

import game.perpetual.core.contracts.Rng

class Genes(val traits: FloatArray, val looks: FloatArray, val maxAgeYears: Float, val tolerance: FloatArray)

fun randomGenes(rng: Rng): Genes = TODO("B7")

fun inheritGenes(a: Genes, b: Genes, rng: Rng): Genes = TODO("B7")

fun makeName(rng: Rng, taken: (String) -> Boolean, parent: String?): String = TODO("B7")

fun appearanceKeys(looks: FloatArray): List<String> = TODO("B7")
