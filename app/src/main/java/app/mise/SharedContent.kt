package app.mise

import android.net.Uri

/** Something shared into Simmer from another app, waiting for the Add screen to pick it up. */
sealed interface SharedContent {
    data class Text(val text: String) : SharedContent
    data class Images(val uris: List<Uri>) : SharedContent
    data class Pdf(val uri: Uri) : SharedContent
    data class RecipeFile(val uri: Uri) : SharedContent
}
