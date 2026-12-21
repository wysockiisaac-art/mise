package app.mise.domain

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** The kitchen converter: measures, oven temperatures, and cups ⇄ grams for common foods. */
object Conversions {

    val VOLUME_UNITS = listOf("tsp", "tbsp", "fl oz", "cup", "pint", "quart", "gallon", "ml", "l")
    val WEIGHT_UNITS = listOf("oz", "lb", "g", "kg")

    /** [quantity] [unit] in every other unit of the same kind (volume or weight). */
    fun equivalents(quantity: Double, unit: String): List<Units.Amount> {
        val units = when (Units.dimension(unit)) {
            Dimension.VOLUME -> VOLUME_UNITS
            Dimension.WEIGHT -> WEIGHT_UNITS
            null -> return emptyList()
        }
        return units.filter { it != unit }.mapNotNull { to -> Units.convert(quantity, unit, to)?.let { Units.Amount(it, to) } }
    }

    fun fahrenheitToCelsius(f: Double): Double = (f - 32) * 5.0 / 9

    fun celsiusToFahrenheit(c: Double): Double = c * 9.0 / 5 + 32

    /** UK gas mark for an oven temperature in °C, or null outside the usual range. */
    fun gasMark(celsius: Double): String? {
        val marks = listOf(
            "¼" to 110.0, "½" to 120.0, "1" to 140.0, "2" to 150.0, "3" to 160.0, "4" to 180.0,
            "5" to 190.0, "6" to 200.0, "7" to 220.0, "8" to 230.0, "9" to 240.0,
        )
        if (celsius < 100 || celsius > 250) return null
        return marks.minBy { abs(it.second - celsius) }.first
    }

    /** Grams of a food in [quantity] [unit] of volume, given how much a cup weighs. */
    fun volumeToGrams(quantity: Double, unit: String, gramsPerCup: Double): Double? =
        Units.convert(quantity, unit, "cup")?.let { it * gramsPerCup }

    /** Cups of a food in [grams]. */
    fun gramsToCups(grams: Double, gramsPerCup: Double): Double = grams / gramsPerCup

    /** Weight units to grams; null for anything else. */
    fun toGrams(quantity: Double, unit: String): Double? = Units.convert(quantity, unit, "g")

    /** A number for the converter: "236.6", "0.5", "1,000" without needless decimals. */
    fun number(value: Double): String {
        val v = abs(value)
        val rounded = when {
            v >= 100 -> value.roundToInt().toDouble()
            v >= 10 -> (value * 10).roundToInt() / 10.0
            v >= 1 -> (value * 100).roundToInt() / 100.0
            else -> (value * 1000).roundToInt() / 1000.0
        }
        return if (rounded == floor(rounded)) "%,d".format(rounded.toLong()) else rounded.toString()
    }

    private val FRACTIONS = listOf(
        0.125 to "⅛", 0.25 to "¼", 1.0 / 3 to "⅓", 0.375 to "⅜", 0.5 to "½",
        0.625 to "⅝", 2.0 / 3 to "⅔", 0.75 to "¾", 0.875 to "⅞",
    )

    /** "1 ½" when [value] is within 2% of a kitchen fraction; null otherwise. */
    fun fraction(value: Double): String? {
        if (value <= 0 || value >= 100) return null
        // 15.9999 tbsp is 16, not 15 ⅞.
        if (abs(value - value.roundToInt()) <= 0.005 * value) return null
        val whole = floor(value).toInt()
        val rest = value - whole
        if (rest < 0.01 * value || rest < 1e-9) return null
        val (f, glyph) = FRACTIONS.minBy { abs(it.first - rest) }
        if (abs(whole + f - value) > 0.02 * value) return null
        return if (whole == 0) glyph else "$whole $glyph"
    }

    /** How the converter shows an amount: a fraction for cups and spoons when one fits, else a decimal. */
    fun amount(value: Double, unit: String): String {
        val metric = unit in Units.METRIC
        val shown = (if (!metric) fraction(value) else null) ?: number(value)
        return "$shown $unit"
    }
}
