package app.mise.ui.shopping

import app.mise.ui.theme.Card
import app.mise.ui.theme.OnInk
import app.mise.ui.AddField
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import app.mise.ui.theme.Chip
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FabPosition
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import app.mise.ui.UndoOffer
import app.mise.ui.UndoSnackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.mise.MiseApp
import app.mise.data.ShoppingItemEntity
import app.mise.domain.Shopping
import app.mise.ui.Format
import app.mise.ui.IngredientPhoto
import app.mise.ui.MiseChip
import app.mise.ui.RoundIconButton
import app.mise.ui.ScreenHeader
import app.mise.ui.Sharing
import app.mise.ui.SmallCapsLabel
import app.mise.ui.edit.whiteFieldColors
import app.mise.ui.miseViewModel
import app.mise.ui.theme.ChipBorder
import app.mise.ui.theme.Herb
import app.mise.ui.theme.Ink
import app.mise.ui.theme.InkMuted
import app.mise.ui.theme.Line
import app.mise.ui.theme.Hairline
import app.mise.ui.bleed
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ShoppingViewModel(private val app: MiseApp) : ViewModel() {
    val items: StateFlow<List<ShoppingItemEntity>> = app.kitchen.observeShopping()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var newItem by mutableStateOf("")

    /** Show only the items for this recipe; null shows everything. */
    var forRecipe by mutableStateOf<String?>(null)

    fun add() {
        val text = newItem
        newItem = ""
        viewModelScope.launch { app.kitchen.addTyped(text) }
    }

    fun toggle(item: ShoppingItemEntity) = viewModelScope.launch { app.kitchen.setChecked(item.id, !item.checked) }
    /** The last removal, offered for Undo. */
    var undo by mutableStateOf<UndoOffer?>(null)

    fun undoShown(offer: UndoOffer) {
        if (undo === offer) undo = null
    }

    private fun offerUndo(removed: List<ShoppingItemEntity>, message: String) {
        if (removed.isEmpty()) return
        undo = UndoOffer(message) { viewModelScope.launch { app.kitchen.restoreItems(removed) } }
    }

    private fun items(n: Int) = if (n == 1) "1 item" else "$n items"

    fun delete(item: ShoppingItemEntity) = viewModelScope.launch {
        app.kitchen.deleteItem(item.id)
        offerUndo(listOf(item), "Removed ${item.name}")
    }

    fun clearChecked() = viewModelScope.launch {
        val removed = app.kitchen.clearChecked()
        offerUndo(removed, "Cleared ${items(removed.size)}")
    }

    fun clearAll() = viewModelScope.launch {
        val removed = app.kitchen.clearList()
        offerUndo(removed, "Cleared the list (${items(removed.size)})")
    }

    fun share(context: android.content.Context) = viewModelScope.launch {
        Sharing.shareText(context, "Shopping list", app.kitchen.shoppingText())
    }
}

private fun ShoppingItemEntity.recipes(): List<String> =
    fromRecipes.split(" · ").map { it.trim() }.filter { it.isNotEmpty() }

@Composable
fun ShoppingScreen(contentPadding: PaddingValues) {
    val vm = miseViewModel { ShoppingViewModel(it) }
    val all by vm.items.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    val recipes = all.flatMap { it.recipes() }.groupingBy { it }.eachCount()
    val filter = vm.forRecipe?.takeIf { it in recipes }
    val items = if (filter == null) all else all.filter { filter in it.recipes() }
    val left = all.count { !it.checked }
    val checked = all.count { it.checked }
    val snackbar = remember { SnackbarHostState() }
    UndoSnackbar(snackbar, vm.undo, vm::undoShown)

    Scaffold(
        modifier = Modifier.padding(bottom = contentPadding.calculateBottomPadding()),
        contentWindowInsets = WindowInsets.statusBars,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButtonPosition = FabPosition.Center,
        floatingActionButton = {
            if (checked > 0) {
                Button(
                    onClick = vm::clearChecked,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Ink, contentColor = OnInk),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp),
                    contentPadding = PaddingValues(horizontal = 22.dp),
                    modifier = Modifier.height(54.dp),
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Clear $checked checked", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleSmall)
                }
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = padding.calculateTopPadding() + 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                ScreenHeader(
                    title = "Shopping list",
                    eyebrow = when {
                        all.isEmpty() -> "Nothing on the list"
                        recipes.isEmpty() -> "$left to get"
                        else -> "$left to get · from ${recipes.size} recipe" + if (recipes.size == 1) "" else "s"
                    },
                ) {
                    if (left > 0) RoundIconButton(Icons.Outlined.Share, "Share list", { vm.share(context) })
                    Box {
                        RoundIconButton(Icons.Outlined.MoreVert, "More", { menuOpen = true })
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("Clear checked items") }, onClick = {
                                menuOpen = false
                                vm.clearChecked()
                            })
                            DropdownMenuItem(text = { Text("Clear whole list") }, onClick = {
                                menuOpen = false
                                vm.clearAll()
                            })
                        }
                    }
                }
            }
            if (all.isNotEmpty()) {
                item {
                    // How much of the shop is done.
                    LinearProgressIndicator(
                        progress = { checked.toFloat() / all.size },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                        color = Herb,
                        trackColor = Chip,
                        drawStopIndicator = {},
                        gapSize = 0.dp,
                    )
                }
            }
            item {
                AddField(
                    value = vm.newItem,
                    onValueChange = { vm.newItem = it },
                    placeholder = "Add an item, e.g. 2 lemons",
                    addDescription = "Add item",
                    onAdd = vm::add,
                    capitalizeSentences = true,
                )
            }
            if (recipes.size > 1) {
                item {
                    Row(
                        Modifier.bleed(20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        recipes.entries.sortedByDescending { it.value }.forEach { (title, count) ->
                            MiseChip("$title · $count", selected = filter == title, onClick = {
                                vm.forRecipe = if (filter == title) null else title
                            })
                        }
                    }
                }
            }
            if (all.isEmpty()) {
                item {
                    Text(
                        "Add items here, or use the list button on a recipe or \"Shop for the week\" on your plan. " +
                            "The same ingredient from different recipes is combined into one line.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = InkMuted,
                    )
                }
            }
            Shopping.AISLES.forEach { aisle ->
                val inAisle = items.filter { it.aisle == aisle }.sortedBy { it.checked }
                if (inAisle.isNotEmpty()) {
                    item(key = "aisle-$aisle") {
                        AisleCard(aisle, inAisle, onToggle = vm::toggle, onDelete = vm::delete)
                    }
                }
            }
        }
    }
}

@Composable
private fun AisleCard(
    aisle: String,
    items: List<ShoppingItemEntity>,
    onToggle: (ShoppingItemEntity) -> Unit,
    onDelete: (ShoppingItemEntity) -> Unit,
) {
    val left = items.count { !it.checked }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = Card,
        contentColor = Ink,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                SmallCapsLabel(aisle, modifier = Modifier.weight(1f))
                Text(if (left == 0) "All done" else "$left left", style = MaterialTheme.typography.labelMedium, color = InkMuted)
            }
            // Dividers start under the item names, as in a grouped list, not under the ticks.
            items.forEachIndexed { i, item ->
                if (i > 0) HorizontalDivider(color = Hairline, modifier = Modifier.padding(start = 52.dp))
                ItemRow(item, onToggle = { onToggle(item) }, onDelete = { onDelete(item) })
            }
        }
    }
}

@Composable
private fun ItemRow(item: ShoppingItemEntity, onToggle: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .toggleable(value = item.checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (item.checked) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(Herb), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
        } else {
            Box(Modifier.size(24.dp).border(1.5.dp, InkMuted.copy(alpha = 0.45f), CircleShape))
        }
        IngredientPhoto(item.name, Modifier.alpha(if (item.checked) 0.5f else 1f), size = 40.dp)
        Column(
            Modifier
                .weight(1f)
                .padding(vertical = 8.dp)
                .alpha(if (item.checked) 0.5f else 1f),
        ) {
            Text(
                item.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                textDecoration = if (item.checked) TextDecoration.LineThrough else null,
            )
            if (item.fromRecipes.isNotBlank()) {
                Text(item.fromRecipes, style = MaterialTheme.typography.bodySmall, color = InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Format.amount(item.quantity, null, item.unit)?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = InkMuted)
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Outlined.Close, contentDescription = "Remove ${item.name}", tint = InkMuted, modifier = Modifier.size(20.dp))
        }
    }
}
