package app.mise.ui.library

import app.mise.ui.theme.Card
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.sp
import app.mise.ui.theme.Chip
import app.mise.ui.theme.SheetColor
import app.mise.ui.theme.OnInk
import app.mise.ui.theme.HerbInk
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import app.mise.ui.theme.Tomato
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Kitchen
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.mise.ui.theme.Ink
import app.mise.MiseApp
import app.mise.data.CollectionEntity
import app.mise.data.PlanEntryWithRecipe
import app.mise.data.RecipeEntity
import app.mise.data.RecipeSource
import app.mise.domain.CookingMethod
import app.mise.domain.CookingMethods
import app.mise.domain.PantryMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import app.mise.domain.RecipeStatus
import app.mise.ui.Format
import app.mise.ui.MiseChip
import app.mise.ui.PillButton
import app.mise.ui.bleed
import app.mise.ui.RecipeImage
import app.mise.ui.RoundIconButton
import androidx.compose.material.icons.outlined.Scale
import app.mise.ui.ScreenHeader
import app.mise.ui.Segment
import app.mise.ui.UnderlineTabs
import app.mise.ui.SmallCapsLabel
import app.mise.ui.StatusBadge
import app.mise.ui.cookHistory
import app.mise.ui.miseViewModel
import app.mise.ui.theme.ChipBorder
import app.mise.ui.theme.Herb
import app.mise.ui.theme.HerbDark
import app.mise.ui.theme.HerbLight
import app.mise.ui.theme.InkMuted
import app.mise.ui.theme.Line
import app.mise.ui.theme.TomatoDeep
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

import app.mise.domain.Occasion
import app.mise.domain.RecipeCategory
import app.mise.ui.edit.categoryIcon
import app.mise.ui.edit.occasionIcon

/** The All / Keepers / To try switch at the top of the library. */
enum class LibraryView { ALL, KEEPERS, TO_TRY }

/** The optional chip filter under the switch. [None] shows everything in the current view. */
sealed interface LibraryFilter {
    data object None : LibraryFilter
    data object Quick : LibraryFilter
    data class Method(val method: CookingMethod) : LibraryFilter
    data class Tag(val name: String) : LibraryFilter
    data class Collection(val id: Long, val name: String) : LibraryFilter
    data class ForOccasion(val occasion: Occasion) : LibraryFilter
    data class InCategory(val category: RecipeCategory) : LibraryFilter
}

data class LibraryCounts(val all: Int, val keepers: Int, val toTry: Int)

class LibraryViewModel(private val app: MiseApp) : ViewModel() {
    private val repo = app.recipes
    var query by mutableStateOf("")
    var view by mutableStateOf(LibraryView.ALL)
    var filter: LibraryFilter by mutableStateOf(LibraryFilter.None)

    fun status(recipe: RecipeEntity): RecipeStatus = RecipeStatus.of(recipe, app.settings.keeperStars)

    val collections: StateFlow<List<CollectionEntity>> = repo.observeCollections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Most-used tags across the library, for the filter chips. */
    val tags: StateFlow<List<String>> = repo.observeRecipes("")
        .map { list ->
            list.flatMap { r -> r.tags.split(',').map { it.trim() }.filter { it.isNotEmpty() } }
                .groupingBy { it }.eachCount()
                .entries.sortedByDescending { it.value }
                .take(8).map { it.key }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Occasions at least one recipe is kept for, for the filter chips. */
    val occasions: StateFlow<List<Occasion>> = repo.observeRecipes("")
        .map { list -> list.mapNotNull { Occasion.fromStored(it.occasion) }.toSet().let { used -> Occasion.entries.filter { it in used } } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Categories at least one recipe is filed under, for the filter chips. */
    val categories: StateFlow<List<RecipeCategory>> = repo.observeRecipes("")
        .map { list -> list.mapNotNull { RecipeCategory.fromStored(it.category) }.toSet().let { used -> RecipeCategory.entries.filter { it in used } } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Each recipe's cooking methods, worked out from its steps. */
    private val methodsById: StateFlow<Map<Long, Set<CookingMethod>>> = repo.observeAllWithDetails()
        .map { list ->
            list.associate { d ->
                d.recipe.id to CookingMethods.detect(d.recipe.title, d.recipe.tags, d.orderedSteps.map { it.text })
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Methods used by at least one recipe, for the filter chips. */
    val methods: StateFlow<List<CookingMethod>> = methodsById
        .map { byId -> byId.values.flatten().toSet().let { used -> CookingMethod.entries.filter { it in used } } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Null until the first load finishes. */
    val counts: StateFlow<LibraryCounts?> =
        combine(repo.observeRecipes(""), snapshotFlow { app.settings.keeperStars }) { list, stars ->
            val statuses = list.map { RecipeStatus.of(it, stars) }
            LibraryCounts(
                all = list.size,
                keepers = statuses.count { it == RecipeStatus.KEEPER },
                toTry = statuses.count { it == RecipeStatus.TO_TRY },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Null until the first load finishes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val recipes: StateFlow<List<RecipeEntity>?> =
        combine(
            snapshotFlow { query },
            snapshotFlow { view },
            snapshotFlow { filter },
            snapshotFlow { app.settings.keeperStars },
        ) { q, v, f, stars -> Quad(q, v, f, stars) }
            .flatMapLatest { (q, v, f, stars) ->
                val base = repo.observeRecipes(q)
                val inCollection: Flow<Set<Long>?> = if (f is LibraryFilter.Collection) {
                    repo.observeInCollection(f.id).map { list -> list.map { it.id }.toSet() }
                } else {
                    flowOf(null)
                }
                val byMethod = if (f is LibraryFilter.Method) methodsById else flowOf(emptyMap())
                combine(base, inCollection, byMethod) { list, ids, methodsOf ->
                    val filtered = list.filter { r ->
                        val status = RecipeStatus.of(r, stars)
                        val inView = when (v) {
                            LibraryView.ALL -> true
                            LibraryView.KEEPERS -> status == RecipeStatus.KEEPER
                            LibraryView.TO_TRY -> status == RecipeStatus.TO_TRY
                        }
                        inView && when (f) {
                            LibraryFilter.None -> true
                            LibraryFilter.Quick -> (r.totalMinutes ?: Int.MAX_VALUE) <= 30
                            is LibraryFilter.Method -> methodsOf[r.id]?.contains(f.method) == true
                            is LibraryFilter.Tag -> r.tags.split(',').any { it.trim().equals(f.name, ignoreCase = true) }
                            is LibraryFilter.Collection -> ids?.contains(r.id) == true
                            is LibraryFilter.ForOccasion -> r.occasion == f.occasion.name
                            is LibraryFilter.InCategory -> r.category == f.category.name
                        }
                    }
                    // Keepers: best and most-made first. Everything else: newest first (as loaded).
                    if (v == LibraryView.KEEPERS) {
                        filtered.sortedWith(compareByDescending<RecipeEntity> { it.rating ?: 0 }.thenByDescending { it.timesCooked })
                    } else {
                        filtered
                    }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val tonight: StateFlow<List<PlanEntryWithRecipe>> = app.kitchen.observeDay(LocalDate.now())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pantryMatches: StateFlow<List<PantryMatcher.Match>> = app.kitchen.observeMatches()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private data class Quad(val q: String, val v: LibraryView, val f: LibraryFilter, val stars: Int)
}

@Composable
fun LibraryScreen(
    onOpen: (Long) -> Unit,
    onCook: (Long) -> Unit,
    onSettings: () -> Unit,
    onTools: () -> Unit,
    onPantry: () -> Unit,
    contentPadding: PaddingValues,
) {
    val vm = miseViewModel { LibraryViewModel(it) }
    val recipes by vm.recipes.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()
    val methods by vm.methods.collectAsStateWithLifecycle()
    val collections by vm.collections.collectAsStateWithLifecycle()
    val occasions by vm.occasions.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val counts by vm.counts.collectAsStateWithLifecycle()
    val tonight by vm.tonight.collectAsStateWithLifecycle()
    val matches by vm.pantryMatches.collectAsStateWithLifecycle()
    var filtersOpen by remember { mutableStateOf(false) }

    if (filtersOpen) {
        FilterSheet(vm, tags, collections, occasions, categories, methods, onDismiss = { filtersOpen = false })
    }

    Scaffold(
        modifier = Modifier.padding(bottom = contentPadding.calculateBottomPadding()),
        // The app's bottom bar already handles the navigation-bar inset.
        contentWindowInsets = WindowInsets.statusBars,
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyVerticalGrid(
            // Two columns on every phone (~150dp tiles at 360dp wide); more on tablets.
            columns = GridCells.Adaptive(minSize = 140.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = padding.calculateTopPadding() + 16.dp,
                bottom = padding.calculateBottomPadding() + 32.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    ScreenHeader(
                        title = "Recipes",
                        eyebrow = LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("EEEE, MMMM d")),
                    ) {
                        RoundIconButton(Icons.Outlined.Scale, "Kitchen tools: timer and converters", onTools)
                        RoundIconButton(Icons.Outlined.Settings, "Settings", onSettings)
                    }
                    val hasFilters = categories.isNotEmpty() || occasions.isNotEmpty() || collections.isNotEmpty() ||
                        tags.isNotEmpty() || methods.isNotEmpty()
                    SearchField(
                        value = vm.query,
                        onChange = { vm.query = it },
                        filters = if (hasFilters) ({ filtersOpen = true }) else null,
                        filterActive = filterLabel(vm.filter) != null,
                    )
                    counts?.let { c ->
                        UnderlineTabs(
                            tabs = listOf(
                                Segment("All", c.all),
                                Segment("Keepers", c.keepers),
                                Segment("To try", c.toTry),
                            ),
                            selectedIndex = vm.view.ordinal,
                            onSelect = { vm.view = LibraryView.entries[it] },
                            indicator = Ink,
                        )
                    }
                    tonight.firstOrNull { it.recipe != null }?.let { entry ->
                        TonightCard(entry, onOpen = { entry.recipe?.let { onOpen(it.id) } }, onCook = { entry.recipe?.let { onCook(it.id) } })
                    }
                    QuickRow(
                        vm = vm,
                        ready = matches.count { it.missing.isEmpty() },
                        almost = matches.count { it.missing.size in 1..2 },
                        onPantry = onPantry,
                    )
                }
            }

            // Most-made recipes in a sideways row, while browsing everything.
            val made = recipes.orEmpty().filter { it.timesCooked > 0 }.sortedByDescending { it.timesCooked }.take(10)
            if (vm.view == LibraryView.ALL && vm.query.isBlank() && vm.filter == LibraryFilter.None && made.size >= 2) {
                item(key = "cooked-lately", span = { GridItemSpan(maxLineSpan) }) {
                    CookedLately(made, onOpen)
                }
            }

            val list = recipes
            when {
                list == null -> Unit
                list.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(vm.view, filtered = vm.query.isNotBlank() || vm.filter != LibraryFilter.None, noRecipes = counts?.all == 0)
                }
                else -> {
                    // Browsing everything: one section per category. Searching or filtering: one list.
                    val sections = if (vm.query.isBlank() && vm.filter == LibraryFilter.None) categorySections(list) else null
                    if (sections == null) {
                        items(list, key = { it.id }) { recipe ->
                            RecipeCard(recipe, vm.status(recipe), onClick = { onOpen(recipe.id) })
                        }
                    } else {
                        sections.forEach { (category, inSection) ->
                            item(key = "section-${category?.name ?: "none"}", span = { GridItemSpan(maxLineSpan) }) {
                                CategoryHeader(
                                    category,
                                    inSection.size,
                                    onShowOnly = category?.let { c -> { vm.filter = LibraryFilter.InCategory(c) } },
                                )
                            }
                            items(inSection, key = { it.id }) { recipe ->
                                RecipeCard(recipe, vm.status(recipe), onClick = { onOpen(recipe.id) })
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Browsing order: meals first, then the rest as you'd serve them. */
private val SECTION_ORDER = listOf(
    RecipeCategory.MEAL, RecipeCategory.APPETIZER, RecipeCategory.DESSERT,
    RecipeCategory.DRINK, RecipeCategory.NINJA_SLUSHI, RecipeCategory.OTHER,
)

/**
 * The recipes in sections by category, keeping their order within each, with recipes not
 * sorted yet last. Null when there's only one section, which would just be a heading over the list.
 */
private fun categorySections(list: List<RecipeEntity>): List<Pair<RecipeCategory?, List<RecipeEntity>>>? {
    val byCategory = list.groupBy { RecipeCategory.fromStored(it.category) }
    val sections = SECTION_ORDER.mapNotNull { c -> byCategory[c]?.let { c to it } } +
        listOfNotNull(byCategory[null]?.let { null to it })
    return sections.takeIf { it.size > 1 }
}

@Composable
private fun CategoryHeader(category: RecipeCategory?, count: Int, onShowOnly: (() -> Unit)?) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onShowOnly != null) Modifier.clickable(onClick = onShowOnly) else Modifier)
            .padding(top = 14.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            category?.label?.let { if (it.endsWith("s") || it == "Ninja Slushi" || it == "Other") it else it + "s" } ?: "Not sorted yet",
            style = MaterialTheme.typography.titleLarge,
        )
        Text("$count", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium, color = InkMuted)
        Spacer(Modifier.weight(1f))
        if (onShowOnly != null) Text("See all", style = MaterialTheme.typography.labelLarge, color = HerbInk, modifier = Modifier.padding(bottom = 2.dp))
    }
}

/** A soft filled search field; the filter button sits inside it, green with a dot when a filter is on. */
@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, filters: (() -> Unit)?, filterActive: Boolean) {
    androidx.compose.foundation.text.BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ink),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(Herb),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { field ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(Chip.copy(alpha = 0.75f))
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = InkMuted, modifier = Modifier.size(20.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text("Recipes, tags, ingredients", style = MaterialTheme.typography.bodyLarge, color = InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    field()
                }
                if (value.isNotEmpty()) {
                    IconButton(onClick = { onChange("") }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = InkMuted, modifier = Modifier.size(18.dp))
                    }
                }
                if (filters != null) {
                    IconButton(onClick = filters, modifier = Modifier.size(36.dp)) {
                        Box {
                            Icon(
                                Icons.Outlined.Tune,
                                contentDescription = if (filterActive) "Filters, 1 on" else "Filters",
                                tint = if (filterActive) Herb else Ink,
                                modifier = Modifier.size(20.dp),
                            )
                            if (filterActive) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 3.dp, y = (-3).dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Tomato),
                                )
                            }
                        }
                    }
                }
            }
        },
    )
}

/** The name of a filter chosen in the sheet, or null for none (Quick has its own chip). */
private fun filterLabel(f: LibraryFilter): String? = when (f) {
    LibraryFilter.None, LibraryFilter.Quick -> null
    is LibraryFilter.Method -> f.method.label
    is LibraryFilter.Tag -> f.name
    is LibraryFilter.Collection -> f.name
    is LibraryFilter.ForOccasion -> f.occasion.label
    is LibraryFilter.InCategory -> f.category.label
}

/** Pantry shortcut, "Under 30 min", and the filter chosen in the sheet (tap to clear it). */
@Composable
private fun QuickRow(vm: LibraryViewModel, ready: Int, almost: Int, onPantry: () -> Unit) {
    val chosen = filterLabel(vm.filter)
    Row(
        Modifier
            .bleed(20.dp)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (ready + almost > 0) {
            PillButton(
                if (ready > 0) "$ready ready from pantry" else "$almost almost ready",
                onClick = onPantry,
                icon = Icons.Outlined.Kitchen,
                container = HerbLight,
                content = HerbInk,
            )
        }
        if (chosen != null) {
            MiseChip(chosen, selected = true, onClick = { vm.filter = LibraryFilter.None }, leadingIcon = Icons.Filled.Close)
        }
        MiseChip("Under 30 min", vm.filter == LibraryFilter.Quick, {
            vm.filter = if (vm.filter == LibraryFilter.Quick) LibraryFilter.None else LibraryFilter.Quick
        })
    }
}

/** Every filter in one sheet, grouped, instead of two long rows of chips on the page. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(
    vm: LibraryViewModel,
    tags: List<String>,
    collections: List<CollectionEntity>,
    occasions: List<Occasion>,
    categories: List<RecipeCategory>,
    methods: List<CookingMethod>,
    onDismiss: () -> Unit,
) {
    fun pick(f: LibraryFilter) {
        vm.filter = if (vm.filter == f) LibraryFilter.None else f
        onDismiss()
    }

    @Composable
    fun Group(title: String, content: @Composable () -> Unit) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SmallCapsLabel(title)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SheetColor) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filters", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                if (vm.filter != LibraryFilter.None) {
                    TextButton(onClick = {
                        vm.filter = LibraryFilter.None
                        onDismiss()
                    }) { Text("Clear") }
                }
            }
            if (categories.isNotEmpty()) Group("Kind of dish") {
                categories.forEach { c ->
                    val f = LibraryFilter.InCategory(c)
                    MiseChip(c.label, vm.filter == f, { pick(f) }, leadingIcon = categoryIcon(c))
                }
            }
            if (methods.isNotEmpty()) Group("Cooked in") {
                methods.forEach { m ->
                    val f = LibraryFilter.Method(m)
                    MiseChip(m.label, vm.filter == f, { pick(f) })
                }
            }
            if (occasions.isNotEmpty()) Group("Occasions") {
                occasions.forEach { o ->
                    val f = LibraryFilter.ForOccasion(o)
                    MiseChip(o.label, vm.filter == f, { pick(f) }, leadingIcon = occasionIcon(o))
                }
            }
            if (collections.isNotEmpty()) Group("Collections") {
                collections.forEach { c ->
                    val f = LibraryFilter.Collection(c.id, c.name)
                    MiseChip(c.name, vm.filter == f, { pick(f) }, leadingIcon = Icons.Outlined.Folder)
                }
            }
            if (tags.isNotEmpty()) Group("Tags") {
                tags.forEach { tag ->
                    val f = LibraryFilter.Tag(tag)
                    MiseChip(tag, vm.filter == f, { pick(f) })
                }
            }
        }
    }
}

/** Tonight's planned meal as one compact row: a portrait thumbnail, title, and a Cook button. */
@Composable
private fun TonightCard(entry: PlanEntryWithRecipe, onOpen: () -> Unit, onCook: () -> Unit) {
    val recipe = entry.recipe ?: return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallCapsLabel("Tonight · ${entry.entry.slot}", color = HerbInk)
        Surface(
            onClick = onOpen,
            shape = MaterialTheme.shapes.large,
            color = Card,
            contentColor = Ink,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                RecipeImage(
                    recipe.imageUrl,
                    recipe.title,
                    Modifier
                        .width(72.dp)
                        .aspectRatio(3f / 4f)
                        // The card's corner less its 10dp inset, so the two curves run parallel.
                        .clip(MaterialTheme.shapes.extraSmall),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(recipe.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val meta = listOfNotNull(recipe.totalMinutes?.let(Format::minutes), recipe.servings?.let { "Serves $it" })
                    if (meta.isNotEmpty()) Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = InkMuted)
                }
                PillButton("Cook", onCook, icon = Icons.Outlined.LocalFireDepartment, container = Herb, content = Color.White)
            }
        }
    }
}

/** "Cooked lately": the most-made recipes as small portrait tiles in a sideways row. */
@Composable
private fun CookedLately(recipes: List<RecipeEntity>, onOpen: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("Cooked lately", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Text("Most made first", style = MaterialTheme.typography.bodySmall, color = InkMuted)
        }
        Row(
            Modifier
                .bleed(20.dp)
                .horizontalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            recipes.forEach { recipe ->
                Column(
                    Modifier
                        .width(124.dp)
                        .clickable { onOpen(recipe.id) },
                ) {
                    RecipeImage(
                        recipe.imageUrl,
                        recipe.title,
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(3f / 4f)
                            .shadow(6.dp, MaterialTheme.shapes.large, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.25f))
                            .clip(MaterialTheme.shapes.large),
                    )
                    Text(
                        recipe.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(
                        if (recipe.timesCooked == 1) "Made once" else if (recipe.timesCooked == 2) "Made twice" else "Made ${recipe.timesCooked} times",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun RecipeCard(recipe: RecipeEntity, status: RecipeStatus, onClick: () -> Unit) {
    // Not clipped as a whole: rounded corners would cut into the last line of text.
    Column(
        Modifier
            .clickable(onClick = onClick)
            .padding(bottom = 4.dp),
    ) {
        Box {
            RecipeImage(
                imageUrl = recipe.imageUrl,
                seed = recipe.title,
                // 3:4 tiles: most photos are tall video frames, so a portrait tile keeps ~75% of them
                // (a wide banner kept ~20%, often just a hand or a caption).
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f)
                    .shadow(8.dp, MaterialTheme.shapes.large, ambientColor = Color.Black.copy(alpha = 0.22f), spotColor = Color.Black.copy(alpha = 0.22f))
                    .clip(MaterialTheme.shapes.large),
            )
            recipe.totalMinutes?.let {
                Text(
                    Format.minutes(it),
                    style = MaterialTheme.typography.labelSmall,
                    color = Ink,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(Card.copy(alpha = 0.9f))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }
            StatusBadge(status, recipe.rating, Modifier.align(Alignment.TopEnd).padding(8.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            recipe.title,
            style = MaterialTheme.typography.titleSmall,
            fontSize = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val meta = when (status) {
            RecipeStatus.NOT_FOR_US -> "Not for us"
            RecipeStatus.TO_TRY -> listOfNotNull(sourceLabel(recipe.source), recipe.tags.split(',').firstOrNull { it.isNotBlank() })
                .joinToString(" · ").ifEmpty { null }
            else -> cookHistory(recipe) ?: recipe.tags.split(',').firstOrNull { it.isNotBlank() }
        }
        if (meta != null) {
            Text(meta, style = MaterialTheme.typography.bodySmall, color = InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

private fun sourceLabel(source: String): String? = when (runCatching { RecipeSource.valueOf(source) }.getOrNull()) {
    RecipeSource.LINK -> "Saved from a link"
    RecipeSource.SCAN -> "Scanned"
    RecipeSource.HANDWRITTEN -> "Handwritten card"
    RecipeSource.VIDEO -> "From a video"
    RecipeSource.PDF -> "From a PDF"
    RecipeSource.FILE -> "Shared with you"
    RecipeSource.PASTED -> "Pasted in"
    else -> null
}

@Composable
private fun EmptyState(view: LibraryView, filtered: Boolean, noRecipes: Boolean) {
    val (title, body) = when {
        noRecipes -> "No recipes yet" to "Tap + to paste a link or scan a page, or Share a recipe to Simmer from your browser. New recipes go to To try."
        filtered -> "No matches" to "Try another search or filter."
        view == LibraryView.KEEPERS -> "No Keepers yet" to "After you make a recipe, tap “I made this” and give it a high rating to keep it here."
        view == LibraryView.TO_TRY -> "Nothing left to try" to "Every recipe has been made. Add a new one with +."
        else -> "No matches" to "Try another search or filter."
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp, horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(body, style = MaterialTheme.typography.bodyLarge, color = InkMuted)
    }
}
