package app.mise.ui.settings

import app.mise.ui.theme.ThemeMode
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.compose.material3.TextButton
import app.mise.MiseApp
import app.mise.data.CollectionEntity
import app.mise.data.RecipeDraft
import app.mise.data.RecipeRescan
import app.mise.data.RecipeRescanner
import androidx.compose.material3.LinearProgressIndicator
import app.mise.domain.NinjaSlushi
import app.mise.ui.Stepper
import app.mise.ui.Sharing
import app.mise.ui.WhiteCard
import app.mise.ui.UndoOffer
import app.mise.ui.UndoSnackbar
import app.mise.ui.miseViewModel
import app.mise.ui.theme.InkMuted
import app.mise.ui.theme.TomatoDark
import app.mise.ui.theme.TomatoDeep
import app.mise.ui.theme.TomatoLight
import app.mise.ui.RoundIconButton
import app.mise.ui.Segment
import app.mise.ui.SegmentedControl
import app.mise.ui.SmallCapsLabel
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.temporal.ChronoUnit
import app.mise.ui.update.UpdateSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import java.time.LocalDate

class SettingsViewModel(private val app: MiseApp) : ViewModel() {
    val settings = app.settings
    val updates = app.updates
    val rescanner = app.rescanner
    val collections: StateFlow<List<CollectionEntity>> = app.recipes.observeCollections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    var message by mutableStateOf<String?>(null)
    val recipeCount: StateFlow<Int> = app.recipes.observeRecipes("").map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun backup(context: Context, uri: Uri) = viewModelScope.launch {
        message = try {
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { app.files.writeBackup(it) }
                    ?: error("Couldn't write the file")
            }
            settings.markBackedUp()
            "Backup saved"
        } catch (e: Exception) {
            "Couldn't save the backup"
        }
    }

    fun restore(context: Context, uri: Uri) = viewModelScope.launch {
        message = try {
            val count = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { app.files.restoreBackup(it) }
                    ?: error("Couldn't read the file")
            }
            "Restored $count recipes"
        } catch (e: IllegalArgumentException) {
            e.message ?: "That isn't a Simmer backup file."
        } catch (e: Exception) {
            "Couldn't restore that backup"
        }
    }

    fun shareCollection(context: Context, collection: CollectionEntity) = viewModelScope.launch {
        val recipes = app.recipes.recipesInCollection(collection.id)
        if (recipes.isEmpty()) {
            message = "That collection is empty"
            return@launch
        }
        val file = Sharing.writeRecipeFile(context, collection.name, app.files.recipesFile(recipes))
        Sharing.shareFile(context, file, "application/json", collection.name)
    }

    /** The last deleted collection, offered for Undo. */
    var undo by mutableStateOf<UndoOffer?>(null)

    fun undoShown(offer: UndoOffer) {
        if (undo === offer) undo = null
    }

    fun deleteCollection(collection: CollectionEntity) = viewModelScope.launch {
        val deleted = app.recipes.deleteCollection(collection)
        undo = UndoOffer("Deleted “${collection.name}” (recipes kept)") {
            viewModelScope.launch { app.recipes.restoreCollection(deleted) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    /** Opens a recipe file on the Add screen, where its recipes are reviewed one by one. */
    onImportFile: (Uri) -> Unit,
) {
    val vm = miseViewModel { SettingsViewModel(it) }
    val context = LocalContext.current
    val collections by vm.collections.collectAsStateWithLifecycle()
    val recipeCount by vm.recipeCount.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    UndoSnackbar(snackbar, vm.undo, vm::undoShown)

    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.message = null
        }
    }

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { vm.backup(context, it) }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.restore(context, it) }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(onImportFile)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
                Text("Settings", style = MaterialTheme.typography.headlineMedium)
            }

            val lastBackup = vm.settings.lastBackupAt
            val daysSince = lastBackup?.let { ChronoUnit.DAYS.between(Instant.ofEpochMilli(it), Instant.now()) }
            if (recipeCount > 0 && (daysSince == null || daysSince >= 30)) {
                BackupReminder(
                    title = if (daysSince == null) "Not backed up yet" else "No backup in $daysSince days",
                    subtitle = "$recipeCount recipes, plans and photos live only on this phone",
                    onBackup = { backupLauncher.launch("mise-backup-${LocalDate.now()}.json") },
                )
            }

            Section("Appearance") {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Theme", style = MaterialTheme.typography.bodyLarge)
                    SegmentedControl(
                        segments = ThemeMode.entries.map { Segment(it.label) },
                        selectedIndex = vm.settings.themeMode.ordinal,
                        onSelect = { vm.settings.updateThemeMode(ThemeMode.entries[it]) },
                    )
                }
            }

            Section("Keepers & To try") {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("A Keeper is rated", style = MaterialTheme.typography.bodyLarge)
                        Text("Lower ratings count as \"made it\"", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    }
                    Box(Modifier.width(168.dp)) {
                        SegmentedControl(
                            segments = listOf(Segment("3★+"), Segment("4★+"), Segment("5★")),
                            selectedIndex = vm.settings.keeperStars - 3,
                            onSelect = { vm.settings.updateKeeperStars(it + 3) },
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ToggleRow(
                    "Ask how it went after cooking",
                    "Finishing cook mode asks for stars",
                    vm.settings.askAfterCooking,
                    vm.settings::updateAskAfterCooking,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ToggleRow(
                    "Suggest To try recipes",
                    "Fill empty nights in your plan",
                    vm.settings.suggestToTry,
                    vm.settings::updateSuggestToTry,
                )
            }

            Section("Cooking") {
                ToggleRow("Show metric amounts", "Grams and milliliters instead of cups and ounces", vm.settings.metric, vm.settings::updateMetric)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ToggleRow("Read steps aloud", "In cook mode, using the phone's voice", vm.settings.readStepsAloud, vm.settings::updateReadStepsAloud)
            }

            Section("Ninja Slushi") {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Match the MIN and MAX lines on your vessel. Slushi recipes warn when a batch is outside them, " +
                            "and scaling stops at MAX.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted,
                    )
                    val s = vm.settings
                    SlushiLineRow("MIN line", s.slushiMinOz, onLess = { s.updateSlushiLines(s.slushiMinOz - 2, s.slushiMaxOz) }, onMore = {
                        s.updateSlushiLines(s.slushiMinOz + 2, maxOf(s.slushiMaxOz, s.slushiMinOz + 6))
                    }, canLess = s.slushiMinOz > 4)
                    SlushiLineRow("MAX line", s.slushiMaxOz, onLess = {
                        s.updateSlushiLines(minOf(s.slushiMinOz, s.slushiMaxOz - 6), s.slushiMaxOz - 2)
                    }, onMore = { s.updateSlushiLines(s.slushiMinOz, s.slushiMaxOz + 2) }, canLess = s.slushiMaxOz > 8)
                    if (s.slushiMinOz != NinjaSlushi.DEFAULT_MIN_OZ || s.slushiMaxOz != NinjaSlushi.DEFAULT_MAX_OZ) {
                        TextButton(onClick = { s.updateSlushiLines(NinjaSlushi.DEFAULT_MIN_OZ, NinjaSlushi.DEFAULT_MAX_OZ) }) {
                            Text("Reset to ${NinjaSlushi.DEFAULT_MIN_OZ}–${NinjaSlushi.DEFAULT_MAX_OZ} fl oz")
                        }
                    }
                }
            }

            Section("Collections") {
                if (collections.isEmpty()) {
                    Text(
                        "Create collections from a recipe's Collections button. Share one as a file, and family can open it in Simmer to add the recipes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkMuted,
                        modifier = Modifier.padding(14.dp),
                    )
                }
                collections.forEachIndexed { index, c ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(c.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        IconButton(onClick = { vm.shareCollection(context, c) }) {
                            Icon(Icons.Outlined.Share, contentDescription = "Share ${c.name}")
                        }
                        IconButton(onClick = { vm.deleteCollection(c) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete ${c.name} (recipes are kept)")
                        }
                    }
                }
            }

            Section("Recipe details") { RescanCard(vm) }

            Section("Backup") {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Everything stays on this phone. Save a backup file to Google Drive or anywhere else, and restore " +
                            "it on a new phone. Android's own device backup also includes Simmer when it's turned on.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkMuted,
                    )
                    OutlinedButton(onClick = { backupLauncher.launch("mise-backup-${LocalDate.now()}.json") }, modifier = Modifier.fillMaxWidth()) {
                        Text("Save a backup")
                    }
                    OutlinedButton(onClick = { restoreLauncher.launch(arrayOf("application/json", "*/*")) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Restore from a backup")
                    }
                    OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "application/ld+json", "*/*")) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Import a recipe file")
                    }
                }
            }

            if (vm.updates.enabled) {
                Section("App updates") { UpdateSettings(vm.updates, vm.settings) }
            }

            Section("Ingredient photos") {
                Text(
                    "Ingredient photos come from TheMealDB (themealdb.com) and, for foods it doesn't have, from " +
                        "Wikipedia articles. Wikipedia's photos are by many photographers and shared on Wikimedia " +
                        "Commons under Creative Commons and similar licences. Photos load over the internet the first " +
                        "time and are kept on this phone after that.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkMuted,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }
    }
}

@Composable
private fun SlushiLineRow(label: String, oz: Int, onLess: () -> Unit, onMore: () -> Unit, canLess: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text("${(NinjaSlushi.ozToMl(oz) / 10).roundToInt() * 10} ml", style = MaterialTheme.typography.bodySmall, color = InkMuted)
        }
        Stepper(
            label = "$oz fl oz",
            onDecrease = onLess,
            onIncrease = onMore,
            canDecrease = canLess,
            canIncrease = oz < 200,
            decreaseDescription = "Lower the $label",
            increaseDescription = "Raise the $label",
        )
    }
}

/** "Rescan all recipes": fills in what older imports missed, with progress and a summary. */
@Composable
private fun RescanCard(vm: SettingsViewModel) {
    val state by vm.rescanner.state.collectAsStateWithLifecycle()
    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Reads each saved recipe's web page again and fills in what's missing: cooking times, the author's notes, " +
                "ingredient groups, what it makes, nutrition and missing photos. Videos and scans get times from their steps. " +
                "Nothing you've typed or changed is replaced.",
            style = MaterialTheme.typography.bodyMedium,
            color = InkMuted,
        )
        when (val s = state) {
            is RecipeRescanner.State.Running -> {
                LinearProgressIndicator(
                    progress = { if (s.total == 0) 0f else s.done.toFloat() / s.total },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Checking ${s.done + 1} of ${s.total}: ${s.current}",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted,
                    maxLines = 1,
                )
                OutlinedButton(onClick = vm.rescanner::cancel, modifier = Modifier.fillMaxWidth()) { Text("Stop") }
            }
            is RecipeRescanner.State.Finished -> {
                Text(rescanSummary(s), style = MaterialTheme.typography.bodyMedium)
                if (s.unreadable.isNotEmpty()) {
                    Text(
                        "Couldn't read: " + s.unreadable.joinToString(", ") +
                            ". These sites turn away apps; open the recipe's link and import it from the browser to refresh it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = vm.rescanner::start, modifier = Modifier.weight(1f)) { Text("Rescan again") }
                    TextButton(onClick = vm.rescanner::dismiss) { Text("Done") }
                }
            }
            RecipeRescanner.State.Idle ->
                OutlinedButton(onClick = vm.rescanner::start, modifier = Modifier.fillMaxWidth()) { Text("Rescan all recipes") }
        }
    }
}

private fun rescanSummary(s: RecipeRescanner.State.Finished): String {
    if (s.updated == 0) return "Checked ${s.checked} recipes. Nothing was missing that could be filled in."
    val what = RecipeRescan.Filled.entries.mapNotNull { f -> s.counts[f]?.let { "${f.label} on $it" } }
    return "Updated ${s.updated} of ${s.checked} recipes: " + what.joinToString(", ") + "."
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallCapsLabel(title, modifier = Modifier.padding(top = 4.dp))
        WhiteCard(Modifier.fillMaxWidth()) { Column { content() } }
    }
}

@Composable
private fun BackupReminder(title: String, subtitle: String, onBackup: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.medium, color = TomatoLight, contentColor = TomatoDark) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Outlined.SaveAlt, contentDescription = null)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = onBackup,
                colors = ButtonDefaults.buttonColors(containerColor = TomatoDeep),
                modifier = Modifier.heightIn(min = 44.dp),
            ) { Text("Back up", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = InkMuted)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
