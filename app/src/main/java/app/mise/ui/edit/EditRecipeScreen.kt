package app.mise.ui.edit

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mise.MiseApp
import app.mise.data.RecipeDraft
import app.mise.importer.RecipeLinkImporter
import app.mise.ui.imageModel
import app.mise.ui.miseViewModel
import app.mise.ui.theme.InkMuted
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

class EditRecipeViewModel(private val app: MiseApp, recipeId: Long) : ViewModel() {
    var draft by mutableStateOf<RecipeDraft?>(null)
    var saving by mutableStateOf(false)
        private set
    /** The cover the recipe had when editing began, so it can be picked again after trying another. */
    var originalCover by mutableStateOf<String?>(null)
        private set
    /** The recipe's own photos (scans, cooked photos), offered as covers. */
    var photos by mutableStateOf<List<String>>(emptyList())
        private set

    init {
        viewModelScope.launch {
            val details = app.recipes.getRecipe(recipeId)
            draft = details?.let(RecipeDraft::from)
            originalCover = details?.recipe?.imageUrl
            photos = details?.photos?.map { it.path }.orEmpty()
        }
    }

    /** Pictures from the recipe's link: the web page's photos, or a TikTok's frames or slides. */
    var linkImages by mutableStateOf<List<String>>(emptyList())
        private set
    var linkLoading by mutableStateOf(false)
        private set
    var linkError by mutableStateOf<String?>(null)
        private set
    private var linkLoaded = false

    /** The recipe's web link, if it has one; scans, PDFs and typed recipes don't. */
    val link: String? get() = draft?.sourceUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    val linkIsTikTok: Boolean get() = RecipeLinkImporter.isTikTok(link)

    /** Fetches the link's pictures once per visit, when the cover sheet opens. */
    fun loadLinkImages() {
        val url = link ?: return
        if (linkLoading || linkLoaded) return
        linkLoading = true
        linkError = null
        viewModelScope.launch {
            val result = if (linkIsTikTok) app.importer.videoFrames(url) else app.importer.pageImages(url)
            result.fold(
                onSuccess = {
                    linkImages = it
                    linkLoaded = true
                },
                onFailure = { linkError = it.message },
            )
            linkLoading = false
        }
    }

    /** A picked photo's content:// URI, a photo path, the original cover, or null for none. */
    fun setCover(imageUrl: String?) {
        draft = draft?.copy(imageUrl = imageUrl)
    }

    fun save(onSaved: () -> Unit) {
        val d = draft ?: return
        if (saving) return
        saving = true
        viewModelScope.launch {
            app.recipes.saveDraft(d)
            saving = false
            onSaved()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditRecipeScreen(recipeId: Long, onDone: () -> Unit) {
    val vm = miseViewModel(key = "edit-$recipeId") { EditRecipeViewModel(it, recipeId) }
    var showCoverSheet by rememberSaveable { mutableStateOf(false) }
    val coverPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.setCover(uri.toString())
    }

    var showJson by rememberSaveable { mutableStateOf(false) }
    val current = vm.draft
    if (showJson && current != null) {
        JsonEditDialog(
            draft = current,
            onApply = {
                vm.draft = it
                showJson = false
            },
            onDismiss = { showJson = false },
        )
    }
    if (showCoverSheet && current != null) {
        LaunchedEffect(Unit) { vm.loadLinkImages() }
        EditCoverSheet(
            current = current.imageUrl,
            choices = (listOfNotNull(vm.originalCover) + vm.photos).distinct(),
            linkChoices = vm.linkImages.filterNot { it == vm.originalCover || it in vm.photos },
            linkLabel = vm.link?.let { if (vm.linkIsTikTok) "From the post" else "From the recipe's page" },
            linkLoading = vm.linkLoading,
            linkError = vm.linkError,
            onPick = {
                vm.setCover(it)
                showCoverSheet = false
            },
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
                title = { Text("Edit recipe") },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (vm.draft != null) {
                        IconButton(onClick = { showJson = true }) {
                            Icon(Icons.Outlined.DataObject, contentDescription = "Edit as JSON")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            if (vm.draft != null) {
                EditorActions(saveLabel = "Save changes", saving = vm.saving, onDiscard = onDone, onSave = { vm.save(onDone) })
            }
        },
    ) { padding ->
        val draft = vm.draft
        if (draft == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            RecipeEditor(draft, { vm.draft = it }, padding, onEditCover = { showCoverSheet = true })
        }
    }
}

/** Choosing a saved recipe's cover: its current cover, one of its photos, a photo from the phone, or none. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditCoverSheet(
    current: String?,
    choices: List<String>,
    /** Pictures fetched from the recipe's link; [linkLabel] is null when it has no link. */
    linkChoices: List<String>,
    linkLabel: String?,
    linkLoading: Boolean,
    linkError: String?,
    onPick: (String?) -> Unit,
    onPhotos: () -> Unit,
    onDismiss: () -> Unit,
) {
    @Composable
    fun Thumbnails(images: List<String>, description: String, loading: Boolean = false) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            images.forEach { image ->
                val selected = image == current
                AsyncImage(
                    model = imageModel(image),
                    contentDescription = description,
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
                        .clickable { onPick(image) },
                )
            }
            if (loading) {
                Box(Modifier.width(96.dp).height(150.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                }
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Cover photo", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (choices.isNotEmpty()) {
                Text("This recipe's photos", style = MaterialTheme.typography.titleSmall, color = InkMuted)
                Thumbnails(choices, "Photo")
            }
            if (linkLabel != null) {
                Text(linkLabel, style = MaterialTheme.typography.titleSmall, color = InkMuted)
                if (linkChoices.isNotEmpty() || linkLoading) Thumbnails(linkChoices, "Picture from the recipe's link", linkLoading)
                if (linkLoading) {
                    Text("Getting pictures from the link…", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                }
                linkError?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            OutlinedButton(onClick = onPhotos, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Choose from Photos", Modifier.padding(start = 8.dp))
            }
            if (current != null) {
                TextButton(onClick = { onPick(null) }, modifier = Modifier.fillMaxWidth()) { Text("No cover photo") }
            }
        }
    }
}
