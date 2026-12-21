package app.mise.ui.recipe

import app.mise.ui.theme.Card
import app.mise.ui.theme.OnInk
import app.mise.ui.theme.HerbInk
import app.mise.ui.theme.Ice
import app.mise.ui.theme.IceInk
import app.mise.ui.theme.NotesYellow
import app.mise.ui.theme.NotesBorder
import app.mise.ui.theme.HerbLight
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import app.mise.ui.Segment
import app.mise.ui.UnderlineTabs
import app.mise.ui.SmallCapsLabel
import androidx.compose.ui.text.withStyle
import app.mise.ui.theme.Glass
import app.mise.ui.theme.Hairline
import app.mise.ui.theme.SheetColor
import app.mise.ui.theme.Star
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import app.mise.data.RecipeDraft
import app.mise.data.RecipeJson
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.mise.MiseApp
import app.mise.data.CollectionEntity
import app.mise.data.CookLogEntity
import app.mise.data.RecipeRepository
import app.mise.data.RecipeEntity
import app.mise.domain.RecipeLinks
import app.mise.domain.Sections
import kotlinx.coroutines.flow.map
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.ui.text.style.TextOverflow
import app.mise.ui.theme.Tomato
import app.mise.data.RecipePhotoEntity
import app.mise.data.RecipeWithDetails
import app.mise.domain.NinjaSlushi
import app.mise.domain.RecipeCategory
import app.mise.domain.RecipeStatus
import app.mise.domain.Substitutions
import app.mise.domain.Timers
import app.mise.domain.Units
import app.mise.ui.Format
import app.mise.ui.IngredientPhoto
import androidx.compose.ui.draw.alpha
import app.mise.ui.RecipeImage
import app.mise.ui.RoundIconButton
import app.mise.ui.SectionTitle
import app.mise.ui.Sharing
import app.mise.ui.Stepper
import app.mise.ui.PillButton
import app.mise.ui.TightTouch
import app.mise.ui.WhiteCard
import app.mise.ui.cookHistory
import app.mise.ui.imageModel
import app.mise.ui.miseViewModel
import app.mise.ui.savedAgo
import app.mise.ui.theme.Chip
import app.mise.ui.theme.ChipBorder
import app.mise.ui.theme.Herb
import app.mise.ui.theme.HerbDark
import app.mise.ui.theme.Ink
import app.mise.ui.theme.InkMuted
import app.mise.ui.theme.Line
import app.mise.ui.theme.TomatoDark
import app.mise.ui.theme.TomatoDeep
import app.mise.ui.theme.TomatoLight
import coil.compose.AsyncImage
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class RecipeViewModel(private val app: MiseApp, private val recipeId: Long) : ViewModel() {
    private val repo = app.recipes

    val recipe: StateFlow<RecipeWithDetails?> = repo.observeRecipe(recipeId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val collections: StateFlow<List<CollectionEntity>> = repo.observeCollections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val collectionIds: StateFlow<List<Long>> = repo.observeCollectionIds(recipeId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var metric by mutableStateOf(app.settings.metric)
    /** The cook's Slushi vessel lines, in ml. */
    val slushiMinMl: Double get() = NinjaSlushi.ozToMl(app.settings.slushiMinOz)
    val slushiMaxMl: Double get() = NinjaSlushi.ozToMl(app.settings.slushiMaxOz)
    var message by mutableStateOf<String?>(null)

    /** True while the "How was it?" stars are showing. */
    var askingRating by mutableStateOf(false)
        private set

    /** The recipe as it was before the last "I made this", so the cook can undo it. */
    var undoState by mutableStateOf<RecipeRepository.CookUndo?>(null)
        private set

    /** Each time it was made, newest first. */
    val cookLog: StateFlow<List<CookLogEntity>> = repo.observeCookLog(recipeId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Every recipe's title, to find recipes used inside this one ("pizza dough"). */
    val titles: StateFlow<List<RecipeLinks.Title>> = repo.observeRecipes("")
        .map { list -> list.map { RecipeLinks.Title(it.id, it.title) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun saveLogNote(entry: CookLogEntity, note: String) = viewModelScope.launch { repo.setCookLogNote(entry.id, note) }

    fun deleteLogEntry(entry: CookLogEntity) = viewModelScope.launch {
        undoState = null
        repo.deleteCookLogEntry(entry.id)
    }

    val keeperStars: Int get() = app.settings.keeperStars

    fun status(recipe: RecipeEntity): RecipeStatus = RecipeStatus.of(recipe, keeperStars)

    /** Ingredients the last nutrition estimate couldn't count. */
    var notCounted by mutableStateOf<List<String>>(emptyList())
        private set

    /** Swap suggestions for the ingredient the cook tapped. */
    var swapFor by mutableStateOf<String?>(null)
        private set
    var swaps by mutableStateOf<List<String>>(emptyList())
        private set

    fun delete(onDeleted: () -> Unit) = viewModelScope.launch {
        repo.delete(recipeId)
        onDeleted()
    }

    fun startMadeIt() {
        askingRating = true
    }

    fun cancelMadeIt() {
        askingRating = false
    }

    /** "I made this" with stars, without stars (null), or as "not for us". */
    fun recordMade(stars: Int?, notForUs: Boolean = false) = viewModelScope.launch {
        askingRating = false
        undoState = repo.recordMade(recipeId, stars, notForUs)
    }

    /** Changes the stars without counting another cook. */
    fun rate(rating: Int) = viewModelScope.launch { repo.setRating(recipeId, rating) }

    fun undo() = viewModelScope.launch {
        undoState?.let { repo.undoCook(it) }
        undoState = null
    }

    fun moveToTry() = viewModelScope.launch {
        undoState = repo.moveToTry(recipeId)
    }

    fun saveNotes(notes: String) = viewModelScope.launch { repo.setNotes(recipeId, notes) }

    fun addPhotos(uris: List<Uri>) = viewModelScope.launch {
        try {
            uris.forEach { repo.addPhoto(recipeId, it) }
        } catch (e: Exception) {
            message = "Couldn't add that photo."
        }
    }

    fun deletePhoto(photo: RecipePhotoEntity) = viewModelScope.launch {
        if (recipe.value?.recipe?.imageUrl == photo.path) repo.setCover(recipeId, null)
        repo.deletePhoto(photo.id)
    }

    fun useAsCover(photo: RecipePhotoEntity) = viewModelScope.launch { repo.setCover(recipeId, photo.path) }

    fun estimateNutrition() = viewModelScope.launch {
        notCounted = repo.estimateNutrition(recipeId)?.notCounted.orEmpty()
    }

    fun addToList(scale: Double) = viewModelScope.launch {
        val count = app.kitchen.addRecipe(recipeId, scale)
        message = "Added $count items to your shopping list"
    }

    fun plan(day: LocalDate, slot: String) = viewModelScope.launch {
        app.kitchen.plan(day, slot, recipeId)
        message = "Planned for ${day.format(DateTimeFormatter.ofPattern("EEEE, MMM d"))}"
    }

    fun setInCollection(collectionId: Long, inCollection: Boolean) = viewModelScope.launch {
        repo.setInCollection(collectionId, recipeId, inCollection)
    }

    fun createCollection(name: String) = viewModelScope.launch {
        if (name.isBlank()) return@launch
        val id = repo.createCollection(name)
        repo.setInCollection(id, recipeId, true)
    }

    fun showSwaps(ingredientName: String) {
        swapFor = ingredientName
        swaps = Substitutions.forIngredient(ingredientName)
    }

    fun closeSwaps() {
        swapFor = null
        swaps = emptyList()
    }

    fun shareCard(context: Context, scale: Double) {
        val details = recipe.value ?: return
        viewModelScope.launch {
            val file = runCatching { Sharing.writeCard(context, details, scale) }.getOrNull()
            if (file == null) message = "Couldn't make the picture." else Sharing.shareFile(context, file, "image/png", details.recipe.title)
        }
    }

    fun sharePdf(context: Context, scale: Double) {
        val details = recipe.value ?: return
        viewModelScope.launch {
            val file = Sharing.writePdf(context, details, scale)
            Sharing.shareFile(context, file, "application/pdf", details.recipe.title)
        }
    }

    /** Puts the recipe on the clipboard as JSON, with instructions for an AI to fill it out. */
    fun copyForAi(context: Context) {
        val details = recipe.value ?: return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboard.setPrimaryClip(
            android.content.ClipData.newPlainText(details.recipe.title, RecipeJson.aiPrompt(RecipeDraft.from(details))),
        )
        message = "Copied for AI. Paste its answer into Edit → { } (Edit as JSON)."
    }

    fun shareRecipeFile(context: Context) {
        val details = recipe.value ?: return
        viewModelScope.launch {
            val file = Sharing.writeRecipeFile(context, details.recipe.title, app.files.recipesFile(listOf(details)))
            Sharing.shareFile(context, file, "application/json", details.recipe.title)
        }
    }
}

private fun isSlushi(details: RecipeWithDetails) = details.recipe.category == RecipeCategory.NINJA_SLUSHI.name

private fun slushiLiquidMl(details: RecipeWithDetails, scale: Double): Double? =
    NinjaSlushi.liquidMl(details.ingredients.map { it.quantity to it.unit }, scale)

/** Ninja Slushi recipes: the program, how full the vessel will be, and sugar-free ingredients that may not freeze. */
@Composable
private fun SlushiCard(details: RecipeWithDetails, scale: Double, metric: Boolean, minMl: Double, maxMl: Double, modifier: Modifier) {
    val setting = NinjaSlushi.Setting.fromStored(details.recipe.slushiSetting)
    val liquid = slushiLiquidMl(details, scale)
    val sugarFree = NinjaSlushi.sugarFreeIngredients(details.orderedIngredients.map { it.raw })
    fun volume(ml: Double) = if (metric) "${(ml / 10).roundToInt() * 10} ml" else "${(ml / 29.5735).roundToInt()} fl oz"
    val (fill, fillIsProblem) = when {
        liquid == null -> "Keep it between the MIN and MAX lines on the vessel." to false
        liquid > maxMl ->
            "About ${volume(liquid)} of liquid: over the MAX line (${volume(maxMl)}). Make less or run two batches." to true
        liquid < minMl ->
            "About ${volume(liquid)} of liquid: under the MIN line (${volume(minMl)}). Make more so it freezes properly." to true
        else -> "About ${volume(liquid)} of liquid, between the MIN and MAX lines." to false
    }
    Surface(shape = MaterialTheme.shapes.large, color = Ice, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.AcUnit, contentDescription = null, tint = IceInk, modifier = Modifier.size(20.dp))
                Text(
                    setting?.let { "Ninja Slushi · ${it.label} program" } ?: "Ninja Slushi · choose a program in Edit",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                fill,
                style = MaterialTheme.typography.bodyMedium,
                color = if (fillIsProblem) MaterialTheme.colorScheme.error else Ink,
            )
            if (sugarFree.isNotEmpty()) {
                Text(
                    "${sugarFree.joinToString(", ") { "\"${it.take(40)}\"" }} ${if (sugarFree.size == 1) "looks" else "look"} sugar-free. The machine needs real sugar " +
                        "to freeze a drink into slush, so it may stay liquid.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

/** Used to scale recipes that don't say how many they serve. */
private val MULTIPLIERS = listOf(0.5, 1.0, 1.5, 2.0, 3.0, 4.0)

private enum class RecipeTab(val label: String) { INGREDIENTS("Ingredients"), STEPS("Steps"), NOTES("Notes"), NUTRITION("Nutrition") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeScreen(
    recipeId: Long,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onCook: (scale: Double, metric: Boolean) -> Unit,
    /** Opens another recipe, one used in this one ("pizza dough"). */
    onOpenRecipe: (Long) -> Unit = {},
) {
    val vm = miseViewModel(key = "recipe-$recipeId") { RecipeViewModel(it, recipeId) }
    val details by vm.recipe.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.message = null
        }
    }

    // Scaling lives here so cook mode, the list and the PDF all use the same amounts.
    val base = details?.recipe?.servings?.takeIf { it > 0 }
    var servings by rememberSaveable(recipeId, base) { mutableIntStateOf(base ?: 1) }
    var multiplierIndex by rememberSaveable(recipeId) { mutableIntStateOf(1) }
    val scale = if (base != null) servings.toDouble() / base else MULTIPLIERS[multiplierIndex]
    // A slushi batch can't be scaled past the vessel's MAX line.
    val nextScale = if (base != null) (servings + 1).toDouble() / base else MULTIPLIERS.getOrNull(multiplierIndex + 1)
    val fitsNext = details?.let { d ->
        nextScale == null || !isSlushi(d) || (slushiLiquidMl(d, nextScale)?.let { it <= vm.slushiMaxMl } ?: true)
    } ?: true

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (details != null) {
                val ground = MaterialTheme.colorScheme.background
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(ground.copy(alpha = 0f), ground.copy(alpha = 0.92f), ground)))
                        .navigationBarsPadding()
                        .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 12.dp),
                ) {
                    Button(
                        onClick = { onCook(scale, vm.metric) },
                        shape = CircleShape,
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp, pressedElevation = 2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                    ) {
                        Icon(Icons.Outlined.LocalFireDepartment, contentDescription = null, modifier = Modifier.size(20.dp))
                        Text("Start cooking", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        },
    ) { padding ->
        val d = details
        if (d != null) {
            RecipeContent(
                details = d,
                vm = vm,
                padding = padding,
                scale = scale,
                scaleLabel = if (base != null) {
                    if (servings == 1) "1 serving" else "$servings servings"
                } else {
                    Format.multiplier(MULTIPLIERS[multiplierIndex])
                },
                onLess = { if (base != null) servings -= 1 else multiplierIndex -= 1 },
                onMore = { if (base != null) servings += 1 else multiplierIndex += 1 },
                canLess = if (base != null) servings > 1 else multiplierIndex > 0,
                canMore = fitsNext && if (base != null) servings < maxOf(base * 4, 12) else multiplierIndex < MULTIPLIERS.lastIndex,
                onBack = onBack,
                onEdit = onEdit,
                onDelete = { confirmDelete = true },
                onOpenRecipe = onOpenRecipe,
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this recipe?") },
            text = { Text("It will be removed from your library, plans and collections, with its photos. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.delete(onBack)
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }

    vm.swapFor?.let { ingredient ->
        ModalBottomSheet(onDismissRequest = vm::closeSwaps, containerColor = SheetColor) {
            Column(
                Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Instead of $ingredient", style = MaterialTheme.typography.headlineSmall)
                if (vm.swaps.isEmpty()) {
                    Text("No common swaps saved for this one.", color = InkMuted)
                }
                vm.swaps.forEach { swap ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.SwapHoriz, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(swap, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

/**
 * The cover: full width and 3:4 portrait, so tall photos (most are video frames) keep their focal
 * point. A light shade at the top keeps the buttons readable; the bottom fades into the page.
 */
@Composable
private fun RecipeCover(recipe: RecipeEntity) {
    val ground = MaterialTheme.colorScheme.background
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Portrait on phones; capped on tablets and in landscape so the title stays in view.
        val height = minOf(maxWidth * (4f / 3f), 640.dp)
        Box(Modifier.fillMaxWidth().height(height)) {
            RecipeImage(recipe.imageUrl, recipe.title, Modifier.matchParentSize())
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(140.dp)
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.18f), Color.Transparent))),
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(96.dp)
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(ground.copy(alpha = 0f), ground))),
            )
        }
    }
}

/**
 * Back, Edit and More, fixed at the top. Over the cover they are frosted discs on a clear bar;
 * once the cover scrolls away the bar turns frosted and shows the recipe's name.
 */
@Composable
private fun RecipeTopBar(
    collapsed: Boolean,
    details: RecipeWithDetails,
    vm: RecipeViewModel,
    scale: Double,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    val recipe = details.recipe
    val bar by androidx.compose.animation.animateColorAsState(if (collapsed) Glass else Color.Transparent, label = "bar")
    Column(Modifier.fillMaxWidth().background(bar)) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack, bordered = collapsed)
            Box(Modifier.weight(1f)) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = collapsed,
                    enter = androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.fadeOut(),
                ) {
                    Text(
                        recipe.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            RoundIconButton(Icons.Outlined.Edit, "Edit recipe", onEdit, bordered = collapsed)
            Box {
                RoundIconButton(Icons.Outlined.MoreVert, "More", { menuOpen = true }, bordered = collapsed)
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    shape = MaterialTheme.shapes.medium,
                    containerColor = SheetColor,
                    shadowElevation = 12.dp,
                ) {
                    DropdownMenuItem(
                        text = { Text("Share as text") },
                        leadingIcon = { Icon(Icons.Outlined.Share, null) },
                        onClick = {
                            menuOpen = false
                            Sharing.shareText(context, recipe.title, Sharing.recipeText(details, scale))
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Recipe card (picture)") },
                        leadingIcon = { Icon(Icons.Outlined.Image, null) },
                        onClick = {
                            menuOpen = false
                            vm.shareCard(context, scale)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("PDF (to print or send)") },
                        onClick = {
                            menuOpen = false
                            vm.sharePdf(context, scale)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Copy for AI (JSON)") },
                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                        onClick = {
                            menuOpen = false
                            vm.copyForAi(context)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Recipe file (for Simmer)") },
                        onClick = {
                            menuOpen = false
                            vm.shareRecipeFile(context)
                        },
                    )
                    if (vm.status(recipe) != RecipeStatus.TO_TRY) {
                        DropdownMenuItem(
                            text = { Text("Move back to To try") },
                            leadingIcon = { Icon(Icons.Outlined.BookmarkBorder, null) },
                            onClick = {
                                menuOpen = false
                                vm.moveToTry()
                            },
                        )
                    }
                    HorizontalDivider(color = Hairline)
                    DropdownMenuItem(
                        text = { Text("Delete recipe", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        }
        if (collapsed) HorizontalDivider(color = Hairline)
    }
}

/** To try / How was it? / Keeper / Made it / Not for us. */
@Composable
private fun StatusCard(recipe: RecipeEntity, vm: RecipeViewModel) {
    if (vm.askingRating) {
        RatingPrompt(
            keeperStars = vm.keeperStars,
            onRate = { vm.recordMade(it) },
            onSkip = { vm.recordMade(null) },
            onNotAgain = { vm.recordMade(null, notForUs = true) },
            onCancel = vm::cancelMadeIt,
        )
        return
    }
    val undo = vm.undoState != null
    when (vm.status(recipe)) {
        RecipeStatus.TO_TRY -> StatusLine(
            stars = null,
            title = "To try",
            titleColor = TomatoDark,
            subtitle = savedAgo(recipe),
            action = if (undo) "Undo" else "I made this",
            primary = !undo,
            onAction = { if (undo) vm.undo() else vm.startMadeIt() },
        )
        RecipeStatus.KEEPER -> StatusLine(
            stars = recipe.rating,
            title = "Keeper",
            titleColor = HerbInk,
            subtitle = cookHistory(recipe) ?: "Rated ${recipe.rating} stars",
            action = if (undo) "Undo" else "Made it again",
            primary = false,
            onAction = { if (undo) vm.undo() else vm.startMadeIt() },
        )
        RecipeStatus.MADE -> StatusLine(
            stars = recipe.rating,
            title = "Made it",
            titleColor = Ink,
            subtitle = cookHistory(recipe) ?: "Not a Keeper yet",
            action = if (undo) "Undo" else "Made it again",
            primary = false,
            onAction = { if (undo) vm.undo() else vm.startMadeIt() },
        )
        RecipeStatus.NOT_FOR_US -> StatusLine(
            stars = null,
            title = "Not for us",
            titleColor = InkMuted,
            subtitle = "Hidden from Keepers and To try",
            action = if (undo) "Undo" else "Try again",
            primary = false,
            onAction = { if (undo) vm.undo() else vm.moveToTry() },
        )
    }
}

@Composable
private fun StatusLine(
    stars: Int?,
    title: String,
    titleColor: Color,
    subtitle: String,
    action: String,
    primary: Boolean,
    onAction: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (stars != null && stars > 0) {
                    Text(
                        androidx.compose.ui.text.buildAnnotatedString {
                            withStyle(androidx.compose.ui.text.SpanStyle(color = Star)) { append("★".repeat(stars)) }
                            withStyle(androidx.compose.ui.text.SpanStyle(color = InkMuted.copy(alpha = 0.4f))) { append("★".repeat(5 - stars)) }
                        },
                        style = MaterialTheme.typography.labelLarge,
                        letterSpacing = 1.sp,
                    )
                }
                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = titleColor)
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(top = 2.dp))
        }
        PillButton(
            action,
            onAction,
            icon = if (action != "Undo") Icons.Filled.Check else null,
            container = if (primary) Herb else Chip,
            content = if (primary) Color.White else Ink,
        )
    }
}

private val STAR_WORDS = listOf("Didn't like it", "It was okay", "Good", "Really good", "Loved it")

/** "How was it?" — five big star buttons. Used here and at the end of cook mode. */
@Composable
fun RatingPrompt(
    keeperStars: Int,
    onRate: (Int) -> Unit,
    onSkip: () -> Unit,
    onNotAgain: () -> Unit,
    onCancel: (() -> Unit)? = null,
    dark: Boolean = false,
) {
    val fg = if (dark) Color(0xFFF2F1EC) else Ink
    val muted = if (dark) Color(0xFFB9BFBA) else InkMuted
    val tile = if (dark) Color(0xFF232A26) else Chip
    val accent = if (dark) Color(0xFFE8B54E) else Star
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (dark) Color(0xFF181D1A) else Card,
        contentColor = fg,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("How was it?", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (onCancel != null) TextButton(onClick = onCancel) { Text("Cancel", color = muted) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..5).forEach { n ->
                    Surface(
                        onClick = { onRate(n) },
                        shape = MaterialTheme.shapes.small,
                        color = tile,
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                if (n >= keeperStars) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                contentDescription = "$n stars, ${STAR_WORDS[n - 1]}",
                                tint = accent,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                }
            }
            Text(
                "$keeperStars stars or more makes it a Keeper.",
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onSkip) { Text("Skip rating", color = fg) }
                TextButton(onClick = onNotAgain) { Text("Not again", color = fg) }
            }
        }
    }
}

@Composable
private fun RecipeContent(
    details: RecipeWithDetails,
    vm: RecipeViewModel,
    padding: PaddingValues,
    scale: Double,
    scaleLabel: String,
    onLess: () -> Unit,
    onMore: () -> Unit,
    canLess: Boolean,
    canMore: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenRecipe: (Long) -> Unit,
) {
    val recipe = details.recipe
    val uriHandler = LocalUriHandler.current
    val collections by vm.collections.collectAsStateWithLifecycle()
    val inCollections by vm.collectionIds.collectAsStateWithLifecycle()
    val cookLog by vm.cookLog.collectAsStateWithLifecycle()
    val titles by vm.titles.collectAsStateWithLifecycle()
    var editingLog by remember { mutableStateOf<CookLogEntity?>(null) }
    // Recipes used in this one, found by ingredient name (and step text).
    val ingredientLinks = remember(details, titles) {
        details.orderedIngredients.mapNotNull { ing -> RecipeLinks.forIngredient(ing.name, titles, recipe.id)?.let { ing.id to it } }.toMap()
    }
    val stepLinks = remember(details, titles, ingredientLinks) {
        val linked = ingredientLinks.values.map { it.id }.toSet()
        details.orderedSteps.associate { step ->
            // A recipe already linked from an ingredient is only worth repeating in a step that names it.
            step.id to RecipeLinks.forStep(step.text, titles, recipe.id).sortedBy { it.id !in linked }
        }.filterValues { it.isNotEmpty() }
    }
    var tab by rememberSaveable { mutableStateOf(RecipeTab.INGREDIENTS) }
    // Ingredients ticked off while gathering them; kept only while the recipe is open.
    var gathered by rememberSaveable(recipe.id) { mutableStateOf(setOf<Long>()) }
    var editingNotes by remember { mutableStateOf(false) }
    var planning by remember { mutableStateOf(false) }
    var choosingCollections by remember { mutableStateOf(false) }
    var openPhoto by remember { mutableStateOf<RecipePhotoEntity?>(null) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)) { uris ->
        if (uris.isNotEmpty()) vm.addPhotos(uris)
    }
    val side = Modifier.padding(horizontal = 20.dp)
    val context = LocalContext.current
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    // The bar turns frosted once most of the cover has scrolled away.
    val collapsed by remember {
        androidx.compose.runtime.derivedStateOf {
            val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
            listState.firstVisibleItemIndex > 0 || (first != null && listState.firstVisibleItemScrollOffset > first.size * 0.78f)
        }
    }

    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { RecipeCover(recipe) }

        item {
            Column(side) {
                val categoryLabel = app.mise.domain.RecipeCategory.fromStored(recipe.category)?.label
                val eyebrow = (listOfNotNull(categoryLabel) + recipe.tags.split(',').map { it.trim() }.filter { it.isNotEmpty() })
                    .distinct().take(3)
                if (eyebrow.isNotEmpty()) {
                    SmallCapsLabel(eyebrow.joinToString(" · "), modifier = Modifier.padding(bottom = 6.dp))
                }
                Text(recipe.title, style = MaterialTheme.typography.headlineMedium, fontSize = 30.sp, lineHeight = 34.sp)
                recipe.sourceUrl?.let { url ->
                    val host = runCatching { Uri.parse(url).host?.removePrefix("www.") }.getOrNull() ?: url
                    Text(
                        host,
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkMuted,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            // The link is editable, so it may not be something the phone can open.
                            .clickable { runCatching { uriHandler.openUri(url) } },
                    )
                }
            }
        }

        val stats = listOfNotNull(
            recipe.totalMinutes?.let { "Total" to Format.minutes(it) },
            recipe.prepMinutes?.let { "Prep" to Format.minutes(it) },
            recipe.cookMinutes?.let { "Cook" to Format.minutes(it) },
            recipe.calories?.let { "Calories" to (if (recipe.nutritionEstimated) "~$it" else "$it") },
        )
        if (stats.isNotEmpty()) {
            item { StatStrip(stats, side) }
        }

        item { Box(side) { StatusCard(recipe, vm) } }

        item {
            Row(side, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionTile("Plan", Icons.Outlined.CalendarMonth, Modifier.weight(1f)) { planning = true }
                ActionTile(
                    if (inCollections.isEmpty()) "Collection" else "In ${inCollections.size}",
                    Icons.Outlined.Folder,
                    Modifier.weight(1f),
                ) { choosingCollections = true }
                ActionTile("Add to list", Icons.AutoMirrored.Outlined.PlaylistAdd, Modifier.weight(1f)) { vm.addToList(scale) }
                ActionTile("Share", Icons.Outlined.Share, Modifier.weight(1f)) {
                    Sharing.shareText(context, recipe.title, Sharing.recipeText(details, scale))
                }
            }
        }

        item {
            UnderlineTabs(
                tabs = RecipeTab.entries.map { t -> Segment(t.label, count = if (t == RecipeTab.STEPS) details.steps.size else null) },
                selectedIndex = tab.ordinal,
                onSelect = { tab = RecipeTab.entries[it] },
                modifier = side.padding(top = 8.dp),
            )
        }

        when (tab) {
            RecipeTab.INGREDIENTS -> {
                item {
                    Row(side, verticalAlignment = Alignment.CenterVertically) {
                        Stepper(
                            label = scaleLabel,
                            onDecrease = onLess,
                            onIncrease = onMore,
                            canDecrease = canLess,
                            canIncrease = canMore,
                            decreaseDescription = "Make less",
                            increaseDescription = "Make more",
                        )
                        Box(Modifier.weight(1f))
                        UnitToggle(metric = vm.metric, onChange = { vm.metric = it })
                    }
                }
                recipe.yieldText?.takeIf { it.isNotBlank() }?.let { made ->
                    item {
                        Text(
                            "Makes " + scaledYield(made, scale),
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkMuted,
                            modifier = side.padding(top = 2.dp),
                        )
                    }
                }
                if (isSlushi(details)) {
                    item { SlushiCard(details, scale, vm.metric, vm.slushiMinMl, vm.slushiMaxMl, side) }
                }
                item {
                    Column(side) {
                        var group: String? = null
                        details.orderedIngredients.forEach { ingredient ->
                            val section = ingredient.section?.takeIf { it.isNotBlank() }
                            if (section != group) {
                                group = section
                                if (section != null) SectionHeading(section, Modifier.padding(top = 18.dp, bottom = 2.dp))
                            }
                            val linked = ingredientLinks[ingredient.id]
                            val amount = Format.amount(ingredient, scale, vm.metric)
                            val hasSwaps = Substitutions.forIngredient(ingredient.name).isNotEmpty()
                            val checked = ingredient.id in gathered
                            val doneColor = if (checked) InkMuted else Ink
                            val strike = if (checked) TextDecoration.LineThrough else null
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .toggleable(value = checked, role = Role.Checkbox) {
                                        gathered = if (checked) gathered - ingredient.id else gathered + ingredient.id
                                    }
                                    .padding(vertical = 8.dp),
                                // Top-aligned, so the tick and Swap sit on the first line of a long name.
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                // Tick and text centred on the photo's height; long names wrap below.
                                TickCircle(checked, Modifier.padding(top = 11.dp))
                                IngredientPhoto(ingredient.name, Modifier.alpha(if (checked) 0.5f else 1f))
                                // The amount leads the name in bold, rather than sitting in a fixed
                                // column that left a wide gap after short amounts like "2".
                                Column(Modifier.weight(1f).padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        androidx.compose.ui.text.buildAnnotatedString {
                                            if (amount != null) {
                                                withStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold)) { append(amount) }
                                                append(" ")
                                                append(ingredient.name)
                                            } else {
                                                append(ingredient.raw)
                                            }
                                        },
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = doneColor,
                                        textDecoration = strike,
                                    )
                                    if (linked != null) RecipeLinkChip(linked.title) { onOpenRecipe(linked.id) }
                                }
                                if (linked == null && hasSwaps) {
                                    // Centred on the first line and allowed to overhang it, so rows with
                                    // a Swap chip are no taller than rows without one.
                                    Box(Modifier.padding(top = 10.dp).height(24.dp).wrapContentHeight(unbounded = true)) {
                                        SwapChip(ingredient.name) { vm.showSwaps(ingredient.name) }
                                    }
                                }
                            }
                            HorizontalDivider(color = Hairline)
                        }
                    }
                }
            }

            RecipeTab.STEPS -> itemsIndexed(details.orderedSteps, key = { _, step -> step.id }) { index, step ->
                val text = Units.convertTemperatures(step.text, vm.metric)
                val timers = Timers.find(step.text)
                val section = step.section?.takeIf { it.isNotBlank() }
                val startsGroup = section != null && section != details.orderedSteps.getOrNull(index - 1)?.section?.takeIf { it.isNotBlank() }
                Column {
                    if (startsGroup) SectionHeading(section!!, side.padding(top = if (index == 0) 0.dp else 10.dp, bottom = 10.dp))
                    Row(side, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "${index + 1}",
                            color = HerbInk,
                            style = MaterialTheme.typography.headlineSmall,
                            fontSize = 22.sp,
                            modifier = Modifier.width(26.dp),
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(text, style = MaterialTheme.typography.bodyLarge)
                            timers.forEach { timer ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Outlined.Timer, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text(
                                        "${Timers.clock(timer.seconds)} timer in cook mode",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            stepLinks[step.id]?.forEach { linked ->
                                RecipeLinkChip(linked.title) { onOpenRecipe(linked.id) }
                            }
                        }
                    }
                }
            }

            RecipeTab.NOTES -> {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = NotesYellow,
                        modifier = side
                            .fillMaxWidth()
                            .clickable { editingNotes = true },
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("My notes", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                recipe.notes.ifBlank { "Tap to add notes, like what you changed and how it turned out." },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (recipe.notes.isBlank()) InkMuted else Ink,
                            )
                        }
                    }
                }
                recipe.sourceNotes?.takeIf { it.isNotBlank() }?.let { fromRecipe ->
                    item {
                        WhiteCard(side.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("From the recipe", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(fromRecipe, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                item { CookLogCard(recipe, cookLog, side, onOpen = { editingLog = it }) }
                item {
                    Column(side, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Photos", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            details.photos.sortedByDescending { it.isOriginal }.forEach { photo ->
                                Box {
                                    AsyncImage(
                                        model = imageModel(photo.path),
                                        contentDescription = if (photo.isOriginal) "Original scan" else "Your photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(88.dp)
                                            .clip(MaterialTheme.shapes.medium)
                                            .clickable { openPhoto = photo },
                                    )
                                    if (photo.isOriginal) {
                                        Text(
                                            "Original",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(4.dp)
                                                .background(Color(0xAA000000), MaterialTheme.shapes.extraSmall)
                                                .padding(horizontal = 4.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                            Box(
                                Modifier
                                    .size(88.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(Chip)
                                    .clickable {
                                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Add your photo")
                            }
                        }
                    }
                }
                val occasionLabel = app.mise.domain.Occasion.fromStored(recipe.occasion)?.let { "For ${it.label.lowercase()}" }
                val categoryLabel = app.mise.domain.RecipeCategory.fromStored(recipe.category)?.label
                val labels = listOfNotNull(categoryLabel, occasionLabel) + recipe.tags.split(',').filter { it.isNotBlank() }
                if (labels.isNotEmpty()) {
                    item {
                        Text(
                            labels.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted,
                            modifier = side,
                        )
                    }
                }
            }

            RecipeTab.NUTRITION -> item { Box(side) { NutritionCard(details, vm) } }
        }
    }
    RecipeTopBar(collapsed, details, vm, scale, onBack, onEdit, onDelete)
    }

    if (editingNotes) {
        NotesDialog(recipe.notes, onDismiss = { editingNotes = false }, onSave = {
            vm.saveNotes(it)
            editingNotes = false
        })
    }
    editingLog?.let { entry ->
        LogEntryDialog(
            entry = entry,
            onDismiss = { editingLog = null },
            onSave = {
                vm.saveLogNote(entry, it)
                editingLog = null
            },
            onDelete = {
                vm.deleteLogEntry(entry)
                editingLog = null
            },
        )
    }
    if (planning) {
        PlanDialog(onDismiss = { planning = false }, onPlan = { day, slot ->
            vm.plan(day, slot)
            planning = false
        })
    }
    if (choosingCollections) {
        CollectionsDialog(
            collections = collections,
            selected = inCollections.toSet(),
            onToggle = vm::setInCollection,
            onCreate = vm::createCollection,
            onDismiss = { choosingCollections = false },
        )
    }
    openPhoto?.let { photo ->
        AlertDialog(
            onDismissRequest = { openPhoto = null },
            text = {
                AsyncImage(
                    model = imageModel(photo.path),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.useAsCover(photo)
                    openPhoto = null
                }) { Text("Use as cover") }
            },
            dismissButton = {
                TextButton(onClick = {
                    vm.deletePhoto(photo)
                    openPhoto = null
                }) { Text("Delete") }
            },
        )
    }
}

/** One of the four actions under the status line: an icon over a short label on a soft tile. */
@Composable
private fun ActionTile(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = Chip.copy(alpha = 0.65f),
        contentColor = HerbInk,
        modifier = modifier.heightIn(min = 62.dp),
    ) {
        Column(
            Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(21.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Total / Prep / Calories in a row between two hairlines, with no box. */
@Composable
private fun StatStrip(stats: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        HorizontalDivider(color = Hairline)
        Row(Modifier.height(IntrinsicSize.Min).padding(vertical = 12.dp)) {
            stats.forEachIndexed { index, (label, value) ->
                if (index > 0) VerticalDivider(color = Hairline, modifier = Modifier.padding(horizontal = 14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(label, style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    Text(value, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        HorizontalDivider(color = Hairline)
    }
}

/** Round tick for an ingredient you've gathered. */
@Composable
private fun TickCircle(checked: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(22.dp)
            .clip(CircleShape)
            .then(if (checked) Modifier.background(Herb) else Modifier.border(1.5.dp, InkMuted.copy(alpha = 0.45f), CircleShape)),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
    }
}

/** A group's name over its ingredients or steps, e.g. "For the sauce". */
@Composable
private fun SectionHeading(name: String, modifier: Modifier = Modifier) {
    Text(
        name,
        modifier = modifier,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.ExtraBold,
        color = HerbInk,
    )
}

/** Opens a recipe used in this one, e.g. the dough recipe from "1 batch pizza dough". */
@Composable
private fun RecipeLinkChip(title: String, onClick: () -> Unit) = TightTouch {
    Surface(onClick = onClick, shape = CircleShape, color = HerbLight, contentColor = HerbInk) {
        Row(
            Modifier
                .height(30.dp)
                .widthIn(max = 240.dp)
                .padding(horizontal = 10.dp)
                .semantics(mergeDescendants = true) { contentDescription = "Open the recipe $title" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(Icons.Outlined.MenuBook, contentDescription = null, modifier = Modifier.size(14.dp))
            Text(
                title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val LOG_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy")

private fun logDay(millis: Long): String =
    java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(LOG_DAY)

/** Every time the recipe was made, newest first, with the stars and a note about how it went. */
@Composable
private fun CookLogCard(recipe: RecipeEntity, log: List<CookLogEntity>, modifier: Modifier, onOpen: (CookLogEntity) -> Unit) {
    WhiteCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.History, contentDescription = null, tint = Herb, modifier = Modifier.size(18.dp))
                Text(
                    "Cooking log",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                )
                if (log.isNotEmpty()) {
                    Text(if (log.size == 1) "1 time" else "${log.size} times", style = MaterialTheme.typography.labelMedium, color = InkMuted)
                }
            }
            if (log.isEmpty()) {
                Text(
                    "Each time you tap \"I made this\" or finish cook mode, it's added here with your stars. " +
                        "Tap a day to note how it went.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
            log.forEach { entry ->
                HorizontalDivider(color = Hairline)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(entry) }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(logDay(entry.cookedAt), style = MaterialTheme.typography.titleSmall)
                        Text(
                            entry.note.ifBlank { "Add a note" },
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 1.dp),
                            color = if (entry.note.isBlank()) InkMuted else Ink,
                        )
                    }
                    entry.rating?.let {
                        Text("★".repeat(it), color = Star, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            val earlier = recipe.timesCooked - log.size
            if (earlier > 0) {
                HorizontalDivider(color = Hairline)
                Text(
                    if (earlier == 1) "Made once more before the log started" else "Made $earlier more times before the log started",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun LogEntryDialog(entry: CookLogEntity, onDismiss: () -> Unit, onSave: (String) -> Unit, onDelete: () -> Unit) {
    var text by remember(entry.id) { mutableStateOf(entry.note) }
    var confirmDelete by remember(entry.id) { mutableStateOf(false) }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Remove this day?") },
            text = { Text("It comes off the log, and the recipe counts one time fewer.") },
            confirmButton = { TextButton(onClick = onDelete) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(logDay(entry.cookedAt)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                entry.rating?.let { Text("★".repeat(it) + "  ·  ${STAR_WORDS[it - 1]}", color = InkMuted) }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    placeholder = { Text("Too salty; 10 minutes less next time.") },
                )
                TextButton(onClick = { confirmDelete = true }) { Text("Remove from log", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SwapChip(ingredient: String, onClick: () -> Unit) = TightTouch {
    Surface(onClick = onClick, shape = CircleShape, color = TomatoLight, contentColor = TomatoDark) {
        Row(
            Modifier
                .height(30.dp)
                .padding(horizontal = 10.dp)
                .semantics(mergeDescendants = true) { contentDescription = "Swaps for $ingredient" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(14.dp))
            Text("Swap", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun UnitToggle(metric: Boolean, onChange: (Boolean) -> Unit) = TightTouch {
    // Same 44dp height as the servings stepper beside it.
    Row(
        Modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(Chip)
            .padding(3.dp),
    ) {
        listOf(false to "US", true to "Metric").forEach { (value, label) ->
            val selected = metric == value
            Surface(
                selected = selected,
                onClick = { onChange(value) },
                shape = CircleShape,
                color = if (selected) (if (app.mise.ui.theme.isDarkTheme) Color(0xFF3A3A37) else Card) else Color.Transparent,
                shadowElevation = if (selected) 1.dp else 0.dp,
                modifier = Modifier.fillMaxHeight(),
            ) {
                Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun NutritionCard(details: RecipeWithDetails, vm: RecipeViewModel) {
    val r = details.recipe
    val hasNutrition = r.calories != null || r.proteinGrams != null || r.carbsGrams != null || r.fatGrams != null
    WhiteCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Nutrition per serving", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (hasNutrition && r.nutritionEstimated) {
                    Text("Estimated", style = MaterialTheme.typography.labelMedium, color = InkMuted)
                }
            }
            if (hasNutrition) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    r.calories?.let { NutritionValue("Calories", "$it") }
                    r.proteinGrams?.let { NutritionValue("Protein", Format.grams(it)) }
                    r.carbsGrams?.let { NutritionValue("Carbs", Format.grams(it)) }
                    r.fatGrams?.let { NutritionValue("Fat", Format.grams(it)) }
                }
                val more = listOfNotNull(
                    r.saturatedFatGrams?.let { "Saturated fat" to Format.grams(it) },
                    r.fiberGrams?.let { "Fiber" to Format.grams(it) },
                    r.sugarGrams?.let { "Sugar" to Format.grams(it) },
                    r.sodiumMg?.let { "Sodium" to "${Math.round(it)} mg" },
                    r.cholesterolMg?.let { "Cholesterol" to "${Math.round(it)} mg" },
                )
                if (more.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
                        more.forEach { (label, value) ->
                            Row {
                                Text(label, style = MaterialTheme.typography.bodyMedium, color = InkMuted, modifier = Modifier.weight(1f))
                                Text(value, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                if (r.nutritionEstimated) {
                    if (vm.notCounted.isNotEmpty()) {
                        Text(
                            "Not counted: " + vm.notCounted.joinToString(", "),
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted,
                        )
                    }
                    TextButton(onClick = vm::estimateNutrition) { Text("Recalculate") }
                }
            } else {
                Text(
                    "Not in the original recipe. Simmer can estimate it from the ingredients using USDA food data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted,
                )
                OutlinedButton(onClick = vm::estimateNutrition) { Text("Estimate from ingredients") }
            }
        }
    }
}

/** "12 sliders" at double size -> "24 sliders"; wording without a leading number stays as written. */
internal fun scaledYield(text: String, scale: Double): String {
    if (scale == 1.0) return text
    val m = Regex("""^(\d+(?:\.\d+)?)(\s*(?:-|to)\s*(\d+(?:\.\d+)?))?""").find(text) ?: return text
    fun scaled(n: String) = Format.quantity(n.toDouble() * scale, null)
    val low = scaled(m.groupValues[1])
    val range = m.groupValues[3].takeIf { it.isNotEmpty() }?.let { " to " + scaled(it) }.orEmpty()
    return low + range + text.substring(m.range.last + 1)
}

@Composable
private fun NutritionValue(label: String, value: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = InkMuted)
    }
}

@Composable
private fun NotesDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("My notes") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 4,
                placeholder = { Text("Used less sugar. Kids loved it.") },
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun PlanDialog(onDismiss: () -> Unit, onPlan: (LocalDate, String) -> Unit) {
    var slot by remember { mutableStateOf("Dinner") }
    val today = LocalDate.now()
    val formatter = DateTimeFormatter.ofPattern("EEE, MMM d")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to meal plan") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Breakfast", "Lunch", "Dinner").forEach { s ->
                        FilterChip(selected = slot == s, onClick = { slot = s }, label = { Text(s) })
                    }
                }
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    (0L until 14L).forEach { offset ->
                        val day = today.plusDays(offset)
                        Text(
                            when (offset) {
                                0L -> "Today"
                                1L -> "Tomorrow"
                                else -> day.format(formatter)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlan(day, slot) }
                                .padding(vertical = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun CollectionsDialog(
    collections: List<CollectionEntity>,
    selected: Set<Long>,
    onToggle: (Long, Boolean) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Collections") },
        text = {
            Column {
                if (collections.isEmpty()) {
                    Text("Group recipes into collections like \"Weeknight dinners\" or \"Grandma's recipes\".", color = InkMuted)
                }
                collections.forEach { c ->
                    val checked = c.id in selected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onToggle(c.id, !checked) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { onToggle(c.id, it) })
                        Text(c.name)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text("New collection") },
                    )
                    IconButton(onClick = {
                        onCreate(newName)
                        newName = ""
                    }, enabled = newName.isNotBlank()) {
                        Icon(Icons.Filled.Add, contentDescription = "Create collection")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
