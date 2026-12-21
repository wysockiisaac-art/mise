package app.mise.domain

/**
 * A recipe kept for a particular kind of day, such as a camping trip. Recipes with an occasion
 * stay in the library but are left out of everyday meal planning. Stored by name; null means everyday.
 */
enum class Occasion(val label: String) {
    CAMPING("Camping");

    companion object {
        fun fromStored(name: String?): Occasion? = entries.firstOrNull { it.name == name }
    }
}
