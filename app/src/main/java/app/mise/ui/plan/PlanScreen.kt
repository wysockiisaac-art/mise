package app.mise.ui.plan

import app.mise.ui.theme.Card
import app.mise.ui.theme.OnInk
import app.mise.ui.theme.isDarkTheme
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import app.mise.ui.SmallCapsLabel
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FabPosition
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.mise.domain.RecipeStatus
import app.mise.ui.Format
import app.mise.ui.RoundIconButton
import app.mise.ui.ScreenHeader
import app.mise.ui.theme.Chip
import app.mise.ui.theme.ChipBorder
import app.mise.ui.theme.Herb
import app.mise.ui.theme.Ink
import app.mise.ui.theme.Line
import app.mise.ui.theme.Tomato
import app.mise.ui.theme.TomatoDeep
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import app.mise.domain.Occasion
import app.mise.domain.RecipeCategory
import app.mise.ui.edit.categoryIcon
import app.mise.ui.edit.occasionIcon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.mise.MiseApp
import app.mise.data.PlanEntryWithRecipe
import app.mise.data.RecipeEntity
import app.mise.ui.RecipeImage
import app.mise.ui.miseViewModel
import app.mise.ui.theme.InkMuted
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

class PlanViewModel(private val app: MiseApp) : ViewModel() {
    var weekStart: LocalDate by mutableStateOf(LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
        private set
    var message by mutableStateOf<String?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val entries: StateFlow<List<PlanEntryWithRecipe>> = snapshotFlow { weekStart }
        .flatMapLatest { app.kitchen.observeWeek(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recipes: StateFlow<List<RecipeEntity>> = app.recipes.observeRecipes("")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun previousWeek() {
        weekStart = weekStart.minusWeeks(1)
    }

    fun nextWeek() {
        weekStart = weekStart.plusWeeks(1)
    }

    fun add(day: LocalDate, slot: String, recipeId: Long?, note: String?) = viewModelScope.launch {
        app.kitchen.plan(day, slot, recipeId, note?.trim()?.ifBlank { null })
    }

    fun remove(entry: PlanEntryWithRecipe) = viewModelScope.launch { app.kitchen.removePlan(entry.entry.id) }

    val keeperStars: Int get() = app.settings.keeperStars
    val suggestToTry: Boolean get() = app.settings.suggestToTry

    /** How many times "Another" was tapped for each day. */
    private val shuffles = mutableStateMapOf<LocalDate, Int>()

    fun shuffle(day: LocalDate): Int = shuffles[day] ?: 0

    fun nextSuggestion(day: LocalDate) {
        shuffles[day] = shuffle(day) + 1
    }

    fun buildList() = viewModelScope.launch {
        val count = app.kitchen.addWeekToList(weekStart)
        message = if (count == 0) "No recipes planned this week" else "Added ingredients from $count meal${if (count == 1) "" else "s"} to your list"
    }
}

private val SLOTS = listOf("Breakfast", "Lunch", "Dinner")

/** A meal, or a recipe with no category yet (most older imports): what an ordinary slot is planned from. */
private fun isMeal(recipe: RecipeEntity): Boolean =
    RecipeCategory.fromStored(recipe.category).let { it == null || it == RecipeCategory.MEAL }

@Composable
fun PlanScreen(contentPadding: PaddingValues, onOpenRecipe: (Long) -> Unit, onWhatCanIMake: () -> Unit) {
    val vm = miseViewModel { PlanViewModel(it) }
    val entries by vm.entries.collectAsStateWithLifecycle()
    val recipes by vm.recipes.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var addingFor by remember { mutableStateOf<LocalDate?>(null) }
    val today = LocalDate.now()
    val dayFormat = DateTimeFormatter.ofPattern("EEE")
    val rangeFormat = DateTimeFormatter.ofPattern("MMM d")
    val days = (0L..6L).map { vm.weekStart.plusDays(it) }
    val thisWeek = today in days
    val keeperStars = vm.keeperStars

    // From the To try list, one different recipe per empty night from today on.
    val planned = entries.mapNotNull { it.recipe?.id }.toSet()
    // Camping ideas and other occasion recipes are never suggested for an ordinary night, and
    // neither are desserts, drinks or slushies: only meals and recipes not sorted yet.
    val candidates = recipes.filter {
        it.occasion == null && isMeal(it) && RecipeStatus.of(it, keeperStars) == RecipeStatus.TO_TRY && it.id !in planned
    }
    val emptyDays = days.filter { d -> !d.isBefore(today) && entries.none { it.entry.epochDay == d.toEpochDay() } }
    val suggestions: Map<LocalDate, RecipeEntity> =
        if (!vm.suggestToTry || candidates.isEmpty()) {
            emptyMap()
        } else {
            // Never the same recipe on two nights; nights beyond the list's length get no suggestion.
            val used = mutableSetOf<Long>()
            buildMap {
                emptyDays.forEachIndexed { i, d ->
                    val start = Math.floorMod(i + vm.shuffle(d), candidates.size)
                    val pick = (candidates.indices).map { candidates[(start + it) % candidates.size] }.firstOrNull { it.id !in used }
                    if (pick != null) {
                        used += pick.id
                        put(d, pick)
                    }
                }
            }
        }
    val recipeMeals = entries.count { it.recipe != null }

    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.message = null
        }
    }

    Scaffold(
        modifier = Modifier.padding(bottom = contentPadding.calculateBottomPadding()),
        contentWindowInsets = WindowInsets.statusBars,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButtonPosition = FabPosition.Center,
        floatingActionButton = {
            if (recipeMeals > 0) {
                Button(
                    onClick = vm::buildList,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Ink, contentColor = OnInk),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp),
                    contentPadding = PaddingValues(horizontal = 22.dp),
                    modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(54.dp),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.PlaylistAdd, contentDescription = null)
                    Text("Shop for the week", Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (recipeMeals == 1) "1 meal" else "$recipeMeals meals",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isDarkTheme) Herb else Color(0xFFB5E5CA),
                    )
                }
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = padding.calculateTopPadding() + 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                ScreenHeader(
                    title = if (thisWeek) "This week" else "Meal plan",
                    eyebrow = "${vm.weekStart.format(rangeFormat)} – ${vm.weekStart.plusDays(6).format(rangeFormat)}",
                ) {
                    RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous week", vm::previousWeek)
                    RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next week", vm::nextWeek)
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    days.forEachIndexed { index, day ->
                        val dayEntries = entries.filter { it.entry.epochDay == day.toEpochDay() }
                        val dot = when {
                            dayEntries.any { it.recipe != null } -> Herb
                            dayEntries.isNotEmpty() -> ChipBorder
                            suggestions.containsKey(day) -> Tomato
                            else -> Color.Transparent
                        }
                        val isToday = day == today
                        Surface(
                            onClick = { scope.launch { listState.animateScrollToItem(index + 2) } },
                            shape = MaterialTheme.shapes.medium,
                            color = if (isToday) Ink else Card,
                            contentColor = if (isToday) OnInk else Ink,
                            modifier = Modifier.weight(1f).height(64.dp),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text(day.format(dayFormat), style = MaterialTheme.typography.labelSmall, color = if (isToday) OnInk.copy(alpha = 0.75f) else InkMuted)
                                Text("${day.dayOfMonth}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Box(Modifier.padding(top = 2.dp).size(5.dp).clip(CircleShape).background(dot))
                            }
                        }
                    }
                }
            }
            items(days, key = { it.toEpochDay() }) { day ->
                val dayEntries = entries.filter { it.entry.epochDay == day.toEpochDay() }
                    .sortedBy { SLOTS.indexOf(it.entry.slot) }
                // A small-caps day label over full-width cards, rather than a date column beside them.
                Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val label = "${day.format(dayFormat)} ${day.dayOfMonth}"
                    SmallCapsLabel(if (day == today) "Today · $label" else label, color = if (day == today) Herb else InkMuted)
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        dayEntries.forEach { entry ->
                            PlanCard(
                                entry,
                                today = day == today,
                                keeperStars = keeperStars,
                                onOpen = { entry.recipe?.let { onOpenRecipe(it.id) } },
                                onRemove = { vm.remove(entry) },
                            )
                        }
                        val suggestion = suggestions[day]
                        if (dayEntries.isEmpty() && suggestion != null) {
                            SuggestionCard(
                                suggestion,
                                onPlan = { vm.add(day, "Dinner", suggestion.id, null) },
                                onAnother = { vm.nextSuggestion(day) },
                                onOpen = { onOpenRecipe(suggestion.id) },
                            )
                        }
                        TextButton(
                            onClick = { addingFor = day },
                            // Lined up with the day label above it.
                            contentPadding = PaddingValues(start = 0.dp, end = 12.dp),
                            modifier = Modifier
                                .height(40.dp)
                                .semantics { contentDescription = "Add a meal on ${day.format(dayFormat)} ${day.dayOfMonth}" },
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(if (dayEntries.isEmpty()) "Add a meal" else "Add another", Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            item {
                TextButton(onClick = onWhatCanIMake) { Text("See what you can make from your pantry") }
            }
        }
    }

    addingFor?.let { day ->
        AddMealDialog(
            recipes = recipes,
            onDismiss = { addingFor = null },
            onAdd = { slot, recipeId, note ->
                vm.add(day, slot, recipeId, note)
                addingFor = null
            },
        )
    }
}

@Composable
private fun PlanCard(entry: PlanEntryWithRecipe, today: Boolean, keeperStars: Int, onOpen: () -> Unit, onRemove: () -> Unit) {
    val recipe = entry.recipe
    if (recipe == null) {
        // Same size and type as a recipe card, on a soft fill since there's no recipe to open.
        Surface(shape = MaterialTheme.shapes.medium, color = Chip, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(start = 16.dp).heightIn(min = 72.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                    Text(entry.entry.slot, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = InkMuted)
                    Text(entry.entry.note.orEmpty(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                RemoveButton(onRemove)
            }
        }
        return
    }
    val status = RecipeStatus.of(recipe, keeperStars)
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.medium,
        color = Card,
        contentColor = Ink,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 10.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            RecipeImage(recipe.imageUrl, recipe.title, Modifier.size(52.dp).clip(MaterialTheme.shapes.extraSmall))
            Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    (if (today) "Tonight · " else "") + entry.entry.slot,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (status == RecipeStatus.TO_TRY) TomatoDeep else Herb,
                )
                Text(recipe.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val meta = listOfNotNull(
                    when (status) {
                        RecipeStatus.KEEPER -> "★ ${recipe.rating} Keeper"
                        RecipeStatus.TO_TRY -> "To try"
                        else -> null
                    },
                    recipe.totalMinutes?.let(Format::minutes),
                )
                if (meta.isNotEmpty()) Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = InkMuted)
            }
            RemoveButton(onRemove)
        }
    }
}

/** A quiet × for taking a meal off the plan. */
@Composable
private fun RemoveButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.Outlined.Close, contentDescription = "Remove from plan", tint = InkMuted, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SuggestionCard(recipe: RecipeEntity, onPlan: () -> Unit, onAnother: () -> Unit, onOpen: () -> Unit) {
    // A dashed outline: an idea for an empty day, not something already planned.
    val dash = ChipBorder
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.medium,
        color = Color.Transparent,
        contentColor = Ink,
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val stroke = 1.5.dp.toPx()
                drawRoundRect(
                    color = dash,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius(14.dp.toPx()),
                    style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))),
                )
            },
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.BookmarkBorder, contentDescription = null, tint = TomatoDeep, modifier = Modifier.size(14.dp))
                Text("Nothing planned · idea from To try", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = TomatoDeep)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RecipeImage(recipe.imageUrl, recipe.title, Modifier.size(44.dp).clip(MaterialTheme.shapes.extraSmall))
                Text(recipe.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onPlan,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                ) { Text("Plan it", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = onAnother,
                    shape = CircleShape,
                    border = null,
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Chip, contentColor = Ink),
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                ) { Text("Another idea", fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
private fun AddMealDialog(
    recipes: List<RecipeEntity>,
    onDismiss: () -> Unit,
    onAdd: (slot: String, recipeId: Long?, note: String?) -> Unit,
) {
    var slot by remember { mutableStateOf("Dinner") }
    var search by remember { mutableStateOf("") }
    var occasion by remember { mutableStateOf<Occasion?>(null) }
    var category by remember { mutableStateOf<RecipeCategory?>(null) }
    val used = remember(recipes) { recipes.mapNotNull { Occasion.fromStored(it.occasion) }.toSet() }
    // Desserts, drinks and the rest get their own chips, so a slushi isn't offered for dinner.
    val otherCategories = remember(recipes) {
        val inUse = recipes.mapNotNull { RecipeCategory.fromStored(it.category) }.toSet()
        RecipeCategory.entries.filter { it != RecipeCategory.MEAL && it in inUse }
    }
    // Everyday meals by default; occasion or category recipes when their chip is on, or when searched for by name.
    val matches = recipes.filter { r ->
        val inList = when {
            occasion != null -> r.occasion == occasion?.name
            category != null -> r.category == category?.name && r.occasion == null
            else -> (r.occasion == null && isMeal(r)) || search.isNotBlank()
        }
        inList && r.title.contains(search, ignoreCase = true)
    }.take(30)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a meal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SLOTS.forEach { s -> FilterChip(selected = slot == s, onClick = { slot = s }, label = { Text(s) }) }
                }
                if (used.isNotEmpty() || otherCategories.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        otherCategories.forEach { c ->
                            FilterChip(
                                selected = category == c,
                                onClick = {
                                    category = if (category == c) null else c
                                    occasion = null
                                },
                                label = { Text(c.label) },
                                leadingIcon = { Icon(categoryIcon(c), contentDescription = null, modifier = Modifier.size(18.dp)) },
                            )
                        }
                        Occasion.entries.filter { it in used }.forEach { o ->
                            FilterChip(
                                selected = occasion == o,
                                onClick = {
                                    occasion = if (occasion == o) null else o
                                    category = null
                                },
                                label = { Text("${o.label} ideas") },
                                leadingIcon = { Icon(occasionIcon(o), contentDescription = null, modifier = Modifier.size(18.dp)) },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search recipes, or type a meal") },
                )
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(matches, key = { it.id }) { recipe ->
                        Text(
                            recipe.title,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAdd(slot, recipe.id, null) }
                                .padding(vertical = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            // A meal without a recipe, e.g. "Leftovers" or "Pizza night".
            if (search.isNotBlank() && matches.isEmpty()) {
                TextButton(onClick = { onAdd(slot, null, search) }) {
                    Text("Add \"${search.take(20)}\"")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
