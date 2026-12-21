package app.mise.screenshots

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.mise.MainActivity
import app.mise.MiseApp
import app.mise.data.RecipeDraft
import app.mise.domain.RecipeCategory
import app.mise.domain.Sections
import app.mise.ui.theme.ThemeMode
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * Renders the main screens of the real app with sample recipes and saves a picture of each to
 * app/build/screenshots, so the look can be checked without a phone or emulator.
 * Run with: gradlew :app:testDebugUnitTest --tests "app.mise.screenshots.*"
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xhdpi")
@OptIn(ExperimentalTestApi::class)
class ScreenshotTour {
    @get:Rule
    val compose = createEmptyComposeRule()

    private fun shot(name: String) {
        compose.waitForIdle()
        captureScreenRoboImage("build/screenshots/$name.png")
    }

    private fun waitFor(text: String) {
        compose.waitUntilAtLeastOneExists(hasText(text, substring = true), timeoutMillis = 10_000)
    }

    private fun seed(app: MiseApp) = runBlocking {
        val chicken = app.recipes.saveDraft(
            RecipeDraft(
                title = "Lemon herb roast chicken",
                servings = "4",
                prepMinutes = "20",
                totalMinutes = "70",
                tags = "Dinner, Sunday",
                category = RecipeCategory.MEAL,
                ingredients = listOf(
                    "1 whole chicken, about 4 lb",
                    "2 lemons, zested and halved",
                    "4 tbsp butter, softened",
                    "6 cloves garlic, smashed",
                    "1 bunch thyme",
                ),
                steps = listOf(
                    "Heat the oven to 425°F.",
                    "Mash the butter with the lemon zest, garlic and a big pinch of salt.",
                    "Rub the butter under the skin, stuff the lemon halves and thyme inside, then roast for 50 minutes until the juices run clear.",
                    "Rest for 10 minutes before carving.",
                ),
            ),
        )
        val noodles = app.recipes.saveDraft(
            RecipeDraft(
                title = "Miso butter noodles",
                servings = "2",
                totalMinutes = "25",
                category = RecipeCategory.MEAL,
                ingredients = listOf("8 oz noodles", "2 tbsp white miso", "3 tbsp butter", "2 scallions, sliced"),
                steps = listOf("Boil the noodles for 8 minutes.", "Melt the butter with the miso, then toss with the noodles."),
            ),
        )
        app.recipes.saveDraft(
            RecipeDraft(
                title = "Sheet-pan gnocchi with peppers",
                servings = "3",
                totalMinutes = "40",
                category = RecipeCategory.MEAL,
                ingredients = listOf("1 lb gnocchi", "2 bell peppers, sliced", "1 red onion", "2 tbsp olive oil", "1/2 cup parmesan"),
                steps = listOf("Toss everything on a sheet pan and roast for 25 minutes."),
            ),
        )
        app.recipes.saveDraft(
            RecipeDraft(
                title = "Brown butter blondies",
                servings = "12",
                totalMinutes = "45",
                category = RecipeCategory.DESSERT,
                ingredients = listOf("1/2 cup butter", "1 cup brown sugar", "1 egg", "1 cup flour"),
                steps = listOf("Brown the butter.", "Mix everything and bake for 22 minutes."),
            ),
        )
        app.recipes.recordMade(chicken, 5)
        repeat(5) { app.recipes.recordMade(noodles, 4) }

        val today = LocalDate.now()
        // Another day in the same Monday-to-Sunday week, so the plan screen shows both.
        val other = if (today.dayOfWeek == java.time.DayOfWeek.SUNDAY) today.minusDays(1) else today.plusDays(1)
        app.kitchen.plan(today, "Dinner", chicken)
        app.kitchen.plan(other, "Lunch", null, "Leftover chicken wraps")
        app.kitchen.plan(other, "Dinner", noodles)

        app.kitchen.addRecipe(noodles)
        app.kitchen.addTyped("2 lemons")
        app.kitchen.addPantry("eggs, butter, garlic, lemons, noodles, scallions, white miso")
    }

    @Test
    fun tour() {
        val app = ApplicationProvider.getApplicationContext<MiseApp>()
        seed(app)
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Lemon herb roast chicken")
            shot("01-library")

            compose.onNodeWithContentDescription("Filters").performClick()
            waitFor("KIND OF DISH")
            shot("02-filters")
            compose.onNodeWithText("Dessert").performClick()
            waitFor("Brown butter blondies")
            shot("03-library-filtered")
            compose.onNodeWithContentDescription("Filters, 1 on").assertExists()
            compose.onAllNodesWithText("Dessert").onFirst().performClick() // clears it

            compose.onNodeWithText("Plan").performClick()
            waitFor("Leftover chicken wraps")
            shot("04-plan")

            compose.onNodeWithText("List").performClick()
            waitFor("Shopping list")
            shot("05-shopping")

            compose.onNodeWithText("Pantry").performClick()
            waitFor("What can I make?")
            shot("06-pantry")

            compose.onNodeWithText("Recipes").performClick()
            waitFor("Lemon herb roast chicken")
            compose.onAllNodesWithText("Lemon herb roast chicken").onFirst().performClick()
            waitFor("Start cooking")
            shot("07-recipe")
            compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("thyme", substring = true))
            shot("08-recipe-ingredients")

            compose.onNodeWithText("Start cooking").performClick()
            waitFor("Next step")
            compose.onNodeWithText("Next step").performClick()
            compose.onNodeWithText("Next step").performClick()
            waitFor("50 minutes")
            shot("09-cook")
        }
    }

    /** A pizza that uses the cook's own dough recipe, in groups, after being made twice. */
    private fun seedPizza(app: MiseApp) = runBlocking {
        app.recipes.saveDraft(
            RecipeDraft(
                title = "Easy Pizza Dough",
                servings = "2",
                category = RecipeCategory.MEAL,
                ingredients = listOf("3 cups bread flour", "1 tsp instant yeast", "1 cup warm water", "1 tsp salt"),
                steps = listOf("Mix everything and knead for 8 minutes.", "Let it rise for 1 hour."),
            ),
        )
        val pizza = app.recipes.saveDraft(
            RecipeDraft(
                title = "Margherita pizza",
                servings = "2",
                totalMinutes = "30",
                category = RecipeCategory.MEAL,
                ingredients = listOf(
                    Sections.header("Base"),
                    "1 batch pizza dough (see recipe)",
                    "1 tbsp olive oil",
                    Sections.header("Topping"),
                    "1/2 cup tomato sauce",
                    "8 oz fresh mozzarella",
                    "1 handful basil leaves",
                ),
                steps = listOf(
                    Sections.header("Base"),
                    "Heat the oven to 500°F with a pizza stone inside.",
                    "Stretch the pizza dough into a 12-inch round.",
                    Sections.header("Topping"),
                    "Spread the sauce, tear over the mozzarella and bake for 8 minutes.",
                ),
            ),
        )
        app.recipes.recordMade(pizza, 4)
        val second = app.recipes.recordMade(pizza, 5)
        second?.logId?.let { app.recipes.setCookLogNote(it, "Stone heated a full hour: much crisper base.") }
    }

    @Test
    fun newFeatures() {
        val app = ApplicationProvider.getApplicationContext<MiseApp>()
        seedPizza(app)
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Margherita pizza")
            compose.onAllNodesWithText("Margherita pizza").onFirst().performClick()
            waitFor("Start cooking")
            compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Topping"))
            shot("10-sections-and-link")
            compose.onNodeWithText("Steps", substring = true).performClick()
            waitFor("Stretch the pizza dough")
            shot("11-steps-sections")
            compose.onNodeWithText("Notes").performClick()
            compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Cooking log"))
            waitFor("much crisper")
            shot("12-cooking-log")
            compose.onNodeWithText("Ingredients").performClick()
            compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Easy Pizza Dough"))
            compose.onNodeWithContentDescription("Open the recipe Easy Pizza Dough").performClick()
            compose.waitForIdle()
            // The portrait cover pushes the ingredients below the fold, so scroll down to them.
            compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("bread flour", substring = true))
            waitFor("bread flour")
            shot("13-linked-recipe")
            compose.onNodeWithContentDescription("Back").performClick()
            waitFor("Margherita pizza")
            compose.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(0)
            compose.onNodeWithContentDescription("Edit recipe").performClick()
            waitFor("Tags, separated by commas")
            compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Add ingredient"))
            shot("14-editor")
        }
    }

    @Test
    fun kitchenTools() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithContentDescription("Kitchen tools: timer and converters").performClick()
            waitFor("Start timer")
            shot("15-tools-timer")
            compose.onNodeWithText("Convert").performClick()
            waitFor("16 tbsp")
            shot("16-tools-convert")
            compose.onNodeWithText("Cups ⇄ grams").performClick()
            waitFor("g / cup")
            shot("17-tools-weigh")
        }
    }

    @Test
    fun darkTheme() {
        val app = ApplicationProvider.getApplicationContext<MiseApp>()
        app.settings.updateThemeMode(ThemeMode.DARK)
        seed(app)
        seedPizza(app)
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Lemon herb roast chicken")
            shot("20-dark-library")
            compose.onAllNodesWithText("Margherita pizza").onFirst().performClick()
            waitFor("Start cooking")
            shot("21-dark-recipe")
            compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Topping"))
            shot("22-dark-ingredients")
            compose.onNodeWithText("Notes").performClick()
            compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Cooking log"))
            shot("23-dark-log")
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithText("Plan").performClick()
            waitFor("Leftover chicken wraps")
            shot("24-dark-plan")
            compose.onNodeWithText("List").performClick()
            waitFor("Shopping list")
            shot("25-dark-shopping")
            compose.onNodeWithText("Pantry").performClick()
            waitFor("What can I make?")
            shot("26-dark-pantry")
        }
    }
}
