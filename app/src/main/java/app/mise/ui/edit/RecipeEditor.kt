package app.mise.ui.edit

import app.mise.ui.theme.Card
import app.mise.ui.theme.OnInk
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.outlined.Park
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.LocalBar
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Tapas
import androidx.compose.material3.FilterChip
import androidx.compose.ui.graphics.vector.ImageVector
import app.mise.data.RecipeDraft
import app.mise.data.RecipeSource
import app.mise.domain.NinjaSlushi
import app.mise.domain.Occasion
import app.mise.domain.RecipeCategory
import app.mise.domain.Sections
import androidx.compose.material.icons.outlined.ViewAgenda
import app.mise.ui.theme.InkMuted
import app.mise.importer.IngredientParser
import app.mise.ui.RecipeImage
import app.mise.ui.imageModel
import coil.compose.AsyncImage
import app.mise.ui.SectionTitle
import app.mise.ui.theme.Ink

/**
 * The review / edit form shared by importing and editing: every field is editable,
 * ingredient lines without an amount are highlighted, and lines can be added or removed.
 */
@Composable
fun RecipeEditor(
    draft: RecipeDraft,
    onChange: (RecipeDraft) -> Unit,
    contentPadding: PaddingValues,
    /** When set, the cover gets a Change button (or an Add a photo button when there is none). */
    onEditCover: (() -> Unit)? = null,
    /** How many pictures the import offers as covers; shown on the Change button when more than one. */
    coverChoices: Int = 0,
    /** Shown above everything else, e.g. a note that the recipe is already saved. */
    header: (@Composable () -> Unit)? = null,
) {
    val flagged = draft.ingredients.count { it.isNotBlank() && !Sections.isHeader(it) && IngredientParser.parse(it).needsReview }

    LazyColumn(
        // The bars are padding, not content padding: the list's viewport then ends at the Save bar, so the
        // field being typed in scrolls into view above it (and the keyboard) instead of behind it.
        Modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding(), bottom = contentPadding.calculateBottomPadding()),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (header != null) item(key = "header") { header() }
        if (flagged > 0) {
            item(key = "flagged") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                ) {
                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.ErrorOutline, contentDescription = null)
                        Text(
                            if (flagged == 1) {
                                "1 ingredient has no amount. It's marked below; add one or leave it."
                            } else {
                                "$flagged ingredients have no amount. They're marked below; add amounts or leave them."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }

        if (draft.source == RecipeSource.HANDWRITTEN && draft.originalPhotos.isNotEmpty()) {
            // The card stays in view while the cook types what the phone couldn't read.
            itemsIndexed(draft.originalPhotos, key = { i, _ -> "card-$i" }) { _, path ->
                AsyncImage(
                    model = imageModel(path),
                    contentDescription = "Recipe card",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .clip(MaterialTheme.shapes.large),
                )
            }
        } else if (draft.imageUrl != null) {
            item(key = "cover") {
                Box {
                    RecipeImage(
                        draft.imageUrl,
                        draft.title,
                        Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(MaterialTheme.shapes.large),
                    )
                    if (onEditCover != null) {
                        Surface(
                            onClick = onEditCover,
                            shape = CircleShape,
                            color = Card,
                            contentColor = Ink,
                            shadowElevation = 2.dp,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text(
                                    if (coverChoices > 1) "Change · $coverChoices photos" else "Change",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            }
        } else if (onEditCover != null) {
            item(key = "add-photo") {
                OutlinedButton(onClick = onEditCover, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Add a photo", Modifier.padding(start = 8.dp))
                }
            }
        }

        item(key = "title") {
            EditorField(
                value = draft.title,
                onValueChange = { onChange(draft.copy(title = it)) },
                label = "Title",
                modifier = Modifier.fillMaxWidth(),
                capitalization = KeyboardCapitalization.Words,
            )
        }
        if (draft.quick) {
            // An idea: a name, a line about how it's done, and when it's for. Nothing else is needed.
            item(key = "notes") { NotesField(draft, onChange) }
            item(key = "category") { CategoryRow(draft, onChange) }
            if (draft.category == RecipeCategory.NINJA_SLUSHI) {
                item(key = "slushi") { SlushiSettingRow(draft, onChange) }
            }
            item(key = "occasion") { OccasionRow(draft, onChange) }
            item(key = "expand") {
                TextButton(onClick = { onChange(draft.copy(quick = false)) }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text("Add ingredients and steps", Modifier.padding(start = 6.dp))
                }
            }
            return@LazyColumn
        }
        if (draft.existingId == null && draft.notes.isNotBlank()) {
            item(key = "notes") { NotesField(draft, onChange) }
        }
        item(key = "serves") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Serves", draft.servings, { onChange(draft.copy(servings = it)) }, Modifier.weight(1f))
                NumberField("Prep min", draft.prepMinutes, { onChange(draft.copy(prepMinutes = it)) }, Modifier.weight(1f))
            }
        }
        item(key = "times") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Cook min", draft.cookMinutes, { onChange(draft.copy(cookMinutes = it)) }, Modifier.weight(1f))
                NumberField("Total min", draft.totalMinutes, { onChange(draft.copy(totalMinutes = it)) }, Modifier.weight(1f))
            }
        }
        item(key = "yield") {
            EditorField(
                value = draft.yieldText,
                onValueChange = { onChange(draft.copy(yieldText = it)) },
                label = "Makes (e.g. 12 sliders, 2 loaves)",
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item(key = "tags") {
            EditorField(
                value = draft.tags,
                onValueChange = { onChange(draft.copy(tags = it)) },
                label = "Tags, separated by commas",
                modifier = Modifier.fillMaxWidth(),
                capitalization = KeyboardCapitalization.Words,
            )
        }
        item(key = "category") { CategoryRow(draft, onChange) }
        if (draft.category == RecipeCategory.NINJA_SLUSHI) {
            item(key = "slushi") { SlushiSettingRow(draft, onChange) }
        }
        item(key = "occasion") { OccasionRow(draft, onChange) }
        item(key = "source") {
            // Kept so the cook can go back to the original page or video.
            EditorField(
                value = draft.sourceUrl.orEmpty(),
                onValueChange = { onChange(draft.copy(sourceUrl = it)) },
                label = "Source link",
                modifier = Modifier.fillMaxWidth(),
                capitalization = KeyboardCapitalization.None,
                keyboardType = KeyboardType.Uri,
            )
        }

        item(key = "ingredients-title") { SectionTitle("Ingredients", Modifier.padding(top = 8.dp)) }
        itemsIndexed(draft.ingredients, key = { index, _ -> "ingredient-$index" }) { index, line ->
            if (Sections.isHeader(line)) {
                SectionHeaderField(
                    line = line,
                    placeholder = "e.g. For the sauce",
                    onChange = { onChange(draft.copy(ingredients = draft.ingredients.replaceAt(index, it))) },
                    onRemove = { onChange(draft.copy(ingredients = draft.ingredients.removeAtIndex(index))) },
                )
                return@itemsIndexed
            }
            val needsAmount = line.isNotBlank() && IngredientParser.parse(line).needsReview
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = line,
                    onValueChange = { onChange(draft.copy(ingredients = draft.ingredients.replaceAt(index, it))) },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("e.g. 2 cups flour") },
                    isError = needsAmount,
                    supportingText = if (needsAmount) ({ Text("No amount") }) else null,
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    colors = whiteFieldColors(),
                )
                IconButton(onClick = { onChange(draft.copy(ingredients = draft.ingredients.removeAtIndex(index))) }) {
                    Icon(Icons.Outlined.Close, contentDescription = "Remove ingredient ${index + 1}")
                }
            }
        }
        item(key = "ingredients-add") {
            Row {
                TextButton(onClick = { onChange(draft.copy(ingredients = draft.ingredients + "")) }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text("Add ingredient", Modifier.padding(start = 6.dp))
                }
                TextButton(onClick = { onChange(draft.copy(ingredients = draft.ingredients.withSection())) }) {
                    Icon(Icons.Outlined.ViewAgenda, contentDescription = null)
                    Text("Add section", Modifier.padding(start = 6.dp))
                }
            }
        }

        item(key = "steps-title") { SectionTitle("Steps", Modifier.padding(top = 8.dp)) }
        itemsIndexed(draft.steps, key = { index, _ -> "step-$index" }) { index, step ->
            if (Sections.isHeader(step)) {
                SectionHeaderField(
                    line = step,
                    placeholder = "e.g. Frosting",
                    onChange = { onChange(draft.copy(steps = draft.steps.replaceAt(index, it))) },
                    onRemove = { onChange(draft.copy(steps = draft.steps.removeAtIndex(index))) },
                )
                return@itemsIndexed
            }
            // Steps are numbered straight through, across sections.
            val number = draft.steps.take(index + 1).count { !Sections.isHeader(it) }
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .padding(top = 16.dp, end = 10.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Ink),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("$number", color = OnInk, style = MaterialTheme.typography.labelMedium)
                }
                OutlinedTextField(
                    value = step,
                    onValueChange = { onChange(draft.copy(steps = draft.steps.replaceAt(index, it))) },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Describe this step") },
                    minLines = 2,
                    shape = MaterialTheme.shapes.small,
                    colors = whiteFieldColors(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                IconButton(onClick = { onChange(draft.copy(steps = draft.steps.removeAtIndex(index))) }) {
                    Icon(Icons.Outlined.Close, contentDescription = "Remove step $number")
                }
            }
        }
        item(key = "steps-add") {
            Row {
                TextButton(onClick = { onChange(draft.copy(steps = draft.steps + "")) }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text("Add step", Modifier.padding(start = 6.dp))
                }
                TextButton(onClick = { onChange(draft.copy(steps = draft.steps.withSection())) }) {
                    Icon(Icons.Outlined.ViewAgenda, contentDescription = null)
                    Text("Add section", Modifier.padding(start = 6.dp))
                }
            }
        }
        item(key = "source-notes-title") { SectionTitle("Recipe notes", Modifier.padding(top = 8.dp)) }
        item(key = "source-notes") {
            OutlinedTextField(
                value = draft.sourceNotes,
                onValueChange = { onChange(draft.copy(sourceNotes = it)) },
                placeholder = { Text("Tips and swaps from the recipe's author") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                shape = MaterialTheme.shapes.small,
                colors = whiteFieldColors(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
        }
    }
}

@Composable
private fun NotesField(draft: RecipeDraft, onChange: (RecipeDraft) -> Unit) {
    OutlinedTextField(
        value = draft.notes,
        onValueChange = { onChange(draft.copy(notes = it)) },
        label = { Text("Notes") },
        placeholder = { Text("e.g. Canned rolls, butter the pie iron, 3–4 min a side over coals") },
        modifier = Modifier.fillMaxWidth(),
        minLines = 3,
        shape = MaterialTheme.shapes.small,
        colors = whiteFieldColors(),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
}

/** "Category": meal, dessert, drink… Tapping the chosen one again clears it. */
@Composable
private fun CategoryRow(draft: RecipeDraft, onChange: (RecipeDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Category", style = MaterialTheme.typography.labelLarge, color = InkMuted)
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RecipeCategory.entries.forEach { c ->
                FilterChip(
                    selected = draft.category == c,
                    onClick = {
                        val category = if (draft.category == c) null else c
                        // Filing it as a slushi suggests a program, which the cook can change.
                        val setting = draft.slushiSetting ?: if (category == RecipeCategory.NINJA_SLUSHI) {
                            NinjaSlushi.detectSetting(draft.title, draft.tags.split(','), draft.ingredients)
                        } else {
                            null
                        }
                        onChange(draft.copy(category = category, slushiSetting = setting))
                    },
                    label = { Text(c.label) },
                    leadingIcon = { Icon(categoryIcon(c), contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
            }
        }
    }
}

/** The Ninja Slushi program the recipe runs on; tapping the chosen one again clears it. */
@Composable
private fun SlushiSettingRow(draft: RecipeDraft, onChange: (RecipeDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Slushi program", style = MaterialTheme.typography.labelLarge, color = InkMuted)
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NinjaSlushi.Setting.entries.forEach { s ->
                FilterChip(
                    selected = draft.slushiSetting == s,
                    onClick = { onChange(draft.copy(slushiSetting = if (draft.slushiSetting == s) null else s)) },
                    label = { Text(s.label) },
                )
            }
        }
    }
}

fun categoryIcon(category: RecipeCategory): ImageVector = when (category) {
    RecipeCategory.MEAL -> Icons.Outlined.Restaurant
    RecipeCategory.DESSERT -> Icons.Outlined.Cake
    RecipeCategory.DRINK -> Icons.Outlined.LocalBar
    RecipeCategory.NINJA_SLUSHI -> Icons.Outlined.AcUnit
    RecipeCategory.APPETIZER -> Icons.Outlined.Tapas
    RecipeCategory.OTHER -> Icons.Outlined.Category
}

/** "Only for": an occasion keeps the recipe out of everyday meal planning. */
@Composable
private fun OccasionRow(draft: RecipeDraft, onChange: (RecipeDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Only for", style = MaterialTheme.typography.labelLarge, color = InkMuted)
            Occasion.entries.forEach { o ->
                FilterChip(
                    selected = draft.occasion == o,
                    onClick = { onChange(draft.copy(occasion = if (draft.occasion == o) null else o)) },
                    label = { Text(o.label) },
                    leadingIcon = { Icon(occasionIcon(o), contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
            }
        }
        if (draft.occasion != null) {
            Text(
                "Left out of everyday meal planning. Find it under ${draft.occasion.label} in Recipes.",
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
            )
        }
    }
}

fun occasionIcon(occasion: Occasion): ImageVector = when (occasion) {
    Occasion.CAMPING -> Icons.Outlined.Park
}

/** Discard / Save bar under the editor. */
@Composable
fun EditorActions(
    saveLabel: String,
    saving: Boolean,
    onDiscard: () -> Unit,
    onSave: () -> Unit,
    discardLabel: String = "Discard",
) {
    Surface(color = Card, shadowElevation = 8.dp) {
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(onClick = onDiscard, modifier = Modifier.weight(1f).height(52.dp)) {
                Text(discardLabel)
            }
            Button(onClick = onSave, enabled = !saving, modifier = Modifier.weight(2f).height(52.dp)) {
                Text(saveLabel, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun EditorField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier,
        singleLine = true,
        shape = MaterialTheme.shapes.small,
        colors = whiteFieldColors(),
        keyboardOptions = KeyboardOptions(capitalization = capitalization, keyboardType = keyboardType),
    )
}

@Composable
private fun NumberField(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> onValueChange(text.filter { it.isDigit() }.take(4)) },
        label = { Text(label) },
        modifier = modifier,
        singleLine = true,
        shape = MaterialTheme.shapes.small,
        colors = whiteFieldColors(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@Composable
fun whiteFieldColors() = OutlinedTextFieldDefaults.colors(
    unfocusedContainerColor = Card,
    focusedContainerColor = Card,
    errorContainerColor = Card,
)

/** A group heading ("For the sauce") among the ingredient or step lines. */
@Composable
private fun SectionHeaderField(line: String, placeholder: String, onChange: (String) -> Unit, onRemove: () -> Unit) {
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = Sections.editableName(line),
            onValueChange = { onChange(Sections.header(it)) },
            modifier = Modifier.weight(1f),
            label = { Text("Section") },
            placeholder = { Text(placeholder) },
            singleLine = true,
            textStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            leadingIcon = { Icon(Icons.Outlined.ViewAgenda, contentDescription = null, modifier = Modifier.size(18.dp)) },
            shape = MaterialTheme.shapes.small,
            colors = whiteFieldColors(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        IconButton(onClick = onRemove) {
            Icon(Icons.Outlined.Close, contentDescription = "Remove section (its lines stay)")
        }
    }
}

/** Adds a new, empty section with one empty line under it. */
private fun List<String>.withSection(): List<String> {
    // A lone empty line (a brand-new recipe) becomes the section's first line.
    val kept = if (all { it.isBlank() }) emptyList() else this
    return kept + Sections.header("") + ""
}

private fun List<String>.replaceAt(index: Int, value: String): List<String> =
    toMutableList().also { it[index] = value }

private fun List<String>.removeAtIndex(index: Int): List<String> =
    toMutableList().also { it.removeAt(index) }.ifEmpty { listOf("") }
