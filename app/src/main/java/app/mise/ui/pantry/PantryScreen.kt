package app.mise.ui.pantry

import app.mise.ui.theme.Card
import app.mise.ui.theme.HerbInk
import app.mise.ui.AddField
import app.mise.ui.theme.HerbLight
import app.mise.ui.theme.HerbDark
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.mise.MiseApp
import app.mise.data.PantryItemEntity
import app.mise.domain.PantryMatcher
import app.mise.domain.RecipeStatus
import app.mise.ui.Format
import app.mise.ui.IngredientPhoto
import app.mise.ui.RecipeImage
import app.mise.ui.ScreenHeader
import app.mise.ui.SmallCapsLabel
import app.mise.ui.StatusBadge
import app.mise.ui.edit.whiteFieldColors
import app.mise.ui.miseViewModel
import app.mise.ui.theme.ChipBorder
import app.mise.ui.theme.Ink
import app.mise.ui.theme.InkMuted
import app.mise.ui.theme.Line
import app.mise.ui.theme.TomatoDark
import app.mise.ui.theme.TomatoDeep
import app.mise.ui.theme.TomatoLight
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PantryViewModel(private val app: MiseApp) : ViewModel() {
    val pantry: StateFlow<List<PantryItemEntity>> = app.kitchen.observePantry()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val matches: StateFlow<List<PantryMatcher.Match>> = app.kitchen.observeMatches()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var newItem by mutableStateOf("")
    var message by mutableStateOf<String?>(null)

    val keeperStars: Int get() = app.settings.keeperStars

    fun add() {
        val text = newItem
        newItem = ""
        viewModelScope.launch { app.kitchen.addPantry(text) }
    }

    fun toggleUseSoon(item: PantryItemEntity) = viewModelScope.launch { app.kitchen.setUseSoon(item.id, !item.useSoon) }
    fun remove(item: PantryItemEntity) = viewModelScope.launch { app.kitchen.removePantry(item.id) }

    fun addMissing(match: PantryMatcher.Match) = viewModelScope.launch {
        val count = app.kitchen.addNames(match.missing, match.recipe.recipe.title)
        message = "Added $count items to your shopping list"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantryScreen(contentPadding: PaddingValues, onOpenRecipe: (Long) -> Unit) {
    val vm = miseViewModel { PantryViewModel(it) }
    val pantry by vm.pantry.collectAsStateWithLifecycle()
    val matches by vm.matches.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<PantryItemEntity?>(null) }

    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.message = null
        }
    }

    // Recipes that use up "use soon" items come first.
    val ready = matches.filter { it.missing.isEmpty() }.sortedByDescending { it.usesSoon.size }
    val almost = matches.filter { it.missing.size in 1..3 }.sortedWith(compareBy({ it.missing.size }, { -it.usesSoon.size }))
    val useSoon = pantry.filter { it.useSoon }
    val onHand = pantry.filter { !it.useSoon }

    Scaffold(
        modifier = Modifier.padding(bottom = contentPadding.calculateBottomPadding()),
        contentWindowInsets = WindowInsets.statusBars,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = padding.calculateTopPadding() + 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                ScreenHeader(
                    title = "What can I make?",
                    eyebrow = if (pantry.isEmpty()) "Your pantry" else "${pantry.size} things in your kitchen",
                )
            }
            item {
                AddField(
                    value = vm.newItem,
                    onValueChange = { vm.newItem = it },
                    placeholder = "What's in your fridge? e.g. eggs, spinach",
                    addDescription = "Add to pantry",
                    onAdd = vm::add,
                )
            }
            if (pantry.isEmpty()) {
                item {
                    Text(
                        "Add what you have, and Simmer shows which saved recipes you can make, starting with ones that use " +
                            "things you want to use up. Salt, pepper, oil and water are assumed.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = InkMuted,
                    )
                }
            } else {
                if (useSoon.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SmallCapsLabel("Use soon", color = TomatoDeep)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                useSoon.forEach { PantryChip(it, onClick = { editing = it }) }
                            }
                        }
                    }
                }
                if (onHand.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SmallCapsLabel("On hand")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                onHand.forEach { PantryChip(it, onClick = { editing = it }) }
                            }
                        }
                    }
                }
                item {
                    Text("Tap an item to mark it \"use soon\" or remove it.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                }

                item { CountHeading("Ready to cook", ready.size) }
                if (ready.isEmpty()) {
                    item { Text("Nothing yet with only what's here.", color = InkMuted) }
                }
                items(ready, key = { "ready-${it.recipe.recipe.id}" }) { match ->
                    MatchCard(match, vm.keeperStars, onOpen = { onOpenRecipe(match.recipe.recipe.id) }, onAddMissing = null)
                }
                if (almost.isNotEmpty()) {
                    item { CountHeading("Almost there", almost.size) }
                    items(almost, key = { "almost-${it.recipe.recipe.id}" }) { match ->
                        MatchCard(match, vm.keeperStars, onOpen = { onOpenRecipe(match.recipe.recipe.id) }, onAddMissing = { vm.addMissing(match) })
                    }
                }
            }
        }
    }

    editing?.let { item ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(item.name) },
            confirmButton = {
                TextButton(onClick = {
                    vm.toggleUseSoon(item)
                    editing = null
                }) { Text(if (item.useSoon) "Not urgent" else "Use soon") }
            },
            dismissButton = {
                TextButton(onClick = {
                    vm.remove(item)
                    editing = null
                }) { Text("Remove") }
            },
        )
    }
}

/** "Ready to cook 3": a bold heading with a muted count, as on the library's sections. */
@Composable
private fun CountHeading(title: String, count: Int) {
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text("$count", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = InkMuted)
    }
}

@Composable
private fun PantryChip(item: PantryItemEntity, onClick: () -> Unit) = app.mise.ui.TightTouch {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (item.useSoon) TomatoLight else Card,
        contentColor = if (item.useSoon) TomatoDark else Ink,
    ) {
        Row(
            Modifier.height(36.dp).padding(start = 4.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IngredientPhoto(item.name, size = 28.dp, shape = CircleShape)
            Text(
                item.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (item.useSoon) FontWeight.SemiBold else FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun MatchCard(match: PantryMatcher.Match, keeperStars: Int, onOpen: () -> Unit, onAddMissing: (() -> Unit)?) {
    val recipe = match.recipe.recipe
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.medium,
        color = Card,
        contentColor = Ink,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RecipeImage(recipe.imageUrl, recipe.title, Modifier.size(56.dp).clip(MaterialTheme.shapes.extraSmall))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(recipe.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                when {
                    match.usesSoon.isNotEmpty() -> Text(
                        "Uses up " + match.usesSoon.joinToString(", "),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = TomatoDeep,
                    )
                    match.missing.isEmpty() -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Check, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(
                            buildString {
                                append("You have everything")
                                recipe.totalMinutes?.let { append(" · ${Format.minutes(it)}") }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }
                if (match.missing.isNotEmpty()) {
                    Text("Missing: " + match.missing.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = InkMuted)
                }
            }
            if (onAddMissing != null) {
                app.mise.ui.PillButton(
                    "List",
                    onAddMissing,
                    icon = Icons.Filled.Add,
                    container = HerbLight,
                    content = HerbInk,
                    modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Add missing to shopping list" },
                )
            } else {
                StatusBadge(RecipeStatus.of(recipe, keeperStars), recipe.rating)
            }
        }
    }
}
