package app.mise.ui.add

import app.mise.ui.theme.Card
import app.mise.ui.theme.OnInk
import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import app.mise.ui.imageModel
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.outlined.Link
import androidx.compose.runtime.remember
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mise.MiseApp
import app.mise.SharedContent
import app.mise.data.RecipeDraft
import app.mise.data.RecipeSource
import app.mise.domain.DuplicateRecipes
import app.mise.importer.ImportException
import app.mise.importer.ImportedRecipe
import app.mise.importer.RecipeLinkImporter
import app.mise.importer.SiteBlockedException
import app.mise.importer.StepTimes
import app.mise.importer.TextRecipeParser
import app.mise.ui.edit.EditorActions
import app.mise.ui.edit.JsonEditDialog
import app.mise.data.RecipeJson
import app.mise.domain.RecipeCategory
import androidx.compose.material.icons.outlined.DataObject
import app.mise.ui.edit.RecipeEditor
import app.mise.ui.edit.whiteFieldColors
import app.mise.ui.miseViewModel
import app.mise.ui.theme.Ink
import app.mise.ui.theme.InkMuted
import coil.compose.AsyncImage
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

sealed interface AddState {
    data object Choose : AddState
    data class Loading(val message: String) : AddState
    /** Camera pages captured so far, waiting for "Read recipe". */
    data class Pages(val uris: List<Uri>, val handwritten: Boolean) : AddState
    /** Recipe text copied from anywhere, pasted in to be read. */
    data object Paste : AddState
    data class Editing(val draft: RecipeDraft) : AddState
    /** The site turned the app away, so the page is opened in a WebView and read from there. */
    data class Browser(val url: String) : AddState
    /** Several links pasted or shared at once, being read one after another before review. */
    data class Bulk(val total: Int, val done: Int, val found: Int, val failed: List<BulkFailure>) : AddState
    /** A bulk import's recipes have all been reviewed. */
    data class BulkDone(val saved: Int, val skipped: Int, val failed: List<BulkFailure>) : AddState
}

/** A link from a bulk import that didn't come in, and why. */
data class BulkFailure(val url: String, val reason: String)

class AddRecipeViewModel(private val app: MiseApp) : ViewModel() {
    var url by mutableStateOf("")
    var state: AddState by mutableStateOf(AddState.Choose)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var saving by mutableStateOf(false)
        private set

    init {
        app.pendingShare?.let {
            app.pendingShare = null
            handleShare(it)
        }
    }

    fun handleShare(content: SharedContent) {
        when (content) {
            is SharedContent.Text -> {
                val links = RecipeLinkImporter.extractUrls(content.text)
                // Shared text with no link in it is the recipe itself (e.g. selected in a notes app).
                if (links.isEmpty() && looksLikeRecipeText(content.text)) {
                    pasteText = content.text
                    state = AddState.Paste
                    return readPasted()
                }
                url = if (links.size > 1) links.joinToString("\n") else links.firstOrNull() ?: content.text
                if (links.isNotEmpty()) importLink()
            }
            is SharedContent.Images -> importImages(content.uris, handwritten = false)
            is SharedContent.Pdf -> importPdf(content.uri)
            is SharedContent.RecipeFile -> importFile(content.uri)
        }
    }

    /** Links in the field; more than one turns Import into a bulk import. */
    val pastedLinks: List<String>
        get() = RecipeLinkImporter.extractUrls(url)

    fun importLink() {
        val links = pastedLinks
        if (links.size > 1) return importLinks(links)
        // A whole recipe pasted into the link field is read as text instead.
        if (links.isEmpty() && looksLikeRecipeText(url)) {
            pasteText = url
            url = ""
            state = AddState.Paste
            return readPasted()
        }
        val link = links.firstOrNull() ?: url.trim()
        if (link.isBlank()) return
        val message = if (RecipeLinkImporter.isVideo(link)) "Reading the video's recipe…" else "Reading the recipe…"
        error = null
        state = AddState.Loading(message)
        viewModelScope.launch {
            app.importer.fromLink(link).fold(onSuccess = ::startReviews, onFailure = { fail(it) })
        }
    }

    /**
     * A bulk import under way: links still being read, then the recipes reviewed one by one.
     * Null outside a bulk import.
     */
    private class BulkRun(val links: List<String>) {
        val found = mutableListOf<ImportedRecipe>()
        val failed = mutableListOf<BulkFailure>()
        var read = 0
        var saved = 0
        var skipped = 0
    }

    private var bulk: BulkRun? = null
    private var bulkJob: Job? = null

    /** True while reviewing a bulk import's recipes, where Skip and Back move through the queue. */
    val inBulkReview: Boolean
        get() = bulk != null && state is AddState.Editing

    /**
     * Reads each link in turn, then hands every recipe found to the review screen one at a time
     * ("Recipe 2 of 8"), the same queue a slideshow of several meals uses. Links that fail,
     * including sites that only let browsers in, are listed once the review is done.
     */
    private fun importLinks(links: List<String>) {
        error = null
        val run = BulkRun(links)
        bulk = run
        url = ""
        state = AddState.Bulk(links.size, 0, 0, emptyList())
        bulkJob = viewModelScope.launch {
            for (link in links) {
                val result = app.importer.fromLink(link)
                // Stop may have been tapped while this link was being read; its recipes are dropped.
                ensureActive()
                result.fold(
                    onSuccess = { run.found += it },
                    onFailure = { e ->
                        val reason = if (e is SiteBlockedException) "Only opens in a browser" else e.message ?: "Import failed."
                        run.failed += BulkFailure(link, reason)
                    },
                )
                run.read++
                state = AddState.Bulk(links.size, run.read, run.found.size, run.failed.toList())
            }
            reviewBulk()
        }
    }

    /** Stops reading links and reviews what was found so far; the unread links are listed as not imported. */
    fun stopBulk() {
        val run = bulk ?: return
        if (state !is AddState.Bulk) return
        bulkJob?.cancel()
        run.links.drop(run.read).forEach { run.failed += BulkFailure(it, "Not read (stopped)") }
        run.read = run.links.size
        reviewBulk()
    }

    private fun reviewBulk() {
        val run = bulk ?: return
        if (run.found.isEmpty()) return finishBulk()
        startReviews(run.found.toList())
    }

    private fun finishBulk() {
        val run = bulk ?: return
        bulk = null
        queued = emptyList()
        queueTotal = 1
        state = AddState.BulkDone(run.saved, run.skipped, run.failed.toList())
    }

    /** Imports one link that failed in a bulk import on its own, with the usual review and browser fallback. */
    fun retryLink(link: String) {
        url = link
        importLink()
    }

    /** Recipes still to review after the one on screen (a slideshow of several meals). */
    var queued by mutableStateOf<List<ImportedRecipe>>(emptyList())
        private set
    /** How many recipes this import brought in, for "Recipe 2 of 4". */
    var queueTotal by mutableStateOf(1)
        private set

    private fun startReviews(recipes: List<ImportedRecipe>) {
        // Several meals from one slideshow share its link, so only their titles can tell them apart.
        sharedLink = recipes.size > 1 && recipes.map { it.sourceUrl }.distinct().size == 1
        queueTotal = recipes.size.coerceAtLeast(1)
        queued = recipes.drop(1)
        recipes.firstOrNull()?.let(::startReview) ?: fail(ImportException("Couldn't find a recipe there."))
    }

    /**
     * Leaves the recipe on screen unsaved: moves on to the next one in the queue, ends a bulk
     * review after its last recipe, or otherwise goes back to the start.
     */
    fun discard() {
        bulk?.let { it.skipped++ }
        val next = queued.firstOrNull()
        when {
            next != null -> {
                queued = queued.drop(1)
                startReview(next)
            }
            bulk != null -> finishBulk()
            else -> backToChoose()
        }
    }

    fun importImages(uris: List<Uri>, handwritten: Boolean) {
        if (uris.isEmpty()) return
        when {
            handwritten -> run("Reading the card…") { app.importer.fromHandwrittenCard(uris) }
            uris.size > 1 -> run("Reading ${uris.size} pages…") { app.importer.fromImages(uris) }
            else -> run("Reading the page…") { app.importer.fromImages(uris) }
        }
    }

    fun importPdf(uri: Uri) = run("Reading the PDF…") { app.importer.fromPdf(uri) }

    fun importFile(uri: Uri) {
        error = null
        state = AddState.Loading("Opening the recipe file…")
        viewModelScope.launch {
            app.importer.fromFile(uri).fold(
                onSuccess = { recipes ->
                    // A file of several recipes is reviewed one by one, like a bulk link import,
                    // ending on the same summary.
                    if (recipes.size > 1) {
                        bulk = BulkRun(emptyList()).also { it.found += recipes }
                        reviewBulk()
                    } else {
                        startReviews(recipes)
                    }
                },
                onFailure = { fail(it) },
            )
        }
    }

    fun startManual() {
        error = null
        // After a link that wouldn't import, the recipe typed in by hand still keeps the link.
        state = AddState.Editing(RecipeDraft(sourceUrl = RecipeLinkImporter.extractUrl(url)))
    }

    /** The recipe text being pasted in; kept if it couldn't be read, so it can be fixed and tried again. */
    var pasteText by mutableStateOf("")

    /** Opens the paste box, filled with the clipboard when it holds recipe text rather than a link. */
    fun startPaste(clipboard: String?) {
        error = null
        if (pasteText.isBlank() && clipboard != null && looksLikeRecipeText(clipboard)) pasteText = clipboard
        state = AddState.Paste
    }

    fun readPasted() {
        val text = pasteText
        if (text.isBlank()) return
        if (RecipeJson.looksLikeRecipeJson(text)) return readPastedJson(text)
        val recipe = TextRecipeParser.parse(text, RecipeSource.PASTED)?.let(StepTimes::fill)
        if (recipe == null) {
            error = "Couldn't find a recipe in that text. Check it includes the ingredients, or use Type it in."
            return
        }
        error = null
        pasteText = ""
        startReviews(listOf(recipe))
    }

    /** A recipe in Simmer's JSON, such as one an AI wrote from Copy for AI's instructions. */
    private fun readPastedJson(text: String) {
        when (val result = RecipeJson.decode(text, RecipeDraft(source = RecipeSource.PASTED, sourceUrl = RecipeLinkImporter.extractUrl(url)))) {
            is RecipeJson.Result.Invalid -> {
                error = "That recipe JSON has a problem: " + result.errors.joinToString(" ")
                state = AddState.Paste
            }
            is RecipeJson.Result.Ok -> {
                error = null
                pasteText = ""
                queued = emptyList()
                queueTotal = 1
                importedCover = null
                pageImages = emptyList()
                coverFrames = emptyList()
                duplicate = null
                state = AddState.Editing(result.draft.copy(category = result.draft.category ?: RecipeCategory.detect(result.draft.title, result.draft.tags.split(','))))
            }
        }
    }

    /** A dish worth remembering that isn't really a recipe, e.g. pie-iron cinnamon rolls for camping. */
    fun startIdea() {
        error = null
        state = AddState.Editing(RecipeDraft(quick = true))
    }

    fun addPage(uri: Uri, handwritten: Boolean) {
        val current = state as? AddState.Pages
        state = AddState.Pages((current?.uris ?: emptyList()) + uri, current?.handwritten ?: handwritten)
    }

    fun readPages() {
        val pages = state as? AddState.Pages ?: return
        importImages(pages.uris, pages.handwritten)
    }

    fun updateDraft(draft: RecipeDraft) {
        if (state is AddState.Editing) state = AddState.Editing(draft)
    }

    fun backToChoose() {
        val run = bulk
        if (run != null) {
            // Back while reading stops and reviews what came in; back while reviewing ends the
            // review, counting the recipes not yet reviewed as skipped.
            if (state is AddState.Bulk) return stopBulk()
            if (state is AddState.Editing) {
                run.skipped += 1 + queued.size
                return finishBulk()
            }
            bulk = null
        }
        queued = emptyList()
        queueTotal = 1
        state = AddState.Choose
    }

    fun save(onSaved: (Long) -> Unit) {
        val draft = (state as? AddState.Editing)?.draft ?: return
        if (saving) return
        saving = true
        viewModelScope.launch {
            val id = app.recipes.saveDraft(draft)
            saving = false
            bulk?.let { it.saved++ }
            // More meals from the same slideshow or bulk import: review the next instead of leaving.
            val next = queued.firstOrNull()
            when {
                next != null -> {
                    queued = queued.drop(1)
                    startReview(next)
                }
                bulk != null -> finishBulk()
                else -> onSaved(id)
            }
        }
    }

    private fun run(message: String, block: suspend () -> Result<ImportedRecipe>) {
        error = null
        state = AddState.Loading(message)
        viewModelScope.launch {
            block().fold(
                onSuccess = { startReviews(listOf(it)) },
                onFailure = { fail(it) },
            )
        }
    }

    private fun startReview(imported: ImportedRecipe) {
        importedCover = imported.imageUrl
        pageImages = imported.imageOptions
        coverFrames = emptyList()
        framesFor = null
        framesError = null
        duplicate = null
        state = AddState.Editing(RecipeDraft.from(imported))
        checkDuplicate(imported)
    }

    /** A saved recipe the one being reviewed repeats (same page or post, or same title); null when it's new. */
    var duplicate by mutableStateOf<DuplicateRecipes.Saved?>(null)
        private set
    private var sharedLink = false

    private fun checkDuplicate(imported: ImportedRecipe) {
        viewModelScope.launch {
            val saved = app.recipes.observeRecipes("").first().map { DuplicateRecipes.Saved(it.id, it.title, it.sourceUrl) }
            val link = if (sharedLink) null else imported.sourceUrl
            val found = DuplicateRecipes.find(imported.title, link, saved)
            // Only if the cook is still on the same recipe.
            if ((state as? AddState.Editing)?.draft?.sourceUrl == imported.sourceUrl) duplicate = found
        }
    }

    /** The cover the import came with, so it can be picked again after trying another. */
    var importedCover by mutableStateOf<String?>(null)
        private set
    /** The other pictures on the recipe's web page, offered as covers. */
    var pageImages by mutableStateOf<List<String>>(emptyList())
        private set
    /** Stills from the video, offered as covers (TikTok only). */
    var coverFrames by mutableStateOf<List<String>>(emptyList())
        private set
    var framesLoading by mutableStateOf(false)
        private set
    var framesError by mutableStateOf<String?>(null)
        private set
    private var framesFor: String? = null

    val canPickVideoFrame: Boolean
        get() = RecipeLinkImporter.isTikTok((state as? AddState.Editing)?.draft?.sourceUrl)

    /** Fetches the video's frames once per recipe, when the cover sheet opens. */
    fun loadCoverFrames() {
        val url = (state as? AddState.Editing)?.draft?.sourceUrl ?: return
        if (!canPickVideoFrame || framesLoading || framesFor == url) return
        framesLoading = true
        framesError = null
        viewModelScope.launch {
            app.importer.videoFrames(url).fold(
                onSuccess = {
                    coverFrames = it
                    framesFor = url
                },
                onFailure = { framesError = it.message },
            )
            framesLoading = false
        }
    }

    /** A video frame path, a picked photo's content:// URI, the imported cover, or null for none. */
    fun setCover(imageUrl: String?) {
        val editing = state as? AddState.Editing ?: return
        state = AddState.Editing(editing.draft.copy(imageUrl = imageUrl))
    }

    /** Set while a page from the in-app browser is being read. */
    var browserReading by mutableStateOf(false)
        private set
    var browserError by mutableStateOf<String?>(null)
        private set

    /**
     * Called each time the in-app browser finishes loading a page, and when the cook taps
     * Read recipe. Automatic attempts fail quietly: the first load is often the site's
     * "checking your browser" page, and the real page follows it.
     */
    fun readBrowserPage(html: String, userAsked: Boolean) {
        val browser = state as? AddState.Browser ?: return
        if (browserReading) return
        browserReading = true
        if (userAsked) browserError = null
        viewModelScope.launch {
            val result = app.importer.fromPage(html, browser.url)
            browserReading = false
            if (state != browser) return@launch
            result.fold(
                onSuccess = ::startReviews,
                onFailure = { if (userAsked) browserError = it.message ?: "Couldn't find a recipe on that page." },
            )
        }
    }

    private fun fail(e: Throwable) {
        if (e is SiteBlockedException) {
            error = null
            browserError = null
            state = AddState.Browser(e.url)
            return
        }
        error = e.message ?: "Import failed."
        state = AddState.Choose
    }
}

/** A cache file the camera app writes a photo into. */
private fun newCameraUri(context: Context): Uri {
    val dir = File(context.cacheDir, "camera").apply { mkdirs() }
    val file = File(dir, "${UUID.randomUUID()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRecipeScreen(onBack: () -> Unit, onSaved: (Long) -> Unit) {
    val vm = miseViewModel { AddRecipeViewModel(it) }
    val context = LocalContext.current
    val state = vm.state

    // Survives the activity being recreated while the camera app is open.
    var pendingCameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingHandwritten by rememberSaveable { mutableStateOf(false) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val uri = pendingCameraUri?.let(Uri::parse) ?: return@rememberLauncherForActivityResult
        pendingCameraUri = null
        if (taken) vm.addPage(uri, pendingHandwritten)
    }
    fun takePhoto(handwritten: Boolean) {
        val uri = newCameraUri(context)
        pendingCameraUri = uri.toString()
        pendingHandwritten = handwritten
        camera.launch(uri)
    }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)) { uris ->
        vm.importImages(uris, handwritten = false)
    }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::importPdf)
    }
    val recipeFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::importFile)
    }

    var showCoverSheet by rememberSaveable { mutableStateOf(false) }
    val coverPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.setCover(uri.toString())
    }

    val canGoBack = state is AddState.Editing || state is AddState.Pages || state is AddState.Paste || state is AddState.Browser || state is AddState.Bulk
    BackHandler(enabled = canGoBack) { vm.backToChoose() }

    var showJson by rememberSaveable { mutableStateOf(false) }
    if (showJson && state is AddState.Editing) {
        JsonEditDialog(
            draft = state.draft,
            onApply = {
                vm.updateDraft(it)
                showJson = false
            },
            onDismiss = { showJson = false },
        )
    }

    if (showCoverSheet && state is AddState.Editing) {
        CoverSheet(
            vm = vm,
            current = state.draft.imageUrl,
            onPhotos = {
                showCoverSheet = false
                coverPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onDismiss = { showCoverSheet = false },
        )
    }

    Scaffold(
        // Shrink above the keyboard so the field being typed in scrolls into view instead of hiding behind it.
        modifier = Modifier.imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (state) {
                            is AddState.Editing -> when {
                                state.draft.quick -> "New idea"
                                state.draft.source == RecipeSource.MANUAL -> "New recipe"
                                vm.queueTotal > 1 -> "Recipe ${vm.queueTotal - vm.queued.size} of ${vm.queueTotal}"
                                else -> "Review import"
                            }
                            is AddState.Pages -> "Scan pages"
                            AddState.Paste -> "Paste a recipe"
                            is AddState.Browser -> "Open the page"
                            is AddState.Bulk, is AddState.BulkDone -> "Import links"
                            else -> "Add a recipe"
                        },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { if (canGoBack) vm.backToChoose() else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (state is AddState.Editing) {
                        IconButton(onClick = { showJson = true }) {
                            Icon(Icons.Outlined.DataObject, contentDescription = "Edit as JSON")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            if (state is AddState.Editing) {
                EditorActions(
                    saveLabel = when {
                        state.draft.quick -> "Save idea"
                        vm.queued.isNotEmpty() -> "Save, next"
                        else -> "Save recipe"
                    },
                    saving = vm.saving,
                    // In a slideshow of several meals or a bulk import, skipping one moves on to the next.
                    onDiscard = vm::discard,
                    onSave = { vm.save(onSaved) },
                    discardLabel = if (vm.queued.isNotEmpty() || vm.inBulkReview) "Skip" else "Discard",
                )
            }
        },
    ) { padding ->
        when (state) {
            is AddState.Editing -> RecipeEditor(
                state.draft,
                vm::updateDraft,
                padding,
                onEditCover = { showCoverSheet = true },
                coverChoices = vm.pageImages.size,
                header = vm.duplicate?.let { saved ->
                    {
                        DuplicateNotice(
                            saved = saved,
                            // Leaving mid-queue would drop the recipes still to review.
                            onOpen = if (vm.queued.isEmpty() && !vm.inBulkReview) ({ onSaved(saved.id) }) else null,
                        )
                    }
                },
            )
            is AddState.Loading -> Column(
                Modifier.fillMaxSize().padding(padding).padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text(state.message, style = MaterialTheme.typography.titleMedium)
            }
            is AddState.Pages -> PagesContent(
                state,
                onAddPage = { takePhoto(state.handwritten) },
                onRead = vm::readPages,
                modifier = Modifier.padding(padding),
            )
            AddState.Paste -> PasteContent(vm, Modifier.padding(padding))
            is AddState.Browser -> BrowserImportContent(
                url = state.url,
                reading = vm.browserReading,
                error = vm.browserError,
                onPage = vm::readBrowserPage,
                modifier = Modifier.padding(padding),
            )
            is AddState.Bulk -> BulkReadingContent(state, onStop = vm::stopBulk, modifier = Modifier.padding(padding))
            is AddState.BulkDone -> BulkDoneContent(state, onRetry = vm::retryLink, onDone = onBack, modifier = Modifier.padding(padding))
            AddState.Choose -> ChooseContent(
                vm = vm,
                onScan = { takePhoto(handwritten = false) },
                onHandwritten = { takePhoto(handwritten = true) },
                onPhotos = {
                    photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onPdf = { pdf.launch(arrayOf("application/pdf")) },
                onFile = { recipeFile.launch(arrayOf("application/json", "application/ld+json", "*/*")) },
                modifier = Modifier.padding(padding),
            )
        }
    }
}

@Composable
private fun ChooseContent(
    vm: AddRecipeViewModel,
    onScan: () -> Unit,
    onHandwritten: () -> Unit,
    onPhotos: () -> Unit,
    onPdf: () -> Unit,
    onFile: () -> Unit,
    modifier: Modifier,
) {
    val clipboard = LocalClipboardManager.current
    // A link already copied (e.g. from the browser) is offered first, so it's one tap to import.
    val copiedLinks = remember { RecipeLinkImporter.extractUrls(clipboard.getText()?.text) }
    val copiedLink = copiedLinks.firstOrNull()
    val copiedRecipe = remember { clipboard.getText()?.text?.takeIf { copiedLinks.isEmpty() && looksLikeRecipeText(it) } }
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        vm.error?.let { message ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            ) {
                Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.ErrorOutline, contentDescription = null)
                    Text(message, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        if (copiedLink != null && vm.url.isBlank()) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = Card,
                contentColor = Ink,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (copiedLinks.size > 1) "${copiedLinks.size} links on your clipboard" else "Link on your clipboard",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                copiedLink.removePrefix("https://").removePrefix("http://").removePrefix("www.") +
                                    if (copiedLinks.size > 1) " and ${copiedLinks.size - 1} more" else "",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Button(
                        onClick = {
                            vm.url = copiedLinks.joinToString("\n")
                            vm.importLink()
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text(
                            if (copiedLinks.size > 1) "Import all ${copiedLinks.size}" else "Import this link",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        if (copiedRecipe != null) {
            ClipboardRecipeCard(copiedRecipe, onPaste = { vm.startPaste(copiedRecipe) })
        }

        Surface(
            shape = MaterialTheme.shapes.large,
            color = Card,
            contentColor = Ink,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (copiedLink != null && vm.url.isBlank()) "Or paste another link" else "Paste a recipe or video link", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = vm.url,
                    onValueChange = { vm.url = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("https://…") },
                    supportingText = { Text("Paste several links, one per line, to import them all") },
                    singleLine = false,
                    maxLines = 6,
                    shape = MaterialTheme.shapes.small,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { vm.importLink() }),
                    trailingIcon = {
                        IconButton(onClick = { clipboard.getText()?.text?.let { vm.url = it } }) {
                            Icon(Icons.Outlined.ContentPaste, contentDescription = "Paste from clipboard")
                        }
                    },
                    colors = whiteFieldColors(),
                )
                Button(
                    onClick = vm::importLink,
                    enabled = vm.url.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    val count = vm.pastedLinks.size
                    Text(if (count > 1) "Import $count recipes" else "Import recipe")
                }
            }
        }

        Text("Or capture it", style = MaterialTheme.typography.titleSmall, color = InkMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SourceTile(Icons.Outlined.PhotoCamera, "Scan pages", "Cookbooks and printouts", onScan, Modifier.weight(1f))
            SourceTile(Icons.Outlined.Edit, "Handwritten card", "Family recipe cards", onHandwritten, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SourceTile(Icons.Outlined.PhotoLibrary, "Photos", "Screenshots and saved pictures", onPhotos, Modifier.weight(1f))
            SourceTile(Icons.Outlined.PictureAsPdf, "PDF", "Recipe PDFs and e-books", onPdf, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SourceTile(Icons.Outlined.Description, "Recipe file", "Shared from Simmer", onFile, Modifier.weight(1f))
            SourceTile(Icons.Outlined.Keyboard, "Type it in", "Start from blank", vm::startManual, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SourceTile(
                Icons.Outlined.ContentPaste,
                "Paste recipe",
                "Text copied from anywhere",
                { vm.startPaste(clipboard.getText()?.text) },
                Modifier.weight(1f),
            )
            SourceTile(Icons.Outlined.Lightbulb, "Quick idea", "A name, a note and a photo", vm::startIdea, Modifier.weight(1f))
        }

        Text(
            "New recipes go to your To try list. Everything is read on your phone. For handwritten cards, Simmer fills in what it can read and " +
                "shows the card above the form so you can type the rest.",
            style = MaterialTheme.typography.bodySmall,
            color = InkMuted,
        )

        Surface(shape = MaterialTheme.shapes.large, color = Ink, contentColor = OnInk) {
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.Share, contentDescription = null)
                Column {
                    Text("Share from any app", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "In Chrome, YouTube, TikTok, Instagram or Photos, tap Share, then Save to Simmer.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnInk.copy(alpha = 0.8f),
                    )
                }
            }
        }
    }
}

/** Several lines of text and no link: a recipe copied from a message, a note or a page. */
private fun looksLikeRecipeText(text: String): Boolean =
    RecipeJson.looksLikeRecipeJson(text) || RecipeLinkImporter.extractUrls(text).isEmpty() && text.lines().count { it.isNotBlank() } >= 3

/** Recipe text already on the clipboard, offered first so pasting it is one tap. */
@Composable
private fun ClipboardRecipeCard(text: String, onPaste: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = Card,
        contentColor = Ink,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.ContentPaste, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "Recipe text on your clipboard",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text.lines().first { it.isNotBlank() }.trim(),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Button(onClick = onPaste, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text("Paste this recipe", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** A big box to paste a recipe's text into; it's read the same way as a scanned page. */
@Composable
private fun PasteContent(vm: AddRecipeViewModel, modifier: Modifier) {
    val clipboard = LocalClipboardManager.current
    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Paste the whole recipe: the name, ingredients and steps. You can check everything before it's saved.",
            style = MaterialTheme.typography.bodyMedium,
            color = InkMuted,
        )
        vm.error?.let { message ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            ) {
                Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.ErrorOutline, contentDescription = null)
                    Text(message, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        OutlinedTextField(
            value = vm.pasteText,
            onValueChange = { vm.pasteText = it },
            modifier = Modifier.fillMaxWidth().weight(1f),
            placeholder = {
                Text("Banana bread\n\nIngredients\n3 ripe bananas\n1/3 cup melted butter\n…\n\nDirections\n1. Heat the oven to 350°F…")
            },
            trailingIcon = if (vm.pasteText.isBlank()) {
                {
                    IconButton(onClick = { clipboard.getText()?.text?.let { vm.pasteText = it } }) {
                        Icon(Icons.Outlined.ContentPaste, contentDescription = "Paste from clipboard")
                    }
                }
            } else {
                null
            },
            shape = MaterialTheme.shapes.small,
            colors = whiteFieldColors(),
        )
        Button(
            onClick = vm::readPasted,
            enabled = vm.pasteText.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Text("Read recipe", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SourceTile(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier) {
    Surface(
        modifier = modifier.heightIn(min = 120.dp).clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = Card,
        contentColor = Ink,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = InkMuted)
            }
        }
    }
}

@Composable
private fun BulkReadingContent(state: AddState.Bulk, onStop: () -> Unit, modifier: Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            "Reading ${(state.done + 1).coerceAtMost(state.total)} of ${state.total}…",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        LinearProgressIndicator(
            progress = { state.done.toFloat() / state.total },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            when (state.found) {
                0 -> "Once they're read, you'll go through each recipe before it's saved."
                1 -> "1 recipe found so far. You'll go through each one before it's saved."
                else -> "${state.found} recipes found so far. You'll go through each one before it's saved."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = InkMuted,
        )
        if (state.failed.isNotEmpty()) {
            Text("Couldn't import", style = MaterialTheme.typography.titleSmall, color = InkMuted)
            state.failed.forEach { BulkFailureRow(it, onClick = null) }
        }
        OutlinedButton(onClick = onStop, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text(if (state.found > 0) "Stop and review" else "Stop")
        }
    }
}

@Composable
private fun BulkDoneContent(state: AddState.BulkDone, onRetry: (String) -> Unit, onDone: () -> Unit, modifier: Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
                if (state.saved == 1) "Added 1 recipe" else "Added ${state.saved} recipes",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        if (state.skipped > 0) {
            Text(
                if (state.skipped == 1) "1 skipped." else "${state.skipped} skipped.",
                style = MaterialTheme.typography.bodyMedium,
                color = InkMuted,
            )
        }
        if (state.failed.isNotEmpty()) {
            Text("Couldn't import — tap one to try it on its own", style = MaterialTheme.typography.titleSmall, color = InkMuted)
            state.failed.forEach { failure -> BulkFailureRow(failure, onClick = { onRetry(failure.url) }) }
        }
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Done") }
    }
}

@Composable
private fun BulkFailureRow(failure: BulkFailure, onClick: (() -> Unit)?) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = Card,
        contentColor = Ink,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().clickable(enabled = onClick != null) { onClick?.invoke() },
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Column {
                Text(
                    failure.url.removePrefix("https://").removePrefix("http://").removePrefix("www."),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(failure.reason, style = MaterialTheme.typography.bodySmall, color = InkMuted)
            }
        }
    }
}

@Composable
private fun PagesContent(state: AddState.Pages, onAddPage: () -> Unit, onRead: () -> Unit, modifier: Modifier) {
    Column(
        modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            if (state.uris.size == 1) "1 page captured" else "${state.uris.size} pages captured",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            "Recipe continues on another page? Add it, then read them together.",
            style = MaterialTheme.typography.bodyMedium,
            color = InkMuted,
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            state.uris.forEach { uri ->
                AsyncImage(
                    model = uri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.width(120.dp).height(160.dp).clip(MaterialTheme.shapes.medium),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onAddPage, modifier = Modifier.weight(1f).height(52.dp)) { Text("Add page") }
            Button(onClick = onRead, modifier = Modifier.weight(1f).height(52.dp)) { Text("Read recipe") }
        }
    }
}

/** "You already have this": the import repeats a saved recipe. Saving keeps both. */
@Composable
private fun DuplicateNotice(saved: DuplicateRecipes.Saved, onOpen: (() -> Unit)?) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = null)
            Column(Modifier.weight(1f)) {
                Text("You already have \"${saved.title}\"", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("Saving adds a second copy.", style = MaterialTheme.typography.bodyMedium)
            }
            if (onOpen != null) TextButton(onClick = onOpen) { Text("Open it") }
        }
    }
}

/**
 * Choosing the cover while reviewing an import: a frame from the video (TikTok), the cover the
 * import came with, a photo from the phone, or none.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CoverSheet(vm: AddRecipeViewModel, current: String?, onPhotos: () -> Unit, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { vm.loadCoverFrames() }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Cover photo", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)

            val original = vm.importedCover
            if (vm.canPickVideoFrame || original != null || vm.pageImages.isNotEmpty()) {
                Text(
                    when {
                        vm.canPickVideoFrame -> "From the post"
                        vm.pageImages.size > 1 -> "From the page · ${vm.pageImages.size} pictures"
                        else -> "From the import"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = InkMuted,
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // A slideshow's cover is also its first slide, under a differently signed link.
                    val choices = (listOfNotNull(original) + vm.pageImages + vm.coverFrames)
                        .distinctBy { it.substringBefore('~').substringBefore('?') }
                    choices.forEach { image ->
                        val selected = image == current
                        AsyncImage(
                            model = imageModel(image),
                            contentDescription = when (image) {
                                original -> "Original cover"
                                in vm.pageImages -> "Picture from the page"
                                else -> "Video frame"
                            },
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(96.dp)
                                .height(150.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .border(
                                    if (selected) 3.dp else 1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    MaterialTheme.shapes.medium,
                                )
                                .clickable {
                                    vm.setCover(image)
                                    onDismiss()
                                },
                        )
                    }
                    if (vm.framesLoading) {
                        Box(Modifier.width(96.dp).height(150.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                        }
                    }
                }
                if (vm.framesLoading) {
                    Text("Getting pictures from the post…", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                }
                vm.framesError?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }

            OutlinedButton(onClick = onPhotos, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Choose from Photos", Modifier.padding(start = 8.dp))
            }
            if (current != null) {
                TextButton(
                    onClick = {
                        vm.setCover(null)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("No cover photo") }
            }
        }
    }
}
