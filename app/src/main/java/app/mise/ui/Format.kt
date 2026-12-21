package app.mise.ui

import app.mise.data.IngredientEntity
import app.mise.domain.NutritionCalculator
import app.mise.domain.Units
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

object Format {

    private val FRACTIONS = listOf(
        0.0 to "", 0.125 to "⅛", 0.25 to "¼", 1.0 / 3 to "⅓", 0.5 to "½",
        2.0 / 3 to "⅔", 0.75 to "¾", 1.0 to "",
    )
    private val COUNTABLE_UNITS = setOf(
        "cup", "pint", "quart", "gallon", "clove", "can", "package", "stick", "slice",
        "sprig", "handful", "piece", "head", "jar",
    )
    private val ES_PLURAL_UNITS = setOf("pinch", "dash", "bunch")

    /** 1.5 -> "1 ½", 0.333 -> "⅓"; metric amounts as rounded decimals ("250", "1.5"). */
    fun quantity(value: Double, unit: String?): String {
        if (unit in Units.METRIC) {
            return when {
                value >= 100 -> ((value / 5).roundToInt() * 5).toString()
                value >= 10 -> value.roundToInt().toString()
                else -> trimDecimal((value * 10).roundToInt() / 10.0)
            }
        }
        var whole = floor(value + 1e-9).toInt()
        val remainder = value - whole
        val (fracValue, glyph) = FRACTIONS.minBy { abs(it.first - remainder) }
        if (fracValue == 1.0) whole += 1
        return when {
            whole == 0 && glyph.isEmpty() -> "⅛"
            whole == 0 -> glyph
            glyph.isEmpty() -> whole.toString()
            else -> "$whole $glyph"
        }
    }

    /** The amount column for an ingredient, scaled and in the chosen units; null when the line has no amount. */
    fun amount(ingredient: IngredientEntity, scale: Double, metric: Boolean? = null): String? =
        amount(
            ingredient.quantity,
            ingredient.quantityMax,
            ingredient.unit,
            scale,
            metric,
            gramsPerCup = if (metric == true) NutritionCalculator.metricGramsPerCup(ingredient.name) else null,
        )

    fun amount(
        quantity: Double?,
        quantityMax: Double?,
        unit: String?,
        scale: Double = 1.0,
        metric: Boolean? = null,
        gramsPerCup: Double? = null,
    ): String? {
        val q = quantity ?: return null
        var low = q * scale
        var high = quantityMax?.times(scale)
        var shownUnit = unit
        if (metric != null && unit != null) {
            val converted = Units.toSystem(low, unit, metric, gramsPerCup)
            shownUnit = converted.unit
            high = high?.let { h -> if (low > 0) h * (converted.quantity / low) else h }
            low = converted.quantity
        }
        val number = high?.let { "${quantity(low, shownUnit)}–${quantity(it, shownUnit)}" } ?: quantity(low, shownUnit)
        val shown = high ?: low
        return if (shownUnit == null) number else "$number ${unitLabel(shownUnit, shown)}"
    }

    fun unitLabel(unit: String, amount: Double): String = when {
        amount <= 1.0 + 1e-9 -> unit
        unit in ES_PLURAL_UNITS -> unit + "es"
        unit in COUNTABLE_UNITS -> unit + "s"
        else -> unit
    }

    /** 35 -> "35 min", 80 -> "1 hr 20 min". */
    fun minutes(total: Int): String {
        val h = total / 60
        val m = total % 60
        return when {
            h == 0 -> "$m min"
            m == 0 -> "$h hr"
            else -> "$h hr $m min"
        }
    }

    fun multiplier(value: Double): String = "${quantity(value, null)}×"

    fun grams(value: Double): String = "${value.roundToInt()} g"

    private fun trimDecimal(v: Double): String =
        if (v == floor(v)) v.toInt().toString() else v.toString()
}
