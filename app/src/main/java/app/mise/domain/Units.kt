package app.mise.domain

import kotlin.math.roundToInt

enum class Dimension { VOLUME, WEIGHT }

/** US ⇄ metric conversion for the units the ingredient parser produces. */
object Units {

    /** Each unit's dimension and its size in ml (volume) or g (weight). */
    private val SIZES: Map<String, Pair<Dimension, Double>> = mapOf(
        "tsp" to (Dimension.VOLUME to 4.92892),
        "tbsp" to (Dimension.VOLUME to 14.7868),
        "fl oz" to (Dimension.VOLUME to 29.5735),
        "cup" to (Dimension.VOLUME to 236.588),
        "pint" to (Dimension.VOLUME to 473.176),
        "quart" to (Dimension.VOLUME to 946.353),
        "gallon" to (Dimension.VOLUME to 3785.41),
        "ml" to (Dimension.VOLUME to 1.0),
        "l" to (Dimension.VOLUME to 1000.0),
        "oz" to (Dimension.WEIGHT to 28.3495),
        "lb" to (Dimension.WEIGHT to 453.592),
        "g" to (Dimension.WEIGHT to 1.0),
        "kg" to (Dimension.WEIGHT to 1000.0),
    )

    val METRIC = setOf("ml", "l", "g", "kg")

    data class Amount(val quantity: Double, val unit: String?)

    fun dimension(unit: String?): Dimension? = unit?.let { SIZES[it]?.first }

    /** Converts between two units of the same dimension; null if they can't be converted. */
    fun convert(quantity: Double, from: String, to: String): Double? {
        val a = SIZES[from] ?: return null
        val b = SIZES[to] ?: return null
        if (a.first != b.first) return null
        return quantity * a.second / b.second
    }

    /**
     * Expresses an amount in metric or US units, picking a sensible unit for the size
     * (2 tsp stays small, 600 ml becomes cups). Units that aren't measures (cloves, cans) are unchanged.
     */
    fun toSystem(quantity: Double, unit: String?, metric: Boolean, gramsPerCup: Double? = null): Amount {
        if (unit == null) return Amount(quantity, null)
        // Spoons are used everywhere; converting "1 tsp salt" to "5 ml" helps nobody.
        if (unit == "tsp" || unit == "tbsp") return Amount(quantity, unit)
        val (dimension, size) = SIZES[unit] ?: return Amount(quantity, unit)
        if ((unit in METRIC) == metric) return Amount(quantity, unit)
        val base = quantity * size
        return if (metric) {
            when (dimension) {
                // Metric recipes weigh dry ingredients: 1 cup flour → 125 g, not 240 ml.
                Dimension.VOLUME -> if (gramsPerCup != null) {
                    val grams = base / 236.588 * gramsPerCup
                    if (grams >= 1000) Amount(grams / 1000, "kg") else Amount(grams, "g")
                } else if (base >= 1000) {
                    Amount(base / 1000, "l")
                } else {
                    Amount(base, "ml")
                }
                Dimension.WEIGHT -> if (base >= 1000) Amount(base / 1000, "kg") else Amount(base, "g")
            }
        } else {
            when (dimension) {
                Dimension.VOLUME -> when {
                    base < 14 -> Amount(base / 4.92892, "tsp")
                    base < 59 -> Amount(base / 14.7868, "tbsp")
                    else -> Amount(base / 236.588, "cup")
                }
                Dimension.WEIGHT -> if (base < 453.592) Amount(base / 28.3495, "oz") else Amount(base / 453.592, "lb")
            }
        }
    }

    private val TEMPERATURE = Regex("""(\d{2,3})\s*(?:°|º|degrees\s+)\s*([FC])\b""", RegexOption.IGNORE_CASE)

    /** Rewrites oven temperatures in step text, e.g. "400°F" → "205°C". */
    fun convertTemperatures(text: String, metric: Boolean): String = TEMPERATURE.replace(text) { m ->
        val value = m.groupValues[1].toInt()
        val isF = m.groupValues[2].equals("F", ignoreCase = true)
        when {
            metric && isF -> "${roundTo5((value - 32) * 5.0 / 9)}°C"
            !metric && !isF -> "${roundTo5(value * 9.0 / 5 + 32)}°F"
            else -> m.value
        }
    }

    private fun roundTo5(v: Double): Int = (v / 5).roundToInt() * 5
}
